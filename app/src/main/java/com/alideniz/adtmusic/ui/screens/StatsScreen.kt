package com.alideniz.adtmusic.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.ListeningStats
import com.alideniz.adtmusic.data.StatBar
import com.alideniz.adtmusic.data.StatsPeriod
import com.alideniz.adtmusic.data.computeStats
import com.alideniz.adtmusic.data.statsSince
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.pressRow
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatListenTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class StatsView(val period: StatsPeriod, val stats: ListeningStats?)

/** Dinleme istatistikleri: dönem seç, günlere dokunup bak. Hepsi cihazdaki geçmişten hesaplanır. */
@Composable
fun StatsScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    val plays by remember { app.dao.totalPlays() }.collectAsState(initial = -1)
    // Dönem değişirken eski görünüm durur, sayfa bir an boşalmaz
    val view by produceState<StatsView?>(null, period, plays) {
        val p = period
        val rows = app.dao.historySince(statsSince(p))
        value = StatsView(p, withContext(Dispatchers.Default) { computeStats(rows, p) })
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "bas") {
            ScreenHeader("İstatistikler", "Tamamen cihazında hesaplanır", onBack = { ui.back() })
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsPeriod.entries.forEach { p -> Chip(p.label, p == period, { period = p }) }
            }
            Spacer(Modifier.height(16.dp))
        }
        val v = view
        val s = v?.stats
        if (v == null) { item(key = "bekle") { SkeletonRows(6) }; return@LazyColumn }
        if (s == null) {
            item(key = "bos") {
                MessageBlock(
                    if (plays > 0) "Bu dönemde dinleme yok" else "Henüz veri yok",
                    if (plays > 0) "Daha uzun bir dönem seç ya da biraz müzik aç." else "Biraz müzik dinle, istatistiklerin burada oluşsun.",
                    icon = AdtIcons.Stats,
                )
            }
            return@LazyColumn
        }
        item(key = "grafik") {
            Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.surface).padding(18.dp)) {
                Txt(formatListenTime(s.totalMs), AdtTheme.type.display)
                Txt("Günde ortalama ${formatListenTime(s.dailyMs)}", AdtTheme.type.caption, color = c.muted)
                comparison(s, v.period)?.let { Txt(it, AdtTheme.type.caption, color = c.muted) }
                Spacer(Modifier.height(20.dp))
                BarChart(s.bars, v.period, "dinleme yok") { formatListenTime(it) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(s.plays.toString(), "çalma", Modifier.weight(1f))
                StatTile(s.songCount.toString(), "şarkı", Modifier.weight(1f))
                StatTile(s.artistCount.toString(), "sanatçı", Modifier.weight(1f))
            }
        }
        s.peakHour?.let { peak ->
            item(key = "saat") {
                Spacer(Modifier.height(28.dp))
                SectionTitle("Günün saatleri")
                Spacer(Modifier.height(4.dp))
                Txt(
                    "En çok %02d:00 ile %02d:00 arasında dinliyorsun.".format(peak, (peak + 3) % 24),
                    AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(14.dp))
                HourStrip(s.hours, peak, Modifier.padding(horizontal = 20.dp))
            }
        }
        if (s.topArtists.isNotEmpty()) {
            item(key = "sb") { Spacer(Modifier.height(28.dp)); SectionTitle("En çok dinlediğin sanatçılar"); Spacer(Modifier.height(8.dp)) }
            val max = s.topArtists.maxOf { it.plays }.coerceAtLeast(1)
            itemsIndexed(s.topArtists, key = { _, a -> "a-${a.name}" }) { i, a ->
                Column(
                    Modifier.fillMaxWidth().pressRow(label = "${a.name}, ${a.plays} çalma") { ui.navigate(Routes.artist(a.name, null)) }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt("%02d".format(i + 1), AdtTheme.type.caption, color = c.faint, modifier = Modifier.width(30.dp))
                        Txt(a.name, AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f), maxLines = 1)
                        Txt("${a.plays} çalma", AdtTheme.type.caption, color = c.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.padding(start = 30.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.surface)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(a.plays.toFloat() / max).clip(RoundedCornerShape(3.dp)).background(if (i == 0) c.accent else c.ink))
                    }
                }
            }
        }
        val songs = s.topSongs.map { it.song }
        item(key = "ss") { Spacer(Modifier.height(28.dp)); SectionTitle("En çok dinlediğin şarkılar", action = "Çal", onAction = { app.player.play(songs) }); Spacer(Modifier.height(8.dp)) }
        itemsIndexed(songs, key = { _, x -> "ts-${x.id}" }) { i, x ->
            SongRow(song = x, onClick = { app.player.play(songs, i) }, onMore = { ui.show(SheetSpec.SongOptions(x)) }, index = i + 1)
        }
        item(key = "son") { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

private fun comparison(s: ListeningStats, period: StatsPeriod): String? {
    val diff = s.totalMs - (s.previousMs ?: return null)
    val span = if (period == StatsPeriod.WEEK) "Önceki 7 günle" else "Önceki 30 günle"
    val than = if (period == StatsPeriod.WEEK) "Önceki 7 günden" else "Önceki 30 günden"
    return when {
        kotlin.math.abs(diff) < 60_000 -> "$span aynı"
        diff > 0 -> "$than ${formatListenTime(diff)} fazla"
        else -> "$than ${formatListenTime(-diff)} az"
    }
}

/** Günlük ya da aylık sütunlar. Bir sütuna dokununca o günün değeri üstte yazar. [period] değişince seçim sona döner. */
@Composable
internal fun BarChart(bars: List<StatBar>, period: Any, empty: String, format: (Long) -> String) {
    val c = AdtTheme.colors
    var selected by remember(period) { mutableIntStateOf(bars.lastIndex) }
    val at = selected.coerceIn(0, bars.lastIndex)
    val max = bars.maxOf { it.ms }.coerceAtLeast(1)
    val reduce = AdtTheme.reduceMotion
    val grow = remember(period) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(period) { grow.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(bars[at].title, AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f))
        Txt(if (bars[at].ms > 0) format(bars[at].ms) else empty, AdtTheme.type.bodyStrong, color = if (bars[at].ms > 0) c.ink else c.muted)
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth().height(132.dp)) {
        bars.forEachIndexed { i, b ->
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .semantics { contentDescription = "${b.title}: ${format(b.ms)}" }
                    .clickable(remember { MutableInteractionSource() }, indication = null) { selected = i }
                    .padding(horizontal = if (bars.size > 14) 1.dp else 4.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val share = b.ms.toFloat() / max
                Box(
                    Modifier.widthIn(max = 26.dp).fillMaxWidth()
                        // Boş gün de görünsün: tabanda ince çizgi
                        .then(if (b.ms > 0) Modifier.fillMaxHeight(share.coerceAtLeast(0.03f)) else Modifier.height(2.dp))
                        .graphicsLayer { transformOrigin = TransformOrigin(0.5f, 1f); scaleY = grow.value }
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (b.ms <= 0) c.faint.copy(alpha = 0.4f) else if (i == at) c.accent else c.ink.copy(alpha = 0.82f))
                )
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        bars.forEachIndexed { i, b ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                // Dar sütunda sayı sığmaz: yazı sütunun iki yanına taşar
                if (b.label.isNotEmpty()) Txt(
                    b.label, AdtTheme.type.caption, color = if (i == at) c.ink else c.muted, maxLines = 1,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

/** 24 saat, yan yana ince sütunlar; en yoğun üç saat vurgu renginde. */
@Composable
private fun HourStrip(hours: List<Long>, peak: Int, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val max = hours.max().coerceAtLeast(1)
    val hot = (0..2).map { (peak + it) % 24 }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "Saatlere göre dinleme" }) {
        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            hours.forEachIndexed { h, ms ->
                Box(
                    Modifier.weight(1f)
                        .then(if (ms > 0) Modifier.fillMaxHeight((ms.toFloat() / max).coerceAtLeast(0.06f)) else Modifier.height(2.dp))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (ms <= 0) c.faint.copy(alpha = 0.4f) else if (h in hot) c.accent else c.ink.copy(alpha = 0.82f))
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("00", "06", "12", "18").forEach { Txt(it, AdtTheme.type.caption, color = c.muted, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    Column(modifier.clip(AdtTheme.shape).background(c.surface).padding(14.dp)) {
        Txt(value, AdtTheme.type.title, maxLines = 1)
        Txt(label.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.muted, maxLines = 1)
    }
}
