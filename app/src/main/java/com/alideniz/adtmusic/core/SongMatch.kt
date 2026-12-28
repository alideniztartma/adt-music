package com.alideniz.adtmusic.core

import kotlin.math.abs

/** Başka uygulamadan gelen bir şarkının YouTube Music'teki karşılığını seçer. Saf mantık, testli. */
object SongMatch {
    data class Wanted(val title: String, val artist: String, val durationSec: Long = -1)

    private val WORD = Regex("[^\\p{L}\\p{N}]+")
    /** Aranan şarkıda yoksa başka bir kayıt demektir. */
    private val OTHER_TAKE = setOf("karaoke", "remix", "cover", "live", "canli", "akustik", "acoustic", "instrumental", "slowed", "sped", "nightcore", "8d")

    private fun words(s: String, fold: (String) -> String): Set<String> = fold(s).split(WORD).filter { it.isNotEmpty() }.toSet()

    /**
     * 0..1 arası benzerlik. Başlığın yarısı bile tutmuyorsa 0: yanlış şarkı eklemektense "bulunamadı" demek iyidir.
     * [fold] harfleri sadeleştirir (Türkçe büyük/küçük harf ve aksanlar).
     */
    fun score(want: Wanted, title: String, artist: String, durationSec: Long, fold: (String) -> String): Double {
        val wt = words(Lrc.cleanTitle(want.title, want.artist), fold)
        val ct = words(title, fold)
        if (wt.isEmpty() || ct.isEmpty()) return 0.0
        val titleHit = wt.count { it in ct } / wt.size.toDouble()
        if (titleHit < 0.5) return 0.0
        val wa = words(want.artist, fold)
        val ca = words(artist, fold) + ct
        val artistHit = if (wa.isEmpty()) 0.5 else wa.count { it in ca } / wa.size.toDouble()
        val known = want.durationSec > 0 && durationSec > 0
        val near = if (!known) 0.5 else (1.0 - abs(want.durationSec - durationSec) / 30.0).coerceAtLeast(0.0)
        // Süresi de sanatçısı da tutmuyorsa yalnızca adı benziyordur
        if (artistHit == 0.0 && near == 0.0) return 0.0
        val all = words(want.title, fold)
        val otherTake = (ct - all).count { it in OTHER_TAKE }
        return (0.5 * titleHit + 0.3 * artistHit + 0.2 * near - 0.25 * otherTake).coerceIn(0.0, 1.0)
    }

    /** En iyi aday; hiçbiri yeterince benzemiyorsa null. Eşitlikte arama sırası korunur. */
    fun <T> best(want: Wanted, list: List<T>, fold: (String) -> String, of: (T) -> Wanted): T? =
        list.map { it to of(it).let { c -> score(want, c.title, c.artist, c.durationSec, fold) } }
            .filter { it.second >= 0.4 }.maxByOrNull { it.second }?.first
}
