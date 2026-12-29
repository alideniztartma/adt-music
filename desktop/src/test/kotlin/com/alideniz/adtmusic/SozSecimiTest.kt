package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.LyricsRepository
import com.alideniz.adtmusic.data.Song
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Süreler gerçek kayıtların (Tom Odell - Another Love: albüm 4:04, radyo sürümü 3:47), sözler uydurma. */
class SozSecimiTest {
    private fun soz(sn: Double, metin: String, ad: String = "Another Love", kim: String = "Tom Odell", akan: Boolean = true) =
        JSONObject().put("trackName", ad).put("artistName", kim).put("duration", sn).put("plainLyrics", metin)
            .put("syncedLyrics", if (akan) "[00:01]$metin" else JSONObject.NULL)

    private fun sarki(sn: Long, ad: String = "Another Love") = Song("x", ad, "Tom Odell - Topic", null, sn)

    @Test
    fun `ayni adda iki soz varsa suresi uyan secilir`() {
        val hepsi = listOf(soz(244.0, "albüm"), soz(227.3, "radyo"), soz(227.0, "başkası", kim = "Biri"), soz(227.0, "başka şarkı", ad = "Heal"))
        assertEquals("[00:01]radyo" to "radyo", LyricsRepository.pick(sarki(227), hepsi))
        assertEquals("[00:01]albüm" to "albüm", LyricsRepository.pick(sarki(244), hepsi))
    }

    @Test
    fun `suresi uymayan akan soz yerine duz metin gelir`() {
        assertEquals(null to "radyo", LyricsRepository.pick(sarki(227), listOf(soz(244.0, "albüm"), soz(227.0, "radyo", akan = false))))
        assertEquals(null to "albüm", LyricsRepository.pick(sarki(227), listOf(soz(244.0, "albüm"))))
        assertEquals(null to "albüm", LyricsRepository.pick(sarki(-1), listOf(soz(244.0, "albüm"))))
        assertNull(LyricsRepository.pick(sarki(227), listOf(soz(227.0, "başkası", kim = "Biri"))))
    }
}
