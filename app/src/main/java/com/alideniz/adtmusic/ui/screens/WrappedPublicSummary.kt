package com.alideniz.adtmusic.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.data.WrappedData
import java.text.NumberFormat
import java.util.Locale

/**
 * Public-only fallback for sharing a Wrapped summary. No partner data is accepted
 * by this renderer, no view capture is needed, and no covers are fetched.
 * Uses the same palette and editorial sections as the original summary slide.
 */
internal fun renderWrappedPublicSummary(
    context: Context,
    w: WrappedData,
    background: Int,
    accentA: Int,
    accentB: Int,
    foreground: Int,
): Bitmap {
    val image = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val medium = ResourcesCompat.getFont(context, R.font.archivo_medium) ?: Typeface.DEFAULT
    val bold = ResourcesCompat.getFont(context, R.font.archivo_extrabold) ?: Typeface.DEFAULT_BOLD
    val fmt = NumberFormat.getIntegerInstance(Locale.forLanguageTag("tr-TR"))
    val tr = Locale.forLanguageTag("tr-TR")

    fun alpha(color: Int, opacity: Float) = Color.argb(
        (Color.alpha(color) * opacity.coerceIn(0f, 1f)).toInt(),
        Color.red(color), Color.green(color), Color.blue(color),
    )

    fun blob(x: Float, y: Float, radius: Float, color: Int, opacity: Float) {
        shape.style = Paint.Style.FILL
        shape.shader = RadialGradient(
            x, y, radius,
            intArrayOf(alpha(color, opacity), alpha(color, 0f)),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, 1080f, 1920f, shape)
        shape.shader = null
    }

    fun line(
        value: String, x: Float, y: Float, width: Float,
        size: Float, color: Int, heavy: Boolean = false, minimum: Float = size,
    ) {
        text.color = color
        text.typeface = if (heavy) bold else medium
        text.textSize = size
        val clean = value.replace(Regex("[\\r\\n]+"), " ").trim()
        val bounds = Rect()
        fun extent(s: String): Float {
            text.getTextBounds(s, 0, s.length, bounds)
            // Conservative extra guard for substituted fonts and raster bearings.
            return maxOf(text.measureText(s), bounds.right.toFloat(),
                s.codePointCount(0, s.length) * text.textSize * .60f)
        }
        val safe = (width - 12f).coerceAtLeast(1f)
        val measured = extent(clean)
        if (measured > safe) text.textSize = (size * safe / measured).coerceAtLeast(minimum)
        var visible = clean
        if (extent(clean) > safe) {
            var end = clean.length
            do {
                end = clean.offsetByCodePoints(end, -1)
                visible = clean.substring(0, end).trimEnd() + "…"
            } while (end > 0 && extent(visible) > safe)
        }
        val luminance = (.2126 * Color.red(foreground) + .7152 * Color.green(foreground) + .0722 * Color.blue(foreground))
        text.setShadowLayer(4f, 0f, 2f, alpha(if (luminance > 127) Color.BLACK else Color.WHITE, .26f))
        canvas.save()
        canvas.clipRect(x, y + text.ascent() - 8f, x + width, y + text.descent() + 8f)
        canvas.drawText(visible, x, y, text)
        canvas.restore()
        text.clearShadowLayer()
    }

    canvas.drawColor(background)
    // Same soft, colorful blobs and off-axis orbit shapes as the story backdrop.
    blob(165f, 355f, 780f, accentA, .70f)
    blob(1010f, 1510f, 930f, accentB, .80f)
    blob(700f, 870f, 550f, accentA, .34f)
    shape.style = Paint.Style.FILL
    shape.color = alpha(background, .14f)
    canvas.drawRect(0f, 0f, 1080f, 1920f, shape)
    shape.style = Paint.Style.STROKE
    shape.strokeWidth = 3f
    shape.color = alpha(foreground, .19f)
    canvas.save()
    canvas.rotate(-16f, 990f, 180f)
    repeat(7) { i ->
        val r = 80f + 45f * i
        canvas.drawOval(RectF(990f - r, 180f - r * .72f, 990f + r, 180f + r * .72f), shape)
    }
    canvas.restore()
    repeat(5) { i -> canvas.drawCircle(65f, 1730f, 85f + i * 58f, shape) }
    shape.style = Paint.Style.FILL

    val secondary = alpha(foreground, .81f)
    line("ADT WRAPPED · ${w.title.uppercase(tr)}", 76f, 126f, 928f, 34f, secondary, true, 24f)
    line("ADT Wrapped", 70f, 265f, 940f, 108f, foreground, true, 72f)
    line(w.title, 76f, 345f, 928f, 51f, secondary, true, 36f)

    w.topArtists.firstOrNull()?.let { artist ->
        // Abstract local disc artwork, never a remote portrait.
        shape.color = alpha(foreground, .14f)
        canvas.drawCircle(156f, 490f, 75f, shape)
        shape.color = alpha(accentA, .94f)
        canvas.drawCircle(156f, 490f, 58f, shape)
        shape.style = Paint.Style.STROKE
        shape.strokeWidth = 4f
        shape.color = alpha(foreground, .45f)
        repeat(3) { i -> canvas.drawCircle(156f, 490f, 40f - i * 9f, shape) }
        shape.style = Paint.Style.FILL
        shape.color = foreground
        canvas.drawCircle(156f, 490f, 6f, shape)
        line("1 NUMARALI SANATÇI", 258f, 443f, 746f, 34f, secondary, true, 25f)
        line(artist.name, 258f, 527f, 746f, 65f, foreground, true, 34f)
    }

    // Two bounded columns. Long names stay inside their own column.
    line("EN ÇOK SANATÇI", 76f, 679f, 440f, 33f, secondary, true, 24f)
    line("EN ÇOK ŞARKI", 560f, 679f, 442f, 33f, secondary, true, 24f)
    w.topArtists.take(5).forEachIndexed { i, artist ->
        line("${i + 1}. ${artist.name}", 76f, 755f + i * 68f, 443f, 42f, foreground, true, 28f)
    }
    w.topSongs.take(5).forEachIndexed { i, song ->
        line("${i + 1}. ${song.song.title}", 560f, 755f + i * 68f, 442f, 42f, foreground, true, 28f)
    }

    val minutes = when {
        w.measuredMs == 0L && w.unknownDurationPlays > 0 -> "—"
        w.measuredMs > 0L && w.minutes == 0L -> "<1"
        else -> fmt.format(w.minutes)
    }
    line(if (w.unknownDurationPlays > 0) "ÖLÇÜLEN DAKİKA" else "DAKİKA", 76f, 1185f, 440f, 34f, secondary, true, 24f)
    line(minutes, 76f, 1282f, 440f, 85f, foreground, true, 42f)
    line("KİŞİLİK", 560f, 1185f, 442f, 34f, secondary, true)
    line(w.personality.name, 560f, 1263f, 442f, 51f, foreground, true, 30f)

    line("ZİRVE SAAT", 76f, 1388f, 440f, 34f, secondary, true)
    line("%02d:00".format(Locale.ROOT, w.peakHour), 76f, 1475f, 440f, 64f, foreground, true, 40f)
    line("EN UZUN SERİ", 560f, 1388f, 442f, 34f, secondary, true)
    line("${fmt.format(w.longestStreak)} gün", 560f, 1475f, 442f, 64f, foreground, true, 36f)
    line("${fmt.format(w.plays)} çalma · ${fmt.format(w.distinctSongs)} şarkı · ${fmt.format(w.distinctArtists)} sanatçı",
        76f, 1610f, 928f, 42f, foreground, true, 28f)
    if (w.unknownDurationPlays > 0) {
        line("${fmt.format(w.unknownDurationPlays)} kaydın süresi bilinmiyor.", 76f, 1690f, 928f, 30f, secondary, minimum = 24f)
    }

    // ADT MUSIC wordmark footer; no personal names or labels.
    shape.color = foreground
    canvas.drawCircle(105f, 1825f, 28f, shape)
    shape.color = background
    canvas.drawOval(RectF(91f, 1828f, 105f, 1838f), shape)
    shape.strokeWidth = 4f
    shape.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(104f, 1833f, 104f, 1811f, shape)
    canvas.drawLine(104f, 1811f, 116f, 1816f, shape)
    line("ADT MUSIC", 150f, 1840f, 854f, 35f, foreground, true)
    return image
}
