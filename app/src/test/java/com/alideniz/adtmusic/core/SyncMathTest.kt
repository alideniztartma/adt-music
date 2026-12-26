package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMathTest {

    private fun nudge(f: SyncMath.Fix) = (f as SyncMath.Fix.Nudge).factor

    @Test fun kucukKaymaHizlaKapanir() {
        // Dinleyen 300 ms önde: biraz yavaşla, sarma yok
        val f = SyncMath.decide(300, playing = true, buffering = false, sinceSeekMs = 10_000)
        assertTrue(f is SyncMath.Fix.Nudge)
        assertTrue(nudge(f) < 1f && nudge(f) >= 1f - SyncMath.MAX_NUDGE)
        // 300 ms geride: biraz hızlan
        val g = SyncMath.decide(-300, playing = true, buffering = false, sinceSeekMs = 10_000)
        assertTrue(nudge(g) > 1f && nudge(g) <= 1f + SyncMath.MAX_NUDGE)
    }

    @Test fun cokYakinsaDokunma() {
        assertEquals(1f, nudge(SyncMath.decide(20, true, false, 10_000)), 0f)
        assertEquals(1f, nudge(SyncMath.decide(-30, true, false, 10_000)), 0f)
    }

    @Test fun buyukKaymadaSarilir() {
        assertEquals(SyncMath.Fix.Seek, SyncMath.decide(2_000, true, false, 10_000))
        assertEquals(SyncMath.Fix.Seek, SyncMath.decide(-900, true, false, 10_000))
        // Az önce sarıldıysa tekrar sarma (tamponlama payı), en fazla hızla yaklaş
        val f = SyncMath.decide(-900, true, false, 1_000)
        assertEquals(1f + SyncMath.MAX_NUDGE, nudge(f), 1e-4f)
    }

    @Test fun tamponlanirkenVeDurukenDuzeltmeYok() {
        assertEquals(1f, nudge(SyncMath.decide(400, true, buffering = true, sinceSeekMs = 10_000)), 0f)
        assertEquals(1f, nudge(SyncMath.decide(200, playing = false, buffering = false, sinceSeekMs = 10_000)), 0f)
        assertEquals(SyncMath.Fix.Seek, SyncMath.decide(800, playing = false, buffering = false, sinceSeekMs = 10_000))
    }

    @Test fun duzeltmeAsmadanYakinsar() {
        // 1 sn'de bir yeniden hesaplanınca kayma her adımda küçülür ve işaret değiştirmez
        var drift = 600.0
        repeat(60) {
            val f = nudge(SyncMath.decide(drift.toLong(), true, false, 10_000))
            drift += (f - 1f) * 1000.0 // 1 sn boyunca f hızıyla çalınca kaymanın değişimi
            assertTrue("aştı: $drift", drift >= 0)
        }
        assertTrue("kapanmadı: $drift", drift <= SyncMath.DEAD_ZONE + 1)
    }

    @Test fun yuklemePayiOgrenilir() {
        // Hep 400 ms geride kalıyorsa pay artar, öndeyse azalır, sınırları aşmaz
        assertEquals(900L, SyncMath.learnLead(700, -400))
        assertEquals(500L, SyncMath.learnLead(700, 400))
        assertEquals(0L, SyncMath.learnLead(100, 5_000))
        assertEquals(2_500L, SyncMath.learnLead(2_400, -5_000))
    }

    @Test fun siradakineErkenGecinceGeriDonulmez() {
        // Dinleten hâlâ "a" diyor, sırada "b" var; dinleyen b'ye yeni geçti: bekle
        assertTrue(SyncMath.wentAhead("b", "a", "b", 800))
        // Beklenenden uzun sürdüyse (dinleten başa sardı) onun şarkısına dön
        assertTrue(!SyncMath.wentAhead("b", "a", "b", SyncMath.EARLY_MS))
        // Aynı şarkıdaysak ya da bambaşka bir şarkıya geçildiyse bekleme yok
        assertTrue(!SyncMath.wentAhead("a", "a", "b", 800))
        assertTrue(!SyncMath.wentAhead("c", "a", "b", 800))
        assertTrue(!SyncMath.wentAhead("b", "a", null, 800))
        assertTrue(!SyncMath.wentAhead(null, "a", null, 0))
    }

    @Test fun ilkFarkBirKezSarilir() {
        assertTrue(SyncMath.needsFirstFix(-450, corrected = false))
        assertTrue(SyncMath.needsFirstFix(450, corrected = false))
        // Zaten yakınsa, bir kez sarıldıysa ya da ölçüm saçmaysa sarma
        assertTrue(!SyncMath.needsFirstFix(150, corrected = false))
        assertTrue(!SyncMath.needsFirstFix(-450, corrected = true))
        assertTrue(!SyncMath.needsFirstFix(20_000, corrected = false))
    }
}
