package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun Txt(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = AdtTheme.colors.ink,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = if (align != null) style.copy(color = color, textAlign = align) else style.copy(color = color),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Dokunma titreşimi açık mı (Ayarlar → Animasyon ve akıcılık). */
val LocalHapticsEnabled = androidx.compose.runtime.staticCompositionLocalOf { true }

/** Düğmeye basınca animasyon: "shrink", "bounce", "pulse" ya da "none" (Ayarlar → Animasyon ve akıcılık). */
val LocalPressStyle = androidx.compose.runtime.staticCompositionLocalOf { "shrink" }

/** Basınca hafifçe küçülen, dalga efekti olmayan tıklama. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.press(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val own = remember { MutableInteractionSource() }
    val source = interactionSource ?: own
    val pressed by source.collectIsPressedAsState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    val pressStyle = LocalPressStyle.current
    val target = when (pressStyle) {
        "none" -> 1f
        "bounce" -> if (pressed) 0.88f else 1f
        "pulse" -> if (pressed) 1.06f else 1f
        else -> if (pressed) 0.96f else 1f
    }
    val scale by animateFloatAsState(
        target,
        if (pressStyle == "bounce") spring(dampingRatio = 0.32f, stiffness = 650f) else spring(stiffness = 900f),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = label,
            onLongClickLabel = if (onLongClick != null) "Seçenekler" else null,
            onLongClick = onLongClick?.let { long ->
                {
                    if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    long()
                }
            },
            onClick = {
                if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

/**
 * Liste satırı dokunuşu: satır küçülmez, arkası hafifçe koyulaşır. Kaydırırken yanıp sönmesin diye
 * vurgu ancak parmak biraz durunca belirir.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressRow(
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    val ink = AdtTheme.colors.ink
    val shade = animateFloatAsState(if (pressed) 0.07f else 0f, tween(if (pressed) 90 else 260), label = "row")
    this
        .drawBehind { if (shade.value > 0f) drawRect(ink.copy(alpha = shade.value)) }
        .combinedClickable(
            interactionSource = source,
            indication = null,
            role = Role.Button,
            onClickLabel = label,
            onLongClickLabel = if (onLongClick != null) "Seçenekler" else null,
            onLongClick = onLongClick?.let { long ->
                {
                    if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    long()
                }
            },
            onClick = {
                if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

@Composable
fun IconBtn(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AdtTheme.colors.ink,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .press(enabled = enabled, label = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AdtIcon(icon, contentDescription, tint = if (enabled) tint else tint.copy(alpha = 0.35f), size = iconSize)
    }
}

enum class BtnStyle { INK, ACCENT, OUTLINE }

@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: BtnStyle = BtnStyle.INK,
    height: Dp = 48.dp,
) {
    val c = AdtTheme.colors
    val (bg, fg) = when (style) {
        BtnStyle.INK -> c.ink to c.paper
        BtnStyle.ACCENT -> c.accent to c.onAccent
        BtnStyle.OUTLINE -> Color.Transparent to c.ink
    }
    val shape = AdtTheme.shape
    Row(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .then(if (style == BtnStyle.OUTLINE) Modifier.border(1.dp, c.ink, shape) else Modifier)
            .press(label = text, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            AdtIcon(icon, null, tint = fg, size = 20.dp)
            Spacer(Modifier.width(10.dp))
        }
        Txt(text.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = fg, maxLines = 1)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val shape = AdtTheme.shape
    val bg by animateColorAsState(if (selected) c.ink else Color.Transparent, tween(180), label = "chipBg")
    val fg by animateColorAsState(if (selected) c.paper else c.ink, tween(180), label = "chipFg")
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) c.ink else c.line, shape)
            .press(role = Role.Tab, label = text, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, AdtTheme.type.caption, color = fg, maxLines = 1)
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Txt(title, AdtTheme.type.headline, modifier = Modifier.weight(1f), maxLines = 1)
        if (action != null && onAction != null) {
            Txt(
                action.uppercase(java.util.Locale("tr")), AdtTheme.type.label,
                modifier = Modifier
                    .press(label = action, onClick = onAction)
                    .padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
    }
}

@Composable
fun Line(modifier: Modifier = Modifier, color: Color = AdtTheme.colors.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** Albüm kapağı. Yüklenene kadar kapağın yerinde soluk bir nota durur. */
@Composable
fun Cover(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = AdtTheme.shape,
    contentDescription: String? = null,
) {
    val c = AdtTheme.colors
    Box(
        modifier = modifier
            .clip(shape)
            .background(c.surface),
        contentAlignment = Alignment.Center,
    ) {
        AdtIcon(AdtIcons.Note, null, tint = c.line, size = 28.dp)
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** Küçük kapak adresinin büyük hâli (oynatıcı için); yoksa null. */
internal fun largeThumb(url: String?): String? = when {
    url == null -> null
    url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
        url.replace(Regex("=w\\d+-h\\d+"), "=w1080-h1080").replace(Regex("=s\\d+"), "=s1080").takeIf { it != url }
    url.contains("i.ytimg.com") && url.contains("/hqdefault.jpg") -> url.replace("/hqdefault.jpg", "/hq720.jpg")
    else -> null
}

/**
 * Oynatıcıdaki büyük kapak: listede zaten yüklenmiş küçük görsel hemen görünür, net olanı üstüne yumuşakça gelir.
 * Tasarruf kalitesinde yalnızca küçük görsel kullanılır. [pixels]: ekranda küçük görünse de resim bu ölçüde yüklenir (büyütülüp paylaşılacaksa). */
@Composable
fun LargeCover(url: String?, modifier: Modifier = Modifier, shape: Shape = AdtTheme.shape, contentDescription: String? = null, pixels: Int? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Box(modifier) {
        Cover(url, Modifier.matchParentSize(), shape, contentDescription)
        val big = remember(url) { if (context.container.media.effectiveQuality() == "low") null else largeThumb(url) }
        if (big != null) {
            AsyncImage(
                model = remember(big, pixels) { coil.request.ImageRequest.Builder(context).data(big).crossfade(320).apply { if (pixels != null) size(pixels) }.build() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(shape),
            )
        }
    }
}

// ------------------------------------------------------------ yükleme iskeletleri

/** Yüklenen yerlerin üstünden geçen soluk ışık. Aynı ekrandaki bütün parçalar birlikte parlar. */
@Composable
fun Modifier.shimmer(shape: Shape = AdtTheme.smallShape): Modifier {
    val c = AdtTheme.colors
    val base = c.surface
    val light = androidx.compose.ui.graphics.lerp(c.surface, c.ink, if (c.isDark) 0.09f else 0.05f)
    val phase = if (AdtTheme.reduceMotion) null else rememberInfiniteTransition(label = "shimmer")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "shimmerX")
    return this.clip(shape).drawBehind {
        drawRect(base)
        val p = phase?.value ?: return@drawBehind
        val w = 420.dp.toPx()
        val x = -w + p * (w + 1_400.dp.toPx() / 2f)
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(base, light, base), startX = x, endX = x + w))
    }
}

/** Şarkı satırlarının yükleniyor hâli: gerçek satırlarla aynı ölçüde, sayfa zıplamaz. */
@Composable
fun SkeletonRows(count: Int = 8, modifier: Modifier = Modifier, round: Boolean = false) {
    Column(modifier.fillMaxWidth()) {
        repeat(count) { i ->
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).shimmer(if (round) CircleShape else AdtTheme.smallShape))
                Spacer(Modifier.width(14.dp))
                Column {
                    Box(Modifier.width((150 + (i * 53) % 80).dp).height(13.dp).shimmer())
                    Spacer(Modifier.height(9.dp))
                    Box(Modifier.width((90 + (i * 37) % 60).dp).height(10.dp).shimmer())
                }
            }
        }
    }
}

/** Yana kayan kapak rafının yükleniyor hâli. */
@Composable
fun SkeletonShelf(modifier: Modifier = Modifier, title: Boolean = true, size: Dp = 148.dp) {
    Column(modifier.fillMaxWidth()) {
        if (title) {
            Box(Modifier.padding(horizontal = 20.dp).width(170.dp).height(22.dp).shimmer())
            Spacer(Modifier.height(16.dp))
        }
        Row(
            Modifier.padding(start = 20.dp).androidxNoClipRow(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(3) {
                Column {
                    Box(Modifier.size(size).shimmer(AdtTheme.shape))
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.width(size * 0.75f).height(12.dp).shimmer())
                    Spacer(Modifier.height(7.dp))
                    Box(Modifier.width(size * 0.5f).height(10.dp).shimmer())
                }
            }
        }
    }
}

/** Satır ekrandan taşsa da parçalar sıkışmasın (iskelet rafı kaydırılmaz). */
private fun Modifier.androidxNoClipRow(): Modifier =
    this.wrapContentWidth(Alignment.Start, unbounded = true)

/**
 * Müzik çaldığı sürece dönen küçük animasyonlar için 0..1 arası tekrar eden değer. 120 Hz ekranda da
 * saniyede en çok 30 kez değişir: gözle aynı görünür, ekran ve işlemci dörtte bir çalışır.
 */
@Composable
fun rememberCalmPhase(periodMs: Int): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(periodMs) {
        var start = -1L
        while (true) {
            val now = withFrameMillis { it }
            if (start < 0) start = now
            phase.floatValue = ((now - start) % periodMs).toFloat() / periodMs
            kotlinx.coroutines.delay(26)
        }
    }
    return phase
}

/** Çalmakta olan şarkıyı gösteren üç çubuklu küçük animasyon. Duraklayınca hiç kare çizilmez. */
@Composable
fun PlayingBars(color: Color, playing: Boolean, modifier: Modifier = Modifier) {
    val phase = if (playing && !AdtTheme.reduceMotion) rememberCalmPhase(1100) else null
    val sharp = AdtTheme.corner <= 0.dp
    // Değer yalnızca çizimde okunur: satır her karede yeniden kurulmaz
    Canvas(modifier.size(18.dp)) {
        val w = 4.dp.toPx()
        val gap = 3.dp.toPx()
        val r = if (sharp) 0f else w / 2
        for (i in 0..2) {
            val h = if (phase == null) 0.3f + 0.1f * i else 0.25f + 0.75f * abs(sin((phase.value + i * 0.19f) * PI)).toFloat()
            drawRoundRect(color, Offset(i * (w + gap), size.height * (1f - h)), Size(w, size.height * h), androidx.compose.ui.geometry.CornerRadius(r))
        }
    }
}

@Composable
fun LoadingBlock(modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val transition = rememberInfiniteTransition(label = "loading")
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(0, 150, 300).forEach { d ->
            val a = transition.animateFloat(
                0.15f, 1f,
                infiniteRepeatable(tween(450, delayMillis = d), RepeatMode.Reverse),
                label = "dot$d",
            )
            Box(
                Modifier
                    .padding(horizontal = 5.dp)
                    .size(10.dp)
                    .graphicsLayer { alpha = a.value }
                    .clip(AdtTheme.smallShape)
                    .background(if (d == 150) c.accent else c.ink)
            )
        }
    }
}

@Composable
fun MessageBlock(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = AdtIcons.Note,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = AdtTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            AdtIcon(icon, null, tint = c.accent, size = 30.dp)
        }
        Spacer(Modifier.height(20.dp))
        Txt(title, AdtTheme.type.title, align = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Txt(message, AdtTheme.type.body, color = c.muted, align = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Btn(action, onAction, style = BtnStyle.OUTLINE)
        }
    }
}

val ScreenPadding = PaddingValues(horizontal = 20.dp)
