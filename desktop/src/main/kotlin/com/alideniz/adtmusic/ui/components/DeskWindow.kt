package com.alideniz.adtmusic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay

/**
 * Pencerenin durumu ve sürekli animasyonların temposu. Pencerede tek bir şey kıpırdasa bile bütün pencere yeniden
 * çizilir; bu yüzden süs animasyonları ekranın hızında (120 Hz) değil, gözün gördüğü kadar ilerler. Müzik
 * uygulaması çoğu zaman arkada durur: pencere öne gelene kadar tempo iyice düşer, küçültülünce durur.
 */
object DeskWindow {
    @Volatile var minimized = false
    @Volatile var focused = true

    /** Java'nın uygulayamadığı küsuratlı ekran ölçeği (Linux). Pencere boyları bununla çarpılır. */
    var extraScale = 1f

    /** Küçük göstergelerin ortak saati (saniyede 15). Hepsi aynı anda ilerler ki tek kare yetsin. */
    private const val TICK_MS = 66L

    /** Ortak saatin bir sonraki adımına kalan süre; [every]: kaç adımda bir. */
    fun untilTick(every: Int = 1, now: Long = System.currentTimeMillis()): Long = TICK_MS * every - now % (TICK_MS * every)

    /** Süs animasyonunun iki karesi arası: [wanted] pencere öndeyken istenen. */
    internal fun gap(wanted: Int): Int = if (focused) wanted else maxOf(wanted, 50)
}

/** Sıradaki kareyi bekler; kareler arası en az [gapMs] olur. 16: akıcı (60), 33: yavaş zeminler (30). */
suspend fun ambientFrame(gapMs: Int): Long {
    while (DeskWindow.minimized) delay(500)
    // 8 ms pay: kare ekran tazelemesine denk geldiği için tam süre beklenirse hep bir kare kaçar
    delay((DeskWindow.gap(gapMs) - 8L).coerceAtLeast(0))
    return withFrameMillis { it }
}

/** 0..1 arasında dönen zaman. [running] false olunca olduğu yerde durur. Çizim sırasında okunmalı. */
@Composable
fun rememberPhase(periodMs: Int, running: Boolean, speed: Float = 1f, gapMs: Int = 33): State<Float> {
    val state = remember { mutableFloatStateOf(0f) }
    if (running && speed != 0f) LaunchedEffect(periodMs, speed, gapMs) {
        var last = withFrameMillis { it }
        while (true) {
            val now = ambientFrame(gapMs)
            // Pencere küçültülüp geri gelince zaman sıçramasın
            state.floatValue = (state.floatValue + (now - last).coerceAtMost(250) * speed / periodMs) % 1f
            last = now
        }
    }
    return state
}
