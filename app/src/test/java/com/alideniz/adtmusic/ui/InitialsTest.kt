package com.alideniz.adtmusic.ui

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
}
