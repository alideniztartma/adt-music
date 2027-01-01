@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.Util
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.LoadFailure
import com.alideniz.adtmusic.core.LongTracks
import com.alideniz.adtmusic.core.PlayOrder
import com.alideniz.adtmusic.core.RadioQueueGuard
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.HistoryEntity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Arka planda çalmayı yürüten servis. Bildirim, kilit ekranı, kulaklık tuşları,
 * Bluetooth ve Android Auto bu oturum üzerinden kontrol eder.
 */
class PlaybackService : MediaLibraryService() {

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val c by lazy { container }

    private var likedIds: Set<String> = emptySet()
    private var retriedFor: String? = null
    private var radioLoading = false
    private var playStartedAt = 0L
    private var currentId: String? = null
    /** Çalan şarkı kullanım sayılarına yazıldı mı: sıraya konunca değil, sesi gelince sayılır. */
    private var usageCounted = true
    private val searchResults = mutableMapOf<String, List<Song>>()

    /** Arabada gösterilen son listeler (en yenisi sonda): seçilen şarkının hangi listeden olduğu bunlardan anlaşılır. */
    private val shownLists = ArrayDeque<List<MediaItem>>()

    private fun remember(items: List<MediaItem>) {
        shownLists.removeAll { l -> l.size == items.size && l.firstOrNull()?.mediaId == items.firstOrNull()?.mediaId }
        shownLists.addLast(items)
        while (shownLists.size > 8) shownLists.removeFirst()
    }

    private val likeCommand = SessionCommand(CMD_LIKE, Bundle.EMPTY)
    private val normalizer = Normalizer()
    private val karaoke = Karaoke()

    private lateinit var crossfade: Crossfade
    private var callAudio: CallAudio? = null

    /** Kullanıcının çalmasını istediği an (duraklatılmamış). */
    private val wantsPlay = MutableStateFlow(false)

    /** Geçiş hesapları yalnızca ayar açıkken ve çalarken döner: kapalıyken işlemciyi hiç uyandırmaz. */
    private fun startFadeLoop() {
        scope.launch {
            combine(wantsPlay, c.settings.crossfadeSec.flow) { play, sec -> play to sec }.collectLatest { (play, sec) ->
                if (sec <= 0) { crossfade.reset(); return@collectLatest }
                while (play) {
                    crossfade.tick()
                    // Geçiş anına kadar yarım saniyede bir bakmak yeter (hazırlık 6 sn önceden başlar): pil harcamaz
                    delay(if (crossfade.waiting) 500 else 40)
                }
            }
        }
        scope.launch { c.sleepTimer.gain.collect { crossfade.setSleepGain(it) } }
    }

    /** Sıradaki şarkı beklemeden başlayabilir mi? İnternet yoksa ve şarkı cihazda değilse geçişe başlama. */
    private fun canCrossfade(): Boolean {
        // Birlikte dinlerken geçişi dinleten yapar; dinleyen erken geçerse kayar
        if (c.listen.following) return false
        if (c.sleepTimer.endingWithSong || player.repeatMode == Player.REPEAT_MODE_ONE || player.isCurrentMediaItemLive) return false
        val next = player.nextMediaItemIndex
        if (next == C.INDEX_UNSET || next == player.currentMediaItemIndex) return false
        return c.network.online.value || c.media.isFullyCached(player.getMediaItemAt(next).mediaId)
    }

    // ---- kulaklık hareketleri
    private var songsSinceBadgeCheck = 0
    private var tapCount = 0
    private var tapJob: Job? = null
    private var longPressHandled = false

    override fun onCreate() {
        super.onCreate()
        val audioSessionId = Util.generateAudioSessionIdV21(this)

        normalizer.enabled = c.settings.normalizeVolume.value

        player = ExoPlayer.Builder(this, renderersWith(karaoke, normalizer))
            .setMediaSourceFactory(mediaSources())
            .setAudioAttributes(musicAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(c.settings.pauseOnDisconnect.value)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    // Daha az veriyle daha erken başla: 0,8 sn ses tamponlanınca çal.
                    .setBufferDurationsMs(20_000, 60_000, 800, 1_500)
                    .build()
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        player.setAudioSessionId(audioSessionId)
        live = player
        player.skipSilenceEnabled = c.settings.skipSilence.value
        player.playbackParameters = PlaybackParameters(
            c.settings.playbackSpeed.value.coerceIn(0.25f, 3f),
            pitchOf(c.settings.pitchSemitones.value),
        )
        player.setShuffleOrder(AdtShuffleOrder(IntArray(0)))
        player.addListener(listener)
        callAudio = CallAudio(this, player, scope, musicAttributes).also { it.start() }
        val tailNormalizer = Normalizer()
        val tailKaraoke = Karaoke()
        crossfade = Crossfade(
            main = player,
            seconds = { c.settings.crossfadeSec.value },
            canAdvance = ::canCrossfade,
            createTail = {
                // Ses odağını asıl oynatıcı yönetir; ekolayzer aynı ses oturumunda ikisine de uygulanır
                ExoPlayer.Builder(this, renderersWith(tailKaraoke, tailNormalizer))
                    .setMediaSourceFactory(mediaSources())
                    .setAudioAttributes(musicAttributes, false)
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .build()
                    .also { it.setAudioSessionId(audioSessionId) }
            },
            onTailLoad = {
                tailNormalizer.enabled = normalizer.enabled
                tailKaraoke.enabled = karaoke.enabled
                tailNormalizer.copyFrom(normalizer)
            },
        )

        c.effects.attach(audioSessionId)
        c.spectrum.setSession(audioSessionId)
        c.sleepTimer.attach(player)

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, player, callback)
            .setSessionActivity(openApp)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("adt_playback")
                .setChannelName(R.string.playback_channel)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) }
        )

        scope.launch { c.settings.skipSilence.flow.collect { player.skipSilenceEnabled = it } }
        scope.launch { c.settings.pauseOnDisconnect.flow.collect { player.setHandleAudioBecomingNoisy(it) } }
        scope.launch { c.network.online.collect { if (it) onNetworkBack() } }
        scope.launch { trackPosition() }
        scope.launch { c.settings.normalizeVolume.flow.collect { normalizer.enabled = it } }
        scope.launch { c.karaoke.collect { karaoke.enabled = it } }
        startFadeLoop()
        scope.launch {
            // Art arda gelen değişiklikler (şarkı + çalma durumu) tek yenilemede birleşir
            widget.collectLatest { delay(150); NowPlayingWidget.push(this@PlaybackService, it ?: return@collectLatest) }
        }
        scope.launch {
            c.dao.likedIds().collect {
                likedIds = it.toSet()
                updateNotificationButtons()
                updateWidget()
            }
        }
    }

    private val widget = MutableStateFlow<WidgetState?>(null)

    private fun updateWidget(playing: Boolean = player.isPlaying) {
        val song = player.currentMediaItem?.toSong() ?: return
        widget.value = WidgetState(song, playing, song.id in likedIds)
    }

    private val musicAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private fun mediaSources() = DefaultMediaSourceFactory(c.media.playerDataSourceFactory())
        .setLoadErrorHandlingPolicy(AdtLoadErrorPolicy())

    private fun renderersWith(vararg processors: AudioProcessor) = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(false)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(*processors))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val stopped = player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE
        if (!player.playWhenReady || player.mediaItemCount == 0 || stopped) {
            saveQueue()
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { c.dataUsage.flush() }
        flushPlayTime()
        saveQueue()
        widget.value?.let { last -> c.appScope.launch { NowPlayingWidget.push(applicationContext, last.copy(playing = false)) } }
        c.sleepTimer.detach()
        c.effects.release()
        crossfade.release()
        callAudio?.release()
        session.release()
        player.removeListener(listener)
        if (live === player) live = null
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------ dinleyici

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            crossfade.onTransition(auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            normalizer.newTrack()
            karaoke.newTrack()
            flushPlayTime()
            retriedFor = null
            if (mediaItem == null) return
            currentId = mediaItem.mediaId
            usageCounted = false
            if (player.isPlaying) { playStartedAt = SystemClock.elapsedRealtime(); countUsage() }
            val song = mediaItem.toSong()
            // Kuyruk değişti ama çalma başlamadıysa (ör. açılışta kaldığın yeri geri yükleme) dinlenmiş sayma
            val countPlay = !(reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && !player.playWhenReady)
            record {
                c.dao.ensureSong(song)
                if (countPlay && !c.settings.pauseHistory.value) {
                    val now = System.currentTimeMillis()
                    c.dao.markPlayed(song.id, now)
                    c.dao.insertHistory(HistoryEntity(songId = song.id, playedAt = now))
                    // Hesap açıksa dinleme öbür cihaza da geçsin (en fazla 2 dakikada bir eşitlenir)
                    if (c.account.signedIn) c.appScope.launch { c.account.autoSync() }
                }
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && player.shuffleModeEnabled) shuffleFromCurrent()
            if (skipIfOffline(mediaItem.mediaId, reason)) return
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) resumeLongTrack(mediaItem.mediaId, song.durationSec)
            updateNotificationButtons()
            updateWidget()
            saveQueue()
            maybeExtendWithRadio()
            preloadSoon()
            songsSinceBadgeCheck++
            if (songsSinceBadgeCheck >= 3) {
                songsSinceBadgeCheck = 0
                scope.launch { delay(5000); c.checkBadges() }
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // Sıraya ekleme/çıkarma: yeni "sıradaki"yi hazırla ve sırayı kaydet
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) { preloadSoon(); saveSoon() }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (player.mediaItemCount == 0) return
            if (shuffleModeEnabled) shuffleFromCurrent()
            preloadSoon(); saveSoon()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            c.settings.lastRepeat.set(repeatMode)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            wantsPlay.value = playWhenReady
            crossfade.onPlayWhenReady(playWhenReady)
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) crossfade.reset()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                lastPositionSave = 0
                // Geri/ileri sarma aynı parçadaysa eski konumun sesi ikinci oynatıcıda kalmasın.
                if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex) crossfade.onSeek()
            }
            // Uzun kayıttan başka şarkıya geçildi: kalınan yer kaybolmasın
            val left = oldPosition.mediaItem
            if (left != null && left.mediaId != newPosition.mediaItem?.mediaId) rememberLongTrack(left, oldPosition.positionMs)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // Tamponlanırken düğme titremesin: çalmak isteniyorsa "çalıyor" say
            updateWidget(isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING))
            if (isPlaying) {
                failStreak = 0
                playStartedAt = SystemClock.elapsedRealtime()
                countUsage()
            } else {
                flushPlayTime()
                saveQueue()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // Uyku zamanlayıcısı "şarkı bitince" ise sırayı uzatıp yeniden başlatma
            if (playbackState == Player.STATE_ENDED && !c.sleepTimer.endingWithSong) maybeExtendWithRadio(force = true)
            if (playbackState == Player.STATE_BUFFERING) explainIfOffline()
        }

        override fun onPlayerError(error: PlaybackException) {
            handleError(error)
        }
    }

    /** Karışık çalma çalan şarkıdan başlar ve listenin tamamını dolaşır. */
    private fun shuffleFromCurrent() {
        val n = player.mediaItemCount
        if (n > 1) player.setShuffleOrder(AdtShuffleOrder(PlayOrder.shuffledFrom(n, player.currentMediaItemIndex)))
    }

    // ------------------------------------------------------------ dinleme kaydı

    private val recordLock = Mutex()

    /**
     * Dinleme kayıtlarını veritabanına sırayla yazar. Sıra önemli: biten şarkının süresi yeni şarkının
     * kaydından önce işlenmeli (tek şarkı tekrarında süre yanlış dinlemeye yazılıyordu). Servis kapanırken
     * başlayan son yazma da yarım kalmasın diye uygulama kapsamında çalışır.
     */
    private fun record(block: suspend () -> Unit) {
        c.appScope.launch { recordLock.withLock { runCatching { block() } } }
    }

    private fun countUsage() {
        if (usageCounted) return
        usageCounted = true
        if (!c.settings.pauseHistory.value) c.usage.played()
    }

    private fun flushPlayTime() {
        val id = currentId ?: return
        if (playStartedAt <= 0) return
        val ms = SystemClock.elapsedRealtime() - playStartedAt
        playStartedAt = 0
        if (ms !in 1..6 * 3600_000L || c.settings.pauseHistory.value) return
        record {
            c.dao.addPlayTime(id, ms)
            c.dao.addListened(id, ms)
            c.usage.listened(ms)
        }
    }

    // ------------------------------------------------------------ hatalar ve internetsiz kalma

    /** Art arda açılamayan şarkı sayısı: hepsi başarısızsa sırayı sonuna kadar denemesin. */
    private var failStreak = 0
    private var waitingForNetwork = false

    private fun reopen(id: String, position: Long) {
        c.media.invalidate(id)
        player.seekTo(position)
        player.prepare()
    }

    private fun handleError(error: PlaybackException) {
        val id = player.currentMediaItem?.mediaId ?: return
        val position = player.currentPosition
        val kind = error.loadFailure()
        // Akış adresi eskimiş, akış değişmiş ya da çözücü takılmış olabilir: bir kez baştan açmayı dene.
        // (Kısa süreli kopmaları zaten yükleyici kendi içinde bekler, buraya düşmez.)
        val worthReopening = kind != LoadFailure.LIMITED && kind != LoadFailure.UNPLAYABLE && kind != LoadFailure.OFFLINE
        if (worthReopening && retriedFor != id) {
            retriedFor = id
            reopen(id, position)
            return
        }
        if (kind == LoadFailure.OFFLINE) {
            if (!player.playWhenReady) return
            waitingForNetwork = true
            // Ağ var görünüyor ama erişilemiyor (giriş isteyen Wi-Fi vb.): bir süre sonra kendiliğinden dene
            if (c.network.online.value) scheduleLimitRetry(id, position, 30_000)
            if (!jumpToPlayable()) c.toast("İnternet yok. Bağlanınca kaldığı yerden devam edecek.")
            return
        }
        // YouTube sınırladıysa (bot doğrulaması, 429 ya da yeniden çözümden sonra da 403):
        // sıradaki şarkılara geçip daha çok istek atmak yerine dur, bekle, sonra kendiliğinden dene.
        if (kind == LoadFailure.LIMITED || error.httpCode() == 403) {
            if (kind != LoadFailure.LIMITED) {
                c.guard.reportLimited("Akış sunucusu 403 verdi")
                c.youtube.resetSessionOnly()
            }
            c.usage.playbackError(limited = true)
            val waitMs = (c.guard.state.value.limitedUntil - System.currentTimeMillis()).coerceAtLeast(30_000)
            c.toast(
                "YouTube bu ağı kısa süreliğine sınırladı. ${(waitMs / 60_000).coerceAtLeast(1)} dk sonra kendiliğinden " +
                    "yeniden denenecek. İndirilenler çalmaya devam eder."
            )
            scheduleLimitRetry(id, position, waitMs)
            return
        }
        c.usage.playbackError(limited = false)
        failStreak++
        val goOn = player.hasNextMediaItem() && failStreak < 4
        val next = when {
            goOn -> " Sıradakine geçiliyor."
            failStreak >= 4 -> " Art arda birkaç şarkı açılamadı; biraz sonra tekrar dene."
            else -> ""
        }
        val http = error.httpCode()
        c.toast(if (http != null) "YouTube bu şarkıyı vermedi ($http).$next" else "Bu şarkı çalınamadı.$next")
        if (goOn) {
            player.seekToNextMediaItem()
            player.prepare()
        }
    }

    /** İnternet geldi: bağlantı yüzünden durmuş şarkıyı kaldığı yerden sürdür. */
    private fun onNetworkBack() {
        if (!waitingForNetwork) return
        waitingForNetwork = false
        if (player.playbackState != Player.STATE_IDLE || !player.playWhenReady) return
        retriedFor = null
        player.prepare()
    }

    /** İnternet yokken sıradaki, cihazda bulunan ilk şarkıya geçer. */
    private fun jumpToPlayable(): Boolean {
        val order = player.currentTimeline.playOrder(player.shuffleModeEnabled).toList()
        val next = PlayOrder.nextPlayable(order, player.currentMediaItemIndex) { c.media.isFullyCached(player.getMediaItemAt(it).mediaId) }
        if (next < 0) return false
        c.toast("İnternet yok: cihazındaki şarkılarla devam ediliyor")
        player.seekTo(next, 0)
        player.prepare()
        return true
    }

    /** Kendiliğinden geçilen şarkı internetsiz çalınamıyorsa çalınabilecek olana atlar. */
    private fun skipIfOffline(id: String, reason: Int): Boolean {
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || c.network.online.value || c.media.isFullyCached(id)) return false
        return jumpToPlayable()
    }

    private var explainJob: Job? = null

    /** İnternet yokken yükleniyorsa nedenini söyle; "Yükleniyor" yazısıyla baş başa bırakma. */
    private fun explainIfOffline() {
        if (c.network.online.value || !player.playWhenReady) return
        explainJob?.cancel()
        explainJob = scope.launch {
            delay(1_500)
            val id = player.currentMediaItem?.mediaId ?: return@launch
            if (player.playbackState == Player.STATE_BUFFERING && !c.network.online.value && !c.media.isFullyCached(id)) {
                c.toast("İnternet yok. Bağlanınca kendiliğinden çalacak.")
            }
        }
    }

    private var limitRetryJob: Job? = null

    /** Sınırlama bitince aynı şarkıyı kaldığı yerden bir kez daha dener. */
    private fun scheduleLimitRetry(id: String?, position: Long, waitMs: Long) {
        limitRetryJob?.cancel()
        limitRetryJob = scope.launch {
            delay(waitMs)
            // Kullanıcı bu arada duraklattıysa (playWhenReady=false) kendiliğinden çalmaya başlama
            if (player.currentMediaItem?.mediaId != id || player.isPlaying || !player.playWhenReady) return@launch
            retriedFor = null
            reopen(id ?: return@launch, position)
        }
    }

    private fun radioAllowed(): Boolean = RadioQueueGuard.allowed(
        autoplay = c.settings.autoplay.value,
        following = c.listen.following,
        backgroundAllowed = c.guard.backgroundAllowed,
        repeatOff = player.repeatMode == Player.REPEAT_MODE_OFF,
        endingWithSong = c.sleepTimer.endingWithSong,
    )

    /** Sıra bitmek üzereyken çalan şarkıya benzeyenleri ekler (otomatik radyo). */
    private fun maybeExtendWithRadio(force: Boolean = false) {
        if (radioLoading || !radioAllowed() || player.mediaItemCount == 0) return
        val remaining = RadioQueueGuard.remaining(
            player.currentTimeline.playOrder(player.shuffleModeEnabled), player.currentMediaItemIndex,
        ) ?: return
        if (!force && remaining > 2) return
        val seed = player.currentMediaItem?.mediaId ?: return
        val request = RadioQueueGuard(seed, (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId })
        radioLoading = true
        scope.launch {
            val found = try {
                c.notWanted.filter(c.youtube.radio(seed))
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                emptyList()
            } finally {
                radioLoading = false
            }
            val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
            // Ayarlar, birlikte dinleme, uyku süresi veya sıra bu sırada değişebilir.
            if (!radioAllowed()) return@launch
            if (!request.accepts(ids)) {
                // Eski yanıt beklerken yeni sıra bittiyse yeni sıranın isteği bloklanmış olabilir.
                if (player.playbackState == Player.STATE_ENDED && player.playWhenReady) maybeExtendWithRadio(force = true)
                return@launch
            }
            val existing = ids.toSet()
            val more = found.filter { it.id !in existing }.distinctBy { it.id }.take(15)
            if (more.isEmpty()) return@launch
            val wasEnded = player.playbackState == Player.STATE_ENDED
            val resume = RadioQueueGuard.shouldResume(wasEnded, player.playWhenReady, c.sleepTimer.endingWithSong)
            if (wasEnded && !resume) return@launch
            val endedIndex = player.currentMediaItemIndex
            player.addMediaItems(more.map { it.toMediaItem() })
            // Media3 ekleme sırasında zaten ilerlediyse ilk öneriyi ikinci kez atlama.
            if (resume && player.playWhenReady && player.currentMediaItemIndex == endedIndex && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    private var preloadJob: Job? = null

    /** Çalan şarkının kendi yüklemesiyle yarışmasın ve sıra art arda değişirken tekrarlanmasın diye biraz bekler. */
    private fun preloadSoon() {
        preloadJob?.cancel()
        preloadJob = scope.launch { delay(2_500); preloadUpcoming() }
    }

    private var saveJob: Job? = null

    private fun saveSoon() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(1_200); saveQueue() }
    }

    private var lastPositionSave = 0L

    /** Çalarken konumu birkaç saniyede bir saklar (süreç aniden ölürse kaldığın yer kaybolmasın). */
    private suspend fun trackPosition() {
        wantsPlay.collectLatest { play ->
            while (play) {
                val now = SystemClock.elapsedRealtime()
                val id = player.currentMediaItem?.mediaId
                if (id != null && player.isPlaying && now - lastPositionSave >= 8_000) {
                    lastPositionSave = now
                    retriedFor = null // bir süredir sorunsuz çalıyor: yeni bir hatada yine baştan açmayı dene
                    LastPosition.write(this, id, player.currentPosition)
                }
                delay(2_000)
            }
        }
    }

    private fun rememberLongTrack(item: MediaItem, positionMs: Long) {
        val store = c.settings.longPositions
        store.set(LongTracks.remember(store.value, item.mediaId, positionMs, item.toSong().durationSec))
    }

    /** Yarıda kalan uzun kayıt (konser, set, podcast) kaldığı yerden sürer; "Baştan" ile geri alınır. */
    private fun resumeLongTrack(id: String, durationSec: Long) {
        // Konumu başkası belirlediyse karışma: arkadaşını dinlemek, bir ana gitmek, kapanan sırayı geri yüklemek
        if (!LongTracks.isLong(durationSec) || c.listen.following || player.currentPosition > 1_000) return
        val at = LongTracks.position(c.settings.longPositions.value, id) ?: return
        player.seekTo(at)
        c.toastAction("Kaldığın yerden: ${com.alideniz.adtmusic.util.formatMs(at)}", "Baştan") {
            if (player.currentMediaItem?.mediaId == id) player.seekTo(0)
        }
    }

    /** Sıradaki şarkının adresini çözer ve başını önbelleğe alır. */
    private fun preloadUpcoming() {
        if (!c.settings.preloadNext.value) return
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return
        var index = player.currentMediaItemIndex
        // Yalnızca sıradaki tek şarkı: YouTube'a giden istekleri az tutar.
        if (!c.guard.backgroundAllowed) return
        index = timeline.getNextWindowIndex(index, player.repeatMode.let { if (it == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else it }, player.shuffleModeEnabled)
        if (index == C.INDEX_UNSET) return
        c.media.prefetch(player.getMediaItemAt(index).mediaId)
    }

    private fun saveQueue() {
        if (!::player.isInitialized || player.mediaItemCount == 0) return
        val start = (player.currentMediaItemIndex - 50).coerceAtLeast(0)
        val end = (start + 200).coerceAtMost(player.mediaItemCount)
        val songs = (start until end).map { player.getMediaItemAt(it).toSong() }
        c.settings.lastQueue.set(songs.toJson())
        c.settings.lastIndex.set(player.currentMediaItemIndex - start)
        c.settings.lastPosition.set(player.currentPosition.coerceAtLeast(0))
        LastPosition.write(this, songs[player.currentMediaItemIndex - start].id, player.currentPosition)
        player.currentMediaItem?.let { rememberLongTrack(it, player.currentPosition) }
        c.settings.lastShuffle.set(player.shuffleModeEnabled)
        c.settings.lastRepeat.set(player.repeatMode)
        c.settings.lastOrder.set(
            if (player.shuffleModeEnabled) PlayOrder.encode(PlayOrder.window(player.currentTimeline.playOrder(true), start, songs.size)) else ""
        )
    }

    /**
     * Karıştırma düzenini elle belirler. Denetleyicinin sıraya ekleme komutu henüz işlenmemişse
     * ([ready] false) kısa süre sonra yeniden dener.
     */
    private fun applyOrder(ready: () -> Boolean = { true }, order: () -> IntArray) {
        scope.launch {
            repeat(10) {
                if (ready()) {
                    val o = order()
                    if (PlayOrder.isValid(o, player.mediaItemCount)) {
                        player.setShuffleOrder(AdtShuffleOrder(o))
                        saveSoon()
                        return@launch
                    }
                }
                delay(60)
            }
        }
    }

    private fun toggleLikeCurrent() {
        val item = player.currentMediaItem ?: return
        val song = item.toSong()
        scope.launch {
            c.dao.ensureSong(song)
            val liked = song.id in likedIds
            c.dao.setLiked(song.id, if (liked) null else System.currentTimeMillis())
            c.toast(if (liked) "Beğenilenlerden çıkarıldı" else "Beğenildi ♥")
        }
    }

    private fun updateNotificationButtons() {
        if (!::session.isInitialized) return
        val id = player.currentMediaItem?.mediaId
        val liked = id != null && id in likedIds
        val like = CommandButton.Builder()
            .setDisplayName(if (liked) "Beğenmekten vazgeç" else "Beğen")
            .setIconResId(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
            .setSessionCommand(likeCommand)
            .build()
        session.setCustomLayout(ImmutableList.of(like))
    }

    // ------------------------------------------------------------ oturum geri çağrıları

    private val callback = object : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(likeCommand)
                .add(PLACE_NEXT)
                .add(SET_ORDER)
                .add(RESTORE_ORDER)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        /**
         * Kulaklık: 1 dokunuş çal/duraklat, 2 dokunuş sonraki, 3 dokunuş önceki,
         * uzun basış beğen.
         */
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            if (!c.settings.headsetGestures.value) return false
            // Bildirimdeki düğme de aynı tuş olarak gelir (Android 12 ve öncesi): beklemeden Media3 işlesin
            if (session.isMediaNotificationController(controllerInfo)) return false
            // Uygulama kapalıyken tuşa basıldı: sıra boş, son sırayı Media3 geri yükleyip çalsın
            if (player.mediaItemCount == 0) return false
            @Suppress("DEPRECATION")
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            val code = event.keyCode
            if (code != KeyEvent.KEYCODE_HEADSETHOOK && code != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) return false
            // Media3 yalnızca basma olayını buraya iletir, bırakma hiç gelmez: dokunuşlar basınca sayılır
            if (event.action != KeyEvent.ACTION_DOWN) return true
            if (event.repeatCount > 0) {
                tapJob?.cancel(); tapCount = 0
                if (!longPressHandled) { longPressHandled = true; toggleLikeCurrent() }
                return true
            }
            longPressHandled = false
            tapCount++
            tapJob?.cancel()
            tapJob = scope.launch {
                delay(420)
                val taps = tapCount
                tapCount = 0
                when (taps) {
                    1 -> if (player.playWhenReady && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED) player.pause() else {
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0) // biten sırada play() tek başına bir şey yapmaz
                        player.play()
                    }
                    2 -> player.seekToNextMediaItem()
                    else -> player.seekToPreviousMediaItem()
                }
            }
            return true
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            updateNotificationButtons()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == CMD_LIKE) {
                toggleLikeCurrent()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            when (customCommand.customAction) {
                PLACE_NEXT.customAction -> {
                    val at = args.getInt("at")
                    val id = args.getString("id")
                    applyOrder({ at < player.mediaItemCount && player.getMediaItemAt(at).mediaId == id }) {
                        PlayOrder.placeNext(player.currentTimeline.playOrder(true), player.currentMediaItemIndex, at, 1)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                SET_ORDER.customAction -> {
                    args.getIntArray("order")?.let { o -> applyOrder { o } }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                RESTORE_ORDER.customAction -> {
                    val o = PlayOrder.decode(c.settings.lastOrder.value)
                    if (o.isNotEmpty()) applyOrder { o }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.withPlayableUri() }.toMutableList())

        /**
         * Araba, saat ve asistan tek bir öğe gönderir: listeden seçilen şarkının kimliği ya da söylenen söz.
         * Şarkı, seçildiği listeyle birlikte çalınır; yoksa bitince liste sürmezdi. Uygulamanın kendi istekleri aynen geçer.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val one = mediaItems.singleOrNull()
            if (one == null || controller.packageName == packageName) {
                return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            }
            val spoken = one.requestMetadata.searchQuery
            return scope.future {
                if (spoken != null) {
                    val found = VoiceRequest(c).find(spoken) ?: throw UnsupportedOperationException("Bulunamadı")
                    player.shuffleModeEnabled = false
                    MediaSession.MediaItemsWithStartPosition(found.songs.map { it.toMediaItem() }, found.index, found.positionMs)
                } else {
                    val list = shownLists.lastOrNull { l -> l.any { it.mediaId == one.mediaId } }
                    if (list != null) {
                        player.shuffleModeEnabled = false
                        MediaSession.MediaItemsWithStartPosition(list, list.indexOfFirst { it.mediaId == one.mediaId }, 0)
                    } else {
                        val item = c.dao.song(one.mediaId)?.toSong()?.toMediaItem() ?: one.withPlayableUri()
                        MediaSession.MediaItemsWithStartPosition(listOf(item), 0, startPositionMs)
                    }
                }
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val songs = songsFromJson(c.settings.lastQueue.value)
            if (songs.isEmpty()) throw UnsupportedOperationException("Kayıtlı sıra yok")
            val index = c.settings.lastIndex.value.coerceIn(0, songs.size - 1)
            player.shuffleModeEnabled = c.settings.lastShuffle.value
            player.repeatMode = c.settings.lastRepeat.value.coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
            val order = PlayOrder.decode(c.settings.lastOrder.value)
            if (order.isNotEmpty()) applyOrder({ player.mediaItemCount == songs.size }) { order }
            MediaSession.MediaItemsWithStartPosition(
                songs.map { it.toMediaItem() },
                index,
                LastPosition.read(this@PlaybackService, songs[index].id, c.settings.lastPosition.value),
            )
        }

        // ---- Android Auto ve diğer medya tarayıcıları için kütüphane ağacı

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(browsableItem(ROOT, "ADT Music"), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            if (browser.packageName == "com.google.android.projection.gearhead") c.usage.feature(com.alideniz.adtmusic.core.UsageFeature.CAR)
            val items: List<MediaItem> = when {
                parentId == ROOT -> listOf(
                    browsableItem(NODE_LIKED, "Beğenilenler"),
                    browsableItem(NODE_RECENT, "Son dinlenenler"),
                    browsableItem(NODE_DOWNLOADS, "İndirilenler"),
                    browsableItem(NODE_PLAYLISTS, "Çalma listelerin"),
                    browsableItem(NODE_MIXES, "Karışımlar"),
                    browsableItem(NODE_TRENDING, "Trendler"),
                )
                parentId == NODE_LIKED -> c.dao.likedSongs().first().map { it.toSong().toMediaItem() }
                parentId == NODE_RECENT -> c.dao.recentSongs(50).first().map { it.toSong().toMediaItem() }
                parentId == NODE_DOWNLOADS -> {
                    val ids = c.downloads.states.value.filterValues { it.state == DlState.DONE }.keys.toList()
                    c.dao.songsByIds(ids).map { it.toSong().toMediaItem() }
                }
                parentId == NODE_PLAYLISTS -> c.dao.playlists().first().map {
                    browsableItem("$PREFIX_PLAYLIST${it.playlist.id}", it.playlist.name, "${it.songCount} şarkı", it.cover)
                }
                parentId.startsWith(PREFIX_PLAYLIST) -> {
                    val id = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull() ?: -1
                    c.dao.playlistSongsOnce(id).map { it.toSong().toMediaItem() }
                }
                parentId == NODE_MIXES -> com.alideniz.adtmusic.data.Mixes.MIXES.map { browsableItem("$PREFIX_MIX${it.kind}", it.title, it.subtitle) } +
                    com.alideniz.adtmusic.data.Mixes.SMART.map { browsableItem("$PREFIX_SMART${it.kind}", it.title, it.subtitle) }
                // Ağ yoksa boş dönsün, servis çökmesin
                parentId.startsWith(PREFIX_MIX) -> runCatching { c.mixes.mix(parentId.removePrefix(PREFIX_MIX)) }.getOrDefault(emptyList()).map { it.toMediaItem() }
                parentId.startsWith(PREFIX_SMART) -> runCatching { c.mixes.smart(parentId.removePrefix(PREFIX_SMART)) }.getOrDefault(emptyList()).map { it.toMediaItem() }
                parentId == NODE_TRENDING -> runCatching { c.youtube.trending() }.getOrDefault(emptyList())
                    .map { it.toMediaItem() }
                else -> emptyList()
            }
            if (items.any { it.mediaMetadata.isPlayable == true }) remember(items)
            val from = (page * pageSize).coerceAtMost(items.size)
            val to = (from + pageSize).coerceAtMost(items.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(from, to)), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val song = c.dao.song(mediaId)?.toSong()
            if (song != null) LibraryResult.ofItem(song.toMediaItem(), null)
            else LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            scope.launch {
                // Araba/saat aramasında ağ hatası servisi çökertmesin
                val songs = runCatching { c.youtube.searchSongs(query, 30) }.getOrDefault(emptyList())
                // Ağ hatasının boş sonucunu saklama (aynı arama sonra da hep boş dönmesin); önbellek sınırlı
                if (songs.isNotEmpty()) {
                    if (searchResults.size > 30) searchResults.clear()
                    searchResults[query] = songs
                }
                session.notifySearchResultChanged(browser, query, songs.size, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val songs = searchResults[query] ?: c.youtube.searchSongs(query, 30)
            remember(songs.map { it.toMediaItem() })
            val from = (page * pageSize).coerceAtMost(songs.size)
            val to = (from + pageSize).coerceAtMost(songs.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(songs.subList(from, to).map { it.toMediaItem() }), params)
        }
    }

    companion object {
        /** Aynı süreçteki gerçek oynatıcı: arayüz konumu buradan okur (yalnızca ana iş parçacığında). */
        var live: Player? = null
            private set
        const val CMD_LIKE = "adt.like"
        /** Karıştırma açıkken yeni eklenen şarkıyı gerçekten sıradaki yapar. */
        val PLACE_NEXT = SessionCommand("adt.place_next", Bundle.EMPTY)
        /** Karıştırma düzenini değiştirir (sürükle-bırak, geri al). */
        val SET_ORDER = SessionCommand("adt.set_order", Bundle.EMPTY)
        /** Son oturumun karıştırma düzenini geri yükler. */
        val RESTORE_ORDER = SessionCommand("adt.restore_order", Bundle.EMPTY)
        private const val ROOT = "root"
        private const val NODE_LIKED = "liked"
        private const val NODE_RECENT = "recent"
        private const val NODE_DOWNLOADS = "downloads"
        private const val NODE_PLAYLISTS = "playlists"
        private const val NODE_TRENDING = "trending"
        private const val NODE_MIXES = "mixes"
        private const val PREFIX_PLAYLIST = "pl:"
        private const val PREFIX_MIX = "mix:"
        private const val PREFIX_SMART = "smart:"
    }
}
