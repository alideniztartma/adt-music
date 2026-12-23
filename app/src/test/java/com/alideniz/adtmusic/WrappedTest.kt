package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.HomeCache
import com.alideniz.adtmusic.data.HomeFeed
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.CollectionRef
import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.WrappedPeriod
import com.alideniz.adtmusic.data.computeWrapped
import com.alideniz.adtmusic.data.db.HistoryRow
import com.alideniz.adtmusic.data.db.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class WrappedTest {

    private fun at(day: Int, hour: Int, minute: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.MARCH, day, hour, minute) }.timeInMillis

    private fun row(id: String, artist: String, playedAt: Long, ms: Long, duration: Long = 200) =
        HistoryRow(SongEntity(id, "Şarkı $id", artist, null, duration, null, addedAt = 0), playedAt, ms)

    private val now = at(20, 21)

    @Test fun ayOzeti() {
        val rows = listOf(
            row("a", "Biri", at(18, 21), 200_000), row("a", "Biri", at(19, 21), 200_000), row("b", "Biri", at(19, 22), 100_000),
            row("c", "Öteki", at(20, 20), 10_000), // atlanmış
            row("z", "Eski", at(1, 10) - 40L * 86_400_000, 200_000), // geçen aydan
        )
        val w = computeWrapped(rows, WrappedPeriod.MONTH, now = now)!!
        assertEquals(3, w.plays)
        assertEquals("a", w.topSongs.first().song.id)
        assertEquals("Biri", w.topArtists.first().name)
        assertEquals(1, w.skips)
        assertEquals(2, w.longestStreak)
        assertEquals(21, w.peakHour)
        assertEquals(20, w.totalDays)
        assertEquals(8L, w.minutes) // 510 sn
    }

    @Test fun kisaDinlemelerGunlukToplamdaKaybolmaz() {
        // Eski hata: her dinleme ayrı ayrı dakikaya yuvarlanıyordu, 50 sn'lik 6 dinleme 0 dakika sayılıyordu
        val rows = (0 until 6).map { row("s$it", "Biri", at(20, 10, it), 50_000) }
        val w = computeWrapped(rows, WrappedPeriod.MONTH, now = now)!!
        assertEquals(5L, w.calendar.last())
        assertEquals(5L, w.bigDay!!.second)
    }

    @Test fun veriYoksaOzetYok() {
        assertNull(computeWrapped(emptyList(), WrappedPeriod.ALL, now = now))
        assertNull(computeWrapped(listOf(row("a", "B", at(20, 1), 3_000)), WrappedPeriod.ALL, now = now))
        assertNotNull(computeWrapped(listOf(row("a", "B", at(20, 1), -1)), WrappedPeriod.ALL, now = now))
    }

    @Test fun seri() {
        val day = 86_400_000L
        val t = System.currentTimeMillis()
        val s = Insights.streak(listOf(row("a", "B", t - day, 60_000), row("a", "B", t - 2 * day, 60_000), row("a", "B", t - 9 * day, 60_000)))
        assertEquals(2, s.current)
        assertEquals(false, s.listenedToday)
        assertEquals(3, s.totalDays)
    }

    @Test fun anaSayfaKaydedilipAcilir() {
        val song = Song("id1", "Ad \"tırnaklı\"", "Biri", "https://x/k.jpg", 12, "https://x/kanal")
        val ref = CollectionRef("u", "Albüm", "Biri", null, CollectionKind.ALBUM, 9)
        val feed = HomeFeed(listOf(song), song, listOf(song), listOf(ref), listOf(ref), emptyList())
        val back = HomeCache.decode(HomeCache.encode(feed, 77))
        assertEquals(feed, back.feed)
        assertEquals(77L, back.at)
    }
}
