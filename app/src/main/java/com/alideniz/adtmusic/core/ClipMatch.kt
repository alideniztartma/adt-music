package com.alideniz.adtmusic.core

import java.text.Normalizer
import kotlin.math.abs

/** Hareketli kapak için arama sonucundan gelen bir video. */
data class ClipCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    /** YouTube Music'in "resmî klip" dediği video. */
    val official: Boolean,
)

/**
 * Bir şarkının resmî klibini arama sonuçları arasından seçer.
 *
 * Yanlış klip göstermek hiç göstermemekten kötüdür: canlı kayıt, cover, sözlü video, hızlandırılmış
 * sürüm ya da başka şarkı çıkarsa null döner ve kapak olduğu gibi kalır.
 */
object ClipMatch {

    /** Şarkının adında yoksa videoda da olmaması gereken sözler. */
    private val UNWANTED = listOf(
        "live", "canli", "konser", "concert", "tour", "akustik", "acoustic", "cover", "remix", "mix", "karaoke",
        "enstrumantal", "instrumental", "lyric", "lyrics", "sozleri", "sozlu", "sped", "speed", "slowed", "reverb", "nightcore",
        "8d", "audio", "teaser", "trailer", "fragman", "reaction", "tepki", "backstage", "making", "kamera",
        "performans", "performance", "session", "sessions", "orkestra", "orchestra", "piano", "piyano", "harbiye", "eurovision",
        "dance", "choreography", "koreografi", "mashup", "parodi", "parody", "shorts", "loop", "hour", "saat", "vertical",
    )

    /** Ad karşılaştırılırken sayılmayan süs sözler. */
    private val FILLER = setOf(
        "official", "music", "video", "videoklip", "klip", "resmi", "orijinal", "original", "clip", "hd", "hq", "4k", "uhd",
        "remastered", "remaster", "version", "versiyon", "yeni", "new", "explicit", "clean", "mv", "ve", "feat", "ft", "featuring", "with",
    )

    /** Türk plak şirketlerinin kanalları: sanatçının kendi kanalı olmasa da klibi resmen yayımlayanlar. */
    private val LABELS = setOf(
        "netd muzik", "dmc", "pasaj muzik", "poll production", "avrupa muzik", "seyhan muzik", "ozdemir muzik",
        "emre grafson", "emre grafson muzik", "kalan muzik", "sony music turkiye", "warner music turkiye", "universal music turkiye", "dokuz sekiz muzik",
    )

    fun pick(title: String, artist: String, durationSec: Int, list: List<ClipCandidate>): ClipCandidate? {
        val artists = artistsOf(artist)
        val own = words(stripExtras(title)) - FILLER
        if (own.isEmpty()) return null
        val raw = words(title)
        return list
            .mapIndexedNotNull { rank, v -> score(own, raw, artists, durationSec, v)?.let { Triple(it, rank, v) } }
            .minWithOrNull(compareBy({ it.first }, { it.second }))?.third
    }

    /** Küçük = iyi; null = bu şarkının klibi değil. */
    private fun score(own: Set<String>, raw: Set<String>, artists: List<Set<String>>, durationSec: Int, v: ClipCandidate): Int? {
        val videoWords = words(v.title)
        if (UNWANTED.any { it in videoWords && it !in raw }) return null
        // Şarkı kendisi canlı/akustik ise klibi de öyle olmalı
        if (UNWANTED.any { it in raw && it !in videoWords }) return null

        val channel = normal(v.artist)
        val channelArtists = artistsOf(v.artist)
        val byArtist = artists.any { a -> channelArtists.any { it == a } || channel.replace(" ", "") == a.joinToString("") }
        val named = artists.any { a -> a.isNotEmpty() && videoWords.containsAll(a) }
        if (!byArtist && !(channel in LABELS && named)) return null
        if (!v.official && channel !in LABELS) return null

        val artistWords = artists.flatten().toSet() + channelArtists.flatten()
        val core = words(stripExtras(v.title)) - FILLER
        if (!core.containsAll(own) && !close(own, core)) return null
        val extra = (core - own - artistWords).size
        if (extra > 1) return null

        if (durationSec > 0 && v.durationSec > 0) {
            val diff = v.durationSec - durationSec
            // Klibin başında ve sonunda sahne olabilir; ama çok kısaysa tanıtım, çok uzunsa başka bir şeydir
            if (diff < -durationSec * 0.45f || diff > 210) return null
            return extra * 40 + abs(diff) / 4 + if (v.official) 0 else 20
        }
        return extra * 40 + 30 + if (v.official) 0 else 20
    }

    /** "Bir Kadin Çizeceksin" ile "Bir Kadın Çizeceksin" gibi tek harflik yazım farkları (bütün sözler eşleşmeli). */
    private fun close(a: Set<String>, b: Set<String>): Boolean =
        a.all { w -> b.any { it == w || (w.length >= 5 && it.length >= 5 && it.take(w.length - 1) == w.take(w.length - 1) && abs(it.length - w.length) <= 1) } }

    private fun artistsOf(s: String): List<Set<String>> =
        s.split(Regex("(?i)\\s*(?:,|&|/|\\bve\\b|\\band\\b|\\bfeat\\.?|\\bft\\.?|\\bx\\b)\\s*"))
            .map { words(it.removeSuffix(" - Topic")) }
            .filter { it.isNotEmpty() }

    /** Parantez içleri ve "feat. …" kuyruğu olmadan ad. */
    private fun stripExtras(s: String): String =
        s.replace(Regex("[\\[(][^\\])]*[\\])]?"), " ").replace(Regex("(?i)\\s(?:feat|ft)\\.?\\s.*$"), " ").ifBlank { s }

    private fun words(s: String): Set<String> = normal(s).split(' ').filter { it.isNotEmpty() }.toSet()

    /** Küçük harf, aksansız, noktalamasız. */
    internal fun normal(s: String): String =
        Normalizer.normalize(s.replace('ı', 'i').replace('İ', 'i').lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("['’`´]"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /**
     * Klibin döngüde gösterilecek parçası (başlangıç ve bitiş, ms). Baştaki jenerik ve sondaki yazılar atlanır.
     */
    fun window(durationSec: Int, lengthMs: Long = LOOP_MS): LongRange {
        val total = durationSec * 1000L
        if (total <= lengthMs + 2_000) return 0L..total.coerceAtLeast(1_000)
        val start = (total * 0.36f).toLong().coerceAtMost(total - lengthMs - 1_000)
        return start..(start + lengthMs)
    }

    const val LOOP_MS = 9_000L
}

/**
 * Klibin birkaç anından alınmış küçücük kareler (gri, 0..255) üzerinden karar verir:
 * siyah bantlar ne kadar, görüntü gerçekten hareketli mi?
 */
object ClipLook {

    /** Üstteki/alttaki siyah bandın yüksekliğe oranı (0..0,2); yazılı ya da karanlık kareler bant sayılmaz. */
    fun bars(frames: List<IntArray>, w: Int, h: Int): Float {
        if (frames.isEmpty()) return 0f
        fun dark(row: Int) = frames.all { f -> (0 until w).all { f[row * w + it] <= 20 } }
        // Bütün kare karanlıksa bant ölçülemez
        if (frames.all { f -> f.average() < 14 }) return 0f
        var top = 0
        while (top < h / 4 && dark(top)) top++
        var bottom = 0
        while (bottom < h / 4 && dark(h - 1 - bottom)) bottom++
        val rows = minOf(top, bottom)
        // Bant satırın ortasında bitebilir: ince siyah çizgi kalmasın diye yarım satır fazlası kırpılır
        return if (rows == 0) 0f else ((rows + 0.5f) / h).coerceAtMost(0.22f)
    }

    /** İki kare arasındaki ortalama fark. */
    fun change(a: IntArray, b: IntArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var sum = 0L
        for (i in a.indices) sum += abs(a[i] - b[i])
        return sum.toFloat() / a.size
    }

    /** Sabit resimli "video"lar kapak yerine geçmez. */
    fun moves(frames: List<IntArray>): Boolean =
        frames.size < 2 || frames.zipWithNext { a, b -> change(a, b) }.max() >= STILL

    private const val STILL = 1.6f
}
