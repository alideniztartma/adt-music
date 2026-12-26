package com.alideniz.adtmusic.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alideniz.adtmusic.platform.LruCache
import com.alideniz.adtmusic.platform.loadPixels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val blurred = LruCache<String, ImageBitmap>(12)

/**
 * Kapaktan bulanık zemin. `Modifier.blur` tam ekran bulanıklığı pencere her çizildiğinde yeniden hesaplar;
 * oynatıcı açıkken bu saniyede 60-120 kez demektir. Burada kapak bir kez küçültülüp bulanıklaştırılır, sonra
 * yalnızca büyütülerek çizilir. Zaten bulanık olduğu için göze aynı görünür.
 *
 * [strength]: bulanıklığın genişliğe oranı (0,1 = genişliğin onda biri).
 */
@Composable
fun BlurredCover(url: String?, strength: Float, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, url, strength) {
        if (url.isNullOrBlank()) { value = null; return@produceState }
        val key = "$strength|$url"
        value = blurred.get(key) ?: runCatching {
            val src = loadPixels(url, 160) ?: return@runCatching null
            withContext(Dispatchers.Default) {
                // Compose'un blur(r) ölçüsü: standart sapma ≈ 0,58 × r; üç kutu geçişinde yarıçap ≈ standart sapma
                val radius = Math.round(src.width * strength * 0.58f)
                val px = boxBlur(src.pixels, src.width, src.height, radius)
                val img = java.awt.image.BufferedImage(src.width, src.height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                img.setRGB(0, 0, src.width, src.height, px, 0, src.width)
                img.toComposeImageBitmap()
            }
        }.getOrNull()?.also { blurred.put(key, it) } ?: value
    }
    Crossfade(image, modifier, tween(220), label = "blurredCover") { img ->
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
    }
}

/** Üç geçişli kutu bulanıklığı (Gauss'a çok yakın). Kenarlar en yakın pikselle sürer, resim kararmaz. */
internal fun boxBlur(pixels: IntArray, w: Int, h: Int, radius: Int): IntArray {
    if (radius <= 0 || w <= 0 || h <= 0) return pixels.copyOf()
    var a = pixels.copyOf()
    var b = IntArray(pixels.size)
    val n = 2 * radius + 1
    fun pass(count: Int, length: Int, start: (Int) -> Int, step: Int) {
        for (line in 0 until count) {
            val s = start(line)
            var r = 0; var g = 0; var bl = 0
            fun at(i: Int) = a[s + i.coerceIn(0, length - 1) * step]
            for (i in -radius..radius) { val p = at(i); r += (p shr 16) and 255; g += (p shr 8) and 255; bl += p and 255 }
            for (i in 0 until length) {
                b[s + i * step] = (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (bl / n)
                val out = at(i - radius); val inn = at(i + radius + 1)
                r += ((inn shr 16) and 255) - ((out shr 16) and 255)
                g += ((inn shr 8) and 255) - ((out shr 8) and 255)
                bl += (inn and 255) - (out and 255)
            }
        }
        val t = a; a = b; b = t
    }
    repeat(3) {
        pass(h, w, { it * w }, 1)
        pass(w, h, { it }, w)
    }
    return a
}
