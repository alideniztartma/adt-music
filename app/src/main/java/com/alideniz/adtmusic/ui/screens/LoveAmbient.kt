package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.delay
import kotlin.math.sin

/**
 * Love temasında uygulamanın her yerinde görünen kalpler:
 *  - arada bir ekranın altından birkaç küçük, soluk kalp süzülür (dikkat dağıtmasın diye seyrek),
 *  - bir şarkı beğenilince ekranın ortasından kalpler fışkırır.
 * Yalnızca çizer; dokunmaları engellemez. "Animasyonları azalt" açıksa süzülme durur,
 * beğenide tek bir kalp yerinde belirip kaybolur.
 */
@Composable
fun LoveAmbientHearts(modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    if (!c.isLove) return
    val app = LocalContext.current.container
    val enabled by app.settings.loveHearts.flow.collectAsState()
    if (!enabled) return
    val reduce = AdtTheme.reduceMotion
    val hearts = remember { mutableStateListOf<AmbientHeart>() }
    var now by remember { mutableLongStateOf(0L) }

    // Arada bir süzülen kalpler
    LaunchedEffect(reduce) {
        if (reduce) return@LaunchedEffect
        val rnd = java.util.Random()
        delay(2_500)
        while (true) {
            val t0 = withFrameMillis { it }
            hearts += LoveAmbientMath.wave(t0, rnd)
            delay(LoveAmbientMath.WAVE_GAP_MS + rnd.nextInt(8_000))
        }
    }
    // Beğenince kalp patlaması
    LaunchedEffect(reduce) {
        val rnd = java.util.Random()
        var prev: Set<String>? = null
        val started = System.currentTimeMillis()
        app.likedIds.collect { ids ->
            // İlk saniyede veritabanı yükleniyor olabilir: o değişiklik beğeni sayılmaz
            val settling = System.currentTimeMillis() - started < 1_500
            val added = if (settling) 0 else LoveAmbientMath.newLikes(prev, ids)
            prev = ids
            if (added > 0) {
                val t0 = withFrameMillis { it }
                if (hearts.size < 40) hearts += LoveAmbientMath.burst(t0, rnd, reduce)
            }
        }
    }
    val any = hearts.isNotEmpty()
    LaunchedEffect(any) {
        while (hearts.isNotEmpty()) {
            now = withFrameMillis { it }
            hearts.removeAll { now - it.born > it.life }
        }
    }
    if (!any) return
    LoveHeartsFrame(hearts, now, modifier)
}

/** Kalplerin belli bir andaki çizimi (ekran görüntüsü testleri de bunu kullanır). */
@Composable
internal fun LoveHeartsFrame(hearts: List<AmbientHeart>, now: Long, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val soft = lerp(c.accent, Color.White, 0.38f)
    Canvas(modifier.fillMaxSize()) {
        hearts.forEachIndexed { i, h ->
            if (now < h.born) return@forEachIndexed
            val t = ((now - h.born).toFloat() / h.life).coerceIn(0f, 1f)
            val rise = t * (2f - t) // yavaşlayarak yükselir
            val y = size.height * (h.startY - h.rise * rise)
            val x = size.width * (h.x + h.dx * rise + h.sway * sin(t * 6.28f * 1.3f + h.phase))
            val alpha = when {
                t < 0.15f -> t / 0.15f
                t > 0.6f -> (1f - t) / 0.4f
                else -> 1f
            }.coerceIn(0f, 1f) * h.peak
            val grow = if (h.burst) 0.5f + 0.5f * (t * 5f).coerceAtMost(1f) else 1f
            drawLoveHeart(Offset(x, y), h.size.dp.toPx() * grow, (if (i % 3 == 1) soft else c.accent).copy(alpha = alpha))
        }
    }
}

internal class AmbientHeart(
    val born: Long,
    val life: Long,
    /** Ekran genişliğine oranla başlangıç yeri */
    val x: Float,
    /** Ekran yüksekliğine oranla başlangıç yeri */
    val startY: Float,
    /** Ne kadar yükseleceği (ekran yüksekliği oranı) */
    val rise: Float,
    /** Yükselirken yana kayma (patlamada yelpaze gibi açılır) */
    val dx: Float,
    val sway: Float,
    val size: Float,
    val phase: Float,
    /** En yüksek opaklık */
    val peak: Float,
    val burst: Boolean,
)

internal object LoveAmbientMath {
    const val WAVE_GAP_MS = 16_000L

    /**
     * Beğenilenlere yeni eklenen şarkı sayısı. İlk okumada ya da toplu değişiklikte
     * (yedekten geri yükleme, eşitleme) 0 döner ki ekran kalp yağmuruna dönmesin.
     */
    fun newLikes(prev: Set<String>?, now: Set<String>): Int {
        if (prev == null) return 0
        val added = now.count { it !in prev }
        return if (added in 1..3) added else 0
    }

    /** Alttan süzülen 2-3 küçük, soluk kalp. */
    fun wave(t0: Long, rnd: java.util.Random): List<AmbientHeart> = List(2 + rnd.nextInt(2)) { i ->
        AmbientHeart(
            born = t0 + i * 900L + rnd.nextInt(400),
            life = 6_500L + rnd.nextInt(1_500),
            x = 0.08f + rnd.nextFloat() * 0.84f,
            startY = 1.02f,
            rise = 0.42f + rnd.nextFloat() * 0.2f,
            dx = 0f,
            sway = 0.015f + rnd.nextFloat() * 0.03f,
            size = 6f + rnd.nextFloat() * 6f,
            phase = rnd.nextFloat() * 6.28f,
            peak = 0.18f + rnd.nextFloat() * 0.12f,
            burst = false,
        )
    }

    /** Beğenince ekranın ortasından yelpaze gibi açılan kalpler. */
    fun burst(t0: Long, rnd: java.util.Random, reduce: Boolean): List<AmbientHeart> =
        if (reduce) listOf(
            AmbientHeart(t0, 1_200L, 0.5f, 0.5f, 0f, 0f, 0f, 22f, 0f, 0.85f, burst = true)
        ) else List(8) { i ->
            AmbientHeart(
                born = t0 + i * 45L,
                life = 1_500L + rnd.nextInt(500),
                x = 0.5f + (rnd.nextFloat() - 0.5f) * 0.12f,
                startY = 0.62f,
                rise = 0.28f + rnd.nextFloat() * 0.18f,
                dx = (i - 3.5f) / 3.5f * (0.12f + rnd.nextFloat() * 0.1f),
                sway = 0.01f,
                size = 9f + rnd.nextFloat() * 9f,
                phase = rnd.nextFloat() * 6.28f,
                peak = 0.9f,
                burst = true,
            )
        }
}
