package com.alideniz.adtmusic.playback

import com.alideniz.adtmusic.platform.dbus.Mpris
import com.alideniz.adtmusic.platform.dbus.MprisControls
import com.alideniz.adtmusic.platform.dbus.MprisState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Oynatıcıyı Linux masaüstüne tanıtır: medya tuşları pencere arkadayken de çalışır, şarkı panelde ve kilit
 * ekranında görünür. Masaüstü bunu desteklemiyorsa (Windows, veriyolu yok) sessizce geçilir.
 */
suspend fun runDesktopMedia(player: PlayerConnection, raise: () -> Unit, quit: () -> Unit) {
    if (!System.getProperty("os.name").orEmpty().startsWith("Linux")) return
    delay(800) // Açılışla yarışmasın
    withContext(Dispatchers.IO) {
        coroutineScope {
            val mpris = Mpris(PlayerControls(player, this, raise, quit))
            if (!runCatching { mpris.start() }.getOrDefault(false)) return@coroutineScope
            launch {
                val length = player.progress.map { it.duration }.distinctUntilChanged()
                combine(player.state, player.volume, length) { s, volume, ms -> mprisState(s, volume, ms) }
                    .distinctUntilChanged().collect(mpris::update)
            }
            // MPRIS konumu kendisi sayar; yalnız sıçradığında (sarma, yeni şarkı) haber verilir
            var last = 0L
            var at = System.nanoTime()
            player.progress.map { it.position }.collect { pos ->
                val now = System.nanoTime()
                val s = player.state.value
                val expected = last + if (s.isPlaying) ((now - at) / 1_000_000 * s.speed).toLong() else 0L
                if (abs(pos - expected) > 1500) mpris.seeked(pos)
                last = pos
                at = now
            }
        }
    }
}

internal fun mprisState(s: PlayerUiState, volume: Float, durationMs: Long) = MprisState(
    playing = s.isPlaying || s.isBuffering, // Şarkı arasında panel "duraklatıldı"ya dönüp gelmesin
    trackId = s.current?.id,
    title = s.current?.title.orEmpty(),
    artist = s.current?.artist.orEmpty(),
    artUrl = s.current?.thumbnail,
    url = s.current?.watchUrl,
    lengthMs = durationMs.takeIf { it > 0 } ?: ((s.current?.durationSec ?: 0L).coerceAtLeast(0) * 1000),
    shuffle = s.shuffle,
    loop = when (s.repeatMode) {
        Player.REPEAT_MODE_ONE -> "Track"
        Player.REPEAT_MODE_ALL -> "Playlist"
        else -> "None"
    },
    volume = Math.round(volume * 100) / 100.0,
    rate = Math.round(s.speed * 100) / 100.0,
    canNext = s.hasNext || (s.repeatMode == Player.REPEAT_MODE_ALL && s.queue.isNotEmpty()),
    canPrevious = s.hasPrevious,
)

/** İstekler D-Bus iş parçacığında gelir, oynatıcı yalnız arayüz iş parçacığında kullanılır. */
private class PlayerControls(
    private val player: PlayerConnection,
    private val scope: CoroutineScope,
    private val onRaise: () -> Unit,
    private val onQuit: () -> Unit,
) : MprisControls {
    private fun ui(block: () -> Unit) { scope.launch(Dispatchers.Main) { block() } }

    override fun raise() = ui(onRaise)
    override fun quit() = ui(onQuit)
    override fun playPause() = ui { player.togglePlay() }
    override fun play() = ui { player.resume() }
    override fun pause() = ui { player.pause() }
    override fun next() = ui { player.next() }
    override fun previous() = ui { player.previous() }
    override fun seekBy(ms: Long) = ui {
        // Sondan öteye sarma, MPRIS'te "sonraki şarkı" demektir
        val len = player.progress.value.duration
        if (len > 0 && player.positionMs() + ms >= len) player.next() else player.seekBy(ms)
    }
    override fun seekTo(ms: Long) = ui { player.seekTo(ms) }
    override fun setVolume(v: Double) = ui { player.setVolume(v.toFloat()) }
    override fun setShuffle(on: Boolean) = ui { if (player.state.value.shuffle != on) player.toggleShuffle() }
    override fun setLoop(mode: String) = ui {
        val target = when (mode) {
            "Track" -> Player.REPEAT_MODE_ONE
            "Playlist" -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        repeat(2) { if (player.state.value.repeatMode != target) player.cycleRepeat() }
    }
    override fun positionMs(): Long = player.progress.value.position
}
