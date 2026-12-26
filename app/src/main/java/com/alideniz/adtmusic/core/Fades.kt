package com.alideniz.adtmusic.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Ses seviyesi eğrileri (0..1). */
object Fades {

    /** Eşit güçlü geçiş: iki şarkı üst üste binerken toplam ses çukur yapmaz. */
    fun powerIn(t: Float): Float = sin(t.coerceIn(0f, 1f) * PI / 2).toFloat()
    fun powerOut(t: Float): Float = cos(t.coerceIn(0f, 1f) * PI / 2).toFloat()

    /**
     * Şarkının sonundaki kısılma. Şarkı geçiş süresinin iki katından kısaysa ya da süresi bilinmiyorsa kısılmaz.
     */
    fun tail(positionMs: Long, durationMs: Long, fadeMs: Long): Float {
        if (fadeMs <= 0 || durationMs <= fadeMs * 2) return 1f
        val left = durationMs - positionMs
        return if (left >= fadeMs) 1f else powerIn(left.toFloat() / fadeMs)
    }

    /** Uyku zamanlayıcısı: kulağa düzgün gelsin diye sona doğru hızlanan kısılma. */
    fun sleep(leftMs: Long, fadeMs: Long): Float {
        if (fadeMs <= 0 || leftMs >= fadeMs) return 1f
        val t = (leftMs.toFloat() / fadeMs).coerceIn(0f, 1f)
        return t * t
    }

    /**
     * Uyku zamanlayıcısının kısılma süresi: seçilen sürenin en fazla beşte biri, en çok 30 sn.
     */
    fun sleepFadeMs(totalMs: Long): Long = (totalMs / 5).coerceIn(3_000L, 30_000L)
}
