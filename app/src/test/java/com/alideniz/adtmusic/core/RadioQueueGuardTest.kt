package com.alideniz.adtmusic.core

import com.alideniz.adtmusic.playback.PlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioQueueGuardTest {
    @Test fun gecYanitAyniSarkiBaskaSirayaGectiyseEklenmez() {
        val request = RadioQueueGuard("seed", listOf("seed", "old"))
        assertTrue(request.accepts(listOf("seed", "old")))
        assertFalse(request.accepts(listOf("seed", "new")))
        assertFalse(request.accepts(listOf("old", "seed")))
        assertFalse(request.accepts(emptyList()))
        assertFalse(RadioQueueGuard("missing", listOf("old")).accepts(listOf("old")))
    }

    @Test fun karistirmadaGercekSiradakiSayisiKullanilir() {
        val order = intArrayOf(4, 1, 3, 0, 2)
        assertEquals(4, RadioQueueGuard.remaining(order, 4))
        assertEquals(1, RadioQueueGuard.remaining(order, 0))
        assertEquals(0, RadioQueueGuard.remaining(order, 2))
        assertNull(RadioQueueGuard.remaining(order, 5))
    }

    @Test fun otomatikRadyoSonradanKapananAyarVeUykuyaUyar() {
        assertTrue(RadioQueueGuard.allowed(true, false, true, true, false))
        assertFalse(RadioQueueGuard.allowed(false, false, true, true, false))
        assertFalse(RadioQueueGuard.allowed(true, true, true, true, false))
        assertFalse(RadioQueueGuard.allowed(true, false, false, true, false))
        assertFalse(RadioQueueGuard.allowed(true, false, true, false, false))
        assertFalse(RadioQueueGuard.allowed(true, false, true, true, true))
        assertTrue(RadioQueueGuard.shouldResume(true, true, false))
        assertFalse(RadioQueueGuard.shouldResume(true, false, false))
        assertFalse(RadioQueueGuard.shouldResume(true, true, true))
        assertFalse(RadioQueueGuard.shouldResume(false, true, false))
    }

    @Test fun hazirAmaSesOdagiBastirilanOynaticidaDuraklatGosterilir() {
        assertTrue(PlayerUiState(playWhenReady = true, isReady = true).active)
        assertTrue(PlayerUiState(playWhenReady = true, isBuffering = true).active)
        assertFalse(PlayerUiState(playWhenReady = false, isReady = true).active)
        assertFalse(PlayerUiState(playWhenReady = true).active) // boş/bitti
    }
}
