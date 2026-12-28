package com.alideniz.adtmusic.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.core.LetterTiming
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Henüz söylenmemiş harfin parlaklığı. */
private const val UNSUNG = 0.32f

/**
 * Apple Music'teki gibi harf harf akan söz satırı: sırası gelen harf hafifçe büyüyüp yükselir ve parlar.
 *
 * Metin bir kez yerleştirilir; her karede yalnızca çizim yenilenir ([atMs] çizerken okunur). Satır
 * bitince ya da çalan satır değilken hiç kare istemez. Harfler ayrı ayrı yazılmaz, yerleşmiş metin
 * parça parça gösterilir: satır kırılması, sağdan sola yazı ve bitişik harfler bozulmaz.
 */
@Composable
internal fun LetterLine(
    text: String,
    plan: LetterTiming.Plan,
    current: Boolean,
    atMs: () -> Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val color = AdtTheme.colors.ink
    // Uygulamadaki "Animasyonları azalt" ya da telefonun kendi ayarı: harfler yerinde durur, yalnızca parlar
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemStill = remember { !ValueAnimator.areAnimatorsEnabled() ||
        context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true }
    val still = AdtTheme.reduceMotion || systemStill
    val active by animateFloatAsState(if (current) 1f else 0f, tween(420), label = "lyLetters")
    val clock by rememberUpdatedState(atMs)
    // Son harf de bitince değer sabit kalır, satır yeniden çizilmez
    val ms by remember(plan) { derivedStateOf { clock().coerceIn(0f, plan.endMs) } }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    BasicText(
        text,
        modifier.drawWithCache {
            val l = layout
            if (l == null || l.layoutInput.text.text != text) onDrawWithContent { drawContent() }
            else {
                val font = style.fontSize.toPx()
                val boxes by lazy(LazyThreadSafetyMode.NONE) { letterBoxes(l, plan, font) }
                val halo = if (still || color.luminance() < 0.5f) null else Brush.radialGradient(
                    listOf(color.copy(alpha = 0.16f), color.copy(alpha = 0f)), center = Offset.Zero, radius = font * 0.95f,
                )
                onDrawWithContent {
                    val a = active
                    if (a <= 0.001f) drawText(l, color = color)
                    else drawLetters(l, plan, boxes, ms, a, if (still) 0f else font, color, halo)
                }
            }
        },
        style = style.copy(color = color, fontFeatureSettings = "liga 0, clig 0"),
        onTextLayout = { layout = it },
    )
}

/** Her harfin metindeki kutusu. Kutular aralık bırakmaz; satır uçları taşan çizgiler için biraz geniştir. */
private class LetterBoxes(val rect: Array<Rect>, val line: IntArray, val baseline: FloatArray)

private fun letterBoxes(l: TextLayoutResult, plan: LetterTiming.Plan, font: Float): LetterBoxes {
    val line = IntArray(plan.size) { l.getLineForOffset(plan.from[it]) }
    val left = FloatArray(plan.size)
    val right = FloatArray(plan.size)
    for (i in 0 until plan.size) {
        var a = Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (k in plan.from[i] until plan.to[i]) {
            val r = l.getBoundingBox(k)
            if (r.width > 0f) { a = minOf(a, r.left); b = maxOf(b, r.right) }
        }
        if (a <= b) { left[i] = a; right[i] = b }
    }
    val ends = line.indices.groupBy { line[it] }
    ends.values.forEach { row ->
        val seen = row.filter { right[it] > left[it] }
        seen.minByOrNull { left[it] }?.let { left[it] -= font * 0.2f }
        seen.maxByOrNull { right[it] }?.let { right[it] += font * 0.2f }
    }
    val rect = Array(plan.size) { i ->
        Rect(
            left[i], if (line[i] == 0) -font else l.getLineTop(line[i]),
            right[i], if (line[i] == l.lineCount - 1) l.size.height + font else l.getLineBottom(line[i]),
        )
    }
    return LetterBoxes(rect, line, FloatArray(plan.size) { l.getLineBaseline(line[it]) })
}

/** [move]: harflerin oynama ölçüsü (yazı boyu); 0 ise yerlerinde dururlar. */
private fun DrawScope.drawLetters(
    l: TextLayoutResult, plan: LetterTiming.Plan, boxes: LetterBoxes, ms: Float, active: Float, move: Float, color: Color, halo: Brush?,
) {
    val dim = 1f - (1f - UNSUNG) * active
    val lift = move * 0.07f * active

    if (halo != null) for (i in 0 until plan.size) {
        val p = plan.progress(i, ms)
        if (p <= 0f || p >= 1f || plan.blank[i]) continue
        val r = boxes.rect[i]
        translate((r.left + r.right) / 2f, boxes.baseline[i] - move * 0.35f) {
            drawCircle(halo, radius = move * 0.95f, center = Offset.Zero, alpha = sin(p * PI.toFloat()) * active)
        }
    }

    // Söylenmiş ve söylenmemiş komşu harfler tek parça çizilir; yalnızca sırası gelenler ayrı ayrı
    var run: Rect? = null
    var runDone = false
    var runFlat = false
    var runLine = -1
    fun flush() {
        run?.let { drawPart(l, it, color, if (runDone) 1f else dim, if (runDone && !runFlat) -lift else 0f) }
        run = null
    }
    for (i in 0 until plan.size) {
        val r = boxes.rect[i]
        if (r.width <= 0f) continue
        val p = plan.progress(i, ms)
        if (p <= 0f || p >= 1f) {
            val done = p >= 1f
            val was = run
            val touches = was != null && runLine == boxes.line[i] && runDone == done && runFlat == plan.joined[i] &&
                (abs(r.left - was.right) < 0.5f || abs(r.right - was.left) < 0.5f)
            if (touches) run = Rect(minOf(was!!.left, r.left), r.top, maxOf(was.right, r.right), r.bottom)
            else { flush(); run = r; runDone = done; runFlat = plan.joined[i]; runLine = boxes.line[i] }
            continue
        }
        flush()
        if (plan.blank[i]) continue
        val bright = 1f - (1f - p) * (1f - p)
        val alpha = dim + (1f - dim) * bright
        if (move == 0f || plan.joined[i]) drawPart(l, r, color, alpha, 0f)
        else drawPart(
            l, r, color, alpha, -lift * settle(p),
            grow = 1f + 0.1f * sin(p * PI.toFloat()) * active,
            pivot = Offset((r.left + r.right) / 2f, boxes.baseline[i]),
        )
    }
    flush()
}

/** Yerine otururken hafifçe aşıp geri gelen hareket. */
private fun settle(p: Float): Float { val q = p - 1f; return 1f + 2.4f * q * q * q + 1.4f * q * q }

private fun DrawScope.drawPart(l: TextLayoutResult, r: Rect, color: Color, alpha: Float, dy: Float, grow: Float = 1f, pivot: Offset = Offset.Zero) {
    withTransform({
        if (dy != 0f) translate(0f, dy)
        if (grow != 1f) scale(grow, grow, pivot)
        clipRect(r.left, r.top, r.right, r.bottom)
    }) { drawText(l, color = color.copy(alpha = color.alpha * alpha)) }
}

/**
 * Çalgı arası: sırayla dolan üç nokta, sözün ne zaman geleceğini gösterir. Hareketi yalnızca şarkının
 * konumundan gelir: şarkı durunca durur, çalan satır değilken yeniden çizilmez.
 */
@Composable
internal fun BreakDots(
    current: Boolean, atMs: () -> Long, lengthMs: Long, textSize: Int, lineFactor: Float, centered: Boolean, color: Color, modifier: Modifier = Modifier,
) {
    val systemStill = remember { !ValueAnimator.areAnimatorsEnabled() }
    val still = AdtTheme.reduceMotion || systemStill
    val density = androidx.compose.ui.platform.LocalDensity.current
    val height = with(density) { (textSize * lineFactor).sp.toDp() }
    val clock by rememberUpdatedState(atMs)
    androidx.compose.foundation.layout.Box(
        modifier.height(height).semantics { contentDescription = "Çalgı arası" }.drawBehind {
            val r = textSize.sp.toPx() * 0.19f
            val gap = r * 3.1f
            val at = if (current) clock().coerceIn(0, lengthMs) else 0L
            val f = at.toFloat() / lengthMs
            // Söz gelmeden hemen önce noktalar toplanıp kaybolur
            val leave = if (current && !still) ((lengthMs - at) / 450f).coerceIn(0f, 1f) else 1f
            val breath = if (current && !still) 1f + 0.12f * sin(at / 1000f * PI.toFloat()) else 1f
            val first = if (centered) size.width / 2f - gap else r * 1.25f
            for (k in 0 until 3) {
                val full = if (current) (f * 3f - k).coerceIn(0f, 1f) else 0f
                drawCircle(color, r * breath * leave, Offset(first + k * gap, size.height / 2f), alpha = if (current) 0.3f + 0.7f * full else 0.5f)
            }
        },
    )
}
