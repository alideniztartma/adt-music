package com.alideniz.adtmusic.data.cloud

import android.content.Context
import com.alideniz.adtmusic.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
 * - Uygulama açıkken ya da müzik çalarken (süreç ayaktayken) bağlantı açık durur: davetler ve
 *   birlikte dinleme değişiklikleri saniyeler içinde gelir. Uygulama tamamen kapalıysa eski yol
 *   (WorkManager, ~15 dk) devam eder.
 * - ntfy.sh ulaşılamazsa hiçbir şey bozulmaz; her şey eskisi gibi yoklamayla çalışır.
 */
class Push(private val app: AppContainer) {

    companion object {
        const val INBOX = "i"
        const val LIVE = "l"
        private const val SERVER = "https://ntfy.sh"
        private val TOPIC = Regex("^adtm[A-Za-z0-9]{24}$")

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

    /** Kanal adımı, henüz yazmadığım arkadaşlıklara yazar (her arkadaşlık için bir kez). */
    suspend fun publish(pairs: List<String>) {
        val uid = app.account.uid ?: return
        val topic = myTopic(uid)
        val doneKey = "done_${uid}_$topic"
        val done = (prefs.getString(doneKey, "") ?: "").split('|').filter { it.isNotEmpty() }.toMutableSet()
        val todo = pairs.filter { it !in done }
        if (todo.isEmpty()) return
        for (p in todo) {
            runCatching { app.social.writePushTopic(p, topic) }.onSuccess { done += p }
        }
        prefs.edit().putString(doneKey, done.joinToString("|")).apply()
    }

    private data class Cached(val topic: String?, val at: Long)
    private val topics = ConcurrentHashMap<String, Cached>()
    private val lastPing = ConcurrentHashMap<String, Long>()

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
     * Arkadaşın uygulamasını uyandırır ("şimdi bak"). Aynı türde sinyal en sık [minGapMs]'de bir gider
     * (ntfy'nin ücretsiz sınırı için); arada kalanları yoklama zaten yakalar. Hata sessizce yutulur.
     */
    fun ping(pair: String, friendUid: String, kind: String, minGapMs: Long = 2_500) {
        if (!app.account.signedIn) return
        val key = "$friendUid|$kind"
        val now = System.currentTimeMillis()
        if (now - (lastPing[key] ?: 0L) < minGapMs) return
        lastPing[key] = now
        app.appScope.launch {
            val topic = topicOf(pair, friendUid) ?: return@launch
            runCatching {
                withContext(Dispatchers.IO) {
                    val req = Request.Builder().url("$SERVER/$topic")
                                                .post(kind.toRequestBody("text/plain".toMediaType()))
                        .build()
                    app.httpClient.newCall(req).execute().close()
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
        app.appScope.launch {
            var backoff = 5_000L
            var since: String? = null
            while (true) {
                val uid = app.account.uid
                if (!app.account.available || !app.account.signedIn || uid == null) { delay(30_000); continue }
                val topic = myTopic(uid)
                val opened = System.currentTimeMillis()
                runCatching { listen(topic, since) { id -> since = id } }
                // Uzun süre bağlı kaldıysa hemen yeniden bağlan; sık kopuyorsa giderek seyrek dene
                backoff = if (System.currentTimeMillis() - opened > 60_000) 3_000L else (backoff * 2).coerceAtMost(120_000L)
                if (quickRetry) { quickRetry = false; backoff = 1_000L }
                delay(backoff)
            }
        }
    }

    private suspend fun listen(topic: String, since: String?, onId: (String) -> Unit) = withContext(Dispatchers.IO) {
        // Kopukken kaçanlar: son alınan mesajdan beri (ya da son 1 dk)
        val url = "$SERVER/$topic/json?since=${since ?: "1m"}"
        val req = Request.Builder().url(url).build()
        val call = stream.newCall(req)
        current = call
        call.execute().use { r ->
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

    private var lastInbox = 0L

    private val wake by lazy {
        app.context.getSystemService(android.os.PowerManager::class.java)
            ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "adt:push")?.apply { setReferenceCounted(false) }
    }

    private fun handle(kind: String) {
        // Telefon uyurken sinyal geldiyse, bildirimi gösterecek kadar (en fazla 20 sn) uyanık kal
        runCatching { wake?.acquire(20_000) }
        when (kind) {
            LIVE -> app.listen.wake()
            INBOX -> {
                val now = System.currentTimeMillis()
                if (now - lastInbox < 3_000) return
                lastInbox = now
                app.appScope.launch { runCatching { FriendInbox.check(app.context) } }
            }
        }
    }
}
