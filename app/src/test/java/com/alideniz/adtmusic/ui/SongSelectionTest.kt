package com.alideniz.adtmusic.ui

import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.SongSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSelectionTest {
    private fun s(id: String) = Song(id, id, "Sanatçı", null)
    private val liste = listOf(s("a"), s("b"), s("c"), s("b"))

    @Test fun listeSirasiylaVeBirKez() {
        val sel = SongSelection(); sel.start(liste[2]); sel.toggle("b")
        assertEquals(listOf("b", "c"), sel.pick(liste).map { it.id })
    }

    @Test fun tumuVeHicbiri() {
        val sel = SongSelection(); sel.start(liste[0])
        sel.toggleAll(liste); assertEquals(3, sel.pick(liste).size)
        sel.toggleAll(liste); assertTrue(sel.pick(liste).isEmpty()); assertTrue(sel.active)
    }

    @Test fun suzulmusListedeOncekiSecimKalir() {
        val sel = SongSelection(); sel.start(liste[0]); sel.toggleAll(listOf(liste[2]))
        assertEquals(listOf("a", "c"), sel.pick(liste).map { it.id })
        sel.clear(); assertFalse(sel.active); assertTrue(sel.ids.isEmpty())
    }
}
