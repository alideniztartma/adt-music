package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

class SmoothClockTest {
    /**
     * Gerçek telefondaki gibi: kareler düzensiz ve ara sıra çok geç, ölçümler 200 ms'de bir ama gecikmeli
     * ve [noise] kadar hatalı. Dönen: her karede (gerçek konum, gösterilen).
     */
    private fun play(speed: Float, noise: Int, jank: Boolean, seed: Long = 1, ms: Int = 60_000): List<Pair<Double, Long>> {
        val r = Random(seed)
        val clock = SmoothClock()
        val out = ArrayList<Pair<Double, Long>>()
        var now = 0L
        var at = 0L
        var measured = 0L
        var nextTick = 0L
        while (now < ms) {
            if (now >= nextTick) {
                at = now
                measured = (now * speed + if (noise > 0) r.nextInt(noise * 2 + 1) - noise else 0).toLong().coerceAtLeast(0)
                nextTick = now + 200 + if (jank) r.nextInt(500) else 0
            }
            out += now * speed.toDouble() to clock.frame(now, measured, now - at, speed, 0)
            now += if (jank && r.nextInt(12) == 0) 100L + r.nextInt(400) else 8L + r.nextInt(9)
        }
        return out
    }

    @Test fun hicbirHizdaGeriGitmez() {
        for (speed in listOf(0.25f, 0.5f, 1f, 1.25f, 2f, 3f)) for (seed in 1L..20L) for (noise in listOf(0, 60, 400)) {
            val shown = play(speed, noise, jank = true, seed = seed).map { it.second }
            shown.zipWithNext().forEach { (a, b) -> assertTrue("$speed hızda geri gitti: $a -> $b", b >= a) }
        }
    }

    @Test fun gercekKonumdanUzaklasmaz() {
        for (speed in listOf(0.5f, 1f, 1.25f, 2f)) {
            play(speed, noise = 0, jank = true).forEach { (real, shown) -> assertTrue("$real / $shown", abs(real - shown) < 40) }
            // Ölçümler biraz oynasa da akış düzgün kalır: kare başına adım hızın iki katını geçmez
            play(speed, noise = 40, jank = false).drop(50).zipWithNext().forEach { (a, b) ->
                assertTrue(b.second - a.second <= (b.first - a.first) * 2 + 2)
            }
        }
    }

    @Test fun olcumGecikinceDonmaz() {
        val clock = SmoothClock()
        clock.frame(0, 81_000, 0, 1.25f, 0)
        var last = 81_000L
        // On saniye boyunca yeni ölçüm yok
        for (t in 16L..10_000L step 16) {
            val p = clock.frame(t, 81_000, t, 1.25f, 0)
            assertTrue("$t ms'de durdu", p > last)
            last = p
        }
        assertTrue(abs(last - (81_000 + 12_500)) < 60)
    }

    @Test fun sarmaHemenUygulanir() {
        val clock = SmoothClock()
        clock.frame(0, 60_000, 0, 1f, 0)
        assertEquals(59_500L, clock.frame(16, 59_500, 0, 1f, 1)) // kısa geri sarma da
        assertEquals(120_000L, clock.frame(32, 120_000, 0, 1f, 2))
        assertEquals(0L, clock.frame(48, 0, 0, 1f, 3)) // yeni şarkı
        assertEquals(30_000L, clock.frame(64, 30_000, 0, 1f, 3)) // sinyali kaçsa da büyük fark uygulanır
    }

    @Test fun duraklatincaGeriSicramaz() {
        val clock = SmoothClock()
        clock.frame(0, 10_000, 0, 1f, 0)
        clock.frame(180, 10_000, 180, 1f, 0)
        assertEquals(10_180L, clock.rest(10_000, 0)) // son ölçüm 180 ms eski
        assertEquals(10_200L, clock.rest(10_200, 0))
        assertEquals(9_900L, clock.rest(9_900, 1)) // duraklatılmışken geri sarıldı
    }

    @Test fun hangiKonumGosterilir() {
        assertEquals(95_000L, LivePosition.pick(told = 81_000, real = 95_000, sinceSeek = 60_000)) // controller takılı kaldı
        assertEquals(30_000L, LivePosition.pick(told = 30_000, real = 81_000, sinceSeek = 40)) // sarma daha uygulanmadı
        assertEquals(30_100L, LivePosition.pick(told = 30_000, real = 30_100, sinceSeek = 200))
    }
}
