package com.alideniz.adtmusic.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.cloud.Social
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.LoveRose
import com.alideniz.adtmusic.ui.theme.LoveRoseNight
import kotlinx.coroutines.launch
import kotlin.math.sin

// ================================================================== Love: uçan kalpler

private const val HEART_LIFE = 2_600L
private val HeartRed = Color(0xFFFF3D6E)
private val HeartPink = Color(0xFFFF8FAB)

/** Love şeridinin degradesi (gül → açık gül). */
val LoveGradient = Brush.horizontalGradient(listOf(LoveRose, LoveRoseNight))

private class FlyingHeart(val born: Long, val mine: Boolean, val x: Float, val sway: Float, val size: Float, val phase: Float)

/**
 * Birlikte dinlerken gönderilen/gelen kalpler ekranın altından yükselip kaybolur.
 * Benimkiler sağdan, arkadaşınkiler soldan çıkar. Dokunmaları engellemez.
 */
@Composable
fun LoveHeartsOverlay(modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val reduce = AdtTheme.reduceMotion
    val hearts = remember { mutableStateListOf<FlyingHeart>() }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(reduce) {
        val rnd = java.util.Random()
        app.listen.hearts.collect { mine ->
            val t0 = System.nanoTime() / 1_000_000
            repeat(if (reduce) 1 else 2) { i ->
                if (hearts.size < 40) hearts += FlyingHeart(
                    born = t0 + i * 140,
                    mine = mine,
                    x = if (mine) 0.62f + rnd.nextFloat() * 0.28f else 0.10f + rnd.nextFloat() * 0.28f,
                    sway = if (reduce) 0f else 0.02f + rnd.nextFloat() * 0.04f,
                    size = 12f + rnd.nextFloat() * 10f,
                    phase = rnd.nextFloat() * 6.28f,
                )
            }
        }
    }
    val any = hearts.isNotEmpty()
    LaunchedEffect(any) {
        while (hearts.isNotEmpty()) {
            withFrameMillis { }
            now = System.nanoTime() / 1_000_000
            hearts.removeAll { now - it.born > HEART_LIFE }
        }
    }
    if (!any) return
    val mineColor = if (c.isLove) c.accent else HeartPink
    Canvas(modifier.fillMaxSize()) {
        hearts.forEach { h ->
            if (now < h.born) return@forEach
            val t = ((now - h.born).toFloat() / HEART_LIFE).coerceIn(0f, 1f)
            val rise = t * (2f - t) // yavaşlayarak yükselir
            val y = size.height * (0.9f - 0.55f * rise)
            val x = size.width * (h.x + h.sway * sin(t * 6.28f * 1.5f + h.phase))
            val alpha = when {
                t < 0.1f -> t / 0.1f
                t > 0.65f -> (1f - t) / 0.35f
                else -> 1f
            }.coerceIn(0f, 1f)
            val grow = 0.55f + 0.45f * (t * 6f).coerceAtMost(1f)
            drawLoveHeart(Offset(x, y), h.size.dp.toPx() * grow, (if (h.mine) mineColor else HeartRed).copy(alpha = alpha))
        }
    }
}

/** Kalp şekli: [s] yaklaşık yarım genişlik. */
private fun DrawScope.drawLoveHeart(center: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y + s * 0.9f)
        cubicTo(center.x - s * 1.25f, center.y + s * 0.05f, center.x - s * 0.95f, center.y - s * 1.05f, center.x, center.y - s * 0.4f)
        cubicTo(center.x + s * 0.95f, center.y - s * 1.05f, center.x + s * 1.25f, center.y + s * 0.05f, center.x, center.y + s * 0.9f)
        close()
    }
    drawPath(p, color)
}

/** Kalp gönder düğmesi: dokununca zıplar, arkadaşın ekranında kalp uçar. */
@Composable
fun HeartButton(tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val app = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    Box(
        modifier.press(label = "Kalp gönder") {
            app.listen.sendHeart()
            scope.launch { scale.snapTo(1.4f); scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
        }.padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        AdtIcon(AdtIcons.HeartFilled, "Kalp gönder", Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }, tint = tint, size = size)
    }
}

/** "3 sa 12 dk" gibi. */
fun togetherText(ms: Long): String {
    val m = ms / 60_000
    return when {
        m < 1 -> "henüz 1 dakikadan az"
        m < 60 -> "$m dk"
        else -> "${m / 60} sa ${m % 60} dk"
    }
}

// ================================================================== arkadaş sayfası: Love bölümü

/**
 * Arkadaş sayfasında: "Sevgilim" işareti (yalnızca bu telefonda) ve sevgiliyse "Bizim şarkımız" +
 * birlikte dinlenen süre. Bizim şarkımız iki tarafta da aynı görünür.
 */
@Composable
fun LoveSection(pair: String, friendUid: String, name: String, onListenTogether: () -> Unit) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val loved by app.listen.loved.collectAsState()
    val player by app.player.state.collectAsState()
    val isLoved = friendUid in loved
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ours by produceState<Social.OurSong?>(null, pair, reload, isLoved) {
        value = if (isLoved) runCatching { app.social.ourSong(pair) }.getOrNull() else null
    }

    // İşaret satırı
    Row(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp).fillMaxWidth().clip(AdtTheme.shape)
            .border(1.dp, if (isLoved) c.accent else c.line, AdtTheme.shape)
            .press(label = "Sevgilim") {
                app.listen.setLoved(friendUid, !isLoved)
                app.toast(if (!isLoved) "♥ $name sevgilin olarak işaretlendi. Birlikte dinlerken Love teması açılır." else "İşaret kaldırıldı")
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdtIcon(if (isLoved) AdtIcons.HeartFilled else AdtIcons.Heart, null, tint = if (isLoved) c.accent else c.muted, size = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(if (isLoved) "Sevgilin" else "Sevgilim olarak işaretle", AdtTheme.type.bodyStrong)
            Txt(
                if (isLoved) "Birlikte dinlerken Love teması açılır. Kaldırmak için dokun."
                else "Birlikte dinlerken Love teması, kalpler ve \"bizim şarkımız\". Sadece bu telefonda saklanır.",
                AdtTheme.type.caption, color = c.muted,
            )
        }
    }
    if (!isLoved) return

    // Bizim şarkımız
    Column(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp).fillMaxWidth().clip(AdtTheme.shape)
            .background(LoveGradient).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AdtIcon(AdtIcons.HeartFilled, null, tint = Color.White, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            Txt("BİZİM ŞARKIMIZ", AdtTheme.type.label, color = Color.White)
        }
        Spacer(Modifier.height(10.dp))
        val o = ours
        if (o != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(o.song.thumbnail, Modifier.size(56.dp).clip(AdtTheme.shape))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(o.song.title, AdtTheme.type.title, color = Color.White, maxLines = 2)
                    Txt(o.song.artist, AdtTheme.type.caption, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                }
            }
        } else {
            Txt("Henüz seçilmedi. Bir şarkı çalarken aşağıdan \"Bunu yap\"a dokun; $name da görür.", AdtTheme.type.caption, color = Color.White.copy(alpha = 0.9f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (o != null) LoveChip("Birlikte dinle", filled = true) {
                app.player.playAt(o.song, 0)
                onListenTogether()
            }
            val cur = player.current
            if (cur != null && cur.id != o?.song?.id) LoveChip(if (busy) "…" else "Çalanı bunu yap", filled = o == null) {
                if (busy) return@LoveChip
                busy = true
                scope.launch {
                    runCatching { app.social.setOurSong(pair, cur) }
                        .onSuccess { app.toast("♥ Bizim şarkımız: ${cur.title}"); reload++ }
                        .onFailure { app.toast(cloudMessage(it)) }
                    busy = false
                }
            }
        }
        val tg = app.listen.togetherMs(pair)
        if (tg > 0) {
            Spacer(Modifier.height(10.dp))
            Txt("Bugüne kadar birlikte ${togetherText(tg)} dinlediniz", AdtTheme.type.caption, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun LoveChip(text: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(AdtTheme.shape)
            .then(if (filled) Modifier.background(Color.White) else Modifier.border(1.dp, Color.White.copy(alpha = 0.7f), AdtTheme.shape))
            .press(label = text, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Txt(text.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = if (filled) LoveRose else Color.White)
    }
}

/** Dinleyen için: ses biraz önde/geride ise elle ince ayar (kulaklık gecikmesi gibi). */
@Composable
fun SyncFineTune(onDark: Boolean = true) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    var v by remember { mutableLongStateOf(app.listen.fineTuneMs) }
    val fg = if (onDark) c.paper else c.ink
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("Senkron ince ayar", AdtTheme.type.caption, color = fg.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
        Txt("−", AdtTheme.type.title, color = fg, modifier = Modifier.press(label = "Geri al") { v = (v - 50).coerceAtLeast(-400); app.listen.fineTuneMs = v }.padding(horizontal = 12.dp, vertical = 4.dp))
        Txt(if (v == 0L) "0 ms" else "%+d ms".format(v), AdtTheme.type.label, color = fg)
        Txt("+", AdtTheme.type.title, color = fg, modifier = Modifier.press(label = "İleri al") { v = (v + 50).coerceAtMost(400); app.listen.fineTuneMs = v }.padding(horizontal = 12.dp, vertical = 4.dp))
    }
}
