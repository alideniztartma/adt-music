package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixOrderTest {

    /** "a1" = a sanatçısının 1. şarkısı. */
    private fun spread(vararg s: String) = MixOrder.spread(s.toList()) { it.take(1) }

    @Test fun ayniSanatciArkaArkayaGelmez() {
        val out = spread("a1", "a2", "a3", "b1", "b2", "c1", "c2", "d1")
        out.zipWithNext().forEach { (x, y) -> assertTrue("$out", x.take(1) != y.take(1)) }
    }

    @Test fun hicbirSarkiKaybolmazYaDaIkilenmez() {
        val list = List(50) { "${'a' + it % 7}$it" }
        val out = MixOrder.spread(list) { it.take(1) }
        assertEquals(list.toSet(), out.toSet())
        assertEquals(list.size, out.size)
    }

    @Test fun herTelefondaAyniSonuc() {
        val list = List(40) { "${'a' + it % 4}$it" }
        assertEquals(MixOrder.spread(list) { it.take(1) }, MixOrder.spread(list) { it.take(1) })
    }

    @Test fun zatenDagilmissaDokunmaz() {
        val list = listOf("a1", "b1", "c1", "a2", "b2", "c2")
        assertEquals(list, spread(*list.toTypedArray()))
    }

    @Test fun tekSanatciVarsaSirayiBozmaz() {
        val list = listOf("a1", "a2", "a3", "a4")
        assertEquals(list, spread(*list.toTypedArray()))
    }

    @Test fun sanatcisiBilinmeyenlerBirbiriniIttirmez() {
        val list = listOf("x", "y", "z", "t")
        assertEquals(list, MixOrder.spread(list) { "" })
    }

    @Test fun ilkSarkiBastaKalir() {
        assertEquals("a1", spread("a1", "a2", "b1", "b2").first())
    }
}
