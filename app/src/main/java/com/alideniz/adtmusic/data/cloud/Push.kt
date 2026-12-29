package com.alideniz.adtmusic.data.cloud

import android.content.Context
import android.os.SystemClock
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.core.PingBudget
import com.alideniz.adtmusic.core.PingGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Anlık uyandırma — ücretsiz ve kurulumsuz (ntfy.sh herkese açık push sunucusu).
 *
 * - Her hesabın rastgele, tahmin edilemez bir kanal adı var. Bu ad yalnızca kabul edilmiş arkadaşların
 *   okuyabildiği `friends/{pair}/live/push_{uid}` belgesine yazılır (herkese açık profile değil).
 * - Kanaldan isim, şarkı, mesaj gibi hiçbir şey geçmez: yalnızca tek harflik bir "bak" sinyali
 *   ([INBOX] ya da [LIVE]). Sinyali alan uygulama asıl veriyi Firestore'dan kendisi okur.
 * - Süreç ayaktayken bağlantı açık durur: davetler, mesajlar ve birlikte dinleme değişiklikleri
 *   saniyeler içinde gelir. Uygulama kapalıyken bu iş [Fcm]'dedir; o yoksa isteyen [InstantService] ile
 *   süreci ayakta tutar, istemeyende WorkManager ~15 dk'da bir bakar.
 * - Ücretsiz sınır internet bağlantısı (IP) başınadır: 30 açık bağlantı, günde 250 sinyal. Sınır
 *   dolarsa ısrar edilmez, bir süre beklenir.
 * - ntfy.sh ulaşılamazsa hiçbir şey bozulmaz; her şey eskisi gibi yoklamayla çalışır.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Push(private val app: AppContainer) {

    companion object {
        const val INBOX = "i"
        const val LIVE = "l"
        private const val SERVER = "https://ntfy.sh"
        private val TOPIC = Regex("^adtm[A-Za-z0-9]{24}$")

        /** Sınır dolduğunda ("429") yeniden denemeden önce beklenen süre. */
        private const val LIMITED_MS = 15 * 60_000L

        fun validTopic(t: String?): Boolean = t != null && TOPIC.matches(t)

        fun newTopic(rnd: java.util.Random = SecureRandom()): String {
            val abc = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            return "adtm" + (1..24).map { abc[rnd.nextInt(abc.length)] }.joinToString("")
        }
    }

    private val prefs by lazy { app.context.getSharedPreferences("adt_push", Context.MODE_PRIVATE) }

    /** Uzun süre açık kalan dinleme bağlantısı: ntfy 45 sn'de bir "keepalive" yollar. */
    private val stream by lazy {
        app.httpClient.newBuilder().readTimeout(75, TimeUnit.SECONDS).build()
    }

    /** Bu hesabın kanal adı (yoksa oluşturur). Hesap değişirse yenisi üretilir. */
    private fun myTopic(uid: String): String {
        val saved = prefs.getString("topic_$uid", null)
        if (validTopic(saved)) return saved!!
        return newTopic().also { prefs.edit().putString("topic_$uid", it).apply() }
    }

    /** Arkadaş durumu değiştikçe artar (bekleyen dinleme döngüsü uyansın). */
    private val friendsChanged = MutableStateFlow(0)

    /** Kabul edilmiş arkadaşı var mı? Yoksa kimse sinyal yollayamaz; bağlantı da servis de açılmaz. */
    fun hasFriends(): Boolean {
        val uid = app.account.uid ?: return false
        val key = "friends_$uid"
        if (prefs.contains(key)) return prefs.getBoolean(key, false)
        // 2.11 ve öncesinden gelen: kanal adı yalnızca kabul edilmiş arkadaşlıklara yazılıyordu
        val topic = prefs.getString("topic_$uid", null) ?: return false
        return !prefs.getString("done_${uid}_$topic", "").isNullOrEmpty()
    }

    /** Arkadaşlıklar her okunduğunda çağrılır: ilk arkadaşta servis başlar, sonuncusu gidince durur. */
    fun noteFriends(any: Boolean) {
        val uid = app.account.uid ?: return
        val key = "friends_$uid"
        if (prefs.contains(key) && prefs.getBoolean(key, false) == any) return
        prefs.edit().putBoolean(key, any).apply()
        friendsChanged.value++
        app.appScope.launch { InstantService.sync(app.context) }
    }

    /** Kanal adımı, henüz yazmadığım arkadaşlıklara yazar (her arkadaşlık için bir kez). */
    suspend fun publish(pairs: List<String>) {
        val uid = app.account.uid ?: return
        val topic = myTopic(uid)
        val doneKey = "done_${uid}_$topic"
        val done = (prefs.getString(doneKey, "") ?: "").split('|').filter { it.isNotEmpty() }.toMutableSet()
        val todo = pairs.filter { it !in done }
        if (todo.isNotEmpty()) {
            for (p in todo) {
                runCatching { app.social.writePushTopic(p, topic) }.onSuccess { done += p }
            }
            prefs.edit().putString(doneKey, done.joinToString("|")).apply()
        }
        app.fcm.publish(pairs)
    }

    private data class Cached(val topic: String?, val at: Long)
    private val topics = ConcurrentHashMap<String, Cached>()
    private val lastPing = ConcurrentHashMap<String, Long>()
    private val gates = ConcurrentHashMap<String, PingGate>()
    private val budget = PingBudget()
    /** Sınır dolduysa bu ana kadar sinyal yollanmaz. */
    @Volatile private var mutedUntil = 0L

    private suspend fun topicOf(pair: String, friendUid: String): String? {
        val now = System.currentTimeMillis()
        topics[friendUid]?.let { c ->
            val ttl = if (c.topic != null) 10 * 60_000 else 2 * 60_000
            if (now - c.at < ttl) return c.topic
        }
        val t = runCatching { app.social.readPushTopic(pair, friendUid) }.getOrNull()?.takeIf { validTopic(it) }
        topics[friendUid] = Cached(t, now)
        return t
    }

    /**
     * Arkadaşın uygulamasını uyandırır ("şimdi bak"). Hata sessizce yutulur.
     * [LIVE] en sık [minGapMs]'de bir gider, arada kalanı dinleyenin kendi yoklaması yakalar.
     * [INBOX] kaybolmaz: arada kalanlar tek sinyalde birleşip biraz sonra gider ([PingGate]).
     */
    fun ping(pair: String, friendUid: String, kind: String, minGapMs: Long = 2_500) {
        if (!app.account.signedIn) return
        val now = SystemClock.elapsedRealtime()
        if (kind == INBOX) {
            val gate = gates.getOrPut(friendUid) { PingGate() }
            val wait = gate.ask(now, budget.gapMs(now)) ?: return
            app.appScope.launch {
                if (wait > 0) { delay(wait); gate.fired(SystemClock.elapsedRealtime()) }
                send(pair, friendUid, kind)
            }
            return
        }
        val key = "$friendUid|$kind"
        if (lastPing[key]?.let { now - it < minGapMs } == true) return
        lastPing[key] = now
        app.appScope.launch { send(pair, friendUid, kind) }
    }

    private suspend fun send(pair: String, friendUid: String, kind: String) {
        // Önce Google'ın bildirim servisi: arkadaşın uygulaması kapalıysa da uyanır
        if (kind == INBOX && app.fcm.wake(friendUid)) return
        if (SystemClock.elapsedRealtime() < mutedUntil) return
        val topic = topicOf(pair, friendUid) ?: return
        budget.sent(SystemClock.elapsedRealtime())
        runCatching {
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url("$SERVER/$topic")
                    .post(kind.toRequestBody("text/plain".toMediaType()))
                    .build()
                app.httpClient.newCall(req).execute().use { r ->
                    if (r.code == 429) mutedUntil = SystemClock.elapsedRealtime() + LIMITED_MS
                }
            }
        }
    }

    @Volatile private var started = false
    /** Şu an açık dinleme bağlantısı (yeniden bağlanmak için kesilebilir). */
    @Volatile private var current: okhttp3.Call? = null
    @Volatile private var quickRetry = false

    /** Bağlantıyı hemen yenile (ağ geri geldiğinde ya da servis açıldığında). */
    fun reconnect() {
        quickRetry = true
        current?.cancel()
    }

    /** Uygulama süreci ayaktayken kendi kanalımı dinler (bir kez başlar). */
    fun start() {
        if (started) return
        started = true
        // İnternet geri gelince beklemeden yeniden bağlan
        app.appScope.launch {
            var wasOnline = app.network.online.value
            app.network.online.collect { on ->
                if (on && !wasOnline) reconnect()
                wasOnline = on
            }
        }
        // Hesap değişince eski hesabın kanalı bırakılır
        app.appScope.launch {
            app.account.user.map { it?.uid }.distinctUntilChanged().drop(1).collect {
                reconnect()
                app.fcm.off()
                InstantService.sync(app.context)
            }
        }
        app.appScope.launch { for (x in inboxSignals) checkInbox() }
        app.appScope.launch {
            var backoff = 5_000L
            var since: String? = null
            var sinceTopic: String? = null
            while (true) {
                // Giriş yapılana ve ilk arkadaş eklenene kadar bağlantı yok
                combine(app.account.user, friendsChanged) { _, _ -> app.account.available && app.account.signedIn && hasFriends() }.first { it }
                // İnternet yokken boşuna deneme (gelince hemen; ağ bilgisi yanlışsa 10 dk'da bir yine de)
                if (!app.network.online.value) withTimeoutOrNull(600_000) { app.network.online.first { it } }
                val topic = myTopic(app.account.uid ?: continue)
                if (topic != sinceTopic) { since = null; sinceTopic = topic }
                val opened = SystemClock.elapsedRealtime()
                val err = runCatching { listen(topic, since) { id -> since = id } }.exceptionOrNull()
                // Uzun süre bağlı kaldıysa hemen yeniden bağlan; sık kopuyorsa giderek seyrek dene
                backoff = if (SystemClock.elapsedRealtime() - opened > 60_000) 3_000L else (backoff * 2).coerceAtMost(120_000L)
                if (quickRetry) { quickRetry = false; backoff = 1_000L }
                // Sınır dolduysa ısrar etme: tekrar tekrar deneyen adres bir süre engellenebiliyor
                delay(if (err is Limited) LIMITED_MS else backoff)
            }
        }
    }

    private class Limited : Exception("ntfy 429")

    private suspend fun listen(topic: String, since: String?, onId: (String) -> Unit) = withContext(Dispatchers.IO) {
        // Kopukken kaçanlar: son alınan mesajdan beri (ya da son 1 dk)
        val url = "$SERVER/$topic/json?since=${since ?: "1m"}"
        val req = Request.Builder().url(url).build()
        val call = stream.newCall(req)
        current = call
        call.execute().use { r ->
            if (r.code == 429) throw Limited()
            if (!r.isSuccessful) error("ntfy ${r.code}")
            val src = r.body?.source() ?: return@use
            while (true) {
                val line = src.readUtf8Line() ?: break
                if (line.isBlank()) continue
                val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                if (o.optString("event") != "message") continue
                o.optString("id").takeIf { it.isNotEmpty() }?.let(onId)
                // Eski (1 dk'dan eski) sinyalle boşuna uyanma
                val ageSec = System.currentTimeMillis() / 1000 - o.optLong("time", 0L)
                if (ageSec > 90) continue
                val kind = o.optString("message")
                withContext(Dispatchers.Main) { handle(kind) }
            }
        }
    }

    /** Tek kişilik kuyruk: bakılırken gelen sinyal kaybolmaz, arkasından bir kez daha bakılır. */
    private val inboxSignals = Channel<Unit>(Channel.CONFLATED)

    private suspend fun checkInbox() {
        runCatching { FriendInbox.check(app.context) }
        // Bakıldı: arkada iş yoksa telefon uykusuna dönsün
        if (inboxSignals.isEmpty) runCatching { wake?.release() }
        delay(2_000)
    }

    private val wake by lazy {
        app.context.getSystemService(android.os.PowerManager::class.java)
            ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "adt:push")?.apply { setReferenceCounted(false) }
    }

    private fun handle(kind: String) {
        when (kind) {
            // Birlikte dinlemiyorsam bu sinyalin işi yok, telefonu uyandırmasın
            LIVE -> if (app.listen.session.value != null) {
                runCatching { wake?.acquire(20_000) }
                app.listen.wake()
            }
            // Telefon uyurken geldiyse, bildirimi gösterecek kadar (en fazla 20 sn) uyanık kal
            INBOX -> {
                runCatching { wake?.acquire(20_000) }
                inboxSignals.trySend(Unit)
            }
        }
    }
}
