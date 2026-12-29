@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.PlayOrder
import com.alideniz.adtmusic.core.RadioQueueGuard
import com.alideniz.adtmusic.core.LivePosition
import com.alideniz.adtmusic.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

@Immutable
data class PlayerUiState(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val current: Song? = null,
    val index: Int = 0,
    val queue: List<Song> = emptyList(),
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    /** Kullanıcı çalmasını istiyor (yüklenirken de true): düğmede "duraklat" gösterilir. */
    val playWhenReady: Boolean = false,
    /** Sıradaki yerler, çalınış düzenine göre (karıştırma kapalıyken 0, 1, 2…). */
    val order: List<Int> = emptyList(),
    /** Hazır ancak ses odağı geçici olarak bastırılmış olabilir. */
    val isReady: Boolean = false,
) {
    /** Düğme ile togglePlay aynı çalma niyetini kullanır (ses odağı kesintisi dahil). */
    val active: Boolean get() = isPlaying || (playWhenReady && (isBuffering || isReady))
    /** Çalan şarkının çalma düzenindeki yeri. */
    val orderPosition: Int get() = order.indexOf(index)
    /** Gerçekten sırada olan şarkı (karıştırma açıkken de doğru). */
    val upNext: Song? get() = order.getOrNull(orderPosition + 1)?.let { queue.getOrNull(it) }.takeIf { orderPosition >= 0 }

    /** Ton kaydırma, yarım ton cinsinden. */
    val semitones: Float get() = semitonesOf(pitch)
}

@Immutable
data class Progress(
    val position: Long = 0,
    val duration: Long = 0,
    val buffered: Long = 0,
    /** Ölçüldüğü an ([System.nanoTime], ms); 0: bilinmiyor, ileri sayılmaz. */
    val at: Long = 0,
    /** Her gerçek sarmada ve şarkı değişiminde artar. */
    val seek: Int = 0,
) {
    val fraction: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
}

/**
 * Arayüzün çalma servisiyle konuştuğu nesne (MediaController sarmalayıcısı).
 * Bütün çağrılar ana iş parçacığında yapılmalıdır.
 */
class PlayerConnection(private val context: Context, private val scope: CoroutineScope) {

    private var controller: MediaController? = null
    private var connecting = false
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    /** Konum sıçradıkça (sarma, şarkı geçişi) artar: birlikte dinlemede dinleten bunu anında yayar. */
    private val _jumps = MutableStateFlow(0)
    val jumps: StateFlow<Int> = _jumps.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            // Oynatıcının kendi küçük düzeltmeleri sarma sayılmaz
            if (reason == Player.DISCONTINUITY_REASON_INTERNAL || reason == Player.DISCONTINUITY_REASON_SILENCE_SKIP) return
            seeks++
            seekAt = SystemClock.elapsedRealtime()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            refresh(events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED))
            // Kilit ekranı/bildirimde çalma durumunu değiştirmek de konumu hemen güncellesin.
            if (events.containsAny(Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)) tick()
            if (events.contains(Player.EVENT_POSITION_DISCONTINUITY)) _jumps.value++
        }
    }

    /** Birlikte dinlemede kaymayı yumuşakça kapatmak için hıza uygulanan geçici çarpan (1 = yok). */
    @Volatile private var syncFactor = 1f

    private var progressLoop = false
    private var seeks = 0
    private var seekAt = 0L
    private var staleSince = 0L
    private var renewedAt = 0L

    /** Arayüz ekranda mı: değilse ilerleme yoklanmaz (arka planda boşuna uyandırma olmasın). */
    val uiVisible = MutableStateFlow(false)

    /** Ekran arka plandayken bekler: anında bildirim süreci ayakta tutar, açık kalan sayfa boşuna sorgu yapmasın. */
    suspend fun awaitVisible() { uiVisible.first { it } }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        scope.launch {
            runCatching { newController() }.onSuccess { c ->
                controller = c
                c.addListener(listener)
                refresh(queueChanged = true)
                restoreIfEmpty(c)
                pending.toList().forEach { it(c) }
                pending.clear()
            }.onFailure {
                // Bağlanılamadı: biriken komutları bırak (bir sonraki dokunuşta yeniden denenir)
                pending.clear()
            }
            connecting = false
        }
        if (progressLoop) return
        progressLoop = true
        scope.launch {
            uiVisible.collectLatest { visible ->
                while (visible) {
                    // Bağlantı koptuysa ama servis çalıyorsa ekran yeniden bağlansın (dokunmayı beklemeden)
                    if (controller == null && PlaybackService.live != null) connect()
                    tick()
                    renewIfStale()
                    delay(if (_state.value.isPlaying) 200 else 600)
                }
            }
        }
    }

    /** Bağlanma cevapsız kalırsa vazgeçilir: yoksa "bağlanıyor" takılı kalır, ekran bir daha güncellenmezdi. */
    private suspend fun newController(): MediaController = kotlinx.coroutines.withTimeout(10_000) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        MediaController.Builder(context, token)
            // Servis kapanır/öldürülürse ölü controller'la kalma: bir sonraki komutta yeniden bağlan
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(c: MediaController) {
                    if (controller === c) {
                        c.removeListener(listener)
                        controller = null
                        _state.update { it.copy(connected = false, isPlaying = false, isBuffering = false, playWhenReady = false) }
                    }
                }
            })
            .buildAsync().await()
    }

    /**
     * Çalan konum doğrudan oynatıcıdan okunur. Controller konumu kendi tahmin eder: birkaç saniyede bir düzelttiği
     * için söz ileri geri oynayabiliyor, cevap bekleyen bir komut varken de olduğu yerde kalabiliyordu.
     * Sarmadan hemen sonra oynatıcı henüz eski yerdedir: o ara controller'ın bildiği yeni yer gösterilir.
     */
    private fun positionOf(c: MediaController): Long {
        val told = c.currentPosition
        val real = PlaybackService.live?.takeIf { it.currentMediaItem?.mediaId == c.currentMediaItem?.mediaId }?.currentPosition ?: return told
        return LivePosition.pick(told, real, SystemClock.elapsedRealtime() - seekAt)
    }

    /** Controller'ın bildiği şarkı ya da çalma durumu gerçekten uzun süre farklı kalırsa sessizce yeniden bağlanır. */
    private fun renewIfStale() {
        val c = controller ?: return
        val p = PlaybackService.live ?: return
        val now = SystemClock.elapsedRealtime()
        if (p.isPlaying == c.isPlaying && p.currentMediaItem?.mediaId == c.currentMediaItem?.mediaId) { staleSince = 0; return }
        if (staleSince == 0L) staleSince = now
        if (now - staleSince < 3_000 || now - renewedAt < 30_000 || connecting) return
        renewedAt = now
        connecting = true
        scope.launch {
            runCatching { newController() }.onSuccess { fresh ->
                // Önce yenisi bağlanır: eskisi bırakılınca servis kapanmasın
                controller = fresh
                c.removeListener(listener)
                fresh.addListener(listener)
                refresh(queueChanged = true)
                c.release()
                pending.toList().forEach { it(fresh) }
                pending.clear()
            }
            connecting = false
            if (controller == null && pending.isNotEmpty()) connect()
        }
    }

    private fun tick() {
        val c = controller ?: return
        val actualDuration = c.duration.takeIf { it > 0 }
        val bound = actualDuration ?: Long.MAX_VALUE
        _progress.value = Progress(
            at = System.nanoTime() / 1_000_000,
            seek = seeks,
            position = positionOf(c).coerceIn(0, bound),
            duration = actualDuration ?: ((_state.value.current?.durationSec ?: 0L).coerceAtLeast(0) * 1000L),
            buffered = c.bufferedPosition.coerceIn(0, bound),
        )
    }

    private fun restoreIfEmpty(c: MediaController) {
        val settings = context.container.settings
        if (c.mediaItemCount > 0 || !settings.resumeOnStart.value) return
        val songs = songsFromJson(settings.lastQueue.value)
        if (songs.isEmpty()) return
        val index = settings.lastIndex.value.coerceIn(0, songs.size - 1)
        c.shuffleModeEnabled = settings.lastShuffle.value
        c.repeatMode = settings.lastRepeat.value.coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
        c.setMediaItems(songs.map { it.toMediaItem() }, index, LastPosition.read(context, songs[index].id, settings.lastPosition.value))
        c.sendCustomCommand(PlaybackService.RESTORE_ORDER, Bundle.EMPTY)
        c.prepare()
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else {
            pending += block
            connect()
        }
    }

    private var queueCache: List<Song> = emptyList()
    private var orderCache: List<Int> = emptyList()

    /** Sıra yalnızca gerçekten değişince yeniden okunur: 200 şarkılık listeyi her olayda kopyalamak takılma yapar. */
    private fun refresh(queueChanged: Boolean = false) {
        val c = controller ?: return
        if (queueChanged || queueCache.size != c.mediaItemCount) {
            queueCache = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            orderCache = c.currentTimeline.playOrder(c.shuffleModeEnabled).toList()
        }
        _state.value = PlayerUiState(
            connected = true,
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            current = c.currentMediaItem?.toSong(),
            index = c.currentMediaItemIndex,
            queue = queueCache,
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem() || c.currentPosition > 3000,
            // Birlikte dinlerken yapılan küçük senkron düzeltmesi hız göstergesinde görünmesin
            speed = c.playbackParameters.speed / syncFactor,
            pitch = c.playbackParameters.pitch,
            playWhenReady = c.playWhenReady,
            order = orderCache,
            isReady = c.playbackState == Player.STATE_READY,
        )
    }

    /** Testler ve ekran görüntüleri için: oynatıcı bağlı olmadan arayüz durumu verir. */
    @androidx.annotation.VisibleForTesting
    fun showForTest(state: PlayerUiState, progress: Progress) {
        _state.value = state
        _progress.value = progress
    }

    // ------------------------------------------------------------ eylemler

    fun play(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false, positionMs: Long = 0) = withController { c ->
        if (songs.isNotEmpty()) startQueue(c, songs, startIndex, shuffle, positionMs)
    }

    private fun startQueue(c: MediaController, songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false, positionMs: Long = 0) {
        queueGeneration++
        keepQueue(c, songs.map { it.id })
        c.shuffleModeEnabled = shuffle
        val start = if (shuffle) songs.indices.random() else startIndex.coerceIn(0, songs.lastIndex)
        c.setMediaItems(songs.map { it.toMediaItem() }, start, positionMs.coerceAtLeast(0))
        c.prepare()
        c.play()
    }

    /** Şarkıyı belli bir saniyeden başlatır (ör. bir anıdan). */
    fun playAt(song: Song, positionMs: Long) = withController { c ->
        queueGeneration++
        keepQueue(c, listOf(song.id))
        c.setMediaItems(listOf(song.toMediaItem()), 0, positionMs.coerceAtLeast(0))
        c.prepare()
        c.play()
    }

    /** Tek bir şarkıyı başlatır ve ardından benzer şarkılarla radyoya devam eder. */
    fun playRadio(song: Song) = withController { c ->
        startQueue(c, listOf(song))
        // Controller bağlı değilse komutlar sıraya girer. Kimliği tam komut
        // uygulandığı anda al; eski bir radyo, daha yeni listeye eklenemesin.
        extendWithRadio(song, queueGeneration, RadioQueueGuard(song.id, listOf(song.id)))
    }

    private fun extendWithRadio(song: Song, generation: Long, request: RadioQueueGuard) {
        scope.launch {
            val more = try {
                context.container.run { notWanted.filter(youtube.radio(song.id)) }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                emptyList()
            }
            // Geç yanıt nedeniyle kopmuş servise yeniden bağlanma veya yeni sırayı uzatma.
            val c = controller ?: return@launch
            if (generation != queueGeneration || c.currentMediaItem?.mediaId != song.id ||
                context.container.listen.following) return@launch
            val ids = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
            if (!request.accepts(ids)) return@launch
            val existing = ids.toSet()
            val remaining = more.filter { it.id !in existing }.distinctBy { it.id }.take(25)
            if (remaining.isNotEmpty()) c.addMediaItems(remaining.map { it.toMediaItem() })
        }
    }

    /** [quiet]: şarkıyı arkadaş ekledi, bildirimini birlikte dinleme gösterir. */
    fun playNext(song: Song, quiet: Boolean = false) {
        // Arkadaşını dinliyorsan sıra onundur: şarkı onun sırasına gider
        if (!quiet && context.container.listen.offerToHost(listOf(song), next = true)) return
        insertNext(song, quiet)
    }

    private fun insertNext(song: Song, quiet: Boolean) = withController { c ->
        if (c.mediaItemCount == 0) {
            play(listOf(song)); return@withController
        }
        val at = c.currentMediaItemIndex + 1
        c.addMediaItem(at, song.toMediaItem())
        // Karıştırma açıkken yeni şarkı düzende rastgele yere düşer: gerçekten sıradaki yap
        if (c.shuffleModeEnabled) {
            c.sendCustomCommand(PlaybackService.PLACE_NEXT, Bundle().apply { putInt("at", at); putString("id", song.id) })
        }
        if (!quiet) context.container.toast("Sıradaki: ${song.title}")
    }

    fun addToQueue(songs: List<Song>, quiet: Boolean = false) {
        if (!quiet && context.container.listen.offerToHost(songs, next = false)) return
        append(songs, quiet)
    }

    private fun append(songs: List<Song>, quiet: Boolean) = withController { c ->
        if (c.mediaItemCount == 0) {
            play(songs); return@withController
        }
        c.addMediaItems(songs.map { it.toMediaItem() })
        if (!quiet) context.container.toast(if (songs.size == 1) "Sıraya eklendi" else "${songs.size} şarkı sıraya eklendi")
    }

    fun togglePlay() = withController { c ->
        // Yüklenirken de dokununca dursun (yalnızca isPlaying'e bakınca düğme işe yaramıyordu)
        val busy = c.playWhenReady && (c.playbackState == Player.STATE_READY || c.playbackState == Player.STATE_BUFFERING)
        if (busy) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.play()
        }
    }

    fun pause() = withController { it.pause() }
    fun resume() = withController { it.play() }
    /** Anlık çalma konumu (ms). Bağlı değilse 0. */
    fun positionMs(): Long = controller?.let(::positionOf) ?: 0L

    fun next() = withController { it.seekToNext() }
    fun previous() = withController { it.seekToPrevious() }
    fun seekTo(ms: Long) = withController { it.seekTo(ms) }
    fun seekBy(deltaMs: Long) = withController { it.seekTo((positionOf(it) + deltaMs).coerceAtLeast(0)) }
    fun skipTo(index: Int) = withController { if (index in 0 until it.mediaItemCount) { it.seekTo(index, 0); it.play() } }
    /** "Bir daha önerme": çalıyorsa sıradakine geçer, sırada bekliyorsa çıkarılır. */
    fun dropUnwanted(id: String) = withController { c ->
        if (c.currentMediaItem?.mediaId == id) { if (c.hasNextMediaItem()) c.seekToNextMediaItem() }
        for (i in c.mediaItemCount - 1 downTo 0) if (i != c.currentMediaItemIndex && c.getMediaItemAt(i).mediaId == id) c.removeMediaItem(i)
    }

    private fun itemsOf(c: Player): List<MediaItem> = (0 until c.mediaItemCount).map(c::getMediaItemAt)
    private fun liveOrder(c: Player): IntArray = c.currentTimeline.playOrder(c.shuffleModeEnabled)

    // Yeni bir liste açıldığında eski sıradan kalan Geri al dokunuşları artık o listeye uygulanamaz.
    private var queueGeneration = 0L

    /** Sıradan çıkarır; yanlışlıkla olduysa "Geri al" ile aynı yerine döner. */
    fun removeAt(index: Int, expectedId: String? = null) = withController { c ->
        if (index !in 0 until c.mediaItemCount) return@withController
        val before = itemsOf(c)
        val item = before[index]
        if (expectedId != null && item.mediaId != expectedId) return@withController
        if (index == c.currentMediaItemIndex) return@withController
        val order = liveOrder(c)
        val generation = queueGeneration
        val shuffle = c.shuffleModeEnabled
        val expected = before.filterIndexed { i, _ -> i != index }.map { it.mediaId }
        val expectedOrder = PlayOrder.afterRemoving(order, listOf(index))
        c.removeMediaItem(index)
        context.container.toastUndo("Sıradan çıkarıldı: ${item.mediaMetadata.title}") {
            withController { p ->
                if (generation != queueGeneration || shuffle != p.shuffleModeEnabled ||
                    !PlayOrder.canUndo(expected, itemsOf(p).map { it.mediaId }, expectedOrder, liveOrder(p))) {
                    context.container.toast("Sıra değişti; yeni sırayı korudum")
                    return@withController
                }
                p.addMediaItem(index, item)
                sendOrder(p, order.toList())
            }
        }
    }

    /** Listedeki şarkıyı tekrar eklemek yerine aynı öğeyi çalanın hemen arkasına taşır. */
    fun moveNext(index: Int, expectedId: String) = withController { c ->
        if (context.container.listen.following || index !in 0 until c.mediaItemCount ||
            c.getMediaItemAt(index).mediaId != expectedId) return@withController
        val current = c.currentMediaItemIndex
        if (index == current || current !in 0 until c.mediaItemCount) return@withController
        val title = c.getMediaItemAt(index).mediaMetadata.title ?: "Şarkı"
        if (c.shuffleModeEnabled) {
            sendOrder(c, PlayOrder.existingNext(liveOrder(c), current, index).toList())
        } else {
            val target = PlayOrder.nextIndex(current, index, c.mediaItemCount) ?: return@withController
            if (target != index) c.moveMediaItem(index, target)
        }
        context.container.toast("Sıradaki: $title")
    }

    /** Çalma düzeninde [from] konumundaki şarkıyı [to] konumuna taşır (sıra ekranı bu düzeni gösterir). */
    fun move(from: Int, to: Int) = withController { c ->
        val order = orderCache
        if (from !in order.indices || to !in order.indices || from == to) return@withController
        if (c.shuffleModeEnabled) sendOrder(c, PlayOrder.moved(order, from, to)) else c.moveMediaItem(from, to)
    }

    private fun sendOrder(c: MediaController, order: List<Int>) {
        if (c.shuffleModeEnabled) {
            c.sendCustomCommand(PlaybackService.SET_ORDER, Bundle().apply { putIntArray("order", order.toIntArray()) })
        }
    }

    /** Çalan şarkıdan sonra çalınacakların hepsini çıkarır (karıştırma açıkken de doğru olanları). */
    fun clearUpcoming() = withController { c ->
        val order = liveOrder(c)
        val pos = order.indexOf(c.currentMediaItemIndex)
        if (pos < 0 || pos >= order.size - 1) return@withController
        val before = itemsOf(c)
        val generation = queueGeneration
        val shuffle = c.shuffleModeEnabled
        val removed = order.drop(pos + 1).sorted()
        val expected = before.filterIndexed { i, _ -> i !in removed }.map { it.mediaId }
        val expectedOrder = PlayOrder.afterRemoving(order, removed)
        // Sondan başa sil: yerler kaymasın
        removed.asReversed().forEach { c.removeMediaItem(it) }
        context.container.toastUndo("${removed.size} şarkı sıradan çıkarıldı") {
            withController { p ->
                if (generation != queueGeneration || shuffle != p.shuffleModeEnabled ||
                    !PlayOrder.canUndo(expected, itemsOf(p).map { it.mediaId }, expectedOrder, liveOrder(p))) {
                    context.container.toast("Sıra değişti; yeni sırayı korudum")
                    return@withController
                }
                // Kalan şarkılara dokunma, yalnızca çıkarılanları asıl yerlerine geri koy.
                removed.forEach { p.addMediaItem(it, before[it]) }
                sendOrder(p, order.toList())
            }
        }
    }
    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    /** Hızı değiştirir; ton olduğu gibi kalır. */
    fun setSpeed(speed: Float) = setSpeedAndPitch(speed, _state.value.semitones)

    /** Tonu yarım ton cinsinden değiştirir; hız olduğu gibi kalır. */
    fun setSemitones(semitones: Float) = setSpeedAndPitch(_state.value.speed, semitones)

    /**
     * Birlikte dinlerken çalan şarkıdan sonra yalnızca dinletenin sıradaki şarkısı dursun: oynatıcı onu
     * önceden yükler ve şarkı bitince beklemeden geçer. [song] null ise sırada bir şey kalmaz.
     */
    fun setSyncNext(song: Song?) = withController { c ->
        if (c.mediaItemCount == 0) return@withController
        if (c.shuffleModeEnabled) c.shuffleModeEnabled = false
        if (c.repeatMode != Player.REPEAT_MODE_OFF) c.repeatMode = Player.REPEAT_MODE_OFF
        val at = c.currentMediaItemIndex + 1
        val after = c.mediaItemCount - at
        val same = if (song == null) after == 0 else after == 1 && c.getMediaItemAt(at).mediaId == song.id
        if (same) return@withController
        if (after > 0) c.removeMediaItems(at, c.mediaItemCount)
        if (song != null) c.addMediaItem(song.toMediaItem())
    }

    /**
     * Birlikte dinleme için: hızı ve tonu kalıcı ayarlara yazmadan uygular. [nudge], kaymayı
     * duyulmadan kapatmak için hıza eklenen küçük çarpandır (ör. 1,03 = %3 hızlı). Ton değişmez.
     */
    fun setSyncRate(speed: Float, semitones: Float, nudge: Float = 1f) = withController {
        val sp = speed.coerceIn(0.25f, 3f)
        val n = nudge.coerceIn(0.9f, 1.1f)
        val want = PlaybackParameters((sp * n).coerceIn(0.25f, 3.3f), pitchOf(semitones.coerceIn(-12f, 12f)))
        syncFactor = n
        if (it.playbackParameters != want) {
            it.playbackParameters = want
        } else {
            refresh(false)
        }
    }

    fun setSpeedAndPitch(speed: Float, semitones: Float) = withController {
        val sp = speed.coerceIn(0.25f, 3f)
        val st = semitones.coerceIn(-12f, 12f)
        syncFactor = 1f
        it.playbackParameters = PlaybackParameters(sp, pitchOf(st))
        val settings = context.container.settings
        settings.playbackSpeed.set(sp)
        settings.pitchSemitones.set(st)
    }

    fun resetSpeedAndPitch() = setSpeedAndPitch(1f, 0f)

    /** Çalmayı durdurur ve sırayı tamamen boşaltır (mini oynatıcı kapanır). Yanlışlıkla olduysa "Geri al" kaldığı yerden sürdürür. */
    fun stopAndClear() = withController { c ->
        queueGeneration++
        val generation = queueGeneration
        val before = itemsOf(c)
        val order = liveOrder(c).toList()
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val playing = c.playWhenReady
        // Önce sırayı boşalt: durunca servisin kaydettiği sıra eski kuyruğu geri yazmasın
        c.clearMediaItems()
        c.stop()
        context.container.settings.lastQueue.set("")
        context.container.settings.lastOrder.set("")
        if (before.isEmpty()) return@withController
        context.container.toastUndo("Çalma durduruldu") {
            withController { p ->
                if (generation != queueGeneration || p.mediaItemCount > 0) return@withController // başka sıraya dokunma
                p.setMediaItems(before, index.coerceIn(0, before.size - 1), position)
                sendOrder(p, order)
                p.prepare()
                if (playing) p.play()
            }
        }
    }

    /** Yeni bir şey açılınca yerinden olan sıra. [title]: o sırada çalan şarkı. */
    class PreviousQueue internal constructor(
        val title: String,
        val count: Int,
        internal val items: List<MediaItem>,
        internal val order: List<Int>,
        internal val index: Int,
        internal val positionMs: Long,
        internal val shuffle: Boolean,
    )

    private val _previousQueue = MutableStateFlow<PreviousQueue?>(null)
    val previousQueue: StateFlow<PreviousQueue?> = _previousQueue.asStateFlow()

    /** Yanlışlıkla başka bir şarkıya dokununca hazırladığın sıra kaybolmasın: bir öncekini sakla. */
    private fun keepQueue(c: Player, next: List<String>) {
        val n = c.mediaItemCount
        val i = c.currentMediaItemIndex
        if (n < 3 || i !in 0 until n) return
        val items = (0 until n).map { c.getMediaItemAt(it) }
        if (items.map { it.mediaId } == next) return // aynı liste, başka şarkısından
        _previousQueue.value = PreviousQueue(items[i].mediaMetadata.title?.toString().orEmpty(), n, items, orderCache, i, c.currentPosition.coerceAtLeast(0), c.shuffleModeEnabled)
    }

    /** Önceki sıraya kaldığı yerden döner; şimdiki sıra da onun yerine saklanır. */
    fun restorePreviousQueue() = withController { c ->
        val q = _previousQueue.value ?: return@withController
        queueGeneration++
        _previousQueue.value = null
        keepQueue(c, q.items.map { it.mediaId })
        c.shuffleModeEnabled = q.shuffle
        c.setMediaItems(q.items, q.index, q.positionMs)
        if (q.shuffle) sendOrder(c, q.order)
        c.prepare()
        c.play()
    }

    fun currentItem(): MediaItem? = controller?.currentMediaItem

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }
}

/** Sıradaki yerler, çalınış düzenine göre. */
fun Timeline.playOrder(shuffle: Boolean): IntArray {
    if (isEmpty) return IntArray(0)
    if (!shuffle) return IntArray(windowCount) { it }
    val out = ArrayList<Int>(windowCount)
    var i = getFirstWindowIndex(true)
    while (i != C.INDEX_UNSET && out.size < windowCount) {
        out += i
        i = getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
    }
    return out.toIntArray()
}

/**
 * Çalan şarkının konumu, sıradan ayrı küçük bir dosyada: çalarken birkaç saniyede bir yazılır.
 * Android süreci aniden öldürse de kaldığın yer kaybolmaz.
 */
object LastPosition {
    private fun prefs(context: Context) = context.getSharedPreferences("adt_position", Context.MODE_PRIVATE)

    fun write(context: Context, songId: String, positionMs: Long) {
        prefs(context).edit().putString("id", songId).putLong("ms", positionMs.coerceAtLeast(0)).apply()
    }

    fun read(context: Context, songId: String, fallback: Long): Long {
        val p = prefs(context)
        return if (p.getString("id", null) == songId) p.getLong("ms", fallback) else fallback
    }
}

/** Yarım tonu ExoPlayer'ın ton çarpanına çevirir: her 12 yarım ton bir oktavdır (x2). */
fun pitchOf(semitones: Float): Float = Math.pow(2.0, semitones / 12.0).toFloat()

fun semitonesOf(pitch: Float): Float =
    if (pitch <= 0f) 0f else (12.0 * Math.log(pitch.toDouble()) / Math.log(2.0)).toFloat()
