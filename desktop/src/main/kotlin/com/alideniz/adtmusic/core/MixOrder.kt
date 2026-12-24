package com.alideniz.adtmusic.core

/** Mixtape sıralaması (saf mantık, testli). */
object MixOrder {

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
