package com.alideniz.adtmusic

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.playback.WakeService
import com.alideniz.adtmusic.ui.screens.WakeScreen
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.delay
import java.time.ZonedDateTime

/** "Şarkıyla uyan" çalarken kilitli ekranın üstünde açılır. Alarm susunca kendiliğinden kapanır. */
class WakeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val s = container.settings
        setContent {
            val ringing by WakeService.ringing.collectAsState()
            LaunchedEffect(ringing == null) { if (ringing == null) { delay(400); if (WakeService.ringing.value == null) finish() } }
            // Kapanırken ekran bir an boş kalmasın
            val last = remember { arrayOfNulls<WakeService.Ringing>(1) }
            ringing?.let { last[0] = it }
            val shown = last[0] ?: return@setContent
            val time by produceState(ZonedDateTime.now()) { while (true) { delay(1_000); value = ZonedDateTime.now() } }
            AdtTheme(
                themeMode = "dark",
                accent = Color(s.accentColor.value),
                corner = when (s.cornerStyle.value) { "soft" -> 12.dp; "round" -> 22.dp; else -> 0.dp },
                reduceMotion = s.reduceMotion.value,
            ) {
                WakeScreen(
                    shown, time,
                    onSnooze = { WakeService.snooze(this) },
                    onStop = { WakeService.stop(this) },
                    onContinue = {
                        WakeService.carryOn(this)
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    },
                )
            }
        }
    }
}
