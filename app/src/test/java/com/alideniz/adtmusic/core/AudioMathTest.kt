package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

class AudioMathTest {

    @Test fun gecisEgrileri() {
        assertEquals(0f, Fades.powerIn(0f), 1e-4f)
        assertEquals(1f, Fades.powerIn(1f), 1e-4f)
        // Eşit güç: kareler toplamı her an 1
        for (i in 0..10) {
            val t = i / 10f
            assertEquals(1f, Fades.powerIn(t).pow(2) + Fades.powerOut(t).pow(2), 1e-4f)
        }
        assertEquals(1f, Fades.tail(10_000, 200_000, 4_000), 0f)
        assertEquals(0f, Fades.tail(200_000, 200_000, 4_000), 1e-4f)
        assertEquals(1f, Fades.tail(6_000, 7_000, 4_000), 0f) // çok kısa şarkı kısılmaz
        assertEquals(1f, Fades.tail(6_000, -1, 4_000), 0f)
    }

    @Test fun uykuKisilmasi() {
        assertEquals(1f, Fades.sleep(40_000, 30_000), 0f)
        assertEquals(0.25f, Fades.sleep(15_000, 30_000), 1e-4f)
        assertEquals(0f, Fades.sleep(0, 30_000), 0f)
        assertEquals(30_000L, Fades.sleepFadeMs(60 * 60_000L))
        assertEquals(30_000L, Fades.sleepFadeMs(5 * 60_000L))
        assertEquals(12_000L, Fades.sleepFadeMs(60_000L))
    }

    private fun run(l: Leveler, db: Double, peak: Float, seconds: Double): Float {
        val ms = 10.0.pow(db / 10)
        var t = 0.0
        while (t < seconds) { l.update(ms, peak, 0.05); t += 0.05 }
        return l.gainDb
    }

    @Test fun yuksekVeKisikSarkiAyniSeviyeyeGelir() {
        val loud = run(Leveler(), -8.0, 1f, 20.0)
        val quiet = run(Leveler(), -22.0, 0.45f, 20.0)
        assertEquals(-8f, loud, 0.3f)
        assertEquals(6f, quiet, 0.3f)
    }

    @Test fun sarkiIcindekiSessizBolumPompalanmaz() {
        val l = Leveler()
        run(l, -16.0, 0.8f, 30.0)
        val before = l.gainDb
        run(l, -30.0, 0.2f, 3.0) // 3 saniyelik kısık bölüm
        assertTrue("önce $before sonra ${l.gainDb}", abs(l.gainDb - before) < 1.5f)
        run(l, -90.0, 0f, 60.0) // tam sessizlik ölçüme girmez
        assertTrue(abs(l.gainDb - before) < 3f)
    }

    @Test fun kazancTepeyiKirpmaz() {
        val l = Leveler()
        run(l, -30.0, 0.9f, 30.0) // çok dinamik kayıt
        assertTrue(20 * log10(0.9f) + l.gainDb <= 0f)
        assertTrue(Leveler.softClip(5f) <= 1f && Leveler.softClip(-5f) >= -1f)
        assertEquals(0.5f, Leveler.softClip(0.5f), 0f)
    }
}
