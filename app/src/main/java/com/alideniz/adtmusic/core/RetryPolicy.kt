package com.alideniz.adtmusic.core

import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Akış yüklenirken karşılaşılan sorunun türü. */
enum class LoadFailure {
    /** İnternet yok ya da koptu: beklemeye değer. */
    OFFLINE,
    /** Akış adresinin süresi doldu / başka ağa geçildi (403, 410): adres yenilenip hemen denenir. */
    EXPIRED,
    /** YouTube bu ağı sınırladı: ısrar etmek durumu kötüleştirir. */
    LIMITED,
    /** Şarkı gerçekten çalınamıyor (silinmiş, bölge kısıtı…). */
    UNPLAYABLE,
    /** Sunucu geçici hata verdi (5xx, 429). */
    SERVER,
    OTHER,
}

/**
 * Akış hatasında kaç kez ve ne kadar bekleyerek yeniden deneneceği.
 * ExoPlayer'ın varsayılanı her hatayı aynı biçimde 3 kez dener; bu hem kopan internette erken pes eder
 * hem de YouTube sınırladığında aynı anda birkaç "ceza" yazdırır.
 */
object RetryPolicy {

    const val OFFLINE_TRIES = 40

    fun classify(error: Throwable?, httpCode: Int?, limited: Boolean, unplayable: Boolean): LoadFailure = when {
        limited -> LoadFailure.LIMITED
        unplayable -> LoadFailure.UNPLAYABLE
        httpCode == 403 || httpCode == 404 || httpCode == 410 -> LoadFailure.EXPIRED
        httpCode == 429 || (httpCode != null && httpCode >= 500) -> LoadFailure.SERVER
        isNetwork(error) -> LoadFailure.OFFLINE
        else -> LoadFailure.OTHER
    }

    /** Hatanın (ya da nedenlerinden birinin) bağlantı sorunu olup olmadığı. */
    fun isNetwork(error: Throwable?): Boolean =
        generateSequence(error) { it.cause?.takeIf { c -> c !== it } }.take(10).any {
            it is UnknownHostException || it is ConnectException || it is SocketTimeoutException ||
                it is NoRouteToHostException || it is SocketException || it is SSLException || it is InterruptedIOException
        }

    /** [attempt] 1'den başlar. null: vazgeç, hatayı oynatıcıya bildir. */
    fun delayMs(kind: LoadFailure, attempt: Int): Long? = when (kind) {
        LoadFailure.LIMITED, LoadFailure.UNPLAYABLE -> null
        LoadFailure.EXPIRED -> if (attempt <= 2) (attempt - 1) * 700L else null
        // 1, 2, 4, 5, 5… sn: tünelde ya da asansörde birkaç dakika kopsa da kaldığı yerden sürer
        LoadFailure.OFFLINE -> if (attempt <= OFFLINE_TRIES) backoff(attempt, 5_000L) else null
        LoadFailure.SERVER -> if (attempt <= 4) backoff(attempt, 8_000L) else null
        LoadFailure.OTHER -> if (attempt <= 3) backoff(attempt, 4_000L) else null
    }

    private fun backoff(attempt: Int, max: Long): Long =
        (1_000L shl (attempt - 1).coerceIn(0, 10)).coerceAtMost(max)
}
