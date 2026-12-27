package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.media3.common.Player
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.core.SharedList
import com.alideniz.adtmusic.playback.PlaybackService
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.Progress
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** YouTube'dan gelen ekranlar (arama sonucu, sanatçı, albüm, yorumlar, paylaşılan liste): ağsız taklit veriyle. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class TubeScreenshotTest {

    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<AdtApp>().container
    private val tube = FakeYouTube()
    private val s = Samples.songs

    @Before fun prepare() {
        Samples.blockNetwork()
        app.account.onboarded = true
        shadowOf(ApplicationProvider.getApplicationContext<AdtApp>()).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            declareComponentUnbindable(ComponentName(ApplicationProvider.getApplicationContext<AdtApp>(), PlaybackService::class.java))
        }
        app.youtube = tube
        runBlocking { app.homeCache.write(Samples.feed) }
        app.player.showForTest(
            PlayerUiState(connected = true, isPlaying = true, current = s[0], index = 0, queue = s, shuffle = false, repeatMode = Player.REPEAT_MODE_OFF,
                hasNext = true, hasPrevious = true, playWhenReady = true, order = s.indices.toList()),
            Progress(80_000, 212_000, 140_000),
        )
    }

    private fun open(intent: Intent = Intent(), steps: () -> Unit) {
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch<MainActivity>(intent.setClass(ApplicationProvider.getApplicationContext(), MainActivity::class.java)).use { settle(16); steps() }
    }
    private fun shot(name: String) = rule.onAllNodes(isRoot()).onFirst()
        .captureRoboImage(File("build/shots/$name.png").path, roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6)))
    private fun settle(rounds: Int) = repeat(rounds) { rule.mainClock.advanceTimeBy(120); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(35) }
    private fun tap(t: String) { rule.onAllNodes((hasContentDescription(t) or hasText(t)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(16) }
    private fun search(q: String = "lale sokağı") { app.pendingSearch.value = q; tap("Ara"); settle(12) }

    @Test fun results() = open { search(); shot("d1-arama-sonucu") }
    @Test fun resultsDark() { app.settings.theme.set("dark"); open { search(); shot("d2-arama-sonucu-koyu") } }
    @Test fun artist() = open { search(); tap("Lale Sokağı"); settle(10); shot("d3-sanatci") }
    @Test fun artistDark() { app.settings.theme.set("dark"); open { search(); tap("Lale Sokağı"); settle(10); shot("d4-sanatci-koyu") } }
    @Test fun album() = open { search(); tap("Vapur Saatleri"); settle(10); shot("d5-album") }
    @Test fun comments() = open { search(); tap("Seçenekler"); tap("Yorumlar"); settle(10); shot("d6-yorumlar") }

    @Test fun offlineSearchFindsLibrary() {
        runBlocking { app.dao.ensureSong(s[0]); app.dao.setLiked(s[0].id, 1L) }
        tube.failing = true
        open { search("gece"); shot("d7-arama-internetsiz"); rule.onAllNodes(hasText("YouTube'da aranamadı")).onFirst().assertExists(); rule.onAllNodes(hasText("Gece Vapuru")).onFirst().assertExists() }
    }

    @Test fun sharedLinkBecomesPlaylist() {
        val link = SharedList.link("Yol için", listOf(s[3].id, s[1].id, "bilinmeyen1"))
        open(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))) {
            settle(20); shot("d8-paylasilan-liste")
            val lists = runBlocking { app.dao.playlistsOnce() }.filter { it.name == "Yol için" }
            assertEquals(1, lists.size)
            assertEquals("Sıra korunur, bulunamayan atlanır", listOf(s[3].id, s[1].id), runBlocking { app.dao.playlistSongsOnce(lists[0].id) }.map { it.id })
        }
        // Aynı bağlantı ikinci kez: yeni kopya yok
        open(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))) { settle(12); assertEquals(1, runBlocking { app.dao.playlistsOnce() }.count { it.name == "Yol için" }) }
    }

    @Test fun spotifyShareImportsList() {
        app.importer.readPage = { com.alideniz.adtmusic.ListImportTest.PAGE }
        fun share(after: () -> Unit) = open(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Şuna bak https://open.spotify.com/playlist/ab12?si=1")) {
            repeat(80) { if (app.importer.state.value.running) Thread.sleep(50) } // boş arama bir kez yinelenir
            settle(24); after()
        }
        fun songs() = runBlocking { app.dao.playlistsOnce().single { it.name == "Yol" }.let { app.dao.playlistSongsOnce(it.id) } }
        share {
            shot("d9-aktarildi")
            assertEquals(listOf("Gece Vapuru", "Son Vapur"), songs().map { it.title })
            assertEquals(listOf("Hiç Olmayan Şarkı · Kimse"), app.importer.state.value.missing)
        }
        // Yeniden paylaşılınca kopya yok; elle çıkarılan şarkı yerine gelir
        runBlocking { val l = app.dao.playlistsOnce().single { it.name == "Yol" }; app.dao.removeFromPlaylist(l.id, songs()[0].id) }
        share { assertEquals(2, songs().size); assertEquals(1, app.importer.state.value.added) }
        app.importer.cancel()
    }

    @Test fun albumIsSavedOnce() = open {
        search(); tap("Vapur Saatleri"); settle(8)
        assertTrue("liste:alb0" in tube.asked)
        tap("Kütüphaneye kaydet"); settle(8); tap("Geri"); settle(8); tap("Kütüphaneye kaydet")
        val l = runBlocking { app.dao.playlistsOnce() }.filter { it.name == "Vapur Saatleri" }
        assertEquals(1, l.size)
        assertEquals(10, runBlocking { app.dao.playlistSongsOnce(l[0].id) }.size)
    }

    @Test fun listIdeasAddToPlaylist() {
        val id = runBlocking { app.dao.createPlaylistWith("Yol için", s.take(4), null) }
        fun ids() = runBlocking { app.dao.playlistSongsOnce(id).map { it.id } }
        open(Intent().putExtra("shortcut", "playlist:$id")) {
            settle(12)
            rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1600f) }
            settle(16); shot("e1-liste-onerileri")
            val seeds = tube.asked.filter { it.startsWith("radyo:") }
            assertEquals("Üç şarkının radyosu istenir", 3, seeds.size)
            val row = rule.onAllNodes(hasContentDescription("Listeye ekle:", substring = true) and hasClickAction()).onFirst()
            row.performSemanticsAction(SemanticsActions.OnClick); settle(12)
            assertEquals(5, ids().size)
            assertEquals("Var olanların sırası değişmez", s.take(4).map { it.id }, ids().take(4))
            shot("e2-oneri-eklendi")
        }
    }

    @Test fun secondSharedListWaitsItsTurn() = open {
        app.importer.readPage = { url -> com.alideniz.adtmusic.ListImportTest.PAGE.replace("\"Yol\"", if ("ab12" in url) "\"Birinci\"" else "\"İkinci\"") }
        app.importer.start("https://open.spotify.com/playlist/ab12"); app.importer.start("https://open.spotify.com/playlist/cd34")
        app.importer.start("https://open.spotify.com/playlist/cd34") // aynısı iki kez sıraya girmez
        fun names() = runBlocking { app.dao.playlistsOnce().map { it.name }.filter { it == "Birinci" || it == "İkinci" } }
        repeat(60) { if (names().size < 2) settle(2) }
        settle(6)
        assertEquals(listOf("Birinci", "İkinci"), names())
        assertEquals("İkinci", app.importer.state.value.title)
        app.importer.cancel()
    }
}
