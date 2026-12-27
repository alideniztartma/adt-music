package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class VocalCutTest {
    private val rate = 44_100
    private fun tone(hz: Double, i: Int) = (0.3 * sin(2 * PI * hz * i / rate)).toFloat()

    /** Verilen sesi işler; ilk yarım saniyeyi (geçiş) saymadan çıkışın gücünü dB olarak döner. */
    private fun level(cut: VocalCut, on: Boolean, seconds: Double = 2.0, src: (Int) -> Pair<Float, Float>): Double {
        var sum = 0.0; var n = 0
        for (i in 0 until (seconds * rate).toInt()) {
            val (l, r) = src(i); cut.process(l, r, on)
            if (i > rate / 2) { sum += cut.left * cut.left; n++ }
        }
        return 20 * log10(sqrt(sum / n).coerceAtLeast(1e-9))
    }
    private val dry = 20 * log10(0.3 / sqrt(2.0))
    // Gitar yalnız solda: kayıt stereo sayılır
    private fun guitar(i: Int) = tone(660.0, i) * 0.5f

    @Test fun ortadakiVokalSoner() {
        val vocal = level(VocalCut(rate), true) { i -> val v = tone(1000.0, i); v + 5e-2f * guitar(i) to v }
        assertTrue("vokal $vocal dB, asıl $dry dB", vocal < dry - 25)
    }

    @Test fun basVeYandakiSazKalir() {
        val bass = level(VocalCut(rate), true) { i -> val v = tone(60.0, i); v + 0.1f * guitar(i) to v }
        assertEquals(dry, bass, 2.0)
        val side = level(VocalCut(rate), true) { i -> tone(660.0, i) to 0f }
        assertTrue("saz $side dB", side > dry - 5)
    }

    @Test fun tekKanalliKayitSusmaz() {
        val cut = VocalCut(rate)
        val out = level(cut, true) { i -> tone(1000.0, i).let { it to it } }
        assertTrue(cut.mono)
        assertEquals(dry, out, 0.5)
        // Sonraki şarkı stereo: yeniden çalışır
        cut.newTrack()
        level(cut, true) { i -> tone(1000.0, i) + guitar(i) to tone(1000.0, i) }
        assertFalse(cut.mono)
    }

    @Test fun kapaliykenAynenGecer() {
        val cut = VocalCut(rate)
        for (i in 0 until 5000) {
            val l = tone(500.0, i); val r = tone(700.0, i); cut.process(l, r, false)
            assertEquals(l, cut.left, 0f); assertEquals(r, cut.right, 0f)
        }
        assertTrue(cut.idle)
    }

    @Test fun acilirkenCitSesiOlmaz() {
        val cut = VocalCut(rate)
        var last = 0f; var jump = 0f
        for (i in 0 until rate) {
            cut.process(tone(300.0, i), tone(310.0, i), on = i > rate / 2)
            if (i > 0) jump = maxOf(jump, kotlin.math.abs(cut.left - last)); last = cut.left
        }
        assertTrue("en büyük sıçrama $jump", jump < 0.05f)
    }
}
