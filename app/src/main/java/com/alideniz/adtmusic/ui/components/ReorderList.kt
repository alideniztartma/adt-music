package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.core.SheetMath

/** Satırların sol başındaki tutma kolunun genişliği: buradan tutulan satır taşınır. */
val REORDER_HANDLE = 52.dp

/**
 * Tutma kolundan sürüklenip sıralanan liste. Satır kenara gelince liste kendiliğinden kayar;
 * yani 200 şarkılık listede de bir şarkı en alttan en üste tek hareketle taşınır.
 */
@Composable
fun <T> ReorderList(
    items: List<T>,
    key: (T) -> Any,
    rowHeight: Dp,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    row: @Composable (index: Int, item: T, dragging: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val rowPx = with(density) { rowHeight.toPx() }
    val handle = with(density) { REORDER_HANDLE.toPx() }
    val haptic = LocalHapticFeedback.current
    val hapticsOn by rememberUpdatedState(LocalHapticsEnabled.current)
    val count by rememberUpdatedState(items.size)
    val move by rememberUpdatedState(onMove)
    var from by remember { mutableIntStateOf(-1) }
    // Taşınan satırın üst kenarı (listenin görünen alanına göre)
    var top by remember { mutableFloatStateOf(0f) }
    val to by remember {
        derivedStateOf {
            val first = state.layoutInfo.visibleItemsInfo.firstOrNull()
            if (from < 0 || first == null) -1 else SheetMath.dropIndex(top, first.index, first.offset.toFloat(), rowPx, count)
        }
    }

    LaunchedEffect(from >= 0) {
        if (from < 0) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1e9f; last = now
            val v = SheetMath.edgeScroll(top, rowPx, state.layoutInfo.viewportSize.height.toFloat())
            if (v != 0f) state.scrollBy(v * dt)
        }
    }
    LaunchedEffect(to) { if (from >= 0 && to != from && hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    Box(
        modifier.clipToBounds().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.position.x > handle) return@awaitEachGesture
                val hit = state.layoutInfo.visibleItemsInfo.firstOrNull { down.position.y >= it.offset && down.position.y < it.offset + it.size } ?: return@awaitEachGesture
                down.consume()
                from = hit.index; top = hit.offset.toFloat()
                if (hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                var ok = false
                try {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (c.changedToUpIgnoreConsumed()) { c.consume(); ok = true; break }
                        top += c.positionChange().y
                        c.consume()
                    }
                } finally {
                    val a = from; val b = to
                    from = -1
                    if (ok && a >= 0 && b >= 0 && a != b) {
                        // En üstteki satır taşınınca liste onun peşinden kaymasın, göründüğü yerde kalsın
                        state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
                        move(a, b)
                    }
                }
            }
        },
    ) {
        LazyColumn(state = state) {
            itemsIndexed(items, key = { _, t -> key(t) }, contentType = { _, _ -> "satır" }) { i, item ->
                val target = when {
                    from < 0 || i == from -> 0f
                    from < to && i in (from + 1)..to -> -rowPx
                    from > to && i in to until from -> rowPx
                    else -> 0f
                }
                val shift = animateFloatAsState(target, spring(stiffness = 600f), label = "kayma")
                Box(
                    (if (from < 0) Modifier.animateItem() else Modifier)
                        .fillMaxWidth().height(rowHeight)
                        .graphicsLayer {
                            // Bırakılınca satırlar zaten yeni yerinde: geri kayma gösterme
                            translationY = if (from < 0) 0f else shift.value
                            alpha = if (i == from) 0f else 1f
                        }
                        .semantics {
                            customActions = listOfNotNull(
                                if (i > 0) CustomAccessibilityAction("Yukarı taşı") { move(i, i - 1); true } else null,
                                if (i < items.lastIndex) CustomAccessibilityAction("Aşağı taşı") { move(i, i + 1); true } else null,
                            )
                        },
                ) { row(i, item, false) }
            }
        }
        // Parmağın altındaki satır listenin üstünde ayrı çizilir: aslı ekrandan çıksa da kaybolmaz
        items.getOrNull(from)?.let { item ->
            Box(
                Modifier.fillMaxWidth().height(rowHeight).graphicsLayer {
                    translationY = top
                    scaleX = 1.02f; scaleY = 1.02f
                    shadowElevation = 18f
                },
            ) { row(from, item, true) }
        }
    }
}
