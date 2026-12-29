package com.alideniz.adtmusic.data.cloud

import android.content.Context
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.BuildConfig
import com.alideniz.adtmusic.container
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Uygulama kapalıyken de anında bildirim: Google'ın bildirim servisi (FCM) telefonu uyandırır, uygulama
 * ne geldiğini Firestore'dan kendisi okur. Sürekli açık bağlantı ve duran bildirim gerekmez.
 *
 * - Gönderen, repodaki `push/worker.js` aracısına yalnızca arkadaşının kimliğini söyler. Bildirimin içinde
 *   ad, mesaj ya da şarkı yoktur. Servis anahtarı yalnızca aracıdadır, uygulamada yoktur.
 * - Bu telefonun jetonu her kabul edilmiş arkadaşlık için `friends/{pair}/live/fcm_{uid}` belgesinde durur:
 *   kurallar yalnızca o arkadaşa okutur, tek başına kimseye bir şey göndertmez.
 * - Aracının adresi `push/ayar.json` dosyasından gelir. Boşsa, ulaşılamazsa ya da telefonda Google hizmetleri
 *   yoksa her şey eskisi gibi çalışır ([Push] ve ~15 dk'lık denetim).
 */
class Fcm(private val app: AppContainer) {

    data class Config(val url: String, val appId: String, val sender: String, val key: String)

    companion object {
        private const val CONFIG_URL = "https://raw.githubusercontent.com/alideniztartma/adt-music/main/push/ayar.json"
        private val WORKER = Regex("^https://[a-z0-9-]+(\\.[a-z0-9-]+)*\\.workers\\.dev/?$")
        private val APP_ID = Regex("^1:\\d+:android:[0-9a-f]+$")
        private const val RENEW_MS = 14 * 86_400_000L
        private const val DEVICE_MS = 60 * 86_400_000L
        private const val MAX_DEVICES = 5

        /** Eksik ya da tanınmayan ayar "kurulu değil" sayılır: oturum jetonu başka bir adrese gitmesin. */
        fun parse(json: String?, defaultKey: String): Config? = runCatching {
            val o = JSONObject(json ?: return null)
            val c = Config(o.optString("url").trimEnd('/'), o.optString("app"), o.optString("sender"), o.optString("key").ifBlank { defaultKey })
            c.takeIf { WORKER.matches(it.url) && APP_ID.matches(it.appId) && it.sender.isNotEmpty() && it.sender.all(Char::isDigit) }
        }.getOrNull()
    }

    private val prefs by lazy { app.context.getSharedPreferences("adt_fcm", Context.MODE_PRIVATE) }
    private val lock = Mutex()

    @Volatile private var config: Config? = null

    private val _active = MutableStateFlow(false)
    /** Bu telefon bildirimleri FCM ile alabiliyor (jetonu en az bir arkadaşına yazıldı). */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private fun readActive() = config != null && app.account.uid?.let { !prefs.getString("done_$it", null).isNullOrEmpty() } == true
    private fun changed() {
        val now = readActive()
        if (_active.value == now) return
        _active.value = now
        app.appScope.launch { InstantService.sync(app.context) }
    }

    /** Açılışta: son bilinen ayarla kurulur (ağ beklenmez). */
    fun start() {
        use(parse(prefs.getString("config", null) ?: BuildConfig.PUSH_CONFIG, BuildConfig.FIREBASE_API_KEY))
        _active.value = readActive()
    }

    private fun use(c: Config?) {
        if (c != null && FirebaseApp.getApps(app.context).isEmpty()) {
            runCatching {
                FirebaseApp.initializeApp(
                    app.context,
                    FirebaseOptions.Builder().setApplicationId(c.appId).setGcmSenderId(c.sender)
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).setApiKey(c.key).build(),
                )
            }
        }
        config = c
    }

    /** Uygulama açıldıkça: aracının adresi yeni kurulduysa ya da değiştiyse öğrenir. */
    fun refresh() {
        if (!app.account.signedIn) return
        val every = if (config == null) 3 * 3_600_000L else 24 * 3_600_000L
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("config_at", 0L) in 0 until every) return
        app.appScope.launch {
            val body = runCatching {
                withContext(Dispatchers.IO) {
                    app.httpClient.newCall(Request.Builder().url(CONFIG_URL).build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
                }
            }.getOrNull()?.takeIf { t -> t.length < 2_000 && runCatching { JSONObject(t) }.isSuccess } ?: return@launch
            prefs.edit().putString("config", body).putLong("config_at", now).apply()
            val fresh = parse(body, BuildConfig.FIREBASE_API_KEY)
            if (fresh == config) return@launch
            absent.clear()
            use(fresh)
            changed()
            if (fresh != null) register()
        }
    }

    /** Jetonu arkadaşlıklara yazar (gerekiyorsa). */
    suspend fun register() {
        if (config == null || !app.account.signedIn) return
        runCatching { app.social.friendships() }.onSuccess { list -> publish(list.filter { it.accepted }.map { it.id }) }
    }

    /** Her arkadaşlık için bir kez; jeton değişince ve iki haftada bir yenilenir. */
    suspend fun publish(pairs: List<String>) = lock.withLock {
        val uid = app.account.uid
        if (config == null || uid == null || pairs.isEmpty() || !app.settings.instantAlways.value || !InstantService.canNotify(app.context)) return@withLock
        // Google hizmetleri yoksa ya da ulaşılamazsa burada kalır, eski yol sürer
        val token = runCatching { withTimeout(20_000) { fetchToken() } }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withLock
        val now = System.currentTimeMillis()
        val stamp = "${token.hashCode()}"
        val same = prefs.getString("stamp_$uid", null) == stamp && now - prefs.getLong("at_$uid", 0L) in 0 until RENEW_MS
        val done = if (same) (prefs.getString("done_$uid", "") ?: "").split('|').filter { it.isNotEmpty() }.toMutableSet() else mutableSetOf()
        val todo = pairs.filter { it !in done }
        if (todo.isEmpty()) return@withLock
        for (p in todo) runCatching { app.social.writeDevice(p, device(), token, now - DEVICE_MS, MAX_DEVICES) }.onSuccess { done += p }
        if (done.isEmpty()) return@withLock
        prefs.edit().putString("stamp_$uid", stamp).putString("done_$uid", done.joinToString("|"))
            .apply { if (!same) putLong("at_$uid", now) }.apply()
        changed()
    }

    /** Bu telefonun rastgele adı: aynı hesap iki telefonda açıksa ikisi de uyanır. */
    private fun device(): String = prefs.getString("device", null) ?: Push.newTopic().takeLast(12).let { "d$it" }.also { prefs.edit().putString("device", it).apply() }

    private suspend fun fetchToken(): String = FirebaseMessaging.getInstance().token.result()

    /** Ayar kapandı ya da hesaptan çıkıldı: jeton Google'da iptal edilir, eski jetona gönderilen bir yere varmaz. */
    suspend fun off() = lock.withLock {
        val had = prefs.all.keys.any { it.startsWith("done_") }
        prefs.edit().apply { prefs.all.keys.filter { it.startsWith("done_") || it.startsWith("stamp_") || it.startsWith("at_") }.forEach(::remove) }.apply()
        changed()
        if (had) runCatching { withTimeout(20_000) { FirebaseMessaging.getInstance().deleteToken().result() } }
        Unit
    }

    suspend fun settingChanged() = if (app.settings.instantAlways.value) register() else off()

    /** Google jetonu yeniledi. */
    fun tokenChanged() { app.appScope.launch { register() } }

    /** Cihazı olmayan (eski sürüm, ayarı kapalı) arkadaş için bir süre aracıya sorulmaz. */
    private val absent = ConcurrentHashMap<String, Long>()

    /** Arkadaşı uyandırır. false: eski yoldan (ntfy) haber verilmeli. */
    suspend fun wake(friendUid: String): Boolean {
        val c = config ?: return false
        val now = System.currentTimeMillis()
        absent[friendUid]?.let { if (now - it in 0 until 10 * 60_000L) return false }
        val code = runCatching {
            val token = app.account.token()
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url(c.url).header("Authorization", "Bearer $token")
                    .post(JSONObject().put("to", friendUid).toString().toRequestBody("application/json".toMediaType())).build()
                app.httpClient.newCall(req).execute().use { it.code }
            }
        }.getOrDefault(0)
        if (code == 404) absent[friendUid] = now else absent.remove(friendUid)
        return code == 200
    }
}

private suspend fun <T> Task<T>.result(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { t ->
        val e = t.exception
        when {
            t.isCanceled -> c.cancel()
            e != null -> c.resumeWithException(e)
            else -> c.resume(t.result)
        }
    }
}

/** Google telefonu uyandırınca: gönderen arkadaştan ne geldiğine bakar, bildirimi gösterir. */
class FcmService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["k"] != "i") return
        val app = applicationContext.container
        if (!app.settings.instantAlways.value) return
        val from = message.data["f"]?.takeIf { f -> f.length in 6..128 && f.all { it.isLetterOrDigit() || it == '-' } }
        // Android bu iş bitene kadar süreci ayakta tutar (yaklaşık 20 sn)
        runBlocking { withTimeoutOrNull(18_000) { runCatching { FriendInbox.check(applicationContext, from) }.onFailure { if (it is CancellationException) throw it } } }
    }

    override fun onNewToken(token: String) = applicationContext.container.fcm.tokenChanged()
}
