package com.alideniz.adtmusic.core

/** A delayed recommendation belongs to the queue that actually requested it. */
class RadioQueueGuard(seed: String, ids: List<String>) {
    private val seedId = seed
    private val original = ids.toList()

    fun accepts(current: List<String>): Boolean =
        seedId.isNotBlank() && seedId in original && current == original

    companion object {
        /** Remaining songs in actual playback order (not physical list indexes during shuffle). */
        fun remaining(order: IntArray, currentIndex: Int): Int? =
            order.indexOf(currentIndex).takeIf { it >= 0 }?.let { order.lastIndex - it }

        fun allowed(autoplay: Boolean, following: Boolean, backgroundAllowed: Boolean,
                    repeatOff: Boolean, endingWithSong: Boolean): Boolean =
            autoplay && !following && backgroundAllowed && repeatOff && !endingWithSong

        /** A late result must never restart a user-paused or sleep-ending session. */
        fun shouldResume(ended: Boolean, playWhenReady: Boolean, endingWithSong: Boolean): Boolean =
            ended && playWhenReady && !endingWithSong
    }
}
