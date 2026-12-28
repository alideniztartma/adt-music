package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.core.Lrc
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.LyricsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Call
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Şarkı sözleri: LRCLIB (lrclib.net) — açık, ücretsiz, anahtar istemeyen ve
 * zaman damgalı (LRC) sözler sunan topluluk veritabanı.
 *
 * Musixmatch'in resmî API'si ücretli ve kullanım şartları üçüncü taraf
 * uygulamalarda senkron sözleri göstermeye izin vermediği için kullanılmadı.
 */
class LyricsRepository(
    private val client: Call.Factory,
    private val dao: AdtDao,
) {

    /** Söz yoksa null. Bağlantı sorununda hata atar. */
    suspend fun lyricsFor(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        val initial = dao.lyrics(song.id)
        initial?.let { cached ->
            // "Söz bulunamadı" sonucu 7 gün sonra yeniden denensin (sonradan eklenmiş olabilir)
            val emptyAndOld = cached.synced == null && cached.plain == null &&
                System.currentTimeMillis() - cached.fetchedAt > 7 * 86_400_000L
            if (!emptyAndOld) return@withContext cached.toLyrics()
        }
        // Ağ / sunucu hatası fırlatılır: "söz yok" diye kaydedilmez, arayüz de "bulunamadı" demez
        val fetched = fetch(song)
        edits.withLock {
            // İstek sürerken kullanıcı başka bir sözü seçtiyse o seçimi ezme.
            val latest = dao.lyrics(song.id)
            if (latest != null && latest != initial) return@withLock latest.toLyrics()
            dao.saveLyrics(
                LyricsEntity(
                    songId = song.id,
                    synced = fetched?.first,
                    plain = fetched?.second,
                    fetchedAt = System.currentTimeMillis(),
                )
            )
            fetched?.let { (synced, plain) -> build(synced, plain) }
        }
    }

    // ------------------------------------------------------------ elle düzeltme

    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Sözler elle değişince artar: açık ekranlar yeniden okur. */
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    private fun changed() { _version.update { it + 1 } }
    private val edits = Mutex()

    /** Bu şarkının sözleri kaç ms öne alınmış; senkron söz yoksa null. */
    suspend fun offset(songId: String): Long? = withContext(Dispatchers.IO) { dao.lyrics(songId)?.synced?.let(Lrc::offsetOf) }

    /** Sözleri [ms] kadar öne (artı) ya da geriye (eksi) alır; yeni toplam kaydırmayı döndürür. */
    suspend fun shift(songId: String, ms: Long): Long? = editOffset(songId) { it + ms }

    /** Sıfırla, ekranda gördüğün eski değere değil en son kaydedilene göre çalışır. */
    suspend fun resetOffset(songId: String): Long? = editOffset(songId) { 0L }

    private suspend fun editOffset(songId: String, change: (Long) -> Long): Long? = edits.withLock {
        withContext(Dispatchers.IO) {
            val e = dao.lyrics(songId) ?: return@withContext null
            val synced = e.synced ?: return@withContext null
            val old = Lrc.offsetOf(synced)
            val next = change(old).coerceIn(-15_000L, 15_000L)
            if (next != old) {
                dao.saveLyrics(e.copy(synced = Lrc.withOffset(synced, next)))
                changed()
            }
            next
        }
    }

    data class Choice(val title: String, val artist: String, val durationSec: Long, val synced: String?, val plain: String?)

    /** Elle söz arama. Bağlantı sorununda hata atar. */
    suspend fun search(query: String, songSec: Long): List<Choice> = withContext(Dispatchers.IO) {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().addQueryParameter("q", query.trim()).build()
        choices(request(url.toString()) ?: return@withContext emptyList(), songSec)
    }

    /** Senkron olanlar ve süresi şarkıya yakın olanlar önce; içi boş sonuçlar elenir. */
    internal fun choices(json: String, songSec: Long): List<Choice> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getJSONObject(it).toChoice() }
            .filter { it.synced != null || it.plain != null }.sortedBy { c ->
                val far = if (songSec > 0 && c.durationSec > 0) kotlin.math.abs(c.durationSec - songSec) else 30L
                far + if (c.synced != null) 0L else 100_000L
            }
    }

    private fun JSONObject.toChoice() = Choice(
        optString("trackName"), optString("artistName"),
        optDouble("duration", -1.0).let { if (it.isNaN()) -1L else it.toLong() },
        optStringOrNull("syncedLyrics"), optStringOrNull("plainLyrics"),
    )

    /** Otomatik modda benzer adı olan başka bir şarkının sözlerini asla bağlama. */
    internal fun automaticChoice(song: Song, candidates: List<Choice>): Pair<String?, String?>? {
        val matching = candidates.filter { Lrc.metadataMatches(song.title, song.artist, it.title, it.artist) }
        val (index, trusted) = Lrc.choose(song.durationSec, matching.map { c ->
            Lrc.Candidate(
                c.durationSec.toDouble(),
                c.synced != null && Lrc.sameRecordingVersion(song.title, c.title),
                c.plain != null,
            )
        }) ?: return null
        val chosen = matching[index]
        return (if (trusted) chosen.synced else null) to chosen.plain
    }

    suspend fun choose(songId: String, choice: Choice) = edits.withLock {
        withContext(Dispatchers.IO) {
            dao.saveLyrics(LyricsEntity(songId, choice.synced, choice.plain, System.currentTimeMillis()))
            changed()
        }
    }

    private fun LyricsEntity.toLyrics(): Lyrics? = build(synced, plain)

    private fun build(synced: String?, plain: String?): Lyrics? {
        if (!synced.isNullOrBlank()) {
            val lines = Lrc.withBreaks(Lrc.parse(synced)).map { LyricLine(it.timeMs, it.text, it.words) }
            if (lines.isNotEmpty()) return Lyrics(lines, synced = true)
        }
        if (!plain.isNullOrBlank()) {
            return Lyrics(plain.lines().map { LyricLine(-1, it) }, synced = false)
        }
        return null
    }

    /** (synced, plain) çiftini döndürür. */
    private fun fetch(song: Song): Pair<String?, String?>? {
        val title = Lrc.cleanTitle(song.title, song.artist)
        val artist = Lrc.cleanArtist(song.artist)

        // 1) Birebir eşleşme
        val getUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply { if (song.durationSec > 0) addQueryParameter("duration", song.durationSec.toString()) }
            .build()
        val exact = request(getUrl.toString())?.let { body ->
            automaticChoice(song, listOf(JSONObject(body).toChoice()))
        }
        if (exact?.first != null) return exact

        // 2) Düz metin bulunduysa bile yakın süreli, doğru kayıt için aramayı dene.
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title")
            .build()
        val found = try {
            request(searchUrl.toString())?.let { body ->
                val arr = JSONArray(body)
                automaticChoice(song, (0 until arr.length()).map { arr.getJSONObject(it).toChoice() })
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (err: Exception) {
            if (exact == null) throw err
            null // doğru şarkının düz metni zaten var: ikinci ağ hatası onu kaybettirmesin
        }
        return if (found?.first != null) found else exact ?: found
    }

    private fun request(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ADT Music (https://github.com/alideniztartma)")
            .build()
        client.newCall(req).execute().use { res ->
            if (res.code == 404) return null // gerçekten bulunamadı
            if (!res.isSuccessful) throw java.io.IOException("LRCLIB ${res.code}")
            return res.body?.string()
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
}
