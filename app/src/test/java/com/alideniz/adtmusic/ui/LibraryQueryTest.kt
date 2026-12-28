package com.alideniz.adtmusic.ui

import com.alideniz.adtmusic.ui.components.matchesTextQuery
import com.alideniz.adtmusic.ui.components.queryWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryQueryTest {
    @Test fun turkceAramaVeAciklama() {
        val words = queryWords("  ask\tŞARKISI  ")
        assertEquals(listOf("ask", "sarkisi"), words)
        assertTrue(matchesTextQuery("Aşk şarkısı · gece yolculuğu", words))
        assertTrue(matchesTextQuery("AŞK ŞARKISI", words))
        assertFalse(matchesTextQuery("Aşk listesi", words))
        assertTrue(matchesTextQuery("Herhangi liste", queryWords("  ")))
    }
}
