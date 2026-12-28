package com.alideniz.adtmusic.device

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.data.Clip
import com.alideniz.adtmusic.data.Clips
import com.alideniz.adtmusic.data.LyricsTranslator
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.StreamGuard
import com.grack.nanojson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ClipsTest {
    private fun clips() = Clips(ApplicationProvider.getApplicationContext<Context>(), StreamGuard().apply { reportLimited("deneme: ağa çıkma") })
    private fun song(id: String, thumb: String? = null, sec: Long = 200) = Song(id, "Ad", "Sanatçı", thumb, sec)

    /** YouTube Music'in gerçek arama yanıtı (kısaltılmış). */
    @Test fun aramaYanitiOkunur() {
        val json = JsonParser.`object`().from(javaClass.getResource("/ytm-klip-arama.json")!!.readText())
        val list = Clips.parse(json)
        assertEquals(4, list.size)
        assertEquals("Antidepresan", list[0].title)
        assertEquals("Mert Demir ve Mabel Matiz", list[0].artist)
        assertEquals(241, list[0].durationSec)
        assertTrue(list[0].official)
        assertTrue(Clips.parse(JsonParser.`object`().from("{}")).isEmpty())
    }

    @Test fun videoOlanSarkininKlibiKendisi() = runBlocking {
        assertEquals(Clip("vid00000001", 200), clips().find(song("vid00000001", "https://i.ytimg.com/vi/x/hqdefault.jpg")))
        assertNull("ağ yokken kare kapaklı şarkıda klip çıkmaz", clips().find(song("a", "https://lh3.googleusercontent.com/x")))
    }

    @Test fun kapatilanKlipGeriGelmez() = runBlocking {
        val s = song("vid00000002", "https://i.ytimg.com/vi/x/hqdefault.jpg")
        clips().block(s.id)
        assertNull(clips().find(s))
        assertEquals("izlemek yine mümkün", "vid00000002", clips().findToWatch(s)?.videoId)
        clips().unblock(s.id)
        assertEquals("vid00000002", clips().find(s)?.videoId)
    }

    @Test fun ceviriYanitiOkunur() {
        val (text, from) = LyricsTranslator.parse("""[[["Gece vapuru\n","The night boat\n",null,null,3],["kalkıyor","is leaving",null,null,1],[null,null,null,"x"]],null,"en",null]""")
        assertEquals("Gece vapuru\nkalkıyor", text)
        assertEquals("en", from)
    }

    /** Pil azken (şarjda değilse) hareketli kapak hiç başlamaz. */
    @Suppress("DEPRECATION")
    @Test fun dusukPildeOynamaz() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        fun pil(yuzde: Int, sarj: Int) = c.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
            .putExtra(android.os.BatteryManager.EXTRA_LEVEL, yuzde).putExtra(android.os.BatteryManager.EXTRA_SCALE, 100).putExtra(android.os.BatteryManager.EXTRA_PLUGGED, sarj))
        pil(9, 0); org.junit.Assert.assertFalse(com.alideniz.adtmusic.ui.screens.batteryAllowsClips(c))
        pil(9, 1); assertTrue(com.alideniz.adtmusic.ui.screens.batteryAllowsClips(c))
        pil(60, 0); assertTrue(com.alideniz.adtmusic.ui.screens.batteryAllowsClips(c))
    }
}
