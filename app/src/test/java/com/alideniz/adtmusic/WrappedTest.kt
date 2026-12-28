package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.HomeCache
import com.alideniz.adtmusic.data.HomeFeed
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.CollectionRef
import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.WrappedPeriod
import com.alideniz.adtmusic.data.StatsPeriod
import com.alideniz.adtmusic.data.computeStats
import com.alideniz.adtmusic.data.computeWrapped
import com.alideniz.adtmusic.data.wrappedUntil
import com.alideniz.adtmusic.ui.screens.wrappedNew
import com.alideniz.adtmusic.data.statsSince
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

    /** Yılbaşı gecesi özet boşalmasın: ocakta "yıl" biten yıldır, yeni yılın dinlemeleri karışmaz. */
    @Test fun ocaktaBitenYil() {
        val jan = Calendar.getInstance().apply { clear(); set(2027, Calendar.JANUARY, 3, 12, 0) }.timeInMillis
        val until = wrappedUntil(WrappedPeriod.YEAR, jan)
        val rows = listOf(row("a", "Biri", at(18, 21), 200_000), row("a", "Biri", at(19, 21), 200_000), row("yeni", "Öteki", jan - 60_000, 200_000))
        val w = computeWrapped(rows, WrappedPeriod.YEAR, now = until)!!
        assertEquals("2026", w.title)
        assertEquals(2, w.plays)
        assertEquals(365, w.totalDays)
        assertEquals(1, w.newSongs)
        assertEquals(12, w.timeline.size)
        assertEquals(now, wrappedUntil(WrappedPeriod.YEAR, now)) // öbür aylarda içinde bulunulan yıl
        assertEquals(jan, wrappedUntil(WrappedPeriod.MONTH, jan))
    }

    @Test fun anaSayfadaBirKezOneCikar() {
        fun day(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m, d, 12, 0) }.timeInMillis
        assertEquals(false, wrappedNew(0, day(2026, Calendar.DECEMBER, 5)))
        assertEquals(true, wrappedNew(0, day(2026, Calendar.DECEMBER, 27)))
        assertEquals(false, wrappedNew(2026, day(2026, Calendar.DECEMBER, 28)))
        assertEquals("ocakta aynı yıl yeniden çıkmaz", false, wrappedNew(2026, day(2027, Calendar.JANUARY, 2)))
        assertEquals("aralıkta görmeyene ocakta da gösterilir", true, wrappedNew(2025, day(2027, Calendar.JANUARY, 2)))
        assertEquals(true, wrappedNew(2026, day(2027, Calendar.DECEMBER, 25)))
        assertEquals(false, wrappedNew(0, day(2027, Calendar.FEBRUARY, 1)))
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

    @Test fun eskiKayitlaraSureUydurulmaz() {
        val w = computeWrapped(listOf(
            row("old", "Biri", at(18, 21), -1), row("new", "Biri", at(20, 20), 32_000),
        ), WrappedPeriod.MONTH, now = now)!!
        assertEquals(32_000L, w.measuredMs)
        assertEquals(0L, w.minutes)
        assertEquals(1, w.unknownDurationPlays)
        assertEquals(2, w.calendarActive.count { it })
        assertEquals(0L, w.weekdayMinutes.sum())
        assertEquals(2, w.weekdayPlays.sum())
        assertEquals(0L, w.longestSession)
    }

    @Test fun tumZamanlardaTakvimSonYiliSeriTumGecmisiKapsar() {
        val ancient = at(1, 12) - 430L * 86_400_000L
        val rows = listOf(
            row("a", "A", ancient, 120_000),
            row("a", "A", ancient + 86_400_000L, 120_000),
            row("a", "A", ancient + 2 * 86_400_000L, 120_000),
            row("b", "B", at(20, 10), 60_000),
        )
        val w = computeWrapped(rows, WrappedPeriod.ALL, now = now)!!
        assertEquals(7L, w.minutes)
        assertEquals(365, w.totalDays)
        assertEquals(1, w.activeDays)
        assertEquals(4, w.periodActiveDays)
        assertEquals(1, w.calendarActive.count { it })
        assertEquals(3, w.longestStreak)
        assertEquals("a", w.firstEver!!.first.id)
    }

    @Test fun zamanDilimiGunBaslangiciYazSaatiGecisindeYerelGunleUyusur() {
        val old = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Australia/Sydney"))
            val date = Calendar.getInstance().apply { clear(); set(2026, Calendar.OCTOBER, 4, 12, 0) }
            val start = com.alideniz.adtmusic.data.dayStartMs(com.alideniz.adtmusic.data.epochDay(date.timeInMillis))
            val zero = Calendar.getInstance().apply { timeInMillis = start }
            assertEquals(4, zero.get(Calendar.DAY_OF_MONTH))
            assertEquals(0, zero.get(Calendar.HOUR_OF_DAY))
        } finally {
            java.util.TimeZone.setDefault(old)
        }
    }

    @Test fun wrappedDokunmaAnimasyonuGuvenliIlerletir() {
        fun decide(p: Float, finishing: Boolean = false, moving: Boolean = false, last: Boolean = false, reduced: Boolean = false) =
            com.alideniz.adtmusic.ui.screens.wrappedTapAction(p, finishing, moving, last, reduced).name
        assertEquals("FINISH_REVEAL", decide(.35f))
        assertEquals("IGNORE", decide(.45f, finishing = true))
        assertEquals("NEXT_CHAPTER", decide(1f, finishing = true))
        assertEquals("IGNORE", decide(1f, moving = true))
        assertEquals("IGNORE", decide(1f, last = true))
        assertEquals("NEXT_CHAPTER", decide(0f, reduced = true))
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

    // ---------------------------------------------------------------- istatistik sayfası

    @Test fun haftaIstatistigi() {
        val rows = listOf(
            row("a", "Biri", at(20, 20), 600_000), row("a", "Biri", at(20, 21, -30), 300_000), row("b", "Öteki", at(18, 21), 300_000),
            row("c", "Öteki", at(14, 9), 60_000), row("k", "Biri", at(20, 19), 5_000), // atlanan şarkı çalma sayılmaz, süresi sayılır
            row("z", "Eski", at(13, 9), 120_000), // önceki 7 gün
        )
        val s = computeStats(rows, StatsPeriod.WEEK, now)!!
        assertEquals(7, s.bars.size)
        assertEquals("Bugün", s.bars.last().title)
        assertEquals(905_000L, s.bars.last().ms)
        assertEquals(60_000L, s.bars.first().ms)
        assertEquals("Ct", s.bars.first().label) // 14 Mart 2026 cumartesi
        assertEquals(1_265_000L, s.totalMs)
        assertEquals(120_000L, s.previousMs)
        assertEquals(1_265_000L / 7, s.dailyMs)
        assertEquals(4, s.plays)
        assertEquals(3, s.songCount)
        assertEquals("a", s.topSongs.first().song.id)
        assertEquals(true, s.peakHour!! in 19..20)
    }

    @Test fun yeniKullanicidaOrtalamaVeAylar() {
        val rows = listOf(row("a", "Biri", at(19, 10), 600_000), row("a", "Biri", at(20, 10), 600_000))
        val w = computeStats(rows, StatsPeriod.MONTH, now)!!
        assertNull(w.previousMs)
        assertEquals("Uygulama iki gündür kullanılıyor: 30'a bölünmez", 600_000L, w.dailyMs)
        val all = computeStats(rows, StatsPeriod.ALL, now)!!
        assertEquals("Yeni kullanıcıda son 6 ay yeter", 6, all.bars.size)
        assertEquals("Mart 2026", all.bars.last().title)
        assertEquals("Ekim 2025", all.bars.first().title)
        assertEquals(1_200_000L, all.bars.last().ms)
        assertNull(computeStats(emptyList(), StatsPeriod.WEEK, now))
        assertEquals(true, statsSince(StatsPeriod.WEEK, now) <= at(7, 0))
    }
}
