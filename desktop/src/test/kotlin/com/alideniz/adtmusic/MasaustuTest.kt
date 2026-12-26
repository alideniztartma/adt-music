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
        PrefStore.flush()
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

    @Test
    fun `bulaniklik duz rengi degistirmez ve keskin kenari yumusatir`() {
        val gray = IntArray(20 * 12) { 0xFF406080.toInt() }
        assertTrue(com.alideniz.adtmusic.ui.components.boxBlur(gray, 20, 12, 4).all { it == 0xFF406080.toInt() })

        // Sol yarı siyah, sağ yarı beyaz
        val edge = IntArray(20 * 12) { if (it % 20 < 10) 0xFF000000.toInt() else -1 }
        val out = com.alideniz.adtmusic.ui.components.boxBlur(edge, 20, 12, 2)
        val row = List(20) { out[5 * 20 + it] and 255 }
        assertTrue(row.zipWithNext().all { (a, b) -> b >= a }, "geçiş tek yönlü olmalı: $row")
        assertTrue(row.first() < 10 && row.last() > 245 && row[10] in 60..200, "kenar yumuşamadı: $row")
        assertTrue(com.alideniz.adtmusic.ui.components.boxBlur(edge, 20, 12, 0).contentEquals(edge))
        // Yarıçap resimden büyük olsa da taşmaz
        assertEquals(6, com.alideniz.adtmusic.ui.components.boxBlur(IntArray(6) { -1 }, 3, 2, 9).size)
    }

    @Test
    fun `kusuratli olcek kaybolmaz`() {
        for (scale in listOf(1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)) {
            val (whole, extra) = splitScale(scale)
            assertEquals(scale, whole * extra, 0.001f)
            assertTrue(whole >= 1 && extra in 1f..2f)
        }
    }
}
