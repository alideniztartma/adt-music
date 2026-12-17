package com.alideniz.adtmusic.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.platform.LocalContext
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.screens.LyricsPane
import com.alideniz.adtmusic.ui.screens.PlayerScreen
import com.alideniz.adtmusic.ui.theme.AdtTheme

/**
 * Masaüstü "şimdi çalıyor" görünümü. Geniş pencerede iki sütun: solda telefondaki oynatıcı
 * (seçili stil, araç çubuğu, yorumlar, anılar — hepsi aynen) dar bir sütunda, sağda kapaktan
 * bulanık arka plan üstünde büyük canlı sözler. Dar pencerede yalnızca oynatıcı.
 */
@Composable
fun NowPlaying() {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    val progress by app.player.progress.collectAsState()
    val song = state.current ?: return

    BoxWithConstraints(Modifier.fillMaxSize().background(c.paper)) {
        if (maxWidth < 1000.dp) {
            PlayerScreen()
            return@BoxWithConstraints
        }
        val leftWidth = (maxWidth * 0.38f).coerceIn(440.dp, 560.dp)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(leftWidth).fillMaxHeight()) {
                PlayerScreen()
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                // Kapaktan bulanık zemin
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(90.dp),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.78f)))
                    )
                )
                Column(Modifier.fillMaxSize().padding(horizontal = 56.dp)) {
                    Spacer(Modifier.height(36.dp))
                    Txt("SÖZLER", AdtTheme.type.label, color = Color.White.copy(alpha = 0.6f))
                    Spacer(Modifier.height(4.dp))
                    Txt(song.title, AdtTheme.type.headline, color = Color.White, maxLines = 1)
                    Spacer(Modifier.height(12.dp))
                    // Sözler koyu zeminde açık renk okunur
                    val dark = com.alideniz.adtmusic.ui.theme.darkAdtColors(c.accent)
                    CompositionLocalProvider(com.alideniz.adtmusic.ui.theme.LocalAdtColors provides dark.copy(paper = Color.Transparent)) {
                        Box(Modifier.weight(1f).fillMaxWidth().widthIn(max = 900.dp), contentAlignment = Alignment.TopStart) {
                            LyricsPane(song, progress, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}
