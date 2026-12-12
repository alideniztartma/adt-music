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

/**
 * Süren birlikte dinleme oturumu. [hosting]: şarkıları ben mi seçiyorum.
 * [guest]: dinletirken arkadaşın durumu — "waiting" (davet gitti), "joined", "declined", "left".
 */
@Immutable
data class LiveSession(
    val pair: String,
    val friendUid: String,
    val friendName: String,
    val hosting: Boolean,
    val guest: String = "waiting",
)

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
        val startedAt = System.currentTimeMillis()
        job = app.appScope.launch {
            runCatching { app.social.clearGuest(pair) }
            var lastSig = ""
            var lastWrite = 0L
            var tick = 0
            while (isActive) {
                // Arkadaş katıldı mı / reddetti mi / ayrıldı mı? (~4,5 sn'de bir)
                if (tick++ % 3 == 0) {
                    val g = runCatching { app.social.readGuest(pair) }.getOrNull()
                    val status = when {
                        g == null || g.second < startedAt -> "waiting"
                        g.first == "joined" && System.currentTimeMillis() - g.second > 60_000 -> "left" // kalp atışı kesildi
                        else -> g.first
                    }
                    val cur = _session.value
                    if (cur != null && cur.hosting && cur.guest != status) {
                        _session.value = cur.copy(guest = status)
                        when (status) {
                            "joined" -> app.toast("$friendName katıldı! Artık birlikte dinliyorsunuz")
                            "declined" -> app.toast("$friendName şu an katılamıyor")
                            "left" -> app.toast("$friendName ayrıldı")
                        }
                    }
                }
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
        _session.value = LiveSession(pair, friendUid, friendName, hosting = false, guest = "joined")
        job = app.appScope.launch {
            runCatching { app.social.writeGuest(pair, "joined") }
            var misses = 0
            var beat = System.currentTimeMillis()
            while (isActive) {
                if (System.currentTimeMillis() - beat > 20_000) {
                    beat = System.currentTimeMillis()
                    runCatching { app.social.writeGuest(pair, "joined") } // dinletene "hâlâ buradayım"
                }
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

    /** Daveti reddet: dinletenin ekranında "katılamıyor" görünür. */
    fun decline(pair: String) {
        app.appScope.launch { runCatching { app.social.writeGuest(pair, "declined") } }
    }

    fun stop(silent: Boolean = false) {
        val s = _session.value
        job?.cancel()
        job = null
        _session.value = null
        if (s != null && s.hosting) app.appScope.launch { runCatching { app.social.endLive(s.pair) } }
        if (s != null && !s.hosting) app.appScope.launch { runCatching { app.social.writeGuest(s.pair, "left") } }
        if (s != null && !silent) app.toast("Birlikte dinleme bitti")
    }
}
