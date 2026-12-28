package com.alideniz.adtmusic.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.graphics.Rect
import androidx.core.content.res.ResourcesCompat
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.data.WrappedData
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A standalone, deterministic 1080×1920 share poster.
 * No window screenshot, clipping, UI controls, remote artwork, personal notes or audio.
 */
internal fun wrappedPoster(context: Context, w: WrappedData): Bitmap {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val ink = Color.rgb(17, 19, 34)
    val paper = Color.rgb(248, 244, 236)
    val lime = Color.rgb(220, 250, 121)
    val muted = Color.rgb(187, 192, 202)
    val regular = ResourcesCompat.getFont(context, R.font.archivo_medium) ?: Typeface.DEFAULT
    val bold = ResourcesCompat.getFont(context, R.font.archivo_extrabold) ?: Typeface.DEFAULT_BOLD
    val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    val fmt = NumberFormat.getIntegerInstance(Locale.forLanguageTag("tr-TR"))

    fun line(value: String, x: Float, y: Float, width: Float, size: Float, color: Int, heavy: Boolean = false, min: Float = size) {
        text.color = color
        text.typeface = if (heavy) bold else regular
        text.textSize = size
        val plain = value.replace(Regex("[\\r\\n]+"), " ").trim()
        val bounds = Rect()
        // Check advances and actual glyph bounds, with a conservative character
        // budget for font substitution on some Android devices.
        fun extent(s: String): Float {
            text.getTextBounds(s, 0, s.length, bounds)
            return maxOf(text.measureText(s), bounds.right.toFloat(),
                s.codePointCount(0, s.length) * text.textSize * .60f)
        }
        val safeWidth = (width - 14f).coerceAtLeast(1f)
        val initial = extent(plain)
        if (initial > safeWidth) text.textSize = (size * safeWidth / initial).coerceAtLeast(min)
        var visible = plain
        if (extent(plain) > safeWidth) {
            var end = plain.length
            do {
                end = plain.offsetByCodePoints(end, -1)
                visible = plain.substring(0, end).trimEnd() + "…"
            } while (end > 0 && extent(visible) > safeWidth)
        }
        // No glyph may paint outside its column.
        canvas.save()
        canvas.clipRect(x, y + text.ascent() - 6f, x + width, y + text.descent() + 6f)
        canvas.drawText(visible, x, y, text)
        canvas.restore()
    }
    fun box(left: Float, top: Float, right: Float, bottom: Float) {
        shape.style = Paint.Style.FILL
        shape.color = Color.argb(22, 248, 244, 236)
        canvas.drawRoundRect(RectF(left, top, right, bottom), 30f, 30f, shape)
    }
    canvas.drawColor(ink)
    shape.shader = RadialGradient(972f, 190f, 720f, intArrayOf(Color.argb(64, 183, 161, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, 1080f, 1920f, shape)
    shape.shader = null
    shape.style = Paint.Style.STROKE
    shape.strokeWidth = 2f
    shape.color = Color.argb(55, 183, 161, 255)
    canvas.save()
    canvas.rotate(-18f, 900f, 210f)
    repeat(15) { i ->
        val r = 80f + i * 31f
        canvas.drawOval(RectF(900f-r, 210f-r*.68f, 900f+r, 210f+r*.68f), shape)
    }
    canvas.restore()

    line("ADT / WRAPPED", 76f, 108f, 700f, 44f, lime, true)
    line(w.title.uppercase(Locale.forLanguageTag("tr-TR")), 76f, 176f, 928f, 39f, muted, true)
    line("ADT", 68f, 330f, 940f, 152f, paper, true, 106f)
    line("Wrapped", 68f, 475f, 940f, 150f, lime, true, 92f)
    line("SESİNİN İZİ", 76f, 533f, 928f, 34f, muted, true)

    // Real hourly history makes every listener's central print different.
    val cx = 540f
    val cy = 708f
    val max = (w.hourPlays.maxOrNull() ?: 1).coerceAtLeast(1)
    shape.style = Paint.Style.STROKE
    repeat(7) { n ->
        shape.strokeWidth = 2f
        shape.color = Color.argb(42 + n * 5, 220, 250, 121)
        canvas.drawCircle(cx, cy, 42f + n * 20f, shape)
    }
    shape.strokeCap = Paint.Cap.ROUND
    repeat(72) { i ->
        val a = (i * 2 * PI / 72 - PI / 2).toFloat()
        val value = w.hourPlays.getOrElse(i / 3) { 0 }
        val inner = 92f
        val outer = 110f + 73f * value / max
        shape.strokeWidth = if (i % 3 == 0) 6f else 3f
        shape.color = if (value > 0) lime else Color.argb(70, 220, 250, 121)
        canvas.drawLine(cx + inner*cos(a), cy + inner*sin(a), cx + outer*cos(a), cy + outer*sin(a), shape)
    }
    shape.style = Paint.Style.FILL
    shape.color = lime
    canvas.drawCircle(cx, cy, 27f, shape)
    shape.color = ink
    canvas.drawCircle(cx, cy, 7f, shape)

    box(64f, 930f, 530f, 1134f)
    box(550f, 930f, 1016f, 1134f)
    val measured = if (w.measuredMs == 0L && w.unknownDurationPlays > 0) "—"
        else if (w.minutes == 0L) "<1" else fmt.format(w.minutes)
    line(measured, 94f, 1032f, 406f, 76f, paper, true, 40f)
    line("ÖLÇÜLEN DAKİKA", 94f, 1095f, 406f, 29f, muted, true, 22f)
    line(fmt.format(w.plays), 580f, 1032f, 406f, 76f, paper, true, 40f)
    line("DİNLEME", 580f, 1095f, 406f, 29f, muted, true)

    line("EN ÇOK DİNLEDİĞİN", 70f, 1220f, 938f, 29f, lime, true)
    line("SANATÇILAR", 70f, 1280f, 466f, 30f, muted, true)
    line("ŞARKILAR", 563f, 1280f, 455f, 30f, muted, true)
    w.topArtists.take(5).forEachIndexed { i, a ->
        line("${i + 1}. ${a.name}", 70f, 1350f + i * 58f, 455f, 36f, paper, true, 28f)
    }
    w.topSongs.take(5).forEachIndexed { i, s ->
        line("${i + 1}. ${s.song.title}", 563f, 1350f + i * 58f, 455f, 36f, paper, true, 28f)
    }
    val signature = w.personality.name.takeIf { w.plays >= 10 && w.periodActiveDays >= 3 && w.unknownDurationPlays == 0 }
        ?: "${fmt.format(w.distinctSongs)} farklı şarkı"
    line(signature, 70f, 1710f, 938f, 55f, lime, true, 34f)
    line("Kayıtlı ADT Music geçmişine göre", 70f, 1786f, 938f, 31f, muted)
    if (w.unknownDurationPlays > 0) {
        line("${fmt.format(w.unknownDurationPlays)} kaydın süresi bilinmiyor.", 70f, 1828f, 938f, 28f, muted)
    }
    line("ADT MUSIC", 70f, 1886f, 938f, 30f, paper, true)
    return bitmap
}
