package com.alideniz.adtmusic.device

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.data.LyricsRepository
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.db.AdtDatabase
import com.alideniz.adtmusic.data.db.LyricsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class QualitySettingsTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var db: AdtDatabase
    @Before fun setup() {
        ctx.getSharedPreferences("adt_settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(ctx, AdtDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun finish() {
        db.close()
        ctx.getSharedPreferences("adt_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun harfHarfYeniVarsayilanAmaKaydedilmisTercihKalir() {
        assertEquals("letters", Settings(ctx).lyricsAnimation.value)
        Settings(ctx).lyricsAnimation.set("word")
        assertEquals("word", Settings(ctx).lyricsAnimation.value)
        Settings(ctx).lyricsAnimation.set("fill")
        assertEquals("fill", Settings(ctx).lyricsAnimation.value)
    }

    @Test fun hizliDokunuslarKaybolmazVeSifirlaMutlaktir() = runBlocking {
        val dao = db.dao()
        val repo = LyricsRepository(OkHttpClient(), dao)
        val lrc = "[00:12.00]Bir deneme satırı"
        dao.saveLyrics(LyricsEntity("test-1", lrc, null, 1L))
        dao.saveLyrics(LyricsEntity("test-2", lrc, null, 2L))
        coroutineScope {
            repeat(12) { launch(Dispatchers.Default) { repo.shift("test-1", 250) } }
        }
        assertEquals(3000L, repo.offset("test-1"))
        assertEquals(0L, repo.offset("test-2"))
        assertEquals(12, repo.version.value)
        assertEquals(0L, repo.resetOffset("test-1"))
        assertEquals(lrc, dao.lyrics("test-1")?.synced)
        assertEquals(13, repo.version.value)
        assertNull(repo.shift("yok", 250))
        assertEquals(13, repo.version.value)
    }
}
