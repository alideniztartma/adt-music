package com.alideniz.adtmusic.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Aracının adresi: tanınmayan her şey "kurulu değil" sayılır, oturum jetonu başka yere gitmez. */
class FcmConfigTest {
    private fun j(url: String, app: String = "1:123:android:0a1b2c", sender: String = "123") = """{ "url": "$url", "app": "$app", "sender": "$sender" }"""

    @Test fun gecerliAyar() {
        val c = Fcm.parse(j("https://adt-push.alideniz.workers.dev/"), "anahtar")!!
        assertEquals("https://adt-push.alideniz.workers.dev", c.url)
        assertEquals("anahtar", c.key)
    }

    @Test fun kuruluDegil() {
        assertNull(Fcm.parse(null, "k"))
        assertNull(Fcm.parse("", "k"))
        assertNull(Fcm.parse("404: Not Found", "k"))
        assertNull(Fcm.parse(j(""), "k"))
        assertNull(Fcm.parse(j("http://adt-push.a.workers.dev"), "k"))
        assertNull(Fcm.parse(j("https://evil.example/adt.workers.dev"), "k"))
        assertNull(Fcm.parse(j("https://adt.workers.dev.evil.example"), "k"))
        assertNull(Fcm.parse(j("https://a.workers.dev", app = "1:123:web:0a"), "k"))
        assertNull(Fcm.parse(j("https://a.workers.dev", sender = ""), "k"))
    }
}
