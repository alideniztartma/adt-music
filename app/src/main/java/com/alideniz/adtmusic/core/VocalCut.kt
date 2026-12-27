package com.alideniz.adtmusic.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Karaoke: vokali kısar. Şarkılarda vokal çoğunlukla tam ortadadır (iki kanalda aynıdır); iki kanalın farkı
 * alınınca sönümlenir. Ortadaki bas ve davul kaybolmasın diye çok kalın ve çok ince sesler geri eklenir.
 * Sonuç iki kanala da aynı verilir: tek hoparlörlü telefonda ya da kolonda birbirini götürmez.
 */
class VocalCut(sampleRate: Int) {
    var left = 0f; private set
    var right = 0f; private set

    /** 0: dokunma, 1: tam. Aç/kapat anında çıt sesi olmasın diye yavaşça değişir. */
    private var amount = 0f
    private val step = 1f / (0.08f * sampleRate)
    private val low = Biquad.lowPass(180f, sampleRate)
    private val high = Biquad.highPass(7_500f.coerceAtMost(sampleRate * 0.45f), sampleRate)

    private val decay = 1f - 1f / (2f * sampleRate) // yaklaşık son iki saniye
    private var midPower = 0f
    private var sidePower = 0f
    private var heard = 0

    /** Kayıt tek kanallıysa fark sessizliktir: şarkıyı susturmak yerine olduğu gibi bırakılır. */
    val mono: Boolean get() = heard > warmUp && sidePower < midPower * 1e-4f
    private val warmUp = sampleRate / 4

    fun newTrack() { heard = 0; midPower = 0f; sidePower = 0f }

    fun process(l: Float, r: Float, on: Boolean) {
        val mid = (l + r) * 0.5f
        val side = (l - r) * 0.5f
        midPower = midPower * decay + mid * mid
        sidePower = sidePower * decay + side * side
        if (heard < Int.MAX_VALUE && (mid != 0f || side != 0f)) heard++
        val kept = low.next(mid) + 0.6f * high.next(mid)
        val target = if (on && !mono) 1f else 0f
        amount = if (amount < target) minOf(target, amount + step) else maxOf(target, amount - step)
        val cut = 1.5f * side + kept
        left = l + (cut - l) * amount
        right = r + (cut - r) * amount
    }

    /** Etkisi bütünüyle geçti mi (o zaman ses hiç işlenmeden geçirilebilir). */
    val idle: Boolean get() = amount == 0f

    private class Biquad(private val b0: Float, private val b1: Float, private val b2: Float, private val a1: Float, private val a2: Float) {
        private var z1 = 0f
        private var z2 = 0f
        fun next(x: Float): Float {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        companion object {
            private val Q = 1f / sqrt(2f)
            fun lowPass(hz: Float, rate: Int) = make(hz, rate, true)
            fun highPass(hz: Float, rate: Int) = make(hz, rate, false)
            private fun make(hz: Float, rate: Int, lowPass: Boolean): Biquad {
                val w = 2 * PI * hz / rate
                val alpha = sin(w) / (2 * Q)
                val a0 = 1 + alpha
                val k = if (lowPass) 1 - cos(w) else 1 + cos(w)
                val mid = (if (lowPass) k else -k) / a0
                return Biquad((k / 2 / a0).toFloat(), mid.toFloat(), (k / 2 / a0).toFloat(), (-2 * cos(w) / a0).toFloat(), ((1 - alpha) / a0).toFloat())
            }
        }
    }
}
