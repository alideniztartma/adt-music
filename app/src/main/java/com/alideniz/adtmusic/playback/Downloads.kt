@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.AdtDao
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

enum class DlState { QUEUED, DOWNLOADING, DONE, FAILED }

data class DlInfo(val state: DlState, val progress: Float)

/** İndirmeleri yönetir ve durumlarını arayüze akış olarak verir. */
class DownloadTracker(
    private val context: Context,
    private val media: MediaStack,
    private val settings: Settings,
    private val dao: AdtDao,
    private val scope: CoroutineScope,
) {
    val manager: DownloadManager = DownloadManager(
        context,
        media.databaseProvider,
        media.downloadCache,
        media.downloadUpstream,
        Executors.newFixedThreadPool(3),
    ).apply {
        maxParallelDownloads = 3
        requirements = requirementsFor(settings.downloadWifiOnly.value)
    }

    private val _states = MutableStateFlow<Map<String, DlInfo>>(emptyMap())
    val states: StateFlow<Map<String, DlInfo>> = _states.asStateFlow()

    /** Ekran görüntüsü testleri: gerçek indirme olmadan durumları gösterir. */
    @androidx.annotation.VisibleForTesting
    fun showForTest(map: Map<String, DlInfo>) { _states.value = map }

    private val loaded = MutableStateFlow(false)
    /** Kayıtlı indirmeler okundu mu (açılışta arka planda okunur). */
    val ready: StateFlow<Boolean> = loaded.asStateFlow()

    init {
        media.markedDone = { id -> _states.value[id]?.state == DlState.DONE }
        manager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) {
                _states.update { it + (download.request.id to download.toInfo()) }
                watchProgress()
            }

            override fun onDownloadRemoved(manager: DownloadManager, download: Download) {
                _states.update { it - download.request.id }
            }
        })
        // Kayıtlar diskte: açılışı bekletmesin
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    manager.downloadIndex.getDownloads().use { cursor ->
                        buildMap<String, DlInfo> { while (cursor.moveToNext()) cursor.download.let { put(it.request.id, it.toInfo()) } }
                    }
                }.getOrDefault(emptyMap())
            }
            _states.update { saved + it }
            loaded.value = true
        }
    }

    private var progressJob: Job? = null

    /** İlerleme yüzdesi dinleyiciyle gelmez: yalnızca indirme sürerken yoklanır. */
    private fun watchProgress() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (manager.currentDownloads.isNotEmpty()) {
                val running = manager.currentDownloads.associate { it.request.id to it.toInfo() }
                _states.update { it + running }
                delay(700)
            }
        }
    }

    /**
     * Uygulama kapanınca yarım kalan indirmeleri sürdürür (Android süreci öldürdüyse kendiliğinden başlamazlar).
     * Uygulama ekrandayken çağrılmalı.
     */
    suspend fun resumePending() {
        ready.first { it }
        val waiting = _states.value.any { it.value.state == DlState.QUEUED || it.value.state == DlState.DOWNLOADING }
        if (waiting) command { DownloadService.start(context, AdtDownloadService::class.java) }
        // Bağlantı koptuğu için inemeyenler: her açılışta bir kez, az sayıda yeniden dene
        if (context.container.network.online.value && context.container.guard.backgroundAllowed) retryFailed(10)
    }

    /** Başarısız olanları yeniden sıraya alır. */
    fun retryFailed(limit: Int = Int.MAX_VALUE) {
        val failed = _states.value.filterValues { it.state == DlState.FAILED }.keys.take(limit)
        if (failed.isEmpty()) return
        scope.launch { dao.songsByIds(failed).forEach { download(it.toSong()) } }
    }

    /**
     * Arka plandayken Android servis başlatmaya izin vermeyebilir (ör. bildirimden beğenince otomatik indirme):
     * uygulama çökmesin, iş doğrudan yöneticiye verilsin.
     */
    private fun command(fallback: () -> Unit = {}, viaService: () -> Unit) {
        try {
            viaService()
        } catch (e: IllegalStateException) {
            runCatching { manager.resumeDownloads(); fallback() }
        }
    }

    private fun Download.toInfo(): DlInfo = when (state) {
        Download.STATE_COMPLETED -> DlInfo(DlState.DONE, 1f)
        Download.STATE_DOWNLOADING -> DlInfo(DlState.DOWNLOADING, (percentDownloaded / 100f).coerceIn(0f, 1f))
        Download.STATE_FAILED -> DlInfo(DlState.FAILED, 0f)
        else -> DlInfo(DlState.QUEUED, 0f)
    }

    private val lyricsGate = kotlinx.coroutines.sync.Semaphore(3)

    fun download(song: Song) {
        context.container.usage.feature(com.alideniz.adtmusic.core.UsageFeature.DOWNLOAD)
        scope.launch {
            dao.ensureSong(song)
            val request = DownloadRequest.Builder(song.id, MediaStack.uriFor(song.id))
                .setCustomCacheKey(song.id)
                .setData(song.title.toByteArray())
                .build()
            command({ manager.addDownload(request) }) {
                DownloadService.sendAddDownload(context, AdtDownloadService::class.java, request, false)
            }
            // Sözleri de önceden al: internetsiz dinlerken de görünsün (toplu indirmede sunucuyu boğmasın: en fazla 3 aynı anda)
            lyricsGate.withPermit {
                try { context.container.lyrics.lyricsFor(song) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { }
            }
        }
    }

    fun downloadAll(songs: List<Song>) = songs.forEach {
        val st = _states.value[it.id]?.state
        if (st == null || st == DlState.FAILED) download(it)
    }

    fun remove(id: String) {
        command({ manager.removeDownload(id) }) {
            DownloadService.sendRemoveDownload(context, AdtDownloadService::class.java, id, false)
        }
    }

    fun removeAll() {
        command({ manager.removeAllDownloads() }) {
            DownloadService.sendRemoveAllDownloads(context, AdtDownloadService::class.java, false)
        }
    }

    fun setWifiOnly(wifiOnly: Boolean) {
        settings.downloadWifiOnly.set(wifiOnly)
        command({ manager.requirements = requirementsFor(wifiOnly) }) {
            DownloadService.sendSetRequirements(context, AdtDownloadService::class.java, requirementsFor(wifiOnly), false)
        }
    }

    private fun requirementsFor(wifiOnly: Boolean) =
        Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
}

class AdtDownloadService : DownloadService(
    NOTIFICATION_ID,
    DownloadService.DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    CHANNEL_ID,
    R.string.download_channel,
    0,
) {
    private val helper by lazy { DownloadNotificationHelper(this, CHANNEL_ID) }

    override fun getDownloadManager(): DownloadManager = container.downloads.manager

    override fun getScheduler(): Scheduler? = null

    /**
     * Android 15 arka plandaki uzun indirmeye günde 6 saat verir; süre dolunca servis durmazsa uygulamayı çökertir.
     * Kalanlar sırada bekler, uygulama açılınca sürer.
     */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification {
        val intent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val count = downloads.count { it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED }
        return helper.buildProgressNotification(
            this, R.drawable.ic_notification, intent,
            if (count > 0) "$count şarkı indiriliyor" else "İndirmeler",
            downloads, notMetRequirements,
        )
    }

    companion object {
        const val NOTIFICATION_ID = 7341
        const val CHANNEL_ID = "adt_downloads"
    }
}
