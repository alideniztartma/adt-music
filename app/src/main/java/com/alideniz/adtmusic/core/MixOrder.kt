package com.alideniz.adtmusic.core

import kotlin.random.Random

/** Mixtape sıralaması (saf mantık, testli). */
object MixOrder {

    /**
     * Bir kişinin şarkılarını o güne göre dizer: çok sevdikleri ve karşı tarafın da tanıdığı sanatçılar
     * daha sık öne çıkar, ama şans payı büyük olduğu için liste her gün yenilenir. [songs] en sevilenden
     * başlar. Aynı gün, aynı liste her telefonda aynı sonucu verir.
     */
    fun <T> daily(songs: List<T>, seed: Int, keyOf: (T) -> String, fits: (T) -> Boolean): List<T> =
        songs.mapIndexed { i, s ->
            val key = keyOf(s)
            val luck = Random(seed xor key.hashCode()).nextDouble()
            Triple(s, key, luck + 0.5 * (1.0 - i.toDouble() / songs.size) + if (fits(s)) 0.35 else 0.0)
        }.sortedWith(compareByDescending<Triple<T, String, Double>> { it.third }.thenBy { it.second }).map { it.first }

    /**
     * Aynı sanatçının şarkılarını birbirinden uzaklaştırır; başka hiçbir şeyi değiştirmez.
     *
     * Baştan sona gidilir: son [gap] şarkıda çalmamış ilk sanatçı seçilir. Böyle bir şarkı kalmadıysa en azından
     * bir öncekinden farklı olan, o da yoksa sıradaki alınır. Rastgelelik yoktur: aynı liste her telefonda aynı
     * sonucu verir. Liste bir uca (ortak şarkılar başta) göre dizilmişse o düzen kabaca korunur.
     */
    fun <T> spread(items: List<T>, gap: Int = 2, artistOf: (T) -> String): List<T> {
        if (items.size < 3) return items
        val left = items.map { it to artistOf(it) }.toMutableList()
        val out = ArrayList<T>(items.size)
        val recent = ArrayDeque<String>()
        while (left.isNotEmpty()) {
            var i = left.indexOfFirst { (_, a) -> a.isEmpty() || a !in recent }
            if (i < 0) i = left.indexOfFirst { (_, a) -> a != recent.last() }
            if (i < 0) i = 0
            val (item, artist) = left.removeAt(i)
            out += item
            recent.addLast(artist)
            while (recent.size > gap) recent.removeFirst()
        }
        return out
    }
}
