package com.alideniz.adtmusic.device

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.data.Backup
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.AdtDatabase
import com.alideniz.adtmusic.data.db.FollowedArtistEntity
import com.alideniz.adtmusic.data.db.SyncedPlay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Yedek dosyası: bir telefondan alınıp boş bir telefona yüklenince her şey yerinde mi? */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BackupTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun db() = Room.inMemoryDatabaseBuilder(context, AdtDatabase::class.java).allowMainThreadQueries().build()
    private val old = db()
    private val new = db()
    private val a = Song("a", "A", "Biri", null, 200)
    private val b = Song("b", "B", "Biri", null, 100)

    @After fun close() { old.close(); new.close() }

    private fun clearPrefs() = context.getSharedPreferences("adt_settings", Context.MODE_PRIVATE).edit().clear().commit()

    private suspend fun fill() = old.dao().run {
        ensureSong(a); setLiked("a", 77)
        createPlaylistWith("Yol", listOf(b, a), null)
        follow(FollowedArtistEntity("Biri", null, 5))
        mergeSyncedHistory(listOf(SyncedPlay(a, 1_000, 40_000), SyncedPlay(b, 2_000, -1), SyncedPlay(a, 3_000, 60_000)))
    }

    @Test fun tamYedekBosTelefonaTasinir() = runBlocking {
        fill()
        val s = Settings(context).apply {
            theme.set("dark"); fontScale.set(1.1f); accentColor.set(0xFF2D6BFF.toInt()); longPositions.set("a|5000")
            btAutoPlay.set(true); lastQueue.set("[]x"); offlineLists.set("6")
        }
        val text = Backup.export(old.dao(), s, pretty = true)
        clearPrefs()

        val r = Backup.import(new.dao(), text)
        assertEquals(3, r.items)
        assertEquals(3, r.plays)
        assertEquals("3 öğe ve 3 dinleme geri yüklendi", r.message())
        assertEquals(77L, new.dao().song("a")!!.likedAt)
        assertEquals(2, new.dao().song("a")!!.playCount)
        assertEquals(100_000L, new.dao().song("a")!!.totalPlayMs)
        assertEquals(old.dao().historyForSync(10).map { Triple(it.song.id, it.playedAt, it.listenedMs) },
            new.dao().historyForSync(10).map { Triple(it.song.id, it.playedAt, it.listenedMs) })

        val fresh = Settings(context)
        assertEquals("system", fresh.theme.value) // sormadan değişmez
        fresh.restore(r.settings!!)
        assertEquals("dark", fresh.theme.value)
        assertEquals(1.1f, fresh.fontScale.value)
        assertEquals(0xFF2D6BFF.toInt(), fresh.accentColor.value)
        assertEquals("a|5000", fresh.longPositions.value)
        // Bu telefona özgü olanlar taşınmaz
        assertFalse(fresh.btAutoPlay.value)
        assertEquals("", fresh.lastQueue.value)
        assertEquals("", fresh.offlineLists.value)
        // Diske de yazılmış
        assertEquals("dark", Settings(context).theme.value)
    }

    @Test fun ikinciYuklemeHicbirSeyiCogaltmaz() = runBlocking {
        fill()
        val text = Backup.export(old.dao(), Settings(context), pretty = false)
        Backup.import(new.dao(), text)
        val again = Backup.import(new.dao(), text)
        assertEquals(0, again.items + again.plays)
        assertEquals("Yedekteki her şey zaten kütüphanende", again.message())
        assertEquals(3, new.dao().historyForSync(10).size)
        assertEquals(1, new.dao().playlistsOnce().size)
    }

    @Test fun ayniAdliListelerinHepsiGelir() = runBlocking {
        old.dao().createPlaylistWith("Yeni çalma listesi", listOf(a), null)
        old.dao().createPlaylistWith("Yeni çalma listesi", listOf(b), null)
        val text = Backup.export(old.dao(), null, pretty = false)
        assertEquals(2, Backup.import(new.dao(), text).items)
        val got = new.dao().playlistsOnce().map { p -> new.dao().playlistSongsOnce(p.id).map { it.id } }
        assertEquals(setOf(listOf("a"), listOf("b")), got.toSet())
        assertEquals(0, Backup.import(new.dao(), text).items)
        assertEquals(2, new.dao().playlistsOnce().size)
        // Hesap eşitlemesi de ikisini birden görür
        val shot = com.alideniz.adtmusic.data.cloud.LibrarySync.Snapshot(JSONObject(text))
        assertEquals(1, shot.playlists.size)
        assertEquals(2, shot.samePlaylists.values.single().size)
    }

    @Test fun eskiYedekVeYanlisDosya() = runBlocking {
        fill()
        // Hesap eşitlemesinin kullandığı kısa yedek: geçmiş ve ayar taşımaz, eskisi gibi
        val short = Backup.export(old.dao(), null, pretty = false)
        assertFalse(JSONObject(short).has("history") || JSONObject(short).has("settings"))
        val r = Backup.import(new.dao(), short)
        assertEquals(3, r.items); assertEquals(0, r.plays); assertNull(r.settings)
        assertTrue(runCatching { Backup.import(new.dao(), "{\"baska\":1}") }.isFailure)
        assertTrue(runCatching { Backup.import(new.dao(), "düz yazı") }.isFailure)
    }

    @Test fun bozukAyarAtlanir() {
        clearPrefs()
        val s = Settings(context)
        val n = s.restore(JSONObject().put("theme", 5).put("font_scale", "x").put("haptics", false).put("bilinmeyen", 1))
        assertEquals(1, n)
        assertFalse(s.haptics.value)
        assertEquals("system", s.theme.value)
    }
}
