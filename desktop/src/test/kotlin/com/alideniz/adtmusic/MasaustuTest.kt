package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.platform.PrefStore
import com.alideniz.adtmusic.playback.VlcEngine
import com.alideniz.adtmusic.playback.songsFromJson
import com.alideniz.adtmusic.playback.toJson
import com.alideniz.adtmusic.ui.components.barLevel
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MasaustuTest {

    @Test
    fun `calan cubuklar hep sinirlar icinde ve hareketli`() {
        for (bar in 0..2) {
            val levels = (0L..5_000L step 50).map { barLevel(it, bar) }
            assertTrue(levels.all { it in 0.25f..1f }, "çubuk $bar taştı")
            assertTrue(levels.max() > 0.95f && levels.min() < 0.3f, "çubuk $bar neredeyse hiç oynamıyor")
            assertTrue(levels.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 0.2f }, "çubuk $bar sıçrıyor")
        }
    }

    @Test
    fun `cubuklar buyuk saat degerinde de calisir`() {
        assertTrue(barLevel(1_798_000_000_123L, 2) in 0.25f..1f)
    }

    @Test
    fun `sira kaydedilip aynen geri okunur`() {
        val songs = listOf(
            Song("a1", "Şarkı \"iki\"", "Çığ & Ğ", "https://x/y.jpg", 201, "https://kanal"),
            Song("b2", "=:\\#", "", null, -1),
        )
        assertEquals(songs, songsFromJson(songs.toJson()))
        assertEquals(emptyList(), songsFromJson("bozuk"))
    }

    @Test
    fun `ayar dosyasi yeniden acilinca ayni kalir`() {
        val dir = Files.createTempDirectory("adt").toFile()
        val f = File(dir, "ayar.properties")
        PrefStore(f).apply { put("sira", "ğüşiöç=:\n#"); put("konum", 42_000L) }
        val until = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < until && PrefStore(f).getLong("konum", 0) != 42_000L) Thread.sleep(20)
        val again = PrefStore(f)
        assertEquals("ğüşiöç=:\n#", again.getString("sira", null))
        assertEquals(42_000L, again.getLong("konum", 0))
        assertNull(again.getString("yok", null))
    }

    @Test
    fun `ses motoru kurulmadan gelen istekler hata vermez`() {
        val e = VlcEngine(object : VlcEngine.Listener {
            override fun onPlaying() {}
            override fun onPaused() {}
            override fun onBuffering() {}
            override fun onFinished() {}
            override fun onError() {}
        })
        // Motor arka planda kurulurken kullanıcı bunlara basabilir
        e.setSemitones(3f, resume = true, positionMs = 0)
        e.setRate(1.5f); e.setVolume(80); e.setEqualizer(null)
        e.seek(1000); e.pause(); e.resume(); e.stop()
        assertFalse(e.available)
        assertEquals(0L, e.time)
        e.release()
    }
}
