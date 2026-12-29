package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagesTest {
    private fun list(total: Int, from: Int) = (from until minOf(from + 100, total)).toList()
    private fun after(total: Int, from: Int) = (from + 100).takeIf { it < total }

    @Test fun uzunListeSonunaKadar() {
        val g = gatherPages(list(730, 0), after(730, 0), 5000) { p -> list(730, p) to after(730, p) }
        assertEquals((0 until 730).toList(), g.items)
        assertTrue(g.complete)
    }

    @Test fun sinirdaDurur() {
        val g = gatherPages(list(730, 0), after(730, 0), 300) { p -> list(730, p) to after(730, p) }
        assertEquals(300, g.items.size)
        assertFalse(g.complete)
    }

    @Test fun takilanSayfaYenidenDenenir() {
        var tries = 0
        val g = gatherPages(list(200, 0), after(200, 0), 5000) { p -> if (tries++ == 0) error("koptu"); list(200, p) to after(200, p) }
        assertEquals(200, g.items.size)
        assertTrue(g.complete)
    }

    @Test fun acilmayanSayfadaEldekilerKalir() {
        val g = gatherPages(list(400, 0), after(400, 0), 5000) { p -> if (p == 200) error("yok"); list(400, p) to after(400, p) }
        assertEquals(200, g.items.size)
        assertFalse(g.complete)
    }

    @Test fun bosSayfalardaSonsuzaKadarDonmez() {
        var asked = 0
        val g = gatherPages(listOf(1), 1, 5000) { p -> asked++; emptyList<Int>() to p + 1 }
        assertEquals(2, asked)
        assertTrue(g.complete)
    }
}
