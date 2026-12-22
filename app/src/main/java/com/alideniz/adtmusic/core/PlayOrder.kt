package com.alideniz.adtmusic.core

/**
 * Karıştırma açıkken sıranın gerçek çalma düzeni. [order]: çalınış sırasına göre, öğelerin sıradaki yerleri.
 */
object PlayOrder {

    fun isValid(order: IntArray, size: Int): Boolean =
        order.size == size && order.toSet().size == size && order.all { it in 0 until size }

    /**
     * [at] yerinden başlayarak eklenen [count] öğeyi, çalan şarkının ([current]) hemen arkasına alır.
     * Karıştırma açıkken "Sıradaki olarak çal" bu olmadan rastgele bir yere düşer.
     */
    fun placeNext(order: IntArray, current: Int, at: Int, count: Int): IntArray {
        val inserted = (at until at + count).toList()
        val rest = order.filter { it !in inserted }
        val pos = rest.indexOf(current)
        return (rest.take(pos + 1) + inserted.filter { it in order } + rest.drop(pos + 1)).toIntArray()
    }

    /** Listede [from] konumundaki öğeyi [to] konumuna taşır (sürükle-bırak). */
    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Çalan şarkıdan sonra gelecek ilk "çalınabilir" öğe; yoksa -1. */
    fun nextPlayable(order: List<Int>, current: Int, playable: (Int) -> Boolean): Int {
        val pos = order.indexOf(current)
        if (pos < 0) return -1
        return order.drop(pos + 1).firstOrNull(playable) ?: -1
    }

    /**
     * Kaydedilen sıra uzunsa yalnızca bir penceresi saklanır ([start], [size]);
     * çalma düzeni de o pencereye göre yeniden numaralanır.
     */
    fun window(order: IntArray, start: Int, size: Int): IntArray =
        order.filter { it in start until start + size }.map { it - start }.toIntArray()

    fun encode(order: IntArray): String = order.joinToString(",")

    fun decode(text: String): IntArray =
        text.split(',').mapNotNull { it.trim().toIntOrNull() }.toIntArray()
}
