package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.media3.common.Player
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.data.HomeCache
import com.alideniz.adtmusic.data.db.HistoryEntity
import com.alideniz.adtmusic.data.db.LyricsEntity
import com.alideniz.adtmusic.data.db.SearchHistoryEntity
import com.alideniz.adtmusic.playback.PlaybackService
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.Progress
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Ana ekranların görüntüsünü örnek veriyle üretir (app/build/shots). Karşılaştırma yapmaz;
 * taşma, hizasızlık ve kontrast sorunlarını gözle görmek içindir. CI'da: -Pshots
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class ScreenshotTest {

    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<AdtApp>().container
    private val now = System.currentTimeMillis()

    @Before fun prepare() {
        Samples.blockNetwork()
        app.account.onboarded = true
        shadowOf(ApplicationProvider.getApplicationContext<AdtApp>()).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            // Çalma servisi taklit ortamda bağlanamaz; durum showForTest ile verilir
            declareComponentUnbindable(ComponentName(ApplicationProvider.getApplicationContext<AdtApp>(), PlaybackService::class.java))
        }
        val s = Samples.songs
        runBlocking {
            s.forEachIndexed { i, song ->
                app.dao.ensureSong(song)
                repeat(12 - i) { k ->
                    val at = now - (i * 5 + k * 26L) * 3_600_000L
                    app.dao.markPlayed(song.id, at)
                    app.dao.insertHistory(HistoryEntity(songId = song.id, playedAt = at, listenedMs = song.durationSec * 1000))
                    app.dao.addPlayTime(song.id, song.durationSec * 1000)
                }
                if (i % 3 == 0) app.dao.setLiked(song.id, now - i * 1000)
            }
            app.dao.createPlaylistWith("Yolda", s.take(6), null, "Uzun yol için")
            app.dao.createPlaylistWith("Ders çalışırken", s.drop(5), null)
            app.dao.saveSearch(SearchHistoryEntity("lale sokağı", now))
            app.dao.saveLyrics(LyricsEntity(s[0].id, Samples.lrc, null, now))
            app.homeCache.write(Samples.feed)
        }
    }

    private fun playing(shuffle: Boolean = false) {
        val s = Samples.songs
        app.player.showForTest(
            PlayerUiState(
                connected = true, isPlaying = true, current = s[0], index = 0, queue = s, shuffle = shuffle,
                repeatMode = Player.REPEAT_MODE_OFF, hasNext = true, hasPrevious = true, playWhenReady = true, order = s.indices.toList(),
            ),
            Progress(80_000, 212_000, 140_000),
        )
    }

    /** Uygulamayı açar, [steps] ile gezinir ve görüntüyü alır. */
    private fun shot(name: String, openPlayer: Boolean = false, shortcut: String? = null, after: Int = 14, steps: () -> Unit = {}) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_PLAYER, openPlayer)
        shortcut?.let { intent.putExtra("shortcut", it) }
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch<MainActivity>(intent).use {
            settle()
            steps()
            settle(after)
            rule.onAllNodes(isRoot()).onFirst().captureRoboImage(
                File("build/shots/$name.png").path,
                roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6)),
            )
        }
    }

    /** Veritabanı ve kapaklar gerçek iş parçacıklarında yüklenir: sahte saat ilerlerken onlara da vakit ver. */
    private fun settle(rounds: Int = 14) {
        repeat(rounds) {
            rule.mainClock.advanceTimeBy(120)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(35)
        }
    }

    private fun tap(description: String) {
        rule.onAllNodes((hasContentDescription(description) or androidx.compose.ui.test.hasText(description)) and hasClickAction(), useUnmergedTree = false).onFirst().performClick()
    }

    private fun dark() = app.settings.theme.set("dark")
    private fun fixedColor() = app.settings.dynamicColor.set(false)

    // ------------------------------------------------------------ ana ekranlar

    @Test fun home() { playing(); shot("01-ana-sayfa") }
    @Test fun homeDark() { dark(); playing(); shot("02-ana-sayfa-koyu") }
    @Test fun search() { shot("03-ara", shortcut = "search") }
    @Test fun library() { playing(); shot("04-kutuphane") { tap("Kütüphane") } }
    @Test fun libraryDark() { dark(); fixedColor(); shot("05-kutuphane-koyu") { tap("Kütüphane") } }
    @Test fun settings() { shot("06-ayarlar") { tap("Ayarlar") } }
    @Test fun settingsDark() { dark(); shot("07-ayarlar-koyu") { tap("Ayarlar") } }
    @Test fun stats() { shot("08-istatistik", shortcut = "weekly") }

    // Ayarlar kategorileri (doğrudan kategoriyle açılır)
    private fun settingsAt(key: String, file: String, dark: Boolean = false) {
        if (dark) dark()
        com.alideniz.adtmusic.ui.screens.SettingsSection.next = key
        shot(file) { tap("Ayarlar") }
    }
    @Test fun settingsAppearance() = settingsAt("gorunum", "60-ayarlar-gorunum")
    @Test fun settingsPlayer() = settingsAt("oynatici", "61-ayarlar-oynatici")
    @Test fun settingsPlayback() = settingsAt("calma", "62-ayarlar-calma")
    @Test fun settingsNotifications() = settingsAt("bildirimler", "63-ayarlar-bildirimler")
    @Test fun settingsHubDark() { dark(); shot("64-ayarlar-koyu") { tap("Ayarlar") } }

    // ------------------------------------------------------------ oynatıcılar

    private fun player(style: String, file: String) {
        app.settings.playerStyle.set(style)
        playing()
        shot(file, openPlayer = true)
    }

    @Test fun playerMinimal() = player("minimal", "10-oynatici-minimal")
    @Test fun playerMinimalDark() { dark(); player("minimal", "11-oynatici-minimal-koyu") }
    @Test fun playerApple() = player("apple", "12-oynatici-apple")
    @Test fun playerVinyl() = player("vinyl", "13-oynatici-plak")
    @Test fun playerCassette() = player("cassette", "14-oynatici-kaset")
    @Test fun playerGlass() = player("glass", "15-oynatici-cam")
    @Test fun playerNeon() = player("neon", "16-oynatici-neon")
    @Test fun playerIpod() = player("ipod", "17-oynatici-ipod")
    @Test fun playerBrutal() = player("brutal", "18-oynatici-brutalist")
    @Test fun lyrics() { app.settings.playerStyle.set("minimal"); playing(); shot("19-sozler", openPlayer = true) { tap("Sözler") } }
    // Harf harf söz animasyonu: 80. saniyede "Gece, bana adını söyle" söyleniyor
    private fun letters(name: String, lrc: String = Samples.lrc, style: String = "minimal", at: Long = 78_300) {
        app.settings.lyricsAnimation.set("letters")
        app.settings.playerStyle.set(style); playing()
        runBlocking { app.dao.saveLyrics(LyricsEntity(Samples.songs[0].id, lrc, null, now)) }
        app.player.showForTest(app.player.state.value.copy(isPlaying = false), Progress(at, 212_000, 140_000))
        shot(name, openPlayer = true) { tap("Sözler") }
    }
    @Test fun lyricsLetters() = letters("19e-harf-harf")
    @Test fun lyricsLettersDark() { dark(); letters("19f-harf-harf-koyu") }
    @Test fun lyricsLettersApple() = letters("19g-harf-harf-apple", style = "apple")
    @Test fun lyricsLettersReduced() { dark(); app.settings.reduceMotion.set(true); letters("19h-harf-harf-azaltilmis") }
    @Test fun lyricsLettersMixed() {
        dark(); app.settings.lyricsUppercase.set(true)
        letters("19i-harf-harf-uzun", "[00:77.00]Işıl ışıl İstanbul'da çığlık çığlığa koşan çocukların düşü güğümlerde 👨‍👩‍👧 🇹🇷 kaldı ❤️\n[00:90.00]son", at = 79_600)
    }
    @Test fun lyricsLettersRtl() { dark(); letters("19j-harf-harf-sagdan-sola", "[00:70.00]שלום עולם יפה\n[00:77.00]يا حبيبي تعال معي إلى البحر الليلة\n[00:90.00]son", at = 78_900) }
    @Test fun lyricsIntro() { dark(); letters("19k-calgi-arasi", at = 40_000) }
    @Test fun lyricsToolsLook() {
        app.settings.playerStyle.set("minimal"); playing()
        shot("19l-soz-gorunum", openPlayer = true) { tap("Sözler"); settle(); tap("Söz ayarı"); settle(); tap("Harf harf"); settle(6) }
        assertEquals("letters", app.settings.lyricsAnimation.value)
    }
    @Test fun settingsLyrics() { app.settings.lyricsAnimation.set("letters"); settingsAt("sozler", "65-ayarlar-sozler") }
    // ------------------------------------------------------------ tablet
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletHome() { playing(); shot("t1-tablet-ana") }
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletLibrary() { playing(); shot("t2-tablet-kutuphane") { tap("Kütüphane") } }
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletPlayer() = player("minimal", "t3-tablet-oynatici")
    @Test @Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletWide() { playing(); shot("t4-tablet-yan") }
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletSheet() { playing(); shot("t5-tablet-menu") { tap("Kütüphane"); settle(8); tap("Yolda"); settle(8); tap("Liste seçenekleri"); settle(8) } }

    @Test @Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletWidePlayer() = player("minimal", "t6-tablet-yan-oynatici")
    @Test @Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletWideLyrics() { app.settings.playerStyle.set("minimal"); playing(); shot("t7-tablet-yan-sozler", openPlayer = true) { tap("Sözler") } }
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletLyrics() { app.settings.playerStyle.set("minimal"); playing(); shot("t8-tablet-sozler", openPlayer = true) { tap("Sözler") } }
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-xhdpi")
    fun tabletSearch() { playing(); shot("t9-tablet-ara") { tap("Ara") } }

    @Test fun karaoke() {
        app.settings.playerStyle.set("minimal"); playing()
        shot("96b-karaoke", openPlayer = true) { tap("Hız"); settle(); tap("Karaoke"); settle(8) }
        org.junit.Assert.assertTrue(app.karaoke.value)
        app.karaoke.value = false
    }
    @Test fun karaokeFromLyrics() {
        app.settings.playerStyle.set("minimal"); playing()
        shot("96c-karaoke-soz", openPlayer = true) { tap("Sözler"); settle(); tap("Karaoke: vokali kıs"); settle(8)
            assertEquals(1, rule.onAllNodes(androidx.compose.ui.test.hasText("Vokal kısıldı, sıra sende")).fetchSemanticsNodes().size) }
        org.junit.Assert.assertTrue(app.karaoke.value)
        app.karaoke.value = false
    }
    @Test fun lyricCard() {
        app.settings.playerStyle.set("minimal"); playing()
        shot("19d-soz-karti", openPlayer = true) {
            tap("Sözler"); settle()
            rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("söz satırı") { n ->
                n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Buraya atla" &&
                    n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnLongClick) != null
            }).onFirst()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
            settle(10); tap("+ Alt satır"); settle(4); tap("+ Alt satır"); settle(6)
        }
    }
    @Test fun longTrack() {
        app.settings.playerStyle.set("minimal"); playing()
        app.player.showForTest(app.player.state.value, Progress(1_390_000, 3_482_000, 1_500_000))
        shot("10b-uzun-kayit", openPlayer = true)
    }
    /** Kapağın altındaki söz satırı: yuvarlak köşeli temada ilk harf kesilmez. */
    @Test fun lyricsPreviewRound() {
        dark(); app.settings.cornerStyle.set("round"); app.settings.lyricsPlacement.set("preview")
        app.settings.playerStyle.set("minimal"); playing()
        runBlocking { app.dao.saveLyrics(LyricsEntity(Samples.songs[0].id, "[00:01.00]Kalem kırıldı, defter bitti\n[09:00.00]Başka bir sayfa açıldı şimdi", null, now)) }
        shot("19p-soz-onizleme", openPlayer = true)
    }
    @Test fun lyricsTools() {
        app.settings.playerStyle.set("minimal"); playing()
        shot("19b-soz-ayari", openPlayer = true) { tap("Sözler"); settle(); tap("Söz ayarı"); settle(); tap("Söz geç kalıyor"); settle() }
        assertEquals(250L, runBlocking { app.lyrics.offset(Samples.songs[0].id) })
    }
    // Yabancı sözün altında Türkçesi (çeviri taklit: ağ yok)
    private fun translated(name: String, animation: String = "letters") {
        app.settings.playerStyle.set("minimal"); app.settings.lyricsTranslate.set(true); app.settings.lyricsAnimation.set(animation)
        val lines = listOf("A night boat crossed my eyes" to "Bir gece vapuru gözlerimden geçti", "Its lights fell on the water" to "Işıkları suya düştü", "Did you turn and look" to "Dönüp baktın mı", "Tell me your name, night" to "Bana adını söyle gece", "Before the morning comes" to "Sabah olmadan önce")
        app.translator = object : com.alideniz.adtmusic.data.LyricsTranslator(app.context, app.http) {
            override suspend fun translate(songId: String, lines: List<String>): List<String?> = lines.map { l -> table[l] }
            private val table = lines.toMap()
        }
        playing()
        runBlocking { app.dao.saveLyrics(LyricsEntity(Samples.songs[0].id, lines.withIndex().joinToString("\n") { (i, l) -> "[01:%02d.00]%s".format(i * 7, l.first) }, null, now)) }
        shot(name, openPlayer = true) { tap("Sözler"); settle() }
    }
    @Test fun lyricsTranslated() = translated("19m-soz-ceviri")
    @Test fun lyricsTranslatedDark() { dark(); translated("19n-soz-ceviri-koyu", "word") }

    @Test fun shareSongCard() {
        playing()
        shot("73b-sarki-karti") {
            tap("Kütüphane"); settle(8); tap("Beğenilenler"); settle(8); tap("Seçenekler"); settle(8)
            rule.onAllNodes(androidx.compose.ui.test.hasText("Paylaş") and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(16)
        }
    }
    @Test fun homeMixes() { playing(); shot("01b-ana-karisimlar", after = 24) { settle(); rule.onAllNodes(androidx.compose.ui.test.hasScrollToKeyAction()).onFirst().performScrollToKey("karisim") } }
    @Test fun settingsLiveCover() { app.settings.liveCover.set("back"); com.alideniz.adtmusic.ui.screens.SettingsSection.next = "oynatici"; shot("61b-ayarlar-hareketli-kapak") { tap("Ayarlar"); settle(); repeat(2) { rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(centerX, height * 0.75f), androidx.compose.ui.geometry.Offset(centerX, height * 0.3f), 200) }; settle(8) } } }

    @Test fun lyricsMissing() {
        app.settings.playerStyle.set("minimal"); playing()
        runBlocking { app.dao.saveLyrics(LyricsEntity(Samples.songs[0].id, null, null, now)) }
        shot("19c-soz-yok", openPlayer = true) { tap("Sözler"); settle(); tap("SÖZ ARA"); settle() }
    }
    @Test fun downloadsFailed() {
        val s = Samples.songs
        app.downloads.showForTest(mapOf(
            s[0].id to com.alideniz.adtmusic.playback.DlInfo(com.alideniz.adtmusic.playback.DlState.DONE, 1f),
            s[1].id to com.alideniz.adtmusic.playback.DlInfo(com.alideniz.adtmusic.playback.DlState.DONE, 1f),
            s[2].id to com.alideniz.adtmusic.playback.DlInfo(com.alideniz.adtmusic.playback.DlState.DOWNLOADING, 0.6f),
            s[3].id to com.alideniz.adtmusic.playback.DlInfo(com.alideniz.adtmusic.playback.DlState.FAILED, 0f),
            s[4].id to com.alideniz.adtmusic.playback.DlInfo(com.alideniz.adtmusic.playback.DlState.FAILED, 0f),
        ))
        shot("09b-inemeyen") { tap("Kütüphane"); settle(); tap("İndirilenler"); settle() }
    }
    @Test fun notWanted() {
        val s = Samples.songs
        app.notWanted.add(s[1]); app.notWanted.add(s[4]); app.notWanted.add(s[1])
        assertEquals(listOf(s[1].id, s[4].id), app.notWanted.songs.value.map { it.id })
        assertEquals(s.size - 2, app.notWanted.filter(s).size)
        app.notWanted.remove(s[4].id); app.notWanted.add(s[2])
        com.alideniz.adtmusic.ui.screens.SettingsSection.next = "calma"
        shot("62b-onerilmeyen") {
            tap("Ayarlar"); settle()
            // Satır ekranın altında: saat elle ilerlerken kaydırmak takılıyor, eylemi doğrudan çağır
            rule.onAllNodes(androidx.compose.ui.test.hasText("Önerilmeyen şarkılar") and hasClickAction()).onFirst()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            settle()
        }
    }
    @Test fun lyricsChoices() {
        val r = app.lyrics.choices(
            """[{"trackName":"a","artistName":"x","duration":200,"plainLyrics":"p","syncedLyrics":null},
               {"trackName":"b","artistName":"x","duration":260,"plainLyrics":"p","syncedLyrics":"[00:01.00]uzun"},
               {"trackName":"c","artistName":"x","duration":201,"plainLyrics":null,"syncedLyrics":"[00:01.00]s"},
               {"trackName":"d","artistName":"x","duration":200,"plainLyrics":null,"syncedLyrics":null}]""",
            Samples.songs[0].copy(durationSec = 200),
        )
        // Süresi uyan düz metin, bir dakika uzun olan akan sözün önünde
        assertEquals(listOf("c", "a", "b"), r.map { it.title })
        assertEquals(listOf(1L, 0L, 60L), r.map { it.gapSec })
    }
    /** Aynı adda, farklı uzunlukta sözler: süresi uyan en üstte ve hangisinin ne kadar uzun olduğu yazıyor. */
    @Test fun lyricsSameName() {
        val s = Samples.songs[0]
        fun one(title: String, artist: String, sec: Long, synced: Boolean, text: String) = org.json.JSONObject().put("trackName", title).put("artistName", artist)
            .put("duration", sec).put("plainLyrics", text).apply { if (synced) put("syncedLyrics", "[00:01.00]$text") }
        val body = org.json.JSONArray(listOf(
            one(s.title, s.artist, s.durationSec + 17, true, "uzun kayıt"), one("${s.title} (Remix)", s.artist, s.durationSec + 57, true, "remix"),
            one("${s.title} (Akustik)", s.artist, s.durationSec - 4, true, "akustik"), one(s.title, s.artist, s.durationSec, true, "aynı kayıt"),
            one(s.title, s.artist, s.durationSec + 1, false, "düz"),
        )).toString()
        val http = okhttp3.OkHttpClient.Builder().addInterceptor { c ->
            okhttp3.Response.Builder().request(c.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("OK")
                .body(okhttp3.ResponseBody.create(null, body)).build()
        }.build()
        app.lyrics = com.alideniz.adtmusic.data.LyricsRepository(http, app.dao)
        app.settings.playerStyle.set("minimal"); playing()
        runBlocking { app.dao.saveLyrics(LyricsEntity(s.id, null, null, now)) }
        shot("19o-soz-ayni-ad", openPlayer = true) {
            tap("Sözler"); settle(); tap("SÖZ ARA"); settle(); tap("Söz ara")
            repeat(20) { settle(2); Thread.sleep(50) }
            assertEquals(1, rule.onAllNodes(androidx.compose.ui.test.hasText("17 sn uzun", substring = true)).fetchSemanticsNodes().size)
        }
    }
    @Test fun queue() { playing(shuffle = true); shot("20-sira", openPlayer = true) { tap("Sıra") } }

    // ------------------------------------------------------------ Love teması

    private fun love() = app.settings.theme.set("love")

    @Test fun homeLove() { love(); playing(); shot("40-ana-sayfa-love") }
    @Test fun settingsLove() { love(); shot("41-ayarlar-love") { tap("Ayarlar") } }
    @Test fun playerLove() { love(); player("minimal", "42-oynatici-love") }

    // Love'da beğenince ekranın ortasından kalpler fışkırır (patlamanın ortası yakalanır)
    @Test fun libraryLoveHearts() {
        love(); playing()
        shot("44-kutuphane-love-kalp", after = 5) {
            tap("Kütüphane")
            settle()
            Thread.sleep(1_600) // açılıştaki ilk okuma beğeni sayılmasın
            runBlocking { app.dao.setLiked(Samples.songs[1].id, System.currentTimeMillis()) }
            repeat(3) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(60) }
        }
    }

    // Çok liste varken ilk 4'ü görünür, gerisi "Tümünü gör" ile açılır
    @Test fun libraryManyPlaylists() {
        runBlocking { listOf("Sabah", "Spor", "Gece", "Yağmurlu günler", "Eski favoriler").forEach { app.dao.createPlaylistWith(it, Samples.songs.take(3), null) } }
        shot("45-kutuphane-cok-liste") { tap("Kütüphane") }
    }

    @Test fun libraryPlaylistSearch() {
        runBlocking { listOf("Sabah", "Spor", "Gece", "Yağmurlu günler", "Eski favoriler").forEach { app.dao.createPlaylistWith(it, Samples.songs.take(3), null) } }
        shot("45b-kutuphane-liste-arama") {
            tap("Kütüphane"); settle()
            rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("yagmurlu")
            settle(8)
            assertEquals(1, rule.onAllNodes(androidx.compose.ui.test.hasText("Yağmurlu günler")).fetchSemanticsNodes().size)
            assertEquals(0, rule.onAllNodes(androidx.compose.ui.test.hasText("Sabah")).fetchSemanticsNodes().size)
        }
    }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    fun smallQueue() { playing(shuffle = true); shot("20b-sira-kucuk", openPlayer = true) { tap("Sıra") } }

    @Test @Config(sdk = [34], qualifiers = "w393dp-h852dp-night-xhdpi")
    fun homeLoveNight() { love(); playing(); shot("43-ana-sayfa-love-gece") }

    // ------------------------------------------------------------ zor durumlar

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextHome() { playing(); shot("30-kucuk-ekran-buyuk-yazi-ana") }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextPlayer() = player("minimal", "31-kucuk-ekran-buyuk-yazi-oynatici")

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextVinyl() = player("vinyl", "32-kucuk-ekran-buyuk-yazi-plak")

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextIpod() = player("ipod", "33-kucuk-ekran-buyuk-yazi-ipod")

    @Test @Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi")
    fun landscape() = player("minimal", "34-yatay-oynatici")

    @Test @Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi")
    fun landscapeHome() { playing(); shot("35-yatay-ana") }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextLibrary() { shot("36-kucuk-ekran-buyuk-yazi-kutuphane") { tap("Kütüphane") } }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextMenu() { playing(); shot("37-kucuk-ekran-buyuk-yazi-menu") { tap("Kütüphane"); settle(8); tap("Beğenilenler"); settle(8); tap("Seçenekler") } }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallBigTextStats() { shot("38-kucuk-ekran-buyuk-yazi-istatistik", shortcut = "weekly") }

    // ------------------------------------------------------------ ayrıntı sayfaları ve paneller

    @Test fun playlistDetail() { playing(); shot("70-liste") { tap("Kütüphane"); settle(8); tap("Yolda") } }
    @Test fun playlistDetailDark() { dark(); playing(); shot("71-liste-koyu") { tap("Kütüphane"); settle(8); tap("Yolda") } }
    @Test fun likedList() { playing(); shot("72-begenilenler") { tap("Kütüphane"); settle(8); tap("Beğenilenler") } }
    @Test fun likedSort() {
        playing()
        shot("121-sirala") { tap("Kütüphane"); settle(8); tap("Beğenilenler"); settle(8); tap("En son eklenen"); settle(8) }
        shot("122-ada-gore") {
            tap("Kütüphane"); settle(8); tap("Beğenilenler"); settle(8); tap("En son eklenen"); settle(8); tap("Ada göre"); settle(12)
        }
    }
    @Test fun songMenu() { playing(); shot("73-sarki-menusu") { tap("Kütüphane"); settle(8); tap("Beğenilenler"); settle(8); tap("Seçenekler") } }
    @Test fun browse() { playing(); shot("74-goz-at") { tap("Ara") } }
    @Test fun browseDark() { dark(); playing(); shot("75-goz-at-koyu") { tap("Ara") } }
    @Test fun moodLoading() { shot("76-yukleniyor", after = 1) { tap("Rap") } }

    /** Köşeleri "keskin" seçmiş olanlar: her yer keskin kalmalı. */
    @Test fun sharpHome() { app.settings.cornerStyle.set("sharp"); playing(); shot("77-ana-keskin") }
    @Test fun sharpPlayer() { app.settings.cornerStyle.set("sharp"); player("minimal", "78-oynatici-keskin") }

    /** Yeni kullanıcı: hiç dinleme, beğeni ve liste yokken boşluklar düzgün görünmeli. */
    @Test fun emptyLibrary() {
        runBlocking { app.dao.clearHistoryAndStats(); app.dao.playlistsOnce().forEach { app.dao.deletePlaylist(it.id) } }
        shot("79-bos-ana")
    }

    @Test fun equalizer() {
        com.alideniz.adtmusic.ui.screens.SettingsSection.next = "calma"
        app.settings.eqEnabled.set(true)
        shot("80-ekolayzer") {
            tap("Ayarlar"); settle(6)
            app.effects.showForTest(listOf(60, 230, 910, 3600, 14000), listOf(600, 300, -150, 200, 450))
            // Ekranın altında kalan satır: kaydırmadan, eylemi doğrudan çalıştır (sahte saatte kaydırma bitmiyor)
            rule.onNode(androidx.compose.ui.test.hasText("Ekolayzer") and hasClickAction())
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
    }
    @Test fun settingsAbout() = settingsAt("hakkinda", "81-ayarlar-hakkinda", dark = true)
    @Test fun settingsMotion() = settingsAt("animasyon", "82-ayarlar-animasyon")

    @Test fun sortPlaylist() { playing(); shot("83-liste-sirala") { tap("Kütüphane"); settle(8); tap("Yolda"); settle(8); tap("Sırala") } }

    // ------------------------------------------------------------ daha az açılan sayfalar

    @Test fun badges() {
        com.alideniz.adtmusic.ui.screens.SettingsSection.next = "kutuphane"
        shot("90-rozetler") { tap("Ayarlar"); settle(6); tap("Rozetler ve seri"); settle(8) }
    }
    @Test fun importList() {
        com.alideniz.adtmusic.ui.screens.SettingsSection.next = "kutuphane"
        shot("91-aktar") { tap("Ayarlar"); settle(6); tap("Spotify / YouTube listesi aktar"); settle(8) }
    }
    @Test fun moments() {
        runBlocking { app.dao.insertMoment(com.alideniz.adtmusic.data.db.MomentEntity(songId = Samples.songs[0].id, positionMs = 60_000, mood = "happy", note = "Sahilde, rüzgâr serin", createdAt = now)) }
        shot("92-anilar") { tap("Kütüphane"); settle(8); tap("Anıların"); settle(8) }
    }
    @Test fun profileGuest() { org.junit.Assume.assumeTrue(app.account.available); shot("93b-profil-misafir") { tap("Profil"); settle(8) } }
    @Test fun signUpForm() { org.junit.Assume.assumeTrue(app.account.available); shot("93c-hesap-ac") { tap("Profil"); settle(8); tap("HESAP AÇ"); settle(8) } }
    @Test fun friendsGuest() { shot("93-arkadaslar-misafir") { tap("Kütüphane"); settle(8); tap("Arkadaşlar"); settle(8) } }
    @Test fun mixtapeGuest() { shot("94-mixtape-misafir") { tap("Kütüphane"); settle(8); tap("Mixtape"); settle(8) } }
    @Test fun wrapped() { shot("95-wrapped", after = 24) { tap("Kütüphane"); settle(8); rule.onNode(androidx.compose.ui.test.hasText("ADT Wrapped") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(12) } }
    /** Hikâyenin bütün sayfaları: her biri animasyonu bitmiş hâliyle. */
    @Test fun wrappedPages() {
        playing()
        shot("95z-wrapped-son") {
            tap("Kütüphane"); settle(8)
            rule.onNode(androidx.compose.ui.test.hasText("ADT Wrapped") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(14)
            for (i in 1..24) {
                if (rule.onAllNodes(androidx.compose.ui.test.hasText("Baştan")).fetchSemanticsNodes().isNotEmpty()) break
                // Orta dokunuş mevcut hikâyeyi tamamlar; sağ dokunuş bir sonraki hikâyeye geçer.
                rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.50f, height * 0.6f)) }; settle(3)
                rule.onAllNodes(isRoot()).onFirst().captureRoboImage(
                    File("build/shots/95-wrapped-${"%02d".format(i)}.png").path,
                    roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5)),
                )
                rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.93f, height * 0.6f)) }; settle(8)
            }
            settle(20)
        }
    }
    @Test fun wrappedStoryControls() {
        shot("95-wrapped-story-gesture") {
            tap("Kütüphane"); settle(8)
            rule.onNode(androidx.compose.ui.test.hasText("ADT Wrapped") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            for (attempt in 1..18) {
                if (rule.onAllNodes(androidx.compose.ui.test.hasTestTag("wrapped-story-card"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) break
                settle(1)
            }
            settle(3)
            val card = rule.onNodeWithTag("wrapped-story-card", useUnmergedTree = true)
            fun elapsed() = card.fetchSemanticsNode().config.getOrNull(com.alideniz.adtmusic.ui.screens.WrappedRevealSecondsKey)!!
            fun page() = card.fetchSemanticsNode().config.getOrNull(com.alideniz.adtmusic.ui.screens.WrappedPageIndexKey)!!
            fun accelerating() = card.fetchSemanticsNode().config.getOrNull(com.alideniz.adtmusic.ui.screens.WrappedFastForwardKey)!!
            fun center() = card.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .5f, height * .52f)) }
            fun right() = card.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .9f, height * .52f)) }
            check(page() == 0)
            val before = elapsed()
            check(before < 3f)
            center()
            rule.mainClock.advanceTimeBy(80)
            val middle = elapsed()
            check(accelerating() && middle > before && middle < 3f) { "Orta dokunma aniden bitirdi: $before -> $middle" }
            center()
            rule.mainClock.advanceTimeBy(300)
            settle(1)
            check(page() == 0 && elapsed() >= 3f && !accelerating()) { "Orta dokunma yanlış sayfaya geçti" }
            right(); settle(5)
            check(page() == 1)
            val at = elapsed()
            check(at < 5.2f) { "Yeni hikâye kendi başlangıcından başlamalı" }
            right() // one edge tap while story is revealing: smooth finish then automatic next
            rule.mainClock.advanceTimeBy(80)
            check(page() == 1 && accelerating() && elapsed() > at && elapsed() < 5.2f)
            right() // rapid repeated tap must not advance twice
            settle(8)
            check(page() == 2) { "Tek sağ dokunuş tam bir sayfa ilerletmeli" }
        }
    }

    @Test fun wrappedPersonalSurprisesAndSoulmate() {
        val until = com.alideniz.adtmusic.data.wrappedUntil(com.alideniz.adtmusic.data.WrappedPeriod.YEAR, now)
        val since = com.alideniz.adtmusic.data.wrappedSince(com.alideniz.adtmusic.data.WrappedPeriod.YEAR, until)
        val day = 86_400_000L
        val early = since + 4 * day
        val late = until - 6 * day
        val a = com.alideniz.adtmusic.data.Song("surprise-a", "İlk rota", "Deneme A", Samples.cover(0), 180)
        val b = com.alideniz.adtmusic.data.Song("surprise-b", "Yeni rota", "Deneme B", Samples.cover(1), 180)
        val c = com.alideniz.adtmusic.data.Song("surprise-c", "Geri gelen ses", "Deneme C", Samples.cover(2), 180)
        runBlocking {
            listOf(a, b, c).forEach { app.dao.ensureSong(it) }
            repeat(40) { n -> app.dao.insertHistory(HistoryEntity(songId = a.id, playedAt = early + (n % 4) * day + n * 180_000L, listenedMs = 120_000)) }
            repeat(48) { n -> app.dao.insertHistory(HistoryEntity(songId = b.id, playedAt = late + (n % 4) * day + n * 180_000L, listenedMs = 120_000)) }
            listOf(early, late).forEach { date -> app.dao.insertHistory(HistoryEntity(songId = c.id, playedAt = date, listenedMs = 120_000)) }
        }
        app.listen.setLoved("demo-partner", true, "Örnek Kişi")
        try {
            shot("95-wrapped-soulmate-summary") {
                tap("Kütüphane"); settle(8)
                rule.onNode(androidx.compose.ui.test.hasText("ADT Wrapped") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(14)
                val found = mutableSetOf<String>()
                val labels = listOf("GERİ DÖNÜŞ", "KADRAJ DEĞİŞTİ", "KEŞİFTEN ALIŞKANLIĞA")
                for (i in 1..25) {
                    if (rule.onAllNodes(androidx.compose.ui.test.hasText("Baştan")).fetchSemanticsNodes().isNotEmpty()) break
                    rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .5f, height * .6f)) }; settle(4)
                    for ((index, label) in labels.withIndex()) {
                        if (rule.onAllNodes(androidx.compose.ui.test.hasText(label)).fetchSemanticsNodes().any { it.boundsInRoot.width > 0f }) {
                            if (found.add(label)) rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/95-wrapped-surprise-$index.png").path,
                                roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = .6)))
                        }
                    }
                    rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .93f, height * .6f)) }; settle(8)
                }
                settle(20)
                check(found.containsAll(labels)) { "Eksik sürpriz: ${labels - found}" }
                check(rule.onAllNodes(androidx.compose.ui.test.hasText("RUH EŞİN")).fetchSemanticsNodes().isNotEmpty())
                check(rule.onAllNodes(androidx.compose.ui.test.hasText("Örnek Kişi")).fetchSemanticsNodes().isNotEmpty())
                // Verify the actual default export with the visible synthetic partner name.
                rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/95-wrapped-soulmate-visible.png").path,
                    roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = .6)))
                val cache = File(ApplicationProvider.getApplicationContext<AdtApp>().cacheDir, "shared")
                val previous = cache.listFiles()?.map { it.name }?.toSet().orEmpty()
                tap("Paylaş")
                var bitmap: android.graphics.Bitmap? = null
                repeat(18) {
                    if (bitmap == null) {
                        settle(2)
                        val file = cache.listFiles()?.firstOrNull { it.name.startsWith("adt-wrapped-") && it.name !in previous }
                        bitmap = file?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
                    }
                }
                val exported = checkNotNull(bitmap) { "Paylaşım görseli oluşturulmadı" }
                check(exported.width == 1080 && exported.height == 1920) { "Paylaşım özeti beklenen 9:16 biçiminde değil" }
                // The footer is near the bottom: a partially decoded PNG would be uniformly black here.
                check((76..1000 step 7).map { exported.getPixel(it, 1825) }.distinct().size > 8) { "Paylaşım PNG'si eksik okunmuş" }
                // Store the real sanitized result for visual inspection, without sending it anywhere.
                java.io.FileOutputStream(File("build/shots/95-wrapped-soulmate-public-share.png")).use {
                    exported.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        } finally { app.listen.setLoved("demo-partner", false) }
    }
    @Test fun speedSheet() { playing(); shot("96-hiz", openPlayer = true) { tap("Hız") } }
    @Test fun sleepSheet() { playing(); shot("97-uyku", openPlayer = true) { tap("Uyku") } }
    @Test fun mixOffline() { shot("98-karisim-internetsiz", after = 30) { tap("Günlük Karışım"); settle(20) } }
    @Test fun welcome() { app.account.onboarded = false; shot("99-karsilama", after = 24) }
    @Test fun settingsSearch() {
        shot("84-ayarlarda-ara") {
            tap("Ayarlar"); settle(6)
            rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("kalite")
            settle(6)
        }
    }

    @Test fun newsCard() {
        val ctx = ApplicationProvider.getApplicationContext<AdtApp>()
        shadowOf(ctx.packageManager).getInternalMutablePackageInfo(ctx.packageName).apply { firstInstallTime = 1; lastUpdateTime = 2 }
        playing(); shot("89-yenilik-karti")
    }
    @Test fun newsSheet() {
        val ctx = ApplicationProvider.getApplicationContext<AdtApp>()
        shadowOf(ctx.packageManager).getInternalMutablePackageInfo(ctx.packageName).apply { firstInstallTime = 1; lastUpdateTime = 2 }
        shot("89b-yenilikler") { tap("Güncellendi: bunları dene"); settle(8) }
        org.junit.Assert.assertEquals("Bir kez bakılınca kart kalkar", com.alideniz.adtmusic.ui.screens.WhatsNew.EDITION, app.settings.seenNews.value)
    }
    @Test fun pinnedPlaylist() { app.library.setPinned(runBlocking { app.dao.playlistsOnce() }.first { it.name == "Yolda" }.id, true); playing(); shot("88-tutturulan-liste") { tap("Kütüphane") } }
    @Test fun playlistMenu() { playing(); shot("87-liste-menusu") { tap("Kütüphane"); settle(8); rule.onAllNodes(androidx.compose.ui.test.hasText("Yolda") and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick); settle(10) } }
    @Test fun statsMonthDark() { dark(); shot("08b-istatistik-ay-koyu", shortcut = "weekly") { tap("30 gün"); settle(12) } }
    @Test fun statsAll() { shot("08c-istatistik-tumu", shortcut = "weekly") { tap("Tümü"); settle(12) } }
    @Test fun selectSongs() { playing(); shot("85-coklu-secim") { select() } }
    @Test fun selectSongsDark() { dark(); playing(); shot("86-coklu-secim-koyu") { select() } }
    private fun select() {
        tap("Kütüphane"); settle(8); tap("Beğenilenler"); settle(12); tap("Seçenekler"); settle(8)
        tap("Birden çok seç"); settle(8); tap("Dolunay"); settle(4)
    }

    private val wake get() = Samples.songs[0].let { com.alideniz.adtmusic.core.WakePlan(true, 7, 0, setOf(1, 2, 3, 4, 5), it.id, it.title, it.artist, it.thumbnail, it.durationSec) }
    @Test fun wakeSheet() { playing(); shot("90-uyan-panel", shortcut = "wake", after = 24) }
    @Test fun wakeSheetSaved() { dark(); app.wake.set(wake); playing(); shot("90b-uyan-panel-kurulu", shortcut = "wake", after = 24) }
    private fun ringing(name: String, r: com.alideniz.adtmusic.playback.WakeService.Ringing) {
        com.alideniz.adtmusic.playback.WakeService.showForTest(r)
        rule.mainClock.autoAdvance = false
        try {
            ActivityScenario.launch(com.alideniz.adtmusic.WakeActivity::class.java).use {
                settle(20)
                rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/$name.png").path, roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6)))
            }
        } finally { com.alideniz.adtmusic.playback.WakeService.showForTest(null) }
    }
    @Test fun wakeRinging() = ringing("91-uyan-caliyor", com.alideniz.adtmusic.playback.WakeService.Ringing(wake))
    @Test fun wakeFallback() = ringing("91b-uyan-yedek", com.alideniz.adtmusic.playback.WakeService.Ringing(wake, fallback = true))

    // Şarkıyı tahmin et
    private fun guess(name: String, steps: () -> Unit = {}) {
        app.youtube = FakeYouTube()
        app.guessSound = { SilentGuessSound() }
        shot(name, shortcut = "guess", after = 10) {
            settle(20); steps()
        }
    }
    private fun time(ms: Long) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(ms)); settle(4) }
    /** [n]. şıkka basar; hangisinin doğru olduğu rastgeledir. */
    private fun option(n: Int) { rule.onAllNodes(androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("options")) and hasClickAction())[n].performClick(); settle(12) }
    @Test fun guessSetup() { app.settings.guessBest.set(6480); guess("100-tahmin-basla") }
    @Test fun guessSetupDark() { dark(); guess("100b-tahmin-basla-koyu") }
    @Test fun guessListen() = guess("101-tahmin-dinle") { tap("BAŞLA"); settle(4); time(3_500) }
    @Test fun guessAnswered() = guess("102-tahmin-yanit") { tap("BAŞLA"); settle(4); time(1_500); option(0) }
    @Test fun guessAnsweredDark() { dark(); guess("102b-tahmin-yanit-koyu") { tap("BAŞLA"); settle(4); time(1_500); option(2) } }
    @Test fun guessResult() = guess("103-tahmin-sonuc") {
        tap("BAŞLA"); settle(4)
        repeat(9) { time(1_200); option(it % 4); option(0) } // ikinci dokunuş sıradakine geçer
        time(2_000); tap("Oyunu bitir"); settle(16)
    }
    @Test @Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi") fun guessSmall() { app.settings.fontScale.set(1.2f); guess("104-tahmin-kucuk") { tap("BAŞLA"); settle(4); time(3_000) } }
    @Test @Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi") fun guessWide() = guess("105-tahmin-yan") { tap("BAŞLA"); settle(4); time(3_000) }

    // Masa saati
    private fun desk(name: String, face: Int, song: Boolean = true, at: Long = 80_000) {
        app.settings.deskFace.set(face)
        app.wake.set(wake)
        if (song) { playing(); app.player.showForTest(app.player.state.value, Progress(at, 212_000, 140_000)) }
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch(com.alideniz.adtmusic.DeskClockActivity::class.java).use {
            settle(24)
            if (face == 1) { rule.mainClock.advanceTimeBy(6_000); settle(6) } // düğmeler kaybolsun
            rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/$name.png").path, roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6)))
        }
    }
    @Test fun deskCover() = desk("110-masa-kapak", 0)
    @Test fun deskBig() = desk("111-masa-dev", 1)
    @Test fun deskLyric() = desk("112-masa-soz", 2)
    @Test fun deskEmpty() = desk("113-masa-bos", 0, song = false)
    @Test @Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi") fun deskCoverWide() = desk("110y-masa-kapak-yan", 0)
    @Test @Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi") fun deskBigWide() = desk("111y-masa-dev-yan", 1)
    @Test @Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi") fun deskLyricWide() = desk("112y-masa-soz-yan", 2)
    @Test @Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi") fun deskSmall() = desk("110k-masa-kapak-kucuk", 0)
    @Test fun historyRemove() { playing(); shot("120-gecmis-menu") { tap("Kütüphane"); settle(8); tap("Geçmiş"); settle(10); rule.onAllNodes(androidx.compose.ui.test.hasText("Dolunay") and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick); settle(10) } }
}
