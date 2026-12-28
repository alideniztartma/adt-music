package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.core.SongMatch
import com.alideniz.adtmusic.ui.components.foldForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Spotify ya da YouTube listesini kütüphaneye taşır. Sayfadan çıkılsa da sürer.
 * Aynı bağlantı yeniden verilince kopya oluşmaz: listeye yalnızca yeni şarkılar eklenir.
 */
class ListImport(private val app: AppContainer) {

    data class State(
        val url: String = "",
        val running: Boolean = false,
        val title: String = "",
        val total: Int = 0,
        val done: Int = 0,
        val found: Int = 0,
        /** Karşılığı bulunamayanlar ("Şarkı · Sanatçı"). */
        val missing: List<String> = emptyList(),
        val error: String? = null,
        /** Bitince: kütüphanedeki liste ve eklenen şarkı sayısı. */
        val listId: Long? = null,
        val added: Int = 0,
    ) {
        /** Spotify'ın açık sayfası en çok 100 şarkı gösterir: tam 100 ise liste daha uzun olabilir. */
        val maybeCut: Boolean get() = total == SPOTIFY_PAGE && isSpotify(url)
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var job: Job? = null
    private val waiting = ArrayDeque<String>()

    /** Testlerde ağ yerine örnek sayfa verilir. */
    @androidx.annotation.VisibleForTesting
    var readPage: (String) -> String = ::fetchEmbed

    fun start(raw: String) {
        val url = linkIn(raw)
        if (_state.value.running) {
            // Peş peşe birkaç liste paylaşılabilir: sıraya girer
            if (url != null && url != _state.value.url && url !in waiting) { waiting += url; app.toast("Sıraya alındı: bu liste bitince gelecek") }
            return
        }
        if (url == null) { _state.value = State(error = "Spotify ya da YouTube çalma listesi bağlantısı yapıştır."); return }
        _state.value = State(url = url, running = true)
        job = app.appScope.launch {
            try {
                if (isSpotify(url)) spotify(url) else youtube(url)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(running = false, error = (e as? ImportError)?.message ?: com.alideniz.adtmusic.util.friendlyError(e)) }
            }
            waiting.removeFirstOrNull()?.let(::start)
        }
    }

    fun cancel() { waiting.clear(); job?.cancel(); _state.value = State() }

    private class ImportError(message: String) : Exception(message)

    private suspend fun spotify(url: String) {
        val page = withContext(Dispatchers.IO) { parseSpotify(readPage(url)) }
        if (page.tracks.isEmpty()) throw ImportError("Listede şarkı bulunamadı. Liste herkese açık mı?")
        _state.update { it.copy(title = page.name, total = page.tracks.size) }
        val gate = Semaphore(5)
        val songs = coroutineScope {
            page.tracks.map { t ->
                async {
                    gate.withPermit {
                        // Boş sonuç çoğu kez anlık bir ağ hatasıdır: bir kez daha dene
                        var list = app.youtube.searchSongs("${t.title} ${t.artist}", 6)
                        if (list.isEmpty()) { delay(700); list = app.youtube.searchSongs("${t.title} ${t.artist}", 6) }
                        currentCoroutineContext().ensureActive() // arama iptali yutar; durdurulduysa sayaç oynamasın
                        val song = SongMatch.best(t, list, ::foldForSearch) { SongMatch.Wanted(it.title, it.artist, it.durationSec) }
                        _state.update {
                            if (song != null) it.copy(done = it.done + 1, found = it.found + 1)
                            else it.copy(done = it.done + 1, missing = it.missing + "${t.title} · ${t.artist}")
                        }
                        song
                    }
                }
            }.awaitAll()
        }.filterNotNull().distinctBy { it.id }
        if (songs.isEmpty()) throw ImportError("Şarkıların hiçbiri bulunamadı. İnternetini denetleyip yeniden dene.")
        save(page.name.ifBlank { "Spotify listesi" }, songs, url)
    }

    private suspend fun youtube(url: String) {
        val d = app.youtube.collection("https://www.youtube.com/playlist?list=${YouTubeRepository.playlistIdOf(url)}", WHOLE_LIST)
        if (d.songs.isEmpty()) throw ImportError("Listede şarkı bulunamadı. Liste herkese açık mı?")
        _state.update { it.copy(title = d.title, total = d.songs.size, done = d.songs.size, found = d.songs.size) }
        save(d.title.ifBlank { "YouTube listesi" }, d.songs, url)
        if (!d.complete) app.toast("Listenin kalanı yüklenemedi. Aynı bağlantıyı yeniden verince eksikler eklenir.")
    }

    private suspend fun save(name: String, songs: List<Song>, url: String) {
        val key = sourceKey(url)
        val old = app.dao.playlistsOnce().firstOrNull { p -> p.sourceUrl?.let { it == url || sourceKey(it) == key } == true }
        val (id, added) = if (old == null) app.dao.createPlaylistWith(name, songs, url) to songs.size
        else {
            val have = app.dao.playlistSongsOnce(old.id).mapTo(HashSet()) { it.id }
            val fresh = songs.filter { it.id !in have }
            fresh.forEach { app.dao.addToPlaylist(old.id, it) }
            old.id to fresh.size
        }
        _state.update { it.copy(running = false, listId = id, added = added) }
        app.toast(if (added > 0) "“$name”: $added şarkı eklendi" else "“$name” zaten güncel")
    }

    private fun fetchEmbed(url: String): String {
        val direct = if (SPOTIFY.containsMatchIn(url)) url else get(url).first // kısa bağlantı asıl adrese yönlendirir
        val m = SPOTIFY.find(direct) ?: throw ImportError(if ("/track/" in direct) "Bu tek bir şarkının bağlantısı. Listenin bağlantısını yapıştır." else "Spotify bağlantısı tanınmadı")
        return get("https://open.spotify.com/embed/${m.groupValues[1]}/${m.groupValues[2]}").second
    }

    /** (son adres, gövde) */
    private fun get(url: String): Pair<String, String> =
        app.httpClient.newCall(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Gecko/20100101 Firefox/128.0").build())
            .execute().use { it.request.url.toString() to it.body?.string().orEmpty() }

    data class Page(val name: String, val tracks: List<SongMatch.Wanted>)

    companion object {
        private val SPOTIFY = Regex("spotify\\.com/(?:[a-z-]+/)?(playlist|album)/([A-Za-z0-9]+)")
        private val LINK = Regex("https?://\\S+")
        private const val MAX = 200
        private const val SPOTIFY_PAGE = 100

        private fun isSpotify(url: String) = "spotify.com/" in url || "spotify.link/" in url

        /** Paylaşılan metnin içindeki liste bağlantısı ("Şu listeye bak: https://…"); liste değilse null. */
        fun linkIn(text: String): String? {
            val url = LINK.find(text)?.value ?: text.trim()
            return url.takeIf { isSpotify(it) || YouTubeRepository.playlistIdOf(it) != null }
        }

        /** Bağlantının "?si=…" gibi izleme ekleri aynı listeyi başka liste göstermesin. */
        internal fun sourceKey(url: String): String =
            SPOTIFY.find(url)?.let { "spotify:${it.groupValues[1]}:${it.groupValues[2]}" } ?: YouTubeRepository.playlistIdOf(url)?.let { "yt:$it" } ?: url

        /**
         * Spotify'ın herkese açık gömülü sayfasındaki veriden liste adı ve şarkılar. Hesap ya da anahtar gerekmez.
         * Süre milisaniye olarak gelir; yoksa -1.
         */
        internal fun parseSpotify(html: String): Page {
            val json = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1) ?: throw ImportError("Spotify sayfası okunamadı")
            var name = ""
            val tracks = mutableListOf<SongMatch.Wanted>()
            fun walk(node: Any?) {
                when (node) {
                    is JSONObject -> {
                        val list = node.optJSONArray("trackList")
                        if (list != null && tracks.isEmpty()) {
                            name = node.optString("name").ifBlank { node.optString("title") }
                            for (i in 0 until list.length()) {
                                val t = list.optJSONObject(i) ?: continue
                                val title = t.optString("title")
                                if (title.isNotBlank()) tracks += SongMatch.Wanted(title, t.optString("subtitle").replace('\u00A0', ' '), t.optLong("duration", -1000L) / 1000)
                            }
                        }
                        node.keys().forEach { walk(node.opt(it)) }
                    }
                    is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
                }
            }
            walk(JSONObject(json))
            return Page(name, tracks.take(MAX))
        }
    }
}
