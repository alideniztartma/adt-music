@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.alideniz.adtmusic.core.StreamFormat
import com.alideniz.adtmusic.core.StreamUrl
import com.alideniz.adtmusic.data.NewPipeDownloader
import com.alideniz.adtmusic.data.ResolvedStream
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.YouTubeLimitedException
import com.alideniz.adtmusic.data.YouTubeRepository
import okhttp3.Interceptor
import okhttp3.Call
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Oynatıcının veri katmanı:
 *
 *  adt://<videoId>  →  indirildiyse [indirmeler]  |  değilse [akıllı çalma önbelleği]  →  YouTube akışı
 *
 * Şarkı indirildiyse ya da yakın zamanda dinlendiyse internet hiç kullanılmaz.
 * Her önbellek kaydı tek bir akışa (itag + boyut) aittir: yarım kalan şarkı aynı akıştan tamamlanır,
 * Wi-Fi'da yüksek kalite başlayıp mobil veride düşük kaliteyle sürerek bozulmaz.
 */
class MediaStack(
    private val context: Context,
    private val settings: Settings,
    private val youtube: YouTubeRepository,
    baseClient: () -> OkHttpClient,
    private val dataUsage: DataUsage? = null,
) {
    val databaseProvider = StandaloneDatabaseProvider(context)

    /** Dinlenen şarkıların otomatik önbelleği: dolunca en eski kullanılan silinir. */
    val playerCache = SimpleCache(
        File(context.cacheDir, "player_cache"),
        LeastRecentlyUsedCacheEvictor(settings.cacheSizeMb.value.coerceAtLeast(128) * 1024L * 1024L),
        databaseProvider,
    )

    /** Kullanıcının indirdiği şarkılar: asla otomatik silinmez. */
    val downloadCache = SimpleCache(
        File(context.filesDir, "downloads"),
        NoOpCacheEvictor(),
        databaseProvider,
    )

    private val resolved = ConcurrentHashMap<String, ResolvedStream>()

    /** googlevideo.com istekleri için YouTube'un beklediği başlıklar. */
    private val mediaClient: OkHttpClient by lazy { baseClient().newBuilder()
        .addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            if (!req.url.host.endsWith("googlevideo.com")) return@Interceptor chain.proceed(req)
            val b = req.newBuilder()
            if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) {
                b.header("User-Agent", YoutubeParsingHelper.getVisionOsUserAgent(null))
            } else {
                b.header("User-Agent", NewPipeDownloader.USER_AGENT)
            }
            if (YoutubeParsingHelper.isWebStreamingUrl(url)) {
                b.header("Origin", "https://www.youtube.com")
                b.header("Referer", "https://www.youtube.com/")
            }
            val response = chain.proceed(b.build())
            // Adresin süresi doldu ya da ağ değişti (adresler IP'ye bağlıdır): unut ki yeniden denemede tazesi alınsın
            if (response.code == 403 || response.code == 410) forgetUrl(url)
            response
        })
        .apply { dataUsage?.let { addNetworkInterceptor(it.interceptor) } }
        .build()
    }

    val cacheKeyFactory = CacheKeyFactory { spec: DataSpec ->
        spec.key ?: spec.uri.host ?: spec.uri.toString()
    }

    private val resolveLocks = ConcurrentHashMap<String, Any>()

    private fun forgetUrl(url: String) {
        resolved.entries.filter { StreamUrl.sameAddress(it.value.url, url) }.forEach { resolved.remove(it.key); youtube.invalidateStream(it.key) }
        clipUrls.entries.filter { StreamUrl.sameAddress(it.value.url, url) }.forEach { clipUrls.remove(it.key) }
    }

    /** Önbellekteki (yarım) verinin hangi akıştan geldiği. */
    private fun storedFormat(cache: SimpleCache, id: String): StreamFormat {
        if (cache.getCachedBytes(id, 0, C.LENGTH_UNSET.toLong()) <= 0) return StreamFormat.UNKNOWN
        val meta = cache.getContentMetadata(id)
        return StreamFormat(
            itag = meta.get(META_ITAG, 0L).toInt(),
            length = meta.get(META_LENGTH, meta.get(ContentMetadata.KEY_CONTENT_LENGTH, 0L)),
        )
    }

    /** Geçerli akış adresi: bellekte varsa o, yoksa YouTube'dan çözülür. Aynı şarkı iki kez aynı anda çözülmez. */
    private fun streamFor(id: String, want: StreamFormat): ResolvedStream =
        synchronized(resolveLocks.getOrPut(id) { Any() }) {
            val cached = resolved[id]
            if (cached != null && cached.expiresAtMs - 120_000 > System.currentTimeMillis() &&
                want.compatibleWith(StreamFormat.of(cached.url))
            ) return@synchronized cached
            youtube.resolveBlocking(id, effectiveQuality(), want).also {
                if (resolved.size > 200) resolved.clear()
                resolved[id] = it
            }
        }

    private fun resolverFor(cache: SimpleCache, download: Boolean) = object : ResolvingDataSource.Resolver {
        override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
            val uri = dataSpec.uri
            if (uri.scheme != SCHEME) return dataSpec
            val id = uri.host ?: throw IOException("Geçersiz şarkı adresi")
            // YouTube sınırlamışken indirme kuyruğu her şarkı için yeni istek atıp süreyi uzatmasın
            if (download && !youtube.guard.backgroundAllowed) throw YouTubeLimitedException("YouTube sınırladı, indirme bekliyor")
            val want = storedFormat(cache, id)
            val stream = try {
                streamFor(id, want)
            } catch (e: Exception) {
                throw IOException("Akış çözülemedi: ${e.message}", e)
            }
            val got = StreamFormat.of(stream.url)
            if (want.known && !want.compatibleWith(got)) {
                // Eski akış artık yok: yarım veri işe yaramaz
                cache.removeResource(id)
                if (dataSpec.position > 0) throw StreamChangedException()
            }
            if (got.known && (want.itag != got.itag || !want.known)) {
                cache.applyContentMetadataMutations(
                    id,
                    ContentMetadataMutations().set(META_ITAG, got.itag.toLong()).set(META_LENGTH, got.length),
                )
            }
            return dataSpec.withUri(Uri.parse(stream.url))
        }
    }

    private val okHttpFactory = OkHttpDataSource.Factory(Call.Factory { mediaClient.newCall(it) })

    private fun upstream(cache: SimpleCache, download: Boolean): DataSource.Factory = ResolvingDataSource.Factory(
        DataSource.Factory { ChunkedDataSource(okHttpFactory.createDataSource()) },
        resolverFor(cache, download),
    )

    /** Çalma için: ağdan okur, adt:// adreslerini gerçek akışa çevirir. */
    private val playerUpstream: DataSource.Factory = upstream(playerCache, download = false)

    /** İndirmeler için aynı kaynak; yarım kalan indirmeyi aynı akıştan sürdürür. */
    val downloadUpstream: DataSource.Factory = upstream(downloadCache, download = true)

    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetching = ConcurrentHashMap.newKeySet<String>()

    /**
     * Sıradaki şarkının akış adresini çözer ve ilk [bytes] baytını önbelleğe alır.
     * Böylece şarkıya geçildiğinde "yükleniyor" beklemesi olmaz.
     */
    fun prefetch(id: String, bytes: Long = PREFETCH_BYTES) {
        if (!youtube.guard.backgroundAllowed) return
        if (!prefetching.add(id)) return
        prefetchScope.launch {
            try {
                if (isDownloaded(id) || isFullyCached(id)) return@launch
                if (playerCache.getCachedBytes(id, 0, bytes) >= bytes) return@launch
                val ds = CacheDataSource.Factory()
                    .setCache(playerCache)
                    .setUpstreamDataSourceFactory(playerUpstream)
                    .setCacheKeyFactory(cacheKeyFactory)
                    .createDataSource()
                val spec = DataSpec.Builder()
                    .setUri(uriFor(id))
                    .setKey(id)
                    .setPosition(0)
                    .setLength(bytes)
                    .build()
                CacheWriter(ds, spec, null, null).cache()
            } catch (_: Exception) {
            } finally {
                prefetching.remove(id)
            }
        }
    }

    /** Mobil veride tasarruf açıksa düşük kalite seçilir. */
    fun effectiveQuality(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        if (cm?.isActiveNetworkMetered == true) {
            return when (val m = settings.mobileQuality.value) {
                "same" -> if (settings.mobileDataSaver.value) "low" else settings.audioQuality.value
                else -> m
            }
        }
        return settings.audioQuality.value
    }

    /** Yalnızca akış adresini önceden çözer (veri indirmez). */
    fun warmUrl(id: String) {
        if (!youtube.guard.backgroundAllowed) return
        prefetchScope.launch {
            runCatching {
                if (!isDownloaded(id) && !isFullyCached(id)) streamFor(id, storedFormat(playerCache, id))
            }
        }
    }

    /** Oynatıcının kullandığı kaynak zinciri: indirilmişse yalnızca o dosya, değilse akıllı önbellek + ağ. */
    fun playerDataSourceFactory(): DataSource.Factory {
        val online = CacheDataSource.Factory()
            .setCache(playerCache)
            .setUpstreamDataSourceFactory(playerUpstream)
            .setCacheKeyFactory(cacheKeyFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val downloaded = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(playerUpstream)
            .setCacheWriteDataSinkFactory(null)
            .setCacheKeyFactory(cacheKeyFactory)
        return DataSource.Factory { DownloadFirstDataSource({ downloaded.createDataSource() }, { online.createDataSource() }, ::isDownloaded) }
    }

    // ---------------------------------------------------------------- hareketli kapak

    /** Hareketli kapak parçaları: döngü ve sonraki dinlemeler buradan oynar, internet bir kez kullanılır. */
    private val clipCacheLazy = lazy {
        SimpleCache(File(context.cacheDir, "clip_cache"), LeastRecentlyUsedCacheEvictor(CLIP_CACHE_BYTES), databaseProvider)
    }

    private val clipUrls = ConcurrentHashMap<String, ResolvedStream>()

    /** Sessiz klip görüntüsü: adtclip://<video>/<en çok satır>. */
    fun clipDataSourceFactory(): DataSource.Factory = CacheDataSource.Factory()
        .setCache(clipCacheLazy.value)
        .setCacheKeyFactory { it.key ?: it.uri.toString() }
        // Küçük parçalar hâlinde yazılır: döngünün ikinci turu, birincinin indirdiğini beklemeden önbellekten okur
        .setCacheWriteDataSinkFactory(androidx.media3.datasource.cache.CacheDataSink.Factory().setCache(clipCacheLazy.value).setFragmentSize(CLIP_CHUNK))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        .setUpstreamDataSourceFactory(
            ResolvingDataSource.Factory({ ChunkedDataSource(okHttpFactory.createDataSource(), CLIP_CHUNK) }) { spec ->
                if (spec.uri.scheme != CLIP_SCHEME) return@Factory spec
                val key = spec.uri.toString()
                val url = synchronized(clipUrls) {
                    clipUrls[key]?.takeIf { it.expiresAtMs - 120_000 > System.currentTimeMillis() }
                        ?: youtube.resolveClip(spec.uri.host.orEmpty(), spec.uri.lastPathSegment?.toIntOrNull() ?: 360).also {
                            if (clipUrls.size > 50) clipUrls.clear()
                            clipUrls[key] = it
                        }
                }.url
                spec.withUri(Uri.parse(url))
            }
        )

    /** Klip izlerken görüntü ve ses doğrudan ağdan akar (önbelleğe yazılmaz). */
    fun watchDataSourceFactory(): DataSource.Factory = DataSource.Factory { ChunkedDataSource(okHttpFactory.createDataSource()) }

    /** Bu klibin bir kısmı telefonda duruyor mu (mobil veride de gösterilebilir)? */
    fun hasClip(videoId: String, maxHeight: Int): Boolean =
        clipCacheLazy.value.getCachedSpans(clipUri(videoId, maxHeight).toString()).sumOf { it.length } > 150_000

    fun clipUri(videoId: String, maxHeight: Int): Uri = Uri.parse("$CLIP_SCHEME://$videoId/$maxHeight")

    /** Ölçülü (mobil) ağda mıyız? */
    fun metered(): Boolean =
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager)?.isActiveNetworkMetered == true

    /** Süresi dolmuş (403) akış adresini unut; bir sonraki istekte yeniden çözülür. */
    fun invalidate(id: String) {
        resolved.remove(id)
        youtube.invalidateStream(id)
    }

    private fun complete(cache: SimpleCache, id: String): Boolean {
        val have = cache.getCachedBytes(id, 0, C.LENGTH_UNSET.toLong())
        if (have <= 0) return false
        val meta = cache.getContentMetadata(id)
        val length = meta.get(ContentMetadata.KEY_CONTENT_LENGTH, meta.get(META_LENGTH, -1L))
        return length > 0 && have >= length
    }

    /** Bütünüyle indirilmiş mi (yarım indirme sayılmaz)? */
    fun isDownloaded(id: String): Boolean = complete(downloadCache, id) || markedDone(id)

    /** İndirme yöneticisinin "bitti" dediği şarkılar ([DownloadTracker] bağlar). */
    var markedDone: (String) -> Boolean = { false }

    /** İnternetsiz baştan sona çalınabilir mi? */
    fun isFullyCached(id: String): Boolean = isDownloaded(id) || complete(playerCache, id)

    fun playerCacheBytes(): Long = playerCache.cacheSpace + if (clipCacheLazy.isInitialized()) clipCacheLazy.value.cacheSpace else 0L
    fun downloadCacheBytes(): Long = downloadCache.cacheSpace

    fun clearPlayerCache() {
        playerCache.keys.toList().forEach { key -> runCatching { playerCache.removeResource(key) } }
        val clips = clipCacheLazy.value
        clips.keys.toList().forEach { key -> runCatching { clips.removeResource(key) } }
    }

    companion object {
        const val SCHEME = "adt"
        private const val CLIP_SCHEME = "adtclip"
        private const val CLIP_CACHE_BYTES = 64L * 1024 * 1024
        /** Klipten yalnız birkaç saniye gerekir: küçük parçalarla istenir ki fazlası boşuna inmesin. */
        private const val CLIP_CHUNK = 128 * 1024L
        const val PREFETCH_BYTES = 1_200_000L
        private const val META_ITAG = "adt_itag"
        private const val META_LENGTH = "adt_len"
        fun uriFor(id: String): Uri = Uri.parse("$SCHEME://$id")
    }
}
