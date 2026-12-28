package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.playback.PlaybackService
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.Progress
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class UiQualityScreenshotTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<AdtApp>()
    private val app get() = ctx.container

    @Before fun prepare() {
        Samples.blockNetwork()
        app.account.onboarded = true
        app.settings.theme.set("dark")
        app.settings.reduceMotion.set(true)
        shadowOf(ctx).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            declareComponentUnbindable(ComponentName(ctx, PlaybackService::class.java))
        }
        runBlocking { app.homeCache.write(Samples.feed) }
    }

    private fun launch(name: String, openPlayer: Boolean = false, shortcut: String? = null, checks: () -> Unit) {
        rule.mainClock.autoAdvance = false
        val intent = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, openPlayer)
        shortcut?.let { intent.putExtra("shortcut", it) }
        ActivityScenario.launch<MainActivity>(intent).use {
            repeat(22) {
                rule.mainClock.advanceTimeBy(120)
                shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(35)
            }
            rule.onAllNodes(isRoot()).onFirst().captureRoboImage(
                File("build/shots/$name.png").path,
                roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.75)),
            )
            checks()
        }
    }

    @Test fun onlyPlaylistIsVisibleOnHome() {
        runBlocking { app.dao.createPlaylistWith("Tek listem", Samples.songs.take(1), null) }
        launch("quality-home-one-tile") {
            rule.onAllNodes(hasText("Tek listem") and hasClickAction()).onFirst().assertIsDisplayed()
        }
    }

    @Test fun likedLabelDoesNotBreakAtLargeFont() {
        app.settings.theme.set("love")
        app.settings.fontScale.set(1.2f)
        runBlocking {
            val song = Samples.songs.first()
            app.dao.ensureSong(song)
            app.dao.setLiked(song.id, System.currentTimeMillis())
            app.dao.createPlaylistWith("Bir liste", listOf(song), null)
        }
        launch("quality-home-large-font-320") {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNode(hasText("Beğenilenler"), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                assertTrue(action(layouts))
            }
            assertTrue("Beğenilenler must fit as a whole word", layouts.isNotEmpty() && layouts.all { it.lineCount == 1 && !it.hasVisualOverflow })
        }
    }

    @Test fun controlsFitSmallPhone() {
        val songs = Samples.songs
        app.settings.playerStyle.set("minimal")
        app.player.showForTest(
            PlayerUiState(connected = true, isPlaying = false, current = songs[0], index = 0,
                queue = songs, hasNext = true, hasPrevious = true, order = songs.indices.toList()),
            Progress(80_000, 212_000, 140_000),
        )
        launch("quality-player-320", openPlayer = true) {
            val bounds = listOf("player-shuffle", "player-previous", "player-play", "player-next", "player-repeat").map { tag ->
                // The expanded and mini player share labels; locate the full-player touch targets exactly.
                val control = rule.onNode(hasTestTag(tag) and hasClickAction(), useUnmergedTree = true)
                control.assertIsDisplayed()
                control.fetchSemanticsNode().boundsInRoot
            }
            // Every target remains at least 48dp wide, at the actual test-device density.
            val minimum = 48f * ctx.resources.displayMetrics.density - 1f
            assertTrue("Minimum $minimum px: $bounds", bounds.all { it.width >= minimum })
            assertTrue("Overlapping controls: $bounds", bounds.zipWithNext().all { (a, b) -> a.right <= b.left + 1f })
        }
    }

    @Test fun discoveryCardsOnSmallPhone() {
        launch("quality-search-320", shortcut = "search") {
            rule.onAllNodes(hasText("Türkçe Pop") and hasClickAction()).onFirst().assertIsDisplayed()
            rule.onAllNodes(hasText("Rap") and hasClickAction()).onFirst().assertIsDisplayed()
        }
    }
}
