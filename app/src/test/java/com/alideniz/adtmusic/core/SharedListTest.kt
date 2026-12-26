package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedListTest {
    private fun id(i: Int) = "abcdefgh%03d".format(i)

    @Test fun gidipGelir() {
        val ids = (1..3).map(::id)
        val p = SharedList.parse(SharedList.link("Uzun yol & şarkılar", ids))!!
        assertEquals("Uzun yol & şarkılar", p.title)
        assertEquals(ids, p.ids)
    }

    @Test fun mesajinIcindenBulur() {
        val songs = (1..60).map { Triple(id(it), "Şarkı $it", "Biri") }
        val m = SharedList.message("Yolda", songs)
        assertTrue(m.startsWith("Yolda · 60 şarkı"))
        assertTrue("ve 48 şarkı daha" in m)
        val p = SharedList.parse("Bak ne buldum\n$m")!!
        assertEquals(SharedList.MAX, p.ids.size)
        assertEquals("Yolda", p.title)
    }

    @Test fun baskaBaglantilaraKarismaz() {
        assertNull(SharedList.parse("https://www.youtube.com/watch?v=abcdefgh001"))
        assertNull(SharedList.parse("https://www.youtube.com/playlist?list=PLabc"))
        assertNull(SharedList.parse("https://www.youtube.com/watch_videos?video_ids=bozuk"))
    }
}
