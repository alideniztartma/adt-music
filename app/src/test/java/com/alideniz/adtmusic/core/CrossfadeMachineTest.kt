package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** İki oynatıcı taklit edilir: açılış gecikmesi olan, gerçek zamanda ilerleyen "teypler". */
class CrossfadeMachineTest {

    private class Deck(val startupMs: Long) {
        var pos = 0.0
        var wantPlay = false
        var loaded = false
        var silentUntil = Long.MAX_VALUE
        fun playing(now: Long) = loaded && wantPlay && now >= silentUntil
        fun advance(now: Long, dt: Long, speed: Float) { if (playing(now)) pos += dt * speed }
    }

    private class Sim(
        override val fadeMs: Long = 4_000,
        override val speed: Float = 1f,
        tailStartup: Long = 90,
        val tailLoads: Boolean = true,
        startPos: Double = 170_000.0,
        mainStartup: Long = 60,
    ) : CrossfadeMachine.Host {
        var now = 0L
        val main = Deck(mainStartup).apply { loaded = true; wantPlay = true; silentUntil = 0; pos = startPos }
        val tail = Deck(tailStartup)
        var track = 1
        var mainVol = 1f
        var tailVol = 0f
        var driftAtHandoff = 0.0
        val machine = CrossfadeMachine(this)
        override var allowed = true
        override val mainPosition get() = main.pos.toLong()
        override val mainDuration = 180_000L
        override val mainPlaying get() = main.playing(now)
        override val tailReady get() = tail.loaded
        override val tailPosition get() = tail.pos.toLong()
        override val tailPlaying get() = tail.playing(now)
        override fun loadTail(positionMs: Long) { tail.loaded = tailLoads; tail.pos = positionMs.toDouble(); tail.wantPlay = false }
        override fun playTail() { tail.wantPlay = true; tail.silentUntil = now + tail.startupMs }
        override fun seekTail(positionMs: Long) { tail.pos = positionMs.toDouble(); tail.silentUntil = now + tail.startupMs }
        override fun stopTail() { tail.wantPlay = false; tail.loaded = false }
        override fun advance() {
            driftAtHandoff = main.pos - tail.pos
            next()
            machine.onTransition(auto = false)
        }
        fun next() { track++; main.pos = 0.0; main.silentUntil = now + main.startupMs }
        override fun volumes(main: Float, tail: Float) { mainVol = main; tailVol = tail }

        fun run(ms: Long, each: (Sim) -> Unit = {}) {
            val end = now + ms
            while (now < end) {
                now += 10
                main.advance(now, 10, speed); tail.advance(now, 10, speed)
                if (main.pos >= mainDuration) { next(); machine.onTransition(auto = true) }
                if (now % 40 == 0L) machine.tick(now)
                each(this)
            }
        }
    }

    @Test fun ikiSarkiUstUsteBiner() {
        val s = Sim()
        var bothAudible = 0
        var silence = 0
        s.run(20_000) {
            val m = if (it.main.playing(it.now)) it.mainVol else 0f
            val t = if (it.tail.playing(it.now)) it.tailVol else 0f
            if (m > 0.2f && t > 0.2f) bothAudible += 10
            if (m * m + t * t < 0.4f) silence += 10
        }
        assertEquals(2, s.track)
        assertTrue("üst üste $bothAudible ms", bothAudible > 2_500)
        assertTrue("sessizlik $silence ms", silence < 150)
        assertTrue("kayma ${s.driftAtHandoff}", abs(s.driftAtHandoff) < 45)
        assertEquals(CrossfadeMachine.Phase.IDLE, s.machine.phase)
        assertEquals(1f, s.mainVol, 0f)
    }

    @Test fun hizliCalarkenDeHizalanir() {
        val s = Sim(speed = 1.5f, tailStartup = 180, startPos = 160_000.0)
        s.run(25_000)
        assertEquals(2, s.track)
        assertTrue("kayma ${s.driftAtHandoff}", abs(s.driftAtHandoff) < 90)
        assertEquals(1f, s.mainVol, 0f)
    }

    @Test fun ikinciOynaticiYetismezseSadeceKisilir() {
        val s = Sim(tailLoads = false)
        var minAtEnd = 1f
        s.run(20_000) { if (it.track == 1 && it.main.pos > 179_800) minAtEnd = minOf(minAtEnd, it.mainVol) }
        assertEquals(2, s.track)
        assertTrue("sonda ses $minAtEnd", minAtEnd < 0.15f)
        assertEquals(1f, s.mainVol, 0f)
        assertEquals(CrossfadeMachine.Phase.IDLE, s.machine.phase)
    }

    @Test fun elleGecinceIkinciOynaticiSusar() {
        val s = Sim()
        s.run(7_000) // geçişin ortası
        assertEquals(CrossfadeMachine.Phase.FADING, s.machine.phase)
        s.next(); s.machine.onTransition(auto = false)
        assertEquals(1f, s.mainVol, 0f)
        assertTrue(!s.tail.loaded)
    }

    @Test fun izinYoksaDokunmaz() {
        val s = Sim().apply { allowed = false }
        s.run(9_500) { assertEquals(1f, it.mainVol, 0f) }
        assertEquals(1, s.track)
    }

    @Test fun geriSarincaVazgecer() {
        val s = Sim()
        s.run(5_000)
        assertEquals(CrossfadeMachine.Phase.LOADED, s.machine.phase)
        s.main.pos = 20_000.0
        s.run(100)
        assertEquals(CrossfadeMachine.Phase.IDLE, s.machine.phase)
        assertEquals(1f, s.mainVol, 0f)
    }

    @Test fun kapaliykenVeKisaSarkida() {
        val off = Sim(fadeMs = 0)
        off.run(9_000); assertEquals(1f, off.mainVol, 0f); assertEquals(1, off.track)
        // 12 sn geçiş, 180 sn'lik şarkıda olur; geçişin iki katından kısa şarkıda olmaz
        val short = Sim(fadeMs = 90_000)
        short.run(9_000); assertEquals(1f, short.mainVol, 0f)
    }

    @Test fun gecisOrtasindaAyniSarkidaSarincaEskiSesSusar() {
        val s = Sim()
        s.run(7_000)
        assertEquals(CrossfadeMachine.Phase.FADING, s.machine.phase)
        s.main.pos = 60_000.0
        s.machine.onSeek()
        assertEquals(CrossfadeMachine.Phase.IDLE, s.machine.phase)
        assertEquals(1f, s.mainVol, 0f)
        assertEquals(0f, s.tailVol, 0f)
        assertTrue(!s.tail.loaded)
    }

    @Test fun asilOynaticiYuklenirkenIkinciOynaticiBaslamaz() {
        val s = Sim()
        s.run(5_000)
        assertEquals(CrossfadeMachine.Phase.LOADED, s.machine.phase)
        s.main.silentUntil = s.now + 3_000
        s.run(1_000)
        assertEquals(CrossfadeMachine.Phase.IDLE, s.machine.phase)
        assertTrue(!s.tail.loaded)
        assertEquals(1, s.track)
    }

    @Test fun uzunTamponSonundaSesHizlicaDoner() {
        val s = Sim(mainStartup = 7_000)
        var firstPlaying = -1L
        var volumeAfterHalfSecond = 0f
        s.run(25_000) {
            if (it.track == 2 && it.main.playing(it.now)) {
                if (firstPlaying < 0) firstPlaying = it.now
                if (it.now - firstPlaying == 500L) volumeAfterHalfSecond = it.mainVol
            }
        }
        assertEquals(2, s.track)
        assertTrue("tampon sonrası ses: $volumeAfterHalfSecond", volumeAfterHalfSecond > 0.95f)
        assertEquals(1f, s.mainVol, 0f)
        assertEquals(CrossfadeMachine.Phase.IDLE, s.machine.phase)
    }

    @Test fun duraklatincaGecisSaatiIlerlemiyor() {
        val s = Sim()
        s.run(7_000)
        assertEquals(CrossfadeMachine.Phase.FADING, s.machine.phase)
        val before = s.mainVol to s.tailVol
        s.machine.pauseClock()
        s.now += 20_000
        s.machine.tick(s.now)
        assertEquals(before.first, s.mainVol, 0.001f)
        assertEquals(before.second, s.tailVol, 0.001f)
    }
}
