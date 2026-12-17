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
    /** Önceki oturumun kapanışı (yeni oturum bunun bitmesini bekler; eski silme yeni belgeyi silmesin). */
    private var ending: Job? = null

    fun startHosting(pair: String, friendUid: String, friendName: String) {
        stop(silent = true)
        val me = app.account.uid ?: return
        _session.value = LiveSession(pair, friendUid, friendName, hosting = true)
        val startedAt = CloudClock.now()
        job = app.appScope.launch {
            ending?.join()
            runCatching { app.social.clearGuest(pair) }
            var lastSig = ""
            var lastWrite = 0L
            var lastPos = 0L
            var lastPlaying = false
            var tick = 0
            while (isActive) {
                // Arkadaş katıldı mı / reddetti mi / ayrıldı mı? (~4,5 sn'de bir)
                if (tick++ % 6 == 0) {
                    val g = runCatching { app.social.readGuest(pair) }.getOrNull()
                    val status = when {
                        g == null || g.second < startedAt -> "waiting"
                        g.first == "joined" && CloudClock.now() - g.second > 60_000 -> "left" // kalp atışı kesildi
                        else -> g.first
                    }
                    val cur = _session.value
                    if (cur != null && cur.hosting && cur.guest != status) {
                        _session.value = cur.copy(guest = status)
                        when (status) {
                            "joined" -> app.toast("$friendName katıldı! Artık birlikte dinliyorsunuz")
                            "declined" -> app.toast("$friendName davetini reddetti")
                            "left" -> app.toast("$friendName ayrıldı")
                        }
                    }
                }
                val st = app.player.state.value
                val pos = app.player.positionMs()
                val sig = "${st.current?.id}|${st.isPlaying}|${st.speed}|${st.semitones}"
                val now = System.currentTimeMillis() // yerel süre ölçümü (sunucu saati düzeltmesinden etkilenmesin)
                // Sarma (seek) algıla: konum beklenenden 1 sn'den fazla saptıysa hemen yaz
                val expected = if (lastPlaying) lastPos + ((now - lastWrite) * st.speed).toLong() else lastPos
                // Tamponlanırken konum durur; bunu her an "sarma" sanıp sürekli yazmasın (en sık 2,5 sn'de bir)
                val jumped = kotlin.math.abs(pos - expected) > 1000 && now - lastWrite > 2500
                if (sig != lastSig || jumped || now - lastWrite > 8_000) {
                    // Konum ve zaman aynı anda alınır; yazmanın sürdüğü süre yanlışlıkla "sarma" sanılmaz
                    val at = CloudClock.now()
                    val localAt = System.currentTimeMillis()
                    val p = app.player.positionMs()
                    runCatching {
                        app.social.writeLive(pair, LiveState(me, st.current, p, st.isPlaying, at, st.speed, st.semitones))
                    }.onSuccess { lastWrite = localAt; lastSig = sig; lastPos = p; lastPlaying = st.isPlaying }
                }
                delay(700)
            }
        }
    }

    fun join(pair: String, friendUid: String, friendName: String) {
        stop(silent = true)
        _session.value = LiveSession(pair, friendUid, friendName, hosting = false, guest = "joined")
        // Kendi hız/ton ayarımı sakla; oturum bitince geri koy
        val st0 = app.player.state.value
        savedSpeed = st0.speed to st0.semitones
        job = app.appScope.launch {
            runCatching { app.social.writeGuest(pair, "joined") }
            var misses = 0
            var netErrors = 0
            var beat = System.currentTimeMillis()
            var rtt = 300L
            while (isActive) {
                if (System.currentTimeMillis() - beat > 20_000) {
                    beat = System.currentTimeMillis()
                    runCatching { app.social.writeGuest(pair, "joined") } // dinletene "hâlâ buradayım"
                }
                val t0 = System.nanoTime()
                val res = runCatching { app.social.readLive(pair) }
                rtt = (rtt * 3 + (System.nanoTime() - t0) / 1_000_000) / 4
                val live = res.getOrNull()
                if (res.isFailure) {
                    // İnternet anlık koptu: oturumu bitirme, ~30 sn bekle
                    if (++netErrors >= 25) { endAsGuest("Bağlantı koptu, birlikte dinleme bitti"); break }
                } else if (live == null || !live.alive) {
                    netErrors = 0
                    if (++misses >= 4) { endAsGuest("$friendName dinletmeyi bitirdi ya da bağlantısı koptu"); break }
                } else {
                    netErrors = 0
                    misses = 0
                    apply(live, rtt / 2)
                }
                delay(2000)
            }
        }
    }

    /** Dinleyen tarafta oturum kendiliğinden bitince: hız/ton geri gelsin, davet bir daha çıkmasın. */
    private fun endAsGuest(message: String) {
        val s = _session.value
        _session.value = null
        restoreSpeed()
        if (s != null) app.social.dismissInvite(s.pair)
        app.toast(message)
    }

    private fun restoreSpeed() {
        savedSpeed?.let { (sp, se) -> app.player.setSpeedAndPitch(sp, se) }
        savedSpeed = null
    }

    private var lastSeek = 0L
    private var savedSpeed: Pair<Float, Float>? = null

    /** [latency]: okumanın yolda geçen tahmini süresi; hedef konuma eklenir. */
    private fun apply(live: LiveState, latency: Long) {
        val song = live.song ?: return
        val st = app.player.state.value
        // Yükleme payı: yeni şarkı açılırken ~0,8 sn ileriden başlat
        val target = live.expectedPosition() + if (live.playing) (latency * live.speed).toLong() else 0
        // Hız ve ton: dinletenle birebir aynı (ritim de aynı hızda)
        if (abs(st.speed - live.speed) > 0.001f || abs(st.semitones - live.semitones) > 0.01f) {
            app.player.setSpeedAndPitch(live.speed, live.semitones)
        }
        val now = System.currentTimeMillis()
        when {
            st.current?.id != song.id -> {
                app.player.playAt(song, target + if (live.playing) 800 else 0)
                if (!live.playing) app.player.pause() // dinleten duraklatmışsa yeni şarkı çalmasın
                lastSeek = now
                return
            }
            // 0,8 sn'den fazla kaydıysa sar (sarmadan hemen sonra tamponlanırken tekrar sarma)
            abs(app.player.positionMs() - target) > 800 && now - lastSeek > 2500 -> { app.player.seekTo(target); lastSeek = now }
        }
        if (live.playing && !st.isPlaying && st.current?.id == song.id) app.player.resume()
        if (!live.playing && st.isPlaying) app.player.pause()
    }

    /** Daveti reddet: dinletenin ekranında "reddetti" görünür, davet bir daha çıkmaz. */
    fun decline(pair: String) {
        app.social.dismissInvite(pair)
        app.appScope.launch { runCatching { app.social.writeGuest(pair, "declined") } }
    }

    fun stop(silent: Boolean = false) {
        val s = _session.value
        job?.cancel()
        job = null
        _session.value = null
        if (s != null && s.hosting) ending = app.appScope.launch { runCatching { app.social.endLive(s.pair) } }
        if (s != null && !s.hosting) {
            app.appScope.launch { runCatching { app.social.writeGuest(s.pair, "left") } }
            app.social.dismissInvite(s.pair)
            restoreSpeed()
        }
        if (s != null && !silent) app.toast("Birlikte dinleme bitti")
    }
}
