package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.HistoryRow
import com.alideniz.adtmusic.data.db.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Şu an çalan, 30 günlük özet ve benzerlik: buluta ne zaman ne yazılır, ne gösterilir. */
class ProfileLiveTest {
    private val a = Song("aaaaaaaaaaa", "Bir", "Lale", null, 200)
    private val b = Song("bbbbbbbbbbb", "İki", "Mavi", null, 180)

    /** Saniye saniye sürer, yapılan yazmaları döndürür. */
    private fun run(seconds: Int, rule: NowRule = NowRule(), start: Long = 1_000_000L, at: (Int) -> Triple<Song?, Boolean, Long>, allowed: (Int) -> Boolean = { true }): List<Pair<Int, NowRule.Act>> =
        (0 until seconds step 5).mapNotNull { t ->
            val (s, playing, pos) = at(t)
            rule.tick(start + t * 1000L, s, playing, pos, (s?.durationSec ?: 0) * 1000, allowed(t))?.let { t to it }
        }

    @Test fun birSarkiBirYazma() {
        val acts = run(200, at = { Triple(a, true, it * 1000L) })
        assertEquals(1, acts.size)
        val w = acts[0].second as NowRule.Act.Write
        assertEquals(15, acts[0].first)
        assertEquals(1_000_000L, w.from) // konum: şarkının başladığı an
        assertEquals(1_000_000L + 200_000 + NowRule.GRACE_MS, w.until)
    }

    @Test fun hizliGecilenYazilmaz() {
        val songs = (0..11).map { Song("s%010d".format(it), "$it", "x", null, 200) }
        val acts = run(120, at = { Triple(songs[it / 10], true, 0L) })
        assertTrue(acts.isEmpty())
    }

    @Test fun duraklatincaBirKezSilinir() {
        val acts = run(150, at = { if (it < 40) Triple(a, true, it * 1000L) else Triple(a, false, 40_000L) })
        assertEquals(listOf(true, false), acts.map { it.second is NowRule.Act.Write })
        assertEquals(60, acts[1].first)
    }

    @Test fun kisaDuraklamaDokunmaz() {
        val acts = run(120, at = { Triple(a, it !in 40..50, it * 1000L) })
        assertEquals(1, acts.size)
    }

    @Test fun kapatincaHemenKalkarVeYazilmaz() {
        val acts = run(100, at = { Triple(a, true, it * 1000L) }, allowed = { it < 30 })
        assertEquals(2, acts.size); assertEquals(NowRule.Act.Clear, acts[1].second); assertEquals(30, acts[1].first)
        assertTrue(run(100, at = { Triple(a, true, it * 1000L) }, allowed = { false }).isEmpty())
    }

    @Test fun ardArdaSarkilar() {
        val acts = run(400, at = { if (it < 200) Triple(a, true, it * 1000L) else Triple(b, true, (it - 200) * 1000L) })
        assertEquals(listOf(a.id, b.id), acts.map { (it.second as NowRule.Act.Write).song.id })
    }

    @Test fun tekrarCalanYenilenir() {
        val acts = run(500, at = { Triple(a, true, (it % 200) * 1000L) })
        assertEquals(3, acts.size) // her turda bir
    }

    private fun row(artist: String, min: Int, hour: Int): HistoryRow {
        val t = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0) }.timeInMillis
        return HistoryRow(SongEntity(artist.take(3).padEnd(11, 'x'), "t", artist, null, 200, null), t, min * 60_000L)
    }

    @Test fun ozet() {
        val s = ListenStats.of(listOf(row("Lale - Topic", 50, 22), row("Lale", 20, 23), row("Mavi", 30, 9), row("Ada", 5, 9), row("Son", 2, 9)))
        assertEquals(107, s.minutes)
        assertEquals(listOf("Lale" to 70, "Mavi" to 30, "Ada" to 5), s.artists)
        assertEquals("akşam", ListenStats.PARTS[s.part])
        assertEquals(s, ListenStats.fromCloud(s.toCloud()))
        assertFalse(ListenStats.of(emptyList()).hasSummary)
    }

    @Test fun bozukBelgeZararVermez() {
        val s = ListenStats.fromCloud(mapOf("min" to -5L, "part" to 99L, "top" to listOf("x", mapOf("n" to "A", "m" to 9_999_999_999L)), "ka" to listOf(1L, "kısa")))
        assertEquals(0, s.minutes); assertEquals(-1, s.part); assertEquals(ListenStats.DAYS * 1440, s.artists.single().second); assertTrue(s.artistKeys.isEmpty())
        assertNull(NowPlaying.fromCloud(mapOf("songId" to "kötü", "from" to 1L, "until" to 2L)))
        val n = NowPlaying.fromCloud(mapOf("songId" to a.id, "title" to "t", "artist" to "a", "from" to 1_000L, "until" to Long.MAX_VALUE))
        assertNotNull(n); assertEquals(1_000L + 6 * 3_600_000L, n!!.until)
    }

    private fun stats(artists: List<String>, songs: List<String>) = ListenStats(artistKeys = artists.map(ListenStats::hash), songKeys = songs.map(ListenStats::hash))
    private fun match(names: List<String>, songs: List<String>, f: ListenStats) = TasteMatch.of(names, names.map(ListenStats::hash), songs.map(ListenStats::hash), f)
    private fun n(p: String, k: Int) = (1..k).map { "$p$it" }

    @Test fun benzerlik() {
        val me = n("sanatçı", 10); val songs = n("şarkı", 20)
        // Az veri: hiçbir şey gösterilmez
        assertNull(match(me, songs, stats(n("sanatçı", 4), songs))); assertNull(match(me, songs, stats(me, n("şarkı", 9)))); assertNull(match(me.take(3), songs, stats(me, songs)))
        // Aynı zevk 100, hiç ortak yok 0
        assertEquals(100, match(me, songs, stats(me, songs))!!.percent)
        val none = match(me, songs, stats(n("başka", 10), n("öteki", 20)))!!
        assertEquals(0, none.percent); assertTrue(none.artists.isEmpty())
        // Üç ortak sanatçı: adları benden gelir, arada bir değer
        val some = match(me, songs, stats(me.take(3) + n("başka", 7), n("öteki", 20)))!!
        assertEquals(me.take(3), some.artists); assertTrue("${some.percent}", some.percent in 20..70)
        // Yer değiştirince aynı
        assertEquals(Insights.likeness(me, songs, me.take(3) + "z", songs.take(4)), Insights.likeness(me.take(3) + "z", songs.take(4), me, songs))
    }
}
