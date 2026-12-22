@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Şarkı tamamen indirildiyse yalnızca indirilen dosyayı, değilse [online] kaynağı kullanır.
 * Seçim ilk açılışta bir kez yapılır: şarkı çalarken indirme biterse ses ortadan başka bir akışa geçmez.
 */
class DownloadFirstDataSource(
    private val downloaded: () -> DataSource,
    private val online: () -> DataSource,
    private val isDownloaded: (String) -> Boolean,
) : DataSource {

    private var source: DataSource? = null
    private val listeners = mutableListOf<TransferListener>()

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        source?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val s = source ?: run {
            val id = dataSpec.key ?: dataSpec.uri.host.orEmpty()
            (if (isDownloaded(id)) downloaded() else online()).also { chosen ->
                listeners.forEach(chosen::addTransferListener)
                source = chosen
            }
        }
        return s.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        source?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = source?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = source?.responseHeaders ?: emptyMap()

    override fun close() {
        source?.close()
    }
}
