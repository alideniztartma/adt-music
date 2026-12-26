package com.alideniz.adtmusic.ui.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.ui.theme.AdtTheme

/** Sağ panelde ne açık: sıra, sözler ya da hiçbiri. */
enum class SidePanel { QUEUE, LYRICS }

/** Masaüstü kabuğunun kendi durumu (Android'de karşılığı yok). */
@Stable
class DeskUi {
    var panel by mutableStateOf<SidePanel?>(SidePanel.QUEUE)
    var sidebarCollapsed by mutableStateOf(false)
    val searchFocus = FocusRequester()

    fun toggle(p: SidePanel) {
        panel = if (panel == p) null else p
    }
}

val LocalDeskUi = staticCompositionLocalOf<DeskUi> { error("DeskUi sağlanmadı") }

/** Fare üzerine gelince hafifçe boyanan, seçiliyken dolu zemin. Masaüstü listeleri ve menüleri için. */
fun Modifier.hoverSurface(selected: Boolean = false, shape: Shape? = null, strong: Boolean = false): Modifier = composed {
    val c = AdtTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val target = when {
        selected -> c.surface
        hovered -> if (strong) c.surface else c.surface.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val bg by animateColorAsState(target, tween(120), label = "hover")
    this
        .hoverable(source)
        .pointerHoverIcon(PointerIcon.Hand)
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .background(bg)
}

/** Fare üzerindeyken true. */
@Composable
fun rememberHover(): Pair<MutableInteractionSource, Boolean> {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    return source to hovered
}

/**
 * Masaüstü kaydırıcısı (ilerleme ve ses için): tıklayarak ya da sürükleyerek değer seçilir,
 * fare üstündeyken kalınlaşır ve tutamaç görünür. [onChange] sürüklerken, [onCommit] bırakınca çağrılır.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DeskSlider(
    value: () -> Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onChange: ((Float) -> Unit)? = null,
    onScroll: ((Float) -> Unit)? = null,
    activeColor: Color = AdtTheme.colors.ink,
    hoverColor: Color = AdtTheme.colors.accent,
    trackColor: Color = AdtTheme.colors.line,
    height: Dp = 18.dp,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val (source, hovered) = rememberHover()
    val commit by rememberUpdatedState(onCommit)
    val change by rememberUpdatedState(onChange)
    val scroll by rememberUpdatedState(onScroll)
    val active = hovered || dragging != null
    Box(
        modifier
            .height(height)
            .hoverable(source)
            .pointerHoverIcon(PointerIcon.Hand)
            .onPointerEvent(PointerEventType.Scroll) { e ->
                val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                scroll?.invoke(-dy)
            }
            .pointerInput(Unit) {
                detectTapGestures { off -> commit((off.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { off -> dragging = (off.x / size.width).coerceIn(0f, 1f); change?.invoke(dragging!!) },
                    onDragEnd = { dragging?.let { commit(it) }; dragging = null },
                    onDragCancel = { dragging = null },
                ) { ch, _ ->
                    val f = (ch.position.x / size.width).coerceIn(0f, 1f)
                    dragging = f
                    change?.invoke(f)
                }
            }
            // Yalnız çizilir: konum saniyede birkaç kez değişirken yerleşim ve düzen yeniden hesaplanmasın
            .drawBehind {
                val v = (dragging ?: value()).coerceIn(0f, 1f)
                val h = (if (active) 5.dp else 3.dp).toPx()
                val top = (size.height - h) / 2
                val round = CornerRadius(h / 2)
                drawRoundRect(trackColor, Offset(0f, top), Size(size.width, h), round)
                if (v > 0f) drawRoundRect(if (active) hoverColor else activeColor, Offset(0f, top), Size(size.width * v, h), round)
                if (active) {
                    val r = 6.dp.toPx()
                    drawCircle(activeColor, r, Offset((size.width * v).coerceAtLeast(r), size.height / 2))
                }
            }
    )
}

/** İnce dikey ayraç. */
@Composable
fun VLine(color: Color = AdtTheme.colors.line) {
    Box(Modifier.fillMaxHeight().width(1.dp).background(color))
}

/** "3:07" gibi süre. */
fun mmss(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
