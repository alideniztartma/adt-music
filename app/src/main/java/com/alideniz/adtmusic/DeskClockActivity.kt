package com.alideniz.adtmusic

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.alideniz.adtmusic.core.DeskClock
import com.alideniz.adtmusic.ui.screens.DeskClockScreen
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.rememberCoverAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Telefon masada ya da başucunda dururken: büyük saat, çalan şarkı ve sözler. Ekran açık kalır, gece kısılır. */
class DeskClockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container.usage.feature(com.alideniz.adtmusic.core.UsageFeature.DESK)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        val app = container
        val s = app.settings
        setContent {
            val owner = LocalLifecycleOwner.current
            val now by remember { app.player.state.map { it.current to it.active }.distinctUntilChanged() }
                .collectAsState(app.player.state.value.let { it.current to it.active })
            val song = now.first
            val time by produceState(minute()) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { value = minute(); delay(1_000) } } }
            val alarm by app.wake.plan.collectAsState()
            var face by remember { mutableIntStateOf(s.deskFace.value) }
            // Sözler yalnız söz yüzü açıkken okunur
            val lyrics by produceState<com.alideniz.adtmusic.data.Lyrics?>(null, song?.id, face) {
                if (face != 2 || song == null) return@produceState
                value = null
                value = runCatching { app.lyrics.lyricsFor(song) }.getOrNull()?.takeIf { it.synced }
            }
            val lines by produceState("" to "", lyrics) {
                val l = lyrics?.lines
                value = "" to ""
                if (l == null) return@produceState
                val times = l.map { it.timeMs }; val texts = l.map { it.text }
                owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { value = DeskClock.lines(times, texts, app.player.positionMs()); delay(200) } }
            }
            var touched by remember { mutableIntStateOf(0) }
            var controls by remember { mutableStateOf(true) }
            LaunchedEffect(touched) { controls = true; delay(4_500); controls = false }
            val dim = DeskClock.isNight(time.hour) && s.deskDim.value && !controls
            LaunchedEffect(dim) { window.attributes = window.attributes.apply { screenBrightness = if (dim) 0.03f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
            AdtTheme(
                themeMode = "dark",
                accent = rememberCoverAccent(song?.thumbnail, Color(s.accentColor.value)),
                corner = when (s.cornerStyle.value) { "soft" -> 12.dp; "round" -> 22.dp; else -> 0.dp },
                reduceMotion = s.reduceMotion.value,
            ) {
                DeskClockScreen(
                    song = song, playing = now.second, time = time, alarm = alarm?.takeIf { it.on },
                    line = lines.takeIf { lyrics != null }, face = face, controls = controls, dim = dim,
                    onFace = { face = it; s.deskFace.set(it); touched++ },
                    onTouch = { if (controls) controls = false else touched++ },
                    onPrevious = { app.player.previous(); touched++ },
                    onToggle = { app.player.togglePlay(); touched++ },
                    onNext = { app.player.next(); touched++ },
                    onClose = { finish() },
                )
            }
        }
    }

    private fun minute() = ZonedDateTime.now().truncatedTo(ChronoUnit.MINUTES)

    companion object {
        fun open(context: Context) = context.startActivity(Intent(context, DeskClockActivity::class.java))
    }
}
