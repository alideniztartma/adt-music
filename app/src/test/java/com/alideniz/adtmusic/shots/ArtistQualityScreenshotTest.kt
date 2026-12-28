package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.data.ArtistRef
import com.alideniz.adtmusic.data.SearchFilter
import com.alideniz.adtmusic.data.SearchItem
import com.alideniz.adtmusic.data.SearchPage
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.YouTubeRepository
import com.alideniz.adtmusic.playback.PlaybackService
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
import java.io.IOException

/** Actual Android artist screen with fabricated catalog data, no media or network. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ArtistQualityScreenshotTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<AdtApp>()
    private val app get() = ctx.container
    private val name = "Örnek Sanatçı"
    @Volatile private var emptyCatalog = false
    @Volatile private var songsFailure = false
    private val tube = object : YouTubeRepository() {
        override suspend fun search(query: String, filter: SearchFilter): SearchPage {
            val items = when (filter) {
                SearchFilter.ARTISTS -> listOf(SearchItem.ArtistItem(ArtistRef("artist:example", name, Samples.cover(2))))
                SearchFilter.SONGS, SearchFilter.VIDEOS -> {
                    if (songsFailure) throw IOException("synthetic failure")
                    listOf(SearchItem.SongItem(Song("unrelated", "Alakasız eser", "Başka sanatçı", null, 180))) +
                        if (emptyCatalog) emptyList() else listOf(SearchItem.SongItem(Song("example-song", "Örnek parça", name, Samples.cover(3), 180)))
                }
                else -> emptyList()
            }
            return SearchPage(items, null, null)
        }
        override suspend fun suggestions(query: String): List<String> = emptyList()
    }

    @Before fun prepare() {
        Samples.blockNetwork()
        app.account.onboarded = true
        app.settings.theme.set("dark")
        app.settings.reduceMotion.set(true)
        app.youtube = tube
        shadowOf(ctx).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            declareComponentUnbindable(ComponentName(ctx, PlaybackService::class.java))
        }
        runBlocking { app.homeCache.write(Samples.feed) }
    }

    private fun settle(rounds: Int = 16) = repeat(rounds) {
        rule.mainClock.advanceTimeBy(120)
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(35)
    }
    private fun tap(label: String) {
        rule.onAllNodes((hasContentDescription(label) or hasText(label)) and hasClickAction())
            .onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }
    private fun openArtist(beforeTap: () -> Unit = {}, checks: () -> Unit) {
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java)).use {
            settle()
            app.pendingSearch.value = name
            tap("Ara")
            settle()
            beforeTap()
            // The search text field also contains the artist name; select only the artist result row.
            rule.onAllNodes(hasText(name) and hasText("Sanatçı") and hasClickAction())
                .onFirst().performSemanticsAction(SemanticsActions.OnClick)
            settle(22)
            checks()
        }
    }
    private fun shot(name: String) = rule.onAllNodes(isRoot()).onFirst().captureRoboImage(
        File("build/shots/$name.png").path,
        roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.75)),
    )

    @Test fun artistControlsFitCompactPhone() = openArtist {
        shot("quality-artist-header-320")
        revealCatalog()
        shot("quality-artist-320")
        val radio = rule.onAllNodes(hasText("RADYO") and hasClickAction()).onFirst()
        val shuffle = rule.onAllNodes(hasText("KARIŞTIR") and hasClickAction()).onFirst()
        radio.assertIsDisplayed()
        shuffle.assertIsDisplayed()
        val radioBounds = radio.fetchSemanticsNode().boundsInRoot
        val shuffleBounds = shuffle.fetchSemanticsNode().boundsInRoot
        assertTrue("Action buttons must not overlap on narrow phones", radioBounds.right <= shuffleBounds.left)
        assertTrue("Both actions must have positive touch bounds", radioBounds.width > 0 && shuffleBounds.width > 0)
        assertTrue(rule.onAllNodes(hasText("Alakasız eser")).fetchSemanticsNodes().isEmpty())
    }

    private fun revealCatalog() {
        // A single scroll action also works when the artist header is larger than the visible viewport.
        rule.onNodeWithTag("artist-catalog-list").performScrollToIndex(1)
        settle(12)
    }

    @Test fun artistEmptyHasNoInertControls() = openArtist(beforeTap = { emptyCatalog = true }) {
        shot("quality-artist-empty-header-320")
        revealCatalog()
        shot("quality-artist-empty-320")
        assertTrue(rule.onAllNodes(hasText("RADYO") and hasClickAction()).fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(hasText("KARIŞTIR") and hasClickAction()).fetchSemanticsNodes().isEmpty())
        rule.onAllNodes(hasText("Şarkı bulunamadı")).onFirst().assertIsDisplayed()
    }

    @Test fun artistFailureIsNotEmptyCatalog() = openArtist(beforeTap = { songsFailure = true }) {
        shot("quality-artist-retry-header-320")
        revealCatalog()
        shot("quality-artist-retry-320")
        rule.onAllNodes(hasText("Şarkılar yüklenemedi")).onFirst().assertIsDisplayed()
        assertTrue(rule.onAllNodes(hasText("RADYO") and hasClickAction()).fetchSemanticsNodes().isEmpty())
    }
}
