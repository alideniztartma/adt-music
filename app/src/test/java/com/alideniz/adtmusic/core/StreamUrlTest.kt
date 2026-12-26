package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlTest {
    private val url = "https://rr3---sn-x.googlevideo.com/videoplayback?expire=1766430000&ei=a&itag=251&source=youtube&clen=3821123&dur=231.2&cpn=zz"

    @Test fun sorgudanOkur() {
        assertEquals(251, StreamUrl.itag(url))
        assertEquals(3_821_123L, StreamUrl.length(url))
        assertEquals(1_766_430_000_000L, StreamUrl.expiresAtMs(url))
    }

    @Test fun yoldanOkur() {
        val p = "https://x.googlevideo.com/videoplayback/expire/99/itag/140/clen/12/"
        assertEquals(140, StreamUrl.itag(p))
        assertEquals(12L, StreamUrl.length(p))
    }

    @Test fun eksikBilgi() {
        assertEquals(0, StreamUrl.itag("https://a.b/c"))
        assertNull(StreamUrl.expiresAtMs("https://a.b/c?expire=&x=1"))
        // "itag" başka bir parametrenin içinde geçince karışmaz
        assertEquals(0, StreamUrl.itag("https://a.b/c?xitag=5"))
    }

    @Test fun ayniAdres() {
        assertTrue(StreamUrl.sameAddress(url, url.replace("&cpn=zz", "&cpn=yy")))
        assertFalse(StreamUrl.sameAddress(url, url.replace("itag=251", "itag=140")))
        assertFalse(StreamUrl.sameAddress("https://a/1", "https://a/2"))
    }

    @Test fun farkliKalitelerKarismaz() {
        val opus = StreamFormat(251, 3_821_123)
        assertTrue(opus.compatibleWith(StreamFormat.of(url)))
        assertFalse(opus.compatibleWith(StreamFormat(140, 3_821_123)))
        assertFalse(opus.compatibleWith(StreamFormat(251, 99)))
        // Eski önbellek: bilgi yok, engel sayılmaz
        assertTrue(StreamFormat.UNKNOWN.compatibleWith(opus))
        assertFalse(StreamFormat(0, 50).compatibleWith(opus))
    }
}
