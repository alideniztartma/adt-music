package com.alideniz.adtmusic.core

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * Şarkılar arasındaki ses seviyesi farkını eşitleyen kazanç hesabı.
 *
 * Kısa pencerelere göre değil, şarkının uzun süreli ortalama gücüne göre çalışır; kazanç saniyede
 * en çok birkaç desibel değişir. Böylece şarkının içindeki sessiz/yüksek bölümler (müziğin kendi
 * dinamiği) korunur, yalnızca şarkıdan şarkıya fark giderilir.
 */
class Leveler {
    /** O anki kazanç (dB). */
    var gainDb = 0f
        private set
    private var energy = 0.0
    private var weight = 0.0
    /** Şarkının şu ana kadarki en yüksek tepesi (yükseltme bunu kırpmasın). */
    private var trackPeak = 0f

    /** Yeni şarkı: ortalama baştan ölçülür, kazanç ani değişmez. */
    fun newTrack() {
        // Eski şarkının ağırlığı küçülür ama kazanç yerinde kalır
        weight *= 0.05
        energy *= 0.05
        trackPeak = 0f
    }

    fun reset() {
        gainDb = 0f
        energy = 0.0
        weight = 0.0
        trackPeak = 0f
    }

    fun copyFrom(o: Leveler) {
        gainDb = o.gainDb
        energy = o.energy
        weight = o.weight
        trackPeak = o.trackPeak
    }

    /**
     * [meanSquare]: bloğun ortalama karesi (0..1), [peak]: en yüksek mutlak örnek, [seconds]: süresi.
     * Bloğun sonunda ulaşılacak doğrusal kazancı döner.
     */
    fun update(meanSquare: Double, peak: Float, seconds: Double): Float {
        if (seconds <= 0) return linear(gainDb)
        val db = 10 * log10(meanSquare.coerceAtLeast(1e-12))
        if (db > GATE_DB) {
            // Üstel unutma: yaklaşık son 20 saniyenin ortalaması
            val keep = 0.5.pow(seconds / HALF_LIFE_SEC)
            energy = energy * keep + meanSquare * seconds
            weight = weight * keep + seconds
        }
        if (weight > 0) {
            val loudness = 10 * log10((energy / weight).coerceAtLeast(1e-12))
            var target = (TARGET_DB - loudness).toFloat().coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
            // Tepeler kırpılmasın: yükseltme, şarkının en yüksek tepesine göre sınırlanır
            if (peak > trackPeak) trackPeak = peak
            if (trackPeak > 0.001f) target = minOf(target, maxOf(-20f * log10(trackPeak) - 0.5f, MIN_GAIN_DB))
            val slew = (if (target < gainDb) DOWN_DB_PER_SEC else UP_DB_PER_SEC) * seconds.toFloat()
            gainDb = if (abs(target - gainDb) <= slew) target else gainDb + if (target > gainDb) slew else -slew
        }
        return linear(gainDb)
    }

    companion object {
        const val TARGET_DB = -16.0
        private const val GATE_DB = -50.0
        private const val HALF_LIFE_SEC = 14.0
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 9f
        const val UP_DB_PER_SEC = 1.5f
        const val DOWN_DB_PER_SEC = 9f

        fun linear(db: Float): Float = 10f.pow(db / 20f)

        /** Yumuşak sınırlayıcı: 0,9'un üstünü bükerek 1'i aşmasını engeller. */
        fun softClip(v: Float): Float = when {
            v > 0.9f -> 0.9f + (v - 0.9f) / (1f + (v - 0.9f) * 10f)
            v < -0.9f -> -0.9f + (v + 0.9f) / (1f - (v + 0.9f) * 10f)
            else -> v
        }.coerceIn(-1f, 1f)
    }
}
