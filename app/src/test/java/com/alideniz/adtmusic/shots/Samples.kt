package com.alideniz.adtmusic.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.CollectionRef
import com.alideniz.adtmusic.data.HomeFeed
import com.alideniz.adtmusic.data.Song
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/** Ekran görüntüleri için uydurma, telifsiz örnek veri ve çizilmiş kapaklar. */
object Samples {

    private val dir = File(System.getProperty("java.io.tmpdir"), "adt-covers").apply { mkdirs() }

    private val palettes = listOf(
        0xFFFF7A3D to 0xFF6B1E5F, 0xFF2F6BFF to 0xFF0B1B3F, 0xFF18B36B to 0xFF0E3B2E, 0xFFFFC145 to 0xFFD7263D,
        0xFF9D4DFF to 0xFF1B1040, 0xFFE9E4DA to 0xFF7A7469, 0xFFFF4D8D to 0xFF3A0F2B, 0xFF00A6A6 to 0xFF06373A,
    )

    /** Coil'in dosyadan okuyacağı basit geometrik kapak. */
    fun cover(i: Int): String {
        val f = File(dir, "c$i.png")
        if (!f.exists()) {
            val n = 480
            val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val (a, b) = palettes[i % palettes.size]
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, n.toFloat(), n.toFloat(), a.toInt(), b.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, n.toFloat(), n.toFloat(), p)
            p.shader = null
            p.color = 0x55FFFFFF
            when (i % 4) {
                0 -> c.drawCircle(n * 0.62f, n * 0.4f, n * 0.26f, p)
                1 -> for (k in 0..5) c.drawRect(n * 0.12f * k + 40, n * 0.5f - k * 26, n * 0.12f * k + 70, n * 0.5f + k * 26 + 20, p)
                2 -> { c.drawCircle(n * 0.5f, n * 0.5f, n * 0.34f, p); p.color = b.toInt(); c.drawCircle(n * 0.58f, n * 0.44f, n * 0.28f, p) }
                else -> { p.strokeWidth = 14f; for (k in 0..7) c.drawLine(0f, k * 70f, n.toFloat(), k * 70f + 120, p) }
            }
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return "file://${f.path}"
    }

    private val titles = listOf(
        "Gece Vapuru" to "Lale Sokağı", "Kırık Plak" to "Mavi Pazartesi", "Yarım Kalan Mektup ve Eski Bir Fotoğraf" to "Ada Rüzgârı",
        "Işıklar Sönünce" to "Şehir Uykusu", "Portakal Bahçesi" to "Asi Kıyısı", "Rüzgâr Gülü" to "Kuzey Işığı", "Dolunay" to "Lale Sokağı",
        "Sahilde Bir Gün" to "Tuz ve Limon", "Sessiz Film" to "Mavi Pazartesi", "Uzak Yıldız" to "Yörünge", "Son Tren" to "Peron Dokuz", "Çınaraltı" to "Ada Rüzgârı",
    )

    val songs: List<Song> = titles.mapIndexed { i, (t, a) ->
        Song("sample%05d".format(i), t, a, cover(i), 150L + i * 17)
    }

    val feed: HomeFeed
        get() = HomeFeed(
            quickPicks = songs.take(8),
            quickPicksSeed = songs[1],
            trending = songs.reversed(),
            featured = listOf("Akşam Üstü", "Yol Şarkıları", "Türkçe Akustik").mapIndexed { i, t -> CollectionRef("l$i", t, "ADT", cover(i + 3), CollectionKind.PLAYLIST, 40) },
            newReleases = listOf("Kıyı", "Dönence").mapIndexed { i, t -> CollectionRef("a$i", t, "Asi Kıyısı", cover(i + 6), CollectionKind.ALBUM, 10) },
        )

    val lrc = """
        [00:58.00]Bir vapur geçti gözlerimden
        [01:02.50]Işıkları suya düştü
        [01:07.00]Sen dönüp baktın mı bilmem
        [01:12.00]Şehir usulca küçüldü
        [01:17.50]Gece, bana adını söyle
        [01:22.00]Sabaha kalmadan önce
        [01:27.00]Bir yıldız daha kaydı işte
        [01:32.00]Ellerim ceplerimde
    """.trimIndent()

    /** Testler internete çıkmasın: sonuçlar her çalıştırmada aynı olsun. */
    fun blockNetwork() {
        // Kullanım bilgisi kartı öbür ekranların görüntüsünü örtmesin; kendi sınaması var (UsageScreenshotTest)
        androidx.test.core.app.ApplicationProvider.getApplicationContext<com.alideniz.adtmusic.AdtApp>().container.usage.closeNotice()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI?) = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 9)))
            override fun connectFailed(uri: URI?, sa: SocketAddress?, e: java.io.IOException?) = Unit
        })
    }
}
