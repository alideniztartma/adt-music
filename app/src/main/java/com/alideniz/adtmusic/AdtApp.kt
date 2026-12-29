@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.alideniz.adtmusic.core.UsageFeature
import com.alideniz.adtmusic.data.LyricsRepository
import com.alideniz.adtmusic.data.NewPipeDownloader
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.YouTubeRepository
import com.alideniz.adtmusic.data.db.AdtDatabase
import com.alideniz.adtmusic.playback.AudioEffects
import com.alideniz.adtmusic.playback.DownloadTracker
import com.alideniz.adtmusic.playback.MediaStack
import com.alideniz.adtmusic.playback.PlayerConnection
import com.alideniz.adtmusic.playback.SleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okhttp3.Call
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.concurrent.TimeUnit

class AdtApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
        // Yalnızca "bir çökme oldu" diye sayılır; asıl işleyici (Android'in çökme ekranı) aynen çalışır
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { container.usage.crashed() }
            system?.uncaughtException(t, e)
        }
        // Zamanlanmış işler ilk ekranı bekletmesin
        container.appScope.launch(Dispatchers.Default) {
            runCatching { container.httpClient } // ilk istek beklemesin
            runCatching { com.alideniz.adtmusic.playback.Watcher.schedule(this@AdtApp) }
            runCatching { com.alideniz.adtmusic.data.cloud.FriendInbox.schedule(this@AdtApp) }
        }
        runCatching { container.fcm.start() }
        runCatching { container.push.start() }
    }

    companion object {
        lateinit var instance: AdtApp
            private set
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { container.httpClient }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.2).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("covers"))
                .maxSizeBytes(150L * 1024 * 1024)
                .build()
        }
        .crossfade(220)
        .respectCacheHeaders(false)
        .build()
}

/** Altta beliren kısa bildirim; istenirse bir eylem düğmesiyle. */
class UiMessage(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null)

/** Uygulama genelindeki tekil nesneler (basit, elle bağımlılık enjeksiyonu). */
class AppContainer(val context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    val settings = Settings(context)
    val network = com.alideniz.adtmusic.util.NetworkMonitor(context, appScope)

    /** Kurulumu (güvenlik sertifikaları) açılışı bekletir: ilk istekte ya da arka planda kurulur. */
    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
    /** İstemciyi kurdurmadan elden ele verilebilen hâli. */
    val http: Call.Factory = Call.Factory { httpClient.newCall(it) }

    /** İsteğe bağlı hesap (Firebase, sunucusuz) ve arkadaşla ortak liste (Blend). */
    val account = com.alideniz.adtmusic.data.cloud.Account(context, this)
    val blends = com.alideniz.adtmusic.data.cloud.Blends(context, this)
    val social = com.alideniz.adtmusic.data.cloud.Social(this)
    /** Profile eklenenler: favori şarkılar, kısa söz, renk. */
    val cards = com.alideniz.adtmusic.data.cloud.ProfileCards(this)
    val listen = com.alideniz.adtmusic.data.cloud.ListenTogether(this)
    /** Anlık uyandırma (ntfy.sh, ücretsiz): davetler ve birlikte dinleme saniyeler içinde gelsin. */
    val push = com.alideniz.adtmusic.data.cloud.Push(this)
    /** Uygulama kapalıyken uyandırma (Google bildirim servisi); kurulu değilse push tek başına sürer. */
    val fcm = com.alideniz.adtmusic.data.cloud.Fcm(this)

    /** İsimsiz kullanım sayıları (Ayarlar → Gizlilik'ten kapatılır). */
    val usage = com.alideniz.adtmusic.data.UsageStats(context, settings, account.api, { network.online.value }, appScope)

    val database: AdtDatabase = AdtDatabase.create(context)
    val dao = database.dao()

    /** Beğenilen şarkı kimlikleri; bütün ekranlar aynı akışı paylaşır. */
    val likedIds: StateFlow<Set<String>> = dao.likedIds()
        .map { it.toSet() }
        .stateIn(appScope, SharingStarted.Eagerly, emptySet())

    /** Kütüphane ekranlarının okuduğu listeler (son hâlleri bellekte durur). */
    val library = com.alideniz.adtmusic.data.LibraryFlows(dao, settings, appScope)

    /** Takip edilen sanatçı adları. */
    val followed: StateFlow<Set<String>> = dao.followedNames()
        .map { it.toSet() }
        .stateIn(appScope, SharingStarted.Eagerly, emptySet())

    /** YouTube sınırlamasına karşı geri çekilme ve durum bilgisi. */
    val guard = com.alideniz.adtmusic.data.StreamGuard()
    /** Testlerde ağsız bir taklidi konur. */
    var youtube = YouTubeRepository(com.alideniz.adtmusic.data.FastResolver(settings), guard)
        @androidx.annotation.VisibleForTesting set
    /** Hareketli kapaklar (ayardan açılır). Testlerde taklidi konur. */
    var clips = com.alideniz.adtmusic.data.Clips(context, guard)
        @androidx.annotation.VisibleForTesting set
    /** Testlerde ağsız bir taklidi konur. */
    var lyrics = LyricsRepository(http, dao, appScope, ::playingLength)
        @androidx.annotation.VisibleForTesting set
    /** Sözlerin Türkçesi (ayardan açılır). Testlerde taklidi konur. */
    var translator = com.alideniz.adtmusic.data.LyricsTranslator(context, http)
        @androidx.annotation.VisibleForTesting set
    val notWanted = com.alideniz.adtmusic.data.NotWanted(settings, appScope)
    /** Karaoke (vokali kıs). Kaydedilmez: uygulama yeniden açılınca şarkılar asıl hâliyle çalar. */
    val karaoke = kotlinx.coroutines.flow.MutableStateFlow(false)
    val listIdeas = com.alideniz.adtmusic.data.ListIdeas({ youtube.radio(it) }, notWanted::filter)
    val mixes = com.alideniz.adtmusic.data.Mixes(dao, youtube, notWanted)
    val homeCache = com.alideniz.adtmusic.data.HomeCache(java.io.File(context.filesDir, "home_feed.json"))
    val updater = com.alideniz.adtmusic.data.Updater(context, http, settings)
    val wiki = com.alideniz.adtmusic.data.Wiki(context, http)

    val dataUsage = com.alideniz.adtmusic.playback.DataUsage(context, settings)
    val media = MediaStack(context, settings, youtube, { httpClient }, dataUsage)
    /** Tahmin oyununun parçaları. Testlerde sessizi konur. */
    var guessSound: () -> com.alideniz.adtmusic.playback.GuessSound = { com.alideniz.adtmusic.playback.ExoGuessSound(context, media) }
        @androidx.annotation.VisibleForTesting set
    val downloads = DownloadTracker(context, media, settings, dao, appScope)
    val effects = AudioEffects(settings)
    val spectrum = com.alideniz.adtmusic.playback.Spectrum(context)
    /** Başka bir ekrandan aramaya gönderilen sorgu (ör. etiketler). */
    val pendingSearch = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val sleepTimer = SleepTimer(appScope)
    /** Seçilen şarkıyla çalan alarm. */
    val wake = com.alideniz.adtmusic.playback.WakeAlarm(context, settings)
    val player = PlayerConnection(context, appScope)

    /** Çalan şarkının gerçek süresi (sn); süre birkaç saniye içinde belli olmazsa ya da başka şarkı çalıyorsa 0. */
    private suspend fun playingLength(songId: String): Long {
        repeat(8) {
            if (player.state.value.current?.id != songId) return 0L
            kotlinx.coroutines.delay(500) // ilk bakışta önceki şarkının süresi kalmış olabilir
            val ms = player.progress.value.duration
            if (ms > 0 && player.state.value.current?.id == songId) return (ms + 500) / 1000
        }
        return 0L
    }
    /** Şu an çalan ve müzik özeti: yalnızca arkadaşların gördüğü canlı profil bilgisi. */
    val live = com.alideniz.adtmusic.data.cloud.ProfileLive(this)

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    /** Kullanıcıya gösterilecek kısa bildirimler (hata, "listeye eklendi" vb.). */
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    /** Yeni kazanılan rozetleri bulur ve kutlar. */
    suspend fun checkBadges(announce: Boolean = true) {
        val done = downloads.states.value.count { it.value.state == com.alideniz.adtmusic.playback.DlState.DONE }
        val badges = runCatching { com.alideniz.adtmusic.data.Insights.badges(dao, done) }.getOrNull() ?: return
        val known = settings.unlockedBadges.value.split(",").filter { it.isNotBlank() }.toSet()
        val now = badges.filter { it.unlocked }.map { it.id }.toSet()
        val fresh = badges.filter { it.unlocked && it.id !in known }
        if (now != known) settings.unlockedBadges.set(now.joinToString(","))
        cards.badgesChanged()
        // İlk açılışta eski başarımları tek tek duyurma
        if (announce && known.isNotEmpty()) fresh.take(2).forEach { toast("${it.icon} Yeni rozet: ${it.title}") }
        else if (announce && known.isEmpty() && fresh.size == 1) toast("${fresh.first().icon} Yeni rozet: ${fresh.first().title}")
    }

    /** İçerik ülkesini değiştirir (trendler ve öneriler o ülkeye göre gelir). */
    fun setCountry(code: String) {
        settings.contentCountry.set(code)
        NewPipe.setupLocalization(Localization("tr", "TR"), ContentCountry(code))
    }

    fun toast(message: String) {
        mainHandler.post { _messages.tryEmit(UiMessage(message)) }
    }

    /** Geri alınabilir işlemler için: "Sıradan çıkarıldı · GERİ AL". */
    fun toastUndo(message: String, undo: () -> Unit) = toastAction(message, "Geri al", undo)

    fun toastAction(message: String, label: String, action: () -> Unit) {
        mainHandler.post { _messages.tryEmit(UiMessage(message, label, action)) }
    }

    /** Şarkıları geçmişten, "Tekrar dinle"den ve istatistiklerden çıkarır; beğeni ve listeler kalır. */
    fun forgetPlays(songs: List<com.alideniz.adtmusic.data.Song>) {
        val ids = songs.map { it.id }.distinct()
        appScope.launch {
            val removed = dao.forgetPlays(ids)
            com.alideniz.adtmusic.data.cloud.HistorySync.markForgotten(this@AppContainer, ids)
            toastUndo(if (ids.size == 1) "Geçmişten çıkarıldı: ${songs.first().title}" else "${ids.size} şarkı geçmişten çıkarıldı") {
                appScope.launch {
                    com.alideniz.adtmusic.data.cloud.HistorySync.unforget(this@AppContainer, ids)
                    dao.restorePlays(removed)
                }
            }
        }
    }

    val importer = com.alideniz.adtmusic.data.ListImport(this)
    val offlineLists = com.alideniz.adtmusic.playback.OfflineLists(settings, dao, downloads)

    /** Hangi özelliğin kullanıldığı buradan sayılır; sayfa ve panel olanlar AdtRoot'ta. */
    private fun watchUsage() {
        usage.standingFeatures = {
            buildList {
                if (wake.plan.value?.on == true) add(UsageFeature.ALARM)
                if (settings.eqEnabled.value) add(UsageFeature.EQ)
                if (settings.liveCover.value != "off") add(UsageFeature.LIVE_COVER)
                if (settings.lyricsTranslate.value) add(UsageFeature.TRANSLATE)
                if (settings.playbackSpeed.value != 1f || settings.pitchSemitones.value != 0f) add(UsageFeature.SPEED)
                if (account.signedIn) add(UsageFeature.ACCOUNT)
            }
        }
        appScope.launch { karaoke.collect { if (it) usage.feature(UsageFeature.KARAOKE) } }
        appScope.launch { sleepTimer.remaining.map { it != null }.distinctUntilChanged().collect { if (it) usage.feature(UsageFeature.SLEEP) } }
        appScope.launch { listen.session.map { it != null }.distinctUntilChanged().collect { if (it) usage.feature(UsageFeature.TOGETHER) } }
    }

    init {
        // Beğenilenleri otomatik indir (ayar açıksa): yeni beğenilen şarkıyı yakala.
        appScope.launch {
            var previous: Set<String>? = null
            dao.likedIds().collect { list ->
                val now = list.toSet()
                val prev = previous
                previous = now
                if (prev == null || !settings.autoDownloadLiked.value) return@collect
                (now - prev).forEach { id ->
                    dao.song(id)?.let { downloads.download(it.toSong()) }
                }
            }
        }
        offlineLists.start(appScope)
        watchUsage()
        NewPipe.init(
            NewPipeDownloader(http),
            Localization("tr", "TR"),
            ContentCountry(settings.contentCountry.value),
        )
    }
}

val Context.container: AppContainer get() = (applicationContext as AdtApp).container
