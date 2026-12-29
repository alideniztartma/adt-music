package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowcaseTest {
    private fun songs(n: Int) = (1..n).map { Song("s%010d".format(it), "Şarkı $it", "Sanatçı", "https://i.ytimg.com/vi/$it/hqdefault.jpg", 200) }

    @Test fun siraEksikleriTamamlar() {
        assertEquals(Showcase.SECTIONS, Showcase().sections)
        val s = Showcase(order = listOf("rozetler", "olmayan", "simdi", "rozetler")).clean()
        assertEquals(listOf("rozetler", "simdi"), s.sections.take(2))
        assertEquals(Showcase.SECTIONS.toSet(), s.sections.toSet()); assertEquals(Showcase.SECTIONS.size, s.sections.size)
        assertTrue(Showcase(order = Showcase.SECTIONS).clean().isEmpty)
    }

    @Test fun sinirlar() {
        val s = Showcase(
            (1..5).map { ShownList(it.toLong(), "Liste $it", songs(90)) } , (1..9).map { ShownArtist("S$it") } + ShownArtist("s1"), cover = "foto", photo = "x".repeat(Showcase.MAX_PHOTO + 1),
        ).clean()
        assertEquals(3, s.lists.size); assertEquals(60, s.lists[0].songs.size); assertEquals(6, s.artists.size)
        assertNull(s.photo)
        assertTrue(Showcase(listOf(ShownList(1, "Boş", emptyList()))).clean().lists.isEmpty())
    }

    @Test fun kullanilmayanFotografGitmez() {
        val s = Showcase(cover = "renk", photo = "abc")
        assertEquals("", s.toCloud(forFriend = true)["photo"]); assertEquals("abc", s.toCloud(forFriend = false)["photo"])
    }

    @Test fun baskasininAdresi() {
        assertNull(Showcase.safeImage("https://kotu.example/ytimg.com")); assertNull(Showcase.safeImage("http://i.ytimg.com/a")); assertNull(Showcase.safeImage("https://ytimg.com@kotu.example/a")); assertNull(Showcase.safeImage("https://xytimg.com/a"))
        assertEquals("https://lh3.googleusercontent.com/a", Showcase.safeImage("https://lh3.googleusercontent.com/a"))
    }

    @Test fun telefonaYazipOkur() {
        val s = Showcase(listOf(ShownList(7, "Gece", songs(3))), listOf(ShownArtist("A", "https://i.ytimg.com/x"), ShownArtist("B")), "renk", null, listOf("rozetler", "simdi")).clean()
        assertEquals(s, Showcase.fromJson(s.toJson())); assertEquals(s, Showcase.fromCloud(s.toCloud(forFriend = false)))
        assertEquals(Showcase(), Showcase.fromJson(null))
    }
}
