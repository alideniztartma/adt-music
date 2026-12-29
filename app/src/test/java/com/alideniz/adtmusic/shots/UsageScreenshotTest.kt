package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.media3.common.Player
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.core.UsageFeature
import com.alideniz.adtmusic.playback.PlaybackService
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.Progress
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Kullanım sayıları: ilk açılıştaki kart, ayardaki düğme ve geliştiricinin sayfası. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class UsageScreenshotTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<AdtApp>()
    private val app get() = context.container
    private lateinit var cloud: FakeCloud

    @Before fun prepare() {
        assumeTrue(app.account.available)
        app.account.onboarded = true
        app.settings.autoUpdateCheck.set(false)
        shadowOf(context).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            declareComponentUnbindable(ComponentName(context, PlaybackService::class.java))
        }
        cloud = FakeCloud.install(app)
    }

    private fun shot(name: String, shortcut: String? = null, steps: () -> Unit = {}) {
        rule.mainClock.autoAdvance = false
        val i = Intent(context, MainActivity::class.java); shortcut?.let { i.putExtra("shortcut", it) }
        ActivityScenario.launch<MainActivity>(i).use { settle(30); steps(); settle(24); take(name) }
    }
    private fun take(name: String) = rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/$name.png").path, roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6)))
    private fun settle(rounds: Int) = repeat(rounds) { rule.mainClock.advanceTimeBy(120); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120)); Thread.sleep(25) }
    private fun tap(t: String) = rule.onAllNodes((hasContentDescription(t) or hasText(t)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    private fun there(t: String) = rule.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun playing() = Samples.songs.let { s ->
        app.player.showForTest(PlayerUiState(connected = true, isPlaying = true, current = s[0], index = 0, queue = s, shuffle = false, repeatMode = Player.REPEAT_MODE_OFF, hasNext = true, hasPrevious = true, playWhenReady = true, order = s.indices.toList()), Progress(80_000, 212_000, 140_000))
    }

    @Test fun card() {
        playing()
        shot("u1-kart") { assertTrue(there("Kullanım isimsiz sayılıyor")) }
        assertTrue(app.usage.notice.value)
    }
    @Test fun cardDark() { app.settings.theme.set("dark"); shot("u2-kart-koyu") }

    /** Tamam: kart gider, bir daha çıkmaz. Ayar açık kalır. */
    @Test fun cardOk() = shot("u3-kart-tamam") {
        tap("TAMAM"); settle(10)
        assertFalse(there("Kullanım isimsiz sayılıyor")); assertFalse(app.usage.notice.value); assertTrue(app.settings.usageStats.value)
    }

    /** Ayarı aç: gizlilik bölümü açılır, düğme kapatır. */
    @Test fun cardToSettings() = shot("u4-ayar") {
        tap("AYARI AÇ"); settle(14)
        assertTrue(there("Kullanım sayılarını gönder"))
        take("u4a-ayar-acik")
        tap("Kullanım sayılarını gönder"); settle(4); assertFalse(app.settings.usageStats.value)
    }

    private fun fill() {
        val r = java.util.Random(3)
        for (i in 0L until 45) {
            val p = (26 - i / 3 + r.nextInt(7)).coerceAtLeast(3)
            cloud.put(
                "stats/${LocalDate.now().minusDays(i)}", "people" to p, "fresh" to r.nextInt(3), "opens" to p * 3, "plays" to p * 14, "min" to p * 47L, "crash" to (if (i == 9L) 1 else 0), "err" to r.nextInt(4), "limit" to r.nextInt(2),
                "gap" to mapOf("g1" to p * 6 / 10, "g2" to p * 2 / 10, "g5" to p / 10, "g31" to 1L), "app" to mapOf("v2_9_0" to p - 2, "v2_9_1" to 2), "os" to mapOf("s34" to p / 2, "s33" to p / 4, "s28" to 1),
                "feat" to UsageFeature.entries.take(14).mapIndexed { k, f -> f.key to (p * (14 - k) / 15) }.toMap(),
            )
        }
    }
    private fun owner() { app.usage.closeNotice(); FakeCloud.signIn(app, "ali", "Ali Deniz") }
    private fun openReport() { tap("Ayarlar"); settle(12); tap("Güncelleme ve hakkında"); settle(10); repeat(5) { tap("Sürüm"); settle(1) }; settle(4); tap("Uygulamanın kullanımı"); settle(20) }

    @Test fun report() { owner(); fill(); shot("u5-rapor") { openReport(); assertTrue(there("ayrı kişi")); assertTrue(app.usage.reportOpened) } }
    @Test fun reportDark30() { owner(); fill(); app.settings.theme.set("dark"); shot("u6-rapor-koyu") { openReport(); tap("30 gün"); settle(6); tap("Dinleme") } }
    @Test fun report90() { owner(); fill(); shot("u6b-rapor-90") { openReport(); tap("90 gün") } }
    @Test fun reportLower() { owner(); fill(); shot("u7-rapor-alt") { openReport(); rule.onAllNodes(hasScrollToIndexAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollToIndex) { it(5) } } }
    @Test fun reportEmpty() { owner(); app.settings.usageStats.set(false); shot("u8-rapor-bos") { openReport(); assertTrue(there("Bu dönemde sayı yok")) } }
    @Test fun reportDenied() { owner(); fill(); cloud.denyStats = true; shot("u9-rapor-izin-yok") { openReport(); assertTrue(there("Bu sayfa geliştiriciye özel")); assertFalse(app.usage.reportOpened) } }

    /** Sayılar buluta gerçekten toplam olarak yazılıyor. */
    @Test fun countsReachCloud() {
        shot("u10-kart-gidince") { tap("TAMAM") }
        val end = System.currentTimeMillis() + 5_000
        while (!cloud.has("stats/${LocalDate.now()}") && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(40) }
        assertEquals(1, cloud.count("stats"))
    }
}
