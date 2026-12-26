@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.source.ShuffleOrder
import com.alideniz.adtmusic.core.PlayOrder

/**
 * Karıştırma düzeni. ExoPlayer'ın hazır düzeni sıraya eklenen şarkıyı rastgele bir yere koyar; çalan şarkıdan
 * önceye düşerse hiç çalınmaz. Bunda eklenenler düzenin sonuna gelir.
 */
class AdtShuffleOrder(private val order: IntArray) : ShuffleOrder {

    private val place = IntArray(order.size).also { p -> order.forEachIndexed { i, v -> p[v] = i } }

    override fun getLength(): Int = order.size
    override fun getNextIndex(index: Int): Int = order.getOrElse(place[index] + 1) { C.INDEX_UNSET }
    override fun getPreviousIndex(index: Int): Int = order.getOrElse(place[index] - 1) { C.INDEX_UNSET }
    override fun getLastIndex(): Int = order.lastOrNull() ?: C.INDEX_UNSET
    override fun getFirstIndex(): Int = order.firstOrNull() ?: C.INDEX_UNSET

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder =
        AdtShuffleOrder(PlayOrder.inserted(order, insertionIndex, insertionCount))

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder =
        AdtShuffleOrder(PlayOrder.removed(order, indexFrom, indexToExclusive))

    override fun cloneAndClear(): ShuffleOrder = AdtShuffleOrder(IntArray(0))
}
