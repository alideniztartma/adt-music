package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.core.SheetMath
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.launch

/** Satırı sağa kaydırınca [onAction] çalışır ve satır yerine döner. Arkasında vurgu renginde bir artı belirir. */
fun Modifier.swipeAction(onAction: () -> Unit): Modifier = composed {
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val hapticsOn by rememberUpdatedState(LocalHapticsEnabled.current)
    val action by rememberUpdatedState(onAction)
    val x = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    val trigger = with(LocalDensity.current) { 72.dp.toPx() }
    this
        .draggable(
            rememberDraggableState { dx ->
                val next = SheetMath.rubber(x.value, dx, trigger)
                scope.launch { x.snapTo(next) }
                val now = next >= trigger
                if (now && !armed && hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                armed = now
            },
            Orientation.Horizontal,
            onDragStopped = {
                if (armed) action()
                armed = false
                x.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 500f))
            },
        )
        .drawBehind {
            val w = x.value
            if (w <= 0.5f) return@drawBehind
            drawRect(if (armed) c.accent else c.surface, size = Size(w, size.height))
            // Artı işareti: eşiğe yaklaştıkça büyür
            val r = 9.dp.toPx() * (w / trigger).coerceIn(0f, 1f)
            val mid = Offset(minOf(w / 2f, trigger / 2f), size.height / 2f)
            val tint = if (armed) c.onAccent else c.muted
            drawLine(tint, mid - Offset(r, 0f), mid + Offset(r, 0f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(tint, mid - Offset(0f, r), mid + Offset(0f, r), 2.dp.toPx(), StrokeCap.Round)
        }
        .graphicsLayer { translationX = x.value }
}
