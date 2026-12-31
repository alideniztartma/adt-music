package com.alideniz.adtmusic.shots

import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.media3.common.Player
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.TasteProfile
import com.alideniz.adtmusic.data.cloud.LiveState
import com.alideniz.adtmusic.data.cloud.ProfileCard
import com.alideniz.adtmusic.data.cloud.ProfileCards
import com.alideniz.adtmusic.data.cloud.Social
import com.alideniz.adtmusic.data.db.HistoryEntity
import com.alideniz.adtmusic.playback.PlaybackService
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.Progress
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Girişli ekranlar (arkadaşlar, sohbet, birlikte dinleme, Mixtape): bellekteki sahte bulutla. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class SocialScreenshotTest {

    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<AdtApp>().container
    private val now = System.currentTimeMillis()
    private lateinit var cloud: FakeCloud
    private val s = Samples.songs
    private val pair = Social.pairId("ada", "ben")

    private fun Song.f() = arrayOf<Pair<String, Any?>>("songId" to id, "title" to title, "artist" to artist, "thumb" to thumbnail, "duration" to durationSec)

    @Before fun prepare() {
        Samples.blockNetwork()
        app.account.onboarded = true
        shadowOf(ApplicationProvider.getApplicationContext<AdtApp>()).apply {
            grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            declareComponentUnbindable(ComponentName(ApplicationProvider.getApplicationContext<AdtApp>(), PlaybackService::class.java))
        }
        // Bulut anahtarı olmadan derlenince hesap özellikleri gizlenir: sınanacak ekran yok
        org.junit.Assume.assumeTrue(app.account.available)
        cloud = FakeCloud.install(app)
        FakeCloud.signIn(app, "ben", "Deniz")
        fun profile(uid: String, name: String, user: String, seen: Long, active: Boolean, vararg top: String) {
            cloud.put("profiles/$uid", "name" to name, "username" to user, "avatar" to "", "lastSeen" to seen, "active" to active, "top" to top.toList())
            cloud.put("usernames/$user", "uid" to uid)
        }
        profile("ben", "Deniz", "deniz", now, true, "Lale Sokağı", "Mavi Pazartesi", "Yörünge")
        profile("ada", "Ada", "ada.k", now, true, "Şehir Uykusu", "Lale Sokağı", "Asi Kıyısı")
        profile("mert", "Mert Yılmaz", "mertt", now - 47 * 60_000, false, "Peron Dokuz")
        profile("ece", "Ece", "ecee", now - 26 * 3_600_000L, false)
        fun friend(uid: String, accepted: Boolean, from: String) = cloud.put(
            "friends/${Social.pairId("ben", uid)}", "members" to listOf("ben", uid).sorted(), "from" to from,
            "status" to if (accepted) "accepted" else "pending", "createdAt" to now - 5 * 86_400_000L, "mixtape" to if (uid == "ada") "X7K2P9" else "",
        )
        friend("ada", true, "ben"); friend("mert", true, "mert"); friend("ece", false, "ece")
        fun msg(i: Int, from: String, text: String, song: Song? = null, vararg more: Pair<String, Any?>) =
            cloud.put("friends/$pair/msgs/m%02d".format(i), "from" to from, "text" to text, "at" to now - (40 - i * 4) * 60_000L, *(song?.f() ?: emptyArray()), *more)
        msg(1, "ada", "Dün gece bunu sonuna kadar açtım")
        msg(2, "ada", "", s[0])
        msg(3, "ben", "Bayıldım, nakaratı kafamdan çıkmıyor", null, "reactions" to mapOf("ada" to "❤️"))
        msg(4, "ben", "Akşam birlikte dinleyelim mi? Sana birkaç yeni şarkı da buldum, yolda dinlersin")
        msg(5, "ada", "Olur!", null, "replyId" to "m04", "replyFrom" to "ben", "replyText" to "Akşam birlikte dinleyelim mi? Sana birkaç yeni şarkı da buldum")
        msg(6, "ben", "Süper", null)
        cloud.put("friends/$pair/live/seen_ada", "at" to now)
        cloud.put("friends/$pair/recs/r1", *s[3].f(), "from" to "ada", "note" to "Yolda dinle, tam sana göre", "at" to now - 3_600_000L)
        cloud.put("friends/$pair/recs/r2", *s[7].f(), "from" to "ben", "note" to "", "at" to now - 7_200_000L)
        cloud.put("friends/$pair/moments/a1", *s[6].f(), "from" to "ada", "note" to "Sahilde, ilk konserden sonra", "pos" to 83_000L, "at" to now - 86_400_000L)
        cloud.put("blends/X7K2P9", "owner" to "ben", "members" to listOf("ben", "ada"), "names" to mapOf("ben" to "Deniz", "ada" to "Ada"), "createdAt" to now - 3 * 86_400_000L)
        cloud.put("blends/X7K2P9/taste/ada", "name" to "Ada", "mix" to Insights.encode(TasteProfile("Ada", listOf("Şehir Uykusu", "Lale Sokağı", "Asi Kıyısı"), s.drop(3))), "updatedAt" to now)
        cloud.put("blends/X7K2P9/shared/${s[2].id}", *s[2].f(), "from" to "ada", "at" to now - 1000)
        runBlocking {
            s.take(8).forEachIndexed { i, x ->
                app.dao.ensureSong(x); repeat(9 - i) { k -> app.dao.markPlayed(x.id, now - (i + k) * 3_600_000L); app.dao.insertHistory(HistoryEntity(songId = x.id, playedAt = now - (i + k * 9) * 3_600_000L, listenedMs = 200_000)) }
            }
            app.homeCache.write(Samples.feed)
        }
        app.player.showForTest(
            PlayerUiState(connected = true, isPlaying = true, current = s[0], index = 0, queue = s, shuffle = false, repeatMode = Player.REPEAT_MODE_OFF,
                hasNext = true, hasPrevious = true, playWhenReady = true, order = s.indices.toList()),
            Progress(80_000, 212_000, 140_000),
        )
    }

    private fun shot(name: String, shortcut: String, after: Int = 30, steps: () -> Unit = {}) {
        rule.mainClock.autoAdvance = false
        ActivityScenario.launch<MainActivity>(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).putExtra("shortcut", shortcut)).use {
            settle(24); steps(); settle(after)
            rule.onAllNodes(isRoot()).onFirst().captureRoboImage(File("build/shots/$name.png").path, roborazziOptions = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6)))
        }
    }

    private fun settle(rounds: Int) = repeat(rounds) { rule.mainClock.advanceTimeBy(120); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(35) }
    private fun tap(t: String) { rule.onAllNodes((hasContentDescription(t) or hasText(t)) and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) }

    @Test fun friends() = shot("a1-arkadaslar", "friends")
    @Test fun friendsDark() { app.settings.theme.set("dark"); shot("a2-arkadaslar-koyu", "friends") }
    @Test fun friend() = shot("a3-arkadas", "friend:ada")
    @Test fun friendDark() { app.settings.theme.set("dark"); shot("a4-arkadas-koyu", "friend:ada") }
    @Test fun chat() = shot("a5-sohbet", "chat:ada")

    // ---- canlı profil: şu an çalan, 30 günlük özet, benzerlik
    private fun liveAda() {
        richAda()
        val t = com.alideniz.adtmusic.data.cloud.CloudClock.now()
        cloud.put("profiles/ada/songs/_simdi", *s[4].f(), "from" to t - 70_000L, "until" to t + 100_000L)
        val mine = runBlocking { app.live.myStats() }
        cloud.put("profiles/ada/songs/_ozet", "min" to 1240L, "part" to 3L, "top" to listOf(mapOf("n" to "Şehir Uykusu", "m" to 412L), mapOf("n" to "Lale Sokağı", "m" to 233L), mapOf("n" to "Asi Kıyısı", "m" to 96L)),
            "ka" to (mine.artistKeys.take(3) + (1..9).map { com.alideniz.adtmusic.data.cloud.ListenStats.hash("başka$it") }), "ks" to (mine.songKeys.take(2) + (1..20).map { com.alideniz.adtmusic.data.cloud.ListenStats.hash("öteki$it") }))
    }
    /** Benzerlik için iki tarafta da en az 5 sanatçı ve 10 şarkı gerekir. */
    private fun moreHistory() = runBlocking {
        (1..14).forEach { i ->
            val x = Song("gecmis%05d".format(i), "Parça $i", listOf("Lale Sokağı", "Şehir Uykusu", "Asi Kıyısı", "Kuzey Işığı", "Peron Dokuz", "Ada Rüzgârı")[i % 6], null, 210)
            app.dao.ensureSong(x); app.dao.insertHistory(HistoryEntity(songId = x.id, playedAt = now - i * 5_000_000L, listenedMs = 190_000))
        }
    }
    @Test fun liveFriend() { moreHistory(); liveAda(); shot("e1-arkadas-canli", "friend:ada") }
    @Test fun liveFriendDown() { moreHistory(); liveAda(); shot("e1b-arkadas-canli-alt", "friend:ada") { scrollBy(1100f); settle(8) } }
    @Test fun liveFriendDark() { pink(); moreHistory(); liveAda(); shot("e2-arkadas-canli-koyu", "friend:ada") }
    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun liveFriendSmall() { moreHistory(); liveAda(); shot("e2b-arkadas-canli-dar", "friend:ada") { scrollBy(500f); settle(8) } }
    @Test fun friendEmpty() { cloud.put("profiles/ada", "name" to "Ada", "username" to "ada.k"); cloud.removeWhere { it.startsWith("friends/$pair/recs") || it.startsWith("friends/$pair/moments") }; shot("e3-arkadas-bos", "friend:ada") }
    @Test fun liveProfile() { moreHistory(); fillCard(); shot("e4-profil", "profile") }
    @Test fun liveProfileDark() { app.settings.theme.set("dark"); moreHistory(); fillCard(); shot("e4k-profil-koyu", "profile") { scrollBy(700f); settle(8) } }

    // ---- vitrin, kapak, bölüm sırası
    private fun fillShow() {
        fillCard()
        app.cards.editShow { com.alideniz.adtmusic.data.cloud.Showcase(
            listOf(com.alideniz.adtmusic.data.cloud.ShownList(1, "Gece sürüşü", s.take(8)), com.alideniz.adtmusic.data.cloud.ShownList(2, "Ders çalışırken", s.takeLast(3))),
            listOf("Lale Sokağı", "Şehir Uykusu", "Kuzey Işığı", "Peron Dokuz").map { com.alideniz.adtmusic.data.cloud.ShownArtist(it) },
        ) }
    }
    private fun adaShow(order: List<String> = emptyList(), photo: String? = null) {
        moreHistory(); liveAda()
        val v = com.alideniz.adtmusic.data.cloud.Showcase(
            listOf(com.alideniz.adtmusic.data.cloud.ShownList(1, "Sahil", s.takeLast(6)), com.alideniz.adtmusic.data.cloud.ShownList(2, "Yağmur", s.take(3))),
            listOf("Asi Kıyısı", "Şehir Uykusu", "Ada Rüzgârı").map { com.alideniz.adtmusic.data.cloud.ShownArtist(it) }, order = order, photo = photo, cover = if (photo != null) "foto" else "kapaklar",
        )
        cloud.put("profiles/ada/songs/_vitrin", *v.toCloud(forFriend = true).toList().toTypedArray())
    }
    private fun beach(): String = com.alideniz.adtmusic.data.cloud.Showcase.encodeCover(android.graphics.Bitmap.createBitmap(1200, 900, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
        val cv = android.graphics.Canvas(b); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 900f, intArrayOf(0xFF27306B.toInt(), 0xFFE8734A.toInt(), 0xFFF6C177.toInt()), null, android.graphics.Shader.TileMode.CLAMP); cv.drawRect(0f, 0f, 1200f, 900f, p)
        p.shader = null; p.color = 0xFFFFF1C9.toInt(); cv.drawCircle(820f, 470f, 60f, p); p.color = 0xFF1B4965.toInt(); cv.drawRect(0f, 540f, 1200f, 900f, p)
    })
    @Test fun showProfile() { fillShow(); shot("f1-vitrin", "profile") { scrollBy(1500f); settle(8) } }
    @Test fun showProfileDark() { app.settings.theme.set("dark"); fillShow(); shot("f1k-vitrin-koyu", "profile") { scrollBy(1500f); settle(8) } }
    @Test fun showFriendPhoto() { val b = beach(); assertTrue(b.length <= com.alideniz.adtmusic.data.cloud.Showcase.MAX_PHOTO); adaShow(photo = b); shot("f2-arkadas-kapak", "friend:ada") }
    @Test fun showFriendPhotoDark() { app.settings.theme.set("dark"); adaShow(photo = beach()); shot("f2k-arkadas-kapak-koyu", "friend:ada") }
    @Test fun showFriendOrder() { adaShow(listOf("listeler", "sanatcilar", "simdi")); shot("f3-arkadas-sira", "friend:ada") }
    @Test fun showList() { adaShow(listOf("listeler")); shot("f4-liste", "friend:ada") { rule.onAllNodes(hasText("Sahil")).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(16) } }
    @Test fun sections() { fillShow(); shot("f5-bolumler", "profile") { scrollBy(9000f); settle(10); tap("Bölümler"); settle(16) } }
    @Test fun showcasePick() { fillShow(); moreHistory(); shot("f6-vitrin-sec", "profile") { scrollBy(9000f); settle(10); tap("Vitrin"); settle(16) } }
    @Test fun coverChoice() { fillShow(); app.cards.editShow { it.copy(cover = "foto", photo = beach()) }; shot("f7-kapak-sec", "profile") { tap("Profili düzenle"); settle(12); rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollBy)).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 900f) }; settle(12) } }

    /** Vitrin arkadaşa gider, telefondaki liste numarası gitmez, boşalınca belge silinir; öbür telefona da gelir. */
    @Test fun showcaseRoundTrip() {
        fillShow(); app.cards.editShow { it.copy(order = listOf("rozetler", "simdi")) }
        runBlocking { app.cards.push() }
        assertTrue(cloud.has(ProfileCards.showPath("ben")))
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        val seen = runBlocking { app.cards.showcaseOf("ben") }
        assertEquals(listOf("Gece sürüşü", "Ders çalışırken"), seen.lists.map { it.name }); assertEquals(listOf(0L, 0L), seen.lists.map { it.localId })
        assertEquals(8, seen.lists[0].songs.size); assertEquals(4, seen.artists.size); assertEquals(listOf("rozetler", "simdi", "uyum"), seen.sections.take(3))
        FakeCloud.signIn(app, "ben", "Deniz"); idle()
        val before = app.cards.mine.value.show
        app.context.getSharedPreferences("adt_profile_card", 0).edit().clear().commit()
        runBlocking { app.cards.sync() }
        assertEquals(before, app.cards.mine.value.show)
        app.cards.editShow { com.alideniz.adtmusic.data.cloud.Showcase() }; runBlocking { app.cards.push() }
        assertFalse(cloud.has(ProfileCards.showPath("ben")))
    }

    /** Sevgilim diye işaretlenen: gül kart, Bizim şarkımız ve isteyince Love teması yeni profilde de durur; öbür arkadaş sade kalır. */
    @Test fun lovedNewProfile() { try { app.listen.setLoved("ada", true, "Ada"); moreHistory(); liveAda(); shot("g1-sevgilim-yeni", "friend:ada") { assertTrue(loveMarks() > 0) } } finally { app.listen.setLoved("ada", false) } }
    @Test fun lovedNewProfileTheme() { app.settings.theme.set("love"); try { app.listen.setLoved("ada", true, "Ada"); moreHistory(); liveAda(); shot("g2-sevgilim-love", "friend:ada") } finally { app.listen.setLoved("ada", false) } }
    @Test fun lovedNewProfileDown() { app.settings.theme.set("love"); try { app.listen.setLoved("ada", true, "Ada"); moreHistory(); liveAda(); shot("g3-sevgilim-alt", "friend:ada") { scrollBy(900f); settle(8) } } finally { app.listen.setLoved("ada", false) } }
    @Test fun othersStayPlain() { try { app.listen.setLoved("mert", true, "Mert"); moreHistory(); liveAda(); shot("g4-oburleri-sade", "friend:ada") { assertEquals(0, loveMarks()) } } finally { app.listen.setLoved("mert", false) } }

    @Test fun loveThemeFromMenu() {
        app.settings.theme.set("dark")
        try {
            app.listen.setLoved("ada", true, "Ada")
            shot("g5-sevgilim-menu", "friend:ada") { tap("Diğer"); settle(14); tap("Love temasını aç"); settle(14); assertEquals("love", app.settings.theme.value); tap("Diğer"); settle(14) }
            app.settings.toggleLove(); assertEquals("dark", app.settings.theme.value)
        } finally { app.listen.setLoved("ada", false) }
    }

    /** Çalan şarkı 15 sn sonra arkadaşın okuduğu belgeye düşer; kapatınca kalkar. */
    @Test fun nowPlayingReachesFriend() {
        val end = System.currentTimeMillis() + 45_000
        while (System.currentTimeMillis() < end && !cloud.has("profiles/ben/songs/_simdi")) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500)); Thread.sleep(500) }
        assertTrue(cloud.has("profiles/ben/songs/_simdi"))
        FakeCloud.signIn(app, "ada", "Ada")
        assertEquals(s[0].id, runBlocking { app.live.nowOf("ben") }!!.song.id)
        FakeCloud.signIn(app, "ben", "Deniz")
        app.cards.edit { it.copy(showNow = false) }; runBlocking { app.live.hideNow() }
        assertFalse(cloud.has("profiles/ben/songs/_simdi"))
    }

    /** Şu an çalan ve özet arkadaşa gider, kapatınca silinir; herkese açık profilde dinleme bilgisi kalmaz. */
    @Test fun liveReachesFriendAndHides() {
        moreHistory()
        runBlocking { app.social.updateTopArtists(force = true) }
        assertTrue(cloud.has("profiles/ben/songs/_ozet"))
        assertFalse("ilk üç sanatçı herkese açık profilde kalmasın", cloud.text("profiles/ben").contains("Lale Sokağı"))
        val text = cloud.text("profiles/ben/songs/_ozet")
        assertFalse("şarkı adı sızmasın", text.contains("Parça") || text.contains("gecmis"))
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        val st = runBlocking { app.live.statsOf("ben") }!!
        assertTrue(st.hasSummary); assertEquals(3, st.artists.size)
        FakeCloud.signIn(app, "ben", "Deniz"); idle()
        app.cards.edit { it.copy(showStats = false) }
        runBlocking { app.live.publishStats(force = true) }
        assertFalse(cloud.has("profiles/ben/songs/_ozet"))
        runBlocking { app.live.publishStats() }; assertFalse(cloud.has("profiles/ben/songs/_ozet"))
    }

    // ---- arkadaş sayfası sevgili gibi durmasın: kalp ve çift görünüm yalnızca "Sevgilim" işaretlenince
    private fun pink() { app.settings.theme.set("dark"); app.settings.pureBlack.set(true); app.settings.dynamicColor.set(false); app.settings.accentColor.set(0xFFC46B84.toInt()) }
    private fun loveMarks() = rule.onAllNodes(hasContentDescription("sevgilim", substring = true, ignoreCase = true) or hasContentDescription("kalp", substring = true, ignoreCase = true) or
        hasText("sevgilim", substring = true, ignoreCase = true) or hasText("❤", substring = true) or hasText("ŞARKIMIZ", substring = true)).fetchSemanticsNodes().size
    @Test fun friendPlain() { pink(); shot("d1-arkadas-sade", "friend:ada") { assertEquals(0, loveMarks()) } }
    @Test fun friendPlainLoveTheme() { app.settings.theme.set("love"); shot("d2-arkadas-love-temasi", "friend:ada") { assertEquals(0, loveMarks()) } }
    @Test fun friendMenu() { pink(); shot("d3-arkadas-menu", "friend:ada") { tap("Diğer"); settle(16) } }
    @Test fun friendMarkedLoved() {
        try { shot("d4-sevgilim", "friend:ada") { tap("Diğer"); settle(12); tap("Sevgilim olarak işaretle"); settle(40); assertTrue("ada" in app.listen.loved.value) } }
        finally { app.listen.setLoved("ada", false) }
    }
    @Test fun chatPlainThumb() = shot("d5-sohbet-sade", "chat:ada") { rule.onAllNodes(hasText("👍")).onFirst().assertExists() }
    @Test fun listeningPlain() {
        app.listen.startHosting(pair, "ada", "Ada")
        waitFor { runBlocking { app.social.readLive(pair) }?.song != null }
        Thread.sleep(600)
        FakeCloud.signIn(app, "ada", "Ada"); runBlocking { app.social.writeGuest(pair, "joined", 0) }; FakeCloud.signIn(app, "ben", "Deniz")
        app.listen.wake()
        waitFor { app.listen.session.value?.guest == "joined" }
        try { shot("d6-birlikte-sade", "friend:ada") { tap("Nota gönder"); settle(6) } }
        finally { app.listen.stop(silent = true) }
    }
    @Test fun mixtapeMatch() = shot("d7-mixtape-zevk", "friend:ada") { tap("Mixtape"); settle(24); tap("MÜZİK ZEVKİNİZ · DOKUN"); settle(20) }

    @Test fun chatDark() { app.settings.theme.set("dark"); shot("a6-sohbet-koyu", "chat:ada") }
    @Test fun mixtape() = shot("a7-mixtape", "friend:ada") { tap("Mixtape"); settle(24) }
    // ---- profil
    private fun fillCard() { app.cards.edit { ProfileCard("Yağmurda yürürken hep aynı liste", 4, listOf(s[0], s[3], s[7], s[9])) }; runBlocking { app.cards.push() } }
    private fun adaCard() = cloud.put(ProfileCards.friendPath("ada"), *ProfileCard("Sahilde akşam, kulaklıkta deniz", 3, listOf(s[3], s[4], s[8], s[5], s[1]), at = now).forFriends().toList().toTypedArray())

    @Test fun profile() { fillCard(); shot("b0-profil", "profile") }
    @Test fun profileDark() { app.settings.theme.set("dark"); fillCard(); shot("b0k-profil-koyu", "profile") }
    @Test fun profileEmpty() = shot("b0b-profil-bos", "profile")
    @Test fun ownerRole() {
        cloud.put("admins/ben", "role" to "owner")
        shot("badge-owner", "profile") {
            assertTrue(rule.onAllNodes(hasText("Uygulama sahibi")).fetchSemanticsNodes().isNotEmpty())
        }
    }
    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f)
    fun verifiedFriendWithCustomTitle() {
        cloud.put("profileBadges/ada", "verified" to true, "title" to "Ruh eşim")
        shot("badge-friend-small", "friend:ada") {
            assertTrue(rule.onAllNodes(hasText("Ruh eşim")).fetchSemanticsNodes().isNotEmpty())
            assertTrue(rule.onAllNodes(hasContentDescription("Onaylı profil")).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test fun profileEdit() { fillCard(); shot("b1-profil-duzenle", "profile") { tap("Profili düzenle"); settle(12) } }
    @Test fun profileEditEnd() { fillCard(); shot("b1b-profil-kim-gorur", "profile") { tap("Profili düzenle"); settle(12); rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollBy)).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 4000f) }; settle(16) } }
    @Test fun favorites() { fillCard(); shot("b4-favoriler", "profile") { scrollBy(700f); settle(8); rule.onAllNodes(hasText("DÜZENLE") and hasClickAction()).let { n -> n[n.fetchSemanticsNodes().size - 1] }.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(12) } }
    @Test fun favoritesPick() = shot("b5-favori-sec", "profile") {
        tap("Favori şarkılarını ekle"); settle(16)
        tap("Gece Vapuru"); settle(4); tap("Kırık Plak"); settle(4)
        assertEquals(listOf(s[0].id, s[1].id), app.cards.mine.value.favs.map { it.id })
    }
    @Test fun accountPage() = shot("b6-hesap", "profile") { scrollBy(3000f); settle(8); tap("Hesap"); settle(12) }
    @Test fun friendWithCard() { fillCard(); adaCard(); shot("a3b-arkadas-profili", "friend:ada") }
    @Test fun friendWithCardDark() { app.settings.theme.set("dark"); adaCard(); shot("a4b-arkadas-profili-koyu", "friend:ada") }
    @Test fun libraryAvatar() = shot("b7-kutuphane", "friends") { rule.onAllNodes(hasText("KÜTÜPHANE") or hasText("Kütüphane")).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(10) }
    @Test fun settingsCard() = shot("b8-ayarlar", "settings")
    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun profileSmall() { fillCard(); shot("b9-profil-kucuk", "profile") }
    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun friendSmall() { adaCard(); shot("b9b-arkadas-kucuk", "friend:ada") }

    /** İki hesap: Deniz doldurur, Ada görür; gizleyince Ada'nın okuduğu belgeden de kalkar; öbür cihaza geçer. */
    @Test fun cardReachesFriendAndHides() = runBlocking {
        fillCard()
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        assertTrue(app.cards.mine.value.isEmpty) // hesap değişince öncekinin kartı görünmez
        val seen = app.cards.of("ben")
        assertEquals(listOf(s[0].id, s[3].id, s[7].id, s[9].id), seen.favs.map { it.id }); assertEquals("Yağmurda yürürken hep aynı liste", seen.bio)
        FakeCloud.signIn(app, "ben", "Deniz"); idle()
        app.cards.edit { it.copy(favs = listOf(it.favs[2], it.favs[0]), showFavs = false) }; app.cards.push()
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        assertTrue(app.cards.of("ben").favs.isEmpty())
        // Deniz'in yeni telefonu: gizli liste kendisine geri gelir
        FakeCloud.signIn(app, "ben", "Deniz"); idle()
        app.context.getSharedPreferences("adt_profile_card", 0).edit().clear().commit()
        app.cards.sync()
        assertEquals(listOf(s[7].id, s[0].id), app.cards.mine.value.favs.map { it.id }); assertFalse(app.cards.mine.value.showFavs)
        // Yorum bildirimleri karttan etkilenmez
        app.social.addComment(s[1], "Bu nakarat!", 1000)
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        assertEquals(listOf(s[1].id), app.social.recentCommentsOf("ben").map { it.first.id })
    }

    /** İnternetsiz değişiklik telefonda durur, sonra gider; öbür cihazdaki daha yeni değişikliği ezmez. */
    @Test fun offlineEditWaits() = runBlocking {
        cloud.offline = true
        app.cards.edit { it.copy(bio = "Uçakta yazdım", favs = listOf(s[2])) }
        assertTrue(runCatching { app.cards.push() }.isFailure)
        assertEquals("Uçakta yazdım", app.cards.mine.value.bio)
        cloud.offline = false
        app.cards.sync()
        assertTrue(cloud.has(ProfileCards.friendPath("ben")))
        cloud.put(ProfileCards.minePath("ben"), *ProfileCard("Bilgisayardan", at = now + 9_000_000).forMe().toList().toTypedArray())
        cloud.offline = true; app.cards.edit { it.copy(color = 2) }; runCatching { app.cards.push() }; cloud.offline = false
        app.cards.sync()
        assertEquals("Bilgisayardan", app.cards.mine.value.bio)
    }

    // ---- 2.10: rozet, haftanın şarkısı, tepki, tahmin yarışı
    private fun richAda() = cloud.put(ProfileCards.friendPath("ada"), *ProfileCard("Sahilde akşam, kulaklıkta deniz", 3, listOf(s[3], s[4], s[8]), showBadges = true, badges = listOf("night", "explorer", "streak7", "loyal"), week = s[6], weekAt = now - 86_400_000L, at = now).forFriends().toList().toTypedArray())
    private fun scrollTo(i: Int) = rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex) { it(i) }
    private fun scrollBy(y: Float) = rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, y) }

    @Test fun friendRich() { richAda(); shot("c1-arkadas-zengin", "friend:ada") { scrollBy(700f); settle(8); tap("Tepki"); settle(10) } }
    @Test fun friendRichDark() { app.settings.theme.set("dark"); richAda(); shot("c1k-arkadas-zengin-koyu", "friend:ada") { scrollBy(900f); settle(8) } }
    @Test @Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun friendRichSmall() { richAda(); shot("c1d-arkadas-zengin-dar", "friend:ada") { scrollBy(900f); settle(8); tap("Tepki"); settle(10) } }
    @Test fun profileRich() {
        fillCard(); app.settings.unlockedBadges.set("first,night,curious"); app.cards.setWeek(s[5]); app.cards.showBadges(true)
        shot("c2-profil-zengin", "profile") { scrollBy(900f); settle(8) }
        assertEquals(listOf("first", "night", "curious"), app.cards.mine.value.badges)
    }
    @Test fun profileBadgesHidden() { app.settings.unlockedBadges.set("first,night,curious"); shot("c2b-profil-rozet-gizli", "profile") { scrollBy(500f); settle(8) }; assertTrue(app.cards.mine.value.badges.isEmpty()) }
    @Test fun weekPick() = shot("c3-hafta-sec", "profile") { tap("Haftanın şarkısını seç"); settle(16) }
    @Test fun homeWeeks() { richAda(); shot("c4-ana-sayfa-hafta", "home") { settle(10); scrollBy(900f); settle(8) } }

    private fun duel(from: String, id: String) = cloud.put("friends/$pair/msgs/$id", "from" to from, "text" to "Yarışalım mı?", "at" to now - 60_000L, "game" to com.alideniz.adtmusic.core.Duel(
        5400, 7, 10, com.alideniz.adtmusic.core.GuessGame.rounds(s.map { com.alideniz.adtmusic.core.GuessGame.Track(it.id, it.title, it.artist, it.durationSec) }, kotlin.random.Random(3)).take(10),
    ).toMap { null })
    @Test fun chatDuelWaiting() { duel("ada", "oyun_ada_1"); shot("c5-sohbet-yaris", "chat:ada") }
    @Test fun chatDuelDone() {
        duel("ada", "oyun_ada_1"); cloud.put("friends/$pair/msgs/oyun_ada_1_y", "from" to "ben", "text" to "Ben de oynadım: 10 sorudan 8, 6100 puan.", "at" to now - 30_000L, "game" to com.alideniz.adtmusic.core.Duel(6100, 8, 10, of = "oyun_ada_1").toMap { null })
        cloud.put("friends/$pair/msgs/fav_ada_${s[0].id}", *s[0].f(), "from" to "ada", "text" to "Favori şarkın 🔥", "fav" to true, "at" to now - 20_000L)
        app.settings.theme.set("dark"); shot("c5b-sohbet-yaris-bitti", "chat:ada")
    }
    @Test fun duelIntro() { duel("ada", "oyun_ada_1"); app.guessSound = { SilentGuessSound() }; shot("c6-yaris-daveti", "chat:ada") { tap("Oyna"); settle(20) } }
    @Test fun duelNew() { app.guessSound = { SilentGuessSound() }; shot("c7-yaris-kur", "friend:ada") { tap("Tahmin yarışı"); settle(20) } }

    /** Yarış: Deniz çağırır, Ada aynı soruları görür ve bir kez yanıtlar, Deniz sonucu okur. */
    @Test fun duelRoundTrip() = runBlocking {
        val rounds = com.alideniz.adtmusic.core.GuessGame.rounds(s.map { com.alideniz.adtmusic.core.GuessGame.Track(it.id, it.title, it.artist, it.durationSec) }, kotlin.random.Random(5)).take(10)
        app.social.sendDuel("ada", com.alideniz.adtmusic.core.Duel(5400, 7, 10, rounds)) { s.first { x -> x.id == it.id }.thumbnail }
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        app.social.prefsSeen(pair, 0L) // iki hesap aynı telefonda: "okundu" işareti Deniz'den kalmasın
        val m = app.social.messages(pair).last { it.duel != null }
        assertEquals(rounds.map { it.answer.id }, m.duel!!.rounds.map { it.answer.id }); assertEquals("ben", m.from); assertTrue(m.text.isNotBlank())
        assertTrue(app.social.inbox(now - 1000).any { it.shortcut == "chat:ben" })
        app.social.answerDuel("ben", com.alideniz.adtmusic.core.Duel(6100, 8, 10, of = m.id))
        app.social.answerDuel("ben", com.alideniz.adtmusic.core.Duel(9000, 10, 10, of = m.id)) // ikinci puan sayılmaz
        FakeCloud.signIn(app, "ben", "Deniz"); idle()
        assertEquals(listOf(6100), app.social.messages(pair).mapNotNull { it.duel }.filter { it.of == m.id }.map { it.score })
    }

    /** Davete yanıt: arkadaşın soruları aynı sırayla sorulur, bitince puan kendiliğinden gider; ikinci kez oynanmaz. */
    @Test fun duelIsAnsweredOnce() {
        duel("ada", "oyun_ada_1"); app.guessSound = { SilentGuessSound() }
        val vm = com.alideniz.adtmusic.ui.screens.GuessViewModel(app, "ada", "oyun_ada_1")
        waitFor { vm.duel != null }
        val asked = vm.duel!!.rounds.map { it.answer.id }
        vm.start()
        val heard = (0 until 10).map { i ->
            val r = vm.round!!; shadowOf(Looper.getMainLooper()).idleFor(1, java.util.concurrent.TimeUnit.SECONDS)
            vm.answer(if (i < 9) r.answer else r.options.first { it.id != r.answer.id }); vm.next(); r.answer.id
        }
        assertEquals(asked, heard); assertEquals(com.alideniz.adtmusic.ui.screens.GuessViewModel.Phase.RESULT, vm.phase)
        waitFor { vm.sending == com.alideniz.adtmusic.ui.screens.GuessViewModel.Sending.SENT }
        val mine = runBlocking { app.social.message(pair, "oyun_ada_1_y") }!!
        assertEquals(vm.score, mine.duel!!.score); assertEquals(9, mine.duel!!.correct); assertEquals("ben", mine.from)
        val again = com.alideniz.adtmusic.ui.screens.GuessViewModel(app, "ada", "oyun_ada_1")
        waitFor { again.duelError != null }; assertNull(again.duel)
        assertFalse(again.back())
    }

    /** Tepki sohbete düşer, değişince ikinci mesaj olmaz, geri alınır; günde bir bildirim ve günde en çok on tepki. */
    @Test fun favReactions() = runBlocking {
        val f = app.social.friendships().first { "ada" in it.members }
        app.social.reactToFav(f, s[3], "🔥"); app.social.reactToFav(f, s[3], "❤️"); app.social.reactToFav(f, s[4], "👏")
        assertEquals(mapOf(s[3].id to "❤️", s[4].id to "👏"), app.social.favReactions(f.id, s))
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        val got = app.social.messages(pair).filter { it.fav }
        assertEquals(2, got.size); assertEquals("Favori şarkın ❤️", got.first { it.song?.id == s[3].id }.text)
        assertEquals(1, app.social.inbox(now - 1000).count { it.key.startsWith("fav-") })
        FakeCloud.signIn(app, "ben", "Deniz"); idle()
        app.social.reactToFav(f, s[3], null); assertFalse(cloud.has("friends/$pair/msgs/fav_ben_${s[3].id}"))
        (0 until 8).forEach { app.social.reactToFav(f, Song("limit%06d".format(it), "x", "y", null), "🔥") }
        assertTrue(runCatching { app.social.reactToFav(f, Song("limitxxxxxx", "x", "y", null), "🔥") }.isFailure)
        app.social.reactToFav(f, s[4], "😍") // değiştirmek her zaman serbest
    }

    /** Haftanın şarkısı arkadaşın rafına düşer, kaldırınca gider; rozet ancak açılınca görünür. */
    @Test fun weekAndBadgesReachFriend() = runBlocking {
        app.settings.unlockedBadges.set("first,night"); app.cards.setWeek(s[2]); app.cards.push()
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        app.cards.refreshWeeks(force = true)
        assertEquals(listOf(s[2].id), app.cards.weeks.value.map { it.song.id }); assertEquals("Deniz", app.cards.weeks.value[0].name)
        assertTrue(app.cards.of("ben").badges.isEmpty())
        FakeCloud.signIn(app, "ben", "Deniz"); idle(); app.cards.showBadges(true); app.cards.setWeek(null); app.cards.push()
        FakeCloud.signIn(app, "ada", "Ada"); idle()
        assertTrue(app.cards.weeks.value.isEmpty()) // hesap değişince raf temizlenir
        app.cards.refreshWeeks(force = true); assertTrue(app.cards.weeks.value.isEmpty())
        assertEquals(listOf("first", "night"), app.cards.of("ben").badges)
        FakeCloud.signIn(app, "ben", "Deniz"); idle(); app.cards.showBadges(false); app.cards.push()
        FakeCloud.signIn(app, "ada", "Ada"); idle(); assertTrue(app.cards.of("ben").badges.isEmpty())
    }

    /** Uygulama girişli açılırken kart kurulum sırasında okunur: alanların hepsi o anda hazır olmalı. */
    @Test fun cardsLoadAtSignedInStart() {
        fillCard()
        val fresh = ProfileCards(app); idle()
        assertEquals(app.cards.mine.value, fresh.mine.value); assertFalse(fresh.mine.value.isEmpty); assertTrue(fresh.weeks.value.isEmpty())
    }

    @Test fun favoritesStopAtTen() {
        s.take(10).forEach { assertTrue(app.cards.toggle(it)) }
        assertFalse(app.cards.toggle(s[10])); assertEquals(10, app.cards.mine.value.favs.size)
        assertTrue(app.cards.toggle(s[4])); assertTrue(app.cards.toggle(s[10])); assertEquals(s[10].id, app.cards.mine.value.favs.last().id)
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    @Test fun mixtapes() = shot("b2-mixtape-listesi", "friends") { rule.onAllNodes(hasText("KÜTÜPHANE") or hasText("Kütüphane")).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(10); tap("Mixtape"); settle(20) }
    @Test fun recommend() = shot("b3-oner", "friend:ada") { tap("Şarkı öner"); settle(10) }
    @Test fun friendScrolled() = shot("a8-arkadas-alt", "friend:ada") {
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex) { it(2) }
    }
    @Test fun friendInvites() {
        cloud.put("friends/$pair/live/invite", "from" to "ada", "name" to "Ada", "at" to now)
        cloud.put("friends/$pair/live/state", *s[3].f(), "host" to "ada", "pos" to 30_000L, "playing" to true, "at" to now + 20_000, "speed" to 1.0, "semi" to 0.0, "hh" to 0L, "v" to 2L)
        shot("a9-davet", "friend:ada")
    }

    /** Birlikte dinleme belgesi: sıradaki şarkı ve arkadaşın istekleri karşıya eksiksiz geçer. */
    @Test fun liveRoundTrip() = runBlocking {
        app.social.writeLive(pair, LiveState("ben", s[0], 42_000, true, now, 1.25f, -2f, 3, next = s[1]))
        FakeCloud.signIn(app, "ada", "Ada")
        val live = app.social.readLive(pair)!!
        assertEquals(s[0].id, live.song?.id); assertEquals(s[1].id, live.next?.id); assertEquals(2, live.proto)
        assertEquals(1.25f, live.speed); assertEquals(-2f, live.semitones); assertEquals(3, live.hearts)
        app.social.writeGuest(pair, "joined", 5, listOf(Social.Ask(s[4], now + 1, true), Social.Ask(s[5], now + 2, false)))
        FakeCloud.signIn(app, "ben", "Deniz")
        val g = app.social.readGuest(pair)!!
        assertEquals("joined", g.status); assertEquals(5, g.hearts)
        assertEquals(listOf(s[4].id to true, s[5].id to false), g.asks.map { it.song.id to it.next })
        app.social.endLive(pair); assertNull(app.social.readLive(pair))
    }

    /** Dinleten: çalan şarkıyı ve sıradakini yazar; arkadaş katılınca, ayrılınca durumu görür. */
    @Test fun hostingWritesNextAndSeesGuest() {
        app.listen.startHosting(pair, "ada", "Ada")
        waitFor { runBlocking { app.social.readLive(pair) }?.next?.id == s[1].id }
        Thread.sleep(600) // arkadaş davetten sonra katılır; ilk yazmada öğrenilen saat farkı bundan küçük kalır
        FakeCloud.signIn(app, "ada", "Ada"); runBlocking { app.social.writeGuest(pair, "joined", 0) }; FakeCloud.signIn(app, "ben", "Deniz")
        app.listen.wake()
        waitFor { app.listen.session.value?.guest == "joined" }
        app.listen.stop()
        waitFor { !cloud.has("friends/$pair/live/state") }
        assertNull(app.listen.session.value)
    }

    @Test fun friendRequestIsAccepted() = runBlocking {
        val f = app.social.friendships().first { "ece" in it.members }
        assertFalse(f.accepted)
        app.social.accept(f)
        assertTrue(app.social.friendships().first { it.id == f.id }.accepted)
        app.social.sendMessage(f.id, "Merhaba", s[0]); assertEquals("Merhaba", app.social.messages(f.id).single().text)
        val id = app.social.messages(f.id).single().id
        app.social.react(f.id, id, "🔥"); assertEquals(mapOf("ben" to "🔥"), app.social.messages(f.id).single().reactions)
        app.social.react(f.id, id, null); assertTrue(app.social.messages(f.id).single().reactions.isEmpty())
        assertNotNull(app.social.findByUsername("@mertt"))
        assertEquals(listOf("ada"), app.social.searchUsers("ad").map { it.uid })
    }

    private fun waitFor(what: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); if (what()) return; Thread.sleep(40) }
        throw AssertionError("beklenen durum oluşmadı: ${app.listen.session.value}")
    }
}
