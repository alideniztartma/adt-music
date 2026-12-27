package com.alideniz.adtmusic

import com.alideniz.adtmusic.ui.Routes
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Açılış arşivi hazırlanırken sayfaları gezen tur. */
class ArsivTuruTest {

    @Test
    fun `tur kullanicida calismaz`() = assertFalse(ArchiveTour.active)

    @Test
    fun `kenar cubugundaki sayfalar turda`() {
        val expected = listOf(
            Routes.SEARCH, Routes.LIBRARY, Routes.LIKED, Routes.DOWNLOADS, Routes.HISTORY, Routes.FOLLOWING,
            Routes.MOMENTS, Routes.mix("daily"), Routes.WRAPPED, Routes.STATS, Routes.BADGES, Routes.FRIENDS,
            Routes.BLENDS, Routes.SETTINGS,
        )
        assertTrue(ArchiveTour.pages.containsAll(expected), "eksik: ${expected - ArchiveTour.pages.toSet()}")
        // Yer tutucu ({kind} gibi) dolmadan gezilemez
        assertTrue(ArchiveTour.pages.none { '{' in it })
    }

    @Test
    fun `sessiz ses dosyasi gecerli`() {
        val wav = AudioSystem.getAudioInputStream(ByteArrayInputStream(ArchiveTour.silence(3)))
        assertEquals(3f, wav.frameLength / wav.format.frameRate)
        assertTrue(wav.readAllBytes().all { it == 128.toByte() })
    }
}
