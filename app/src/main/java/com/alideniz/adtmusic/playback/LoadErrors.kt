@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import androidx.media3.common.C
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.alideniz.adtmusic.core.LoadFailure
import com.alideniz.adtmusic.core.RetryPolicy
import com.alideniz.adtmusic.data.StreamGuard
import com.alideniz.adtmusic.data.UnplayableException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import java.io.IOException

/**
 * Önbellekteki yarım veri başka bir kalitenin akışından geliyordu: veri silindi,
 * şarkı baştan (yeni akışla) açılmalı. Aynı yüklemeyi sürdürmek sesi bozar.
 */
class StreamChangedException : IOException("Akış değişti, şarkı yeniden açılıyor")

private fun Throwable.causes(): List<Throwable> =
    generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(12).toList()

fun Throwable.httpCode(): Int? =
    causes().filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode

/** Media3 / NewPipe hatasını yeniden deneme politikasının diline çevirir. */
fun Throwable.loadFailure(): LoadFailure {
    val chain = causes()
    return RetryPolicy.classify(
        error = this,
        httpCode = httpCode(),
        limited = StreamGuard.isLimit(this),
        unplayable = chain.any { it is UnplayableException || it is ContentNotAvailableException },
    )
}

fun Throwable.streamChanged(): Boolean = causes().any { it is StreamChangedException }

/** Akış yüklenirken hangi hatada ne kadar bekleneceği: bkz. [RetryPolicy]. */
class AdtLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val e = loadErrorInfo.exception
        if (e.streamChanged()) return C.TIME_UNSET
        return RetryPolicy.delayMs(e.loadFailure(), loadErrorInfo.errorCount) ?: C.TIME_UNSET
    }

    /** Ne zaman pes edileceğine [getRetryDelayMsFor] karar verir. */
    override fun getMinimumLoadableRetryCount(dataType: Int): Int = Int.MAX_VALUE
}
