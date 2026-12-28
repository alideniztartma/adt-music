package com.alideniz.adtmusic.device

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.AdtDatabase
import com.alideniz.adtmusic.data.db.HistoryEntity
import com.alideniz.adtmusic.data.db.SyncedPlay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Gerçek SQLite üzerinde: şema, geçişler ve birleştirme sorguları. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class DatabaseTest {

    private lateinit var db: AdtDatabase
    private lateinit var dao: AdtDao
    private val a = Song("a", "A", "Biri", null, 200)
    private val b = Song("b", "B", "Biri", null, 100)
    private val c = Song("c", "C", "Öteki", null, 100)

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AdtDatabase::class.java)
            .allowMainThreadQueries().build()
        dao = db.dao()
    }

    @After fun close() = db.close()

    @Test fun listeIcerigiDegisinceSiraKorunur() = runBlocking {
        val id = dao.createPlaylistWith("L", listOf(a, b), null)
        dao.replacePlaylistSongs(id, listOf(c, a))
        assertEquals(listOf("c", "a"), dao.playlistSongsOnce(id).map { it.id })
        // Geri al: eski hâline aynen döner
        dao.replacePlaylistSongs(id, listOf(a, b))
        assertEquals(listOf("a", "b"), dao.playlistSongsOnce(id).map { it.id })
    }

    @Test fun baskaCihazinDinlemesiIkiKezSayilmaz() = runBlocking {
        val play = SyncedPlay(a, 1_000, 40_000)
        assertEquals(1, dao.mergeSyncedHistory(listOf(play)))
        assertEquals(0, dao.mergeSyncedHistory(listOf(play.copy(listenedMs = 90_000))))
        val s = dao.song("a")!!
        assertEquals(1, s.playCount)
        assertEquals(90_000L, s.totalPlayMs)
    }

    @Test fun gecmistenCikarilanSarkiSayilmazGeriAlininca_Doner() = runBlocking {
        dao.mergeSyncedHistory(listOf(SyncedPlay(a, 1_000, 40_000), SyncedPlay(a, 9_000, 50_000), SyncedPlay(b, 5_000, 30_000)))
        dao.setLiked("a", 77)
        val list = dao.createPlaylistWith("L", listOf(a, b), null)
        val removed = dao.forgetPlays(listOf("a", "a", "yok"))
        assertEquals(1, removed.size)
        assertEquals(listOf("b"), dao.recentSongs(10).first().map { it.id })
        assertEquals(1, dao.totalPlays().first())
        val gone = dao.song("a")!!
        assertEquals(0, gone.playCount); assertEquals(0L, gone.totalPlayMs); assertNull(gone.lastPlayedAt)
        assertEquals("beğeni kalır", 77L, gone.likedAt)
        assertEquals("liste kalır", 2, dao.playlistSongsOnce(list).size)
        // Geri almadan önce yeniden dinlendi: o dinleme de sayılır
        dao.mergeSyncedHistory(listOf(SyncedPlay(a, 20_000, 10_000)))
        dao.restorePlays(removed)
        val back = dao.song("a")!!
        assertEquals(3, back.playCount); assertEquals(100_000L, back.totalPlayMs); assertEquals(20_000L, back.lastPlayedAt)
        assertEquals(4, dao.totalPlays().first())
    }

    @Test fun cokUzunKimlikListesiSorulabilir() = runBlocking {
        val many = (1..2_500).map { "x$it" }
        listOf("x1", "x950", "x2500").forEach { dao.ensureSong(Song(it, it, "S", null, 100)) }
        dao.ensureSong(a)
        assertEquals(setOf("x1", "x950", "x2500"), dao.songsByIds(many).map { it.id }.toSet())
        assertEquals(setOf("x1", "x950", "x2500"), dao.songsByIdsFlow(many).first().map { it.id }.toSet())
    }

    @Test fun dinlenenSureSonKaydaYazilir() = runBlocking {
        dao.ensureSong(a)
        dao.insertHistory(HistoryEntity(songId = "a", playedAt = 1, listenedMs = 5))
        dao.insertHistory(HistoryEntity(songId = "a", playedAt = 2))
        dao.addListened("a", 700)
        assertEquals(listOf(700L, 5L), dao.history().first().map { it.listenedMs })
    }

    @Test fun bosBilgiEskisiniSilmez() = runBlocking {
        dao.ensureSong(a.copy(thumbnail = "kapak"))
        dao.ensureSong(Song("a", "", "", null, -1))
        val s = dao.song("a")!!
        assertEquals("A", s.title); assertEquals("kapak", s.thumbnail); assertEquals(200L, s.duration)
        assertNull(s.likedAt)
    }

    /** İlk sürümün (1) veritabanı bugünkü sürüme veri kaybı olmadan taşınmalı. */
    @Test fun eskiVeritabaniTasinir() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val name = "adt_music.db"
        ctx.deleteDatabase(name)
        ctx.openOrCreateDatabase(name, 0, null).use { old ->
            old.execSQL("CREATE TABLE `songs` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `thumbnail` TEXT, `duration` INTEGER NOT NULL, `artistUrl` TEXT, `likedAt` INTEGER, `playCount` INTEGER NOT NULL, `lastPlayedAt` INTEGER, `totalPlayMs` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            old.execSQL("CREATE TABLE `playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceUrl` TEXT)")
            old.execSQL("CREATE TABLE `playlist_songs` (`playlistId` INTEGER NOT NULL, `songId` TEXT NOT NULL, `position` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`playlistId`, `songId`))")
            old.execSQL("CREATE TABLE `history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` TEXT NOT NULL, `playedAt` INTEGER NOT NULL)")
            old.execSQL("CREATE TABLE `search_history` (`query` TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`query`))")
            old.execSQL("CREATE TABLE `lyrics` (`songId` TEXT NOT NULL, `synced` TEXT, `plain` TEXT, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
            old.execSQL("INSERT INTO songs VALUES ('x','Eski','Biri',NULL,120,NULL,55,3,9,1000,1)")
            old.execSQL("INSERT INTO playlists VALUES (7,'Liste',1,NULL)")
            old.execSQL("INSERT INTO playlist_songs VALUES (7,'x',0,1)")
            old.execSQL("INSERT INTO history (songId, playedAt) VALUES ('x', 42)")
            old.version = 1
        }
        val moved = AdtDatabase.create(ctx)
        try {
            assertEquals(3, moved.dao().song("x")!!.playCount)
            assertEquals(listOf("x"), moved.dao().playlistSongsOnce(7).map { it.id })
            assertEquals(-1L, moved.dao().history().first().single().listenedMs) // eski kayıt: süre bilinmiyor
        } finally {
            moved.close()
            ctx.deleteDatabase(name)
        }
    }
}
