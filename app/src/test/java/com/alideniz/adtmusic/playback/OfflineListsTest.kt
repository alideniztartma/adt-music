package com.alideniz.adtmusic.playback

import com.alideniz.adtmusic.data.pinnedFirst
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineListsTest {
    @Test fun yalnizcaYeniEklenenIner() {
        val once = mapOf(1L to setOf("a", "b"))
        assertEquals("İlk görüşte hiçbir şey inmez", emptySet<String>(), OfflineLists.added(emptyMap(), once))
        assertEquals(setOf("c"), OfflineLists.added(once, mapOf(1L to setOf("a", "b", "c"))))
        assertEquals("Çıkarılan şarkı bir şey indirmez", emptySet<String>(), OfflineLists.added(once, mapOf(1L to setOf("a"))))
        assertEquals("Yeni işaretlenen liste ötekini etkilemez", emptySet<String>(), OfflineLists.added(once, once + (2L to setOf("x"))))
    }

    @Test fun ayarOkunur() {
        assertEquals(setOf(1L, 5L), OfflineLists.decode("1,5"))
        assertEquals(emptySet<Long>(), OfflineLists.decode(""))
        assertEquals(setOf(3L), OfflineLists.decode("bozuk, 3,"))
    }

    @Test fun tutturulanlarBasaGelir() {
        val l = listOf(1L, 2L, 3L, 4L)
        assertEquals(listOf(4L, 2L, 1L, 3L), pinnedFirst(l, listOf(4L, 2L)) { it })
        assertEquals("Silinmiş liste numarası sorun çıkarmaz", listOf(3L, 1L, 2L, 4L), pinnedFirst(l, listOf(99L, 3L)) { it })
        assertEquals(l, pinnedFirst(l, emptyList()) { it })
    }
}
