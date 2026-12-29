package com.alideniz.adtmusic.device

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.data.LyricsRepository
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.AdtDatabase
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/** All responses are synthetic interceptor fixtures. No provider/network/media call is made. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class LyricsSelectionTest {
    private lateinit var db: AdtDatabase
    private val song = Song("fake-song", "Kırık - Saat", "Örnek", null, 200)
    @Before fun setup() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AdtDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun finish() { db.close() }

    private fun client(exact: String, search: String, calls: AtomicInteger = AtomicInteger()): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            calls.incrementAndGet()
            val request = chain.request()
            val fixture = if (request.url.encodedPath.endsWith("/get")) exact else search
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(fixture.toResponseBody("application/json".toMediaType())).build()
        }.build()

    @Test fun otomatikAramadaYanlisSarkiyaBakilmazVeDogruSenkronSecilir() = runBlocking {
        val calls = AtomicInteger()
        val repo = LyricsRepository(client(
            """{"trackName":"Başka","artistName":"Örnek","duration":200,"syncedLyrics":"[00:01]YANLIŞ"}""",
            """[
              {"trackName":"Kırık - Saat","artistName":"Örnekler","duration":200,"syncedLyrics":"[00:01]YANLIŞ"},
              {"trackName":"Kırık - Saat","artistName":"Örnek","duration":245,"syncedLyrics":"[00:01]UZAK","plainLyrics":"düz deneme"},
              {"trackName":"Kırık - Saat (Official Video)","artistName":"ORNEK","duration":202,"syncedLyrics":"[00:01]Örnek satır"}
            ]""", calls), db.dao())
        val l = repo.lyricsFor(song)!!
        assertTrue(l.synced)
        assertEquals("Örnek satır", l.lines.single().text)
        assertEquals(2, calls.get())
        repo.lyricsFor(song)
        assertEquals("cache is reused", 2, calls.get())
    }

    @Test fun uzakTamEslesmeYerineDogrudakiSenkronAranir() = runBlocking {
        val calls = AtomicInteger()
        val repo = LyricsRepository(client(
            """{"trackName":"Kırık - Saat","artistName":"Örnek","duration":245,"syncedLyrics":"[00:01]UZAK","plainLyrics":"düz"}""",
            """[{"trackName":"Kırık - Saat","artistName":"Örnek","duration":199,"syncedLyrics":"[00:02]Yakın deneme"}]""", calls), db.dao())
        val l = repo.lyricsFor(song)!!
        assertTrue(l.synced)
        assertEquals(2000L, l.lines.single().timeMs)
        assertEquals(2, calls.get())
    }

    @Test fun belirsizSureVeFarkliSurumDuzMetinKullanir() = runBlocking {
        val repo = LyricsRepository(client("{}", "[]"), db.dao())
        val choice = LyricsRepository.Choice("Kırık - Saat", "Örnek", 200, "[00:01]timing", "plain")
        assertEquals(null to "plain", repo.automaticChoice(song.copy(durationSec = -1), listOf(choice)))
        assertEquals(null to "plain", repo.automaticChoice(song.copy(title = "Kırık - Saat (Canlı)"), listOf(choice)))
        assertNull(repo.automaticChoice(song, listOf(choice.copy(artist = "Örnekler"))))
        val onlyWrong = LyricsRepository(client(
            """{"trackName":"Başka","artistName":"Örnek","duration":200,"syncedLyrics":"[00:01]yanlış"}""",
            """[{"trackName":"Kırık - Saat","artistName":"Başka","duration":200,"plainLyrics":"yanlış"}]"""), db.dao())
        assertNull(onlyWrong.lyricsFor(song))
        val cached = db.dao().lyrics(song.id)!!
        assertNull(cached.synced)
        assertNull(cached.plain)
    }

    // Süreler gerçek kayıtların (Tom Odell - Another Love: albüm 4:04, radyo sürümü 3:47; ikisi de aynı adla geçiyor), sözler uydurma.
    private val radio = Song("radyo", "Another Love", "Tom Odell", null, 227)
    private val album = radio.copy(id = "album", durationSec = 244)
    private fun lrc(sec: Int, text: String, title: String = "Another Love", artist: String = "Tom Odell") =
        """{"trackName":"$title","artistName":"$artist","duration":$sec,"syncedLyrics":"[00:01]$text","plainLyrics":"$text"}"""
    private val none = """{"trackName":"","artistName":""}"""

    @Test fun ayniAddaIkiSozVarsaSuresiUyanSecilir() = runBlocking {
        val both = "[${lrc(244, "albüm")},${lrc(227, "radyo")},${lrc(247, "klip")}]"
        val repo = LyricsRepository(client(none, both), db.dao())
        assertEquals("radyo", repo.lyricsFor(radio)!!.lines.single().text)
        assertEquals("albüm", repo.lyricsFor(album)!!.lines.single().text)
        // İlk yanıt 2 saniye uzaktaysa aramadaki daha yakın kayıt yine de öne geçer
        val near = LyricsRepository(client(lrc(246, "klip"), both), db.dao())
        assertEquals("albüm", near.lyricsFor(album.copy(id = "album2"))!!.lines.single().text)
    }

    @Test fun listedeSuresiUyanUstte() {
        val repo = LyricsRepository(client(none, "[]"), db.dao())
        val list = repo.choices(
            """[${lrc(247, "klip")},${lrc(244, "albüm")},${lrc(244, "albüm")},
               {"trackName":"Another Love","artistName":"Tom Odell","duration":227.4,"plainLyrics":"radyo düz"},
               ${lrc(227, "başkası", artist = "Biri")},${lrc(227, "başka şarkı", title = "Heal")}]""", radio,
        )
        assertEquals(listOf("radyo düz", "albüm", "klip", "başkası", "başka şarkı"), list.map { it.plain })
        assertEquals(listOf(0L, 17L, 20L, 0L, 0L), list.map { it.gapSec })
    }

    @Test fun eskiYanlisSozYenilenirElleSecilenKalir() = runBlocking {
        val old = LyricsRepository.HAND_PICK_SINCE - 1
        val repo = LyricsRepository(client(none, "[${lrc(244, "albüm")},${lrc(227, "radyo")}]"), db.dao())
        suspend fun saved(id: String, synced: String?, plain: String?, at: Long): String? {
            db.dao().saveLyrics(com.alideniz.adtmusic.data.db.LyricsEntity(id, synced, plain, at))
            repo.recheck(radio.copy(id = id))
            return db.dao().lyrics(id)!!.synced
        }
        assertEquals("[00:01]radyo", saved("eski", "[00:01]albüm", "albüm", old))
        assertEquals(1, repo.version.value)
        assertEquals("elle seçilmiş", "[00:01]albüm", saved("elle", "[00:01]albüm", "albüm", old + 1))
        assertEquals("elle kaydırılmış", "[offset:+500]\n[00:01]albüm", saved("kaydirma", "[offset:+500]\n[00:01]albüm", "albüm", old))
        // Bir kez bakılan yeniden sorulmaz
        assertFalse(repo.recheck(radio.copy(id = "eski")))
        // Doğru sürüm bulunamadıysa: uymadığı belli olan akan söz düz metne döner, bilinmeyen söz kalır
        val far = LyricsRepository(client(none, "[${lrc(244, "albüm")}]"), db.dao())
        db.dao().saveLyrics(com.alideniz.adtmusic.data.db.LyricsEntity("uzak", "[00:01]albüm", "albüm", old))
        assertTrue(far.recheck(radio.copy(id = "uzak")))
        assertNull(db.dao().lyrics("uzak")!!.synced)
        db.dao().saveLyrics(com.alideniz.adtmusic.data.db.LyricsEntity("silinmis", "[00:01]eskiden vardı", null, old))
        assertFalse(far.recheck(radio.copy(id = "silinmis")))
        assertEquals("[00:01]eskiden vardı", db.dao().lyrics("silinmis")!!.synced)
    }

    @Test fun suresiSonradanOgrenilenSarkiyaYenidenBakilir() = runBlocking {
        var length = 0L
        val repo = LyricsRepository(client(none, "[${lrc(244, "albüm")},${lrc(227, "radyo")}]"), db.dao(), playingSec = { length })
        val unknown = radio.copy(durationSec = -1)
        assertFalse(repo.lyricsFor(unknown)!!.synced)
        length = 227
        assertTrue(repo.recheck(unknown))
        val l = repo.lyricsFor(unknown)!!
        assertTrue(l.synced)
        assertEquals("radyo", l.lines.single().text)
    }

    @Test fun baglantiYoksaEskiSozKalir() = runBlocking {
        val broken = OkHttpClient.Builder().addInterceptor { throw java.io.IOException("ağ yok") }.build()
        val repo = LyricsRepository(broken, db.dao())
        val e = com.alideniz.adtmusic.data.db.LyricsEntity("radyo", "[00:01]albüm", "albüm", LyricsRepository.HAND_PICK_SINCE - 1)
        db.dao().saveLyrics(e)
        assertTrue(runCatching { repo.recheck(radio) }.isFailure)
        assertEquals(e, db.dao().lyrics("radyo"))
    }
}
