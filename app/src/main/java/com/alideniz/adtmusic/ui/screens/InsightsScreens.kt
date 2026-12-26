package com.alideniz.adtmusic.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Badge
import com.alideniz.adtmusic.data.Compatibility
import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Streak
import com.alideniz.adtmusic.data.Weekly
import com.alideniz.adtmusic.playback.DlState
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareText
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ ana sayfa kartları

/** Ana sayfadaki küçük seri rozeti: "🔥 5". */
@Composable
fun StreakChip(streak: Streak, onClick: () -> Unit) {
    if (streak.current <= 0) return
    val c = AdtTheme.colors
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (streak.listenedToday) c.accent else c.surface)
            .press(label = "Dinleme serisi", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt("🔥 ${streak.current}", AdtTheme.type.bodyStrong, color = if (streak.listenedToday) c.onAccent else c.ink)
    }
}

/** "Bu hafta" özeti. */
@Composable
fun WeeklyCard(w: Weekly, onClick: () -> Unit) {
    val c = AdtTheme.colors
    val diff = if (w.previousMinutes > 0) ((w.minutes - w.previousMinutes) * 100 / w.previousMinutes).toInt() else null
    Row(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(AdtTheme.shape)
            .background(c.surface)
            .press(label = "Haftalık özet", onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt("SON 7 GÜN", AdtTheme.type.label, color = c.accent)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Txt("${w.minutes}", AdtTheme.type.display)
                Spacer(Modifier.width(6.dp))
                Txt("dakika", AdtTheme.type.bodyStrong, modifier = Modifier.padding(bottom = 6.dp))
            }
            Txt(
                listOfNotNull(
                    diff?.let { when { it > 0 -> "geçen haftadan %$it fazla ↑"; it < 0 -> "geçen haftadan %${-it} az ↓"; else -> "geçen haftayla aynı" } },
                    "${w.distinctSongs} şarkı",
                ).joinToString(" · "),
                AdtTheme.type.caption, color = c.muted,
            )
            w.topArtist?.let { Txt("Haftanın sanatçısı: ${it.first}", AdtTheme.type.caption, color = c.muted, maxLines = 1) }
        }
        w.topSong?.let { (song, _) ->
            Spacer(Modifier.width(12.dp))
            Cover(song.thumbnail, Modifier.size(72.dp))
        }
    }
}

// ------------------------------------------------------------------ rozetler ve seri

@Composable
fun BadgesScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val data by produceState<Pair<Streak, List<Badge>>?>(null) {
        val done = app.downloads.states.value.count { it.value.state == DlState.DONE }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            Insights.streak(app.dao.historySince(0)) to Insights.badges(app.dao, done)
        }
        app.checkBadges(announce = false)
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenHeader("Rozetler", "Dinledikçe kazanılır", onBack = { ui.back() }) }
        val d = data
        if (d == null) {
            item { LoadingBlock() }
        } else {
            val (streak, badges) = d
            item {
                Row(
                    Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .clip(AdtTheme.shape)
                        .background(c.ink)
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Txt("DİNLEME SERİSİ", AdtTheme.type.label, color = c.accent)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Txt("${streak.current}", AdtTheme.type.hero.copy(fontSize = 64.sp), color = c.paper)
                            Spacer(Modifier.width(8.dp))
                            Txt("gün", AdtTheme.type.title, color = c.paper, modifier = Modifier.padding(bottom = 10.dp))
                        }
                        Txt(
                            if (streak.listenedToday) "Bugünkü dinlemeni yaptın ✓" else "Seriyi korumak için bugün bir şarkı dinle!",
                            AdtTheme.type.caption, color = c.paper.copy(alpha = 0.75f),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Txt("EN UZUN", AdtTheme.type.label, color = c.paper.copy(alpha = 0.6f))
                        Txt("${streak.longest} gün", AdtTheme.type.headline, color = c.paper)
                        Spacer(Modifier.height(6.dp))
                        Txt("TOPLAM", AdtTheme.type.label, color = c.paper.copy(alpha = 0.6f))
                        Txt("${streak.totalDays} gün", AdtTheme.type.headline, color = c.paper)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Txt(
                    "${badges.count { it.unlocked }} / ${badges.size} rozet kazandın",
                    AdtTheme.type.title, modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(10.dp))
            }
            val pairs = badges.sortedByDescending { it.unlocked }.chunked(2)
            itemsIndexed(pairs) { _, pair ->
                Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { b -> BadgeCard(b, Modifier.weight(1f).fillMaxHeight()) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

@Composable
private fun BadgeCard(b: Badge, modifier: Modifier) {
    val c = AdtTheme.colors
    Column(
        modifier
            .clip(AdtTheme.shape)
            .background(if (b.unlocked) c.accent.copy(alpha = 0.14f) else c.surface)
            .padding(14.dp)
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(if (b.unlocked) c.accent else c.line),
            contentAlignment = Alignment.Center,
        ) {
            Txt(b.icon, AdtTheme.type.headline.copy(fontSize = 22.sp), color = if (b.unlocked) c.onAccent else c.faint)
        }
        Spacer(Modifier.height(10.dp))
        Txt(b.title, AdtTheme.type.bodyStrong, color = if (b.unlocked) c.ink else c.muted)
        Txt(b.description, AdtTheme.type.caption, color = c.muted, maxLines = 2)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).clip(AdtTheme.smallShape).background(c.line)) {
            Box(Modifier.fillMaxWidth(b.progress).height(4.dp).clip(AdtTheme.smallShape).background(if (b.unlocked) c.accent else c.ink))
        }
        Spacer(Modifier.height(4.dp))
        Txt(if (b.unlocked) "Kazanıldı ✓" else "${minOf(b.value, b.goal)} / ${b.goal}", AdtTheme.type.caption, color = if (b.unlocked) c.accent else c.faint)
    }
}
