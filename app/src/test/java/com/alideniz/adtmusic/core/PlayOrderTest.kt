package com.alideniz.adtmusic.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayOrderTest {
    @Test fun karisikSiradaEklenenSarkiHemenSonraGelir() {
        // 5 şarkı karışık: çalan 2; 3. yere yeni şarkı eklendi (eskiler kaydı) ve düzende en sona düştü
        val order = intArrayOf(4, 2, 0, 5, 1, 3)
        assertArrayEquals(intArrayOf(4, 2, 3, 0, 5, 1), PlayOrder.placeNext(order, current = 2, at = 3, count = 1))
        assertArrayEquals(intArrayOf(4, 2, 0, 1, 5, 3), PlayOrder.placeNext(order, current = 2, at = 0, count = 2))
        assertTrue(PlayOrder.isValid(PlayOrder.placeNext(order, 2, 3, 1), 6))
    }

    @Test fun gecersizDuzen() {
        assertFalse(PlayOrder.isValid(intArrayOf(0, 1, 1), 3))
        assertFalse(PlayOrder.isValid(intArrayOf(0, 1), 3))
        assertFalse(PlayOrder.isValid(intArrayOf(0, 3, 1), 3))
        assertTrue(PlayOrder.isValid(intArrayOf(), 0))
    }

    @Test fun tasima() {
        assertEquals(listOf("b", "c", "a"), PlayOrder.moved(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), PlayOrder.moved(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a"), PlayOrder.moved(listOf("a"), 0, 5))
    }

    @Test fun internetsizkenSiradakiIndirilmisSarki() {
        val order = listOf(3, 0, 2, 1)
        assertEquals(2, PlayOrder.nextPlayable(order, current = 0) { it == 2 || it == 3 })
        assertEquals(-1, PlayOrder.nextPlayable(order, current = 0) { it == 3 }) // geride kalan sayılmaz
        assertEquals(-1, PlayOrder.nextPlayable(order, current = 9) { true })
    }

    @Test fun duzenKaydedilipGeriGelir() {
        val order = intArrayOf(7, 2, 5, 3, 0, 1, 6, 4)
        val w = PlayOrder.window(order, start = 2, size = 4) // 2..5
        assertArrayEquals(intArrayOf(0, 3, 1, 2), w)
        assertArrayEquals(w, PlayOrder.decode(PlayOrder.encode(w)))
        assertArrayEquals(intArrayOf(), PlayOrder.decode(""))
    }
}
