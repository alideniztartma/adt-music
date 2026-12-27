package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterTimingTest {
    private fun split(s: String) = LetterTiming.letters(s).toList().let { at -> at.mapIndexed { i, a -> s.substring(a, at.getOrElse(i + 1) { s.length }) } }

    @Test fun harflerBolunmez() {
        assertEquals(listOf("ş", "ı", "k", " ", "İ"), split("şık İ"))
        assertEquals(listOf("s\u0327", "a"), split("s\u0327a")) // ayrı yazılmış çengel
        assertEquals(listOf("❤\uFE0F", "👍🏽", "👨\u200D👩\u200D👧", "a"), split("❤\uFE0F👍🏽👨\u200D👩\u200D👧a"))
        assertEquals(listOf("🇹🇷", "🇩🇪"), split("🇹🇷🇩🇪"))
        assertEquals(emptyList<String>(), split(""))
    }

    @Test fun satirZamaniHarflereYayilir() {
        val p = LetterTiming.plan("Şehir susar", 3_000)
        assertEquals(11, p.size)
        assertEquals(0f, p.start[0], 0f)
        for (i in 1 until p.size) assertTrue(p.start[i] > p.start[i - 1])
        // Son harf, sonraki satır gelmeden biter
        assertTrue("${p.endMs}", p.endMs <= 2_410f + 300f)
        assertTrue(p.blank[5])
        assertEquals(0f, p.progress(4, 0f), 0f)
        assertEquals(1f, p.progress(0, p.endMs), 0f)
        assertEquals(1f, p.progress(10, p.endMs), 0f)
    }

    @Test fun hizliSatirVeUzunAra() {
        // Çok hızlı satır: süreler geriye gitmez, sıfıra bölünmez
        val fast = LetterTiming.plan("Bir iki üç dört beş altı yedi", 400)
        assertTrue(fast.start.last() <= 400f)
        assertTrue(fast.length.all { it > 0f })
        // Araya çalgı girince harfler sürünmez
        val slow = LetterTiming.plan("Haydi", 20_000)
        assertTrue(slow.endMs < 2_500f)
        assertEquals(0f, LetterTiming.plan("", 1_000).endMs, 0f)
        assertEquals(1, LetterTiming.plan("♪", 5_000).size)
    }

    @Test fun kelimeZamaninaUyar() {
        val words = listOf(Lrc.Word(0, 100), Lrc.Word(4, 1_000), Lrc.Word(7, 1_600))
        val p = LetterTiming.plan("Bir iki", 5_000, words)
        assertEquals(100f, p.start[0], 0.5f)
        assertEquals(1_000f, p.start[4], 0.5f)
        assertTrue(p.start[2] < 1_000f)
        assertEquals(1_400f, p.start[6], 0.5f) // 600 ms, üç harf
        // Kelimeden sonraki uzun sessizlik kelimeyi uzatmaz
        val gap = LetterTiming.plan("Bir iki", 30_000, listOf(Lrc.Word(0, 0), Lrc.Word(4, 20_000)))
        assertTrue(gap.start[2] < 2_000f)
        assertTrue(gap.endMs < 23_000f)
        // İlk kelimenin zamanı yoksa baştan başlar
        assertEquals(0f, LetterTiming.plan("Bir iki", 5_000, listOf(Lrc.Word(4, 1_000))).start[0], 0f)
    }

    @Test fun buyukHarfteKelimeYerleri() {
        val tr = java.util.Locale("tr")
        val w = LetterTiming.upperWords("weiß iki", listOf(Lrc.Word(0, 0), Lrc.Word(5, 900))) { it.uppercase(tr) }
        assertEquals(listOf(0, 6), w.map { it.at })
        assertEquals('İ', "weiß iki".uppercase(tr)[w[1].at])
    }

    @Test fun bitisikYaziYerindenOynamaz() {
        assertTrue(LetterTiming.plan("حبيبي", 2_000).joined.all { it })
        assertFalse(LetterTiming.plan("שלום ğüşiöç", 2_000).joined.any { it })
    }
}
