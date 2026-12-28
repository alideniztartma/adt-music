package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareSong
import kotlinx.coroutines.launch

private enum class ShareLook(val label: String) { COLOR("Kapağın rengi"), DARK("Koyu"), LIGHT("Açık") }

/** Hikâye ölçüsü (9:16); ekranda küçük görünür, paylaşılan görsel tam bu ölçüde çizilir. */
private const val STORY_W = 1080
private const val STORY_H = 1920
/** Kartın içi bu genişliğe göre tasarlandı; ekrandaki küçük hâli orantılı daralır. */
private const val DESIGN_W = 360f

/** Şarkıyı hikâyeye uygun bir görsel ya da bağlantı olarak paylaşma. */
@Composable
fun ShareSongContent(spec: SheetSpec.ShareSong, ui: AppUi) {
    val context = LocalContext.current
    val app = context.container
    val scope = rememberCoroutineScope()
    val song = spec.song
    val layer = rememberGraphicsLayer()
    var look by remember { mutableStateOf(ShareLook.COLOR) }
    var busy by remember { mutableStateOf(false) }

    Txt("Şarkıyı paylaş", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current
            val width = 206.dp
            val k = width.value / DESIGN_W
            Box(Modifier.shadow(14.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).width(width).aspectRatio(9f / 16f).testTag("share-card")) {
                Box(
                    Modifier.fillMaxSize().drawWithContent {
                        val up = STORY_W / size.width
                        layer.record(size = IntSize(STORY_W, STORY_H)) {
                            scale(up, up, pivot = androidx.compose.ui.geometry.Offset.Zero) { this@drawWithContent.drawContent() }
                        }
                        scale(1f / up, 1f / up, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawLayer(layer) }
                    }
                ) {
                    CompositionLocalProvider(LocalDensity provides Density(density.density * k, 1f)) { StoryCard(song, look) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            ShareLook.entries.forEach { l -> Chip(l.label, l == look, { look = l }) }
        }
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Görsel olarak paylaş", {
                if (!busy) {
                    busy = true
                    scope.launch {
                        runCatching {
                            shareBitmap(
                                context, layer.toImageBitmap().asAndroidBitmap(), name = "adt-sarki",
                                text = "${song.title} · ${song.artist}\n${song.watchUrl}", title = "Şarkıyı paylaş",
                            )
                        }.onFailure { app.toast("Görsel oluşturulamadı") }
                        busy = false
                    }
                }
            }, Modifier.fillMaxWidth(), icon = AdtIcons.Share, style = BtnStyle.ACCENT)
            Btn("Bağlantı olarak paylaş", { shareSong(context, song); ui.dismiss() }, Modifier.fillMaxWidth(), icon = AdtIcons.Link, style = BtnStyle.OUTLINE)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StoryCard(song: Song, look: ShareLook) {
    val c = AdtTheme.colors
    val ink = if (look == ShareLook.LIGHT) Color(0xFF111111) else Color.White
    Box(Modifier.fillMaxSize().background(if (look == ShareLook.LIGHT) Color(0xFFF4F2EE) else Color(0xFF111111))) {
        if (look == ShareLook.COLOR) MeshBackground(song.thumbnail, Color.Black.copy(alpha = 0.22f), running = false)
        Column(Modifier.fillMaxSize().padding(horizontal = 34.dp, vertical = 58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("ŞU AN DİNLİYORUM", AdtTheme.type.label.copy(fontSize = 13.sp), color = ink.copy(alpha = 0.75f))
            Spacer(Modifier.weight(1f))
            LargeCover(song.thumbnail, Modifier.fillMaxWidth().aspectRatio(1f).shadow(24.dp, RoundedCornerShape(20.dp)), shape = RoundedCornerShape(20.dp), pixels = 900)
            Spacer(Modifier.height(28.dp))
            val big = when { song.title.length > 40 -> 24.sp; song.title.length > 20 -> 29.sp; else -> 36.sp }
            Txt(
                song.title, AdtTheme.type.hero.copy(fontSize = big, lineHeight = big * 1.08f, fontWeight = FontWeight.ExtraBold),
                color = ink, maxLines = 3, align = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Txt(song.artist, AdtTheme.type.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = ink.copy(alpha = 0.72f), maxLines = 2, align = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(if (look == ShareLook.COLOR) ink else c.accent), contentAlignment = Alignment.Center) {
                    AdtIcon(AdtIcons.Note, null, tint = if (look == ShareLook.COLOR) Color(0xFF111111) else c.onAccent, size = 15.dp)
                }
                Spacer(Modifier.width(9.dp))
                Txt("ADT MUSIC", AdtTheme.type.label.copy(fontSize = 13.sp), color = ink)
            }
        }
    }
}
