package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.TasteProfile
import com.alideniz.adtmusic.data.cloud.Blends
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MixtapeTest {

    @Test fun davetKoduCozumleme() {
        assertEquals("X7K2P9", Blends.codeOf("https://alideniz.me/mixtape/?k=X7K2P9"))
        assertEquals("X7K2P9", Blends.codeOf("adtmusic://blend/x7k2p9"))
        assertEquals("X7K2P9", Blends.codeOf("x7k2p9"))
        assertEquals("X7K2P9", Blends.codeOf("Kod: X7K2P9"))
        // Paylaşılan davet mesajının tamamı
        val msg = Blends.inviteText("X7K2P9", "Ali")
        assertEquals("X7K2P9", Blends.codeOf(msg))
        assertNull(Blends.codeOf(""))
        assertNull(Blends.codeOf("12"))
    }

    @Test fun sanatciAdlari() {
        assertEquals(listOf("Sezen Aksu"), Insights.artistsOf("Sezen Aksu - Topic"))
        assertEquals(listOf("Tarkan"), Insights.artistsOf("TarkanVEVO".replace("VEVO", " VEVO")).map { it.trim() })
        assertEquals(listOf("Mabel Matiz", "Ezhel"), Insights.artistsOf("Mabel Matiz feat. Ezhel"))
        assertEquals(listOf("A", "B", "C").map { it + "x" }, Insights.artistsOf("Ax, Bx & Cx"))
        // "ve" bölünmemeli (grup adları)
        assertEquals(listOf("Mor ve Ötesi"), Insights.artistsOf("Mor ve Ötesi"))
    }

    private fun song(id: String, artist: String) = Song(id, "Şarkı $id", artist, null)

    @Test fun uyumYuzdesi() {
        val a = TasteProfile("A", listOf("Sezen Aksu", "Tarkan", "Manga"), listOf(song("1", "Sezen Aksu"), song("2", "Tarkan"), song("3", "Manga")))
        val b = TasteProfile("B", listOf("Sezen Aksu - Topic", "Tarkan"), listOf(song("1", "Sezen Aksu - Topic"), song("9", "Tarkan")))
        val ayni = Insights.compare(a, a)
        val benzer = Insights.compare(a, b)
        val farkli = Insights.compare(a, TasteProfile("C", listOf("Metallica"), listOf(song("x", "Metallica"))))
        // Hiç ortak noktası olmayan da 0 değil (Spotify gibi taban), ama benzerden düşük
        assertTrue(farkli.percent in 40..55)
        assertTrue("benzer=${benzer.percent} farkli=${farkli.percent}", benzer.percent > farkli.percent)
        assertTrue(ayni.percent >= 90)
        // "- Topic" eki eşleşmeyi bozmamalı
        assertTrue(benzer.commonArtists.isNotEmpty())
        assertEquals(1, benzer.commonSongs.size)
        // Etiket yüzdeden türetilir (ekranda çelişki olmasın)
        assertEquals(Insights.labelFor(benzer.percent), benzer.label)
    }

    @Test fun veriYoksaBilinmiyor() {
        val bos = TasteProfile("B", emptyList(), emptyList())
        val a = TasteProfile("A", listOf("Tarkan"), listOf(song("1", "Tarkan")))
        assertEquals(-1, Insights.compare(a, bos).percent)
    }
}
