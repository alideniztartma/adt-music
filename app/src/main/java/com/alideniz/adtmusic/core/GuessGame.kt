package com.alideniz.adtmusic.core

import kotlin.random.Random

/** "Şarkıyı tahmin et" oyununun kuralları: soru seçimi ve puan. Android'e bağlı değildir. */
object GuessGame {
    const val ROUNDS = 10
    const val OPTIONS = 4
    /** Bir soru için süre. */
    const val LIMIT_MS = 10_000L
    /** Oyun için gereken en az farklı şarkı: şıklar hep aynı olmasın. */
    const val MIN_SONGS = 8

    data class Track(val id: String, val title: String, val artist: String, val durationSec: Long)

    data class Round(val answer: Track, val options: List<Track>, val startMs: Long)

    /** Aynı şarkının başka kayıtları ("Canlı", "Remix", "feat.") tek şarkı sayılsın diye adın özü. */
    fun key(title: String): String {
        val folded = title.lowercase(java.util.Locale("tr"))
            .replace(Regex("[(\\[{].*?[)\\]}]"), " ")
            .replace(Regex("\\b(feat|ft)\\b.*"), " ")
            .substringBefore(" - ")
            .filter { it.isLetterOrDigit() }
        // Adı bütünüyle parantez içindeyse ya da simgelerden oluşuyorsa olduğu gibi kalsın
        return folded.ifEmpty { title.trim().lowercase(java.util.Locale("tr")) }
    }

    /** Sorulabilecek şarkılar: uzun kayıtlar ve aynı şarkının başka hâlleri elenir. */
    fun pool(tracks: List<Track>): List<Track> =
        tracks.filter { it.title.isNotBlank() && (it.durationSec <= 0 || it.durationSec in 40..900) }.distinctBy { key(it.title) }

    /**
     * [count] soru ve yüklenemeyenlerin yerine geçecek [spare] yedek.
     * [asked]: önceki oyunlarda sorulanlar; başka şarkı varken yeniden sorulmaz.
     */
    fun rounds(tracks: List<Track>, rnd: Random, asked: Set<String> = emptySet(), count: Int = ROUNDS, spare: Int = 5): List<Round> {
        val pool = pool(tracks)
        if (pool.size < MIN_SONGS) return emptyList()
        val (old, fresh) = pool.shuffled(rnd).partition { it.id in asked }
        return spread(fresh + old, count + spare).map { answer -> Round(answer, options(answer, pool, rnd), startAt(answer.durationSec, rnd)) }
    }

    /** Bir sanatçı bütün oyunu kaplamasın: önce sanatçı başına en çok 3 şarkı, yetmezse kalanlar. */
    private fun spread(order: List<Track>, n: Int): List<Track> {
        val seen = HashMap<String, Int>()
        val (first, rest) = order.partition { seen.merge(it.artist, 1, Int::plus)!! <= 3 }
        return (first + rest).take(n)
    }

    /** Yanlış şıklar: varsa aynı sanatçıdan en çok ikisi, gerisi başkalarından. */
    private fun options(answer: Track, pool: List<Track>, rnd: Random): List<Track> {
        val (same, others) = pool.filter { it.id != answer.id }.shuffled(rnd).partition { it.artist.equals(answer.artist, ignoreCase = true) }
        val near = same.take(if (rnd.nextBoolean()) 2 else 1)
        val wrong = (near + others + same.drop(near.size)).take(OPTIONS - 1)
        return (wrong + answer).shuffled(rnd)
    }

    /** Parçanın başlayacağı yer: girişteki sessizlik ve sondaki kısım dışında. */
    internal fun startAt(durationSec: Long, rnd: Random): Long {
        if (durationSec <= 0) return 20_000L
        val ms = durationSec * 1000
        val from = ms * 15 / 100
        val to = minOf(ms * 65 / 100, ms - LIMIT_MS - 8_000).coerceAtLeast(from + 1)
        return rnd.nextLong(from, to)
    }

    /** Doğru yanıt 200 ile 1000 arası (hızına göre), üst üste doğrular 50'şer ek (en çok 200). */
    fun points(correct: Boolean, elapsedMs: Long, streak: Int): Int {
        if (!correct) return 0
        val left = 1.0 - elapsedMs.coerceIn(0, LIMIT_MS).toDouble() / LIMIT_MS
        val base = ((200 + 800 * left) / 10).toInt() * 10
        return base + ((streak - 1).coerceIn(0, 4)) * 50
    }

    fun verdict(correct: Int, total: Int): String = when {
        total > 0 && correct == total -> "Kusursuz!"
        correct * 10 >= total * 8 -> "Kulağın çok sağlam."
        correct * 10 >= total * 5 -> "Hiç fena değil."
        else -> "Biraz daha dinlemen lazım."
    }
}
