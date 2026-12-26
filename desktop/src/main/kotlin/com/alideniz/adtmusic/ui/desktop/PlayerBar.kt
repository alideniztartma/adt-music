package com.alideniz.adtmusic.ui.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.platform.LocalContext
import com.alideniz.adtmusic.playback.Player
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.PlayingBars
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.screens.PlayPauseIcon
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.launch

/**
 * Masaüstü oynatıcı çubuğu (pencerenin altında, her sayfada):
 * solda şarkı, ortada kontroller ve ilerleme, sağda sözler / sıra / ses.
 */
@Composable
fun PlayerBar(modifier: Modifier = Modifier, wide: Boolean = true) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val desk = LocalDeskUi.current
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    // Konum saniyede 5 kez değişir: burada okunmaz ki bütün çubuk her seferinde yeniden kurulmasın
    val progress = app.player.progress.collectAsState()
    val elapsed by remember { derivedStateOf { mmss(progress.value.position) } }
    val duration by remember { derivedStateOf { progress.value.duration } }
    val liked by app.likedIds.collectAsState()
    val volume by app.player.volume.collectAsState()
    val song = state.current

    Row(
        modifier.fillMaxWidth().height(92.dp).background(c.paper).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ---- sol: çalan şarkı
        Row(Modifier.weight(0.3f).widthIn(min = 200.dp), verticalAlignment = Alignment.CenterVertically) {
            if (song != null) {
                val (src, hovered) = rememberHover()
                Box(
                    Modifier.size(60.dp).hoverable(src).press(label = "Oynatıcıyı aç") { ui.openPlayer() }
                ) {
                    Cover(song.thumbnail, Modifier.size(60.dp), contentDescription = song.title)
                    if (hovered) {
                        Box(Modifier.size(60.dp).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            AdtIcon(AdtIcons.ChevronDown, "Büyüt", Modifier.rotate(180f), tint = Color.White, size = 22.dp)
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.isPlaying) {
                            PlayingBars(c.accent, true, Modifier.padding(end = 8.dp))
                        }
                        Txt(
                            song.title, AdtTheme.type.bodyStrong, maxLines = 1,
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).press(label = song.title) { ui.openPlayer() },
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Txt(
                        song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1,
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).press(label = song.artist) {
                            ui.navigate(Routes.artist(song.artist.substringBefore(",").substringBefore(" & ").trim(), null))
                        },
                    )
                }
                Spacer(Modifier.width(8.dp))
                val isLiked = song.id in liked
                BarIcon(if (isLiked) AdtIcons.HeartFilled else AdtIcons.Heart, if (isLiked) "Beğeniyi kaldır" else "Beğen", tint = if (isLiked) c.accent else c.muted) {
                    app.appScope.launch {
                        app.dao.ensureSong(song)
                        app.dao.setLiked(song.id, if (isLiked) null else System.currentTimeMillis())
                    }
                }
                BarIcon(AdtIcons.More, "Diğer", tint = c.muted) { ui.show(SheetSpec.SongOptions(song)) }
            } else {
                Box(Modifier.size(60.dp).background(c.surface), contentAlignment = Alignment.Center) {
                    AdtIcon(AdtIcons.Note, null, tint = c.faint, size = 26.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Txt("Bir şey çalmıyor", AdtTheme.type.bodyStrong, color = c.muted)
                    Txt("Bir şarkı seç ya da ara", AdtTheme.type.caption, color = c.faint)
                }
            }
        }

        // ---- orta: kontroller + ilerleme
        Column(Modifier.weight(0.4f).widthIn(min = 320.dp, max = 720.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BarIcon(AdtIcons.Shuffle, "Karıştır", tint = if (state.shuffle) c.accent else c.muted, enabled = song != null) { app.player.toggleShuffle() }
                BarIcon(AdtIcons.Previous, "Önceki", enabled = song != null, iconSize = 22.dp) { app.player.previous() }
                val (src, hovered) = rememberHover()
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (hovered && song != null) c.accent else c.ink)
                        .hoverable(src)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .press(enabled = song != null, label = if (state.isPlaying) "Duraklat" else "Çal") { app.player.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    PlayPauseIcon(state.isPlaying, if (hovered && song != null) c.onAccent else c.paper, 22.dp)
                }
                BarIcon(AdtIcons.Next, "Sonraki", enabled = song != null, iconSize = 22.dp) { app.player.next() }
                BarIcon(
                    if (state.repeatMode == Player.REPEAT_MODE_ONE) AdtIcons.RepeatOne else AdtIcons.Repeat,
                    "Tekrarla",
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) c.accent else c.muted,
                    enabled = song != null,
                ) { app.player.cycleRepeat() }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(elapsed, AdtTheme.type.caption, color = c.muted, align = TextAlign.End, modifier = Modifier.width(52.dp))
                Spacer(Modifier.width(10.dp))
                DeskSlider(
                    value = { progress.value.fraction },
                    onCommit = { f -> if (duration > 0) app.player.seekTo((f * duration).toLong()) },
                    onScroll = { d -> if (duration > 0) app.player.seekBy(if (d > 0) 5_000 else -5_000) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Txt(mmss(duration), AdtTheme.type.caption, color = c.muted, modifier = Modifier.width(52.dp))
            }
        }

        // ---- sağ: sözler, sıra, hız, zamanlayıcı, ses
        Row(
            Modifier.weight(0.3f).widthIn(min = 200.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.speed != 1f || state.semitones != 0f) {
                Txt(
                    "${"%.2f".format(state.speed).trimEnd('0').trimEnd(',', '.')}×", AdtTheme.type.label, color = c.accent,
                    modifier = Modifier.press(label = "Hız") { ui.show(SheetSpec.Speed) }.padding(horizontal = 6.dp),
                )
            }
            BarIcon(AdtIcons.Lyrics, "Sözler", tint = if (desk.panel == SidePanel.LYRICS) c.accent else c.muted) { desk.toggle(SidePanel.LYRICS) }
            BarIcon(AdtIcons.Queue, "Sıra", tint = if (desk.panel == SidePanel.QUEUE) c.accent else c.muted) { desk.toggle(SidePanel.QUEUE) }
            BarIcon(AdtIcons.Speed, "Hız ve ton", tint = c.muted) { ui.show(SheetSpec.Speed) }
            BarIcon(AdtIcons.Moon, "Uyku zamanlayıcısı", tint = c.muted) { ui.show(SheetSpec.SleepTimer) }
            Spacer(Modifier.width(4.dp))
            var lastVolume = remember1(volume)
            BarIcon(if (volume <= 0.01f) AdtIcons.VolumeLow else AdtIcons.Volume, if (volume <= 0.01f) "Sesi aç" else "Sessiz", tint = c.muted) {
                if (volume > 0.01f) { lastVolume.value = volume; app.player.setVolume(0f) } else app.player.setVolume(lastVolume.value.coerceAtLeast(0.3f))
            }
            DeskSlider(
                value = { volume },
                onCommit = { app.player.setVolume(it) },
                onChange = { app.player.setVolume(it) },
                onScroll = { d -> app.player.setVolume((volume + if (d > 0) 0.05f else -0.05f).coerceIn(0f, 1f)) },
                modifier = Modifier.width(104.dp),
            )
            Spacer(Modifier.width(6.dp))
            if (wide) BarIcon(AdtIcons.MiniWindow, "Küçük pencere (Ctrl+M)", tint = c.muted, enabled = song != null) { MiniWindow.open = true }
            BarIcon(AdtIcons.Album, "Tam ekran oynatıcı", tint = c.muted, enabled = song != null) { ui.openPlayer() }
        }
    }
}

/** Basit hatırlanan kutu (sesi kapatmadan önceki düzey). */
@Composable
private fun remember1(initial: Float): androidx.compose.runtime.MutableState<Float> =
    androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(if (initial > 0.01f) initial else 0.7f) }

@Composable
fun BarIcon(
    icon: ImageVector,
    desc: String,
    tint: Color = AdtTheme.colors.ink,
    enabled: Boolean = true,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    onClick: () -> Unit,
) {
    val c = AdtTheme.colors
    val (src, hovered) = rememberHover()
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (hovered && enabled) c.surface else Color.Transparent)
            .hoverable(src)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .press(enabled = enabled, label = desc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val t = when {
            !enabled -> tint.copy(alpha = 0.3f)
            hovered && tint == c.muted -> c.ink
            else -> tint
        }
        AdtIcon(icon, desc, tint = t, size = iconSize)
    }
}
