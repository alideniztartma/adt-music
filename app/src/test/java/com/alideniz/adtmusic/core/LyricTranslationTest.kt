package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricTranslationTest {
    private val song = listOf("The night boat is leaving", "", "♪", "Na na na", "The night boat is leaving ", "Lights fall on the water")

    @Test fun nakaratBirKezGider() =
        assertEquals(listOf("The night boat is leaving", "Na na na", "Lights fall on the water"), LyricTranslation.distinct(song))

    @Test fun uzunSozBolunurSatirBolunmez() {
        val lines = (1..200).map { "Satır numarası $it burada duruyor" }
        val parts = LyricTranslation.pack(lines, 500)
        assertEquals(lines, parts.flatten())
        assertTrue(parts.all { p -> p.sumOf { it.length + 1 } <= 500 })
        assertEquals(listOf(listOf("x".repeat(900))), LyricTranslation.pack(listOf("x".repeat(900)), 500))
        assertTrue(LyricTranslation.pack(emptyList()).isEmpty())
    }

    @Test fun ceviriDogruSatirinAltinaGelir() {
        val d = LyricTranslation.distinct(song)
        val map = LyricTranslation.unpack(d, "Gece vapuru kalkıyor\nNa na na\nIşıklar suya düşüyor\n")!!
        assertEquals(
            listOf("Gece vapuru kalkıyor", null, null, null, "Gece vapuru kalkıyor", "Işıklar suya düşüyor"),
            LyricTranslation.spread(song, map),
        )
    }

    @Test fun satirSayisiTutmazsaHicYazilmaz() = assertNull(LyricTranslation.unpack(listOf("a", "b"), "tek satır"))
}
