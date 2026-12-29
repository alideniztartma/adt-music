package com.alideniz.adtmusic.data

import android.content.Context
import com.alideniz.adtmusic.BuildConfig
import com.alideniz.adtmusic.core.UsageDay
import com.alideniz.adtmusic.core.UsageFeature
import com.alideniz.adtmusic.data.cloud.FirebaseApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * İsimsiz kullanım sayıları (Ayarlar → Gizlilik'ten kapatılır, varsayılan açık).
 *
 * - Bilgi kartı ([notice]) ekranda görünmeden hiçbir şey sayılmaz ve gönderilmez.
 * - Gönderilen: o gün kullanıldı mı, açılış, çalınan şarkı sayısı, dinleme dakikası, hangi özelliklerin kullanıldığı,
 *   çökme ve çalma hatası sayısı, uygulama ve Android sürümü. Şarkı, arama, ad, e-posta, hesap ya da telefon kimliği gitmez.
 * - Sunucuda kişi başı kayıt yok: istek hesapsız gider ve yalnızca günün toplamlarını artırır (bkz. firestore.rules, stats).
 * - Kapatınca bekleyen sayılar silinir, süren istek kesilir.
 * - İnternet yoksa sayılar telefonda bekler; 14 günden eskisi silinir.
 */
class UsageStats(
    context: Context,
    private val settings: Settings,
    private val api: FirebaseApi,
    private val online: () -> Boolean,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    // Yedeğe ve yeni telefona geçmez (res/xml/backup_rules, data_extraction_rules): sayılar bu telefona aittir
    private val prefs = context.getSharedPreferences("adt_usage", Context.MODE_PRIVATE)
    private val installedAt = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(0L)
    private val days = LinkedHashMap<String, UsageDay>()
    private val sending = Mutex()
    @Volatile private var call: Call? = null

    /** Bilgi kartı en az bir kez ekranda göründü mü. */
    @Volatile private var told = prefs.getBoolean("told", false)

    private val _notice = MutableStateFlow(api.configured && !prefs.getBoolean("closed", false))
    /** Bilgi kartı gösterilsin mi (kapatılana kadar). */
    val notice: StateFlow<Boolean> = _notice.asStateFlow()

    private val active: Boolean get() = told && settings.usageStats.value && api.configured

    init {
        runCatching {
            val a = JSONArray(prefs.getString("days", "[]"))
            for (i in 0 until a.length()) UsageDay.fromJson(a.getJSONObject(i)).let { days[it.day] = it }
        }
        scope.launch { settings.usageStats.flow.collect { on -> if (!on) clear() } }
    }

    // ------------------------------------------------------------ bilgi kartı

    /** Kart ekranda göründü: sayma buradan sonra başlar. */
    fun noticeSeen() {
        if (told) return
        told = true
        prefs.edit().putBoolean("told", true).apply()
        edit { it.copy(opens = it.opens + 1) }
        standing()
    }

    fun closeNotice() {
        noticeSeen()
        prefs.edit().putBoolean("closed", true).apply()
        _notice.value = false
    }

    /** Bu telefonda toplamlar sayfası en az bir kez açılabildi (geliştirici): ayarlardaki satır görünür kalsın. */
    var reportOpened: Boolean
        get() = prefs.getBoolean("report", false)
        set(v) { if (v != reportOpened) prefs.edit().putBoolean("report", v).apply() }

    // ------------------------------------------------------------ sayma

    private var inFront = false
    private var leftAt = 0L
    /** Alarm, ekolayzer gibi açık durduğu sürece kullanılan özellikler; AdtApp doldurur. */
    var standingFeatures: () -> List<UsageFeature> = { emptyList() }

    private fun standing() = runCatching { standingFeatures() }.getOrDefault(emptyList()).forEach(::feature)

    /** Uygulama öne geldi. Bir dakikadan kısa ayrılıklar yeni açılış sayılmaz. */
    fun opened() {
        if (inFront) return
        inFront = true
        if (now() - leftAt >= 60_000) edit { it.copy(opens = it.opens + 1) }
        standing()
        scope.launch { delay(4_000); flush() }
    }

    fun left() {
        inFront = false
        leftAt = now()
        standing()
        scope.launch { flush() }
    }

    fun feature(f: UsageFeature) {
        if (settings.pauseHistory.value) return // gizli mod: ne yapıldığı sayılmaz
        edit { d -> if (f.key in d.features) d else d.copy(features = d.features + f.key) }
    }

    /** Çağıran gizli modu kendisi denetler (dinleme geçmişiyle aynı yerde). */
    fun played() {
        edit { it.copy(plays = it.plays + 1) }
        scope.launch { flush() }
    }
    fun listened(ms: Long) = edit { it.copy(listenedMs = it.listenedMs + ms) }
    fun playbackError(limited: Boolean) = edit { if (limited) it.copy(limits = it.limits + 1) else it.copy(errors = it.errors + 1) }
    /** Süreç birazdan ölecek: hemen diske yazılır. */
    fun crashed() = edit(commit = true) { it.copy(crashes = it.crashes + 1) }

    private fun today(): LocalDate = Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()).toLocalDate()

    @Synchronized
    private fun edit(commit: Boolean = false, change: (UsageDay) -> UsageDay) {
        if (!active) return
        val today = today()
        val old = days[today.toString()]
        val new = change(old ?: begin(today))
        if (new == old) return
        days[new.day] = new
        save(commit)
    }

    private fun begin(today: LocalDate): UsageDay {
        val t = today.toEpochDay()
        val last = prefs.getLong("last_day", 0L)
        prefs.edit().putLong("last_day", t).apply()
        val gap = if (last == 0L) 31 else (t - last).coerceIn(1, 31).toInt()
        val fresh = last == 0L && Instant.ofEpochMilli(installedAt).atZone(ZoneId.systemDefault()).toLocalDate() == today
        return UsageDay(today.toString(), gap, fresh)
    }

    private fun save(commit: Boolean = false) {
        val e = prefs.edit().putString("days", JSONArray().apply { days.values.forEach { put(it.toJson()) } }.toString())
        if (commit) e.commit() else e.apply()
    }

    /** Ayar kapandı: bekleyen her şey silinir, süren istek kesilir. */
    @Synchronized
    private fun clear() {
        call?.cancel()
        days.clear()
        prefs.edit().remove("days").remove("last_day").remove("last_sent").remove("next_try").apply()
    }

    // ------------------------------------------------------------ gönderme

    @Synchronized
    private fun waiting(today: LocalDate): List<UsageDay> {
        val oldest = today.minusDays(14)
        // Biten ve tamamı gönderilen gün de burada düşer
        val drop = days.values.filter { d ->
            val at = runCatching { LocalDate.parse(d.day) }.getOrNull()
            at == null || at < oldest || (at < today && d.batch("", 0, last = true) == null)
        }
        if (drop.isNotEmpty()) { drop.forEach { days.remove(it.day) }; save() }
        return days.values.filter { it.batch("", 0, last = it.day < today.toString()) != null }
    }

    @Synchronized
    private fun sent(day: UsageDay, minus: (UsageDay) -> UsageDay) {
        // Bu arada kapatıldıysa liste zaten boş: geri ekleme
        val cur = days[day.day] ?: return
        days[day.day] = minus(cur)
        save()
    }

    /** Bekleyen sayıları yollar: günün ilk sayımı ve geçmiş günler hemen, gerisi iki saatte bir. */
    suspend fun flush(force: Boolean = false) {
        if (!active || !online()) return
        sending.withLock {
            val t = now()
            val today = today()
            val todo = waiting(today)
            if (todo.isEmpty()) return
            if (!force) {
                if (t < prefs.getLong("next_try", 0L)) return
                val urgent = todo.any { !it.counted || it.day < today.toString() }
                if (!urgent && t - prefs.getLong("last_sent", 0L) in 0 until EVERY_MS) return
            }
            var ok = false
            var denied = false
            for (d in todo) {
                var left: UsageDay? = d
                while (left != null) {
                    val b = left.batch(BuildConfig.VERSION_NAME, android.os.Build.VERSION.SDK_INT, last = d.day < today.toString()) ?: break
                    if (!active) return
                    val code = withContext(Dispatchers.IO) {
                        val c = api.increment("stats/${b.day}", b.add, b.set)
                        call = c
                        // Kapatma tam bu arada geldiyse istek hiç çıkmasın
                        if (!active) return@withContext -1
                        runCatching { c.execute().use { it.code } }.getOrDefault(-1)
                    }
                    call = null
                    when {
                        code in 200..299 -> { ok = true; sent(d) { it.minus(b) }; left = left.minus(b) }
                        code == -1 -> return // internet koptu ya da kapatıldı: sonraki seferde
                        code == 429 || code >= 500 -> { prefs.edit().putLong("next_try", t + 3_600_000L).apply(); return }
                        else -> { denied = true; left = null } // kurallar yayında değil ya da telefonun tarihi yanlış
                    }
                }
            }
            if (ok) prefs.edit().putLong("last_sent", t).remove("next_try").apply()
            else if (denied) prefs.edit().putLong("next_try", t + 6 * 3_600_000L).apply()
        }
    }

    private companion object { const val EVERY_MS = 2 * 3_600_000L }
}
