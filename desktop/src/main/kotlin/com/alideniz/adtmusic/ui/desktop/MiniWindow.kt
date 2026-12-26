package com.alideniz.adtmusic.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.DeskTheme
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.DeskWindow
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.launch

private const val WIDTH = 392
private const val HEIGHT = 124

/** Pencere sisteminin birimiyle boy (küsuratlı ölçekte daha büyük). */
private fun win(v: Int) = (v * DeskWindow.extraScale).toInt()

/** Küçük pencere: başka işle uğraşırken hep üstte duran oynatıcı. Açıkken ana pencere gizlenir ve hiç çizilmez. */
object MiniWindow {
    var open by mutableStateOf(false)

    /** Son bırakılan yer; o ekran artık yoksa (monitör çıkarıldıysa) ana ekranın sağ altı. */
    internal fun position(s: Settings): WindowPosition {
        val env = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
        val x = s.miniWindowX.value
        val y = s.miniWindowY.value
        if (x >= 0 && y >= 0 && env.screenDevices.any { it.defaultConfiguration.bounds.contains(x + win(WIDTH) / 2, y + win(HEIGHT) / 2) }) {
            return WindowPosition(x.dp, y.dp)
        }
        val area = env.maximumWindowBounds
        return WindowPosition((area.x + area.width - win(WIDTH + 24)).dp, (area.y + area.height - win(HEIGHT + 24)).dp)
    }
}

@Composable
fun MiniWindow(container: AppContainer) {
    val player = container.player
    val state = rememberWindowState(size = DpSize(win(WIDTH).dp, win(HEIGHT).dp), position = remember { MiniWindow.position(container.settings) })
    val play by player.state.collectAsState()
    val song = play.current
    LaunchedEffect(song == null) { if (song == null) MiniWindow.open = false }
    Window(
        onCloseRequest = { MiniWindow.open = false },
        state = state,
        title = "ADT Music",
        icon = painterResource("icon.png"),
        undecorated = true,
        resizable = false,
        alwaysOnTop = true,
        onPreviewKeyEvent = { e ->
            if (e.type != KeyEventType.KeyDown) return@Window false
            when {
                e.key == Key.Escape || (e.isCtrlPressed && e.key == Key.M) -> { MiniWindow.open = false; true }
                e.key == Key.Spacebar || e.key == Key.MediaPlayPause -> { player.togglePlay(); true }
                e.key == Key.MediaNext || (e.isCtrlPressed && e.key == Key.DirectionRight) -> { player.next(); true }
                e.key == Key.MediaPrevious || (e.isCtrlPressed && e.key == Key.DirectionLeft) -> { player.previous(); true }
                e.key == Key.DirectionUp -> { player.setVolume(player.volume.value + 0.05f); true }
                e.key == Key.DirectionDown -> { player.setVolume(player.volume.value - 0.05f); true }
                else -> false
            }
        },
    ) {
        DisposableEffect(Unit) {
            onDispose {
                (state.position as? WindowPosition.Absolute)?.let {
                    container.settings.miniWindowX.set(it.x.value.toInt().coerceAtLeast(0))
                    container.settings.miniWindowY.set(it.y.value.toInt().coerceAtLeast(0))
                }
            }
        }
        DeskTheme(container) {
            val c = AdtTheme.colors
            Row(Modifier.fillMaxSize().background(c.paper).border(1.dp, c.line)) {
                if (song != null) {
                    WindowDraggableArea { Cover(song.thumbnail, Modifier.size(HEIGHT.dp), contentDescription = song.title) }
                    Column(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WindowDraggableArea(Modifier.weight(1f)) {
                                Column(Modifier.fillMaxWidth()) {
                                    Txt(song.title, AdtTheme.type.bodyStrong, maxLines = 1)
                                    Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                                }
                            }
                            BarIcon(AdtIcons.Expand, "Büyük pencere (Esc)", tint = c.muted, size = 32.dp, iconSize = 16.dp) { MiniWindow.open = false }
                        }
                        Spacer(Modifier.weight(1f))
                        MiniControls(container, song, play.isPlaying)
                        Spacer(Modifier.weight(1f))
                        MiniProgress(container)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniControls(container: AppContainer, song: Song, playing: Boolean) {
    val c = AdtTheme.colors
    val player = container.player
    val likedIds by container.likedIds.collectAsState()
    val liked = song.id in likedIds
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BarIcon(AdtIcons.Previous, "Önceki", size = 34.dp, iconSize = 19.dp) { player.previous() }
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(c.ink).pointerHoverIcon(PointerIcon.Hand)
                .press(label = if (playing) "Duraklat" else "Çal") { player.togglePlay() },
            contentAlignment = Alignment.Center,
        ) { com.alideniz.adtmusic.ui.screens.PlayPauseIcon(playing, c.paper, 18.dp) }
        BarIcon(AdtIcons.Next, "Sonraki", size = 34.dp, iconSize = 19.dp) { player.next() }
        Spacer(Modifier.weight(1f))
        BarIcon(
            if (liked) AdtIcons.HeartFilled else AdtIcons.Heart, if (liked) "Beğeniyi kaldır" else "Beğen",
            tint = if (liked) c.accent else c.muted, size = 34.dp, iconSize = 18.dp,
        ) {
            container.appScope.launch {
                container.dao.ensureSong(song)
                container.dao.setLiked(song.id, if (liked) null else System.currentTimeMillis())
            }
        }
    }
}

@Composable
private fun MiniProgress(container: AppContainer) {
    val c = AdtTheme.colors
    val player = container.player
    val progress = player.progress.collectAsState()
    val left by remember { derivedStateOf { progress.value.let { mmss((it.duration - it.position).coerceAtLeast(0)) } } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        DeskSlider(
            value = { progress.value.fraction },
            onCommit = { f -> progress.value.duration.let { if (it > 0) player.seekTo((f * it).toLong()) } },
            onScroll = { d -> player.setVolume((player.volume.value + if (d > 0) 0.05f else -0.05f).coerceIn(0f, 1f)) },
            modifier = Modifier.weight(1f),
        )
        Txt("-$left", AdtTheme.type.caption, color = c.muted, align = TextAlign.End, modifier = Modifier.width(46.dp).padding(end = 4.dp))
    }
}
