package com.alideniz.adtmusic.ui.screens

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.PlayingBars
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.LoveRose
import com.alideniz.adtmusic.ui.theme.LoveRoseNight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/*
 * Arkadaş sayfasının "premium" parçaları: büyük profil kartı (hareketli ışık zemin, iki avatar ve
 * aralarına oturan kalp), kalbe basınca ekranda patlayan kalp animasyonu, "Bizim şarkımız" kartı.
 * Hepsi yalnızca veri alır; ekran görüntüsü testleri de aynı parçaları çizer.
 */

private val Wine = Color(0xFF5E0B24)
private val Blush = Color(0xFFFFB3C7)

/** Premium kartların köşesi: ayarlardaki köşe ne olursa olsun en az 22 dp. */
@Composable
internal fun premiumShape(min: Dp = 22.dp): RoundedCornerShape = when {
    AdtTheme.corner <= 0.dp -> RoundedCornerShape(0.dp) // "Keskin" seçildiyse her yerde keskin
    AdtTheme.corner > 16.dp -> RoundedCornerShape(min * 1.25f)
    else -> RoundedCornerShape(min)
}

// ================================================================== profil kartı

/**
 * Arkadaşın büyük profil kartı: yalnızca onun resmi, kendi profil sayfamızdaki gibi.
 * [loved] (Sevgilim diye işaretli) ise zemin gül renginde, iki avatar yan yana ve aralarında kalp durur
 * ([showBadge] yanlışken kalp henüz "uçuyor" demektir, gösterilmez). [onBadgePlaced]: kalbin ekrandaki yeri.
 */
@Composable
fun FriendHero(
    name: String,
    subtitle: String?,
    friendAvatar: String?,
    online: Boolean,
    myName: String,
    myAvatar: String?,
    loved: Boolean,
    showBadge: Boolean,
    modifier: Modifier = Modifier,
    onBadgePlaced: (Offset) -> Unit = {},
    /** Arkadaşın profiline yazdığı kısa söz. */
    bio: String = "",
    /** Arkadaşın seçtiği kart rengi; yoksa vurgu rengi. */
    tone: Color? = null,
    identity: com.alideniz.adtmusic.data.cloud.ProfileIdentity = com.alideniz.adtmusic.data.cloud.ProfileIdentity(),
) {
    val c = AdtTheme.colors
    val shape = premiumShape(26.dp)
    val reduce = AdtTheme.reduceMotion
    val t = if (reduce) null else rememberInfiniteTransition(label = "aurora")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "auroraT")
    val fg = if (loved) Color.White else c.ink
    val sub = if (loved) Color.White.copy(alpha = 0.78f) else c.muted
    Box(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape)
            .background(if (loved) Brush.linearGradient(listOf(LoveRose, Wine)) else Brush.linearGradient(listOf(c.surface, c.surface)))
    ) {
        // Hareketli ışık lekeleri (yalnızca çizimde okunur: kart her karede yeniden kurulmaz)
        Canvas(Modifier.matchParentSize()) {
            val k = t?.value ?: 0f
            val a = (k * 2 * PI).toFloat()
            val blobs = if (loved) listOf(LoveRoseNight to 0.55f, Blush to 0.35f, Color(0xFFFF7A59) to 0.25f)
            else if (tone != null) listOf(tone to 0.42f, tone to 0.26f, c.ink to 0.05f)
            else listOf(c.ink to 0.08f, c.ink to 0.05f, c.ink to 0.03f) // renk seçmediyse nötr: çalan şarkının rengi karta vurmasın
            blobs.forEachIndexed { i, (col, alpha) ->
                val ph = a + i * 2.1f
                val cx = size.width * (0.5f + 0.38f * cos(ph))
                val cy = size.height * (0.45f + 0.35f * sin(ph * 0.8f))
                val r = size.maxDimension * (0.55f - i * 0.1f)
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = alpha), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
            }
            // Üstte ince parlak çizgi: cam hissi
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (loved) 0.14f else 0.06f), Color.Transparent), 0f, size.height * 0.35f))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (loved) {
                val av = 92.dp
                Box(contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Ben solda, arkadaş sağda (üstte çizilir: çevrimiçi noktası örtülmesin)
                        Ringed(av, if (loved) Color.White.copy(alpha = 0.85f) else c.paper) { UserAvatar(myName, myAvatar, av, beside = name) }
                        Ringed(av, if (loved) Color.White.copy(alpha = 0.85f) else c.paper, Modifier.offset(x = (-20).dp)) { UserAvatar(name, friendAvatar, av, online = online) }
                    }
                    // İki avatarın kesiştiği yerde kalp
                    Box(Modifier.offset(x = (-10).dp, y = 30.dp).size(40.dp).onGloballyPositioned { onBadgePlaced(it.boundsInRoot().center) }, contentAlignment = Alignment.Center) {
                        // Yerine oturunca yaylanarak büyür (biraz taşıp geri gelir)
                        val shown by animateFloatAsState(
                            if (loved && showBadge) 1f else 0f,
                            if (loved && showBadge) spring(dampingRatio = 0.35f, stiffness = 420f) else tween(180),
                            label = "badge",
                        )
                        if (shown > 0.01f) Box(Modifier.graphicsLayer { scaleX = shown; scaleY = shown; alpha = shown.coerceIn(0f, 1f) }) { HeartBadge(40.dp) }
                    }
                }
            } else Ringed(104.dp, c.paper) { UserAvatar(name, friendAvatar, 104.dp, online = online) }
            Spacer(Modifier.height(16.dp))
            IdentityName(name, identity, AdtTheme.type.headline, color = fg)
            IdentityLabels(identity, sub)
            if (!subtitle.isNullOrBlank()) Txt(subtitle, AdtTheme.type.caption, color = sub, maxLines = 1)
            if (bio.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Txt(bio, AdtTheme.type.body, color = fg, maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Ringed(size: Dp, ring: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Halka yalnızca zemin olarak çizilir (kırpma yok): avatarın köşesindeki çevrimiçi noktası kesilmesin
    Box(modifier.size(size + 8.dp).background(ring, CircleShape).padding(4.dp), contentAlignment = Alignment.Center) { content() }
}

/** Beyaz yuvarlak içinde atan gül kalp. */
@Composable
fun HeartBadge(size: Dp) {
    val reduce = AdtTheme.reduceMotion
    val beat = if (reduce) null else rememberInfiniteTransition(label = "badge").animateFloat(
        1f, 1.12f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "badgeBeat",
    )
    Box(
        Modifier.size(size).graphicsLayer { val s = beat?.value ?: 1f; scaleX = s; scaleY = s }
            .clip(CircleShape).background(Color.White).border(2.dp, Blush, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AdtIcon(AdtIcons.HeartFilled, null, tint = LoveRose, size = size * 0.52f)
    }
}

// ================================================================== kalp patlaması

/** Patlama animasyonunun süresi (ms). */
const val HEART_BURST_MS = 1_600

private fun easeOutBack(x: Float): Float {
    val c1 = 1.70158f; val c3 = c1 + 1
    return 1 + c3 * (x - 1).pow(3) + c1 * (x - 1).pow(2)
}
private fun easeOutCubic(x: Float) = 1 - (1 - x).pow(3)
private fun easeInOut(x: Float) = if (x < 0.5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
private fun seg(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)

/**
 * Ekranda patlayan kalp; [progress] 0..1. Konumlar bu katmanın kendi koordinatlarında.
 * 0–0,22: kalp dokunulan yerden ekranın ortasına büyüyerek gelir (zemin gül rengine parlar)
 * 0,22–0,6: patlar (kalpçikler, kıvılcımlar, şok dalgası)
 * 0,5–0,88: küçülerek profil kartındaki yerine uçar ve oturur, 0,88–1: yerinde küçük bir parıltı.
 */
@Composable
fun HeartBurstLayer(progress: Float, origin: Offset, target: Offset, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val p = progress
        val center = Offset(size.width / 2, size.height * 0.42f)
        val big = size.minDimension * 0.17f

        // Zemin parlaması
        val flash = seg(p, 0f, 0.5f)
        val flashA = if (flash < 0.3f) flash / 0.3f else 1 - (flash - 0.3f) / 0.7f
        if (flashA > 0f) {
            drawRect(Brush.radialGradient(
                listOf(LoveRoseNight.copy(alpha = 0.55f * flashA), LoveRose.copy(alpha = 0.25f * flashA), Color.Transparent),
                center, size.maxDimension * (0.35f + 0.6f * easeOutCubic(flash)),
            ))
        }

        // Şok dalgası
        val ring = seg(p, 0.2f, 0.58f)
        if (ring in 0.001f..0.999f) {
            drawCircle(Color.White.copy(alpha = 0.7f * (1 - ring)), size.minDimension * 0.62f * easeOutCubic(ring), center, style = Stroke(width = (10f * (1 - ring) + 1f)))
            drawCircle(Blush.copy(alpha = 0.6f * (1 - ring)), size.minDimension * 0.45f * easeOutCubic(ring), center, style = Stroke(width = 6f * (1 - ring) + 1f))
        }

        // Parçacıklar
        val burst = seg(p, 0.2f, 0.72f)
        if (burst in 0.001f..0.999f) {
            val n = 28
            for (i in 0 until n) {
                val jitter = ((i * 37) % 11) / 11f
                val ang = (i.toFloat() / n) * 2 * PI.toFloat() + jitter * 0.4f
                val dist = size.minDimension * (0.25f + 0.35f * jitter) * easeOutCubic(burst)
                val fall = 60f * burst * burst // hafif yerçekimi
                val pos = Offset(center.x + cos(ang) * dist, center.y + sin(ang) * dist + fall)
                val alpha = (1 - burst).coerceIn(0f, 1f)
                val col = when (i % 3) { 0 -> LoveRoseNight; 1 -> Blush; else -> Color.White }
                if (i % 2 == 0) heart(pos, (7f + 9f * jitter) * density * (1 - 0.4f * burst), col.copy(alpha = alpha))
                else drawCircle(col.copy(alpha = alpha), (2.5f + 3f * jitter) * density, pos)
            }
        }

        // Büyük kalp: gel → patla → yerine uç
        val come = easeOutBack(seg(p, 0f, 0.22f))
        val fly = easeInOut(seg(p, 0.5f, 0.88f))
        if (p < 0.9f) {
            val start = lerpOffset(origin, center, come.coerceIn(0f, 1.2f))
            val ctrl = Offset((center.x + target.x) / 2 + size.width * 0.18f, minOf(center.y, target.y) - size.height * 0.12f)
            val pos = if (fly > 0f) bezier(center, ctrl, target, fly) else start
            val pulse = if (p in 0.22f..0.5f) 1f + 0.08f * sin(seg(p, 0.22f, 0.5f) * PI.toFloat() * 3) else 1f
            val s = if (fly > 0f) big + (10f * density - big) * fly else big * (0.2f + 0.8f * come) * pulse
            // Parlak hale
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f * (1 - fly)), Color.Transparent), pos, s * 2.2f), s * 2.2f, pos)
            heart(pos, s, lerp(LoveRoseNight, LoveRose, fly))
            heart(pos + Offset(-s * 0.32f, -s * 0.3f), s * 0.22f, Color.White.copy(alpha = 0.55f * (1 - fly))) // parlama
        }

        // Yerine oturunca küçük parıltı
        val settle = seg(p, 0.86f, 1f)
        if (settle in 0.001f..0.999f) {
            drawCircle(Blush.copy(alpha = 0.8f * (1 - settle)), 14f * density + 26f * density * easeOutCubic(settle), target, style = Stroke(width = 3f * density * (1 - settle) + 0.5f))
            for (i in 0 until 6) {
                val ang = i / 6f * 2 * PI.toFloat()
                val d = (22f + 16f * easeOutCubic(settle)) * density
                drawCircle(Color.White.copy(alpha = 1 - settle), 2.2f * density, Offset(target.x + cos(ang) * d, target.y + sin(ang) * d))
            }
        }
    }
}

private fun lerpOffset(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
private fun bezier(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val u = 1 - t
    return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
}

/** Kalp şekli: [s] yaklaşık yarım genişlik. */
private fun DrawScope.heart(center: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y + s * 0.9f)
        cubicTo(center.x - s * 1.25f, center.y + s * 0.05f, center.x - s * 0.95f, center.y - s * 1.05f, center.x, center.y - s * 0.4f)
        cubicTo(center.x + s * 0.95f, center.y - s * 1.05f, center.x + s * 1.25f, center.y + s * 0.05f, center.x, center.y + s * 0.9f)
        close()
    }
    drawPath(p, color)
}

// ================================================================== bizim şarkımız

/**
 * "Bizim şarkımız" kartı: kapak bulanık zemin, ortada dönen plak, altta hap düğmeler.
 * [song] yoksa seçme çağrısı gösterilir. [spinning]: şu an bu şarkı çalıyor.
 */
@Composable
fun OurSongCard(
    song: Song?,
    spinning: Boolean,
    togetherMs: Long,
    onListen: (() -> Unit)?,
    setLabel: String?,
    onSet: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = premiumShape(24.dp)
    val reduce = AdtTheme.reduceMotion
    Box(modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(min = 190.dp).clip(shape).background(Brush.linearGradient(listOf(Wine, LoveRose)))) {
        // Kapak, bulanık zemin olarak (Android 12+; eskilerde yalnızca degrade)
        if (song != null && Build.VERSION.SDK_INT >= 31) {
            Cover(song.thumbnail, Modifier.matchParentSize().blur(28.dp).graphicsLayer { alpha = 0.55f }, shape = RectangleShape)
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xCC1A050C)))))
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdtIcon(AdtIcons.HeartFilled, null, tint = Blush, size = 14.dp)
                Spacer(Modifier.width(6.dp))
                Txt("BİZİM ŞARKIMIZ", AdtTheme.type.label, color = Blush)
                Spacer(Modifier.weight(1f))
                if (spinning) PlayingBars(Color.White, playing = true)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Vinyl(song?.thumbnail, spinning && !reduce, 92.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    if (song != null) {
                        Txt(song.title, AdtTheme.type.title, color = Color.White, maxLines = 2)
                        Txt(song.artist, AdtTheme.type.caption, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                    } else {
                        Txt("Henüz seçilmedi", AdtTheme.type.title, color = Color.White)
                        Txt("Bir şarkı çalarken aşağıdan seç, ikinizde de görünür.", AdtTheme.type.caption, color = Color.White.copy(alpha = 0.75f))
                    }
                    if (togetherMs > 60_000) {
                        Spacer(Modifier.height(6.dp))
                        Txt("♥ ${togetherText(togetherMs)} birlikte", AdtTheme.type.caption, color = Blush)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onListen != null) Pill("Birlikte dinle", filled = true, onClick = onListen)
                if (onSet != null && setLabel != null) Pill(setLabel, filled = song == null, onClick = onSet)
            }
        }
    }
}

@Composable
private fun Pill(text: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .then(if (filled) Modifier.background(Color.White) else Modifier.border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape))
            .press(label = text, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Txt(text, AdtTheme.type.bodyStrong, color = if (filled) LoveRose else Color.White)
    }
}

/** Ortasında kapak olan siyah plak; [spinning] ise döner. */
@Composable
private fun Vinyl(cover: String?, spinning: Boolean, dim: Dp) {
    val rot = if (spinning) rememberInfiniteTransition(label = "vinyl")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "vinylR") else null
    Box(Modifier.size(dim).graphicsLayer { rotationZ = rot?.value ?: 0f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color(0xFF0C0C0C))
            for (i in 1..5) drawCircle(Color.White.copy(alpha = 0.06f), size.minDimension / 2 * (0.55f + i * 0.08f), style = Stroke(width = 1f))
            drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), Offset.Zero, Offset(size.width, size.height)))
        }
        Cover(cover, Modifier.size(dim * 0.46f), shape = CircleShape)
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF0C0C0C)))
    }
}
