package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DeskClockTest {
    @Test fun geceSaatleri() = assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 22, 23), (0..23).filter(DeskClock::isNight))

    @Test fun yaziYerindeDurmaz() {
        val all = (0 until 1440).map(DeskClock::drift)
        all.forEach { (x, y) -> assertTrue(x in -1f..1f && y in -1f..1f) }
        all.zipWithNext { a, b -> assertTrue(abs(a.first - b.first) + abs(a.second - b.second) > 0.05f) }
        // Ekranın her yanına eşit uğrar
        assertEquals(0f, all.map { it.first }.average().toFloat(), 0.02f)
        assertEquals(0f, all.map { it.second }.average().toFloat(), 0.02f)
    }

    @Test fun sozSatirlari() {
        val t = listOf(1_000L, 5_000L, 9_000L, 12_000L); val s = listOf("bir", "iki", "", "üç")
        assertEquals("" to "bir", DeskClock.lines(t, s, 0))
        assertEquals("bir" to "iki", DeskClock.lines(t, s, 1_000))
        assertEquals("iki" to "üç", DeskClock.lines(t, s, 8_999))
        assertEquals("" to "üç", DeskClock.lines(t, s, 10_000))
        assertEquals("üç" to "", DeskClock.lines(t, s, 99_000))
        assertEquals("" to "", DeskClock.lines(emptyList(), emptyList(), 5))
    }
}
