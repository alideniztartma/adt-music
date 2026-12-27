package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LongTracksTest {
    private val hour = 3600L

    @Test fun yaridaKalanHatirlanir() {
        val s = LongTracks.remember("", "a", 25 * 60_000L, hour)
        assertEquals(25 * 60_000L, LongTracks.position(s, "a"))
        assertNull(LongTracks.position(s, "b"))
        // Yeniden dinlenince eski konumun yerine geçer
        assertEquals("a|1800000,b|70000", LongTracks.remember(LongTracks.remember(s, "b", 70_000, hour), "a", 1_800_000, hour))
    }

    @Test fun kisaSarkiBastanBaslar() = assertEquals("", LongTracks.remember("", "a", 120_000, 240))

    @Test fun basiVeSonu() {
        val s = LongTracks.remember("", "a", 600_000, hour)
        assertEquals("başa dönüp hemen çıkınca eski yer kalır", s, LongTracks.remember(s, "a", 5_000, hour))
        assertEquals("bitince unutulur", "", LongTracks.remember(s, "a", hour * 1000 - 10_000, hour))
    }

    @Test fun bozukKayitVeSinir() {
        assertNull(LongTracks.position("bozuk,|5,a|x", "a"))
        var s = ""
        repeat(60) { s = LongTracks.remember(s, "id$it", 100_000L + it, hour) }
        assertEquals(40, s.split(',').size)
        assertEquals(100_059L, LongTracks.position(s, "id59"))
        assertNull(LongTracks.position(s, "id5"))
    }
}
