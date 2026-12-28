package com.alideniz.adtmusic.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.alideniz.adtmusic.ui.theme.LocalReduceMotion
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.WrappedData
import com.alideniz.adtmusic.data.WrappedPeriod
import com.alideniz.adtmusic.data.computeWrapped
import com.alideniz.adtmusic.data.formatDay
import com.alideniz.adtmusic.data.formatDayLong
import com.alideniz.adtmusic.data.wrappedSince
import com.alideniz.adtmusic.data.wrappedUntil
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ============================================================================
//  ADT Wrapped — Spotify tarzı, otomatik ilerleyen animasyonlu hikâye.
//  Dokun: ileri/geri · Basılı tut: duraklat · Kaydır: sayfa değiştir
// ============================================================================

private val Ink = Color(0xFF111111)
private val Cream = Color(0xFFF4F2EE)

/** Hikâye saatinin hızı: 1 = eski hız. Bütün sayfa animasyonları ve süreleri buna göre ölçeklenir. */
private const val WRAPPED_SPEED = 1.3f
private const val FAST_FORWARD_NANOS = 210_000_000L

// The legacy story clock is retained. A tap advances that very same clock
// smoothly instead of assigning the final animation time in a single frame.
internal fun acceleratedWrappedElapsed(from: Float, target: Float, fraction: Float): Float =
    from + (target - from) * FastOutSlowInEasing.transform(fraction.coerceIn(0f, 1f))

internal val WrappedRevealSecondsKey = SemanticsPropertyKey<Float>("WrappedRevealSeconds")
internal val WrappedPageIndexKey = SemanticsPropertyKey<Int>("WrappedPageIndex")
internal val WrappedFastForwardKey = SemanticsPropertyKey<Boolean>("WrappedFastForward")
internal val WrappedHoldingKey = SemanticsPropertyKey<Boolean>("WrappedHolding")
private const val PAGE_TRANSITION_MS = 280

internal enum class WrappedGesture { PREVIOUS, REVEAL, NEXT }
internal fun wrappedGesture(xFraction: Float): WrappedGesture = when {
    xFraction < .30f -> WrappedGesture.PREVIOUS
    xFraction > .70f -> WrappedGesture.NEXT
    else -> WrappedGesture.REVEAL
}

/** [seconds]: sayfanın ekranda kalma süresi · [anim]: giriş animasyonlarının bittiği an. */
private enum class Slide(val seconds: Float, val anim: Float) {
    INTRO(5f, 3.0f), MINUTES(7.5f, 5.2f), CALENDAR(7.5f, 4.2f), QUIZ(Float.MAX_VALUE, 2.6f),
    TOP_ARTIST(7f, 3.5f), TOP_ARTISTS(7f, 2.6f), TOP_SONG(8f, 3.8f), TOP_SONGS(7f, 2.4f),
    OBSESSION(6.5f, 3.7f), DISCOVERY(7f, 3.2f), FIRST_EVER(6.5f, 3.3f), CLOCK(8f, 4.0f),
    JOURNEY(7.5f, 3.6f), HABITS(7.5f, 2.8f), PERSONALITY(10f, 4.2f), SUMMARY(Float.MAX_VALUE, 2.0f),
    ARTIST_SHIFT(7.5f, 3.0f), COMEBACK(7.5f, 3.4f), DISCOVERY_REPEAT(7f, 3.2f),
}

private fun slidesFor(w: WrappedData): List<Slide> = buildList {
    add(Slide.INTRO); add(Slide.MINUTES); add(Slide.CALENDAR)
    if (w.quizOptions.size == 3) add(Slide.QUIZ)
    if (w.topArtists.isNotEmpty()) add(Slide.TOP_ARTIST)
    if (w.topArtists.size >= 2) add(Slide.TOP_ARTISTS)
    if (w.artistShift != null) add(Slide.ARTIST_SHIFT)
    add(Slide.TOP_SONG)
    if (w.topSongs.size >= 2) add(Slide.TOP_SONGS)
    if (w.obsession != null) add(Slide.OBSESSION)
    if (w.comeback != null) add(Slide.COMEBACK)
    if (w.period == WrappedPeriod.ALL) {
        if (w.firstEver != null) add(Slide.FIRST_EVER)
    } else if (w.newArtists > 0 || w.newSongs > 0) add(Slide.DISCOVERY)
    if (w.discoveryRepeat != null) add(Slide.DISCOVERY_REPEAT)
    add(Slide.CLOCK)
    if (w.timeline.count { it.plays > 0 } >= 2) add(Slide.JOURNEY)
    add(Slide.HABITS); add(Slide.PERSONALITY); add(Slide.SUMMARY)
}

private data class Pal(val bg: Color, val a: Color, val b: Color, val fg: Color)

@Composable
private fun palettes(): List<Pal> {
    val c = AdtTheme.colors
    return listOf(
        Pal(Ink, c.accent, Color(0xFF7C3AED), Cream),
        Pal(c.accent, Color(0xFFFFC21A), Color(0xFFFF3D7F), c.onAccent),
        Pal(Color(0xFF1B1F5E), Color(0xFF00D1A0), c.accent, Cream),
        Pal(Cream, c.accent, Color(0xFF2D5BFF), Ink),
        Pal(Color(0xFFC6F432), Color(0xFF2D5BFF), Color(0xFFFF3D7F), Ink),
        Pal(Color(0xFFFF3D7F), Color(0xFFFFC21A), Color(0xFF7C3AED), Ink),
        Pal(Color(0xFF0E3B2E), Color(0xFFC6F432), Color(0xFF00D1A0), Cream),
    )
}

/** Adding stories must never change the old cards' colours or decoration parity. */
private val SURPRISE_SLIDES = setOf(Slide.ARTIST_SHIFT, Slide.COMEBACK, Slide.DISCOVERY_REPEAT)
private fun originalVisualIndex(slides: List<Slide>, index: Int): Int =
    if (slides[index] in SURPRISE_SLIDES) 20 + slides[index].ordinal
    else slides.take(index).count { it !in SURPRISE_SLIDES }

private fun paletteFor(slides: List<Slide>, index: Int, original: List<Pal>): Pal = when (slides[index]) {
    Slide.ARTIST_SHIFT -> Pal(Color(0xFF241B56), Color(0xFFE879F9), Color(0xFF2D5BFF), Cream)
    Slide.COMEBACK -> Pal(Color(0xFF173F4A), Color(0xFF1B8E80), Color(0xFF2857C7), Cream)
    Slide.DISCOVERY_REPEAT -> Pal(Color(0xFF643B21), Color(0xFFD27336), Color(0xFFDB638C), Cream)
    else -> original[originalVisualIndex(slides, index) % original.size]
}

// ---------------------------------------------------------------- animasyon yardımcıları

private val Back = Easing { x ->
    val c1 = 1.70158f
    val c3 = c1 + 1f
    1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
}

/** [start] saniyesinde başlayıp [dur] saniyede 0'dan 1'e giden ilerleme. */
private fun Float.at(start: Float, dur: Float = 0.7f, easing: Easing = FastOutSlowInEasing): Float =
    easing.transform(((this - start) / dur).coerceIn(0f, 1f))

private fun Modifier.enter(
    t: Float,
    start: Float,
    dy: Dp = 28.dp,
    dx: Dp = 0.dp,
    dur: Float = 0.7f,
    from: Float = 1f,
): Modifier = graphicsLayer {
    val p = t.at(start, dur)
    val pb = t.at(start, dur, Back)
    alpha = p
    translationY = (1f - p) * dy.toPx()
    translationX = (1f - p) * dx.toPx()
    val s = from + (1f - from) * pb
    scaleX = s
    scaleY = s
}

private fun fmt(n: Long): String = "%,d".format(n).replace(',', '.')
private fun fmt(n: Int): String = fmt(n.toLong())
private fun countUp(v: Long, t: Float, start: Float, dur: Float = 1.6f): Long = (v * t.at(start, dur)).toLong()

/** Ocakta gösterilen, biten yılın özeti mi? */
private fun WrappedData.isLastYear() = period == WrappedPeriod.YEAR && title != "${java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}"

private fun phrase(w: WrappedData) = if (w.isLastYear()) "Geçen yıl" else when (w.period) {
    WrappedPeriod.MONTH -> "Bu ay"
    WrappedPeriod.YEAR -> "Bu yıl"
    WrappedPeriod.ALL -> "Bugüne kadar"
}

private fun hm(minutes: Long): String = when {
    minutes < 60 -> "$minutes dk"
    minutes % 60 == 0L -> "${minutes / 60} sa"
    else -> "${minutes / 60} sa ${minutes % 60} dk"
}

// ================================================================ ekran

@Composable
fun WrappedScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    var period by remember { mutableStateOf(WrappedPeriod.YEAR) }
    val data by produceState<Load<WrappedData?>>(Load.Loading, period) {
        value = Load.Loading
        value = try {
            withContext(Dispatchers.Default) {
                val until = wrappedUntil(period)
                val since = wrappedSince(period, until)
                val liked = app.dao.allSongsOnce().count { (it.likedAt ?: -1L) in since..until }
                val moments = app.dao.momentsOnce().count { it.moment.createdAt in since..until }
                val rows = app.dao.historySince(0)
                // Yalnızca seçili dönem: ocakta geçen yılın başlığı altında yeni yıl verisi gösterme.
                Load.Ok(computeWrapped(rows, period, liked, moments, until))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: Exception) {
            Load.Err(com.alideniz.adtmusic.util.friendlyError(err))
        }
    }
    // Seçilen yıl gerçekten görüntülenmişse kartı gösterilmiş say.
    val shownYear = (data as? Load.Ok<WrappedData?>)?.data?.period == WrappedPeriod.YEAR
    var viewedYear by remember { mutableStateOf(false) }
    LaunchedEffect(shownYear) { if (shownYear) viewedYear = true }
    val shownYearNow by androidx.compose.runtime.rememberUpdatedState(viewedYear)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { if (shownYearNow) app.settings.seenWrapped.set(wrappedYear()) }
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        when (val d = data) {
            Load.Loading -> Box(Modifier.fillMaxSize().background(c.paper), contentAlignment = Alignment.Center) { LoadingBlock() }
            is Load.Err -> Box(Modifier.fillMaxSize().background(c.paper)) { MessageBlock("Hazırlanamadı", d.message) }
            is Load.Ok -> {
                val w = d.data
                if (w == null) {
                    Column(Modifier.fillMaxSize().background(c.paper).statusBarsPadding(), verticalArrangement = Arrangement.Center) {
                        MessageBlock(
                            "Henüz yeterli veri yok",
                            "${period.label} için dinleme kaydı yok. Biraz müzik dinle, Wrapped'in burada oluşsun.",
                            icon = AdtIcons.Wrapped,
                        )
                    }
                } else key(w) {
                    // Açılış: kart gibi büyüyerek ve yuvarlak köşeleri açılarak gelir (çat diye değil)
                    val intro = remember { androidx.compose.animation.core.Animatable(0f) }
                    val reduceIntro = LocalReduceMotion.current || !android.animation.ValueAnimator.areAnimatorsEnabled()
                    LaunchedEffect(reduceIntro) {
                        if (reduceIntro) intro.snapTo(1f)
                        else intro.animateTo(1f, tween(560, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                    }
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val p = intro.value
                            alpha = (p * 1.6f).coerceAtMost(1f)
                            scaleX = 0.84f + 0.16f * p
                            scaleY = 0.84f + 0.16f * p
                            translationY = (1f - p) * 90f
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(((1f - p) * 36f).dp)
                            clip = p < 1f
                        }
                    ) { StoryPlayer(w) }
                }
            }
        }
        // ---- kapat ve dönem seçimi
        Column(Modifier.statusBarsPadding().padding(top = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
                    IconBtn(AdtIcons.Close, "Kapat", { ui.back() }, tint = Color.White, size = 40.dp, iconSize = 20.dp)
                }
                Spacer(Modifier.width(10.dp))
                WrappedPeriod.entries.forEach { p ->
                    val selected = p == period
                    // Ocakta "yıl" biten yıldır: adıyla söyle
                    val label = remember(p) { if (wrappedUntil(p) < System.currentTimeMillis() - 1000) "Geçen yıl" else p.label }
                    Box(
                        Modifier
                            .padding(end = 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.Black.copy(alpha = 0.35f))
                            .press(label = label) { period = p }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Txt(label, AdtTheme.type.caption, color = if (selected) Ink else Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StoryPlayer(w: WrappedData) {
    val context = LocalContext.current
    val app = context.container
    val scope = rememberCoroutineScope()
    val slides = remember(w) { slidesFor(w) }
    val pals = palettes()
    val pager = rememberPagerState { slides.size }
    val layers = remember { mutableStateMapOf<Int, GraphicsLayer>() }
    val pageCoordinates = remember { mutableMapOf<Int, LayoutCoordinates>() }
    val privateCoordinates = remember { mutableMapOf<Int, LayoutCoordinates>() }
    val privacyPad = with(LocalDensity.current) { 32.dp.toPx() }
    val loved by app.listen.loved.collectAsState()
    val account by app.account.user.collectAsState()
    val soulmateNames by produceState<List<String>>(emptyList(), loved, account?.uid) {
        // Names are resolved only for explicitly selected friends and never from listening inference.
        val selected = loved.sorted().take(3)
        value = selected.mapNotNull { app.listen.lovedName(it) }
        if (account != null) {
            for (uid in selected) if (app.listen.lovedName(uid) == null) {
                val profile = try { withTimeoutOrNull(1_500) { app.social.profile(uid) } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { null }
                profile?.display?.let { name -> app.listen.rememberLovedName(uid, name) }
            }
            value = selected.mapNotNull { app.listen.lovedName(it) }
        }
    }
    val reduceMotion = LocalReduceMotion.current || !android.animation.ValueAnimator.areAnimatorsEnabled()
    // No frame from the previous story may be rendered using the new story's content/time.
    // settledPage only changes when the swipe/transition actually finishes.
    val current = pager.settledPage
    val moving = pager.isScrollInProgress
    var elapsed by remember(current) { mutableFloatStateOf(if (reduceMotion) slides[current].anim else 0f) }
    var acceleratedTarget by remember(current) { mutableStateOf<Float?>(null) }
    var advanceAfterReveal by remember(current) { mutableStateOf(false) }
    var navigating by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var quizAnswer by remember { mutableStateOf<String?>(null) }
    var quizAt by remember { mutableFloatStateOf(0f) }
    var sound by remember { mutableStateOf(false) }
    var listMade by remember(w) { mutableStateOf(false) }
    val soundNow by rememberUpdatedState(sound)
    DisposableEffect(Unit) { onDispose { if (soundNow) app.player.pause() } }
    val lifecycleOwner = LocalView.current.findViewTreeLifecycleOwner()
    var visible by remember(lifecycleOwner) { mutableStateOf(lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) != false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ -> visible = lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) != false }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    fun navigate(target: Int) {
        val next = target.coerceIn(0, slides.lastIndex)
        if (navigating || pager.isScrollInProgress || next == current) return
        acceleratedTarget = null
        advanceAfterReveal = false
        navigating = true
        scope.launch {
            try {
                if (reduceMotion) pager.scrollToPage(next)
                else pager.animateScrollToPage(next, animationSpec = tween(PAGE_TRANSITION_MS, easing = FastOutSlowInEasing))
            } finally { navigating = false }
        }
    }

    fun go(gesture: WrappedGesture) {
        if (navigating || pager.isScrollInProgress) return
        if (gesture == WrappedGesture.PREVIOUS) {
            if (current > 0) navigate(current - 1) else {
                acceleratedTarget = null; advanceAfterReveal = false
                elapsed = if (reduceMotion) slides[current].anim else 0f
            }
            return
        }
        // The middle tap finishes the remaining animation; the right tap means next story.
        // On right, animate the current reveal first, then advance automatically in one gesture.
        if (acceleratedTarget != null) return
        val slide = slides[current]
        val end = if (slide == Slide.QUIZ && quizAnswer != null) quizAt + 1f else slide.anim
        val next = current < slides.lastIndex
        if (elapsed < end) {
            if (reduceMotion) {
                elapsed = end
                if (gesture == WrappedGesture.NEXT && next) navigate(current + 1)
            } else {
                advanceAfterReveal = gesture == WrappedGesture.NEXT && next
                acceleratedTarget = end
            }
        } else if (gesture == WrappedGesture.NEXT && next) navigate(current + 1)
    }
    val handleGesture by rememberUpdatedState<(WrappedGesture) -> Unit>({ go(it) })
    val handleHold by rememberUpdatedState<(Boolean) -> Unit>({ holding = it })

    // Saat ve pil simgeleri sayfanın rengine uysun: siyah sayfada siyah yazı kalmasın
    val view = androidx.compose.ui.platform.LocalView.current
    val bars = remember(view) {
        (view.context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
    }
    androidx.compose.runtime.DisposableEffect(bars) {
        val before = bars?.isAppearanceLightStatusBars
        onDispose { if (before != null) bars.isAppearanceLightStatusBars = before }
    }
    val darkText = paletteFor(slides, current, pals).fg.luminance() < 0.5f
    LaunchedEffect(bars, darkText) { bars?.isAppearanceLightStatusBars = darkText }
    // ---- hikâye saati: sayfa animasyonlarını da bu saat sürer, duraklatınca her şey donar
    LaunchedEffect(current, holding, moving, quizAnswer, acceleratedTarget, reduceMotion, visible) {
        if (holding || moving || !visible) return@LaunchedEffect
        val target = acceleratedTarget
        if (target != null) {
            val from = elapsed
            if (reduceMotion) elapsed = target
            else {
                val start = withFrameNanos { it }
                while (isActive) {
                    val frame = withFrameNanos { it }
                    val fraction = ((frame - start).toDouble() / FAST_FORWARD_NANOS).toFloat().coerceIn(0f, 1f)
                    elapsed = acceleratedWrappedElapsed(from, target, fraction)
                    if (fraction >= 1f) break
                }
            }
            val advance = advanceAfterReveal
            acceleratedTarget = null
            advanceAfterReveal = false
            if (advance) navigate(current + 1)
            return@LaunchedEffect
        }
        var last = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            elapsed += ((now - last) / 1_000_000_000f).coerceIn(0f, .25f) * WRAPPED_SPEED
            last = now
            val slide = slides[current]
            val limit = if (slide == Slide.QUIZ) (if (quizAnswer != null) quizAt + 3.5f else Float.MAX_VALUE) else slide.seconds
            if (elapsed >= limit && current < slides.lastIndex) {
                navigate(current + 1)
                break
            }
            if (current == slides.lastIndex && elapsed >= minOf(limit, slide.anim + 1f)) break
            if (slide == Slide.QUIZ && quizAnswer == null && elapsed >= slide.anim + 1f) break
        }
    }

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val layer = rememberGraphicsLayer()
            LaunchedEffect(layer) { layers[page] = layer }
            val t = when {
                page == current -> elapsed
                reduceMotion -> slides[page].anim
                page < current -> slides[page].anim + 1f
                else -> 0f
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (page == current) Modifier.testTag("wrapped-story-card").semantics {
                        this[WrappedRevealSecondsKey] = elapsed
                        this[WrappedPageIndexKey] = page
                        this[WrappedFastForwardKey] = acceleratedTarget != null
                        this[WrappedHoldingKey] = holding
                        customActions = listOf(
                            CustomAccessibilityAction("Önceki hikâye") { handleGesture(WrappedGesture.PREVIOUS); true },
                            CustomAccessibilityAction("Animasyonu hızlandır") { handleGesture(WrappedGesture.REVEAL); true },
                            CustomAccessibilityAction("Sonraki hikâye") { handleGesture(WrappedGesture.NEXT); true },
                        )
                    } else Modifier)
                    .onGloballyPositioned { pageCoordinates[page] = it }
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    .pointerInput(page) {
                        detectTapGestures(
                            onPress = {
                                handleHold(true)
                                try { tryAwaitRelease() } finally { handleHold(false) }
                            },
                            onTap = { o -> handleGesture(wrappedGesture(o.x / size.width.coerceAtLeast(1))) },
                        )
                    }
            ) {
                val slide = slides[page]
                SlideFrame(w, paletteFor(slides, page, pals), originalVisualIndex(slides, page), t) { fg, pal ->
                    when (slide) {
                        Slide.INTRO -> IntroSlide(w, t, fg)
                        Slide.MINUTES -> MinutesSlide(w, t, fg)
                        Slide.CALENDAR -> CalendarSlide(w, t, fg, pal)
                        Slide.QUIZ -> QuizSlide(w, t, fg, pal, quizAnswer, quizAt) { ans ->
                            if (quizAnswer == null) {
                                quizAnswer = ans
                                quizAt = elapsed
                            }
                        }
                        Slide.TOP_ARTIST -> TopArtistSlide(w, t, fg, pal)
                        Slide.TOP_ARTISTS -> TopArtistsSlide(w, t, fg, pal)
                        Slide.ARTIST_SHIFT -> ArtistShiftSlide(w, t, fg, pal)
                        Slide.TOP_SONG -> TopSongSlide(w, t, fg, pal)
                        Slide.TOP_SONGS -> TopSongsSlide(w, t, fg)
                        Slide.OBSESSION -> ObsessionSlide(w, t, fg)
                        Slide.COMEBACK -> ComebackSlide(w, t, fg, pal)
                        Slide.DISCOVERY -> DiscoverySlide(w, t, fg)
                        Slide.DISCOVERY_REPEAT -> DiscoveryRepeatSlide(w, t, fg, pal)
                        Slide.FIRST_EVER -> FirstEverSlide(w, t, fg)
                        Slide.CLOCK -> ClockSlide(w, t, fg, pal)
                        Slide.JOURNEY -> JourneySlide(w, t, fg, pal)
                        Slide.HABITS -> HabitsSlide(w, t, fg, pal)
                        Slide.PERSONALITY -> PersonalitySlide(w, t, fg, pal)
                        Slide.SUMMARY -> SummarySlide(w, t, fg, loved.size, soulmateNames) { privateCoordinates[page] = it }
                    }
                }
                if (slide == Slide.TOP_SONG && !reduceMotion) Confetti(t, 1.3f, pal = paletteFor(slides, page, pals))
            }
        }

        // ---- üstte hikâye çubukları
        Row(
            Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            slides.forEachIndexed { i, s ->
                val fill = when {
                    i < current -> 1f
                    i > current -> 0f
                    s == Slide.QUIZ -> if (quizAnswer != null) ((elapsed - quizAt) / 3.5f).coerceIn(0f, 1f) else 0f
                    s.seconds == Float.MAX_VALUE -> 1f
                    else -> (elapsed / s.seconds).coerceIn(0f, 1f)
                }
                Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(Color.White))
                }
            }
        }

        // ---- sağ üstte müzik düğmesi
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 18.dp, end = 12.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.35f))
        ) {
            IconBtn(
                if (sound) AdtIcons.Volume else AdtIcons.VolumeLow,
                if (sound) "Müziği durdur" else "Müzikle izle",
                {
                    sound = !sound
                    if (sound) {
                        app.player.play(w.topSongs.map { it.song })
                        app.player.seekTo(40_000)
                    } else app.player.pause()
                },
                tint = Color.White, size = 40.dp, iconSize = 20.dp,
            )
        }

        // ---- altta düğmeler
        val onSummary = slides[current] == Slide.SUMMARY
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Pill("Paylaş", AdtIcons.Share, filled = true) {
                if (moving || navigating) return@Pill
                val layer = layers[current] ?: return@Pill
                val row = privateCoordinates[current]
                val page = pageCoordinates[current]
                // The name belongs to the private on-device finale, not to the default exported image.
                // If we cannot locate the row reliably, fail closed rather than risking a disclosure.
                val redact = onSummary && (loved.isNotEmpty() || row?.isAttached == true)
                val region = if (redact && row?.isAttached == true && page?.isAttached == true)
                    runCatching { page.localBoundingBoxOf(row, clipBounds = false) }.getOrNull() else null
                if (redact && region == null) { app.toast("Özet hazırlanıyor, tekrar dene"); return@Pill }
                val palette = paletteFor(slides, current, pals)
                scope.launch {
                    try {
                        val raw = layer.toImageBitmap().asAndroidBitmap()
                        val output = if (redact) redactWrappedShare(raw, requireNotNull(region), palette.bg.toArgb(), palette.fg.toArgb(), privacyPad)
                            ?: throw IllegalStateException("Paylaşım alanı doğrulanamadı") else raw
                        shareBitmap(context, output)
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { app.toast("Görsel oluşturulamadı") }
                }
            }
            if (onSummary) {
                Pill(if (listMade) "Liste hazır" else "Liste yap", AdtIcons.PlaylistAdd) {
                    if (listMade) { app.toast("Bu liste zaten kütüphanende"); return@Pill }
                    listMade = true
                    scope.launch {
                        if (app.dao.playlistsOnce().any { it.name == "ADT Wrapped ${w.title}" }) {
                            app.toast("Bu liste zaten kütüphanende"); return@launch
                        }
                        runCatching {
                            app.dao.createPlaylistWith(
                                "ADT Wrapped ${w.title}", w.playlistSongs, null,
                                "${w.title} döneminde en çok dinlediğin şarkılar",
                            )
                        }.onSuccess { app.toast("\"ADT Wrapped ${w.title}\" listesi oluşturuldu") }
                            .onFailure { listMade = false; app.toast("Liste oluşturulamadı") }
                    }
                }
                Pill("Baştan", AdtIcons.Refresh) {
                    quizAnswer = null
                    acceleratedTarget = null
                    advanceAfterReveal = false
                    navigate(0)
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (filled) Color.White else Color.Black.copy(alpha = 0.45f))
            .press(label = text, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdtIcon(icon, null, tint = if (filled) Ink else Color.White, size = 18.dp)
        Spacer(Modifier.width(7.dp))
        Txt(text, AdtTheme.type.bodyStrong, color = if (filled) Ink else Color.White, maxLines = 1)
    }
}

// ================================================================ çerçeve ve arka plan

@Composable
private fun SlideFrame(
    w: WrappedData,
    pal: Pal,
    seed: Int,
    t: Float,
    content: @Composable ColumnScope.(fg: Color, pal: Pal) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Backdrop(pal, seed, t)
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 26.dp, end = 26.dp, top = 84.dp, bottom = 84.dp),
        ) {
            Txt(
                "ADT WRAPPED · ${w.title.uppercase(java.util.Locale("tr"))}", AdtTheme.type.label,
                color = pal.fg.copy(alpha = 0.7f), modifier = Modifier.enter(t, 0f, dy = 10.dp),
            )
            Spacer(Modifier.height(14.dp))
            Column(Modifier.weight(1f).fillMaxWidth()) { content(pal.fg, pal) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(pal.fg), contentAlignment = Alignment.Center) {
                    AdtIcon(AdtIcons.Note, null, tint = pal.bg, size = 12.dp)
                }
                Spacer(Modifier.width(8.dp))
                Txt("ADT MUSIC", AdtTheme.type.label, color = pal.fg)
            }
        }
    }
}

/** Yavaşça dolaşan renk lekeleri ve dönen bir süs. */
@Composable
private fun Backdrop(pal: Pal, seed: Int, t: Float) {
    // Foreground, background and progress use the same clock, so holding pauses everything.
    val reduced = LocalReduceMotion.current || !android.animation.ValueAnimator.areAnimatorsEnabled()
    val k = if (reduced) 0f else (t / 20f) % 1f
    val grow = t.at(0f, 1.4f)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(pal.bg)
        val ang = k * 2f * PI.toFloat()
        val s = seed.toFloat()
        val w = size.width
        val h = size.height
        fun blob(cx: Float, cy: Float, r: Float, color: Color) {
            if (r <= 1f) return
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = color.alpha * 0.85f), color.copy(alpha = 0f)), center = Offset(cx, cy), radius = r),
                radius = r, center = Offset(cx, cy),
            )
        }
        blob(w * (0.15f + 0.18f * sin(ang + s)), h * (0.22f + 0.1f * cos(ang * 2f + s)), w * 0.8f * (0.6f + 0.4f * grow), pal.a)
        blob(w * (0.9f + 0.12f * cos(ang + s * 2f)), h * (0.78f + 0.1f * sin(ang + s)), w * 0.85f * (0.6f + 0.4f * grow), pal.b)
        blob(w * (0.5f + 0.3f * sin(ang * 1.5f + s * 3f)), h * (0.5f + 0.22f * cos(ang + s)), w * 0.5f * grow, pal.a.copy(alpha = 0.55f))
        // süs: köşede dönen yıldız ya da halkalar
        val deco = pal.fg.copy(alpha = 0.16f * grow)
        if (seed % 2 == 0) {
            rotate(k * 360f, pivot = Offset(w * 0.88f, h * 0.16f)) { drawStar(Offset(w * 0.88f, h * 0.16f), w * 0.2f, deco) }
        } else {
            val cx = w * 0.08f
            val cy = h * 0.9f
            repeat(4) { i ->
                val r = (w * 0.1f) * (1 + i) * (0.9f + 0.1f * sin(ang * 2f + i))
                drawCircle(deco, r, Offset(cx, cy), style = Stroke(2.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.drawStar(center: Offset, r: Float, color: Color) {
    val p = Path()
    val points = 12
    for (i in 0 until points * 2) {
        val rr = if (i % 2 == 0) r else r * 0.55f
        val a = (i * PI / points - PI / 2).toFloat()
        val x = center.x + rr * cos(a)
        val y = center.y + rr * sin(a)
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color, style = Stroke(2.dp.toPx()))
}

/** Konfeti patlaması: [start] saniyesinde ekranın ortasından fırlar. */
@Composable
private fun Confetti(t: Float, start: Float, pal: Pal) {
    val dt = t - start
    if (dt <= 0f || dt > 4.5f) return
    val parts = remember {
        val r = java.util.Random(7)
        List(70) {
            floatArrayOf(
                (r.nextFloat() - 0.5f) * 2.2f,        // vx
                -0.6f - r.nextFloat() * 1.3f,          // vy
                r.nextFloat() * 360f,                  // dönüş
                (r.nextFloat() - 0.5f) * 720f,         // dönüş hızı
                r.nextInt(3).toFloat(),                // renk
                0.6f + r.nextFloat() * 0.8f,           // boy
            )
        }
    }
    val colors = listOf(pal.a, pal.b, pal.fg)
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width
        val origin = Offset(size.width / 2f, size.height * 0.42f)
        val fade = (1f - ((dt - 3f) / 1.5f)).coerceIn(0f, 1f)
        parts.forEach { p ->
            val x = origin.x + p[0] * u * 0.55f * dt
            val y = origin.y + p[1] * u * 0.9f * dt + 0.5f * u * 0.9f * dt * dt
            val sz = 9.dp.toPx() * p[5]
            rotate(p[2] + p[3] * dt, pivot = Offset(x, y)) {
                drawRect(colors[p[4].toInt()].copy(alpha = fade), Offset(x - sz / 2, y - sz / 4), Size(sz, sz / 2))
            }
        }
    }
}

// ================================================================ sayfalar

private fun big(size: Int) = TextStyle(fontSize = size.sp, lineHeight = (size * 0.95f).sp)

@Composable
private fun heroStyle(size: Int): TextStyle = AdtTheme.type.hero.merge(big(size))

@Composable
private fun ColumnScope.IntroSlide(w: WrappedData, t: Float, fg: Color) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        val lines = if (w.title == "Tüm zamanlar" || w.title == "Bugüne kadar") listOf("Bugüne", "kadarki", "müziğin.") else listOf("Senin", w.title, "müziğin.")
        lines.forEachIndexed { i, line ->
            Txt(
                line, heroStyle(if (line.length > 9) 54 else 76), color = fg, maxLines = 2,
                modifier = Modifier.enter(t, 0.2f + i * 0.3f, dy = 0.dp, dx = (-60).dp, dur = 0.8f),
            )
        }
        Spacer(Modifier.height(24.dp))
        val q = when (w.period) {
            WrappedPeriod.MONTH -> "Bu ay kulaklarından neler geçti? Hazırsan başlayalım."
            WrappedPeriod.YEAR -> "${phrase(w)} kulaklarından neler geçti? Hazırsan başlayalım."
            WrappedPeriod.ALL -> "İlk günden bugüne kulaklarından neler geçti? Hazırsan başlayalım."
        }
        Txt(q, AdtTheme.type.title, color = fg.copy(alpha = 0.85f), modifier = Modifier.enter(t, 1.4f))
        Spacer(Modifier.height(18.dp))
        val pulse = 0.55f + 0.45f * sin(t * 4f).coerceAtLeast(0f)
        Txt(
            "Sağ: ilerle · Orta: hızlandır · Basılı tut: duraklat", AdtTheme.type.caption, color = fg,
            modifier = Modifier.enter(t, 2.2f).graphicsLayer { alpha *= pulse },
        )
    }
}

@Composable
private fun ColumnScope.MinutesSlide(w: WrappedData, t: Float, fg: Color) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Txt(if (w.unknownDurationPlays > 0) "${phrase(w)} ölçülen süre" else "${phrase(w)} tam olarak", AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 0.2f))
        val number = when {
            w.measuredMs == 0L && w.unknownDurationPlays > 0 -> "—"
            w.measuredMs > 0L && w.minutes == 0L -> "<1"
            else -> fmt(countUp(w.minutes, t, 0.6f, 2f))
        }
        Txt(
            number, heroStyle(if (fmt(w.minutes).length > 6) 76 else 100), color = fg, maxLines = 1,
            modifier = Modifier.enter(t, 0.5f, from = 0.6f),
        )
        Txt(if (w.unknownDurationPlays > 0) "dakika kaydedildi." else "dakika müzik dinledin.", AdtTheme.type.display, color = fg, modifier = Modifier.enter(t, 1.0f))
        Spacer(Modifier.height(26.dp))
        val eq = buildList {
            if (w.minutes >= 60) add("≈ ${fmt(w.minutes / 60)} saat")
            if (w.minutes >= 1440) add("≈ ${"%.1f".format(w.minutes / 1440f)} gün hiç durmadan")
            if (w.minutes >= 120) add("≈ ${fmt(w.minutes / 120)} film izleyecek kadar")
            if (w.minutes >= 270) add("≈ ${fmt(w.minutes / 270)} kez İstanbul–Ankara hızlı tren")
            if (w.unknownDurationPlays > 0) add("${fmt(w.unknownDurationPlays)} kaydın süresi bilinmiyor.")
            if (isEmpty()) add("Daha yeni başlıyoruz. Devamı gelsin!")
        }
        eq.forEachIndexed { i, s ->
            Box(
                Modifier
                    .padding(vertical = 4.dp)
                    .enter(t, 2.4f + i * 0.3f, dy = 0.dp, dx = 40.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, fg.copy(alpha = 0.6f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) { Txt(s, AdtTheme.type.bodyStrong, color = fg) }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().enter(t, 3.8f)) {
            listOf(w.plays to "çalma", w.distinctSongs to "şarkı", w.distinctArtists to "sanatçı").forEach { (v, label) ->
                Column(Modifier.weight(1f)) {
                    Txt(fmt(countUp(v.toLong(), t, 3.8f, 1.2f)), AdtTheme.type.display, color = fg)
                    Txt(label, AdtTheme.type.caption, color = fg.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.CalendarSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    Txt("Dinleme takvimin", AdtTheme.type.display, color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(18.dp))
    val weeks = ceil((w.calendarOffset + w.calendar.size) / 7f).toInt().coerceAtLeast(1)
    val max = (w.calendar.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val bigIndex = w.calendar.indices.maxByOrNull { w.calendar[it] } ?: -1
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Yıl tek sırada iğne ucu gibi kalıyordu: iki sıraya bölünce günler seçilir
        val bands = if (weeks > 20) 2 else 1
        val perBand = ceil(weeks / bands.toFloat()).toInt()
        val gap = if (bands > 1) 2.dp else 4.dp
        val cell = min(((maxWidth - gap * (perBand - 1)) / perBand).value, 36f).dp
        val bandGap = 14.dp
        Canvas(Modifier.width((cell + gap) * perBand).height((cell + gap) * 7 * bands + bandGap * (bands - 1))) {
            val c = cell.toPx()
            val g = gap.toPx()
            w.calendar.forEachIndexed { i, mins ->
                val pos = i + w.calendarOffset
                val col = pos / 7
                val row = pos % 7
                val p = t.at(0.4f + col * (1.4f / weeks), 0.35f, Back)
                if (p <= 0f) return@forEachIndexed
                val level = when {
                    mins <= 0L -> if (w.calendarActive[i]) 0.35f else 0.12f
                    mins < max / 4 -> 0.35f
                    mins < max / 2 -> 0.6f
                    mins < max * 3 / 4 -> 0.82f
                    else -> 1f
                }
                val color = if (i == bigIndex && mins > 0) pal.a else fg.copy(alpha = level)
                val sz = c * p.coerceAtMost(1.15f)
                val band = col / perBand
                val x = (col % perBand) * (c + g) + (c - sz) / 2
                val y = row * (c + g) + (c - sz) / 2 + band * ((c + g) * 7 + bandGap.toPx())
                drawRoundRect(color, Offset(x, y), Size(sz, sz), CornerRadius(c * 0.25f))
            }
        }
    }
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.enter(t, 2.1f)) {
        Txt(fmt(countUp(w.activeDays.toLong(), t, 2.1f, 1f)), heroStyle(64), color = fg)
        Txt(" / ${w.totalDays} gün", AdtTheme.type.headline, color = fg.copy(alpha = 0.75f), modifier = Modifier.padding(bottom = 8.dp))
    }
    Txt("müzikle geçti.", AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 2.3f))
    Spacer(Modifier.height(16.dp))
    Txt(
        if (w.longestStreak > 1) "En uzun serin: ${w.longestStreak} gün üst üste" else "Her gün biraz daha: seri yapmaya başla!",
        AdtTheme.type.bodyStrong, color = fg, modifier = Modifier.enter(t, 2.9f),
    )
    w.bigDay?.let { (day, mins) ->
        Spacer(Modifier.height(6.dp))
        Txt(
            "En yoğun günün: ${formatDay(day)} · ${hm(mins)}",
            AdtTheme.type.bodyStrong, color = fg, modifier = Modifier.enter(t, 3.4f),
        )
    }
}

@Composable
private fun ColumnScope.QuizSlide(
    w: WrappedData,
    t: Float,
    fg: Color,
    pal: Pal,
    answer: String?,
    answeredAt: Float,
    onAnswer: (String) -> Unit,
) {
    val correct = w.topArtists.first().name
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Txt("KÜÇÜK BİR TEST", AdtTheme.type.label, color = fg.copy(alpha = 0.7f), modifier = Modifier.enter(t, 0.1f))
        Spacer(Modifier.height(8.dp))
        Txt(
            "Sence ${phrase(w).lowercase()} en çok kimi dinledin?", AdtTheme.type.display.merge(big(38)),
            color = fg, modifier = Modifier.enter(t, 0.3f),
        )
        Spacer(Modifier.height(28.dp))
        w.quizOptions.forEachIndexed { i, opt ->
            val isCorrect = opt == correct
            val chosen = answer == opt
            val since = t - answeredAt
            val shake = if (answer != null && chosen && !isCorrect && since < 0.6f) sin(since * 50f) * 10f * (1f - since / 0.6f) else 0f
            val bg = when {
                answer == null -> Color.Transparent
                isCorrect -> fg
                chosen -> Color(0xFFE5484D)
                else -> Color.Transparent
            }
            val txt = when {
                answer != null && isCorrect -> pal.bg
                answer != null && chosen -> Color.White
                else -> fg
            }
            Row(
                Modifier
                    .padding(vertical = 6.dp)
                    .fillMaxWidth()
                    .enter(t, 0.9f + i * 0.2f, dy = 0.dp, dx = 50.dp)
                    .graphicsLayer {
                        translationX += shake.dp.toPx()
                        alpha *= if (answer != null && !isCorrect && !chosen) 0.45f else 1f
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .border(2.dp, fg, RoundedCornerShape(18.dp))
                    .press(enabled = answer == null, label = opt) { onAnswer(opt) }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(opt, AdtTheme.type.title, color = txt, modifier = Modifier.weight(1f), maxLines = 1)
                if (answer != null && (isCorrect || chosen)) {
                    AdtIcon(if (isCorrect) AdtIcons.Check else AdtIcons.Close, null, tint = txt, size = 22.dp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        if (answer != null) {
            val ok = answer == correct
            Txt(
                if (ok) "Bildin! Kendini iyi tanıyorsun." else "Bu sefer olmadı. Doğru cevap: $correct",
                AdtTheme.type.headline, color = fg, modifier = Modifier.enter(t, answeredAt + 0.2f, from = 0.7f),
            )
        } else {
            Txt("Bir seçeneğe dokun", AdtTheme.type.caption, color = fg.copy(alpha = 0.7f), modifier = Modifier.enter(t, 1.8f))
        }
    }
}

@Composable
private fun ColumnScope.TopArtistSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val top = w.topArtists.first()
    Txt("1 numaralı sanatçın", AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(250.dp)) {
            val ringT = (t - 0.9f).coerceAtLeast(0f)
            if (ringT > 0f) repeat(3) { i ->
                val ph = ((ringT * 0.45f + i / 3f) % 1f)
                drawCircle(
                    pal.a.copy(alpha = (1f - ph) * 0.8f), radius = size.minDimension * (0.36f + 0.16f * ph),
                    style = Stroke(3.dp.toPx()),
                )
            }
        }
        Cover(
            top.thumb, Modifier.size(180.dp).enter(t, 0.5f, dy = 0.dp, from = 0.2f, dur = 0.9f), shape = CircleShape,
        )
    }
    Spacer(Modifier.height(14.dp))
    Txt(
        top.name, heroStyle(if (top.name.length > 14) 40 else 54), color = fg, maxLines = 2,
        modifier = Modifier.enter(t, 1.4f, dy = 40.dp),
    )
    Spacer(Modifier.height(14.dp))
    Txt(
        "${fmt(top.minutes)} dakika · ${top.songs} farklı şarkı · ${top.plays} çalma",
        AdtTheme.type.bodyStrong, color = fg, modifier = Modifier.enter(t, 2.1f),
    )
    Spacer(Modifier.height(6.dp))
    Txt(
        "Her 100 çalmanın ${w.topArtistShare.coerceAtLeast(1)} tanesi onun.",
        AdtTheme.type.title, color = fg.copy(alpha = 0.85f), modifier = Modifier.enter(t, 2.7f),
    )
}

@Composable
private fun ColumnScope.TopArtistsSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    Txt("En çok dinlediğin\nsanatçılar", AdtTheme.type.display, color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(22.dp))
    val max = w.topArtists.first().plays.coerceAtLeast(1)
    w.topArtists.forEachIndexed { i, a ->
        Row(
            Modifier.padding(vertical = 8.dp).enter(t, 0.5f + i * 0.25f, dy = 0.dp, dx = 70.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("${i + 1}", AdtTheme.type.display, color = fg, modifier = Modifier.width(36.dp))
            Cover(a.thumb, Modifier.size(54.dp), shape = CircleShape)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(a.name, AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                val grow = t.at(0.9f + i * 0.25f, 0.9f)
                Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(fg.copy(alpha = 0.15f))) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth((a.plays.toFloat() / max) * grow).clip(CircleShape)
                            .background(if (i == 0) pal.a else fg)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Txt("${a.plays} çalma · ${fmt(a.minutes)} dk", AdtTheme.type.caption, color = fg.copy(alpha = 0.7f), maxLines = 1)
            }
        }
    }
}

@Composable
private fun ColumnScope.TopSongSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val top = w.topSongs.first()
    val head = when (w.period) {
        WrappedPeriod.MONTH -> "Bu ayın şarkısı"
        WrappedPeriod.YEAR -> if (w.isLastYear()) "${w.title} yılının şarkısı" else "Bu yılın şarkısı"
        WrappedPeriod.ALL -> "Senin şarkın"
    }
    Txt(head, AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth().height(230.dp)) {
        // plak, kapağın arkasından kayarak çıkar ve döner
        val slide = t.at(1.0f, 0.9f)
        Canvas(
            Modifier
                .size(220.dp)
                .offset(x = 10.dp + 80.dp * slide, y = 5.dp)
                .graphicsLayer { rotationZ = t * 90f; alpha = t.at(0.8f, 0.3f) }
        ) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF0B0B0B), r)
            repeat(7) { i -> drawCircle(Color.White.copy(alpha = 0.07f), r * (0.45f + i * 0.075f), style = Stroke(1.dp.toPx())) }
            drawCircle(pal.a, r * 0.3f)
            drawCircle(Color(0xFF0B0B0B), r * 0.04f)
            drawArc(Color.White.copy(alpha = 0.18f), -60f, 40f, false, style = Stroke(r * 0.4f), topLeft = Offset(r * 0.3f, r * 0.3f), size = Size(r * 1.4f, r * 1.4f))
        }
        Cover(top.song.thumbnail, Modifier.size(230.dp).enter(t, 0.3f, dy = 0.dp, from = 0.6f, dur = 0.8f))
    }
    Spacer(Modifier.height(20.dp))
    Txt(top.song.title, AdtTheme.type.display.merge(big(34)), color = fg, maxLines = 2, modifier = Modifier.enter(t, 1.5f))
    Txt(top.song.artist, AdtTheme.type.title, color = fg.copy(alpha = 0.75f), maxLines = 1, modifier = Modifier.enter(t, 1.7f))
    Spacer(Modifier.height(14.dp))
    Row(Modifier.enter(t, 2.3f), verticalAlignment = Alignment.Bottom) {
        Txt("${countUp(top.plays.toLong(), t, 2.3f, 1f)}", heroStyle(52), color = fg)
        Txt(" kez çaldın · ${hm(top.minutes)}", AdtTheme.type.title, color = fg, modifier = Modifier.padding(bottom = 6.dp))
    }
    Txt(
        "İlk kez ${formatDay(w.topSongFirstPlay)} günü çaldın. O günden beri ayrılmadınız.",
        AdtTheme.type.body, color = fg.copy(alpha = 0.8f), modifier = Modifier.enter(t, 3.0f),
    )
}

@Composable
private fun ColumnScope.TopSongsSlide(w: WrappedData, t: Float, fg: Color) {
    Txt("Zirvedeki\n${w.topSongs.size} şarkın", AdtTheme.type.display, color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(20.dp))
    w.topSongs.forEachIndexed { i, s ->
        Row(
            Modifier.padding(vertical = 8.dp).enter(t, 0.5f + i * 0.22f, dy = 0.dp, dx = 80.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("${i + 1}", heroStyle(36), color = fg, modifier = Modifier.width(44.dp))
            Cover(s.song.thumbnail, Modifier.size(58.dp).graphicsLayer { rotationZ = (1f - t.at(0.5f + i * 0.22f, 0.8f, Back)) * -12f })
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(s.song.title, AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
                Txt("${s.song.artist} · ${s.plays} kez", AdtTheme.type.caption, color = fg.copy(alpha = 0.7f), maxLines = 1)
            }
        }
    }
}

/** A record sleeve returning along an animated timeline — only shown for a real gap. */
@Composable
private fun ColumnScope.ComebackSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val fact = w.comeback ?: return
    Txt("GERİ DÖNÜŞ", AdtTheme.type.label, color = fg.copy(alpha = .8f), modifier = Modifier.enter(t, .1f))
    Spacer(Modifier.height(8.dp))
    Txt("Bir şarkı seni\nyeniden buldu.", heroStyle(42), color = fg, modifier = Modifier.enter(t, .3f))
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(t, .65f)) {
        Cover(fact.song.thumbnail, Modifier.size(88.dp).graphicsLayer { rotationZ = (1f - t.at(.65f, .8f, Back)) * -14f })
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(fact.song.title, AdtTheme.type.headline, color = fg, maxLines = 2)
            Txt(fact.song.artist, AdtTheme.type.caption, color = fg.copy(alpha = .8f), maxLines = 1)
        }
    }
    Spacer(Modifier.height(20.dp))
    Txt("${countUp(fact.gapDays.toLong(), t, 1f, 1.35f)} gün", heroStyle(64), color = fg,
        modifier = Modifier.enter(t, .9f, from = .6f))
    Txt("sonra tekrar dinledin.", AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 1.1f))
    Spacer(Modifier.height(24.dp))
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val y = size.height / 2f
        val x = 8.dp.toPx()
        drawLine(fg.copy(alpha = .28f), Offset(x, y), Offset(size.width - x, y), 3.dp.toPx(), StrokeCap.Round)
        val reveal = t.at(1.5f, 1.1f)
        drawLine(pal.a, Offset(x, y), Offset(x + (size.width - 2 * x) * reveal, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(fg, 5.dp.toPx(), Offset(x, y))
        drawCircle(fg, 7.dp.toPx() * t.at(2.4f, .5f, Back), Offset(size.width - x, y))
    }
    Row(Modifier.fillMaxWidth().enter(t, 1.9f), horizontalArrangement = Arrangement.SpaceBetween) {
        Column { Txt("Son dinleme", AdtTheme.type.caption, color = fg.copy(alpha = .75f)); Txt(formatDay(fact.previousPlayedAt), AdtTheme.type.bodyStrong, color = fg) }
        Column(horizontalAlignment = Alignment.End) { Txt("Dönüş", AdtTheme.type.caption, color = fg.copy(alpha = .75f)); Txt(formatDay(fact.returnedAt), AdtTheme.type.bodyStrong, color = fg) }
    }
}

/** Two periods, two clear leaders; we don't imply genre or taste changes that aren't recorded. */
@Composable
private fun ColumnScope.ArtistShiftSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val fact = w.artistShift ?: return
    Txt("KADRAJ DEĞİŞTİ", AdtTheme.type.label, color = fg.copy(alpha = .75f), modifier = Modifier.enter(t, .1f))
    Spacer(Modifier.height(8.dp))
    Txt("Favorin\ndeğişti.", heroStyle(52), color = fg, modifier = Modifier.enter(t, .25f))
    Spacer(Modifier.height(22.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).enter(t, .7f, dx = (-36).dp), horizontalAlignment = Alignment.Start) {
            Txt("ÖNCE", AdtTheme.type.label, color = fg.copy(alpha = .7f))
            Spacer(Modifier.height(8.dp))
            Cover(fact.early.thumb, Modifier.size(86.dp), shape = CircleShape)
            Spacer(Modifier.height(8.dp))
            Txt(fact.early.name, AdtTheme.type.title, color = fg, maxLines = 2)
            Txt("${fact.early.plays} çalma", AdtTheme.type.caption, color = fg.copy(alpha = .8f))
        }
        Canvas(Modifier.width(28.dp).height(28.dp)) {
            val mid = size.height / 2f
            val progress = t.at(1.0f, .8f)
            drawLine(fg, Offset(0f, mid), Offset(size.width * .8f * progress, mid), 2.5.dp.toPx(), StrokeCap.Round)
            if (progress > .9f) {
                drawLine(fg, Offset(size.width * .5f, mid - size.height * .2f), Offset(size.width * .8f, mid), 2.5.dp.toPx(), StrokeCap.Round)
                drawLine(fg, Offset(size.width * .8f, mid), Offset(size.width * .5f, mid + size.height * .2f), 2.5.dp.toPx(), StrokeCap.Round)
            }
        }
        Column(Modifier.weight(1f).enter(t, 1.35f, dx = 36.dp), horizontalAlignment = Alignment.End) {
            Txt("SONRA", AdtTheme.type.label, color = fg.copy(alpha = .7f))
            Spacer(Modifier.height(8.dp))
            Cover(fact.late.thumb, Modifier.size(86.dp), shape = CircleShape)
            Spacer(Modifier.height(8.dp))
            Txt(fact.late.name, AdtTheme.type.title, color = fg, maxLines = 2, align = TextAlign.End)
            Txt("${fact.late.plays} çalma", AdtTheme.type.caption, color = fg.copy(alpha = .8f))
        }
    }
    Spacer(Modifier.height(20.dp))
    Txt("${formatDay(fact.splitAt)} öncesi ve sonrası", AdtTheme.type.bodyStrong, color = fg, modifier = Modifier.enter(t, 2.1f))
    Txt("İki dönemde en çok dinlediğin sanatçı farklıydı.", AdtTheme.type.body, color = fg.copy(alpha = .85f), modifier = Modifier.enter(t, 2.4f))
}

@Composable
private fun ColumnScope.DiscoveryRepeatSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val fact = w.discoveryRepeat ?: return
    Txt("KEŞİFTEN ALIŞKANLIĞA", AdtTheme.type.label, color = fg.copy(alpha = .75f), modifier = Modifier.enter(t, .1f))
    Spacer(Modifier.height(9.dp))
    Txt("Bir kez keşfettin.\nSonra hep döndün.", heroStyle(38), color = fg, modifier = Modifier.enter(t, .3f))
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth().height(142.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(142.dp)) {
            repeat(3) { i ->
                drawCircle(fg.copy(alpha = .22f + i * .08f), radius = size.width * (.36f + i * .055f) * t.at(.55f + i * .11f, .8f), style = Stroke(2.dp.toPx()))
            }
        }
        Cover(fact.artist.thumb, Modifier.size(108.dp).enter(t, .65f, from = .45f), shape = CircleShape)
    }
    Txt(fact.artist.name, AdtTheme.type.headline, color = fg, maxLines = 2, modifier = Modifier.enter(t, 1.3f))
    Spacer(Modifier.height(8.dp))
    Txt("${formatDay(fact.firstPlayedAt)} tarihinde ilk kaydın.", AdtTheme.type.body, color = fg.copy(alpha = .85f), modifier = Modifier.enter(t, 1.6f))
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).enter(t, 1.65f, from = .6f)) {
            Txt(fmt(countUp(fact.activeDays.toLong(), t, 1.65f, 1f)), heroStyle(52), color = fg)
            Txt("farklı gün", AdtTheme.type.bodyStrong, color = fg)
        }
        Column(Modifier.weight(1f).enter(t, 1.9f, from = .6f)) {
            Txt(fmt(countUp(fact.artist.plays.toLong(), t, 1.9f, 1f)), heroStyle(52), color = fg)
            Txt("dinleme", AdtTheme.type.bodyStrong, color = fg)
        }
    }
}

@Composable
private fun ColumnScope.ObsessionSlide(w: WrappedData, t: Float, fg: Color) {
    val o = w.obsession ?: return
    Txt("TAKINTI GÜNÜ", AdtTheme.type.label, color = fg.copy(alpha = 0.7f), modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(6.dp))
    Txt(formatDay(o.dayStart), heroStyle(64), color = fg, modifier = Modifier.enter(t, 0.3f, dx = (-50).dp, dy = 0.dp))
    Spacer(Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(t, 0.9f)) {
        Cover(o.song.thumbnail, Modifier.size(120.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Txt(o.song.title, AdtTheme.type.headline, color = fg, maxLines = 2)
            Txt(o.song.artist, AdtTheme.type.body, color = fg.copy(alpha = 0.75f), maxLines = 1)
        }
    }
    Spacer(Modifier.height(18.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Txt(
            "${countUp(o.plays.toLong(), t, 1.6f, 1.2f)}×", heroStyle(130), color = fg,
            modifier = Modifier.enter(t, 1.6f, dy = 0.dp, from = 0.3f, dur = 0.9f),
        )
    }
    Txt(
        "O gün bu şarkıyı tam ${o.plays} kez çaldın. Merak etme, kimseye söylemeyiz.",
        AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 3.0f),
    )
}

@Composable
private fun ColumnScope.DiscoverySlide(w: WrappedData, t: Float, fg: Color) {
    Txt("Keşiflerin", heroStyle(56), color = fg, modifier = Modifier.enter(t, 0.1f))
    Txt("${phrase(w)} ilk kez dinlediklerin", AdtTheme.type.title, color = fg.copy(alpha = 0.8f), modifier = Modifier.enter(t, 0.4f))
    Spacer(Modifier.height(28.dp))
    Row(Modifier.fillMaxWidth()) {
        listOf(w.newArtists to "yeni sanatçı", w.newSongs to "yeni şarkı").forEachIndexed { i, (v, label) ->
            Column(Modifier.weight(1f).enter(t, 0.8f + i * 0.3f, from = 0.6f)) {
                Txt(fmt(countUp(v.toLong(), t, 0.8f + i * 0.3f, 1.4f)), heroStyle(64), color = fg)
                Txt(label, AdtTheme.type.title, color = fg)
            }
        }
    }
    w.topNewArtist?.let { a ->
        Spacer(Modifier.height(32.dp))
        Txt("EN BÜYÜK KEŞFİN", AdtTheme.type.label, color = fg.copy(alpha = 0.7f), modifier = Modifier.enter(t, 2.3f))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(t, 2.5f, dy = 0.dp, dx = 50.dp)) {
            Cover(a.thumb, Modifier.size(84.dp), shape = CircleShape)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Txt(a.name, AdtTheme.type.display.merge(big(30)), color = fg, maxLines = 2)
                Txt("${a.plays} çalma · ${fmt(a.minutes)} dk", AdtTheme.type.body, color = fg.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun ColumnScope.FirstEverSlide(w: WrappedData, t: Float, fg: Color) {
    val (song, playedAt) = w.firstEver ?: return
    Txt("Her şey\nbununla başladı", AdtTheme.type.display.merge(big(40)), color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(22.dp))
    Cover(song.thumbnail, Modifier.size(200.dp).enter(t, 0.6f, dy = 0.dp, from = 0.5f, dur = 0.9f).graphicsLayer {
        rotationZ = (1f - t.at(0.6f, 1f, Back)) * 20f
    })
    Spacer(Modifier.height(18.dp))
    Txt(song.title, AdtTheme.type.headline, color = fg, maxLines = 2, modifier = Modifier.enter(t, 1.4f))
    Txt(song.artist, AdtTheme.type.body, color = fg.copy(alpha = 0.75f), maxLines = 1, modifier = Modifier.enter(t, 1.5f))
    Spacer(Modifier.height(14.dp))
    Txt(formatDayLong(playedAt), AdtTheme.type.bodyStrong, color = fg, modifier = Modifier.enter(t, 2.1f))
    Txt(
        "O günden beri ${fmt(w.minutes)} dakika ve ${fmt(w.plays)} çalma.",
        AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 2.6f),
    )
}

@Composable
private fun ColumnScope.ClockSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val peak = w.peakHour
    val head = when (peak) {
        in 0..4, 23 -> "Gece kuşusun"
        in 5..10 -> "Erken kalkansın"
        in 11..16 -> "Gündüz enerjisi"
        else -> "Akşam insanısın"
    }
    Txt(head, AdtTheme.type.display.merge(big(38)), color = fg, modifier = Modifier.enter(t, 0.1f))
    Txt("En çok ${"%02d".format(peak)}:00 civarında dinliyorsun.", AdtTheme.type.body, color = fg.copy(alpha = 0.8f), modifier = Modifier.enter(t, 0.3f))
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
        val max = (w.hourPlays.maxOrNull() ?: 1).coerceAtLeast(1)
        Canvas(Modifier.size(240.dp)) {
            val cx = size.width / 2
            val cy = size.height / 2
            val r0 = size.minDimension * 0.22f
            val r1 = size.minDimension * 0.48f
            drawCircle(fg.copy(alpha = 0.15f * t.at(0.3f)), r0, style = Stroke(1.5.dp.toPx()))
            w.hourPlays.forEachIndexed { h, v ->
                val p = t.at(0.5f + h * 0.05f, 0.5f, Back)
                val a = (h / 24f * 2f * PI - PI / 2).toFloat()
                val len = (r1 - r0) * (0.06f + 0.94f * v / max) * p
                val start = Offset(cx + r0 * 1.1f * cos(a), cy + r0 * 1.1f * sin(a))
                val end = Offset(cx + (r0 * 1.1f + len) * cos(a), cy + (r0 * 1.1f + len) * sin(a))
                drawLine(if (h == peak) pal.a else fg.copy(alpha = 0.85f), start, end, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.enter(t, 1.8f, dy = 0.dp, from = 0.5f)) {
            Txt("%02d:00".format(peak), AdtTheme.type.headline, color = fg)
            Txt("zirve", AdtTheme.type.caption, color = fg.copy(alpha = 0.7f))
        }
        // saat etiketleri
        listOf("00" to Alignment.TopCenter, "06" to Alignment.CenterEnd, "12" to Alignment.BottomCenter, "18" to Alignment.CenterStart).forEach { (l, al) ->
            Box(Modifier.size(250.dp).padding(2.dp), contentAlignment = al) {
                Txt(l, AdtTheme.type.caption, color = fg.copy(alpha = 0.6f * t.at(0.5f)))
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    val dmax = (w.weekdayPlays.maxOrNull() ?: 1).coerceAtLeast(1)
    val fav = w.weekdayPlays.indices.maxByOrNull { w.weekdayPlays[it] } ?: 0
    Row(Modifier.fillMaxWidth().height(70.dp).enter(t, 2.4f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEachIndexed { i, d ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val grow = t.at(2.5f + i * 0.08f, 0.6f, Back)
                Box(
                    Modifier.fillMaxWidth().height((48f * w.weekdayPlays[i] / dmax * grow).coerceAtLeast(3f).dp)
                        .clip(RoundedCornerShape(6.dp)).background(if (i == fav) pal.a else fg.copy(alpha = 0.7f))
                )
                Spacer(Modifier.height(4.dp))
                Txt(d, AdtTheme.type.caption, color = fg)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Txt("En sevdiğin gün: ${w.favoriteDay}", AdtTheme.type.bodyStrong, color = fg, modifier = Modifier.enter(t, 3.2f))
}

@Composable
private fun ColumnScope.JourneySlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val head = when (w.period) {
        WrappedPeriod.MONTH -> "Ay boyunca\nmüziğin"
        WrappedPeriod.YEAR -> "Yıl boyunca\nmüziğin"
        WrappedPeriod.ALL -> "Son 12 ayın"
    }
    Txt(head, AdtTheme.type.display.merge(big(40)), color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(24.dp))
    val max = (w.timeline.maxOfOrNull { it.minutes } ?: 1L).coerceAtLeast(1L)
    val peakIdx = w.timeline.indices.maxByOrNull { w.timeline[it].minutes } ?: 0
    Row(
        Modifier.fillMaxWidth().height(220.dp),
        horizontalArrangement = Arrangement.spacedBy(if (w.timeline.size > 8) 4.dp else 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        w.timeline.forEachIndexed { i, b ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val grow = t.at(0.5f + i * 0.09f, 0.7f, Back)
                if (i == peakIdx) {
                    Txt(hm(b.minutes), AdtTheme.type.caption, color = fg, maxLines = 1, modifier = Modifier.enter(t, 0.6f + i * 0.09f + 0.5f))
                    Spacer(Modifier.height(4.dp))
                }
                Box(
                    Modifier.fillMaxWidth().height((170f * b.minutes / max * grow).coerceAtLeast(3f).dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(if (i == peakIdx) pal.a else fg.copy(alpha = 0.75f))
                )
                Spacer(Modifier.height(6.dp))
                Txt(b.label, AdtTheme.type.caption, color = fg, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    val peakB = w.timeline[peakIdx]
    Txt(
        if (w.timelineUnit == "ay") "En yoğun ayın: ${peakB.title}" else "En yoğun haftan: ${peakB.title}",
        AdtTheme.type.headline, color = fg, modifier = Modifier.enter(t, 2.3f),
    )
    peakB.topSong?.let { s ->
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(t, 2.8f, dy = 0.dp, dx = 40.dp)) {
            Cover(s.thumbnail, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Txt("O dönem dilinden düşmeyen şarkı", AdtTheme.type.caption, color = fg.copy(alpha = 0.7f))
                Txt("${s.title} · ${s.artist}", AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ColumnScope.HabitsSlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    Txt("Alışkanlıkların", heroStyle(48), color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(22.dp))
    @Composable
    fun Tile(i: Int, value: String, label: String, modifier: Modifier, ring: Float? = null) {
        Column(
            modifier
                .enter(t, 0.5f + i * 0.3f, dy = 0.dp, from = 0.5f)
                .clip(RoundedCornerShape(22.dp))
                .background(fg.copy(alpha = 0.1f))
                .padding(16.dp)
        ) {
            if (ring != null) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(fg.copy(alpha = 0.15f), style = Stroke(7.dp.toPx()))
                        drawArc(pal.a, -90f, 360f * ring * t.at(0.8f, 1.2f), false, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Txt(value, AdtTheme.type.bodyStrong, color = fg)
                }
            } else {
                Txt(value, AdtTheme.type.display, color = fg, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Txt(label, AdtTheme.type.body, color = fg.copy(alpha = 0.85f), maxLines = 2)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (w.completion >= 0) {
            Tile(0, "%${(w.completion * t.at(0.8f, 1.2f)).toInt()}", "şarkıyı sonuna kadar dinledin", Modifier.weight(1f), ring = w.completion / 100f)
        } else Tile(0, fmt(w.sessions), "dinleme seansı", Modifier.weight(1f))
        Tile(1, fmt(countUp(w.skips.toLong(), t, 0.8f, 1f)), "kez şarkı atladın", Modifier.weight(1f))
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(2, hm(w.longestSession), "en uzun dinleme seansın", Modifier.weight(1f))
        if (w.liked > 0) Tile(3, fmt(w.liked), "şarkıyı beğendin", Modifier.weight(1f))
        else Tile(3, fmt(w.sessions), "dinleme seansı", Modifier.weight(1f))
    }
    if (w.moments > 0) {
        Spacer(Modifier.height(18.dp))
        Txt(
            "Bir de ${w.moments} anı bıraktın. Onlar hep burada.",
            AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 2.0f),
        )
    }
}

@Composable
private fun ColumnScope.PersonalitySlide(w: WrappedData, t: Float, fg: Color, pal: Pal) {
    val p = w.personality
    Txt("Dinleme kişiliğin", AdtTheme.type.title, color = fg, modifier = Modifier.enter(t, 0.1f))
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        p.code.forEachIndexed { i, ch ->
            val flip = t.at(0.4f + i * 0.25f, 0.6f)
            Box(
                Modifier
                    .size(58.dp)
                    .graphicsLayer {
                        rotationY = (1f - flip) * 90f
                        alpha = if (flip > 0f) 1f else 0f
                        cameraDistance = 12f * density
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (i % 2 == 0) fg else pal.a),
                contentAlignment = Alignment.Center,
            ) {
                Txt(ch.toString(), heroStyle(34), color = if (i % 2 == 0) pal.bg else Ink)
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    Txt(p.name, heroStyle(if (p.name.length > 14) 40 else 50), color = fg, maxLines = 2, modifier = Modifier.enter(t, 1.6f, from = 0.8f))
    Spacer(Modifier.height(10.dp))
    Txt(p.description, AdtTheme.type.body, color = fg.copy(alpha = 0.85f), modifier = Modifier.enter(t, 2.2f))
    Spacer(Modifier.height(16.dp))
    p.traits.forEachIndexed { i, tr ->
        Column(Modifier.padding(vertical = 5.dp).enter(t, 2.8f + i * 0.25f)) {
            Row {
                Txt(tr.axis, AdtTheme.type.caption, color = fg.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                Txt(tr.side, AdtTheme.type.caption, color = fg)
            }
            Spacer(Modifier.height(4.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp)) {
                val knob = t.at(3.0f + i * 0.25f, 0.9f, Back)
                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp).clip(CircleShape).background(fg.copy(alpha = 0.2f)))
                Box(
                    Modifier
                        .offset(x = (maxWidth - 12.dp) * (0.5f + (tr.score - 0.5f) * knob))
                        .size(12.dp).clip(CircleShape).background(pal.a)
                )
            }
            Txt(tr.detail, AdtTheme.type.caption, color = fg.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun ColumnScope.SummarySlide(w: WrappedData, t: Float, fg: Color, lovedCount: Int = 0,
    lovedNames: List<String> = emptyList(), privateBounds: (LayoutCoordinates) -> Unit = {}) {
    val compactLove = lovedCount > 0 && LocalConfiguration.current.screenHeightDp < 730
    Txt("ADT Wrapped", heroStyle(if (compactLove) 36 else 44), color = fg, modifier = Modifier.enter(t, 0.1f))
    Txt(w.title, AdtTheme.type.headline, color = fg.copy(alpha = 0.75f), modifier = Modifier.enter(t, 0.2f))
    if (lovedCount > 0) {
        Spacer(Modifier.height(8.dp))
        // Show the explicit local selection as a highlight at the top of the finale.
        Row(Modifier.fillMaxWidth().onGloballyPositioned(privateBounds).testTag("wrapped-private-soulmate")
            .clip(RoundedCornerShape(12.dp)).background(fg.copy(alpha = .09f))
            .padding(horizontal = 10.dp, vertical = 7.dp).enter(t, .35f), verticalAlignment = Alignment.CenterVertically) {
            AdtIcon(AdtIcons.HeartFilled, null, tint = fg, size = 24.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Txt(if (lovedCount == 1) "RUH EŞİN" else "RUH EŞLERİN", AdtTheme.type.label, color = fg.copy(alpha = .75f))
                val display = lovedNames.distinct().joinToString(" · ").ifBlank { if (lovedCount == 1) "Sevgilim" else "Seçtiğin kişiler" }
                Txt(display, AdtTheme.type.title, color = fg, maxLines = 2)
            }
        }
    }
    Spacer(Modifier.height(if (compactLove) 10.dp else 16.dp))
    if (!compactLove) w.topArtists.firstOrNull()?.let { a ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(t, 0.4f)) {
            Cover(a.thumb, Modifier.size(84.dp), shape = CircleShape)
            Spacer(Modifier.width(14.dp))
            Column {
                Txt("1 NUMARALI SANATÇI", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
                Txt(a.name, AdtTheme.type.headline, color = fg, maxLines = 2)
            }
        }
    }
    Spacer(Modifier.height(if (compactLove) 8.dp else 18.dp))
    Row(Modifier.enter(t, 0.7f)) {
        Column(Modifier.weight(1f)) {
            Txt("EN ÇOK SANATÇI", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
            Spacer(Modifier.height(4.dp))
            w.topArtists.take(5).forEachIndexed { i, a ->
                Txt("${i + 1}. ${a.name}", AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt("EN ÇOK ŞARKI", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
            Spacer(Modifier.height(4.dp))
            w.topSongs.take(5).forEachIndexed { i, s ->
                Txt("${i + 1}. ${s.song.title}", AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(if (compactLove) 10.dp else 20.dp))
    Row(Modifier.enter(t, 1.0f)) {
        Column(Modifier.weight(1f)) {
            Txt(if (w.unknownDurationPlays > 0) "ÖLÇÜLEN DAKİKA" else "DAKİKA", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
            Txt(if (w.measuredMs == 0L && w.unknownDurationPlays > 0) "—" else if (w.measuredMs > 0L && w.minutes == 0L) "<1" else fmt(w.minutes), AdtTheme.type.display, color = fg)
        }
        Column(Modifier.weight(1f)) {
            Txt("KİŞİLİK", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
            Txt(w.personality.name, AdtTheme.type.headline, color = fg, maxLines = 2)
        }
    }
    Spacer(Modifier.height(12.dp))
    if (compactLove) {
        Txt("Zirve: ${"%02d:00".format(w.peakHour)} · En uzun seri: ${w.longestStreak} gün",
            AdtTheme.type.caption, color = fg.copy(alpha = .8f), modifier = Modifier.enter(t, 1.2f))
    } else {
        Row(Modifier.enter(t, 1.2f)) {
            Column(Modifier.weight(1f)) {
                Txt("ZİRVE SAAT", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
                Txt("%02d:00".format(w.peakHour), AdtTheme.type.headline, color = fg)
            }
            Column(Modifier.weight(1f)) {
                Txt("EN UZUN SERİ", AdtTheme.type.label, color = fg.copy(alpha = 0.6f))
                Txt("${w.longestStreak} gün", AdtTheme.type.headline, color = fg)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Txt(
        "${fmt(w.plays)} çalma · ${fmt(w.distinctSongs)} şarkı · ${fmt(w.distinctArtists)} sanatçı",
        AdtTheme.type.bodyStrong, color = fg.copy(alpha = 0.8f), align = TextAlign.Start, modifier = Modifier.enter(t, 1.4f),
    )
}

/** Replaces the entire private row, including animation travel, with neutral art before sharing. */
internal fun redactWrappedShare(raw: Bitmap, region: Rect, background: Int, foreground: Int, pad: Float): Bitmap? {
    if (region.width <= 0f || region.height <= 0f || !region.left.isFinite() || !region.top.isFinite() ||
        !region.right.isFinite() || !region.bottom.isFinite() || pad < 0f || !pad.isFinite()) return null
    val left = floor(region.left - pad).toInt().coerceIn(0, raw.width)
    val top = floor(region.top - pad).toInt().coerceIn(0, raw.height)
    val right = ceil(region.right + pad).toInt().coerceIn(0, raw.width)
    val bottom = ceil(region.bottom + pad).toInt().coerceIn(0, raw.height)
    if (right <= left || bottom <= top) return null
    val copy = raw.copy(Bitmap.Config.ARGB_8888, true) ?: return null
    val canvas = android.graphics.Canvas(copy)
    val paint = android.graphics.Paint().apply { color = background or 0xFF000000.toInt() }
    canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), paint)
    paint.isAntiAlias = true
    paint.color = foreground or 0xFF000000.toInt()
    paint.textAlign = android.graphics.Paint.Align.CENTER
    paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    val label = "Müziğin, hikâyen."
    paint.textSize = ((bottom - top) * .24f).coerceAtLeast(1f)
    val measured = paint.measureText(label)
    if (measured > (right - left) * .75f) paint.textSize *= (right - left) * .75f / measured
    val y = (top + bottom) / 2f - (paint.ascent() + paint.descent()) / 2f
    canvas.drawText(label, (left + right) / 2f, y, paint)
    return copy
}

/** Görseli önbelleğe kaydeder ve paylaşım menüsünü açar. */
suspend fun shareBitmap(
    context: Context,
    bitmap: Bitmap,
    name: String = "adt-wrapped",
    text: String = "ADT Music Wrapped'im 🎧",
    title: String = "Wrapped'ini paylaş",
) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val f = File(dir, "$name-${System.currentTimeMillis()}.png")
        FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        f
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
