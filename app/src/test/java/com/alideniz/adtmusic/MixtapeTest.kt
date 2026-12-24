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

    private fun t(title: String, artist: String, id: String = title + artist) = Song(id, title, artist, null)

    @Test fun klipIleAlbumKaydiAyniSarki() {
        val k = Insights.songKey(t("Kuzu Kuzu", "Tarkan - Topic"))
        assertEquals(k, Insights.songKey(t("Tarkan - Kuzu Kuzu (Official Video)", "netd müzik")))
        assertEquals(k, Insights.songKey(t("Kuzu Kuzu - 2011 Remastered", "Tarkan")))
        assertEquals(k, Insights.songKey(t("Tarkan – Kuzu Kuzu Official Music Video [HD]", "TARKAN")))
        // Başka kayıtlar ve başka sanatçılar ayrı kalır
        listOf(t("Kuzu Kuzu (Remix)", "Tarkan"), t("Kuzu Kuzu (Canlı)", "Tarkan"), t("Kuzu Kuzu - Acoustic", "Tarkan"), t("Kuzu Kuzu", "Manga"))
            .forEach { assertTrue(it.title, Insights.songKey(it) != k) }
        // Başlığı tamamen işaretlerden oluşan şarkı kaybolmaz
        assertEquals("x1", Insights.songKey(t("(...)", "Biri", "x1")))
    }

    @Test fun farkliKayitlarOrtakSayilir() {
        val a = TasteProfile("A", listOf("Tarkan"), listOf(t("Kuzu Kuzu", "Tarkan"), t("Dudu", "Tarkan")))
        val b = TasteProfile("B", listOf("Tarkan"), listOf(t("Tarkan - Kuzu Kuzu (Official Video)", "netd müzik")))
        assertEquals(1, Insights.compare(a, b).commonSongs.size)
        val m = Blends.mix("X7K2P9", "2026-1", "u1" to a, "u2" to b)
        assertEquals(2, m.size)
        assertEquals(setOf("u1", "u2"), m.first().from)
    }

    @Test fun gunlukListe() {
        val a = TasteProfile("A", List(10) { "A$it" }, List(50) { t("a$it", "A${it % 10}") })
        val b = TasteProfile("B", List(10) { "B$it" }, List(50) { t("b$it", if (it < 25) "B${it % 10}" else "A${it % 10}") })
        fun gun(d: Int) = Blends.mix("X7K2P9", "2026-$d", "u1" to a, "u2" to b)
        assertEquals(gun(1), gun(1))
        assertEquals(50, gun(1).size)
        assertEquals(25, gun(1).count { it.from == setOf("u1") })
        // Ertesi gün belirgin biçimde yenilenir
        val ortak = gun(1).map { it.song.id }.toSet() intersect gun(2).map { it.song.id }.toSet()
        assertTrue("$ortak", ortak.size in 15..42)
        // 200 günde: en sevilenler sondakilerden, ortak sanatçılılar tanınmayanlardan daha sık gelir
        val say = (1..200).flatMap { d -> gun(d).map { it.song.id } }.groupingBy { it }.eachCount()
        fun ort(p: String, r: IntRange) = r.map { i -> say.entries.filter { it.key.startsWith("$p$i") && it.key.drop(p.length + "$i".length).first().isUpperCase() }.sumOf { it.value } }.average()
        assertTrue(ort("a", 0..9) > ort("a", 40..49) * 1.3)
        assertTrue(ort("b", 25..34) > ort("b", 15..24))
        // Hiçbir şarkı sonsuza dek dışarıda kalmaz
        assertEquals(100, say.size)
    }

    @Test fun yakinZamanDahaAgir() {
        val gun = 86_400_000L
        assertEquals(1.0, Insights.freshness(0), 1e-9)
        assertEquals(0.65, Insights.freshness(45 * gun), 1e-9)
        assertTrue(Insights.freshness(3650 * gun) in 0.3..0.301)
        assertEquals(1.0, Insights.freshness(-gun), 1e-9) // saati ileri olan telefon
    }
}
