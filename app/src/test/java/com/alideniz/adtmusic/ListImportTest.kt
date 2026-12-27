package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.ListImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListImportTest {
    @Test fun baglantiyiMetindenAyiklar() {
        assertEquals("https://open.spotify.com/playlist/ab12?si=x", ListImport.linkIn("Şu listeye bak: https://open.spotify.com/playlist/ab12?si=x"))
        assertEquals("https://music.youtube.com/playlist?list=PL_1-2", ListImport.linkIn("https://music.youtube.com/playlist?list=PL_1-2"))
        assertNull(ListImport.linkIn("merhaba"))
        assertNull(ListImport.linkIn("https://example.com/playlist/ab12"))
    }

    @Test fun ayniListeAyniAnahtar() {
        assertEquals(ListImport.sourceKey("https://open.spotify.com/playlist/ab12?si=x"), ListImport.sourceKey("https://open.spotify.com/intl-tr/playlist/ab12"))
        assertEquals(ListImport.sourceKey("https://www.youtube.com/playlist?list=PL1"), ListImport.sourceKey("https://music.youtube.com/playlist?list=PL1&si=z"))
    }

    @Test fun sayfadanSarkilar() {
        val p = ListImport.parseSpotify(PAGE)
        assertEquals("Yol", p.name)
        assertEquals(listOf("Gece Vapuru", "Son Vapur", "Hiç Olmayan Şarkı"), p.tracks.map { it.title })
        assertEquals(150L, p.tracks[0].durationSec)
        assertEquals(-1L, p.tracks[2].durationSec)
    }

    companion object {
        /** Gömülü sayfanın kullanılan kadarı (uydurma veri). */
        const val PAGE = "<html><script id=\"__NEXT_DATA__\" type=\"application/json\">" +
            "{\"props\":{\"pageProps\":{\"state\":{\"data\":{\"entity\":{\"type\":\"playlist\",\"name\":\"Yol\",\"trackList\":[" +
            "{\"title\":\"Gece Vapuru\",\"subtitle\":\"Lale Sokağı\",\"duration\":150000}," +
            "{\"title\":\"Son Vapur\",\"subtitle\":\"Lale Sokağı\",\"duration\":188000}," +
            "{\"title\":\"Hiç Olmayan Şarkı\",\"subtitle\":\"Kimse\"}]}}}}}}</script></html>"
    }
}
