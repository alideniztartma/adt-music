package com.alideniz.adtmusic.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.alideniz.adtmusic.core.SheetMath
import com.alideniz.adtmusic.ui.components.Cover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tam ekran oynatıcının açılma durumu. [fraction] 0: mini oynatıcı, 1: tam ekran. Parmakla sürüklenirken
 * değer parmağı birebir izler; bırakınca hıza göre açılır ya da kapanır.
 *
 * Kapak da bu değere bağlıdır: mini oynatıcıdaki yerinden büyük oynatıcıdaki yerine akar ([mini] → [full]).
 */
@Stable
class PlayerSheetState(startOpen: Boolean = false) {
    val fraction = Animatable(if (startOpen) 1f else 0f)

    /** Oynatıcının açılırken çıktığı yer (mini oynatıcının üst kenarı, piksel); ekran ölçülünce belirlenir. */
    var travel by mutableFloatStateOf(1f)

    internal var root: LayoutCoordinates? = null
    internal var content: LayoutCoordinates? = null
    var mini by mutableStateOf<Rect?>(null)
        private set
    var full by mutableStateOf<Rect?>(null)
        internal set
    internal var miniCorner by mutableStateOf(0.dp)
    internal var fullCorner by mutableStateOf(0.dp)

    /** Kapak akışı bu oynatıcıda/ayarda kullanılabilir mi (ör. "Solma" açılışında kapalı). */
    var morphAllowed by mutableStateOf(true)

    /** Kapak iki oynatıcının arasında mı: bu sırada iki yerdeki kapak gizlenir, uçan kapak çizilir. */
    val morphing: Boolean by derivedStateOf {
        morphAllowed && mini != null && full != null && fraction.value > 0.001f && fraction.value < 0.999f
    }

    internal var velocity = 0f

    fun placeMini(c: LayoutCoordinates, corner: Dp) {
        val r = root ?: return
        // Oynatıcı açıkken alt bölüm kaymış durur: yer yalnızca kapalıyken ölçülür
        if (fraction.value > 0.001f || !c.isAttached || !r.isAttached) return
        mini = r.localBoundingBoxOf(c, clipBounds = false); miniCorner = corner
    }

    fun placeFull(c: LayoutCoordinates, corner: Dp) {
        val r = content ?: return
        if (!c.isAttached || !r.isAttached) return
        full = r.localBoundingBoxOf(c, clipBounds = false); fullCorner = corner
    }

    suspend fun drag(dy: Float) {
        fraction.snapTo((fraction.value - dy / travel.coerceAtLeast(1f)).coerceIn(0f, 1f))
    }
}

/** Mini oynatıcıdaki kapağın yeri: açılırken kapak buradan yola çıkar. */
@Composable
fun Modifier.miniCoverSpot(corner: Dp): Modifier {
    val p = LocalAppUi.current.player
    return this.onGloballyPositioned { p.placeMini(it, corner) }.graphicsLayer { alpha = if (p.morphing) 0f else 1f }
}

/** Büyük oynatıcıdaki kapağın yeri. Kapağı olmayan oynatıcılar bunu kullanmaz; o zaman yalnızca sayfa kayar. */
@Composable
fun Modifier.fullCoverSpot(corner: Dp): Modifier {
    val p = LocalAppUi.current.player
    DisposableEffect(p) { onDispose { p.full = null } }
    return this.onGloballyPositioned { p.placeFull(it, corner) }.graphicsLayer { alpha = if (p.morphing) 0f else 1f }
}

/** Oynatıcıyı parmakla açıp kapatma. [enabled] değilken dokunmalar olduğu gibi geçer. */
fun Modifier.playerDrag(ui: AppUi, scope: CoroutineScope): Modifier = composed {
    val state = ui.player
    pointerInput(ui) {
        val tracker = VelocityTracker()
        var sum = 0f
        detectVerticalDragGestures(
            onDragStart = { tracker.resetTracking(); sum = 0f },
            onDragEnd = { scope.launch { settlePlayer(ui, tracker.calculateVelocity().y) } },
            onDragCancel = { scope.launch { settlePlayer(ui, 0f) } },
            onVerticalDrag = { change, dy ->
                change.consume()
                sum += dy
                tracker.addPosition(change.uptimeMillis, Offset(0f, sum))
                scope.launch { state.drag(dy) }
            },
        )
    }
}

/** Parmak kalkınca: hıza ve geldiği yere göre aç ya da kapat. */
suspend fun settlePlayer(ui: AppUi, velocityY: Float) {
    val s = ui.player
    val v = -velocityY / s.travel.coerceAtLeast(1f)
    val open = SheetMath.settlesOpen(s.fraction.value, v, ui.playerExpanded)
    s.velocity = v
    if (ui.playerExpanded != open) ui.playerExpanded = open // animasyonu PlayerSheet başlatır
    else s.fraction.animateTo(if (open) 1f else 0f, spring(dampingRatio = 1f, stiffness = 420f), v)
}

/**
 * Tam ekran oynatıcının kabı. [kind]: "slide" (parmağı izler, kapak akar), "fade", "zoom" ya da "pop".
 * [content] yalnızca oynatıcı görünürken kurulur.
 */
@Composable
fun BoxScope.PlayerSheet(
    ui: AppUi,
    hasSong: Boolean,
    coverUrl: String?,
    kind: String,
    speed: Float,
    reduce: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val s = ui.player
    val scope = rememberCoroutineScope()
    val target = ui.playerExpanded && hasSong
    val morph = kind == "slide" && !reduce && !ui.lyricsMode
    androidx.compose.runtime.SideEffect { s.morphAllowed = morph }
    val spec by rememberUpdatedState(playerSpec(kind, speed, reduce))
    LaunchedEffect(target) {
        val v = s.velocity; s.velocity = 0f
        s.fraction.animateTo(if (target) 1f else 0f, spec, v)
    }
    LaunchedEffect(hasSong) { if (!hasSong) ui.playerExpanded = false }

    // Geri hareketi (Android 14+): sayfa parmakla birlikte hafifçe iner, bırakınca kapanır
    PredictiveBackHandler(enabled = ui.playerExpanded) { events ->
        try {
            events.collect { e -> s.fraction.snapTo(1f - 0.10f * e.progress) }
            ui.playerExpanded = false
        } catch (e: CancellationException) {
            scope.launch { s.fraction.animateTo(1f, spring(dampingRatio = 1f, stiffness = 500f)) }
            throw e
        }
    }

    val shown by remember(s) { derivedStateOf { s.fraction.value > 0.0005f } }
    if (!shown && !target) return

    // Arkadaki sayfa oynatıcı yükseldikçe kararır
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f * s.fraction.value.coerceIn(0f, 1f) }.background(Color.Black))
    Box(
        Modifier
            .fillMaxSize()
            .playerDrag(ui, scope)
            .graphicsLayer {
                val f = s.fraction.value
                when (kind) {
                    "fade" -> alpha = f.coerceIn(0f, 1f)
                    "zoom" -> { alpha = f.coerceIn(0f, 1f); val k = 0.86f + 0.14f * f; scaleX = k; scaleY = k }
                    "pop" -> { alpha = (f * 2f).coerceIn(0f, 1f); val k = 0.6f + 0.4f * f; scaleX = k; scaleY = k }
                    else -> {
                        translationY = (1f - f).coerceAtLeast(0f) * s.travel
                        alpha = (f / 0.16f).coerceIn(0f, 1f)
                        if (f < 0.999f) {
                            val r = 30.dp.toPx() * (1f - f).coerceIn(0f, 1f).let { it * (2f - it) }
                            shape = RoundedCornerShape(topStart = r, topEnd = r)
                            clip = true
                        }
                    }
                }
            }
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { s.content = it }, content = content)
    }
    CoverFlight(s, coverUrl)
}

private fun playerSpec(kind: String, speed: Float, reduce: Boolean): AnimationSpec<Float> = when {
    reduce -> tween(150)
    kind == "fade" -> tween((300 / speed.coerceIn(0.25f, 3f)).toInt())
    kind == "pop" -> spring(dampingRatio = 0.7f, stiffness = 380f * speed)
    else -> spring(dampingRatio = 0.94f, stiffness = 340f * speed)
}

/** Mini oynatıcı ile büyük oynatıcı arasında uçan kapak. */
@Composable
private fun CoverFlight(s: PlayerSheetState, url: String?) {
    if (!s.morphing) return
    val to = s.full ?: return
    val from = s.mini ?: return
    val density = LocalDensity.current
    val w = with(density) { to.width.toDp() }
    val h = with(density) { to.height.toDp() }
    Box(
        Modifier
            .size(w, h)
            .graphicsLayer {
                val f = s.fraction.value.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, 0f)
                val k = lerp(from.width / to.width.coerceAtLeast(1f), 1f, f)
                scaleX = k; scaleY = k
                translationX = lerp(from.left, to.left, f)
                translationY = lerp(from.top, to.top, f)
                val r = lerp(s.miniCorner.toPx(), s.fullCorner.toPx(), f) / k
                shape = RoundedCornerShape(r); clip = true
            }
    ) {
        Cover(url, Modifier.fillMaxSize(), shape = RectangleShape)
    }
}
