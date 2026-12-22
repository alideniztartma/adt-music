package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class RetryPolicyTest {
    @Test fun siniflandirma() {
        val net = IOException("Akış çözülemedi", UnknownHostException("youtube.com"))
        assertEquals(LoadFailure.OFFLINE, RetryPolicy.classify(net, null, limited = false, unplayable = false))
        assertEquals(LoadFailure.EXPIRED, RetryPolicy.classify(IOException(), 403, limited = false, unplayable = false))
        assertEquals(LoadFailure.LIMITED, RetryPolicy.classify(IOException(), 403, limited = true, unplayable = false))
        assertEquals(LoadFailure.UNPLAYABLE, RetryPolicy.classify(IOException(), null, limited = false, unplayable = true))
        assertEquals(LoadFailure.SERVER, RetryPolicy.classify(IOException(), 503, limited = false, unplayable = false))
        assertEquals(LoadFailure.OTHER, RetryPolicy.classify(IOException("?"), null, limited = false, unplayable = false))
        assertFalse(RetryPolicy.isNetwork(null))
    }

    @Test fun kendineBagliNedenSonsuzDonguyeGirmez() {
        val e = object : IOException("x") { override val cause: Throwable get() = this }
        assertFalse(RetryPolicy.isNetwork(e))
    }

    @Test fun sinirlamadaIsrarEtmez() {
        assertNull(RetryPolicy.delayMs(LoadFailure.LIMITED, 1))
        assertNull(RetryPolicy.delayMs(LoadFailure.UNPLAYABLE, 1))
    }

    @Test fun suresiDolanAdresHemenYenilenir() {
        assertEquals(0L, RetryPolicy.delayMs(LoadFailure.EXPIRED, 1))
        assertNull(RetryPolicy.delayMs(LoadFailure.EXPIRED, 3))
    }

    @Test fun kopanInternetteBirkacDakikaBekler() {
        val total = (1..RetryPolicy.OFFLINE_TRIES).sumOf { RetryPolicy.delayMs(LoadFailure.OFFLINE, it)!! }
        assertTrue("toplam $total ms", total in 120_000..300_000)
        assertNull(RetryPolicy.delayMs(LoadFailure.OFFLINE, RetryPolicy.OFFLINE_TRIES + 1))
        assertEquals(5_000L, RetryPolicy.delayMs(LoadFailure.OFFLINE, 30))
        assertNotNull(RetryPolicy.delayMs(LoadFailure.OTHER, 3))
        assertNull(RetryPolicy.delayMs(LoadFailure.OTHER, 4))
    }
}
