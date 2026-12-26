package com.alideniz.adtmusic.playback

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
}
