@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.ui.screens

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Matrix
import android.os.BatteryManager
import android.os.PowerManager
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.ClipLook
import com.alideniz.adtmusic.core.ClipMatch
import com.alideniz.adtmusic.data.Clip
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.theme.AdtColors
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Klip en çok bu kadar satırla istenir: küçük kapakta fark görünmez, tam ekranda biraz daha keskin. */
private const val COVER_LINES = 360
private const val BACK_LINES = 480

/** Kareleri okumak için küçültülmüş ölçü. */
private const val LOOK_W = 32
private const val LOOK_H = 18

/** Pil tasarrufu açıksa ya da pil azaldıysa (şarjda değilken) hareketli kapak oynamaz. */
internal fun batteryAllowsClips(context: Context): Boolean {
    if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return false
    val b = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull() ?: return true
    val level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    return level < 0 || b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 || level * 100 / scale > 15
}

/**
 * Bu şarkının şimdi oynatılabilecek klibi. Ayar kapalıysa hiçbir istek yapılmaz. Şarkıdan şarkıya hızlı
 * geçerken her biri için arama yapılmasın diye kısa süre beklenir.
 */
@Composable
internal fun rememberClip(song: Song, lines: Int, enabled: Boolean): Clip? {
    val context = LocalContext.current
    val app = context.container
    val wifiOnly by app.settings.liveCoverWifi.flow.collectAsState()
    val online by app.network.online.collectAsState()
    val on = enabled && !AdtTheme.reduceMotion
    var clip by remember(song.id) { mutableStateOf<Clip?>(null) }
    LaunchedEffect(song.id, on, wifiOnly, online, lines) {
        clip = null
        if (!on || !batteryAllowsClips(context)) return@LaunchedEffect
        delay(900)
        val saveData = wifiOnly && app.media.metered()
        val found = if (saveData || !online) app.clips.saved(song.id) else app.clips.find(song)
        clip = found?.takeIf { c -> !(saveData || !online) || withContext(Dispatchers.IO) { app.media.hasClip(c.videoId, lines) } }
    }
    return clip
}

/** Kapağın üstünde sessizce dönen kısa klip. Yüklenene kadar (ve klibi yoksa hep) kapağın kendisi görünür. */
@Composable
internal fun LiveCover(song: Song, playing: Boolean, modifier: Modifier = Modifier, shape: Shape = AdtTheme.shape) {
    val app = LocalContext.current.container
    val mode by app.settings.liveCover.flow.collectAsState()
    Box(modifier) {
        LargeCover(song.thumbnail, Modifier.matchParentSize(), shape = shape, contentDescription = song.title)
        if (mode != "off") {
            val clip = rememberClip(song, COVER_LINES, enabled = true)
            if (clip != null) ClipLoop(song, clip, playing, COVER_LINES, Modifier.matchParentSize().clip(shape))
        }
    }
}

/** Klibin tam ekran arka plandaki hâli. [onShown] görüntü belirince true, gidince false alır. */
@Composable
internal fun LiveBackdrop(song: Song, playing: Boolean, enabled: Boolean, onShown: (Boolean) -> Unit) {
    val clip = rememberClip(song, BACK_LINES, enabled)
    val shown by rememberUpdatedState(onShown)
    if (clip == null) {
        LaunchedEffect(Unit) { shown(false) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        ClipLoop(song, clip, playing, BACK_LINES, Modifier.matchParentSize(), onShown = { shown(it) }) {
            // Yazılar her klipte okunsun: üstte hafif, altta koyu
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f), 0.16f to Color.Black.copy(alpha = 0.18f), 0.42f to Color.Black.copy(alpha = 0.12f),
                    0.66f to Color.Black.copy(alpha = 0.62f), 1f to Color.Black.copy(alpha = 0.88f),
                )
            )
        }
    }
}

/** Klip arkadayken yazı ve düğmeler: temadan bağımsız, açık renkli. Vurgu rengi kullanıcınınki kalır. */
internal fun overClipColors(base: AdtColors) = base.copy(
    paper = Color(0xFF101010),
    surface = Color.White.copy(alpha = 0.14f),
    ink = Color.White,
    muted = Color.White.copy(alpha = 0.78f),
    faint = Color.White.copy(alpha = 0.55f),
    line = Color.White.copy(alpha = 0.28f),
    isDark = true,
)

@Composable
private fun ClipLoop(
    song: Song,
    clip: Clip,
    playing: Boolean,
    lines: Int,
    modifier: Modifier,
    onShown: (Boolean) -> Unit = {},
    veil: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null,
) {
    val context = LocalContext.current
    val app = context.container
    val owner = LocalLifecycleOwner.current
    var player by remember(clip) { mutableStateOf<ExoPlayer?>(null) }
    var view by remember(clip) { mutableStateOf<TextureView?>(null) }
    var video by remember(clip) { mutableStateOf(VideoSize.UNKNOWN) }
    var bars by remember(clip) { mutableFloatStateOf(0f) }
    var drawn by remember(clip) { mutableStateOf(false) }
    var ready by remember(clip) { mutableStateOf(false) }
    var failed by remember(clip) { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val zoom by animateFloatAsState(bars, tween(500), label = "clipBars")

    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, _ -> resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }

    // Uygulama arkadayken çözücü de bırakılır: yalnız ekrandayken pil harcar
    LaunchedEffect(clip, lines, resumed) {
        if (!resumed) return@LaunchedEffect
        val source = withContext(Dispatchers.IO) { runCatching { app.media.clipDataSourceFactory() }.getOrNull() } ?: return@LaunchedEffect
        val part = ClipMatch.window(clip.durationSec)
        val p = ExoPlayer.Builder(context)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    // Az önden yüklenir: şarkı hemen geçilirse boşuna veri inmesin
                    .setBufferDurationsMs(3_000, 5_000, 500, 1_000)
                    .setTargetBufferBytes(2 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            )
            .build()
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) { video = size }
            override fun onRenderedFirstFrame() { drawn = true }
            override fun onPlayerError(error: PlaybackException) { failed = true; android.util.Log.e("ADTKLIP", "klip hatası", error) }
        }
        try {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            p.addListener(listener)
            p.repeatMode = Player.REPEAT_MODE_ONE
            p.setMediaSource(
                // "Yeter mi?" diye 1 MB'ta bir değil 48 KB'ta bir bakılır: 9 saniyelik döngü için dakikalık görüntü inmez
                ProgressiveMediaSource.Factory(source).setContinueLoadingCheckIntervalBytes(48 * 1024)
                    // Klip süs: YouTube yanıt vermezse bir kez daha denenir, üstelenmez (şarkının kendi istekleri önemli)
                    .setLoadErrorHandlingPolicy(androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(1))
                    .createMediaSource(
                    MediaItem.fromUri(app.media.clipUri(clip.videoId, lines))
                ).let { inner ->
                    androidx.media3.exoplayer.source.ClippingMediaSource(inner, part.first * 1000, part.last * 1000)
                }
            )
            p.prepare()
            player = p
            kotlinx.coroutines.awaitCancellation()
        } finally {
            player = null
            drawn = false
            ready = false
            p.removeListener(listener)
            p.release()
        }
    }
    LaunchedEffect(player, view) { player?.setVideoTextureView(view) }
    LaunchedEffect(player, playing) { player?.playWhenReady = playing }
    LaunchedEffect(view, video, zoom) { view?.let { crop(it, video, zoom) } }

    // İlk karelere bakılır: siyah bant varsa kırpılır, sabit resimse kapağa dönülür
    LaunchedEffect(drawn, playing, view) {
        val v = view
        if (!drawn || !playing || v == null) return@LaunchedEffect
        val frames = ArrayList<IntArray>()
        for (wait in longArrayOf(250, 450, 900, 1600, 1800)) {
            delay(wait)
            look(v)?.let { frames += it }
            if (!ready && frames.size >= 2) { bars = ClipLook.bars(frames, LOOK_W, LOOK_H); ready = true }
        }
        if (!ready) ready = true
        if (frames.size >= 4) {
            bars = ClipLook.bars(frames, LOOK_W, LOOK_H)
            android.util.Log.i("ADTKLIP", "bant $bars hareket " + frames.zipWithNext { a, b -> ClipLook.change(a, b) })
            if (!ClipLook.moves(frames)) { failed = true; app.clips.markStill(song.id) }
        }
    }

    val shown = ready && !failed
    val report by rememberUpdatedState(onShown)
    LaunchedEffect(shown) { report(shown); if (shown) app.clips.showing.value = song.id }
    DisposableEffect(song.id) { onDispose { if (app.clips.showing.value == song.id) app.clips.showing.value = null; report(false) } }
    val blocked by app.clips.blocked.collectAsState()
    LaunchedEffect(blocked) { if (song.id in blocked) failed = true }

    val alpha = remember(clip) { Animatable(0f) }
    LaunchedEffect(shown) { alpha.animateTo(if (shown) 1f else 0f, tween(if (shown) 700 else 350)) }
    if (failed && alpha.value == 0f) return
    Box(modifier.clipToBounds().graphicsLayer { this.alpha = alpha.value }.testTag("live-cover")) {
        AndroidView(
            factory = { TextureView(it).apply { isOpaque = true } },
            modifier = Modifier.matchParentSize(),
            onRelease = { view = null },
            update = { if (view !== it) { view = it; it.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> crop(v as TextureView, video, bars) } } },
        )
        if (veil != null) androidx.compose.foundation.Canvas(Modifier.matchParentSize()) { veil() }
    }
}

/** Görüntü alanı boşluksuz doldursun; siyah bantlar dışarıda kalsın. */
private fun crop(v: TextureView, size: VideoSize, bars: Float) {
    val w = v.width.toFloat(); val h = v.height.toFloat()
    if (w <= 0 || h <= 0 || size.width <= 0 || size.height <= 0) return
    val vw = size.width * size.pixelWidthHeightRatio
    val vh = size.height.toFloat()
    val k = maxOf(w / vw, h / (vh * (1f - 2f * bars)))
    v.setTransform(Matrix().apply { setScale(vw * k / w, vh * k / h, w / 2f, h / 2f) })
}

/** Ekrandaki kareyi küçücük ve gri okur. Görünüm kırpılmış olsa da karenin tamamı gelir. */
private fun look(v: TextureView): IntArray? = runCatching {
    val b = v.getBitmap(LOOK_W, LOOK_H) ?: return null
    val px = IntArray(LOOK_W * LOOK_H)
    b.getPixels(px, 0, LOOK_W, 0, 0, LOOK_W, LOOK_H)
    b.recycle()
    IntArray(px.size) { i -> val p = px[i]; ((p shr 16 and 255) * 30 + (p shr 8 and 255) * 59 + (p and 255) * 11) / 100 }
}.getOrNull()
