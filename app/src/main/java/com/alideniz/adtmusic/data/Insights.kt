package com.alideniz.adtmusic.data

import android.util.Base64
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.HistoryRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.sqrt

@Immutable
data class Streak(val current: Int, val longest: Int, val listenedToday: Boolean, val totalDays: Int)

@Immutable
data class Badge(
    val id: String,
    val title: String,
    val description: String,
    val icon: String,
    val value: Int,
    val goal: Int,
) {
    val unlocked: Boolean get() = value >= goal
    val progress: Float get() = (value.toFloat() / goal).coerceIn(0f, 1f)
}

@Immutable
data class Weekly(
    val minutes: Long,
    val previousMinutes: Long,
    val plays: Int,
    val distinctSongs: Int,
    val topSong: Pair<Song, Int>?,
    val topArtist: Pair<String, Int>?,
    /** Bugün gece yarısından beri. */
    val todayMinutes: Long = 0,
    /** Kaç gündür üst üste dinleniyor (en çok iki hafta geriye bakılır). */
    val streakDays: Int = 0,
)

@Immutable
data class TasteProfile(
    val name: String,
    val artists: List<String>,
    val songs: List<Song>,
)

@Immutable
data class Compatibility(
    val percent: Int,
    val label: String,
    val commonArtists: List<String>,
    val commonSongs: List<Song>,
    val suggestions: List<Song>,
    val friendName: String,
)

/** Seri, rozet, haftalık özet ve Mixtape eşleşmesi. Hepsi cihazda hesaplanır. */
object Insights {

    private fun valid(r: HistoryRow) = r.listenedMs < 0 || r.listenedMs >= 30_000L

    private fun epochDay(ms: Long): Long {
        val offset = TimeZone.getDefault().getOffset(ms)
        return (ms + offset) / 86_400_000L
    }

    fun streak(rows: List<HistoryRow>): Streak {
        val days = rows.filter(::valid).map { epochDay(it.playedAt) }.toSortedSet()
        if (days.isEmpty()) return Streak(0, 0, false, 0)
        val today = epochDay(System.currentTimeMillis())
        var longest = 1
        var run = 1
        var prev: Long? = null
        for (d in days) {
            if (prev != null) {
                run = if (d == prev + 1) run + 1 else 1
                if (run > longest) longest = run
            }
            prev = d
        }
        val listenedToday = today in days
        var current = 0
        var cursor = if (listenedToday) today else today - 1
        while (cursor in days) {
            current++
            cursor--
        }
        return Streak(current, maxOf(longest, current), listenedToday, days.size)
    }

    fun weekly(rows: List<HistoryRow>): Weekly {
        val now = System.currentTimeMillis()
        val week = 7 * 86_400_000L
        val thisWeek = rows.filter { it.playedAt >= now - week }
        val lastWeek = rows.filter { it.playedAt in (now - 2 * week) until (now - week) }
        val validThis = thisWeek.filter(::valid)
        return Weekly(
            minutes = thisWeek.sumOf { it.listenedMs.coerceAtLeast(0) } / 60_000,
            previousMinutes = lastWeek.sumOf { it.listenedMs.coerceAtLeast(0) } / 60_000,
            plays = validThis.size,
            distinctSongs = validThis.map { it.song.id }.distinct().size,
            topSong = validThis.groupBy { it.song.id }.maxByOrNull { it.value.size }?.let { it.value.first().song.toSong() to it.value.size },
            topArtist = validThis.groupBy { it.song.artist }.filterKeys { it.isNotBlank() }.maxByOrNull { it.value.size }?.let { it.key to it.value.size },
            todayMinutes = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis.let { start -> rows.filter { it.playedAt >= start }.sumOf { it.listenedMs.coerceAtLeast(0) } / 60_000 },
            streakDays = streak(rows).current,
        )
    }

    /** Rozetlerin adı, anlamı ve hedefi. [value]: kullanıcının geldiği yer. */
    private inline fun badgeTable(value: (String) -> Int): List<Badge> = listOf(
        Badge("first", "İlk Adım", "İlk şarkını dinle", "♪", value("first"), 1),
        Badge("curious", "Meraklı", "50 farklı şarkı dinle", "🔎", value("curious"), 50),
        Badge("explorer", "Kâşif", "250 farklı şarkı dinle", "🧭", value("explorer"), 250),
        Badge("worldwide", "Geniş Ufuk", "50 farklı sanatçı dinle", "🌍", value("worldwide"), 50),
        Badge("night", "Gece Kuşu", "Gece 00:00–05:00 arası 25 şarkı dinle", "🌙", value("night"), 25),
        Badge("early", "Erken Kalkan", "Sabah 05:00–09:00 arası 25 şarkı dinle", "🌅", value("early"), 25),
        Badge("marathon", "Maratoncu", "Toplam 10 saat dinle", "⏱", value("marathon"), 10),
        Badge("legend", "Efsane", "Toplam 100 saat dinle", "🏆", value("legend"), 100),
        Badge("loyal", "Sadık", "Aynı şarkıyı 25 kez dinle", "🔁", value("loyal"), 25),
        Badge("collector", "Koleksiyoncu", "50 şarkı beğen", "♥", value("collector"), 50),
        Badge("curator", "Liste Ustası", "5 çalma listesi oluştur", "📋", value("curator"), 5),
        Badge("fan", "Hayran", "5 sanatçı takip et", "⭐", value("fan"), 5),
        Badge("memories", "Anı Avcısı", "10 anı bırak", "✦", value("memories"), 10),
        Badge("capsule", "Zaman Yolcusu", "Bir zaman kapsülü mühürle", "💌", value("capsule"), 1),
        Badge("offline", "Çevrimdışı", "20 şarkı indir", "⬇", value("offline"), 20),
        Badge("streak7", "Bir Hafta", "7 gün üst üste müzik dinle", "📅", value("streak7"), 7),
        Badge("streak30", "Alışkanlık", "30 gün üst üste müzik dinle", "🗓", value("streak30"), 30),
        Badge("streak100", "Durdurulamaz", "100 gün üst üste müzik dinle", "💯", value("streak100"), 100),
    )

    private val badgeNames by lazy { badgeTable { 0 }.associateBy { it.id } }

    /** Arkadaşın profilindeki rozet yalnızca kimliğiyle gelir; bilinmeyen kimlik gösterilmez. */
    fun badgeInfo(id: String): Badge? = badgeNames[id]

    suspend fun badges(dao: AdtDao, downloads: Int): List<Badge> = withContext(Dispatchers.IO) {
        val rows = dao.historySince(0)
        val valid = rows.filter(::valid)
        val songs = dao.allSongsOnce()
        val liked = songs.count { it.likedAt != null }
        val playlists = dao.playlistsOnce().size
        val moments = dao.momentsOnce()
        val followed = dao.followedArtistsOnce().size
        val streak = streak(rows)
        val cal = Calendar.getInstance()
        val hours = valid.map { cal.timeInMillis = it.playedAt; cal.get(Calendar.HOUR_OF_DAY) }
        val listenHours = (songs.sumOf { it.totalPlayMs } / 3_600_000L).toInt()
        val maxSong = valid.groupBy { it.song.id }.maxOfOrNull { it.value.size } ?: 0
        val distinctSongs = valid.map { it.song.id }.distinct().size
        val distinctArtists = valid.map { it.song.artist }.distinct().size

        badgeTable { id ->
            when (id) {
                "first" -> valid.size
                "curious" -> distinctSongs
                "explorer" -> distinctSongs
                "worldwide" -> distinctArtists
                "night" -> hours.count { it in 0..4 }
                "early" -> hours.count { it in 5..8 }
                "marathon" -> listenHours
                "legend" -> listenHours
                "loyal" -> maxSong
                "collector" -> liked
                "curator" -> playlists
                "fan" -> followed
                "memories" -> moments.size
                "capsule" -> moments.count { it.moment.revealAt != null }
                "offline" -> downloads
                "streak7" -> streak.longest
                "streak30" -> streak.longest
                "streak100" -> streak.longest
                else -> 0
            }
        }
    }

    // ------------------------------------------------------------ zevk karşılaştırma

    /** "Sezen Aksu - Topic", "Tarkan VEVO", "A, B & C feat. D" → ayrı ayrı, sade sanatçı adları. */
    private val TOPIC = Regex("(?i)\\s*-\\s*topic$")
    private val VEVO = Regex("(?i)vevo$")
    private val SPLIT = Regex("(?i)\\s*(,|&|\\+| x | feat\\.?| ft\\.?| featuring )\\s*")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]")
    private val TR = java.util.Locale("tr")

    fun artistsOf(raw: String): List<String> = raw
        .replace(TOPIC, "")
        .replace(VEVO, "")
        .split(SPLIT)
        .map { it.trim() }
        .filter { it.length > 1 }

    private fun norm(a: String) = a.lowercase(TR).replace(NON_WORD, "")

    /** Aynı sanatçıyı tanımak için ilk sanatçının sade hâli ("Sezen Aksu - Topic" ile "Sezen Aksu" aynıdır). */
    fun mainArtistKey(raw: String): String = artistsOf(raw).firstOrNull()?.let(::norm).orEmpty()

    private val PAREN = Regex("[(\\[][^)\\]]*[)\\]]")
    private val DASH = Regex("\\s[-–—]\\s")
    private val FEAT = Regex("\\s(feat\\.?|ft\\.?)\\s.*", RegexOption.IGNORE_CASE)
    private val CLIP = Regex("\\bofficial\\s+((music|lyric)\\s+)?(video|audio)\\b", RegexOption.IGNORE_CASE)
    private val REMASTER = Regex("remaster", RegexOption.IGNORE_CASE)
    /** Bunlar başka bir kayıttır: asıl şarkıyla aynı sayılmaz. */
    private val VERSION = Regex("mix|live|canlı|akustik|acoustic|cover|karaoke|slowed|sped|instrumental|enstrümantal|version|versiyon|edit", RegexOption.IGNORE_CASE)

    /**
     * Aynı şarkının klibi ile albüm kaydı farklı kimlik taşır; ikisi de aynı anahtarı verir:
     * "Tarkan - Kuzu Kuzu (Official Video)" ile Tarkan'ın "Kuzu Kuzu"su. Remix, canlı kayıt ve cover ayrı kalır.
     */
    fun songKey(s: Song): String {
        var title = PAREN.replace(s.title) { if (VERSION.containsMatchIn(it.value)) it.value else " " }
        title = FEAT.replace(CLIP.replace(title, " "), "")
        var artist = s.artist
        val parts = title.split(DASH, 2)
        if (parts.size == 2) when {
            REMASTER.containsMatchIn(parts[1]) -> title = parts[0]
            VERSION.containsMatchIn(parts[1]) -> Unit
            norm(parts[0]).isNotEmpty() && norm(parts[1]).isNotEmpty() -> { artist = parts[0]; title = parts[1] }
        }
        val t = norm(title)
        return if (t.isEmpty()) s.id else t + "|" + mainArtistKey(artist)
    }

    /** Bu zevk özetindeki sanatçıların sade adları (dinlenen şarkıların ilk sanatçıları dahil). */
    fun artistKeys(p: TasteProfile): Set<String> =
        (p.artists.map(::mainArtistKey) + p.songs.map { mainArtistKey(it.artist) }).filter { it.isNotEmpty() }.toSet()

    private const val DAY_MS = 86_400_000.0

    /** Bir dinlemenin zevk özetindeki ağırlığı: bugün 1, 45 gün önce 0,65, çok eskiden 0,3'e iner. */
    fun freshness(ageMs: Long): Double = 0.3 + 0.7 * Math.pow(0.5, ageMs.coerceAtLeast(0) / DAY_MS / 45.0)

    /**
     * Zevk özeti: en çok dinlenen 50 şarkı ve 30 sanatçı; yakın zamanda dinlenenler daha ağır basar.
     * Geçmiş azsa beğenilerle tamamlanır.
     * Sanatçılar "- Topic", "VEVO", "feat." gibi eklerden arındırılır; yoksa aynı sanatçı eşleşmez.
     */
    suspend fun myProfile(dao: AdtDao, name: String): TasteProfile = withContext(Dispatchers.IO) {
        val rows = dao.historySince(0).filter(::valid)
        val now = System.currentTimeMillis()
        val keys = HashMap<String, String>()
        fun keyOf(s: Song) = keys.getOrPut(s.id) { songKey(s) }
        val bySong = rows.groupBy { keyOf(it.song.toSong()) }.values.sortedByDescending { l -> l.sumOf { freshness(now - it.playedAt) } }
        val liked = dao.likedSongsOnce()
        val songs = (bySong.map { it.first().song.toSong() } + liked.map { it.toSong() })
            .distinctBy(::keyOf).take(50)
        val artistScore = HashMap<String, Double>()
        val display = HashMap<String, String>()
        fun add(raw: String, w: Double) = artistsOf(raw).forEach { a ->
            val k = norm(a)
            if (k.isEmpty()) return@forEach
            artistScore[k] = (artistScore[k] ?: 0.0) + w
            display.putIfAbsent(k, a)
        }
        rows.forEach { add(it.song.artist, freshness(now - it.playedAt)) }
        liked.forEach { add(it.artist, 3.0) }
        val artists = artistScore.entries.sortedByDescending { it.value }.take(30).map { display[it.key]!! }
        TasteProfile(name, artists, songs)
    }

    fun encode(p: TasteProfile): String {
        val o = JSONObject().apply {
            put("n", p.name)
            put("a", JSONArray(p.artists))
            put("s", JSONArray().apply {
                p.songs.forEach { put(JSONArray().put(it.id).put(it.title.take(60)).put(it.artist.take(40))) }
            })
        }
        val bytes = ByteArrayOutputStream().also { bos -> GZIPOutputStream(bos).use { it.write(o.toString().toByteArray()) } }.toByteArray()
        return "MIX1:" + Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun decode(code: String): TasteProfile? = runCatching {
        val t = code.trim()
        // Paylaşılan mesajın içinden kodu bul (eski "ADT1:" kodları da geçerli)
        val raw = when {
            t.contains("MIX1:") -> t.substringAfter("MIX1:")
            t.contains("ADT1:") -> t.substringAfter("ADT1:")
            else -> ""
        }.trim().takeWhile { !it.isWhitespace() }.ifEmpty { return null }
        val bytes = Base64.decode(raw, Base64.NO_WRAP or Base64.URL_SAFE)
        val json = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().toString(Charsets.UTF_8) }
        val o = JSONObject(json)
        val a = o.getJSONArray("a")
        val s = o.getJSONArray("s")
        TasteProfile(
            name = o.optString("n", "Arkadaşın"),
            artists = (0 until a.length()).map { a.getString(it) },
            songs = (0 until s.length()).map {
                val x = s.getJSONArray(it)
                Song(x.getString(0), x.optString(1), x.optString(2), "https://i.ytimg.com/vi/${x.getString(0)}/hqdefault.jpg")
            },
        )
    }.getOrNull()

    fun labelFor(percent: Int): String = when {
        percent < 0 -> "Henüz yeterli dinleme yok"
        percent >= 90 -> "Müzik ikizisiniz"
        percent >= 78 -> "Aynı kaseti paylaşıyorsunuz"
        percent >= 65 -> "Zevkleriniz çok yakın"
        percent >= 52 -> "İyi bir karışım"
        else -> "Farklı zevkler, yeni şarkılar"
    }

    /**
     * Uyum: ortak sanatçılar, ortak şarkılar ve "birinin şarkısının sanatçısını öbürü de dinliyor mu?"
     * Spotify'daki gibi tabanı yüksek tutulur: hiç ortak noktası olmayan iki dinleyici bile ~%40 görür,
     * çünkü ikisi de müzik dinliyor. Veri yoksa yüzde -1 döner (arayüz "veri yok" der).
     */
    fun compare(me: TasteProfile, friend: TasteProfile): Compatibility {
        if ((me.songs.isEmpty() && me.artists.isEmpty()) || (friend.songs.isEmpty() && friend.artists.isEmpty())) {
            return Compatibility(-1, "Henüz yeterli dinleme yok", emptyList(), emptyList(), friend.songs.take(12), friend.name)
        }
        fun artistSet(p: TasteProfile): Set<String> =
            (p.artists.flatMap(::artistsOf) + p.songs.flatMap { artistsOf(it.artist) }).map(::norm).filter { it.isNotEmpty() }.toSet()
        val myRanked = me.artists.map(::norm)
        val theirRanked = friend.artists.map(::norm)
        val mySet = artistSet(me)
        val theirSet = artistSet(friend)

        // 1) Sıraya göre ağırlıklı ortak sanatçı (üst sıralar daha değerli)
        var score = 0.0
        var max = 0.0
        myRanked.forEachIndexed { i, a ->
            val w = 1.0 / (1 + i * 0.5)
            max += w
            if (a in theirSet) score += w * if (a in theirRanked.take(10)) 1.0 else 0.7
        }
        val artistPart = if (max > 0) score / max else 0.0
        // 2) Ortak şarkı
        val mySongs = me.songs.map(::songKey).toSet()
        val common = friend.songs.filter { songKey(it) in mySongs }
        val songPart = if (me.songs.isNotEmpty() && friend.songs.isNotEmpty())
            (common.size.toDouble() / minOf(me.songs.size, friend.songs.size) * 2.5).coerceAtMost(1.0) else 0.0
        // 3) Çapraz: onun şarkılarının sanatçısını ben de dinliyor muyum (ve tersi)
        fun cross(a: TasteProfile, set: Set<String>) =
            if (a.songs.isEmpty()) 0.0 else a.songs.count { s -> artistsOf(s.artist).any { norm(it) in set } }.toDouble() / a.songs.size
        val crossPart = (cross(friend, mySet) + cross(me, theirSet)) / 2
        // 4) Genel örtüşme (Jaccard benzeri, küçük kümeye göre)
        val overlap = if (mySet.isNotEmpty() && theirSet.isNotEmpty())
            (mySet intersect theirSet).size.toDouble() / minOf(mySet.size, theirSet.size) else 0.0

        val raw = (artistPart * 0.35 + songPart * 0.2 + crossPart * 0.25 + overlap * 0.2).coerceIn(0.0, 1.0)
        val percent = (40 + 59 * sqrt(raw)).toInt().coerceIn(40, 99)
        val label = labelFor(percent)
        val commonArtists = friend.artists.filter { a -> artistsOf(a).any { norm(it) in mySet } }.take(8)
        return Compatibility(
            percent = percent,
            label = label,
            commonArtists = commonArtists,
            commonSongs = common.take(10),
            suggestions = friend.songs.filter { songKey(it) !in mySongs }.take(12),
            friendName = friend.name,
        )
    }
}
