@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.alideniz.adtmusic.data.Clip
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.YouTubeLimitedException
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.SeekBar
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatMs
import com.alideniz.adtmusic.util.friendlyError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Şarkının resmî klibini tam ekran oynatır. Klip açılınca müzik durur; kapanınca müzik sürer.
 * Klip ile şarkı aynı uzunluktaysa izleme şarkının kaldığı saniyeden başlar, kapanınca şarkı klibin
 * kaldığı yerden devam eder. Ana ekrana çıkınca küçük pencerede oynar.
 */
class ClipActivity : ComponentActivity() {

    private var player: ExoPlayer? by mutableStateOf(null)
    private var error by mutableStateOf<String?>(null)
    private var buffering by mutableStateOf(true)
    private var playing by mutableStateOf(false)
    private var ended by mutableStateOf(false)
    /** Kullanıcı duraklattı ya da ekran kapandı (yüklenme beklemesi değil). */
    private var halted by mutableStateOf(false)
    private var ratio by mutableFloatStateOf(16f / 9f)
    private var small by mutableStateOf(false)
    private var attempt by mutableIntStateOf(0)

    private val songId get() = intent.getStringExtra(SONG).orEmpty()
    private val videoId get() = intent.getStringExtra(VIDEO).orEmpty()
    /** Klip ve şarkı saniyesi saniyesine aynı mı: konum ikisi arasında taşınabilir. */
    private val inStep get() = intent.getBooleanExtra(STEP, false)
    private var resumeMusic = false
    /** Oynatma yeniden kurulurken (hata sonrası) kalınan yer. */
    private var at = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container.usage.feature(com.alideniz.adtmusic.core.UsageFeature.CLIP)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val music = container.player
        resumeMusic = savedInstanceState?.getBoolean(RESUME) ?: intent.getBooleanExtra(RESUME, false)
        at = savedInstanceState?.getLong(AT) ?: if (inStep && music.state.value.current?.id == songId) music.positionMs() else 0L
        music.pause()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        })
        val settings = container.settings
        setContent {
            AdtTheme(
                themeMode = "dark",
                accent = Color(settings.accentColor.value),
                corner = when (settings.cornerStyle.value) { "soft" -> 12.dp; "round" -> 22.dp; else -> 0.dp },
                fontScale = settings.fontScale.value,
                reduceMotion = settings.reduceMotion.value,
            ) { ClipScreen() }
        }
        prepare()
    }

    private fun prepare() {
        error = null
        buffering = true
        val tryNo = ++attempt
        lifecycleScope.launch {
            val app = container
            // Mobil veride bir basamak aşağısı: telefon ekranında fark azdır, veri yarıya iner
            val lines = if (app.media.metered()) 480 else 720
            val streams = try {
                withContext(Dispatchers.IO) { app.youtube.resolveWatch(videoId, lines) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (e is YouTubeLimitedException) "YouTube şu an çok istek aldı. Birazdan yeniden dene." else friendlyError(e)
                buffering = false
                return@launch
            }
            if (tryNo != attempt || isDestroyed) return@launch
            val factory = ProgressiveMediaSource.Factory(app.media.watchDataSourceFactory())
            val p = ExoPlayer.Builder(this@ClipActivity)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
                .setHandleAudioBecomingNoisy(true)
                .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
                .build()
            p.addListener(object : Player.Listener {
                override fun onVideoSizeChanged(size: VideoSize) {
                    if (size.width > 0 && size.height > 0) { ratio = size.width * size.pixelWidthHeightRatio / size.height; updatePip() }
                }
                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; updatePip() }
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { halted = !playWhenReady }
                override fun onPlaybackStateChanged(state: Int) {
                    buffering = state == Player.STATE_BUFFERING
                    ended = state == Player.STATE_ENDED
                    if (ended) close()
                }
                override fun onPlayerError(e: PlaybackException) {
                    at = p.currentPosition
                    release()
                    android.util.Log.w("ADTMusic", "Klip oynatılamadı", e)
                    error = "Klip yüklenemedi. Bağlantını denetleyip yeniden dene."
                    buffering = false
                }
            })
            p.setMediaSource(
                MergingMediaSource(
                    factory.createMediaSource(MediaItem.fromUri(streams.first.url)),
                    factory.createMediaSource(MediaItem.fromUri(streams.second.url)),
                ),
                at,
            )
            p.prepare()
            p.playWhenReady = true
            player = p
        }
    }

    private fun release() {
        player?.release()
        player = null
    }

    /** Klibi kapatır; müzik çalıyorduysa sürdürür. */
    private fun close() {
        if (isFinishing) return
        handBack()
        finish()
    }

    private var handedBack = false

    /** Müziği klibin kaldığı yerden geri verir (bir kez). */
    private fun handBack() {
        if (handedBack) return
        handedBack = true
        val music = container.player
        val same = music.state.value.current?.id == songId
        val p = player
        if (p != null && inStep && same && !ended) music.seekTo(p.currentPosition)
        else if (ended && same && inStep) music.next()
        release()
        if (resumeMusic) music.resume()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(RESUME, resumeMusic)
        outState.putLong(AT, player?.currentPosition ?: at)
    }

    // ---------------------------------------------------------------- küçük pencere

    private val canPip get() = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun pipParams() = PictureInPictureParams.Builder()
        .setAspectRatio(Rational((ratio.coerceIn(0.45f, 2.35f) * 1000).toInt(), 1000))
        .apply { if (Build.VERSION.SDK_INT >= 31) setAutoEnterEnabled(playing) }
        .build()

    private fun updatePip() { if (canPip) runCatching { setPictureInPictureParams(pipParams()) } }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && canPip && player?.isPlaying == true) runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        small = isInPictureInPictureMode
        // Küçük pencerenin çarpısına basıldı: ekran arkadayken pencereden çıkılmış olur
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            handedBack = true // kullanıcı kapattı: müzik kendiliğinden başlamasın
            release(); finish()
        }
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        // Uygulama simgesine dokunulunca Android klibi kendisi kapatır: müzik yine de geri gelsin
        if (isFinishing) handBack()
        release()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- ekran

    @Composable
    private fun ClipScreen() {
        val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        var controls by remember { mutableStateOf(true) }
        var touched by remember { mutableIntStateOf(0) }
        var position by remember { mutableLongStateOf(0L) }
        var length by remember { mutableLongStateOf(0L) }
        var loaded by remember { mutableLongStateOf(0L) }
        val p = player

        LaunchedEffect(p, controls) {
            while (p != null) {
                position = p.currentPosition; length = p.duration.coerceAtLeast(0L); loaded = p.bufferedPosition
                delay(if (controls) 250 else 1_000)
            }
        }
        LaunchedEffect(controls, touched, playing) { if (controls && playing) { delay(3_200); controls = false } }
        LaunchedEffect(halted) { if (halted) controls = true }
        LaunchedEffect(wide) {
            val c = WindowCompat.getInsetsController(window, window.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (wide) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        }

        Box(
            Modifier.fillMaxSize().background(Color.Black).testTag("clip").pointerInput(Unit) {
                detectTapGestures(
                    onTap = { controls = !controls; touched++ },
                    onDoubleTap = { o -> player?.let { if (o.x < size.width / 2) it.seekBack() else it.seekForward() }; touched++; controls = true },
                )
            },
        ) {
            if (p != null) {
                AndroidView(
                    factory = { SurfaceView(it) },
                    update = { p.setVideoSurfaceView(it) },
                    modifier = Modifier.align(Alignment.Center).then(
                        if (LocalConfiguration.current.let { it.screenWidthDp / it.screenHeightDp.toFloat() } > ratio) Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = true)
                        else Modifier.fillMaxWidth().aspectRatio(ratio)
                    ),
                )
            }
            if (small) return@Box
            val message = error
            if (message != null) {
                Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(message, AdtTheme.type.body, align = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.clip(AdtTheme.shape).background(AdtTheme.colors.accent).press(label = "Yeniden dene") { prepare() }.padding(horizontal = 22.dp, vertical = 13.dp)) {
                        Txt("Yeniden dene", AdtTheme.type.bodyStrong, color = AdtTheme.colors.onAccent)
                    }
                }
            } else if (buffering) {
                Box(Modifier.align(Alignment.Center).size(84.dp)) { LoadingBlock() }
            }
            AnimatedVisibility(controls || error != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(260))) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(190.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))))
                    Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(AdtIcons.ChevronDown, "Klibi kapat", { close() }, tint = Color.White, size = 48.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            Txt(intent.getStringExtra(TITLE).orEmpty(), AdtTheme.type.title, color = Color.White, maxLines = 1)
                            Txt(intent.getStringExtra(ARTIST).orEmpty(), AdtTheme.type.caption, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                        }
                    }
                    if (error == null) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconBtn(AdtIcons.SkipBack10, "10 saniye geri", { player?.seekBack(); touched++ }, tint = Color.White, size = 56.dp, iconSize = 26.dp)
                            Spacer(Modifier.width(22.dp))
                            Box(
                                Modifier.size(66.dp).clip(CircleShape).background(Color.White)
                                    .press(label = if (playing) "Duraklat" else "Oynat") { player?.let { if (it.isPlaying) it.pause() else it.play() }; touched++ },
                                contentAlignment = Alignment.Center,
                            ) { AdtIcon(if (playing) AdtIcons.Pause else AdtIcons.Play, null, tint = Color.Black, size = 30.dp) }
                            Spacer(Modifier.width(22.dp))
                            IconBtn(AdtIcons.SkipFwd10, "10 saniye ileri", { player?.seekForward(); touched++ }, tint = Color.White, size = 56.dp, iconSize = 26.dp)
                        }
                        Spacer(Modifier.height(8.dp))
                        SeekBar(
                            fraction = if (length > 0) position / length.toFloat() else 0f,
                            bufferedFraction = if (length > 0) loaded / length.toFloat() else 0f,
                            onSeek = { f -> player?.seekTo((f * length).toLong()); position = (f * length).toLong(); touched++ },
                            color = Color.White, trackColor = Color.White.copy(alpha = 0.3f),
                            onDragChange = { touched++ },
                        )
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Txt("${formatMs(position)} / ${formatMs(length)}", AdtTheme.type.caption, color = Color.White.copy(alpha = 0.85f))
                            Spacer(Modifier.weight(1f))
                            IconBtn(AdtIcons.Expand, if (wide) "Dik çevir" else "Yan çevir", {
                                requestedOrientation = if (wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                touched++
                            }, tint = Color.White, size = 44.dp, iconSize = 22.dp)
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val SONG = "song"
        private const val VIDEO = "video"
        private const val TITLE = "title"
        private const val ARTIST = "artist"
        private const val STEP = "step"
        private const val RESUME = "resume"
        private const val AT = "at"

        fun open(context: Context, song: Song, clip: Clip) {
            val app = context.container
            context.startActivity(
                Intent(context, ClipActivity::class.java)
                    .putExtra(SONG, song.id).putExtra(VIDEO, clip.videoId)
                    .putExtra(TITLE, song.title).putExtra(ARTIST, song.artist)
                    .putExtra(STEP, clip.videoId == song.id || (song.durationSec > 0 && clip.durationSec > 0 && abs(song.durationSec - clip.durationSec) <= 2))
                    .putExtra(RESUME, app.player.state.value.active)
            )
        }
    }
}
