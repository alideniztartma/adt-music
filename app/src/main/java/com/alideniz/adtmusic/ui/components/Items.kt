package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.data.ArtistRef
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.CollectionRef
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.playback.DlInfo
import com.alideniz.adtmusic.playback.DlState
import androidx.compose.ui.platform.LocalContext
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatCount
import com.alideniz.adtmusic.util.formatDuration

@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    download: DlInfo? = null,
    liked: Boolean = false,
    showCover: Boolean = true,
    /** Sağa kaydırınca sıraya ekler. Yatay kayan rafların içinde kapalı olmalı. */
    swipe: Boolean = true,
    /** Birden çok seçerken satır seçili mi (null: seçim kipi kapalı). */
    selected: Boolean? = null,
    /** Verilirse sağda ⋯ yerine + durur (öneriler); menü basılı tutunca açılır. */
    onAdd: (() -> Unit)? = null,
) {
    val c = AdtTheme.colors
    val app = LocalContext.current.container
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (swipe && selected == null) Modifier.swipeAction { app.player.addToQueue(listOf(song)) } else Modifier)
            .then(if (selected == true) Modifier.background(c.accent.copy(alpha = 0.10f)) else Modifier)
            .pressRow(onLongClick = onMore, label = song.title, onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) PlayingBars(c.accent, isPlaying)
                else Txt("%02d".format(index), AdtTheme.type.caption, color = c.faint)
            }
        }
        if (showCover) {
            Box {
                Cover(song.thumbnail, Modifier.size(52.dp), shape = AdtTheme.smallShape)
                if (isCurrent && index == null) {
                    Box(Modifier.size(52.dp).clip(AdtTheme.smallShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        PlayingBars(c.accent, isPlaying)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Txt(song.title, AdtTheme.type.bodyStrong, color = if (isCurrent) c.accent else c.ink, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (liked) {
                    AdtIcon(AdtIcons.HeartFilled, "Beğenildi", tint = c.accent, size = 12.dp)
                    Spacer(Modifier.width(5.dp))
                }
                DownloadBadge(download)
                Txt(
                    listOfNotNull(song.artist.ifBlank { null }, formatDuration(song.durationSec).ifBlank { null }).joinToString(" · "),
                    AdtTheme.type.caption, color = c.muted, maxLines = 1,
                )
            }
        }
        if (selected != null) SelectMark(selected)
        else if (onAdd != null) IconBtn(AdtIcons.Plus, "Listeye ekle: ${song.title}", onAdd, tint = c.accent, size = 40.dp, iconSize = 22.dp)
        else IconBtn(AdtIcons.More, "Seçenekler", onMore, tint = c.muted, size = 40.dp, iconSize = 20.dp)
    }
}

@Composable
fun DownloadBadge(info: DlInfo?) {
    when (info?.state) {
        DlState.DONE, DlState.DOWNLOADING, DlState.QUEUED -> {
            DownloadGlyph(info, Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
        }
        // İnemeyen şarkı sessizce kalmasın
        DlState.FAILED -> {
            AdtIcon(AdtIcons.Offline, "İnemedi", tint = AdtTheme.colors.accent, size = 14.dp)
            Spacer(Modifier.width(6.dp))
        }
        else -> Unit
    }
}

/**
 * İndirme durumunu gösteren simge:
 * indirilmemiş → aşağı ok, sırada → dönen halka, iniyor → dolan halka, indi → tik.
 */
@Composable
fun DownloadGlyph(info: DlInfo?, modifier: Modifier = Modifier, tint: Color = AdtTheme.colors.ink) {
    val c = AdtTheme.colors
    val state = info?.state
    val target = info?.progress ?: 0f
    val progress by animateFloatAsState(target, tween(400), label = "dl")
    AnimatedContent(
        targetState = state == DlState.DONE,
        transitionSpec = { (scaleIn(spring(dampingRatio = 0.5f)) + fadeIn()) togetherWith fadeOut(tween(120)) },
        label = "dlDone",
        modifier = modifier,
    ) { done ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                done -> Box(Modifier.fillMaxSize().clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                    AdtIcon(AdtIcons.Check, "İndirildi", tint = c.onAccent, size = null, modifier = Modifier.fillMaxSize(0.62f))
                }
                state == DlState.DOWNLOADING || state == DlState.QUEUED -> {
                    val indeterminate = state == DlState.QUEUED || progress < 0.02f
                    // Dönen halka yalnızca gerekirken çalışır (indirilmiş her satır boşuna kare istemesin)
                    val angle = if (indeterminate) {
                        rememberInfiniteTransition(label = "spin")
                            .animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "angle")
                    } else null
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = (size.minDimension * 0.11f).coerceAtLeast(2f)
                        val inset = stroke / 2
                        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                        val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                        drawArc(c.line, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                        if (angle != null) {
                            drawArc(c.accent, angle.value, 90f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                        } else {
                            drawArc(c.accent, -90f, 360f * progress, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                        }
                    }
                    AdtIcon(AdtIcons.Download, "İndiriliyor", tint = tint, size = null, modifier = Modifier.fillMaxSize(0.5f))
                }
                else -> AdtIcon(AdtIcons.Download, "İndir", tint = if (state == DlState.FAILED) c.accent else tint, size = null, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/** Dokunulabilir indirme düğmesi. */
@Composable
fun DownloadButton(info: DlInfo?, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, iconSize: Dp = 22.dp) {
    Box(
        modifier.size(size).press(label = "İndir", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        DownloadGlyph(info, Modifier.size(iconSize))
    }
}

@Composable
fun SongCard(song: Song, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 148.dp) {
    val c = AdtTheme.colors
    Column(modifier.width(width).press(onLongClick = onLongClick, label = song.title, onClick = onClick)) {
        Cover(song.thumbnail, Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(10.dp))
        Txt(song.title, AdtTheme.type.bodyStrong, maxLines = 1)
        Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
    }
}

@Composable
fun CollectionCard(ref: CollectionRef, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 148.dp) {
    val c = AdtTheme.colors
    Column(modifier.width(width).press(label = ref.title, onClick = onClick)) {
        Box {
            Cover(ref.thumbnail, Modifier.fillMaxWidth().aspectRatio(1f))
            Txt(
                if (ref.kind == CollectionKind.ALBUM) "ALBÜM" else "LİSTE",
                AdtTheme.type.label, color = c.paper,
                modifier = Modifier.padding(8.dp).clip(AdtTheme.smallShape).background(c.ink.copy(alpha = 0.82f)).padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Txt(ref.title, AdtTheme.type.bodyStrong, maxLines = 2)
        if (ref.subtitle.isNotBlank()) Txt(ref.subtitle, AdtTheme.type.caption, color = c.muted, maxLines = 1)
    }
}

@Composable
fun CollectionRow(ref: CollectionRef, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .pressRow(label = ref.title, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(ref.thumbnail, Modifier.size(64.dp), shape = AdtTheme.smallShape)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(ref.title, AdtTheme.type.bodyStrong, maxLines = 2)
            val parts = listOfNotNull(
                if (ref.kind == CollectionKind.ALBUM) "Albüm" else "Çalma listesi",
                ref.subtitle.ifBlank { null },
                if (ref.count > 0) "${ref.count} şarkı" else null,
            )
            Txt(parts.joinToString(" · "), AdtTheme.type.caption, color = c.muted, maxLines = 1)
        }
        AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
    }
}

@Composable
fun ArtistRow(ref: ArtistRef, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .pressRow(label = ref.name, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(ref.thumbnail, Modifier.size(64.dp), shape = CircleShape)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(ref.name, AdtTheme.type.bodyStrong, maxLines = 1)
            Txt(
                if (ref.subscribers > 0) "Sanatçı · ${formatCount(ref.subscribers)} abone" else "Sanatçı",
                AdtTheme.type.caption, color = c.muted, maxLines = 1,
            )
        }
        AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
    }
}

/** İnce, sürüklenebilir ilerleme çubuğu. */
/** Arkadaş yorumlarının saniyeleri (0..1 oranı olarak); ilerleme çubuğunda küçük noktalar. */
val LocalSeekMarkers = androidx.compose.runtime.compositionLocalOf<List<Float>> { emptyList() }

@Composable
fun SeekBar(
    fraction: Float,
    bufferedFraction: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AdtTheme.colors.ink,
    trackColor: Color = AdtTheme.colors.line,
    onDragChange: (Float?) -> Unit = {},
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    // Sarma sonrası oynatıcı yeni konuma gelene kadar çubuk eski yere zıplamasın
    var pending by remember { mutableStateOf<Float?>(null) }
    var pendingAt by remember { mutableStateOf(0L) }
    val seekRaw by rememberUpdatedState(onSeek)
    val seek: (Float) -> Unit = { f -> pending = f; pendingAt = System.currentTimeMillis(); seekRaw(f) }
    val dragChange by rememberUpdatedState(onDragChange)
    // Oynatıcı hedefe ulaşınca ya da 1,5 sn geçince bekleyen konumu bırak (çizim sırasında değil, efektte)
    LaunchedEffect(fraction, pending) {
        val p = pending ?: return@LaunchedEffect
        if (kotlin.math.abs(fraction - p) < 0.02f) { pending = null; return@LaunchedEffect }
        kotlinx.coroutines.delay((1500 - (System.currentTimeMillis() - pendingAt)).coerceAtLeast(0))
        if (pending == p) pending = null
    }
    val shown = if (dragging) dragFraction else pending ?: fraction
    val grow by animateFloatAsState(if (dragging) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "seekGrow")
    val markers = LocalSeekMarkers.current
    val markerColor = AdtTheme.colors.accent
    val sharp = AdtTheme.corner <= 0.dp
    val bufferColor = trackColor.compositeDarker()
    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics {
                contentDescription = "Şarkı konumu"
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(shown.coerceIn(0f, 1f), 0f..1f)
                setProgress { v -> seek(v.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset -> seek((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        dragFraction = (o.x / size.width).coerceIn(0f, 1f)
                        dragChange(dragFraction)
                    },
                    onDragEnd = {
                        seek(dragFraction)
                        dragging = false
                        dragChange(null)
                    },
                    onDragCancel = { dragging = false; dragChange(null) },
                    onHorizontalDrag = { change, _ ->
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        dragChange(dragFraction)
                    },
                )
            },
    ) {
        val cy = size.height / 2
        val h = (3f + 3f * grow).dp.toPx()
        val r = androidx.compose.ui.geometry.CornerRadius(if (sharp) 0f else h / 2)
        fun bar(color: Color, f: Float) {
            if (f > 0f) drawRoundRect(color, androidx.compose.ui.geometry.Offset(0f, cy - h / 2), androidx.compose.ui.geometry.Size(size.width * f.coerceIn(0f, 1f), h), r)
        }
        bar(trackColor, 1f)
        bar(bufferColor, bufferedFraction)
        bar(color, shown)
        markers.forEach { f -> drawCircle(markerColor, 3.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * f.coerceIn(0f, 1f), cy - 9.dp.toPx())) }
        val t = (12f + 6f * grow).dp.toPx()
        val x = size.width * shown.coerceIn(0f, 1f)
        if (sharp) drawRect(color, androidx.compose.ui.geometry.Offset(x - t / 2, cy - t / 2), androidx.compose.ui.geometry.Size(t, t))
        else drawCircle(color, t / 2, androidx.compose.ui.geometry.Offset(x, cy))
    }
}

private fun Color.compositeDarker(): Color = copy(red = red * 0.85f, green = green * 0.85f, blue = blue * 0.85f)

/** Ekolayzer ve ayarlar için yatay kaydırıcı. */
@Composable
fun AdtSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    centered: Boolean = false,
    enabled: Boolean = true,
) {
    val c = AdtTheme.colors
    val f = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    val change by rememberUpdatedState(onChange)
    fun toValue(fr: Float) = range.start + fr.coerceIn(0f, 1f) * (range.endInclusive - range.start)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { o -> change(toValue(o.x / size.width)) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { ch, _ -> change(toValue(ch.position.x / size.width)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val w = maxWidth
        val color = if (enabled) c.ink else c.faint
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.line))
        if (centered) {
            val start = minOf(f, 0.5f)
            val len = kotlin.math.abs(f - 0.5f)
            Box(Modifier.offset(x = w * start).width(w * len).height(4.dp).background(if (enabled) c.accent else c.faint))
            Box(Modifier.offset(x = w * 0.5f - 0.5.dp).width(1.dp).height(12.dp).background(c.faint))
        } else {
            Box(Modifier.fillMaxWidth(f).height(4.dp).background(if (enabled) c.accent else c.faint))
        }
        Box(Modifier.offset(x = w * f - 9.dp).size(18.dp).clip(if (AdtTheme.corner <= 0.dp) androidx.compose.ui.graphics.RectangleShape else CircleShape).background(color))
    }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val shape = if (AdtTheme.corner <= 0.dp) androidx.compose.ui.graphics.RectangleShape else CircleShape
    val on by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 700f), label = "toggle")
    val bg by androidx.compose.animation.animateColorAsState(if (checked) c.accent else c.line, tween(180), label = "toggleBg")
    val knob by androidx.compose.animation.animateColorAsState(if (checked) c.onAccent else if (c.isDark) c.muted else c.paper, tween(180), label = "toggleKnob")
    Box(
        modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(shape)
            .background(bg)
            .press(role = androidx.compose.ui.semantics.Role.Switch, onClick = { onChange(!checked) })
            .semantics { toggleableState = androidx.compose.ui.state.ToggleableState(checked) }
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.graphicsLayer { translationX = on.coerceIn(-0.1f, 1.1f) * 20.dp.toPx() }.size(20.dp).clip(shape).background(knob))
    }
}

@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    style: TextStyle = AdtTheme.type.title,
    onSubmit: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Şifre alanı: yazılanı nokta olarak gösterir. */
    password: Boolean = false,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
) {
    val c = AdtTheme.colors
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(AdtTheme.shape)
            .background(c.surface)
            .border(1.5.dp, if (focused) c.ink else Color.Transparent, AdtTheme.shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Txt(placeholder, style, color = c.faint, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = style.copy(color = c.ink),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(
                    imeAction = if (onSubmit != null) ImeAction.Search else ImeAction.Done,
                    keyboardType = if (password) androidx.compose.ui.text.input.KeyboardType.Password else keyboardType,
                    autoCorrectEnabled = !password && keyboardType == androidx.compose.ui.text.input.KeyboardType.Text,
                ),
                visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
                else androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }, onDone = { onSubmit?.invoke() }),
                modifier = Modifier
                    .fillMaxWidth()
                    // Boş kutu ekran okuyucuda adsız kalmasın
                    .then(if (value.isEmpty()) Modifier.semantics { contentDescription = placeholder } else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            )
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun Avatar(text: String, modifier: Modifier = Modifier, size: Dp = 40.dp, beside: String? = null) {
    val tone = avatarTone(text, beside)
    // Sistemin yazı boyutu büyükken harfler daireden taşmasın: boy daireye göre
    val fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * if (initialsOf(text).length > 1) 0.36f else 0.42f).toSp() }
    Box(modifier.size(size).clip(CircleShape).background(tone), contentAlignment = Alignment.Center) {
        Txt(initialsOf(text), AdtTheme.type.title.copy(fontSize = fontSize, lineHeight = fontSize), color = Color.White, maxLines = 1)
    }
}

/** Resmi olmayanların rengi: aynı ad her yerde aynı renkte. Hepsinin üstünde beyaz harf okunur. */
private val AVATAR_TONES = listOf(0xFF2F6BFF, 0xFF1A8F58, 0xFFD7263D, 0xFF7B4DFF, 0xFFB96A00, 0xFF0B8793, 0xFFD13C72, 0xFF56657A).map { Color(it) }

/** [beside]: yanında duran kişi; ikisine aynı renk düşerse bu kişininki bir yana kayar. */
internal fun avatarTone(name: String, beside: String? = null): Color {
    fun slot(s: String) = (foldForSearch(s).hashCode() and 0x7fffffff) % AVATAR_TONES.size
    val i = slot(name)
    return AVATAR_TONES[if (beside != null && slot(beside) == i) (i + 3) % AVATAR_TONES.size else i]
}

/** "Mert Yılmaz" → "MY", "Ada" → "A", "@ada.k" → "AK". */
internal fun initialsOf(name: String): String {
    val words = name.split(' ', '.', '_', '-').map { w -> w.filter { it.isLetterOrDigit() } }.filter { it.isNotEmpty() }
    val letters = when (words.size) { 0 -> "?"; 1 -> words[0].take(1); else -> words.first().take(1) + words.last().take(1) }
    return letters.uppercase(java.util.Locale("tr"))
}

// ============================================================ liste içi arama

/** Türkçe harfleri ve aksanları sadeleştirir: "Aşk Şarkısı" → "ask sarkisi". */
fun foldForSearch(s: String): String {
    val lower = s.lowercase(java.util.Locale("tr"))
        .replace('ı', 'i').replace('ş', 's').replace('ğ', 'g')
        .replace('ü', 'u').replace('ö', 'o').replace('ç', 'c')
    return java.text.Normalizer.normalize(lower, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
}

/** Şarkı adı ya da sanatçıda, sorgudaki tüm kelimeler geçiyorsa eşleşir. */
fun Song.matchesQuery(foldedWords: List<String>): Boolean {
    if (foldedWords.isEmpty()) return true
    val hay = foldForSearch("$title $artist")
    return foldedWords.all { it in hay }
}

fun queryWords(query: String): List<String> =
    foldForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }

/** Yerel liste adında ve açıklamasında tüm arama kelimeleri geçsin. */
fun matchesTextQuery(text: String, foldedWords: List<String>): Boolean {
    if (foldedWords.isEmpty()) return true
    val searchable = foldForSearch(text)
    return foldedWords.all { it in searchable }
}

/** Kütüphane listelerinin üstündeki küçük arama kutusu. */
@Composable
fun ListFilterField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Bu listede ara",
) {
    val c = AdtTheme.colors
    TextInput(
        value = query,
        onValueChange = onQueryChange,
        placeholder = placeholder,
        modifier = modifier,
        style = AdtTheme.type.body,
        leading = { AdtIcon(AdtIcons.Search, null, tint = c.muted, size = 20.dp) },
        trailing = if (query.isNotEmpty()) {
            { IconBtn(AdtIcons.Close, "Aramayı temizle", { onQueryChange("") }, tint = c.muted, size = 36.dp, iconSize = 18.dp) }
        } else null,
    )
}
