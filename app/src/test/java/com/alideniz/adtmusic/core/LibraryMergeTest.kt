package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMergeTest {
    @Test fun ilkEsitlemedeHicbirSeySilinmez() {
        val r = LibraryMerge.sets(null, setOf("a", "b"), setOf("b", "c"))
        assertEquals(setOf("a", "b", "c"), r.keep)
        assertEquals(setOf("c"), r.addLocal)
        assertTrue(r.removeLocal.isEmpty())
        assertTrue(r.remoteOutdated)
    }

    @Test fun begeniKaldirilincaBuluttanGeriGelmez() {
        // Eski hata: "b" beğenisi kaldırıldı, eşitlemede bulut onu geri getiriyordu
        val r = LibraryMerge.sets(setOf("a", "b"), setOf("a"), setOf("a", "b"))
        assertEquals(setOf("a"), r.keep)
        assertTrue(r.addLocal.isEmpty())
        assertTrue(r.remoteOutdated)
    }

    @Test fun oburCihazdaSilinenBuradaDaSilinir() {
        val r = LibraryMerge.sets(setOf("a", "b"), setOf("a", "b", "yeni"), setOf("a"))
        assertEquals(setOf("a", "yeni"), r.keep)
        assertEquals(setOf("b"), r.removeLocal)
    }

    @Test fun degisiklikYoksaYazmaGerekmez() {
        val s = setOf("a", "b")
        assertFalse(LibraryMerge.sets(s, s, s).remoteOutdated)
        assertFalse(LibraryMerge.sets(null, s, s).remoteOutdated)
    }

    @Test fun bozukBulutBelgesiKutuphaneyiSilmez() {
        val many = (1..40).map { "s$it" }.toSet()
        val r = LibraryMerge.sets(many, many, emptySet())
        assertEquals(many, r.keep)
        assertTrue(r.removeLocal.isEmpty())
        assertTrue(r.remoteOutdated)
        // Küçük kütüphanede bilerek silinen birkaç öğe yine de geçer
        assertEquals(emptySet<String>(), LibraryMerge.sets(setOf("a", "b"), setOf("a", "b"), emptySet()).keep)
    }

    @Test fun eskiSurumunEksigiSilmeSayilmaz() {
        val base = listOf("a", "b", "c")
        // Eski masaüstü, telefonda listeye eklenen "c"yi hiç almamıştı
        assertEquals(base, LibraryMerge.ordered(base, base, listOf("a", "b"), trustRemovals = false).sorted())
        val r = LibraryMerge.sets(setOf("a", "b"), setOf("a", "b"), setOf("a"), trustRemovals = false)
        assertTrue(r.removeLocal.isEmpty())
        // Ama bu cihazda silinen yine silinir
        assertEquals(setOf("a"), LibraryMerge.sets(setOf("a", "b"), setOf("a"), setOf("a", "b"), trustRemovals = false).keep)
    }

    @Test fun listeSarkilari() {
        val base = listOf("a", "b", "c")
        assertEquals(listOf("c", "a", "d"), LibraryMerge.ordered(base, listOf("c", "a", "b"), listOf("a", "c", "d")))
        // Yalnızca öbür cihaz sıraladıysa onun sırası
        assertEquals(listOf("c", "b", "a"), LibraryMerge.ordered(base, base, listOf("c", "b", "a")))
        assertEquals(listOf("a", "x", "y"), LibraryMerge.ordered(null, listOf("a", "x"), listOf("y", "a")))
    }

    @Test fun tekDeger() {
        assertEquals("yeni", LibraryMerge.value("eski", "eski", "yeni"))
        assertEquals("ben", LibraryMerge.value("eski", "ben", "sen"))
        assertEquals("ben", LibraryMerge.value(null, "ben", "sen"))
    }
}
