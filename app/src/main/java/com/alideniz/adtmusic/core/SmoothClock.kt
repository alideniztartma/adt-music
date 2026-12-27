package com.alideniz.adtmusic.core

import kotlin.math.abs
import kotlin.math.exp

/**
 * Ekranda akan konum (sözler). Oynatıcıdan saniyede birkaç kez gelen ölçümleri akıcı bir saate çevirir.
 *
 * Kural: gerçek bir sarma olmadıkça asla geri gitmez. Ölçüm biraz geride ya da ilerideyse saat hafifçe
 * yavaşlar ya da hızlanır; ölçümler geciktiğinde (telefon yavaşken) olduğu yerde donmaz, akmayı sürdürür.
 */
class SmoothClock(start: Long = 0L) {
    private var shown = start.toDouble()
    private var lastFrame = Long.MIN_VALUE
    private var lastSeek = Int.MIN_VALUE

    val position: Long get() = shown.toLong()

    /**
     * Çalarken her karede çağrılır. [frameMs]: karenin zamanı. [measured]: ölçülen konum, [ageMs] kadar önce
     * alınmış. [seek]: her sarmada değişen sayı.
     */
    fun frame(frameMs: Long, measured: Long, ageMs: Long, speed: Float, seek: Int): Long {
        val dt = if (lastFrame == Long.MIN_VALUE) 0L else (frameMs - lastFrame).coerceIn(0, 1_000)
        lastFrame = frameMs
        val target = measured + ageMs.coerceIn(0, MAX_AGE_MS) * speed.toDouble()
        if (jumped(seek) || abs(target - shown) > SNAP_MS) {
            shown = target
            return position
        }
        val step = dt * speed.toDouble()
        val error = target - (shown + step)
        shown += (step + error * (1 - exp(-dt / EASE_MS))).coerceAtLeast(step * 0.2)
        return position
    }

    /** Duraklatılmışken: son ölçüm az geride kalmış olabilir, o yüzden geri gidilmez. */
    fun rest(measured: Long, seek: Int): Long {
        lastFrame = Long.MIN_VALUE
        if (jumped(seek) || measured > shown || shown - measured > SNAP_MS) shown = measured.toDouble()
        return position
    }

    private fun jumped(seek: Int): Boolean = (seek != lastSeek).also { lastSeek = seek }

    private companion object {
        /** Bundan büyük fark artık kayma değil, gerçekten başka bir yerdir. */
        const val SNAP_MS = 1_500.0
        const val EASE_MS = 350.0
        const val MAX_AGE_MS = 15_000L
    }
}

/** Gösterilecek konum: controller'ın söylediği mi, oynatıcının gerçek konumu mu? */
object LivePosition {
    /** [sinceSeek]: son sarmadan bu yana ms. */
    fun pick(told: Long, real: Long, sinceSeek: Long): Long =
        if (sinceSeek > 1_500 || abs(told - real) < 250) real else told
}
