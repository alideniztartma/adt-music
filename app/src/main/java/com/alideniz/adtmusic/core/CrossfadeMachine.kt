package com.alideniz.adtmusic.core

import kotlin.math.abs

/**
 * İki şarkının gerçekten üst üste bindiği geçişin (crossfade) karar mantığı.
 *
 * Asıl oynatıcı ("main") tek başına sırayı yönetir. Şarkının sonuna gelince ikinci oynatıcı ("tail")
 * aynı şarkının son kısmını sessizce açar, konumu asıl oynatıcıyla hizalanır, ses çok kısa bir
 * geçişle ona devredilir; asıl oynatıcı da hemen sıradaki şarkıya geçip sesini yavaşça açar.
 * İkinci oynatıcı yetişemezse şarkı sonu yalnızca kısılır, sıradaki açılarak başlar.
 *
 * Android'den bağımsızdır: oynatıcılara [Host] üzerinden erişir, zamanı [tick] ile alır.
 */
class CrossfadeMachine(private val host: Host) {

    interface Host {
        /** Şu an geçiş yapılabilir mi (sırada şarkı var, tek şarkı tekrarı yok…)? */
        val allowed: Boolean
        val fadeMs: Long
        val speed: Float
        val mainPosition: Long
        val mainDuration: Long
        val mainPlaying: Boolean
        val tailReady: Boolean
        val tailPosition: Long
        val tailPlaying: Boolean
        fun loadTail(positionMs: Long)
        fun playTail()
        fun seekTail(positionMs: Long)
        fun stopTail()
        /** Asıl oynatıcıyı sıradaki şarkıya geçirir. */
        fun advance()
        fun volumes(main: Float, tail: Float)
    }

    enum class Phase { IDLE, LOADED, ALIGN, HANDOFF, FADING, SOLO_OUT, SOLO_IN }

    var phase = Phase.IDLE
        private set

    private var clock = 0L
    private var last = Long.MIN_VALUE
    private var since = 0L
    private var latency = 0L
    private var corrected = false
    private var mainStarted = -1L
    private var mainFadeMs = 0L
    private var advancing = false

    private fun enter(p: Phase) {
        phase = p
        since = clock
    }

    private val elapsed get() = clock - since

    /** Çalarken düzenli çağrılır (~40 ms). Duraklatılınca çağrılmaz: süreler olduğu yerde kalır. */
    fun tick(now: Long) {
        if (last != Long.MIN_VALUE) clock += (now - last).coerceIn(0, 200)
        last = now
        val fade = host.fadeMs
        if (fade <= 0) { if (phase != Phase.IDLE) reset(); return }
        val speed = host.speed.coerceAtLeast(0.1f)
        val fadeMedia = (fade * speed).toLong()
        val dur = host.mainDuration
        val start = dur - fadeMedia
        val pos = host.mainPosition
        when (phase) {
            Phase.IDLE -> {
                host.volumes(1f, 0f)
                if (!host.allowed || !host.mainPlaying || dur <= fadeMedia * 2 + 4_000) return
                if (pos >= start - LOAD_AHEAD_MS * speed && pos < start) {
                    host.loadTail(start)
                    enter(Phase.LOADED)
                } else if (pos >= start) enter(Phase.SOLO_OUT) // sona doğru sarıldı: hazırlanacak vakit yok
            }

            Phase.LOADED -> when {
                !host.allowed || !host.mainPlaying || pos < start - (LOAD_AHEAD_MS + 1_000) * speed -> reset()
                host.tailReady && pos >= start - ALIGN_AHEAD_MS * speed -> {
                    host.playTail()
                    corrected = false
                    enter(Phase.ALIGN)
                }
                pos >= start + 300 -> { host.stopTail(); enter(Phase.SOLO_OUT) }
            }

            Phase.ALIGN -> {
                val drift = pos - host.tailPosition
                when {
                    !host.allowed || !host.mainPlaying -> reset()
                    // Açılış gecikmesi ölçülür, sonra bir kez hizalanır
                    host.tailPlaying && !corrected -> {
                        latency = elapsed.coerceIn(20, 400)
                        host.seekTail(pos + (latency * speed).toLong())
                        corrected = true
                        enter(Phase.ALIGN)
                    }
                    host.tailPlaying && corrected && elapsed >= latency + 60 && abs(drift) < MAX_DRIFT_MS * speed -> enter(Phase.HANDOFF)
                    elapsed > 1_500 -> { host.stopTail(); enter(Phase.SOLO_OUT) }
                }
            }

            Phase.HANDOFF -> {
                if (!host.allowed || !host.mainPlaying || !host.tailPlaying) {
                    reset()
                    return
                }
                val t = elapsed.toFloat() / HANDOFF_MS
                host.volumes(Fades.powerOut(t), Fades.powerIn(t))
                if (t >= 1f) {
                    mainStarted = -1
                    mainFadeMs = fade
                    enter(Phase.FADING)
                    advancing = true
                    host.advance()
                    advancing = false
                }
            }

            Phase.FADING -> {
                if (mainStarted < 0 && host.mainPlaying) {
                    mainStarted = clock
                    // Diğer şarkı çoktan sustuysa, uzun beklemenin ardından bir de tam geçişi bekletme.
                    mainFadeMs = if (elapsed >= fade) minOf(fade, RECOVERY_FADE_MS) else fade
                }
                val out = Fades.powerOut(elapsed.toFloat() / fade)
                val into = if (mainStarted < 0) 0f else Fades.powerIn((clock - mainStarted).toFloat() / mainFadeMs.coerceAtLeast(1))
                host.volumes(into, out)
                if (elapsed >= fade && mainStarted >= 0 && clock - mainStarted >= mainFadeMs) reset()
                else if (elapsed >= fade && host.tailPlaying) host.stopTail()
            }

            Phase.SOLO_OUT -> when {
                !host.allowed || pos < start - 1_000 -> reset()
                else -> host.volumes(Fades.tail(pos, dur, fadeMedia), 0f)
            }

            Phase.SOLO_IN -> {
                val t = elapsed.toFloat() / fade
                host.volumes(Fades.powerIn(t), 0f)
                if (t >= 1f) reset()
            }
        }
    }

    /** Asıl oynatıcıda şarkı değişti. [auto]: şarkı kendiliğinden bitti. */
    fun onTransition(auto: Boolean) {
        if (advancing) return // geçişi biz yaptık
        val soft = auto && phase == Phase.SOLO_OUT
        host.stopTail()
        if (soft) {
            enter(Phase.SOLO_IN)
            host.volumes(0f, 0f)
        } else {
            enter(Phase.IDLE)
            host.volumes(1f, 0f)
        }
    }

    /** Aynı şarkıda kullanıcı sarması: artık önceki konumun kuyruğunu çalma. */
    fun onSeek() {
        if (!advancing && phase != Phase.IDLE) reset()
    }

    /** Duraklatırken bir sonraki tick'e geçen duvar saatini sayma. */
    fun pauseClock() { last = Long.MIN_VALUE }

    /** Her şeyi olağan hâline getirir. */
    fun reset() {
        host.stopTail()
        enter(Phase.IDLE)
        host.volumes(1f, 0f)
    }

    companion object {
        const val LOAD_AHEAD_MS = 6_000
        const val ALIGN_AHEAD_MS = 700
        const val HANDOFF_MS = 90
        const val MAX_DRIFT_MS = 60
        const val RECOVERY_FADE_MS = 320L
    }
}
