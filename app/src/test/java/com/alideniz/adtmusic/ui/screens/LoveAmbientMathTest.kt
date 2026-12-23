package com.alideniz.adtmusic.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoveAmbientMathTest {

    @Test fun ilkOkumaBegeniSayilmaz() {
        assertEquals(0, LoveAmbientMath.newLikes(null, setOf("a", "b")))
    }

    @Test fun yeniBegeniSayilir() {
        assertEquals(1, LoveAmbientMath.newLikes(setOf("a"), setOf("a", "b")))
    }

    @Test fun begeniKaldirmaKalpCikarmaz() {
        assertEquals(0, LoveAmbientMath.newLikes(setOf("a", "b"), setOf("a")))
    }

    @Test fun topluEklemeKalpYagmuruYapmaz() {
        // Yedekten geri yükleme ya da eşitleme bir anda çok şarkı ekler
        assertEquals(0, LoveAmbientMath.newLikes(setOf("a"), setOf("a", "b", "c", "d", "e")))
    }

    @Test fun suzulenKalplerSeyrekVeSoluk() {
        val w = LoveAmbientMath.wave(1_000L, java.util.Random(7))
        assertTrue(w.size in 2..3)
        assertTrue(w.all { it.peak <= 0.3f && it.startY > 1f && !it.burst })
        assertTrue(LoveAmbientMath.WAVE_GAP_MS >= 10_000L)
    }

    @Test fun animasyonAzaltilincaTekKalp() {
        val b = LoveAmbientMath.burst(0L, java.util.Random(1), reduce = true)
        assertEquals(1, b.size)
        assertEquals(0f, b[0].rise)
        assertEquals(8, LoveAmbientMath.burst(0L, java.util.Random(1), reduce = false).size)
    }
}
