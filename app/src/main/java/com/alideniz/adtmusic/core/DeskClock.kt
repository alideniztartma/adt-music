package com.alideniz.adtmusic.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** "Masa saati" ekranının küçük hesapları. Android'e bağlı değildir. */
object DeskClock {
    /** Gece saatleri: ekran kısılır. */
    fun isNight(hour: Int): Boolean = hour >= 22 || hour < 7

    /**
     * Saatlerce aynı yerde duran yazı OLED ekranda iz bırakır: içerik her dakika biraz yer değiştirir.
     * -1 ile 1 arası iki sayı döner; art arda iki dakika hiç aynı yerde durmaz.
     */
    fun drift(minuteOfDay: Int): Pair<Float, Float> {
        val a = minuteOfDay * 2 * PI / 11
        val b = minuteOfDay * 2 * PI / 17
        return sin(a).toFloat() to cos(b).toFloat()
    }

    /** Söylenen satır ve ondan sonraki dolu satır. [times] artan sırada; söz başlamadıysa ilk satır "sonraki"dir. */
    fun lines(times: List<Long>, texts: List<String>, positionMs: Long): Pair<String, String> {
        val at = times.indexOfLast { it <= positionMs }
        val now = texts.getOrNull(at)?.trim().orEmpty()
        val next = texts.drop(at + 1).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return now to next
    }
}
