package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.platform.dbus.CALL
import com.alideniz.adtmusic.platform.dbus.DBusConnection
import com.alideniz.adtmusic.platform.dbus.DBusMessage
import com.alideniz.adtmusic.platform.dbus.Mpris
import com.alideniz.adtmusic.platform.dbus.Variant
import com.alideniz.adtmusic.platform.dbus.Wire
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.mprisState
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Linux medya denetiminin D-Bus dili: yanlış tek bir bayt bağlantıyı kopardığı için biçim burada sınanır. */
class MedyaTuslariTest {

    @Test
    fun `imza parcalara dogru ayrilir`() {
        assertEquals(listOf("s", "a{sv}", "as", "(ii)", "aa{s(xv)}"), Wire.split("sa{sv}as(ii)aa{s(xv)}"))
    }

    @Test
    fun `degerler yazilip okununca ayni kalir`() {
        val sig = "ysa{sv}asbdxv"
        val values = listOf<Any>(
            7, "Şarkı ğüşıöç", linkedMapOf("uzunluk" to Variant("x", 212_000_000L), "adlar" to Variant("as", listOf("a", "bc"))),
            emptyList<String>(), true, 0.4, -5L, Variant("a{sv}", emptyMap<String, Variant>()),
        )
        val w = Wire.Writer()
        Wire.split(sig).zip(values).forEach { (t, v) -> w.write(t, v) }
        val r = Wire.Reader(w.bytes(), ByteOrder.LITTLE_ENDIAN)
        assertEquals(values, Wire.split(sig).map { r.read(it) })
        assertEquals(w.size, r.position)
    }

    @Test
    fun `ileti yazilip okununca ayni kalir`() {
        val bytes = DBusMessage(CALL, path = "/a/b", iface = "x.y", member = "Seek", destination = "o.k", signature = "x", body = listOf(5_000_000L)).encode(42)
        var at = 0
        val m = DBusMessage.decode { n -> bytes.copyOfRange(at, at + n).also { at += n } }
        assertEquals(bytes.size, at)
        assertEquals(listOf("/a/b", "x.y", "Seek", "o.k", 42, listOf(5_000_000L)), listOf(m.path, m.iface, m.member, m.destination, m.serial, m.body))
    }

    @Test
    fun `veriyolu adresi bulunur`() {
        assertEquals("/run/user/1000/bus", DBusConnection.sessionSocket { if (it == "DBUS_SESSION_BUS_ADDRESS") "unix:path=/run/user/1000/bus,guid=ab" else null })
        assertEquals("/run/user/7/bus", DBusConnection.sessionSocket { if (it == "XDG_RUNTIME_DIR") "/run/user/7" else null })
        assertEquals(null, DBusConnection.sessionSocket { null })
    }

    @Test
    fun `sarki yolu gecerli ve benzersiz`() {
        val paths = listOf("a-b", "a_b", "ab", "a_2db", null).map { Mpris.trackPath(it) }
        assertEquals(paths.size, paths.toSet().size)
        assertTrue(paths.all { Regex("(/[A-Za-z0-9_]+)+").matches(it) }, "$paths")
    }

    @Test
    fun `sure bilinmiyorsa sarkinin kendi suresi kullanilir`() {
        val s = PlayerUiState(isBuffering = true, current = Song("k", "Ad", "Kişi", null, 200))
        assertEquals(200_000, mprisState(s, 0.333f, 0).lengthMs)
        assertEquals(199_500, mprisState(s, 0.333f, 199_500).lengthMs)
        assertTrue(mprisState(s, 0.333f, 0).playing)
        assertEquals(0.33, mprisState(s, 0.333f, 0).volume)
    }
}
