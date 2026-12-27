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

@Immutable
data class Trait(val axis: String, val side: String, val detail: String, val score: Float)

@Immutable
data class Personality(val code: String, val name: String, val description: String, val traits: List<Trait>)

@Immutable
data class WrappedData(
    val period: WrappedPeriod,
    val title: String,
    val minutes: Long,
    val plays: Int,
    val distinctSongs: Int,
    val distinctArtists: Int,
    // ---- takvim
    val activeDays: Int,
    val totalDays: Int,
    val longestStreak: Int,
    /** Dönemin ilk gününden bugüne her gün için dinlenen dakika. */
    val calendar: List<Long>,
    /** Takvimin ilk gününün haftadaki yeri (0 = Pazartesi). */
    val calendarOffset: Int,
    val bigDay: Pair<Long, Long>?,
    // ---- sıralamalar
    val topSongs: List<RankedSong>,
    /** "Listeye kaydet" için en çok çalınan 30 şarkı. */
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
    // ---- saat ve günler
    val hourPlays: List<Int>,
    val weekdayMinutes: List<Long>,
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
    val guess = epochDay * DAY
    return guess - TimeZone.getDefault().getOffset(guess)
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
    val minutes = inPeriod.sumOf { it.ms() } / 60_000L
    val songOf = HashMap<String, Song>()
    rows.forEach { songOf.getOrPut(it.song.id) { it.song.toSong() } }

    // ---------------------------------------------------------------- sıralamalar
    val bySong = rows.groupBy { it.song.id }
    val topSongs = bySong.map { (id, l) -> RankedSong(songOf.getValue(id), l.size, l.sumOf { it.ms() } / 60_000L) }
        .sortedWith(compareByDescending<RankedSong> { it.plays }.thenByDescending { it.minutes })
        .take(30)
    val byArtist = rows.filter { it.song.artist.isNotBlank() }.groupBy { it.song.artist }
    val artistsRanked = byArtist.map { (name, l) ->
        RankedArtist(
            name = name,
            plays = l.size,
            minutes = l.sumOf { it.ms() } / 60_000L,
            songs = l.map { it.song.id }.distinct().size,
            thumb = l.firstNotNullOfOrNull { it.song.thumbnail },
        )
    }.sortedWith(compareByDescending<RankedArtist> { it.plays }.thenByDescending { it.minutes })
    val topArtists = artistsRanked.take(5)
    val topArtistShare = topArtists.firstOrNull()?.let { (it.plays * 100f / rows.size).toInt() } ?: 0
    val topSongFirstPlay = topSongs.firstOrNull()?.let { t -> rows.first { it.song.id == t.song.id }.playedAt } ?: now

    val quizOptions = if (artistsRanked.size >= 3) {
        val distractors = listOf(artistsRanked[1], artistsRanked[minOf(artistsRanked.size - 1, 3)])
            .map { it.name }.distinct()
        val extra = if (distractors.size < 2) listOf(artistsRanked[2].name) else emptyList()
        (listOf(artistsRanked[0].name) + distractors + extra).distinct().take(3)
            .shuffled(java.util.Random(rows.size.toLong()))
    } else emptyList()

    // ---------------------------------------------------------------- takvim
    val firstDay = if (period == WrappedPeriod.ALL) {
        maxOf(epochDay(all.minOf { it.playedAt }), epochDay(now) - 364)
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

    // ---------------------------------------------------------------- saat ve gün
    val hours = IntArray(24)
    val weekday = LongArray(7)
    rows.forEach {
        cal.timeInMillis = it.playedAt
        hours[cal.get(Calendar.HOUR_OF_DAY)]++
        weekday[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7] += maxOf(it.ms(), 60_000L)
    }
    val peakHour = hours.indices.maxByOrNull { hours[it] } ?: 20
    val favoriteDay = DAYS_MON[weekday.indices.maxByOrNull { weekday[it] } ?: 4]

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
        val len = if (r.listenedMs >= 0) r.listenedMs else r.song.duration * 1000L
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
        plays = rows.size,
        distinctSongs = bySong.size,
        distinctArtists = byArtist.size,
        activeDays = playedDays.count { it in firstDay..lastDay },
        totalDays = totalDays,
        longestStreak = longest,
        calendar = perDay.toList(),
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
        hourPlays = hours.toList(),
        weekdayMinutes = weekday.map { it / 60_000L },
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
