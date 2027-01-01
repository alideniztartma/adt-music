package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRuleTest {
    @Test fun gorusmedeCalarZilCalarkenSusar() {
        // 0 normal, 1 zil, 2 telefon görüşmesi, 3 WhatsApp / Discord gibi, 4 arama eleme
        assertEquals(listOf(2, 3, 5, 6), (-1..7).filter(CallRule::talking))
    }

    @Test fun yalnizAramaninKestigiMuzikSurer() {
        assertTrue(CallRule.cutByCall(lostAt = 1_000, now = 1_000))
        assertTrue(CallRule.cutByCall(lostAt = 1_000, now = 11_000))
        // Dakikalar önce başka bir video başladıysa, sonra gelen arama müziği açmasın
        assertFalse(CallRule.cutByCall(lostAt = 1_000, now = 11_001))
        // Elle durdurulduysa arama başlayınca çalmasın
        assertFalse(CallRule.cutByCall(lostAt = 0, now = 5_000))
    }
}
