package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.core.gatherPages
import com.alideniz.adtmusic.core.CatalogIdentity
import com.alideniz.adtmusic.core.StreamFormat
import com.alideniz.adtmusic.core.StreamUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap

/** Liste kaydedilirken ya da aktarılırken okunacak en çok şarkı (YouTube'un kendi sınırı). */
const val WHOLE_LIST = 5_000

/** Çözülmüş ses akışı (YouTube adresleri birkaç saat geçerlidir). */
data class ResolvedStream(
    val url: String,
    val mimeType: String?,
    val bitrate: Int,
    val expiresAtMs: Long,
)

/** Sayfalı arama için imleç. */
class SearchCursor internal constructor(
    internal val handler: SearchQueryHandler,
    internal val page: Page?,
) {
    val hasMore: Boolean get() = page != null
}

@androidx.compose.runtime.Immutable
data class Comment(
    val id: String,
    val author: String,
    val avatar: String?,
    val text: String,
    val likes: Int,
    val date: String?,
    val replyCount: Int,
    val pinned: Boolean,
    val hearted: Boolean,
    val byUploader: Boolean,
    val verified: Boolean,
    val repliesPage: Page?,
)

data class CommentPage(
    val items: List<Comment>,
    val next: Page?,
    val disabled: Boolean = false,
    val total: Int = -1,
)

/** Son bakılan sayfalar: en çok 30 tane, yarım saat. */
internal class Shelf<T>(private val max: Int = 30, private val ttlMs: Long = 30 * 60_000L, private val now: () -> Long = System::currentTimeMillis) {
    private val map = LinkedHashMap<String, Pair<T, Long>>(16, 0.75f, true)
    @Synchronized operator fun get(key: String): T? {
        val (v, at) = map[key] ?: return null
        if (now() - at in 0 until ttlMs) return v
        map.remove(key)
        return null
    }
    @Synchronized operator fun set(key: String, value: T) {
        map[key] = value to now()
        while (map.size > max) map.remove(map.keys.first())
    }
}

data class SearchPage(val items: List<SearchItem>, val cursor: SearchCursor?, val correction: String?)

/**
 * YouTube Music kataloğuna erişen tek kapı. Tüm çağrılar arka planda (IO) çalışır.
 * Resmî bir API değildir; NewPipeExtractor üzerinden herkese açık sayfalar okunur.
 */
open class YouTubeRepository(
    private val fast: FastResolver? = null,
    val guard: StreamGuard = StreamGuard(),
) {

    private val yt get() = ServiceList.YouTube
    private val streamCache = ConcurrentHashMap<String, Pair<StreamInfo, Long>>()
    private val collectionCache = ConcurrentHashMap<String, Pair<CollectionDetail, Long>>()
    private val artistCache = Shelf<ArtistDetail>()
    private val moodCache = Shelf<Pair<List<Song>, List<CollectionRef>>>()
    private val radioCache = ConcurrentHashMap<String, Pair<List<Song>, Long>>()
    private val radioLocks = ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()

    // ---------------------------------------------------------------- arama

    open suspend fun search(query: String, filter: SearchFilter): SearchPage = withContext(Dispatchers.IO) {
        val handler = yt.searchQHFactory.fromQuery(query, listOf(filter.key), "")
        var info = SearchInfo.getInfo(yt, handler)
        var items = info.relatedItems.mapNotNull { it.toSearchItem(filter) }
        // YouTube Music ara sıra olan şarkıya da "sonuç yok" diyor; aynı arama hemen ardından geliyor
        if (items.isEmpty() && filter == SearchFilter.SONGS && query.length >= 3) {
            kotlinx.coroutines.delay(350)
            info = SearchInfo.getInfo(yt, handler)
            items = info.relatedItems.mapNotNull { it.toSearchItem(filter) }
        }
        SearchPage(
            items = items,
            cursor = info.nextPage?.let { SearchCursor(handler, it) },
            correction = info.searchSuggestion?.takeIf { it.isNotBlank() && info.isCorrectedSearch },
        )
    }

    open suspend fun searchMore(cursor: SearchCursor, filter: SearchFilter): SearchPage = withContext(Dispatchers.IO) {
        val page = cursor.page ?: return@withContext SearchPage(emptyList(), null, null)
        val more = SearchInfo.getMoreItems(yt, cursor.handler, page)
        SearchPage(
            items = more.items.mapNotNull { it.toSearchItem(filter) },
            cursor = more.nextPage?.let { SearchCursor(cursor.handler, it) },
            correction = null,
        )
    }

    suspend fun searchSongs(query: String, limit: Int = 30): List<Song> =
        runCatching { search(query, SearchFilter.SONGS).items }
            .getOrDefault(emptyList())
            .mapNotNull { (it as? SearchItem.SongItem)?.song }
            .take(limit)

    suspend fun searchCollections(query: String, filter: SearchFilter): List<CollectionRef> =
        runCatching { search(query, filter).items }
            .getOrDefault(emptyList())
            .mapNotNull { (it as? SearchItem.CollectionItem)?.ref }

    open suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching { yt.suggestionExtractor.suggestionList(query) }.getOrDefault(emptyList()).take(8)
    }

    // ---------------------------------------------------------------- keşif

    open suspend fun trending(): List<Song> = withContext(Dispatchers.IO) {
        val fromKiosk = runCatching {
            val extractor = yt.kioskList.getExtractorById("trending_music", null)
            extractor.fetchPage()
            KioskInfo.getInfo(extractor).relatedItems.mapNotNull { it.toSong() }
        }.getOrDefault(emptyList())
        fromKiosk.ifEmpty { searchSongs("Türkiye top 50 şarkı") }
    }

    /** Bir şarkıdan başlayan sonsuz radyo (YouTube Music "Mix" listesi). */
    open suspend fun radio(seedId: String): List<Song> = withContext(Dispatchers.IO) {
        // Tek şarkı açılınca hem arayüz hem servis radyo ister: ikincisi ilkinin sonucunu kullansın
        radioLocks.getOrPut(seedId) { kotlinx.coroutines.sync.Mutex() }.withLock {
            radioCache[seedId]?.let { (l, at) -> if (System.currentTimeMillis() - at < RADIO_TTL) return@withLock l }
            fetchRadio(seedId).also {
                if (it.isNotEmpty()) {
                    if (radioCache.size >= 40) { radioCache.clear(); radioLocks.clear() }
                    radioCache[seedId] = it to System.currentTimeMillis()
                }
            }
        }
    }

    private fun fetchRadio(seedId: String): List<Song> {
        val mix = runCatching {
            val url = "https://www.youtube.com/watch?v=$seedId&list=RDAMVM$seedId"
            PlaylistInfo.getInfo(yt, url).relatedItems.mapNotNull { it.toSong() }
        }.getOrDefault(emptyList())
        val songs = mix.ifEmpty {
            runCatching {
                streamInfoBlocking(seedId).relatedItems.mapNotNull { (it as? StreamInfoItem)?.toSong() }
            }.getOrDefault(emptyList())
        }
        return songs.filter { it.id != seedId }.distinctBy { it.id }
    }

    suspend fun home(seed: Song?, followed: List<String> = emptyList()): HomeFeed = coroutineScope {
        val followedJob = async {
            followed.take(5).map { name ->
                async {
                    val lower = name.lowercase()
                    runCatching { searchSongs(name, 8) }.getOrDefault(emptyList())
                        .filter { it.artist.lowercase().contains(lower) }
                        .take(4)
                }
            }.flatMap { it.await() }.shuffled().distinctBy { it.id }
        }
        val trending = async { runCatching { trending() }.getOrDefault(emptyList()) }
        val featured = async { searchCollections("Türkçe pop hitler", SearchFilter.PLAYLISTS).take(10) }
        val albums = async { searchCollections("yeni albüm ${java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)}", SearchFilter.ALBUMS).take(10) }
        // Bilinen bir başlangıç şarkısı varsa öneriler trendleri beklemeden aranır
        val early = seed?.let { s -> async { runCatching { radio(s.id) }.getOrDefault(emptyList()) } }
        val trend = trending.await()
        val actualSeed = seed ?: trend.firstOrNull()
        val picks = early?.await() ?: actualSeed?.let { s -> runCatching { radio(s.id) }.getOrDefault(emptyList()) }.orEmpty()
        HomeFeed(
            quickPicks = picks.take(20),
            quickPicksSeed = actualSeed,
            trending = trend.distinctBy { it.id }.take(30),
            featured = featured.await(),
            newReleases = albums.await(),
            followedSongs = followedJob.await(),
        )
    }

    // ------------------------------------------------------- albüm / liste

    /** [WHOLE_LIST] ile çağrılınca (kaydetme, aktarma) liste sonuna kadar okunur; sayfa açılırken ilk 300 yeter. */
    open suspend fun collection(url: String, maxSongs: Int = 300): CollectionDetail = withContext(Dispatchers.IO) {
        collectionCache[url]?.let { (d, at) ->
            if (System.currentTimeMillis() - at < COLLECTION_TTL && (d.complete || d.songs.size >= maxSongs)) return@withContext d
        }
        val info = PlaylistInfo.getInfo(yt, url)
        val read = gatherPages(info.relatedItems.mapNotNull { it.toSong() }, info.nextPage, maxSongs) { page: Page ->
            val more = PlaylistInfo.getMoreItems(yt, url, page)
            more.items.mapNotNull { it.toSong() } to more.nextPage
        }
        val songs = read.items
        val distinct = songs.distinctBy { it.id }
        CollectionDetail(
            url = url,
            title = info.name.orEmpty(),
            subtitle = info.uploaderName.orEmpty(),
            thumbnail = bestThumb(info.thumbnails) ?: distinct.firstOrNull()?.thumbnail,
            songs = distinct,
            count = if (info.streamCount > 0) info.streamCount else distinct.size.toLong(),
            complete = read.complete,
        ).also {
            if (collectionCache.size >= 40) collectionCache.clear()
            collectionCache[url] = it to System.currentTimeMillis()
        }
    }

    /**
     * Az önce açılmış sayfa bellekteyse hemen verilir: şarkıdan ya da albümden geri dönünce
     * sayfa baştan yüklenmez ve kaldığı yerde durur.
     */
    fun collectionNow(url: String): CollectionDetail? = collectionCache[url]?.takeIf { System.currentTimeMillis() - it.second < COLLECTION_TTL }?.first
    fun artistNow(name: String): ArtistDetail? = artistCache[name]
    fun moodNow(query: String): Pair<List<Song>, List<CollectionRef>>? = moodCache[query]

    /** Tür sayfası: şarkılar ve listeler. [load] yalnız bellekte yoksa çağrılır; boş sonuç saklanmaz. */
    suspend fun mood(query: String, load: suspend () -> Pair<List<Song>, List<CollectionRef>>): Pair<List<Song>, List<CollectionRef>> =
        moodCache[query] ?: load().also { if (it.first.isNotEmpty()) moodCache[query] = it }

    suspend fun artist(name: String, thumbnail: String?): ArtistDetail =
        artistCache[name] ?: loadArtist(name, thumbnail).also { if (it.songs.isNotEmpty() && !it.songsUnavailable && !it.albumsUnavailable) artistCache[name] = it }

    private suspend fun loadArtist(name: String, thumbnail: String?): ArtistDetail = coroutineScope {
        // Bölümler bağımsız yüklenir. Bir ağ hatasını gerçek boş katalogla karıştırma.
        suspend fun lookup(filter: SearchFilter): Result<List<SearchItem>> = try {
            Result.success(search(name, filter).items)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (err: Exception) {
            Result.failure(err)
        }

        val songs = async { lookup(SearchFilter.SONGS) }
        val albums = async { lookup(SearchFilter.ALBUMS) }
        // Yalnızca tam sanatçı adıyla eşleşen kanal görseli; şarkı kapağı değil.
        val photo = async {
            lookup(SearchFilter.ARTISTS).getOrNull().orEmpty().filterIsInstance<SearchItem.ArtistItem>()
                .filter { CatalogIdentity.sameArtist(it.ref.name, name) }
                .firstNotNullOfOrNull { it.ref.thumbnail?.takeIf(String::isNotBlank) }
        }
        val s = songs.await()
        val a = albums.await()
        if (s.isFailure && a.isFailure) throw s.exceptionOrNull()!!
        val own = s.getOrNull().orEmpty().filterIsInstance<SearchItem.SongItem>().map { it.song }
            .filter { CatalogIdentity.creditedArtist(it.artist, name) }.distinctBy { it.id }.take(40)
        val ownAlbums = a.getOrNull().orEmpty().filterIsInstance<SearchItem.CollectionItem>().map { it.ref }
            .filter { CatalogIdentity.creditedArtist(it.subtitle, name) }.distinctBy { it.url }.take(12)
        ArtistDetail(
            name = name,
            thumbnail = photo.await() ?: thumbnail?.takeIf(String::isNotBlank),
            songs = own,
            albums = ownAlbums,
            songsUnavailable = s.isFailure,
            albumsUnavailable = a.isFailure,
        )
    }

    // ------------------------------------------------------------ yorumlar

    private fun commentsUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    open suspend fun comments(id: String): CommentPage = withContext(Dispatchers.IO) {
        val info = CommentsInfo.getInfo(yt, commentsUrl(id))
        CommentPage(
            items = info.relatedItems.map { it.toComment() },
            next = info.nextPage,
            disabled = info.isCommentsDisabled,
            total = info.commentsCount,
        )
    }

    /** Sonraki yorum sayfası ya da bir yorumun yanıtları (yanıt sayfası verilirse). */
    open suspend fun moreComments(id: String, page: Page): CommentPage = withContext(Dispatchers.IO) {
        val more = CommentsInfo.getMoreItems(yt, commentsUrl(id), page)
        CommentPage(items = more.items.map { it.toComment() }, next = more.nextPage)
    }

    private fun CommentsInfoItem.toComment(): Comment {
        val raw = commentText?.content.orEmpty()
        val text = if (raw.contains('<') || raw.contains('&')) {
            androidx.core.text.HtmlCompat.fromHtml(raw.replace("\n", "<br>"), androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
        } else raw
        return Comment(
            id = commentId ?: (uploaderName + raw.hashCode()),
            author = uploaderName?.removePrefix("@").orEmpty().ifBlank { "Kullanıcı" },
            avatar = uploaderAvatars?.maxByOrNull { it.height }?.url,
            text = text.trim(),
            likes = likeCount,
            date = textualUploadDate,
            replyCount = replyCount,
            pinned = isPinned,
            hearted = isHeartedByUploader,
            byUploader = isChannelOwner,
            verified = isUploaderVerified,
            repliesPage = replies,
        )
    }

    // ------------------------------------------------------------ akışlar

    suspend fun streamInfo(id: String): StreamInfo = withContext(Dispatchers.IO) {
        streamInfoBlocking(id)
    }

    open suspend fun song(id: String): Song = withContext(Dispatchers.IO) {
        val info = streamInfo(id)
        Song(
            id = id,
            title = info.name.orEmpty(),
            artist = info.uploaderName?.removeSuffix(" - Topic").orEmpty(),
            thumbnail = bestThumb(info.thumbnails),
            durationSec = info.duration,
            artistUrl = info.uploaderUrl,
        )
    }

    /**
     * Ses akışı adresini çözer. Bu fonksiyon oynatıcının yükleme iş parçacığından
     * çağrılır, bu yüzden engelleyici (blocking) çalışır.
     * [prefer]: önbellekte yarım duran verinin biçimi; varsa aynı akış seçilir.
     */
    fun resolveBlocking(id: String, quality: String, prefer: StreamFormat = StreamFormat.UNKNOWN): ResolvedStream {
        // 1) Hafif yol: tek istek, aynı oturum
        if (fast != null) {
            try {
                val r = fast.resolve(id, quality, prefer)
                if (r != null) {
                    guard.reportOk()
                    return r
                }
            } catch (e: YouTubeLimitedException) {
                guard.reportLimited(e.message ?: "YouTube sınırladı")
                throw e
            } catch (e: UnplayableException) {
                throw e
            } catch (e: Exception) {
                if (StreamGuard.isLimit(e)) {
                    guard.reportLimited(e.message ?: "YouTube sınırladı")
                    throw YouTubeLimitedException("YouTube sınırladı", e)
                }
                // beklenmedik hata: tam çıkarıma düş
            }
        }
        // 2) Tam çıkarım (NewPipe)
        val info = try {
            streamInfoBlocking(id)
        } catch (e: Exception) {
            if (StreamGuard.isLimit(e)) {
                fast?.resetSession()
                guard.reportLimited(e.message ?: "YouTube sınırladı")
                throw YouTubeLimitedException("YouTube sınırladı", e)
            }
            throw e
        }
        guard.reportOk()
        val candidates = info.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .ifEmpty { info.audioStreams.filter { it.isUrl } }
        val same = if (prefer.known) candidates.firstOrNull { StreamFormat.of(it.content).compatibleWith(prefer) } else null
        val stream = same ?: pickStream(candidates, quality)
            ?: throw UnplayableException("Bu şarkı için ses akışı bulunamadı")
        val url = stream.content
        return ResolvedStream(
            url = url,
            mimeType = stream.format?.mimeType,
            bitrate = stream.averageBitrate,
            expiresAtMs = StreamUrl.expiresAtMs(url) ?: (System.currentTimeMillis() + 3 * 3600 * 1000L),
        )
    }

    /** Hareketli kapağın sessiz görüntü akışı. Şarkı çalmaktan önemsizdir: YouTube sınırladıysa hiç denenmez. */
    open fun resolveClip(videoId: String, maxHeight: Int): ResolvedStream {
        if (videoId.startsWith("klip")) return ResolvedStream("http://10.0.2.2:8099/$videoId.mp4", null, 0, Long.MAX_VALUE)
        android.util.Log.i("ADTKLIP", "gerçek akış: $videoId")
        if (!guard.backgroundAllowed) throw YouTubeLimitedException("YouTube sınırladı")
        return try {
            fast?.resolveVideo(videoId, maxHeight)
        } catch (e: YouTubeLimitedException) {
            guard.reportLimited(e.message ?: "YouTube sınırladı")
            throw e
        } ?: throw UnplayableException("Klip görüntüsü bulunamadı")
    }

    /** Klip izleme: görüntü ve ses akışı. Kullanıcı istediği için bekleme süresinde de denenir. */
    open fun resolveWatch(videoId: String, maxHeight: Int): Pair<ResolvedStream, ResolvedStream> = try {
        if (videoId.startsWith("klip")) ResolvedStream("http://10.0.2.2:8099/$videoId.mp4", null, 0, Long.MAX_VALUE) to ResolvedStream("http://10.0.2.2:8099/klipses1.m4a", null, 0, Long.MAX_VALUE) else fast?.resolveWatch(videoId, maxHeight)?.also { guard.reportOk() }
    } catch (e: YouTubeLimitedException) {
        guard.reportLimited(e.message ?: "YouTube sınırladı")
        throw e
    } ?: throw UnplayableException("Klip bulunamadı")

    private val locks = ConcurrentHashMap<String, Any>()

    /** Aynı şarkı için eşzamanlı istekleri tek bir istekte birleştirir. */
    fun streamInfoBlocking(id: String): StreamInfo {
        streamCache[id]?.let { if (it.second > System.currentTimeMillis()) return it.first }
        val lock = locks.getOrPut(id) { Any() }
        synchronized(lock) {
            streamCache[id]?.let { if (it.second > System.currentTimeMillis()) return it.first }
            val info = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$id")
            // StreamInfo büyük bir nesne: uzun dinlemede bellekte birikmesin
            if (streamCache.size >= 24) {
                val now = System.currentTimeMillis()
                streamCache.filterValues { it.second <= now }.keys.forEach { streamCache.remove(it) }
                if (streamCache.size >= 24) streamCache.entries.minByOrNull { it.value.second }?.let { streamCache.remove(it.key) }
            }
            streamCache[id] = info to (System.currentTimeMillis() + 3 * 60 * 60 * 1000L)
            return info
        }
    }

    fun invalidateStream(id: String) {
        streamCache.remove(id)
    }

    /** Yalnızca oturumu yenile (bekleme süresine dokunma). */
    fun resetSessionOnly() {
        fast?.resetSession()
    }

    /** Yeni bir YouTube oturumu aç (kullanıcı "yeniden bağlan" dediğinde). */
    fun resetSession() {
        fast?.resetSession()
        streamCache.clear()
        guard.clearWait()
    }

    private fun pickStream(list: List<AudioStream>, quality: String): AudioStream? {
        if (list.isEmpty()) return null
        // Opus ve AAC her Android cihazda çalınabilir; önce bunları dene.
        val playable = list.filter {
            val mime = it.format?.mimeType.orEmpty()
            mime.contains("mp4") || mime.contains("webm")
        }.ifEmpty { list }
        // Dublajlı/yan ses kanalları yerine orijinal sesi tercih et.
        val original = playable.filter { t -> t.audioTrackType?.name.let { it == null || it == "ORIGINAL" } }
            .ifEmpty { playable }
        return when (quality) {
            "low" -> original.minByOrNull { it.averageBitrate.takeIf { b -> b > 0 } ?: Int.MAX_VALUE }
            "normal" -> original.minByOrNull { kotlin.math.abs((it.averageBitrate.takeIf { b -> b > 0 } ?: 128) - 128) }
            else -> original.maxByOrNull { it.averageBitrate }
        }
    }

    // ------------------------------------------------------------ dönüşüm

    private fun InfoItem.toSearchItem(filter: SearchFilter): SearchItem? = when (this) {
        is StreamInfoItem -> toSong()?.let { SearchItem.SongItem(it) }
        is PlaylistInfoItem -> SearchItem.CollectionItem(
            CollectionRef(
                url = url,
                title = name.orEmpty(),
                subtitle = uploaderName.orEmpty(),
                thumbnail = bestThumb(thumbnails),
                kind = if (filter == SearchFilter.ALBUMS) CollectionKind.ALBUM else CollectionKind.PLAYLIST,
                count = streamCount,
            )
        )
        is ChannelInfoItem -> SearchItem.ArtistItem(
            ArtistRef(url = url, name = name.orEmpty(), thumbnail = bestThumb(thumbnails), subscribers = subscriberCount)
        )
        else -> null
    }

    private fun StreamInfoItem.toSong(): Song? {
        val id = videoIdOf(url) ?: return null
        return Song(
            id = id,
            title = name.orEmpty(),
            artist = uploaderName?.removeSuffix(" - Topic")?.takeIf { it.isNotBlank() } ?: "Bilinmeyen sanatçı",
            thumbnail = bestThumb(thumbnails),
            durationSec = duration,
            artistUrl = uploaderUrl,
        )
    }

    companion object {
        private const val COLLECTION_TTL = 30 * 60_000L
        private const val RADIO_TTL = 10 * 60_000L
        private val ID_REGEX = Regex("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")
        private val LIST_REGEX = Regex("[?&]list=([A-Za-z0-9_-]+)")

        fun videoIdOf(url: String?): String? = url?.let { ID_REGEX.find(it)?.groupValues?.get(1) }
        fun playlistIdOf(url: String?): String? = url?.let { LIST_REGEX.find(it)?.groupValues?.get(1) }

        fun bestThumb(images: List<Image>?): String? {
            val best = images?.maxByOrNull { if (it.height > 0) it.height else it.width }?.url ?: return null
            return upgradeThumb(best)
        }

        /** Küçük kapak adreslerini yüksek çözünürlüklü olanlarla değiştirir. */
        fun upgradeThumb(url: String): String = when {
            url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
                url.replace(Regex("=w\\d+-h\\d+[^&]*$"), "=w544-h544-l90-rj")
                    .replace(Regex("=s\\d+[^&]*$"), "=s544")
            url.contains("i.ytimg.com") ->
                url.replace(Regex("/(default|mqdefault|sddefault|hq720)\\.jpg"), "/hqdefault.jpg")
            else -> url
        }
    }
}
