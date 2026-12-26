package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Aşağı çekince yenileme: çektikçe halka dolar, eşiği geçince titreşir, bırakınca yenilenir. */
@Composable
fun PullRefresh(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val limit = with(density) { 76.dp.toPx() }
    val rest = with(density) { 54.dp.toPx() }
    val pull = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    // Yalnızca elle çekilince görünür: açılıştaki sessiz yenileme sayfayı itmez
    var byPull by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val hapticsOn by rememberUpdatedState(LocalHapticsEnabled.current)
    val refresh by rememberUpdatedState(onRefresh)
    val busy by rememberUpdatedState(refreshing)

    LaunchedEffect(refreshing, byPull) {
        if (!byPull) return@LaunchedEffect
        if (refreshing) pull.animateTo(rest, spring(dampingRatio = 0.8f, stiffness = 400f))
        else {
            delay(350) // çok hızlı bitse de döndüğü görülsün
            pull.animateTo(0f, tween(240))
            byPull = false
        }
    }
    val connection = remember(limit) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (byPull || pull.value <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(available.y, -pull.value / DRAG)
                scope.launch { pull.snapTo((pull.value + used * DRAG).coerceAtLeast(0f)) }
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (byPull || busy || available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                scope.launch {
                    // Uzadıkça ağırlaşır
                    val room = (1f - pull.value / (limit * 2.2f)).coerceIn(0.05f, 1f)
                    pull.snapTo(pull.value + available.y * DRAG * room)
                    val now = pull.value >= limit
                    if (now != armed) {
                        armed = now
                        if (now && hapticsOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (byPull || pull.value <= 0f) return Velocity.Zero
                if (armed) { armed = false; byPull = true; refresh() }
                else scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 500f)) }
                return available
            }
        }
    }
    Box(modifier.fillMaxSize().nestedScroll(connection)) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = pull.value }) { content() }
        val spin = if (byPull && !AdtTheme.reduceMotion) rememberInfiniteTransition(label = "pull")
            .animateFloat(0f, 360f, infiniteRepeatable(tween(850, easing = LinearEasing)), label = "pullSpin") else null
        Canvas(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp).size(26.dp)
                .graphicsLayer {
                    alpha = (pull.value / (limit * 0.55f)).coerceIn(0f, 1f)
                    val k = 0.6f + 0.4f * (pull.value / limit).coerceIn(0f, 1f)
                    scaleX = k; scaleY = k
                    rotationZ = spin?.value ?: (pull.value / limit * 180f)
                }
        ) {
            val f = if (byPull) 0.72f else (pull.value / limit).coerceIn(0f, 1f) * 0.85f
            val w = 3.dp.toPx()
            val arc = Size(size.width - w, size.height - w)
            drawArc(c.line, 0f, 360f, false, Offset(w / 2, w / 2), arc, style = Stroke(w))
            drawArc(c.accent, -90f, 360f * f, false, Offset(w / 2, w / 2), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
    }
}

private const val DRAG = 0.5f
