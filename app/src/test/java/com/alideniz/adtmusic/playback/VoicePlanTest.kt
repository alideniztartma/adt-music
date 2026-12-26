package com.alideniz.adtmusic.playback

import com.alideniz.adtmusic.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sesle istenen sözün kütüphanede doğru yere gitmesi. */
class VoicePlanTest {
    private fun s(id: String, title: String, artist: String) = Song(id, title, artist, null, 200, null)
    private val library = listOf(
        s("1", "Gece Vapuru", "Lale Sokağı"), s("2", "Dolunay (Canlı)", "Lale Sokağı"), s("3", "Aşk Şarkısı", "Ada Rüzgârı"),
        s("4", "Bir", "Mor"), s("5", "İki", "Mor"), s("6", "Üç", "Mor"), s("7", "Dört", "Mor"), s("8", "Beş", "Mor"),
        s("9", "Gece", "Peron Dokuz"),
    )
    private val lists = listOf("Uzun Yol", "Spor", "Akşam", "Günlük Karışım")
    private fun plan(q: String) = voicePlan(q, lists, library)
    private fun song(q: String) = (plan(q) as VoicePlan.Songs).songs.map { it.id }

    @Test fun neOldugunuSoylemeyince() {
        assertEquals(VoicePlan.Anything, plan(""))
        assertEquals(VoicePlan.Anything, plan("müzik çal"))
        assertEquals(VoicePlan.Anything, plan("çal"))
    }

    @Test fun raflar() {
        assertEquals(VoicePlan.Liked, plan("Beğenilenleri çal"))
        assertEquals(VoicePlan.Liked, plan("beğendiklerimi oynat"))
        assertEquals(VoicePlan.Downloads, plan("İndirilenleri çal"))
        assertEquals(VoicePlan.Recent, plan("son dinlediklerimi çal"))
    }

    @Test fun listeler() {
        assertEquals(VoicePlan.Playlist(1), plan("spor"))
        assertEquals(VoicePlan.Playlist(0), plan("uzun yol listesini çal"))
        assertEquals(VoicePlan.Playlist(0), plan("yol listemi aç"))
        assertEquals(VoicePlan.Playlist(1), plan("sporu çal"))
        assertEquals(VoicePlan.Playlist(3), plan("günlük karışımı çal"))
        assertEquals(VoicePlan.Playlist(2), plan("AKŞAM çalma listesi"))
    }

    @Test fun sarkilar() {
        assertEquals(listOf("1"), song("Gece Vapuru çal"))
        assertEquals(listOf("1"), song("Lale Sokağı Gece Vapuru"))
        assertEquals(listOf("2"), song("dolunay"))
        assertEquals("Kısa ad uzun adın önüne geçmez", listOf("9"), song("gece"))
        assertEquals(listOf("3"), song("aşk şarkısı"))
    }

    @Test fun sanatci() {
        assertEquals(listOf("4", "5", "6", "7", "8"), song("Mor çal"))
        // Kütüphanede iki şarkısı var: daha çoğu için YouTube, internet yoksa eldekiler
        val web = plan("Lale Sokağı") as VoicePlan.Web
        assertEquals("Lale Sokağı", web.query)
        assertEquals(listOf("1", "2"), web.loose.map { it.id })
    }

    @Test fun kutuphanedeYoksaYouTube() {
        val web = plan("Barış Manço Dönence çal") as VoicePlan.Web
        assertEquals("Barış Manço Dönence", web.query)
        assertTrue(web.loose.isEmpty())
    }
}
