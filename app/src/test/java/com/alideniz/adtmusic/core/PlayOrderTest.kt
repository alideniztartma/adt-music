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

    @Test fun karistirincaListeninTamamiCalinir() {
        // Eski hata: çalan şarkı düzenin ortasına düşüyor, ondan önce kalanlar hiç çalınmıyordu
        repeat(50) { seed ->
            val o = PlayOrder.shuffledFrom(20, 7, kotlin.random.Random(seed))
            assertEquals(7, o.first())
            assertTrue(PlayOrder.isValid(o, 20))
        }
        assertTrue(PlayOrder.isValid(PlayOrder.shuffledFrom(5, -1), 5))
    }

    @Test fun karisikSirayaEklemeVeCikarma() {
        val o = PlayOrder.inserted(intArrayOf(2, 0, 1), at = 1, count = 2)
        assertArrayEquals(intArrayOf(4, 0, 3), o.copyOf(3))
        assertEquals(setOf(1, 2), o.drop(3).toSet())
        assertArrayEquals(intArrayOf(2, 0, 1), PlayOrder.removed(o, 1, 3))
        assertTrue(PlayOrder.isValid(PlayOrder.inserted(intArrayOf(), 0, 9), 9))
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

    @Test fun varOlanSarkiyiCogaltmadanSiradakiYap() {
        val order = intArrayOf(3, 0, 2, 1)
        assertArrayEquals(intArrayOf(3, 0, 1, 2), PlayOrder.existingNext(order, 0, 1))
        assertArrayEquals(order, PlayOrder.existingNext(order, 0, 0))
        assertArrayEquals(order, PlayOrder.existingNext(order, 8, 1))
        assertEquals(2, PlayOrder.nextIndex(2, 0, 5))
        assertEquals(3, PlayOrder.nextIndex(2, 4, 5))
        assertEquals(null, PlayOrder.nextIndex(2, 2, 5))
    }

    @Test fun silmedenSonraKaristirmaDuzeniVeGeriAlmaKorunur() {
        val order = intArrayOf(3, 0, 2, 1, 4)
        val actualOrder = PlayOrder.afterRemoving(order, listOf(1, 4))
        assertArrayEquals(intArrayOf(2, 0, 1), actualOrder)
        val expected = listOf("a", "c", "d")
        assertTrue(PlayOrder.canUndo(expected, expected, actualOrder, actualOrder.copyOf()))
        assertFalse(PlayOrder.canUndo(expected, expected + "yeni", actualOrder, intArrayOf(2, 0, 1, 3)))
        assertFalse(PlayOrder.canUndo(expected, listOf("a", "d", "c"), actualOrder, actualOrder))
        assertFalse(PlayOrder.canUndo(expected, expected, actualOrder, intArrayOf(0, 1, 2)))
    }
}
