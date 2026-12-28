package com.alideniz.adtmusic.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.*
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.LocalReduceMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ADT Wrapped / Sesinin izi. A local, editorial listening story; no autoplaying music,
// fake rankings, inferred genre or remote analytics. All decorative art is drawn here.
private val Night = Color(0xFF111322)
private val Paper = Color(0xFFF8F4EC)
private val Lime = Color(0xFFDCFA79)
private val Iris = Color(0xFFB7A1FF)
private val Aqua = Color(0xFF7DEAD8)
private val Peach = Color(0xFFFFAE87)
private val Muted = Color(0xFFBBC0CA)
private val Turkish = Locale.forLanguageTag("tr-TR")
private val CardShape = RoundedCornerShape(28.dp)
private val LocalRecapReveal = compositionLocalOf { 1f }

internal enum class WrappedTapAction { IGNORE, FINISH_REVEAL, NEXT_CHAPTER }

/** A second tap during the accelerated reveal must never skip a chapter. */
internal fun wrappedTapAction(
    progress: Float, finishing: Boolean, navigating: Boolean, last: Boolean, reduced: Boolean,
): WrappedTapAction = when {
    navigating -> WrappedTapAction.IGNORE
    !reduced && progress < .999f -> if (finishing) WrappedTapAction.IGNORE else WrappedTapAction.FINISH_REVEAL
    last -> WrappedTapAction.IGNORE
    else -> WrappedTapAction.NEXT_CHAPTER
}

private fun fmt(n: Number) = NumberFormat.getIntegerInstance(Turkish).format(n)
private fun minLabel(m: Long) = if (m < 60) "${fmt(m)} dk" else "${fmt(m / 60)} sa ${m % 60} dk"
private fun durationLabel(w: WrappedData) = when {
    w.measuredMs == 0L && w.unknownDurationPlays > 0 -> "—"
    w.minutes == 0L -> "<1 dk"
    else -> minLabel(w.minutes)
}
private fun hasSignature(w: WrappedData) = w.plays >= 10 && w.periodActiveDays >= 3 && w.unknownDurationPlays == 0
private fun hourLabel(hour: Int) = "%02d:00".format(Locale.ROOT, hour)
private fun artistLabel(w: WrappedData) = w.topArtists.firstOrNull()?.name ?: "Sanatçı bilinmiyor"

private enum class Chapter(val label: String, val accent: Color, val light: Boolean = false) {
    COVER("ÖNSÖZ", Lime),
    TIME("ZAMAN", Iris),
    DAYS("TAKVİM", Aqua),
    ARTIST("SANATÇI", Peach, true),
    TRACKS("ŞARKILAR", Lime),
    QUIZ("TAHMİN ET", Iris),
    DISCOVERY("KEŞİF", Peach, true),
    REPEAT("TEKRAR", Iris),
    CLOCK("RİTİM", Aqua),
    JOURNEY("YOLCULUK", Lime),
    HABITS("ALIŞKANLIKLAR", Peach, true),
    SIGNATURE("SESİNİN İZİ", Iris),
    SUMMARY("SON SÖZ", Lime),
}

private fun chapters(w: WrappedData) = buildList {
    add(Chapter.COVER)
    add(Chapter.TIME)
    add(Chapter.DAYS)
    if (w.quizOptions.size == 3 && w.plays >= 8 && w.topArtists[0].plays > w.topArtists[1].plays) add(Chapter.QUIZ)
    if (w.topArtists.isNotEmpty()) add(Chapter.ARTIST)
    add(Chapter.TRACKS)
    if (w.period == WrappedPeriod.ALL && w.firstEver != null || w.period != WrappedPeriod.ALL && w.newSongs > 0) add(Chapter.DISCOVERY)
    if (w.obsession != null) add(Chapter.REPEAT)
    add(Chapter.CLOCK)
    if (w.timeline.count { it.plays > 0 } >= 2) add(Chapter.JOURNEY)
    add(Chapter.HABITS)
    if (hasSignature(w)) add(Chapter.SIGNATURE)
    add(Chapter.SUMMARY)
}

private data class Palette(val bg: Color, val fg: Color, val accent: Color) {
    val secondary get() = if (fg == Night) Color(0xFF4E3540) else Muted
}
private fun Chapter.palette() = if (light) Palette(accent, Night, Night) else Palette(Night, Paper, accent)

@Composable
private fun hero(size: Int = 64): TextStyle = AdtTheme.type.hero.copy(
    fontSize = size.sp, lineHeight = (size * 0.96f).sp, letterSpacing = (-0.045).em,
)

@Composable
fun WrappedScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    var period by remember { mutableStateOf(WrappedPeriod.YEAR) }
    var attempt by remember { mutableIntStateOf(0) }
    val now = remember { System.currentTimeMillis() }
    val end = remember(period, now) { wrappedUntil(period, now) }
    val data by produceState<Load<WrappedData?>>(Load.Loading, period, attempt) {
        value = Load.Loading
        value = try {
            withContext(Dispatchers.Default) {
                val since = wrappedSince(period, end)
                // Compute every count within the same explicit period. A missing previous
                // year stays empty rather than showing this year's data under its name.
                val rows = app.dao.historySince(0)
                val liked = app.dao.allSongsOnce().count { (it.likedAt ?: -1L) in since..end }
                val moments = app.dao.momentsOnce().count { it.moment.createdAt in since..end }
                Load.Ok(computeWrapped(rows, period, liked, moments, end))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: Exception) {
            Load.Err(com.alideniz.adtmusic.util.friendlyError(err))
        }
    }
    val view = LocalView.current
    DisposableEffect(view) {
        val bars = (view.context as? android.app.Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val oldStatus = bars?.isAppearanceLightStatusBars
        val oldNav = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            oldStatus?.let { bars?.isAppearanceLightStatusBars = it }
            oldNav?.let { bars?.isAppearanceLightNavigationBars = it }
        }
    }
    // Only hide the promotional card after someone actually had a year story to view.
    val loadedYear = period == WrappedPeriod.YEAR && (data as? Load.Ok<WrappedData?>)?.data?.period == period
    LaunchedEffect(loadedYear) {
        if (loadedYear) app.settings.seenWrapped.set(wrappedYear(now))
    }

    Column(
        Modifier.fillMaxSize().background(Night).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Brand(Modifier.weight(1f))
            RecapIcon(AdtIcons.Close, "Kapat", onClick = { ui.back() })
        }
        PeriodPicker(period, now) { period = it }
        Spacer(Modifier.height(8.dp))
        when (val result = data) {
            Load.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                LoadingBlock()
            }
            is Load.Err -> EmptyStory(
                "Özet yüklenemedi", result.message, Modifier.weight(1f),
                onRetry = { attempt++ },
            )
            is Load.Ok -> {
                val recap = result.data
                if (recap == null) EmptyStory(
                    "Henüz sessiz.",
                    "Bu dönemde özet oluşturacak dinleme yok. Başka bir dönem seçebilir ya da biraz müzik dinledikten sonra dönebilirsin.",
                    Modifier.weight(1f),
                ) else if (recap.period != period) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingBlock() }
                } else key(period, recap.title) {
                    StoryPlayer(recap, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Brand(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(34.dp)) {
            val center = Offset(size.width * .5f, size.height * .5f)
            repeat(3) { i ->
                drawCircle(Lime, radius = size.width * (.18f + .13f * i), center = center,
                    style = Stroke(width = 1.6.dp.toPx()))
            }
            drawCircle(Lime, radius = 2.5.dp.toPx(), center = center)
        }
        Spacer(Modifier.width(6.dp))
        Txt("ADT / WRAPPED", AdtTheme.type.bodyStrong.copy(letterSpacing = .075.em), color = Paper, maxLines = 1)
    }
}

@Composable
private fun PeriodPicker(selected: WrappedPeriod, now: Long, pick: (WrappedPeriod) -> Unit) {
    val yearLabel = java.util.Calendar.getInstance().apply { timeInMillis = wrappedUntil(WrappedPeriod.YEAR, now) }
        .get(java.util.Calendar.YEAR).toString()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = .06f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        WrappedPeriod.entries.forEach { period ->
            val on = period == selected
            val label = if (period == WrappedPeriod.YEAR) yearLabel else period.label
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) Paper else Color.Transparent)
                    .press(label = if (on) "$label, seçili" else label) { pick(period) }
                    .padding(horizontal = 3.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Txt(label, AdtTheme.type.caption, color = if (on) Night else Paper, align = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

@Composable
private fun EmptyStory(title: String, body: String, modifier: Modifier, onRetry: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(Color(0xFF1C2034)).verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        SignalArt(listOf(1, 2, 1, 4, 1, 2), Iris, Modifier.fillMaxWidth().height(188.dp))
        Txt(title, hero(46), color = Paper)
        Txt(body, AdtTheme.type.body, color = Muted)
        if (onRetry != null) RecapButton("Yeniden dene", AdtIcons.Refresh, onClick = onRetry)
    }
}

@Composable
private fun StoryPlayer(w: WrappedData, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.container
    val scope = rememberCoroutineScope()
    val pages = remember(w) { chapters(w) }
    val pager = rememberPagerState { pages.size }
    val reduceMotion = LocalReduceMotion.current || !ValueAnimator.areAnimatorsEnabled()
    var auto by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val i = pager.currentPage
    val active = pager.settledPage
    val chapter = pages[i]
    val reveal = remember(active) { Animatable(if (reduceMotion) 1f else 0f) }
    var finishing by remember(active) { mutableStateOf(false) }
    var navigating by remember { mutableStateOf(false) }
    LaunchedEffect(active, finishing, reduceMotion) {
        if (reduceMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(if (finishing) 210 else 1250, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(i) { if (i == pages.lastIndex) auto = false }

    fun navigate(target: Int, manual: Boolean = true) {
        if (manual) auto = false
        val destination = target.coerceIn(pages.indices)
        if (navigating || pager.isScrollInProgress || destination == pager.currentPage) return
        // Set before launching so rapid taps cannot queue competing scroll jobs.
        navigating = true
        scope.launch {
            try {
                if (reduceMotion) pager.scrollToPage(destination)
                else pager.animateScrollToPage(destination, animationSpec = tween(300, easing = FastOutSlowInEasing))
            } finally { navigating = false }
        }
    }
    val cardTap by rememberUpdatedState<(Int) -> Unit>({ index ->
        if (index == active) {
            when (wrappedTapAction(reveal.value, finishing, navigating || pager.isScrollInProgress, active == pages.lastIndex, reduceMotion)) {
                WrappedTapAction.FINISH_REVEAL -> { auto = false; finishing = true }
                WrappedTapAction.NEXT_CHAPTER -> navigate(active + 1)
                WrappedTapAction.IGNORE -> Unit
            }
        }
    })

    LaunchedEffect(auto, i, pager.isScrollInProgress, picked) {
        if (!auto || pager.isScrollInProgress || i == pages.lastIndex || (chapter == Chapter.QUIZ && picked == null)) return@LaunchedEffect
        delay(if (chapter == Chapter.COVER) 5_000 else 10_000)
        navigate(i + 1, manual = false)
    }
    // Never advance stories while the app isn't visible.
    val view = LocalView.current
    DisposableEffect(view) {
        val owner = view.findViewTreeLifecycleOwner()
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) auto = false
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    fun share() {
        if (sharing) return
        auto = false
        sharing = true
        scope.launch {
            try {
                val poster = withContext(Dispatchers.Default) { wrappedPoster(context, w) }
                shareBitmap(context, poster, text = "ADT Music • Sesinin izi / ${w.title}")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                app.toast("Özet görseli oluşturulamadı. Tekrar deneyebilirsin.")
            } finally { sharing = false }
        }
    }
    fun savePlaylist() {
        if (saving || saved) return
        saving = true
        scope.launch {
            try {
                val name = "ADT Wrapped ${w.title}"
                if (app.dao.playlistsOnce().none { it.name == name }) {
                    app.dao.createPlaylistWith(name, w.playlistSongs, null, "${w.title} döneminde en çok dinlediğin şarkılar")
                    app.toast("Wrapped listen kütüphanende")
                } else app.toast("Bu liste zaten kütüphanende")
                saved = true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                app.toast("Liste kaydedilemedi. Tekrar deneyebilirsin.")
            } finally { saving = false }
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            pages.indices.forEach { j ->
                Box(Modifier.weight(1f).height(3.dp).clip(CircleShape)
                    .background(if (j <= i) Lime else Color.White.copy(alpha = .16f)))
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            pageSpacing = 8.dp,
        ) { index ->
            val page = pages[index]
            val pal = page.palette()
            val progress = if (reduceMotion) 1f else if (index == active) reveal.value else 0f
            val complete = progress >= .999f
            BoxWithConstraints(
                Modifier.fillMaxSize().graphicsLayer {
                    if (!reduceMotion) {
                        val distance = kotlin.math.abs((pager.currentPage - index) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        scaleX = 1f - distance * .04f
                        scaleY = 1f - distance * .04f
                    }
                }.clip(CardShape).background(pal.bg)
                    .border(1.dp, pal.fg.copy(alpha = .13f), CardShape)
                    .then(if (index == active) Modifier.testTag("wrapped-story-card").semantics {
                        stateDescription = if (complete) "Animasyon tamamlandı" else "Animasyon sürüyor"
                        customActions = if (complete && index == pages.lastIndex) emptyList() else listOf(
                            CustomAccessibilityAction(if (complete) "Sonraki bölüm" else "Animasyonu hızlandır") {
                                cardTap(index); true
                            },
                        )
                    } else Modifier)
                    .pointerInput(index) {
                        // Tap only if no child control or scroll gesture consumed it.
                        detectTapGestures(onTap = { cardTap(index) })
                    },
            ) {
                Backdrop(pal, index)
                val compact = maxHeight < 540.dp
                val inset = if (compact) 14.dp else 22.dp
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(inset),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(page.label, AdtTheme.type.label, Modifier.weight(1f), color = pal.accent)
                        Txt("%02d / %02d".format(Locale.ROOT, index + 1, pages.size), AdtTheme.type.caption, color = pal.secondary)
                    }
                    CompositionLocalProvider(LocalRecapReveal provides progress) {
                      Column(
                        // Keep layout stable while the chapter reveals; only paint/position change.
                        Modifier.graphicsLayer {
                            val p = progress.coerceIn(0f, 1f)
                            alpha = .25f + .75f * p
                            translationY = (1f - p) * 14.dp.toPx()
                        },
                        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 15.dp),
                      ) {
                       when (page) {
                        Chapter.COVER -> CoverChapter(w, pal, compact)
                        Chapter.TIME -> TimeChapter(w, pal)
                        Chapter.DAYS -> DaysChapter(w, pal, compact)
                        Chapter.ARTIST -> ArtistChapter(w, pal, compact)
                        Chapter.TRACKS -> TracksChapter(w, pal)
                        Chapter.QUIZ -> QuizChapter(w, pal, picked) { picked = it }
                        Chapter.DISCOVERY -> DiscoveryChapter(w, pal)
                        Chapter.REPEAT -> RepeatChapter(w, pal)
                        Chapter.CLOCK -> ClockChapter(w, pal, compact)
                        Chapter.JOURNEY -> JourneyChapter(w, pal)
                        Chapter.HABITS -> HabitsChapter(w, pal)
                        Chapter.SIGNATURE -> SignatureChapter(w, pal)
                        Chapter.SUMMARY -> SummaryChapter(
                            w, pal, saving, saved, sharing, compact,
                            onShare = { share() }, onSave = { savePlaylist() },
                            onPlay = { auto = false; app.player.play(w.playlistSongs); app.toast("Wrapped listen çalıyor") },
                        )
                       }
                      }
                    }
                  }
                  if (!compact) {
                      Row(Modifier.fillMaxWidth().padding(top = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                          Box(Modifier.size(7.dp).clip(CircleShape).background(pal.accent))
                          Spacer(Modifier.width(7.dp))
                          Txt("SESİNİN İZİ", AdtTheme.type.label, color = pal.secondary, modifier = Modifier.weight(1f))
                          Txt(w.title, AdtTheme.type.caption, color = pal.secondary, maxLines = 1)
                      }
                  }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            RecapIcon(AdtIcons.Back, "Önceki bölüm", enabled = i > 0) { navigate(i - 1) }
            RecapIcon(if (auto) AdtIcons.Pause else AdtIcons.Play, if (auto) "Otomatik ilerlemeyi durdur" else "Otomatik ilerle", enabled = i < pages.lastIndex) { auto = !auto }
            RecapIcon(AdtIcons.Share, "Özeti paylaş", enabled = !sharing) { share() }
            Spacer(Modifier.weight(1f))
            RecapButton(
                if (i == pages.lastIndex) "Baştan" else "İleri",
                if (i == pages.lastIndex) AdtIcons.Refresh else AdtIcons.ChevronRight,
            ) {
                if (i == pages.lastIndex) { picked = null; navigate(0) } else navigate(i + 1)
            }
        }
    }
}

@Composable
private fun RecapIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = .07f))
            .semantics { contentDescription = label }
            .press(enabled = enabled, label = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AdtIcon(icon, null, tint = if (enabled) Paper else Muted.copy(alpha = .45f), size = 19.dp)
    }
}

@Composable
private fun RecapButton(
    label: String, icon: ImageVector, modifier: Modifier = Modifier,
    enabled: Boolean = true, fill: Color = Lime, text: Color = Night, onClick: () -> Unit,
) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(15.dp)).background(if (enabled) fill else fill.copy(alpha = .5f))
            .press(enabled = enabled, label = label, onClick = onClick).padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        AdtIcon(icon, null, tint = text, size = 17.dp)
        Spacer(Modifier.width(6.dp))
        Txt(label, AdtTheme.type.bodyStrong, color = text, align = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun Backdrop(pal: Palette, seed: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val center = Offset(size.width * 1.04f, size.height * .10f)
        val radius = size.width * .9f
        if (pal.fg != Night) {
            drawRect(Brush.radialGradient(
                listOf(pal.accent.copy(alpha = .14f), Color.Transparent),
                center = center, radius = radius,
            ))
        }
        rotate(-15f + seed * 2f, center) {
            repeat(12) { n ->
                val r = size.width * (.11f + n * .046f)
                drawOval(pal.accent.copy(alpha = if (pal.fg == Night) .11f else .095f),
                    topLeft = Offset(center.x - r, center.y - r * .68f),
                    size = Size(r * 2, r * 1.36f), style = Stroke(1.dp.toPx()))
            }
        }
        // Tiny printed registration marks: a coherent visual language across chapters.
        repeat(5) { n ->
            val x = size.width - (16 + n * 7).dp.toPx()
            drawLine(pal.fg.copy(alpha = .15f), Offset(x, size.height - 12.dp.toPx()),
                Offset(x, size.height - (if (n % 2 == 0) 23 else 18).dp.toPx()), strokeWidth = 1.dp.toPx())
        }
    }
}

/** The listening fingerprint uses real hourly play counts. It is decorative, with a
 * textual summary on the page; every radius is deterministic and local. */
@Composable
private fun SignalArt(values: List<Int>, accent: Color, modifier: Modifier = Modifier) {
    val reveal = LocalRecapReveal.current
    Canvas(modifier) {
        val radius = size.minDimension * .46f
        val center = Offset(size.width * .5f, size.height * .5f)
        val maxVal = (values.maxOrNull() ?: 1).coerceAtLeast(1)
        val count = values.size.coerceAtLeast(1)
        repeat(7) { n ->
            val r = radius * (.22f + n * .10f)
            drawCircle(accent.copy(alpha = .16f + n * .02f), r, center, style = Stroke(1.dp.toPx()))
        }
        repeat(72) { i ->
            val angle = (i * 2 * PI / 72 - PI / 2).toFloat()
            val value = values.getOrElse((i * count / 72).coerceAtMost(count - 1)) { 0 }
            val inner = radius * .49f
            val outer = inner + (radius * (.57f + .43f * value / maxVal) - inner) * (.12f + .88f * reveal)
            fun at(r: Float) = Offset(center.x + r * cos(angle), center.y + r * sin(angle))
            drawLine(accent.copy(alpha = if (value > 0) .95f else .24f), at(inner), at(outer),
                strokeWidth = if (i % 3 == 0) 2.7.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round)
        }
        drawCircle(accent, radius * .135f, center)
        drawCircle(Night, radius * .04f, center)
    }
}

@Composable
private fun Copy(text: String, pal: Palette) { Txt(text, AdtTheme.type.body, color = pal.secondary) }

@Composable
private fun Metric(value: String, label: String, pal: Palette, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(pal.fg.copy(alpha = .07f))
            .padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Txt(value, hero(31), color = pal.fg)
        Txt(label, AdtTheme.type.caption, color = pal.secondary)
    }
}

@Composable
private fun SectionTitle(title: String, pal: Palette) { Txt(title, hero(37), color = pal.fg) }

@Composable
private fun ColumnScope.CoverChapter(w: WrappedData, pal: Palette, compact: Boolean) {
    Txt(w.title, AdtTheme.type.label, color = pal.accent)
    Txt("ADT\nWrapped", hero(if (compact) 43 else 59), color = pal.fg)
    Txt("Sesinin izi.", if (compact) AdtTheme.type.title else AdtTheme.type.headline, color = pal.accent)
    SignalArt(w.hourPlays, pal.accent, Modifier.fillMaxWidth().height(if (compact) 100.dp else 222.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Metric(fmt(w.plays), "dinleme", pal, Modifier.weight(1f))
        Metric(fmt(w.distinctSongs), "farklı şarkı", pal, Modifier.weight(1f))
    }
    Copy(if (compact) "Gerçek ADT kayıtların, sana özel." else "Müzik takviminde bıraktığın izlere yakından bak. Her sayı ADT Music'teki kayıtlarından geliyor.", pal)
    Txt("Dokun: hızlandır · tekrar: ileri", AdtTheme.type.caption, color = pal.accent)
}

@Composable
private fun TimeChapter(w: WrappedData, pal: Palette) {
    SectionTitle("Müziğe ayırdığın zaman.", pal)
    val value = if (w.measuredMs == 0L && w.unknownDurationPlays > 0) "—" else if (w.minutes == 0L) "<1" else fmt(w.minutes)
    Txt(value, hero(if (value.length > 6) 66 else 86), color = pal.accent)
    Txt("DAKİKA  /  ÖLÇÜLEN SÜRE", AdtTheme.type.label, color = pal.secondary)
    val reveal = LocalRecapReveal.current
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val n = 24
        val max = (w.hourPlays.maxOrNull() ?: 1).coerceAtLeast(1)
        val step = size.width / n
        w.hourPlays.forEachIndexed { index, plays ->
            val h = (plays.toFloat() / max * size.height * .88f * reveal).coerceAtLeast(3.dp.toPx())
            val x = (index + .5f) * step
            drawLine(pal.accent.copy(alpha = if (plays > 0) .95f else .2f),
                Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2),
                cap = StrokeCap.Round, strokeWidth = (step * .52f).coerceAtLeast(1f))
        }
        drawLine(pal.fg.copy(alpha = .17f), Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2), 1.dp.toPx())
    }
    if (w.measuredMs > 0) Copy("Bu, ${durationLabel(w)} müzik demek. Kısa dinlemeler de süreye dahil.", pal)
    if (w.unknownDurationPlays > 0) Copy("${fmt(w.unknownDurationPlays)} eski kaydın süresi bilinmiyor; tahmini süre eklemedik.", pal)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Metric(fmt(w.plays), "geçerli dinleme", pal, Modifier.weight(1f))
        Metric(fmt(w.distinctArtists), "sanatçı", pal, Modifier.weight(1f))
    }
}

@Composable
private fun DaysChapter(w: WrappedData, pal: Palette, compact: Boolean) {
    SectionTitle("Her nokta bir iz.", pal)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Metric("${fmt(w.activeDays)} / ${fmt(w.totalDays)}", "müzikli gün", pal, Modifier.weight(1f))
        Metric("${w.longestStreak} gün", "en uzun seri", pal, Modifier.weight(1f))
    }
    val perDay = w.calendar
    val weeks = (w.calendarOffset + perDay.size + 6) / 7
    val description = "${w.activeDays} müzikli gün, ${w.totalDays} takvim günü; ${w.longestStreak} gün seri"
    val shortCalendar = weeks <= 12
    if (shortCalendar) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEach { day ->
                Txt(day, AdtTheme.type.caption, color = pal.secondary)
            }
        }
    }
    Canvas(
        Modifier.fillMaxWidth().height(
            if (shortCalendar) (if (compact) (weeks * 22).coerceIn(60, 130) else (weeks * 32).coerceIn(100, 240)).dp
            else if (compact) 126.dp else 176.dp,
        ).semantics { contentDescription = description },
    ) {
        val gap = if (shortCalendar) 5.dp.toPx() else 2.dp.toPx()
        val columns = if (shortCalendar) 7 else minOf(weeks, 27).coerceAtLeast(1)
        val sections = if (shortCalendar) 1 else (weeks + columns - 1) / columns
        val rows = if (shortCalendar) weeks else sections * 7
        val bandGap = if (shortCalendar) 0f else 7.dp.toPx()
        val cellW = (size.width - (columns - 1) * gap) / columns
        val cellH = (size.height - (rows - 1) * gap - (sections - 1) * bandGap) / rows
        val tileW = if (shortCalendar) cellW else minOf(cellW, cellH)
        val tileH = if (shortCalendar) minOf(cellH, tileW) else tileW
        val left = (size.width - (columns * tileW + (columns - 1) * gap)) / 2
        val max = (perDay.maxOrNull() ?: 1L).coerceAtLeast(1L)
        for (day in perDay.indices) {
            val slot = day + w.calendarOffset
            val week = slot / 7
            val col = if (shortCalendar) slot % 7 else week % columns
            val row = if (shortCalendar) week else (week / columns) * 7 + slot % 7
            val x = left + col * (tileW + gap)
            val y = row * (tileH + gap) + if (shortCalendar) 0f else (week / columns) * bandGap
            val active = w.calendarActive[day]
            val shade = if (!active && perDay[day] == 0L) pal.fg.copy(alpha = .12f)
                else pal.accent.copy(alpha = .34f + .66f * perDay[day].toFloat() / max)
            drawRoundRect(shade, Offset(x, y), Size(tileW, tileH),
                androidx.compose.ui.geometry.CornerRadius(if (shortCalendar) 5.dp.toPx() else 2.dp.toPx()))
        }
    }
    Copy(if (w.period == WrappedPeriod.ALL) "Takvim son 365 günü; seri tüm kayıtlı geçmişi kapsar." else "Açık renk daha çok ölçülen süreyi gösterir.", pal)
    if (w.period == WrappedPeriod.ALL) Copy("Tüm geçmişte ${fmt(w.periodActiveDays)} müzikli gün.", pal)
    w.bigDay?.let { (day, mins) ->
        Txt("En dolu gün: ${formatDayLong(day)}", AdtTheme.type.title, color = pal.accent)
        Copy("Takvimde o gün ${minLabel(mins)} dinledin.", pal)
    }
}

@Composable
private fun ArtistChapter(w: WrappedData, pal: Palette, compact: Boolean) {
    val a = w.topArtists.first()
    Txt("01", hero(if (compact) 48 else 72), color = Night.copy(alpha = .21f))
    Txt(a.name, hero(if (compact) 35 else 43), color = pal.fg, maxLines = 3)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Cover(a.thumb, Modifier.size(if (compact) 76.dp else 142.dp), shape = CircleShape)
        Column(Modifier.weight(1f)) {
            Txt("%${w.topArtistShare}", hero(44), color = pal.fg)
            Copy("dinlemelerinin payı", pal)
        }
    }
    Copy("${fmt(a.plays)} dinleme · ${fmt(a.songs)} farklı şarkı. Kayıtlarında en çok yer alan sanatçı.", pal)
    w.topArtists.drop(1).take(4).forEachIndexed { index, artist ->
        Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 24.dp else 38.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("%02d".format(Locale.ROOT, index + 2), AdtTheme.type.label, color = pal.secondary)
            Txt(artist.name, AdtTheme.type.bodyStrong, Modifier.weight(1f), color = pal.fg, maxLines = 1)
            Txt(fmt(artist.plays), AdtTheme.type.caption, color = pal.secondary)
        }
    }
}

@Composable
private fun TracksChapter(w: WrappedData, pal: Palette) {
    val top = w.topSongs.first()
    SectionTitle("Dönemin başrolü.", pal)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Cover(top.song.thumbnail, Modifier.size(106.dp), RoundedCornerShape(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Txt(top.song.title, AdtTheme.type.headline, color = pal.fg, maxLines = 3)
            Txt(top.song.artist, AdtTheme.type.caption, color = pal.secondary, maxLines = 2)
            Txt("${fmt(top.plays)} dinleme", AdtTheme.type.bodyStrong, color = pal.accent)
        }
    }
    Copy("Dönemde ilk kayıt: ${formatDay(w.topSongFirstPlay)}", pal)
    w.topSongs.drop(1).forEachIndexed { index, item ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Txt("%02d".format(Locale.ROOT, index + 2), AdtTheme.type.label, color = pal.accent)
            Cover(item.song.thumbnail, Modifier.size(40.dp), RoundedCornerShape(8.dp))
            Column(Modifier.weight(1f)) {
                Txt(item.song.title, AdtTheme.type.bodyStrong, color = pal.fg, maxLines = 1)
                Txt(item.song.artist, AdtTheme.type.caption, color = pal.secondary, maxLines = 1)
            }
            Txt(fmt(item.plays), AdtTheme.type.caption, color = pal.secondary)
        }
    }
}

@Composable
private fun QuizChapter(w: WrappedData, pal: Palette, picked: String?, choose: (String) -> Unit) {
    val answer = artistLabel(w)
    val options = w.quizOptions
    SectionTitle("Kendi müziğini ne kadar tanıyorsun?", pal)
    Copy("Sence en çok hangi sanatçıyı dinledin?", pal)
    options.forEach { option ->
        val correct = picked != null && option == answer
        val wrong = picked == option && option != answer
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp))
                .background(if (correct) Aqua else if (wrong) Peach else Color.White.copy(alpha = .09f))
                .press(enabled = picked == null, label = option) { choose(option) }
                .padding(15.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(option, AdtTheme.type.title, Modifier.weight(1f), color = if (correct || wrong) Night else Paper)
            if (correct) AdtIcon(AdtIcons.Check, null, tint = Night, size = 19.dp)
        }
    }
    picked?.let {
        Txt(if (it == answer) "Tam isabet!" else "Sürpriz: $answer", AdtTheme.type.headline, color = pal.accent)
    }
}

@Composable
private fun DiscoveryChapter(w: WrappedData, pal: Palette) {
    if (w.period == WrappedPeriod.ALL) {
        val (song, whenPlayed) = w.firstEver ?: return
        SectionTitle("İlk kaydın.", pal)
        Cover(song.thumbnail, Modifier.size(156.dp), RoundedCornerShape(20.dp))
        Txt(song.title, hero(38), color = pal.fg, maxLines = 3)
        Copy("${song.artist} · ${formatDayLong(whenPlayed)}", pal)
        Copy("ADT Music'teki en eski dinleme kaydın bu.", pal)
    } else {
        SectionTitle("Yeni sesler buldun.", pal)
        Metric(fmt(w.newSongs), "ilk kez kaydedilen şarkı", pal, Modifier.fillMaxWidth())
        Metric(fmt(w.newArtists), "ilk kez kaydedilen sanatçı", pal, Modifier.fillMaxWidth())
        w.topNewArtist?.let { artist ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Cover(artist.thumb, Modifier.size(72.dp), CircleShape)
                Column(Modifier.weight(1f)) {
                    Txt("En büyük keşfin", AdtTheme.type.label, color = pal.secondary)
                    Txt(artist.name, AdtTheme.type.headline, color = pal.fg, maxLines = 2)
                }
            }
        }
        Copy("İlk dinleme, ADT Music'teki geçmişine göre hesaplanır.", pal)
    }
}

@Composable
private fun RepeatChapter(w: WrappedData, pal: Palette) {
    val obsession = w.obsession ?: return
    SectionTitle("O gün, tekrar tekrar.", pal)
    Txt(formatDay(obsession.dayStart), AdtTheme.type.label, color = pal.secondary)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Cover(obsession.song.thumbnail, Modifier.size(100.dp), RoundedCornerShape(18.dp))
        Column(Modifier.weight(1f)) {
            Txt(obsession.song.title, AdtTheme.type.headline, color = pal.fg, maxLines = 3)
            Txt(obsession.song.artist, AdtTheme.type.caption, color = pal.secondary, maxLines = 2)
        }
    }
    Txt("${fmt(obsession.plays)}×", hero(88), color = pal.accent)
    Copy("Tek bir günde bu şarkıyı ${fmt(obsession.plays)} kez dinledin.", pal)
}

@Composable
private fun ClockChapter(w: WrappedData, pal: Palette, compact: Boolean) {
    SectionTitle("Ritmini yakaladık.", pal)
    Txt(hourLabel(w.peakHour), hero(62), color = pal.accent)
    Copy("En çok dinleme kaydı bu saat diliminde başladı.", pal)
    val reveal = LocalRecapReveal.current
    Box(Modifier.fillMaxWidth().height(if (compact) 118.dp else 221.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxHeight().aspectRatio(1f).semantics {
            contentDescription = w.hourPlays.mapIndexed { h, count -> "${hourLabel(h)} · $count dinleme" }.joinToString(", ")
        }) {
            val r = size.minDimension / 2
            val center = Offset(size.width / 2, size.height / 2)
            val max = (w.hourPlays.maxOrNull() ?: 1).coerceAtLeast(1)
            drawCircle(pal.fg.copy(alpha = .17f), r * .54f, center, style = Stroke(1.dp.toPx()))
            w.hourPlays.forEachIndexed { h, count ->
                val angle = (h * 2 * PI / 24 - PI / 2).toFloat()
                fun point(radius: Float) = Offset(center.x + radius * cos(angle), center.y + radius * sin(angle))
                val outer = r * (.61f + .35f * count / max * reveal)
                drawLine(
                    if (h == w.peakHour) pal.accent else pal.fg.copy(alpha = if (count > 0) .65f else .18f),
                    point(r * .6f), point(outer), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round,
                )
            }
            val a = (w.peakHour * 2 * PI / 24 - PI / 2).toFloat()
            drawLine(pal.accent, center, Offset(center.x + r * .48f * cos(a), center.y + r * .48f * sin(a)),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(pal.accent, 4.dp.toPx(), center)
        }
        Txt("00", AdtTheme.type.caption, Modifier.align(Alignment.TopCenter), color = pal.secondary)
        Txt("12", AdtTheme.type.caption, Modifier.align(Alignment.BottomCenter), color = pal.secondary)
        Txt("18", AdtTheme.type.caption, Modifier.align(Alignment.CenterStart).padding(start = 20.dp), color = pal.secondary)
        Txt("06", AdtTheme.type.caption, Modifier.align(Alignment.CenterEnd).padding(end = 20.dp), color = pal.secondary)
    }
    val max = (w.weekdayPlays.maxOrNull() ?: 1).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEachIndexed { index, day ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val v = w.weekdayPlays[index]
                Box(Modifier.fillMaxWidth().height((42f * v / max).coerceAtLeast(2f).dp).clip(RoundedCornerShape(5.dp))
                    .background(if (v == max) pal.accent else pal.fg.copy(alpha = .3f))
                    .semantics { contentDescription = "$day: $v dinleme" })
                Txt(day, AdtTheme.type.caption, color = pal.secondary)
            }
        }
    }
    Txt("En çok dinlediğin gün: ${w.favoriteDay}", AdtTheme.type.bodyStrong, color = pal.fg)
}

@Composable
private fun JourneyChapter(w: WrappedData, pal: Palette) {
    SectionTitle(if (w.period == WrappedPeriod.MONTH) "Hafta hafta." else "Müziğin mevsimleri.", pal)
    val max = (w.timeline.maxOfOrNull { it.plays } ?: 1).coerceAtLeast(1)
    val peak = w.timeline.maxByOrNull { it.plays } ?: return
    Copy(if (w.period == WrappedPeriod.ALL) "Son 12 ayın dinleme sayısı" else "Dönemin dinleme sayıları", pal)
    Canvas(
        Modifier.fillMaxWidth().height(152.dp)
            .semantics { contentDescription = w.timeline.joinToString(", ") { "${it.title}: ${it.plays} dinleme" } },
    ) {
        val step = size.width / w.timeline.size
        val bar = step * .62f
        w.timeline.forEachIndexed { index, bucket ->
            val h = (size.height - 6.dp.toPx()) * bucket.plays / max
            drawRoundRect(if (bucket.plays == max) pal.accent else pal.fg.copy(alpha = .32f),
                Offset(step * index + (step - bar) / 2, size.height - h.coerceAtLeast(2.dp.toPx())),
                Size(bar, h.coerceAtLeast(2.dp.toPx())), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(w.timeline.first(), w.timeline.last()).forEach { Txt(it.label, AdtTheme.type.caption, color = pal.secondary) }
    }
    Metric(fmt(peak.plays), "zirve / ${peak.title}", pal, Modifier.fillMaxWidth())
    peak.topSong?.let { song ->
        Copy("O dönemin başrolü: ${song.title}", pal)
    }
}

@Composable
private fun HabitsChapter(w: WrappedData, pal: Palette) {
    SectionTitle("Nasıl dinliyorsun?", pal)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Metric(fmt(w.sessions), "oturum", pal, Modifier.weight(1f))
        Metric(fmt(w.skips), "30 sn'den kısa", pal, Modifier.weight(1f))
    }
    if (w.completion >= 0) Metric("%${w.completion}", "süresi bilinen şarkılarda en az %80 dinleme oranı", pal, Modifier.fillMaxWidth())
    if (w.longestSession > 0 && w.unknownDurationPlays == 0) Metric(minLabel(w.longestSession), "en uzun oturum (15 dk'ya kadar ara dahil)", pal, Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Metric(fmt(w.liked), "beğeni", pal, Modifier.weight(1f))
        Metric(fmt(w.moments), "anı", pal, Modifier.weight(1f))
    }
}

@Composable
private fun SignatureChapter(w: WrappedData, pal: Palette) {
    val personality = w.personality
    Txt(personality.code.chunked(1).joinToString(" / "), AdtTheme.type.label, color = pal.accent)
    SectionTitle(personality.name, pal)
    SignalArt(w.hourPlays, pal.accent, Modifier.fillMaxWidth().height(142.dp))
    Copy("Dinleme alışkanlıklarının eğlenceli bir yorumu; bilimsel kişilik testi değil.", pal)
    personality.traits.forEach { trait ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(trait.axis, AdtTheme.type.caption, Modifier.weight(1f), color = pal.secondary)
            Txt(trait.side, AdtTheme.type.bodyStrong, color = pal.fg)
        }
        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = .10f))) {
            Box(Modifier.fillMaxWidth(trait.score.coerceIn(0f, 1f)).fillMaxHeight().background(pal.accent))
        }
        Txt(trait.detail, AdtTheme.type.caption, color = pal.secondary)
    }
}

@Composable
private fun SummaryChapter(
    w: WrappedData, pal: Palette, saving: Boolean, saved: Boolean, sharing: Boolean, compact: Boolean,
    onShare: () -> Unit, onSave: () -> Unit, onPlay: () -> Unit,
) {
    Txt("${w.title} / SESİNİN İZİ", AdtTheme.type.label, color = pal.accent)
    Txt("İşte senin özetin.", hero(if (compact) 30 else 37), color = pal.fg)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Metric(durationLabel(w), "ölçülen müzik", pal, Modifier.weight(1f))
        Metric(fmt(w.plays), "dinleme", pal, Modifier.weight(1f))
    }
    Txt("01  /  ŞARKI", AdtTheme.type.label, color = pal.accent)
    Txt(w.topSongs.first().song.title, if (compact) AdtTheme.type.title else AdtTheme.type.headline, color = pal.fg, maxLines = 2)
    Txt("01  /  SANATÇI", AdtTheme.type.label, color = pal.accent)
    Txt(artistLabel(w), if (compact) AdtTheme.type.title else AdtTheme.type.headline, color = pal.fg, maxLines = 2)
    if (hasSignature(w)) Txt(w.personality.name, AdtTheme.type.title, color = pal.accent)
    RecapButton(if (sharing) "Hazırlanıyor…" else "Özeti paylaş · 9:16", AdtIcons.Share, Modifier.fillMaxWidth(), !sharing, onClick = onShare)
    RecapButton(if (saved) "Liste hazır" else if (saving) "Kaydediliyor…" else "Listeye kaydet",
        if (saved) AdtIcons.Check else AdtIcons.PlaylistAdd, Modifier.fillMaxWidth(), !saving && !saved,
        fill = Paper, onClick = onSave)
    RecapButton("Favorilerimi çal", AdtIcons.Play, Modifier.fillMaxWidth(), fill = Color(0xFF31374D),
        text = Paper, onClick = onPlay)
    Copy("Paylaşım görselinde yalnızca bu özet yer alır; özel anıların ve tüm geçmişin eklenmez.", pal)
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
