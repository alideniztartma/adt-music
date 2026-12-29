package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileCardTest {
    private fun s(i: Int) = Song("sample%05d".format(i), "Şarkı $i", "Sanatçı", "https://i.ytimg.com/vi/x/hqdefault.jpg", 180)

    @Test fun telefondaSaklananAynenGeriGelir() {
        val c = ProfileCard("Gece \"yolculukları\" ve çay", 3, listOf(s(1), s(2)), showFavs = false, at = 42)
        assertEquals(c, ProfileCard.fromJson(c.toJson()))
        assertEquals(ProfileCard(), ProfileCard.fromJson(null))
        assertEquals(ProfileCard(), ProfileCard.fromJson("bozuk {"))
    }

    @Test fun bulutaYazilanAynenGeriGelirSiraKorunur() {
        val c = ProfileCard("Söz", 2, listOf(s(3), s(1), s(2)), at = 7)
        assertEquals(c, ProfileCard.fromCloud(c.forMe()))
        assertEquals(listOf(s(3), s(1), s(2)), ProfileCard.fromCloud(c.forFriends()).favs)
    }

    @Test fun gizlenenFavoriArkadasBelgesineHicYazilmaz() {
        val c = ProfileCard("Söz", 0, listOf(s(1)), showFavs = false)
        assertEquals(emptyList<Any>(), c.forFriends()["favs"])
        assertFalse("sample00001" in c.forFriends().toString())
        assertTrue("sample00001" in c.forMe().toString())
        // Eski sürümün yorum sorgusu bu alana göre: kartta olursa yorumların yerini kapar
        assertFalse("updatedAt" in c.forFriends())
    }

    @Test fun sinirlarUygulanir() {
        val c = ProfileCard("  çok\n\n boşluklu  " + "a".repeat(200), 99, (0..20).map { s(it % 15) } + Song("kısa", "x", "y", null)).clean()
        assertTrue(c.bio.startsWith("çok boşluklu")); assertEquals(80, c.bio.length)
        assertEquals(0, c.color); assertEquals(10, c.favs.size); assertEquals(10, c.favs.map { it.id }.toSet().size)
        assertTrue(ProfileCard(favs = listOf(Song("yol/../x", "x", "y", null))).clean().favs.isEmpty())
    }

    @Test fun baskasininYazdigiAdresKapakOlarakAcilmaz() {
        fun cover(u: String) = ProfileCard.fromCloud(ProfileCard(favs = listOf(s(1).copy(thumbnail = u))).forFriends()).favs[0].thumbnail
        assertEquals("https://i.ytimg.com/vi/sample00001/hqdefault.jpg", cover("https://kotu.example/izle.png"))
        assertEquals("https://i.ytimg.com/vi/sample00001/hqdefault.jpg", cover("https://i.ytimg.com.kotu.example/a.jpg"))
        assertEquals("https://i.ytimg.com/vi/sample00001/hqdefault.jpg", cover("http://i.ytimg.com/a.jpg"))
        assertEquals("https://lh3.googleusercontent.com/a=w120-h120", cover("https://lh3.googleusercontent.com/a=w120-h120"))
    }

    @Test fun rozetAncakAcilincaGider() {
        val c = ProfileCard(badges = listOf("night"), showBadges = false).clean()
        assertTrue(c.badges.isEmpty()); assertFalse("night" in c.forFriends().toString())
        val acik = ProfileCard(badges = listOf("night", "night", "first"), showBadges = true).clean()
        assertEquals(listOf("night", "first"), ProfileCard.fromCloud(acik.forFriends()).badges)
        assertEquals(acik, ProfileCard.fromJson(acik.toJson())); assertEquals(acik, ProfileCard.fromCloud(acik.forMe()))
        assertFalse("listen" in acik.forFriends().keys)
    }

    @Test fun haftaninSarkisiYediGunSonraKalkar() {
        val gun = 86_400_000L
        val c = ProfileCard(week = s(4), weekAt = 100 * gun, at = 1)
        assertEquals(s(4), c.weekSong(106 * gun)); assertEquals(null, c.weekSong(107 * gun)); assertEquals(null, c.weekSong(90 * gun))
        assertEquals(c, ProfileCard.fromJson(c.toJson())); assertEquals(c, ProfileCard.fromCloud(c.forFriends()))
        assertEquals(null, ProfileCard.fromCloud(c.forFriends() + ("week" to mapOf("songId" to "yol/../x", "title" to "x", "artist" to "y"))).week)
    }

    /** 2.9'un telefonda sakladığı kart yeni alanlar olmadan da açılır. */
    @Test fun eskiKartAcilir() {
        val c = ProfileCard.fromJson("""{"bio":"Söz","color":2,"showFavs":true,"at":5,"favs":[{"id":"sample00001","t":"Şarkı 1","a":"Sanatçı","c":"","d":180}]}""")
        assertEquals("Söz", c.bio); assertEquals(1, c.favs.size); assertFalse(c.showBadges); assertEquals(null, c.week)
    }
}
