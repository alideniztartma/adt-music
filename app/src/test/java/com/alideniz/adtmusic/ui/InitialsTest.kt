package com.alideniz.adtmusic.ui

import com.alideniz.adtmusic.ui.components.avatarTone
import com.alideniz.adtmusic.ui.components.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test fun basHarfler() {
        assertEquals("MY", initialsOf("Mert Yılmaz"))
        assertEquals("A", initialsOf("Ada"))
        assertEquals("AK", initialsOf("@ada.k"))
        assertEquals("İ", initialsOf("irem"))
        assertEquals("AT", initialsOf("Ali Deniz TARTMA"))
        assertEquals("?", initialsOf("  "))
        assertEquals("?", initialsOf("♥"))
    }

    @Test fun yanYanaDuranlarAyniRenkOlmaz() {
        val adlar = listOf("Ada", "Deniz", "Mert", "Ece", "İrem", "Can", "Su", "Ali", "Zeynep", "Efe")
        for (a in adlar) for (b in adlar) if (a != b) org.junit.Assert.assertNotEquals("$a, $b", avatarTone(a, beside = b), avatarTone(b))
        assertEquals(avatarTone("Ada"), avatarTone("ADA"))
    }
}
