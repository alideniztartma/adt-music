package com.alideniz.adtmusic.data

import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.data.db.HistoryRow
import java.util.Calendar
import java.util.TimeZone

/**
 * ADT Wrapped hesaplamaları. Hepsi cihazdaki dinleme geçmişinden çıkarılır,
 * hiçbir veri dışarı gitmez.
 */
enum class WrappedPeriod(val label: String) { MONTH("Bu ay"), YEAR("Bu yıl"), ALL("Tüm zamanlar") }

@Immutable
data class RankedSong(val song: Song, val plays: Int, val minutes: Long)

@Immutable
data class RankedArtist(val name: String, val plays: Int, val minutes: Long, val songs: Int, val thumb: String?)

@Immutable
data class TimelineBucket(val label: String, val title: String, val minutes: Long, val plays: Int, val topSong: Song?)

@Immutable
data class Obsession(val song: Song, val dayStart: Long, val plays: Int)

/** İki gerçek çalma arasındaki yerel takvim günü farkı. */
@Immutable
data class ComebackInsight(
    val song: Song,
    val previousPlayedAt: Long,
    val returnedAt: Long,
    val gapDays: Int,
)

/** İlk ve son aktif kayıt aralığında farklı, açık ara en çok çalınan sanatçılar. */
@Immutable
data class ArtistShiftInsight(
    val early: RankedArtist,
    val late: RankedArtist,
    /** Bu yerel gece yarısından önce erken, itibarıyla geç dönem. */
    val splitAt: Long,
    val earlyTotalPlays: Int,
    val lateTotalPlays: Int,
)

/** Seçili ay/yılda ilk kez kaydı olan ve farklı günlerde tekrar açılan sanatçı. */
@Immutable
data class DiscoveryRepeatInsight(
    val artist: RankedArtist,
    val firstPlayedAt: Long,
    val activeDays: Int,
)

@Immutable
data class Trait(val axis: String, val side: String, val detail: String, val score: Float)

@Immutable
data class Personality(val code: String, val name: String, val description: String, val traits: List<Trait>)

@Immutable
data class WrappedData(
    val period: WrappedPeriod,
    val title: String,
    val minutes: Long,
    /** Ölçülen gerçek süre; eski kayıtlar hariç. */
    val measuredMs: Long,
    val unknownDurationPlays: Int,
    val plays: Int,
    val distinctSongs: Int,
    val distinctArtists: Int,
    // ---- takvim
    val activeDays: Int,
    val periodActiveDays: Int,
    val totalDays: Int,
    val longestStreak: Int,
    /** Dönemin ilk gününden bugüne her gün için dinlenen dakika. */
    val calendar: List<Long>,
    /** Takvimde en az bir geçerli dinleme olan gün (süre bilinmese de). */
    val calendarActive: List<Boolean>,
    /** Takvimin ilk gününün haftadaki yeri (0 = Pazartesi). */
    val calendarOffset: Int,
    val bigDay: Pair<Long, Long>?,
    // ---- sıralamalar
    val topSongs: List<RankedSong>,
    /** "Listeye kaydet" için en çok çalınan, birbirinden farklı en fazla 100 şarkı. */
    val playlistSongs: List<Song>,
    val topSongFirstPlay: Long,
    val topArtists: List<RankedArtist>,
    val topArtistShare: Int,
    val quizOptions: List<String>,
    // ---- keşifler
    val newArtists: Int,
    val newSongs: Int,
    val topNewArtist: RankedArtist?,
    val firstEver: Pair<Song, Long>?,
    // ---- yalnızca yeterli gerçek veri varsa sürpriz hikâyeleri
    val comeback: ComebackInsight?,
    val artistShift: ArtistShiftInsight?,
    val discoveryRepeat: DiscoveryRepeatInsight?,
    // ---- saat ve günler
    val hourPlays: List<Int>,
    val weekdayMinutes: List<Long>,
    val weekdayPlays: List<Int>,
    val peakHour: Int,
    val favoriteDay: String,
    // ---- yolculuk
    val timeline: List<TimelineBucket>,
    val timelineUnit: String,
    // ---- alışkanlıklar
    val obsession: Obsession?,
    val completion: Int,
    val skips: Int,
    val longestSession: Long,
    val sessions: Int,
    val liked: Int,
    val moments: Int,
    val personality: Personality,
)

private val DAYS_MON = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
internal val MONTHS = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
val MONTHS_SHORT = listOf("Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara")

private const val DAY = 86_400_000L

internal fun epochDay(ms: Long): Long = (ms + TimeZone.getDefault().getOffset(ms)) / DAY

/** Bir epoch gününün yerel gece yarısı (ms). */
fun dayStartMs(epochDay: Long): Long {
    // Önce UTC'de takvim tarihini bul: DST geçişinde UTC gece yarısının
    // ofseti yerel gece yarısının ofsetiyle aynı olmayabilir.
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = epochDay * DAY }
    return Calendar.getInstance().apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

fun formatDay(ms: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return "${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]}"
}

fun formatDayLong(ms: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    val dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    return "${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}, ${DAYS_MON[dow]}"
}

/**
 * Özetin bittiği an. Ocakta "yıl" biten yıldır: yoksa yılbaşı gecesi koca yılın özeti boşalır.
 */
fun wrappedUntil(period: WrappedPeriod, now: Long = System.currentTimeMillis()): Long {
    if (period != WrappedPeriod.YEAR) return now
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    if (cal.get(Calendar.MONTH) != Calendar.JANUARY) return now
    val year = cal.get(Calendar.YEAR)
    return cal.apply { clear(); set(year, Calendar.JANUARY, 1) }.timeInMillis - 1
}

fun wrappedSince(period: WrappedPeriod, now: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    return when (period) {
        WrappedPeriod.MONTH -> cal.apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
        WrappedPeriod.YEAR -> cal.apply { set(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        WrappedPeriod.ALL -> 0L
    }
}

/** Bir çalmada gerçekten dinlenen süre (eski kayıtlarda bilinmez: 0). */
internal fun HistoryRow.ms(): Long = listenedMs.coerceAtLeast(0L)

internal fun HistoryRow.valid() = listenedMs < 0 || listenedMs >= 30_000L

private fun groupArtists(rows: List<HistoryRow>) =
    rows.filter { it.song.artist.isNotBlank() }.groupBy { it.song.artist }

private fun rankArtists(groups: Map<String, List<HistoryRow>>): List<RankedArtist> {
    val measured = groups.mapValues { (_, listens) -> listens.sumOf { it.ms() } }
    return groups.map { (name, listens) ->
        RankedArtist(
            name = name,
            plays = listens.size,
            minutes = measured.getValue(name) / 60_000L,
            songs = listens.map { it.song.id }.distinct().size,
            thumb = listens.firstNotNullOfOrNull { it.song.thumbnail },
        )
    }.sortedWith(compareByDescending<RankedArtist> { it.plays }
        .thenByDescending { measured.getValue(it.name) }.thenBy { it.name })
}

/** Yalnızca seçili dönemdeki geçerli, art arda iki aynı şarkı kaydı. */
private fun findComeback(
    bySong: Map<String, List<HistoryRow>>,
    songOf: Map<String, Song>,
): ComebackInsight? = bySong.asSequence().flatMap { (id, listens) ->
    listens.asSequence().zipWithNext { previous, returned ->
        val gap = epochDay(returned.playedAt) - epochDay(previous.playedAt)
        if (gap >= 7) ComebackInsight(
            songOf.getValue(id), previous.playedAt, returned.playedAt, gap.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        ) else null
    }.filterNotNull()
}.minWithOrNull(compareByDescending<ComebackInsight> { it.gapDays }
    .thenBy { it.returnedAt }.thenBy { it.song.id }.thenBy { it.previousPlayedAt })

private fun findArtistShift(rows: List<HistoryRow>): ArtistShiftInsight? {
    val first = epochDay(rows.first().playedAt)
    val last = epochDay(rows.last().playedAt)
    if (last - first < 7) return null
    val splitDay = first + (last - first + 1) / 2
    val (early, late) = rows.partition { epochDay(it.playedAt) < splitDay }

    // Tek günlük bir oturum veya birkaç rastgele çalma "dönem değişimi" olmaz.
    fun clearLeader(half: List<HistoryRow>): RankedArtist? {
        if (half.size < 5 || half.map { epochDay(it.playedAt) }.distinct().size < 2) return null
        val ranked = rankArtists(groupArtists(half))
        val top = ranked.firstOrNull() ?: return null
        if (top.plays < 3 || top.plays.toLong() * 3 < half.size ||
            top.plays <= (ranked.getOrNull(1)?.plays ?: 0)) return null
        return top
    }

    val firstLeader = clearLeader(early) ?: return null
    val lastLeader = clearLeader(late) ?: return null
    if (firstLeader.name == lastLeader.name) return null
    return ArtistShiftInsight(firstLeader, lastLeader, dayStartMs(splitDay), early.size, late.size)
}

private fun findDiscoveryRepeat(
    period: WrappedPeriod,
    since: Long,
    artistsRanked: List<RankedArtist>,
    byArtist: Map<String, List<HistoryRow>>,
    firstPlayArtist: Map<String, Long>,
): DiscoveryRepeatInsight? {
    // Tüm geçmişte herkes ilk kez duyulmuş olur; bu hikâye yeni keşif iddiasında bulunmasın.
    if (period == WrappedPeriod.ALL) return null
    return artistsRanked.asSequence().mapNotNull { artist ->
        val first = firstPlayArtist[artist.name] ?: return@mapNotNull null
        if (first < since || artist.plays < 4) return@mapNotNull null
        val days = byArtist.getValue(artist.name).map { epochDay(it.playedAt) }.distinct().size
        if (days < 3) null else DiscoveryRepeatInsight(artist, first, days)
    }.minWithOrNull(compareByDescending<DiscoveryRepeatInsight> { it.activeDays }
        .thenByDescending { it.artist.plays }.thenBy { it.artist.name }.thenBy { it.firstPlayedAt })
}

/**
 * @param now Dönemin bittiği an (bkz. [wrappedUntil]); sonrası sayılmaz.
 * @param history Bütün dinleme geçmişi (keşifleri bulmak için gerekir).
 * @param liked Bu dönemde beğenilen şarkı sayısı.
 * @param moments Bu dönemde bırakılan anı sayısı.
 */
fun computeWrapped(
    history: List<HistoryRow>,
    period: WrappedPeriod,
    liked: Int = 0,
    moments: Int = 0,
    now: Long = System.currentTimeMillis(),
): WrappedData? {
    val since = wrappedSince(period, now)
    val all = history.filter { it.playedAt <= now }
    val inPeriod = all.filter { it.playedAt in since..now }
    val rows = inPeriod.filter { it.valid() }.sortedBy { it.playedAt }
    if (rows.isEmpty()) return null

    val cal = Calendar.getInstance()
    val measuredMs = inPeriod.sumOf { it.ms() }
    val minutes = measuredMs / 60_000L
    val songOf = HashMap<String, Song>()
    rows.forEach { songOf.getOrPut(it.song.id) { it.song.toSong() } }

    // ---------------------------------------------------------------- sıralamalar
    val bySong = rows.groupBy { it.song.id }
    val measuredBySong = bySong.mapValues { (_, listens) -> listens.sumOf { it.ms() } }
    val topSongs = bySong.map { (id, listens) ->
        RankedSong(songOf.getValue(id), listens.size, measuredBySong.getValue(id) / 60_000L)
    }.sortedWith(compareByDescending<RankedSong> { it.plays }
        .thenByDescending { measuredBySong.getValue(it.song.id) }.thenBy { it.song.id })
        .take(100)
    val byArtist = groupArtists(rows)
    val artistsRanked = rankArtists(byArtist)
    val topArtists = artistsRanked.take(5)
    val topArtistShare = topArtists.firstOrNull()?.let { (it.plays * 100f / rows.size).toInt() } ?: 0
    val topSongFirstPlay = topSongs.firstOrNull()?.let { t -> rows.first { it.song.id == t.song.id }.playedAt } ?: now

    // Aynı çalma sayısıyla zirveyi paylaşan iki sanatçı varsa tek doğru cevaplı bir quiz üretme.
    val quizOptions = if (artistsRanked.size >= 3 && artistsRanked[0].plays > artistsRanked[1].plays) {
        val distractors = listOf(artistsRanked[1], artistsRanked[minOf(artistsRanked.size - 1, 3)])
            .map { it.name }.distinct()
        val extra = if (distractors.size < 2) listOf(artistsRanked[2].name) else emptyList()
        (listOf(artistsRanked[0].name) + distractors + extra).distinct().take(3)
            .shuffled(java.util.Random(rows.size.toLong()))
    } else emptyList()

    // ---------------------------------------------------------------- takvim
    val firstDay = if (period == WrappedPeriod.ALL) {
        maxOf(epochDay(rows.first().playedAt), epochDay(now) - 364)
    } else epochDay(since)
    val lastDay = epochDay(now)
    val totalDays = (lastDay - firstDay + 1).toInt().coerceAtLeast(1)
    val perDay = LongArray(totalDays)
    val playedDays = HashSet<Long>()
    inPeriod.forEach { r ->
        val d = epochDay(r.playedAt)
        val i = (d - firstDay).toInt()
        if (i in 0 until totalDays) perDay[i] += r.ms()
    }
    // Yuvarlama en sonda: her dinlemeyi ayrı yuvarlamak günde birkaç dakikayı yok ediyordu
    for (i in perDay.indices) perDay[i] = perDay[i] / 60_000L
    rows.forEach { playedDays += epochDay(it.playedAt) }
    var longest = 0
    var run = 0
    var prev = Long.MIN_VALUE
    playedDays.sorted().forEach { d ->
        run = if (d == prev + 1) run + 1 else 1
        if (run > longest) longest = run
        prev = d
    }
    cal.timeInMillis = dayStartMs(firstDay)
    val calendarOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val bigDayIndex = perDay.indices.maxByOrNull { perDay[it] }
    val bigDay = bigDayIndex?.takeIf { perDay[it] > 0 }?.let { dayStartMs(firstDay + it) to perDay[it] }

    // ---------------------------------------------------------------- keşifler
    val firstPlayArtist = HashMap<String, Long>()
    val firstPlaySong = HashMap<String, Long>()
    all.forEach { r ->
        if (!r.valid()) return@forEach
        if (r.song.artist.isNotBlank()) firstPlayArtist.merge(r.song.artist, r.playedAt) { a, b -> minOf(a, b) }
        firstPlaySong.merge(r.song.id, r.playedAt) { a, b -> minOf(a, b) }
    }
    val newArtistSet = firstPlayArtist.filterValues { it >= since }.keys
    val newSongs = firstPlaySong.count { it.value >= since }
    val topNewArtist = artistsRanked.firstOrNull { it.name in newArtistSet }
    val firstEver = all.filter { it.valid() }.minByOrNull { it.playedAt }?.let { it.song.toSong() to it.playedAt }
    val comeback = findComeback(bySong, songOf)
    val artistShift = findArtistShift(rows)
    val discoveryRepeat = findDiscoveryRepeat(period, since, artistsRanked, byArtist, firstPlayArtist)

    // ---------------------------------------------------------------- saat ve gün
    val hours = IntArray(24)
    val weekday = LongArray(7)
    val weekdayPlays = IntArray(7)
    rows.forEach {
        cal.timeInMillis = it.playedAt
        hours[cal.get(Calendar.HOUR_OF_DAY)]++
        val day = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        weekday[day] += it.ms()
        weekdayPlays[day]++
    }
    val peakHour = hours.indices.maxByOrNull { hours[it] } ?: 20
    val favoriteDay = DAYS_MON[weekdayPlays.indices.maxByOrNull { weekdayPlays[it] } ?: 4]

    // ---------------------------------------------------------------- yolculuk
    val buckets: List<Triple<String, String, (Long) -> Boolean>>
    val unit: String
    when (period) {
        WrappedPeriod.MONTH -> {
            unit = "hafta"
            cal.timeInMillis = now
            val weeks = (cal.get(Calendar.DAY_OF_MONTH) - 1) / 7 + 1
            buckets = (0 until weeks).map { w ->
                Triple("${w + 1}. hf", "${w + 1}. hafta") { t: Long -> cal.timeInMillis = t; (cal.get(Calendar.DAY_OF_MONTH) - 1) / 7 == w }
            }
        }
        WrappedPeriod.YEAR -> {
            unit = "ay"
            cal.timeInMillis = now
            val months = cal.get(Calendar.MONTH) + 1
            buckets = (0 until months).map { m ->
                Triple(MONTHS_SHORT[m], MONTHS[m]) { t: Long -> cal.timeInMillis = t; cal.get(Calendar.MONTH) == m }
            }
        }
        WrappedPeriod.ALL -> {
            unit = "ay"
            cal.timeInMillis = now
            val nowKey = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
            buckets = (11 downTo 0).map { back ->
                val key = nowKey - back
                Triple(MONTHS_SHORT[key % 12], "${MONTHS[key % 12]} ${key / 12}") { t: Long -> cal.timeInMillis = t; cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH) == key }
            }
        }
    }
    val timeline = buckets.map { (label, title, test) ->
        val inBucket = inPeriod.filter { test(it.playedAt) }
        val valid = inBucket.filter { it.valid() }
        TimelineBucket(
            label = label,
            title = title,
            minutes = inBucket.sumOf { it.ms() } / 60_000L,
            plays = valid.size,
            topSong = valid.groupBy { it.song.id }.maxByOrNull { it.value.size }?.key?.let { songOf[it] },
        )
    }

    // ---------------------------------------------------------------- alışkanlıklar
    val obsession = rows.groupBy { it.song.id to epochDay(it.playedAt) }
        .maxByOrNull { it.value.size }
        ?.takeIf { it.value.size >= 3 }
        ?.let { (key, l) -> Obsession(songOf.getValue(key.first), dayStartMs(key.second), l.size) }

    val measurable = inPeriod.filter { it.listenedMs >= 0 && it.song.duration > 0 }
    val completion = if (measurable.isEmpty()) -1
    else (measurable.count { it.listenedMs >= it.song.duration * 800L } * 100 / measurable.size)
    val skips = inPeriod.count { it.listenedMs in 0 until 30_000L }

    var sessions = 0
    var longestSession = 0L
    var sessionStart = 0L
    var sessionEnd = Long.MIN_VALUE
    val gap = 15 * 60_000L
    rows.forEach { r ->
        val len = r.ms() // bilinmeyen süreyi şarkının tam süresiyle doldurma
        if (r.playedAt > sessionEnd + gap) {
            sessions++
            sessionStart = r.playedAt
        }
        sessionEnd = maxOf(sessionEnd, r.playedAt + len)
        longestSession = maxOf(longestSession, sessionEnd - sessionStart)
    }
    val avgSessionMin = if (sessions > 0) minutes.toFloat() / sessions else 0f

    // ---------------------------------------------------------------- kişilik
    val discovery = bySong.size.toFloat() / rows.size
    val night = rows.count { cal.timeInMillis = it.playedAt; cal.get(Calendar.HOUR_OF_DAY).let { h -> h >= 20 || h <= 4 } }.toFloat() / rows.size
    val focus = topArtistShare / 100f
    val personality = personalityOf(discovery, night, focus, avgSessionMin)

    return WrappedData(
        period = period,
        title = when (period) {
            WrappedPeriod.MONTH -> cal.run { timeInMillis = now; "${MONTHS[get(Calendar.MONTH)]} ${get(Calendar.YEAR)}" }
            WrappedPeriod.YEAR -> cal.run { timeInMillis = now; "${get(Calendar.YEAR)}" }
            WrappedPeriod.ALL -> "Tüm zamanlar"
        },
        minutes = minutes,
        measuredMs = measuredMs,
        unknownDurationPlays = rows.count { it.listenedMs < 0 },
        plays = rows.size,
        distinctSongs = bySong.size,
        distinctArtists = byArtist.size,
        activeDays = playedDays.count { it in firstDay..lastDay },
        periodActiveDays = playedDays.size,
        totalDays = totalDays,
        longestStreak = longest,
        calendar = perDay.toList(),
        calendarActive = List(totalDays) { firstDay + it in playedDays },
        calendarOffset = calendarOffset,
        bigDay = bigDay,
        topSongs = topSongs.take(5),
        playlistSongs = topSongs.map { it.song },
        topSongFirstPlay = topSongFirstPlay,
        topArtists = topArtists,
        topArtistShare = topArtistShare,
        quizOptions = quizOptions,
        newArtists = newArtistSet.size,
        newSongs = newSongs,
        topNewArtist = topNewArtist,
        firstEver = firstEver,
        comeback = comeback,
        artistShift = artistShift,
        discoveryRepeat = discoveryRepeat,
        hourPlays = hours.toList(),
        weekdayMinutes = weekday.map { it / 60_000L },
        weekdayPlays = weekdayPlays.toList(),
        peakHour = peakHour,
        favoriteDay = favoriteDay,
        timeline = timeline,
        timelineUnit = unit,
        obsession = obsession,
        completion = completion,
        skips = skips,
        longestSession = longestSession / 60_000L,
        sessions = sessions,
        liked = liked,
        moments = moments,
        personality = personality,
    )
}

private val PERSONALITY_NAMES = mapOf(
    "KGÇM" to "Gece Yarısı Gezgini",
    "KGÇA" to "Gece Avcısı",
    "KGOM" to "Gece Arkeoloğu",
    "KGOA" to "Sessiz Kâşif",
    "KDÇM" to "Dünya Turu",
    "KDÇA" to "Radar",
    "KDOM" to "Arşiv Kazıcısı",
    "KDOA" to "Meraklı Kulak",
    "SGÇM" to "Gece Radyosu",
    "SGÇA" to "Gece Yarısı DJ'i",
    "SGOM" to "Gece Bekçisi",
    "SGOA" to "Tekrar Ustası",
    "SDÇM" to "Gün Boyu DJ",
    "SDÇA" to "Liste Mimarı",
    "SDOM" to "Sadık Hayran",
    "SDOA" to "Nakarat Tutkunu",
)

private fun personalityOf(discovery: Float, night: Float, focus: Float, avgSession: Float): Personality {
    val k = discovery >= 0.55f
    val g = night >= 0.4f
    val c = focus < 0.15f
    val m = avgSession >= 30f
    val code = buildString {
        append(if (k) 'K' else 'S'); append(if (g) 'G' else 'D'); append(if (c) 'Ç' else 'O'); append(if (m) 'M' else 'A')
    }
    val traits = listOf(
        Trait("Keşif · Sadakat", if (k) "Kâşif" else "Sadık", "Farklı şarkı oranı: %${(discovery * 100).toInt()}", discovery.coerceIn(0f, 1f)),
        Trait("Gündüz · Gece", if (g) "Gece" else "Gündüz", "20:00–05:00 arası: %${(night * 100).toInt()}", night.coerceIn(0f, 1f)),
        Trait("Odak · Çeşitlilik", if (c) "Çeşitli" else "Odaklı", "1 numaralı sanatçının payı: %${(focus * 100).toInt()}", (1f - focus).coerceIn(0f, 1f)),
        Trait("Anlık · Maraton", if (m) "Maratoncu" else "Anlık", "Ortalama oturum: ${avgSession.toInt()} dk", (avgSession / 60f).coerceIn(0f, 1f)),
    )
    val parts = listOf(
        if (k) "Hep yeni bir şey arıyorsun" else "Sevdiğini bulunca bırakmıyorsun",
        if (g) "en iyi anların şehir uyurken geliyor" else "müzik gün ışığında yanında",
        if (c) "kulağın tek bir sanatçıya sığmıyor" else "favori sanatçın senin için ayrı bir yerde",
        if (m) "bir başlayınca uzun uzun dinliyorsun." else "kısa ama sık molalarla dinliyorsun.",
    )
    val text = "${parts[0]}, ${parts[1]}; ${parts[2]} ve ${parts[3]}"
    return Personality(code, PERSONALITY_NAMES[code] ?: "Müzik Ruhu", text, traits)
}
