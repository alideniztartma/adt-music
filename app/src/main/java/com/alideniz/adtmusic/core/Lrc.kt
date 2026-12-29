package com.alideniz.adtmusic.core

/** LRC ayrıştırma, başlık temizleme ve en uygun söz seçimi. Android'den bağımsız. */
object Lrc {

    /** Zamanı (ms) ve metni olan bir satır. */
    data class Line(val timeMs: Long, val text: String, val words: List<Word> = emptyList())

    /** Metnin [at] yerinden başlayan kelimenin (ya da hecenin) zamanı; metnin sonundaki, satırın bittiği andır. */
    data class Word(val at: Int, val timeMs: Long)

    private val TIME = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val OFFSET = Regex("\\[offset:\\s*([+-]?\\d+)\\s*]", RegexOption.IGNORE_CASE)
    /** Gelişmiş LRC'deki kelime zamanları: <00:12.34> */
    private val WORD_TIME = Regex("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>")
    private val SPACES = Regex("[ \\t]{2,}")

    fun parse(lrc: String): List<Line> {
        // Artı değer sözleri öne alır (LRC kuralı)
        val offset = OFFSET.find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val out = mutableListOf<Line>()
        lrc.removePrefix("\uFEFF").lineSequence().forEach { raw ->
            val stamps = TIME.findAll(raw).toList()
            if (stamps.isEmpty()) return@forEach
            val body = raw.substring(stamps.last().range.last + 1)
            val text = body.replace(WORD_TIME, " ").replace(SPACES, " ").trim()
            val words = wordTimes(body, text)
            val first = millis(stamps.first())
            stamps.forEach { m ->
                val at = millis(m)
                // Tekrarlanan satırda kelime zamanları ilk söylenişe göredir
                out += Line((at - offset).coerceAtLeast(0), text, words.map { it.copy(timeMs = (it.timeMs + at - first - offset).coerceAtLeast(0)) })
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun millis(m: MatchResult): Long {
        val (min, sec, frac) = m.destructured
        val ms = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.toLong()
        }
        return min.toLong() * 60_000 + sec.toLong() * 1000 + ms
    }

    /** [body] içindeki kelime zamanları, temizlenmiş [text] üzerindeki yerleriyle. Tutarsızsa boş: satır zamanı yeter. */
    private fun wordTimes(body: String, text: String): List<Word> {
        val marks = WORD_TIME.findAll(body).toList()
        if (marks.isEmpty() || text.isEmpty()) return emptyList()
        val out = mutableListOf<Word>()
        val built = StringBuilder()
        fun piece(s: String, time: Long?) {
            val t = s.replace(SPACES, " ").trim()
            if (t.isEmpty()) return
            if (built.isNotEmpty()) built.append(' ')
            if (time != null) out += Word(built.length, time)
            built.append(t)
        }
        piece(body.substring(0, marks.first().range.first), null)
        marks.forEachIndexed { i, m ->
            val end = marks.getOrNull(i + 1)?.range?.first ?: body.length
            piece(body.substring(m.range.last + 1, end), millis(m))
        }
        if (body.substring(marks.last().range.last + 1).isBlank()) out += Word(text.length, millis(marks.last()))
        val ordered = out.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs }
        return if (ordered && built.toString() == text) out else emptyList()
    }

    /** Sözlerin kaç ms öne alındığı (artı: daha erken görünür). */
    fun offsetOf(lrc: String): Long = OFFSET.find(lrc)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

    /** Aynı sözler, başka bir kaydırmayla. Metnin geri kalanına dokunmaz. */
    fun withOffset(lrc: String, ms: Long): String {
        val rest = lrc.removePrefix("\uFEFF").replace(OFFSET, "").trimStart('\n', '\r', ' ')
        return if (ms == 0L) rest else "[offset:${if (ms > 0) "+" else ""}$ms]\n$rest"
    }

    /** [positionMs] anında söylenen satır; henüz başlamadıysa -1. Satırlar zamana göre sıralı olmalı. */
    fun indexAt(times: LongArray, positionMs: Long): Int {
        var lo = 0
        var hi = times.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= positionMs) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    /** Bundan uzun sessizlik çalgı arasıdır. */
    private const val BREAK_MS = 8_000L

    /**
     * Uzun girişe ve satır aralarındaki uzun çalgı bölümlerine boş satır koyar: ekranda ne kadar kaldığı görünür.
     * Sözü yazan zaten boş satır koyduysa eklenmez.
     */
    fun withBreaks(lines: List<Line>): List<Line> {
        if (lines.none { it.text.isNotBlank() }) return lines
        val out = ArrayList<Line>(lines.size + 4)
        if (lines.first().text.isNotBlank() && lines.first().timeMs >= BREAK_MS) out += Line(0, "")
        lines.forEachIndexed { i, l ->
            out += l
            val next = lines.getOrNull(i + 1) ?: return@forEachIndexed
            if (l.text.isBlank() || next.text.isBlank()) return@forEachIndexed
            // Kelime zamanı varsa satırın gerçekten bittiği yer, yoksa tahmini süresi (yavaş söylenene pay bırakarak)
            val lastWord = l.words.lastOrNull()?.let { it.timeMs + if (it.at < l.text.length) 1_500 else 0 }
            val end = maxOf(lastWord ?: 0, l.timeMs + singMs(l.text, Long.MAX_VALUE) + 1_000)
            if (next.timeMs - end >= BREAK_MS) out += Line(end, "")
        }
        return out
    }

    /**
     * Satırın söylenme süresi: sonraki satıra kadar olan süre, ama araya giren çalgı bölümü sayılmaz.
     * Yoksa kısa bir satırın dolgusu 20 saniye boyunca sürünerek ilerler.
     */
    fun singMs(text: String, untilNext: Long): Long =
        minOf(untilNext, 1_200L + text.length * 110L).coerceAtLeast(1)

    // ------------------------------------------------------------ başlık temizleme

    private const val EXTRA =
        "official|resmi|lyric|lyrics|audio|video|visualizer|visualiser|music video|klip|hd|4k|remaster(ed)?|prod\\.?|ft\\.?|feat\\.?|live|canlı|akustik|acoustic"
    private val BRACKETS = Regex("\\s*[(\\[]\\s*($EXTRA)(?!\\p{L})[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
    private val YEAR_BRACKETS = Regex("\\s*[(\\[]\\s*\\d{4}\\s+remaster[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
    private val FEAT = Regex("\\s+(ft|feat)\\.?\\s.*$", RegexOption.IGNORE_CASE)
    /** " - Remastered 2011", " - Live at…", " - Radio Edit" gibi ekler: şarkı adı solda kalır. */
    private val SUFFIX = Regex(
        "^(\\d{4}\\s+)?(remaster(ed)?|live|canlı|acoustic|akustik|radio edit|single|mono|stereo|extended|instrumental|official|lyric|audio|bonus|deluxe|edit|version|sped up|slowed)(?!\\p{L})",
        RegexOption.IGNORE_CASE,
    )

    fun cleanTitle(title: String, artist: String = ""): String {
        var t = title.replace(BRACKETS, "").replace(YEAR_BRACKETS, "")
        val cut = t.indexOf(" - ")
        if (cut > 0) {
            val left = t.substring(0, cut).trim()
            val right = t.substring(cut + 3).trim()
            t = when {
                SUFFIX.containsMatchIn(right) -> left
                // "Şarkı - Sanatçı" biçimi
                artist.isNotBlank() && CatalogIdentity.overlappingArtists(right, artist) -> left
                // "Sanatçı - Şarkı" yalnızca sanatçı gerçekten sol taraftaysa.
                artist.isNotBlank() && CatalogIdentity.overlappingArtists(left, artist) -> cleanTitle(right, artist)
                // Tire şarkının gerçek adının bir parçası da olabilir.
                else -> t
            }
        }
        return t.replace(FEAT, "").trim().ifBlank { title.trim() }
    }

    fun cleanArtist(artist: String): String = CatalogIdentity.channelName(artist)

    /** Otomatik seçim için hem şarkı adı hem sanatçı tutmalı; yalnızca süre yeterli değil. */
    fun metadataMatches(title: String, artist: String, candidateTitle: String, candidateArtist: String): Boolean =
        CatalogIdentity.sameName(cleanTitle(title, artist), cleanTitle(candidateTitle, candidateArtist)) &&
            CatalogIdentity.overlappingArtists(artist, candidateArtist)

    private val VERSION_GROUPS = listOf(
        "live" to setOf("live", "canli"),
        "acoustic" to setOf("acoustic", "akustik"),
        "remaster" to setOf("remaster", "remastered"),
        "radio" to setOf("radioedit", "singleedit"),
        "extended" to setOf("extended"),
        "instrumental" to setOf("instrumental"),
        "karaoke" to setOf("karaoke"),
        "remix" to setOf("remix"),
        "cover" to setOf("cover"),
        "slowed" to setOf("slowed"),
        "spedup" to setOf("spedup", "nightcore"),
        "8d" to setOf("8d"),
    )
    private val versionBrackets = Regex("[(\\[]([^)]*?)[)\\]]")

    private fun versionTags(title: String): Set<String> {
        val fragments = versionBrackets.findAll(title).map { it.groupValues[1] }.toList() +
            title.substringAfter(" - ", "").takeIf { SUFFIX.containsMatchIn(it) }.orEmpty()
        return VERSION_GROUPS.filter { (_, terms) ->
            fragments.any { fragment ->
                val words = fragment.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.map(CatalogIdentity::key)
                val tags = words.toSet() + words.zipWithNext { a, b -> a + b }
                terms.any { it in tags }
            }
        }.map { it.first }.toSet()
    }

    /** Canlı/stüdyo gibi farklı kayıtların yakın süreli olması bile eşit zamanlama garantisi değildir. */
    fun sameRecordingVersion(a: String, b: String): Boolean = versionTags(a) == versionTags(b)

    // ------------------------------------------------------------ arama sonucundan seçim

    data class Candidate(val durationSec: Double, val hasSynced: Boolean, val hasPlain: Boolean)

    /** Senkron sözler yalnızca süre bu kadar yakınsa kullanılır; yoksa satırlar kayar. */
    const val SYNC_TOLERANCE_SEC = 7.0

    /** En uygun adayın yeri ve senkron sözüne güvenilip güvenilmeyeceği; uygun yoksa null. */
    fun choose(songSec: Long, list: List<Candidate>): Pair<Int, Boolean>? {
        val scored = list.mapIndexedNotNull { i, c ->
            if (!c.hasSynced && !c.hasPlain) return@mapIndexedNotNull null
            val known = songSec > 0 && c.durationSec > 0
            val diff = if (known) kotlin.math.abs(c.durationSec - songSec) else 5.0
            val syncOk = c.hasSynced && known && diff <= SYNC_TOLERANCE_SEC
            if (!syncOk && !c.hasPlain) return@mapIndexedNotNull null
            Triple(i, syncOk, diff + if (syncOk) 0.0 else 1000.0)
        }
        return scored.minByOrNull { it.third }?.let { it.first to it.second }
    }

    // ------------------------------------------------------------ elle seçim listesinin sırası

    /** Bu kadar fark, ölçüm yuvarlamasıdır: iki kayıt aynı uzunlukta sayılır. */
    const val SAME_LENGTH_SEC = 2L

    /**
     * Listedeki bir sözün yeri, küçük olan önce: önce adı şarkıya benzeyenler, sonra süresi uyanlar.
     * Süresi uyan düz metin, süresi tutmayan akan sözün önündedir: o sözler şarkıyla birlikte akmaz.
     * Süre uyuyorsa (ya da çok yakınsa) birebir aynı ad, sonra akan söz öne geçer; en son fark sayılır.
     */
    fun listOrder(
        title: String, artist: String, songSec: Long,
        candidateTitle: String, candidateArtist: String, candidateSec: Long, synced: Boolean,
    ): List<Long> {
        val own = nameWords(cleanTitle(title, artist))
        val other = nameWords(cleanTitle(candidateTitle, candidateArtist))
        val related = own.isNotBlank() && other.isNotBlank() && (own in other || other in own)
        val name = when {
            related && CatalogIdentity.overlappingArtists(artist, candidateArtist) -> 0L
            related -> 1L
            else -> 2L
        }
        val exact = metadataMatches(title, artist, candidateTitle, candidateArtist) && sameRecordingVersion(title, candidateTitle)
        val gap = lengthGap(songSec, candidateSec)?.let { kotlin.math.abs(it) }
        val near = when {
            gap == null -> 3L
            gap <= SAME_LENGTH_SEC -> 0L
            gap <= SYNC_TOLERANCE_SEC -> 1L
            else -> 2L
        }
        val tie = listOf(if (exact) 0L else 1L, if (synced) 0L else 1L)
        // Uzakta kalanlarda fark önce gelir: 20 saniye kısa olan, 60 saniye kısa olandan önce
        return listOf(name, near) + if (near == 2L) listOf(gap!!) + tie else tie + (gap ?: 0L)
    }

    /** " kuzu kuzu remix " — bütün kelimeler karşılaştırılır: "Aşk", "Aşkım"ın parçası sayılmaz. */
    private fun nameWords(s: String): String =
        s.split(Regex("[^\\p{L}\\p{N}\\p{M}]+")).map(CatalogIdentity::key).filter { it.isNotEmpty() }.joinToString(" ", " ", " ")

    /** Sözün yazıldığı kayıt şarkıdan kaç saniye uzun (artı) ya da kısa (eksi); biri bilinmiyorsa null. */
    fun lengthGap(songSec: Long, candidateSec: Long): Long? =
        if (songSec > 0 && candidateSec > 0) candidateSec - songSec else null
}
