package com.alideniz.adtmusic.data

import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.data.db.HistoryRow
import java.util.Calendar

/** İstatistik sayfasının dönemleri. */
enum class StatsPeriod(val label: String, internal val days: Int) { WEEK("7 gün", 7), MONTH("30 gün", 30), ALL("Tümü", 0) }

/** Grafikte tek bir gün ya da ay. [label] boşsa altına yazı konmaz. */
@Immutable
data class StatBar(val label: String, val title: String, val ms: Long)

@Immutable
data class ListeningStats(
    val totalMs: Long,
    /** Bir önceki aynı uzunluktaki dönem; bilinmiyorsa null. */
    val previousMs: Long?,
    /** Günde ortalama; dönem başlamadan önceki boş günler sayılmaz. */
    val dailyMs: Long,
    val bars: List<StatBar>,
    /** Günün saatlerine göre dinleme (24 değer, ms). */
    val hours: List<Long>,
    /** En çok dinlenen üç saatlik aralığın başı; veri yoksa null. */
    val peakHour: Int?,
    val plays: Int,
    val songCount: Int,
    val artistCount: Int,
    val topSongs: List<RankedSong>,
    val topArtists: List<RankedArtist>,
)

private val DAYS_SHORT = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")

/** Dönemin (ve karşılaştırılacak önceki dönemin) kapsadığı en eski an. */
fun statsSince(period: StatsPeriod, now: Long = System.currentTimeMillis()): Long =
    if (period == StatsPeriod.ALL) 0L else dayStartMs(epochDay(now) - 2L * period.days + 1)

/** @param rows [statsSince]'ten bu yana dinleme geçmişi. Dönemde hiç dinleme yoksa null. */
fun computeStats(rows: List<HistoryRow>, period: StatsPeriod, now: Long = System.currentTimeMillis()): ListeningStats? {
    val today = epochDay(now)
    val first = if (period == StatsPeriod.ALL) Long.MIN_VALUE else today - period.days + 1
    val (inside, before) = rows.filter { it.playedAt <= now }.partition { epochDay(it.playedAt) >= first }
    val counted = inside.filter { it.valid() }
    if (counted.isEmpty()) return null
    val total = inside.sumOf { it.ms() }

    val cal = Calendar.getInstance()
    val bars = if (period == StatsPeriod.ALL) {
        // Son 12 ay
        cal.timeInMillis = now
        val thisMonth = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
        val sums = LongArray(12)
        inside.forEach { r ->
            cal.timeInMillis = r.playedAt
            val i = 11 - (thisMonth - (cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)))
            if (i in 0..11) sums[i] += r.ms()
        }
        sums.mapIndexed { i, ms ->
            val m = thisMonth - 11 + i
            StatBar(MONTHS_SHORT[m % 12], "${MONTHS[m % 12]} ${m / 12}", ms)
        }.let { l -> l.takeLast((12 - l.indexOfFirst { it.ms > 0 }.coerceAtLeast(0)).coerceAtLeast(6)) } // yeni kullanıcıda boş aylar yer kaplamasın
    } else {
        val sums = LongArray(period.days)
        inside.forEach { r -> sums[(epochDay(r.playedAt) - first).toInt()] += r.ms() }
        sums.mapIndexed { i, ms ->
            val day = first + i
            val start = dayStartMs(day)
            cal.timeInMillis = start
            val title = when (day) { today -> "Bugün"; today - 1 -> "Dün"; else -> formatDay(start) }
            val label = if (period == StatsPeriod.WEEK) DAYS_SHORT[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7]
            else if ((today - day) % 7 == 0L) "${cal.get(Calendar.DAY_OF_MONTH)}" else ""
            StatBar(label, title, ms)
        }
    }

    val hours = LongArray(24)
    inside.forEach { r -> cal.timeInMillis = r.playedAt; hours[cal.get(Calendar.HOUR_OF_DAY)] += r.ms() }
    val peak = (0 until 24).maxByOrNull { h -> (0..2).sumOf { hours[(h + it) % 24] } }.takeIf { hours.any { it > 0 } }

    val firstPlayed = epochDay(inside.minOf { it.playedAt })
    // Önceki dönem ancak uygulama o zaman da kullanılıyorsa anlamlıdır
    val previous = if (period == StatsPeriod.ALL || before.none { it.valid() }) null else before.sumOf { it.ms() }
    val activeSpan = if (previous != null) period.days.toLong() else today - firstPlayed + 1

    return ListeningStats(
        totalMs = total,
        previousMs = previous,
        dailyMs = total / activeSpan.coerceAtLeast(1),
        bars = bars,
        hours = hours.toList(),
        peakHour = peak,
        plays = counted.size,
        songCount = counted.distinctBy { it.song.id }.size,
        artistCount = counted.filter { it.song.artist.isNotBlank() }.distinctBy { it.song.artist }.size,
        topSongs = counted.groupBy { it.song.id }.map { (_, l) -> RankedSong(l.first().song.toSong(), l.size, l.sumOf { it.ms() } / 60_000L) }
            .sortedWith(compareByDescending<RankedSong> { it.plays }.thenByDescending { it.minutes }).take(10),
        topArtists = counted.filter { it.song.artist.isNotBlank() }.groupBy { it.song.artist }.map { (name, l) ->
            RankedArtist(name, l.size, l.sumOf { it.ms() } / 60_000L, l.distinctBy { it.song.id }.size, l.firstNotNullOfOrNull { it.song.thumbnail })
        }.sortedWith(compareByDescending<RankedArtist> { it.plays }.thenByDescending { it.minutes }).take(6),
    )
}
