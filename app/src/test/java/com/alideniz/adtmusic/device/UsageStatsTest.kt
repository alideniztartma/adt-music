package com.alideniz.adtmusic.device

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.core.UsageFeature
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.UsageStats
import com.alideniz.adtmusic.data.cloud.FirebaseApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Kullanım sayıları: ne zaman, ne gidiyor; kapatınca gerçekten duruyor mu. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class UsageStatsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs get() = context.getSharedPreferences("adt_usage", Context.MODE_PRIVATE)
    private val settings = Settings(context)
    private var clock = 1_798_545_600_000L // 29 Aralık 2026, öğlen
    private var net = true
    private var answer = 200
    private var during: () -> Unit = {}
    private val sent = mutableListOf<Pair<Request, JSONObject>>()
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val r = chain.request()
        during()
        if (chain.call().isCanceled()) throw java.io.IOException("iptal")
        if (answer < 0) throw java.io.IOException("bağlantı yok")
        if (answer == 200) sent += r to JSONObject(Buffer().also { r.body!!.writeTo(it) }.readUtf8())
        Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(answer).message("x").body("{}".toResponseBody("application/json".toMediaType())).build()
    }.build()

    private fun usage(key: String = "anahtar") = UsageStats(context, settings, FirebaseApi(http, key, "deneme"), { net }, CoroutineScope(Dispatchers.Unconfined)) { clock }
    private fun flush(u: UsageStats, force: Boolean = false) = runBlocking { u.flush(force) }
    private fun add(i: Int): Map<String, Long> = sent[i].second.getJSONArray("writes").getJSONObject(0).getJSONArray("updateTransforms").let { a ->
        (0 until a.length()).associate { a.getJSONObject(it).let { t -> t.getString("fieldPath") to t.getJSONObject("increment").getString("integerValue").toLong() } }
    }
    private fun dayOf(i: Int) = sent[i].second.getJSONArray("writes").getJSONObject(0).getJSONObject("update").getString("name").substringAfterLast('/')

    @Test fun kartGorunmedenHicbirSeySayilmaz() {
        val u = usage()
        assertTrue("varsayılan açık", settings.usageStats.value); assertTrue(u.notice.value)
        u.opened(); u.played(); u.listened(200_000); u.feature(UsageFeature.LYRICS); u.crashed(); u.playbackError(false); flush(u, true); u.left()
        assertTrue(sent.isEmpty()); assertNull(prefs.getString("days", null))
    }

    @Test fun kartGorununceGider() {
        val u = usage(); u.opened(); u.noticeSeen(); u.played(); u.listened(125_000); flush(u, true)
        val all = sent.indices.map { add(it) }
        assertEquals(1L, all.sumOf { it["people"] ?: 0 }); assertEquals(1L, all.sumOf { it["opens"] ?: 0 }); assertEquals(1L, all.sumOf { it["plays"] ?: 0 }); assertEquals(2L, all.sumOf { it["min"] ?: 0 })
        assertTrue("kart kapatılana kadar durur", u.notice.value)
        u.closeNotice(); assertFalse(u.notice.value); assertFalse(usage().notice.value)
    }

    @Test fun istekteKimlikYok() {
        val u = usage(); u.noticeSeen(); flush(u)
        val (r, body) = sent.single()
        assertNull(r.header("Authorization")); assertNull(r.header("Cookie")); assertNull(r.url.query)
        val keys = body.getJSONArray("writes").getJSONObject(0).getJSONObject("update").getJSONObject("fields").keys().asSequence().toSet()
        assertEquals(setOf("gapKey", "appKey", "osKey"), keys)
        assertTrue(add(0).keys.all { it.matches(Regex("(people|fresh|opens|plays|min|crash|err|limit)|(gap\\.g|os\\.s|app\\.v)[0-9_]+|feat\\.[a-z]+")) })
    }

    @Test fun kapatincaDururVeSilinir() {
        val u = usage(); u.noticeSeen(); u.listened(300_000); net = false; u.opened(); u.left()
        assertTrue(prefs.getString("days", "")!!.length > 5)
        settings.usageStats.set(false)
        assertNull(prefs.getString("days", null)); assertNull(prefs.all["last_day"])
        net = true; u.opened(); u.played(); u.crashed(); flush(u, true)
        assertTrue(sent.isEmpty()); assertNull(prefs.getString("days", null))
        // Uygulama yeniden açılınca da kapalı
        val again = UsageStats(context, Settings(context), FirebaseApi(http, "a", "deneme"), { true }, CoroutineScope(Dispatchers.Unconfined)) { clock }
        again.opened(); runBlocking { again.flush(true) }; assertTrue(sent.isEmpty())
    }

    @Test fun surenIstekKapatincaKesilir() {
        val u = usage(); net = false; u.noticeSeen(); net = true
        during = { settings.usageStats.set(false) }
        flush(u, true)
        assertTrue(sent.isEmpty()); assertNull(prefs.getString("days", null))
    }

    @Test fun internetsizkenBeklerSonraDogruGuneYazilir() {
        net = false
        val u = usage(); u.noticeSeen(); u.played(); u.listened(170_000); u.left()
        clock += 2 * 86_400_000L
        // Süreç bu arada ölmüş olabilir
        val next = usage(); next.opened(); flush(next, true); assertTrue(sent.isEmpty())
        net = true; flush(next, true)
        assertEquals(2, sent.size)
        assertEquals(1L, add(0)["people"]); assertEquals(1L, add(0)["gap.g31"]); assertEquals(3L, add(0)["min"])
        assertEquals("iki gün ara", 1L, add(1)["gap.g2"])
        assertEquals(2, java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(dayOf(0)), java.time.LocalDate.parse(dayOf(1))).toInt())
    }

    @Test fun baglantiKopuncaTekrarDener() {
        val u = usage(); answer = -1; u.noticeSeen(); flush(u, true); answer = 200; flush(u, true)
        assertEquals(1, sent.size); assertEquals(1L, add(0)["people"])
        flush(u, true); assertEquals("aynı şey iki kez gitmez", 1, sent.size)
    }

    @Test fun eskiGunlerSilinir() {
        net = false; val u = usage(); u.noticeSeen(); clock += 20 * 86_400_000L
        net = true; u.opened(); flush(u, true)
        assertEquals(1, sent.size); assertEquals(1L, add(0)["gap.g20"])
    }

    @Test fun sunucuReddedinceSikDenemez() {
        var calls = 0; during = { calls++ }; answer = 403
        val u = usage(); u.noticeSeen(); flush(u); assertEquals(1, calls); flush(u); assertEquals(1, calls)
        clock += 7 * 3_600_000L; answer = 200; flush(u); assertEquals(1, sent.size); assertEquals(1L, add(0)["people"])
    }

    @Test fun sikGonderilmez() {
        val u = usage(); u.noticeSeen(); flush(u); assertEquals(1, sent.size)
        repeat(10) { u.played(); flush(u) }; assertEquals(1, sent.size)
        clock += 2 * 3_600_000L; flush(u); assertEquals(2, sent.size); assertEquals(10L, add(1)["plays"])
    }

    @Test fun gizliModdaOzellikSayilmaz() {
        settings.pauseHistory.set(true); val u = usage(); net = false; u.noticeSeen(); u.feature(UsageFeature.LYRICS); net = true; flush(u, true)
        assertFalse(add(0).keys.any { it.startsWith("feat") })
    }

    @Test fun kisaAyrilikYeniAcilisDegil() {
        val u = usage(); net = false; u.opened(); u.noticeSeen(); u.left(); clock += 10_000; u.opened(); u.opened(); u.left(); clock += 120_000; u.opened(); net = true; flush(u, true)
        assertEquals(2L, add(0)["opens"])
    }

    @Test fun cokmeDiskeYazilirSonraGider() {
        val u = usage(); net = false; u.noticeSeen(); u.crashed(); net = true
        flush(usage(), true); assertEquals(1L, add(0)["crash"])
    }

    @Test fun anahtarsizDerlemedeHicCalismaz() {
        val u = usage(key = ""); assertFalse(u.notice.value); u.noticeSeen(); u.opened(); flush(u, true); assertTrue(sent.isEmpty())
    }

    @Test fun yedektenGeriYuklemeKapaliAyariAcmaz() {
        settings.usageStats.set(false)
        assertFalse(settings.snapshot().has("usage_stats"))
        settings.restore(JSONObject().put("usage_stats", true)); assertFalse(settings.usageStats.value)
    }
}
