package com.alideniz.adtmusic.core

import com.alideniz.adtmusic.data.cloud.Social
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Anında bildirim kime çalışır, sinyaller ne sıklıkla gider. */
class InstantRuleTest {
    @Test fun yalnizcaBildirimGelebilecekKisideCalisir() {
        fun wanted(setting: Boolean = true, fcm: Boolean = false, signedIn: Boolean = true, hasFriends: Boolean = true, canNotify: Boolean = true) =
            InstantRule.wanted(setting, fcm, signedIn, hasFriends, canNotify)
        assertTrue(wanted())
        assertFalse(wanted(setting = false))
        assertFalse(wanted(fcm = true)) // Google servisi çalışıyorsa duran bildirime gerek yok
        assertFalse(wanted(signedIn = false))
        assertFalse(wanted(hasFriends = false))
        assertFalse(wanted(canNotify = false))
    }

    @Test fun ilkSinyalHemenArkasiTekSinyalde() {
        val g = PingGate()
        assertEquals(0L, g.ask(1_000, 4_000))
        assertEquals(3_000L, g.ask(2_000, 4_000)) // ikinci mesaj kaybolmaz, 3 sn sonra haber gider
        assertNull(g.ask(2_500, 4_000)) // üçüncüsü bekleyenle birlikte gider
        g.fired(5_000)
        assertEquals(1_000L, g.ask(8_000, 4_000))
        g.fired(9_000)
        assertEquals(0L, g.ask(60_000, 4_000))
    }

    @Test fun yogunSohbetteAralikAcilir() {
        val b = PingBudget(busyAt = 3)
        repeat(2) { b.sent(it * 1_000L) }
        assertEquals(4_000L, b.gapMs(2_000))
        b.sent(2_000)
        assertEquals(60_000L, b.gapMs(3_000))
        assertEquals(4_000L, b.gapMs(3_601_500)) // bir saat geçince yeniden sık
    }

    @Test fun ciftinOburu() {
        val p = Social.pairId("bbb", "aaa")
        assertEquals("aaa", Social.otherOf(p, "bbb"))
        assertEquals("bbb", Social.otherOf(p, "aaa"))
    }
}
