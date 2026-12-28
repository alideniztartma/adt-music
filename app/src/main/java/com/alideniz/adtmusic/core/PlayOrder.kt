package com.alideniz.adtmusic.core

import kotlin.random.Random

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

    /** Var olan bir öğeyi çoğaltmadan sıradaki yap; çalan öğeyi oynatma. */
    fun existingNext(order: IntArray, current: Int, item: Int): IntArray {
        if (current == item || current !in order || item !in order) return order
        return placeNext(order, current, item, 1)
    }

    /** Karıştırılmayan sırada moveMediaItem için hedef fiziksel indeks. */
    fun nextIndex(current: Int, item: Int, size: Int): Int? {
        if (current !in 0 until size || item !in 0 until size || item == current) return null
        return if (item < current) current else current + 1
    }

    /** Önce çıkarılan yerlerden sonra geri kalan sıranın yeniden numaralanmış hali. */
    fun afterRemoving(order: IntArray, indices: Collection<Int>): IntArray {
        val descending = indices.distinct().sortedDescending()
        return descending.fold(order) { result, i -> removed(result, i, i + 1) }
    }

    /** Geri al, bu arada kullanıcının yeni eklediği veya taşıdığı öğeleri asla silmesin. */
    fun <T> canUndo(expected: List<T>, actual: List<T>, expectedOrder: IntArray, actualOrder: IntArray): Boolean =
        expected == actual && expectedOrder.contentEquals(actualOrder)

    /** Karıştırma düzeni: çalan şarkı başta, kalanlar rastgele. Böylece listenin tamamı çalınır. */
    fun shuffledFrom(size: Int, current: Int, random: Random = Random.Default): IntArray {
        val rest = (0 until size).filter { it != current }.shuffled(random)
        return (if (current in 0 until size) listOf(current) + rest else rest).toIntArray()
    }

    /** [at] yerine [count] öğe eklendi: eskilerin numarası kayar, yeniler düzenin sonuna (kendi içinde karışık) gelir. */
    fun inserted(order: IntArray, at: Int, count: Int, random: Random = Random.Default): IntArray =
        order.map { if (it >= at) it + count else it }.toIntArray() + (at until at + count).shuffled(random).toIntArray()

    /** [from] (dahil) – [to] (hariç) arası öğeler çıkarıldı. */
    fun removed(order: IntArray, from: Int, to: Int): IntArray =
        order.filter { it < from || it >= to }.map { if (it >= to) it - (to - from) else it }.toIntArray()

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
