package com.alideniz.adtmusic.data.cloud

import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Süren birlikte dinleme oturumu. [hosting]: şarkıları ben mi seçiyorum. */
@Immutable
data class LiveSession(val pair: String, val friendUid: String, val friendName: String, val hosting: Boolean)

/**
 * Birlikte dinleme (sunucusuz):
 * - Dinleten, çaldığı şarkıyı ve konumunu her değişiklikte (ve 10 sn'de bir) Firestore'a yazar.
 * - Dinleyen, 3 sn'de bir okur: şarkı farklıysa o şarkıyı açar, 2,5 sn'den fazla kaymışsa sarar,
 *   durdur/oynat durumunu eşitler. 45 sn haber gelmezse oturum biter.
 */
class ListenTogether(private val app: AppContainer) {

    private val _session = MutableStateFlow<LiveSession?>(null)
    val session: StateFlow<LiveSession?> = _session.asStateFlow()

    private var job: Job? = null

    fun startHosting(pair: String, friendUid: String, friendName: String) {
        stop(silent = true)
        val me = app.account.uid ?: return
        _session.value = LiveSession(pair, friendUid, friendName, hosting = true)
        job = app.appScope.launch {
            var lastSig = ""
            var lastWrite = 0L
            while (isActive) {
                val st = app.player.state.value
                val pos = app.player.positionMs()
                val sig = "${st.current?.id}|${st.isPlaying}|${pos / 5000}"
                val now = System.currentTimeMillis()
                if (sig != lastSig || now - lastWrite > 10_000) {
                    runCatching {
                        app.social.writeLive(pair, LiveState(me, st.current, pos, st.isPlaying, now))
                    }.onSuccess { lastWrite = now; lastSig = sig }
                }
                delay(1500)
            }
        }
    }

    fun join(pair: String, friendUid: String, friendName: String) {
        stop(silent = true)
        _session.value = LiveSession(pair, friendUid, friendName, hosting = false)
        job = app.appScope.launch {
            var misses = 0
            while (isActive) {
                val live = runCatching { app.social.readLive(pair) }.getOrNull()
                if (live == null || !live.alive) {
                    if (++misses >= 3) {
                        app.toast("$friendName dinletmeyi bitirdi")
                        _session.value = null
                        break
                    }
                } else {
                    misses = 0
                    apply(live)
                }
                delay(3000)
            }
        }
    }

    private fun apply(live: LiveState) {
        val song = live.song ?: return
        val st = app.player.state.value
        val target = live.expectedPosition()
        when {
            st.current?.id != song.id -> app.player.playAt(song, target)
            abs(app.player.positionMs() - target) > 2500 -> app.player.seekTo(target)
        }
        if (live.playing && !st.isPlaying && st.current?.id == song.id) app.player.resume()
        if (!live.playing && st.isPlaying) app.player.pause()
    }

    fun stop(silent: Boolean = false) {
        val s = _session.value
        job?.cancel()
        job = null
        _session.value = null
        if (s != null && s.hosting) app.appScope.launch { runCatching { app.social.endLive(s.pair) } }
        if (s != null && !silent) app.toast("Birlikte dinleme bitti")
    }
}
