package com.alideniz.adtmusic.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

class CloudClockTest {

    @Test fun mikrosaniyeliZamanOkunur() {
        assertEquals(1_766_473_937_123L, CloudClock.isoToMillis("2025-12-23T07:12:17.123456Z"))
        assertEquals(1_766_473_937_124L, CloudClock.isoToMillis("2025-12-23T07:12:17.123500Z")) // yuvarlama
        assertEquals(1_766_473_937_000L, CloudClock.isoToMillis("2025-12-23T07:12:17Z"))
        assertNull(CloudClock.isoToMillis("dün"))
    }

    @Test fun hassasOlcumBaslikGurultusunuYener() {
        val local = System.currentTimeMillis()
        // Sunucu bizden tam 1234 ms ileride; gidiş-dönüş 80 ms
        val server = local + 40 + 1234
        CloudClock.learnPrecise(Instant.ofEpochMilli(server).toString(), local, local + 80)
        assertTrue(CloudClock.precise)
        val offset1 = CloudClock.now() - System.currentTimeMillis()
        assertTrue("fark: $offset1", abs(offset1 - 1234) <= 5)
        // 1 sn çözünürlüklü "Date" başlığı (yarım saniye yanlış) hassas ölçümü bozmasın
        val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("GMT")
        }
        CloudClock.learn(fmt.format(java.util.Date(local + 1234 - 600)), local, local + 80)
        val offset2 = CloudClock.now() - System.currentTimeMillis()
        assertTrue("başlık bozdu: $offset2", abs(offset2 - 1234) <= 5)
        // Daha yavaş (gürültülü) ölçüm en iyisinin yerini almasın
        CloudClock.learnPrecise(Instant.ofEpochMilli(local + 1234 + 900).toString(), local, local + 1_500)
        val offset3 = CloudClock.now() - System.currentTimeMillis()
        assertTrue("yavaş ölçüm bozdu: $offset3", abs(offset3 - 1234) <= 5)
        // Saat elle büyük ölçüde değişirse yeniden öğrenilir
        CloudClock.learnPrecise(Instant.ofEpochMilli(local + 60_040).toString(), local, local + 80)
        val offset4 = CloudClock.now() - System.currentTimeMillis()
        assertTrue("yeniden öğrenmedi: $offset4", abs(offset4 - 60_000) <= 5)
        // Temizle: diğer testler sıfır farkla çalışsın
        CloudClock.learnPrecise(Instant.ofEpochMilli(System.currentTimeMillis() + 40).toString(), System.currentTimeMillis(), System.currentTimeMillis() + 80)
        assertFalse(abs(CloudClock.now() - System.currentTimeMillis()) > 50)
    }
}
