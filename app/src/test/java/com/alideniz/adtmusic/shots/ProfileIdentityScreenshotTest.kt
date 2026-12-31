package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.playback.PlaybackService
import com.alideniz.adtmusic.data.cloud.ProfileIdentity
import com.alideniz.adtmusic.ui.screens.ProfileHeader
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Render the real profile header independently of live Firebase config or accounts. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ProfileIdentityScreenshotTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun shot(file: String, theme: String, identity: ProfileIdentity, label: String?, name: String) {
        Samples.blockNetwork()
        // Match existing screenshot harness: don't connect to real playback in a JVM test.
        val app = ApplicationProvider.getApplicationContext<AdtApp>()
        app.container.account.onboarded = true
        shadowOf(app).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        }
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    AdtTheme(theme, Color(0xFFFF577D), fontScale = 1f, reduceMotion = true) {
                        Column(Modifier.fillMaxSize().background(AdtTheme.colors.paper)) {
                            ProfileHeader(name, "@ornek", null, "Müziğe dair.", null, emptyList(), identity = identity)
                        }
                    }
                }
            }
            repeat(30) { rule.mainClock.advanceTimeBy(120); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(35) }
            assertTrue(rule.onAllNodes(hasText(name)).fetchSemanticsNodes().isNotEmpty())
            label?.let { assertTrue(rule.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty()) }
            val ticks = rule.onAllNodes(hasContentDescription("Onaylı profil")).fetchSemanticsNodes().size
            assertEquals(if (identity.verified || identity.role != null) 1 else 0, ticks)
            rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/$file.png").path,
                roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.8)))
        }
    }

    @Test fun ownerRoleDark() = shot("badge-role-owner", "dark", ProfileIdentity(role = "Uygulama sahibi"), "Uygulama sahibi", "Deniz")

    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
    fun customBadgeSmall() = shot("badge-role-custom-small", "light", ProfileIdentity(verified = true, title = "Ruh eşim"), "Ruh eşim", "Ada")

    @Test fun plainProfileHasNoTick() = shot("badge-role-plain", "dark", ProfileIdentity(), null, "Mert")
}
