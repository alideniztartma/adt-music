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
}
