package com.alideniz.adtmusic.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.core.DeskClock
import com.alideniz.adtmusic.core.WakePlan
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private const val FACES = 3
private val DATE = DateTimeFormatter.ofPattern("d MMMM EEEE", java.util.Locale("tr"))

/**
 * Masa saati: yana kaydırınca üç görünüm (kapaklı saat, dev saat, sözler). Dokununca düğmeler gelir, sonra kaybolur.
 * [line]: söylenen ve sonraki söz satırı; söz yoksa null.
 */
@Composable
fun DeskClockScreen(
    song: Song?, playing: Boolean, time: ZonedDateTime, alarm: WakePlan?, line: Pair<String, String>?,
    face: Int, controls: Boolean, dim: Boolean,
    onFace: (Int) -> Unit, onTouch: () -> Unit, onPrevious: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit, onClose: () -> Unit,
) {
    val pager = rememberPagerState(face.coerceIn(0, FACES - 1)) { FACES }
    val report by rememberUpdatedState(onFace)
    val touch by rememberUpdatedState(onTouch)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.distinctUntilChanged().drop(1).collect { report(it) } }
    val light by animateFloatAsState(if (dim) 0.62f else 1f, tween(900), label = "deskDim")
    val (dx, dy) = remember(time) { DeskClock.drift(time.hour * 60 + time.minute) }
    val x by animateDpAsState(10.dp * dx, tween(4_000), label = "deskX")
    val y by animateDpAsState(10.dp * dy, tween(4_000), label = "deskY")

    Box(Modifier.fillMaxSize().background(Color.Black).testTag("desk").pointerInput(Unit) { detectTapGestures { touch() } }) {
        HorizontalPager(pager, Modifier.fillMaxSize().graphicsLayer { alpha = light }) { page ->
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp, vertical = 22.dp).offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), y.roundToPx()) }) {
                val wide = maxWidth > maxHeight
                when (page) {
                    0 -> CoverFace(song, playing, time, alarm, wide, maxWidth, maxHeight)
                    1 -> BigFace(song, time, alarm, wide, maxWidth, maxHeight)
                    else -> LyricFace(song, time, line, wide)
                }
            }
        }
        AnimatedVisibility(controls, enter = fadeIn(tween(160)), exit = fadeOut(tween(500))) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                IconBtn(AdtIcons.Close, "Masa saatini kapat", onClose, Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(Color(0xE6222222)), tint = Color.White, size = 48.dp)
                Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (song != null) Row(
                        Modifier.clip(CircleShape).background(Color(0xE6222222)).padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBtn(AdtIcons.Previous, "Önceki", onPrevious, tint = Color.White, size = 52.dp, iconSize = 26.dp)
                        Box(
                            Modifier.padding(horizontal = 6.dp).size(52.dp).clip(CircleShape).background(Color.White).press(label = if (playing) "Duraklat" else "Oynat", onClick = onToggle),
                            contentAlignment = Alignment.Center,
                        ) { AdtIcon(if (playing) AdtIcons.Pause else AdtIcons.Play, if (playing) "Duraklat" else "Oynat", tint = Color.Black, size = 26.dp) }
                        IconBtn(AdtIcons.Next, "Sonraki", onNext, tint = Color.White, size = 52.dp, iconSize = 26.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        repeat(FACES) { i -> Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.35f))) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ görünümler

/** Saat, tarih ve çalan şarkının kapağı. */
@Composable
private fun CoverFace(song: Song?, playing: Boolean, time: ZonedDateTime, alarm: WakePlan?, wide: Boolean, w: Dp, h: Dp) {
    val cover: @Composable (Dp) -> Unit = { size ->
        val fade by animateFloatAsState(if (playing) 1f else 0.45f, tween(500), label = "deskCover")
        LargeCover(song?.thumbnail, Modifier.size(size).graphicsLayer { alpha = fade }, shape = AdtTheme.cardShape, pixels = 720)
    }
    when {
        song == null -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) { ClockRow(time, minOf(w * 0.34f, h * 0.6f)); Under(time, alarm) }
        wide -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            val art = minOf(h * 0.72f, w * 0.36f)
            Column(Modifier.weight(1f)) {
                ClockRow(time, minOf((w - art - 28.dp) / 2.75f, h * 0.55f))
                Under(time, alarm)
            }
            Spacer(Modifier.width(28.dp))
            Column(Modifier.width(art)) { cover(art); Spacer(Modifier.height(12.dp)); SongLines(song) }
        }
        else -> Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(h * 0.05f))
            ClockRow(time, w / 2.75f)
            Under(time, alarm)
            Spacer(Modifier.weight(1f))
            cover(minOf(w, h * 0.42f)); Spacer(Modifier.height(14.dp)); SongLines(song)
            Spacer(Modifier.height(h * 0.16f)) // düğmeler çıkınca şarkının üstüne binmesin
        }
    }
}

/** Ekranı dolduran saat: dakika şarkının renginde. */
@Composable
private fun BigFace(song: Song?, time: ZonedDateTime, alarm: WakePlan?, wide: Boolean, w: Dp, h: Dp) {
    val accent = AdtTheme.colors.accent
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        if (wide) ClockRow(time, minOf(w / 2.7f, h * 0.78f), accent)
        else {
            val size = minOf(w / 1.3f, h * 0.34f)
            // Yazı satırının üst ve alt payı kırpılır: iki satır tek bir saat gibi dursun
            Column(Modifier.clearAndSetSemantics { contentDescription = clock(time) }, verticalArrangement = Arrangement.spacedBy(-size * 0.17f)) {
                Digits("%02d".format(time.hour), size, Color.White)
                Digits("%02d".format(time.minute), size, accent)
            }
            Spacer(Modifier.height(4.dp))
        }
        Under(time, alarm)
        if (song != null) Txt("${song.title} · ${song.artist}", AdtTheme.type.body, color = Color.White.copy(alpha = 0.55f), maxLines = 1, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Söylenen satır büyük, sıradaki soluk. */
@Composable
private fun LyricFace(song: Song?, time: ZonedDateTime, line: Pair<String, String>?, wide: Boolean) {
    val reduce = AdtTheme.reduceMotion
    Column(Modifier.fillMaxSize()) {
        ClockRow(time, if (wide) 44.dp else 56.dp)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            val style = AdtTheme.type.display.copy(fontSize = if (wide) 40.sp else 36.sp, lineHeight = if (wide) 44.sp else 40.sp)
            if (line == null) Txt(
                if (song == null) "Şarkı açınca sözleri burada akar." else "Bu şarkının akan sözü yok.",
                AdtTheme.type.headline, color = Color.White.copy(alpha = 0.55f),
            ) else AnimatedContent(
                line,
                transitionSpec = {
                    if (reduce) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                    else (fadeIn(tween(320)) + slideInVertically(tween(380)) { it / 4 }) togetherWith (fadeOut(tween(200)) + slideOutVertically(tween(300)) { -it / 5 })
                },
                label = "deskLyric",
            ) { (now, next) ->
                Column {
                    Txt(now.ifEmpty { "♪" }, style, color = Color.White, maxLines = 5)
                    if (next.isNotEmpty()) { Spacer(Modifier.height(16.dp)); Txt(next, AdtTheme.type.headline, color = Color.White.copy(alpha = 0.4f), maxLines = 3) }
                }
            }
        }
        if (song != null) SongLines(song)
        if (!wide) Spacer(Modifier.fillMaxHeight(0.12f))
    }
}

// ------------------------------------------------------------------ parçalar

private fun clock(t: ZonedDateTime) = "%02d:%02d".format(java.util.Locale.ROOT, t.hour, t.minute)

/** [size]: rakam yüksekliği (yazı boyutu). Sistem yazı ölçeğinden etkilenmez: ekrana göre hesaplanır. */
@Composable
private fun Digits(text: String, size: Dp, color: Color, modifier: Modifier = Modifier) {
    val sp = with(LocalDensity.current) { size.toSp() }
    BasicText(text, modifier, style = AdtTheme.type.hero.merge(TextStyle(color = color, fontSize = sp, lineHeight = sp * 0.92f, fontFeatureSettings = "tnum")), softWrap = false, maxLines = 1)
}

@Composable
private fun ClockRow(time: ZonedDateTime, size: Dp, minuteColor: Color = Color.White) {
    Row(Modifier.clearAndSetSemantics { contentDescription = clock(time) }) {
        Digits("%02d".format(time.hour), size, Color.White)
        Digits(":", size, Color.White.copy(alpha = 0.55f))
        Digits("%02d".format(time.minute), size, minuteColor)
    }
}

/** Saatin altı: tarih ve kurulu alarm. */
@Composable
private fun Under(time: ZonedDateTime, alarm: WakePlan?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(DATE.format(time), AdtTheme.type.title, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        if (alarm != null) {
            Spacer(Modifier.width(16.dp))
            AdtIcon(AdtIcons.Alarm, "Alarm", tint = AdtTheme.colors.accent, size = 18.dp)
            Spacer(Modifier.width(6.dp))
            Txt(alarm.clock, AdtTheme.type.title, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        }
    }
}

@Composable
private fun SongLines(song: Song) {
    Column {
        Txt(song.title, AdtTheme.type.title, color = Color.White, maxLines = 1)
        Txt(song.artist, AdtTheme.type.caption, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}
