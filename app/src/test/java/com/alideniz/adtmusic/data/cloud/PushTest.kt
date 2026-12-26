package com.alideniz.adtmusic.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushTest {

    @Test fun kanalAdiTahminEdilemezVeGecerli() {
        val a = Push.newTopic()
        val b = Push.newTopic()
        assertNotEquals(a, b)
        assertEquals(28, a.length)
        assertTrue(Push.validTopic(a))
    }

    @Test fun yabanciAdresKabulEdilmez() {
        // Arkadaşın belgesinden gelen değer başka bir adrese ya da yola dönüşemesin
        assertFalse(Push.validTopic(null))
        assertFalse(Push.validTopic("adtm../../evil"))
        assertFalse(Push.validTopic("https://evil.example/x"))
        assertFalse(Push.validTopic("adtmKISA"))
        assertFalse(Push.validTopic("baska" + "a".repeat(24)))
    }
}
