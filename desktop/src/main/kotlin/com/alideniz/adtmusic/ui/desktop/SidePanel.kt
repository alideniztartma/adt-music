package com.alideniz.adtmusic.ui.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.platform.LocalContext
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.PlayingBars
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.screens.LyricsPane
import com.alideniz.adtmusic.ui.theme.AdtTheme

/** Sağ panel: çalma sırası ya da canlı sözler. */
@Composable
fun SidePanelView(panel: SidePanel, modifier: Modifier = Modifier) {
    val desk = LocalDeskUi.current
    val c = AdtTheme.colors
    Column(modifier.fillMaxHeight().background(c.paper)) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelTab("Sıra", panel == SidePanel.QUEUE) { desk.panel = SidePanel.QUEUE }
            Spacer(Modifier.width(18.dp))
            PanelTab("Sözler", panel == SidePanel.LYRICS) { desk.panel = SidePanel.LYRICS }
            Spacer(Modifier.weight(1f))
            BarIcon(AdtIcons.Close, "Paneli kapat", tint = c.muted) { desk.panel = null }
        }
        Line()
        when (panel) {
            SidePanel.QUEUE -> QueuePanel()
            SidePanel.LYRICS -> LyricsPanel()
        }
    }
}

@Composable
private fun PanelTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Column(Modifier.press(label = label, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(label.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = if (selected) c.ink else c.faint)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(22.dp).height(3.dp).background(if (selected) c.accent else Color.Transparent))
    }
}

@Composable
private fun QueuePanel() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    val list = rememberLazyListState()
    LaunchedEffect(state.current?.id) {
        if (state.queue.isNotEmpty()) runCatching { list.animateScrollToItem(0) }
    }
    if (state.queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MessageBlock("Sıra boş", "Bir şarkı, albüm ya da liste çalınca burada görünür.", icon = AdtIcons.Queue)
        }
        return
    }
    val upcoming = state.queue.withIndex().drop(state.index + 1)
    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
        item {
            PanelLabel("Şimdi çalıyor")
            state.current?.let { QueueRow(it, state.index, current = true, playing = state.isPlaying) }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                PanelLabel("Sıradaki · ${upcoming.size}", Modifier.weight(1f))
                if (upcoming.isNotEmpty()) {
                    Txt(
                        "TEMİZLE", AdtTheme.type.label, color = c.faint,
                        modifier = Modifier.press(label = "Sırayı temizle") {
                            ui.show(SheetSpec.Confirm("Sıra temizlensin mi?", "Çalan şarkıdan sonraki ${upcoming.size} şarkı sıradan çıkar.", "Temizle") { app.player.clearUpcoming() })
                        }.padding(8.dp),
                    )
                }
            }
        }
        itemsIndexed(upcoming, key = { _, v -> "${v.index}-${v.value.id}" }) { _, v ->
            QueueRow(v.value, v.index, current = false, playing = false)
        }
        if (upcoming.isEmpty()) {
            item {
                Txt(
                    "Sırada başka şarkı yok. Otomatik radyo açıksa benzer şarkılar eklenecek.",
                    AdtTheme.type.caption, color = c.faint, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun PanelLabel(text: String, modifier: Modifier = Modifier) {
    Txt(
        text.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = AdtTheme.colors.faint,
        modifier = modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun QueueRow(song: Song, index: Int, current: Boolean, playing: Boolean) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val (src, hovered) = rememberHover()
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .hoverable(src)
            .hoverSurface(selected = current)
            .press(label = song.title, onLongClick = { ui.show(SheetSpec.SongOptions(song, queueIndex = index)) }) {
                if (!current) app.player.skipTo(index) else app.player.togglePlay()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp)) {
            Cover(song.thumbnail, Modifier.size(42.dp))
            if (current) {
                Box(Modifier.size(42.dp).background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                    PlayingBars(Color.White, playing)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(song.title, AdtTheme.type.bodyStrong, color = if (current) c.accent else c.ink, maxLines = 1)
            Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
        }
        AnimatedVisibility(hovered, enter = fadeIn(), exit = fadeOut()) {
            Row {
                BarIcon(AdtIcons.More, "Seçenekler", tint = c.muted, size = 32.dp, iconSize = 17.dp) {
                    ui.show(SheetSpec.SongOptions(song, queueIndex = index))
                }
                if (!current) {
                    BarIcon(AdtIcons.Close, "Sıradan çıkar", tint = c.muted, size = 32.dp, iconSize = 17.dp) { app.player.removeAt(index) }
                }
            }
        }
    }
}

@Composable
private fun LyricsPanel() {
    val app = LocalContext.current.container
    val state by app.player.state.collectAsState()
    val progress by app.player.progress.collectAsState()
    val song = state.current
    if (song == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MessageBlock("Sözler", "Bir şarkı çalınca sözleri burada akar.", icon = AdtIcons.Lyrics)
        }
        return
    }
    // Panel dar: sözler tam ekran oynatıcıdakinden küçük ve iki yanda boşlukla
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * 0.72f)
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 22.dp).padding(top = 4.dp)) {
            LyricsPane(song, progress, Modifier.fillMaxSize())
        }
    }
}
