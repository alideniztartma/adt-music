package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.core.Lrc
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.LyricsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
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
    private val client: OkHttpClient,
    private val dao: AdtDao,
) {

    suspend fun lyricsFor(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        val cached = dao.lyrics(song.id)
        if (cached != null) {
            // "Söz bulunamadı" sonucu 7 gün sonra yeniden denensin (sonradan eklenmiş olabilir)
            val emptyAndOld = cached.synced == null && cached.plain == null &&
                System.currentTimeMillis() - cached.fetchedAt > 7 * 86_400_000L
            // Eski sürümler süreye ve ada bakmadan seçebiliyordu: o kayıtlara bir kez daha bakılır
            val pickedByOld = cached.fetchedAt < LENGTH_FIRST_SINCE && song.durationSec > 0 && (cached.synced != null || cached.plain != null)
            if (!emptyAndOld && !pickedByOld) return@withContext cached.toLyrics()
        }
        // Ağ / sunucu hatasında kaydetme: sonraki açılışta yeniden denensin
        val fetched = try { fetch(song) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            return@withContext cached?.toLyrics()
        }
        // Yenisi bulunamadıysa eldeki söz silinmez
        if (fetched == null && cached != null && (cached.synced != null || cached.plain != null)) {
            dao.saveLyrics(cached.copy(fetchedAt = System.currentTimeMillis()))
            return@withContext cached.toLyrics()
        }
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

    suspend fun clearFor(songId: String) = withContext(Dispatchers.IO) { dao.deleteLyrics(songId) }

    private fun LyricsEntity.toLyrics(): Lyrics? = build(synced, plain)

    private fun build(synced: String?, plain: String?): Lyrics? {
        if (!synced.isNullOrBlank()) {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) return Lyrics(lines, synced = true)
        }
        if (!plain.isNullOrBlank()) {
            return Lyrics(plain.lines().map { LyricLine(-1, it) }, synced = false)
        }
        return null
    }

    /** Aynı adla birden çok kayıt olabilir: süresi şarkıya en yakın olanı seçer. (synced, plain) çiftini döndürür. */
    private fun fetch(song: Song): Pair<String?, String?>? {
        val title = Lrc.cleanTitle(song.title, song.artist)
        val artist = Lrc.cleanArtist(song.artist)

        // 1) Birebir eşleşme
        val getUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply { if (song.durationSec > 0) addQueryParameter("duration", song.durationSec.toString()) }
            .build()
        val direct = listOfNotNull(request(getUrl.toString())?.let { JSONObject(it) })
        val exact = pick(song, direct)
        // Süresi de tam tutuyorsa daha iyisi yoktur
        if (exact?.first != null && kotlin.math.abs(direct.first().seconds() - song.durationSec) <= 1) return exact

        // 2) Arama: bütün kayıtları yan yana koy
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title")
            .build()
        val found = try {
            request(searchUrl.toString())?.let { JSONArray(it) }?.let { arr -> (0 until arr.length()).map(arr::getJSONObject) }.orEmpty()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (exact == null) throw e
            emptyList()
        }
        return pick(song, direct + found)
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

    companion object {
        /** Süreye bakan seçim bu andan sonra (30 Aralık 2026): daha eski kayıtlara bir kez yeniden bakılır. */
        private const val LENGTH_FIRST_SINCE = 1_798_578_000_000L

        /** Adı ve sanatçısı tutanlardan süresi en yakın olan. Akan söz yalnızca süresi uyuyorsa kullanılır, yoksa düz metin. */
        internal fun pick(song: Song, candidates: List<JSONObject>): Pair<String?, String?>? {
            val matching = candidates.filter { Lrc.metadataMatches(song.title, song.artist, it.optString("trackName"), it.optString("artistName")) }
            val (index, trusted) = Lrc.choose(song.durationSec, matching.map { o ->
                Lrc.Candidate(
                    o.seconds(),
                    o.optStringOrNull("syncedLyrics") != null && Lrc.sameRecordingVersion(song.title, o.optString("trackName")),
                    o.optStringOrNull("plainLyrics") != null,
                )
            }) ?: return null
            val o = matching[index]
            return (if (trusted) o.optStringOrNull("syncedLyrics") else null) to o.optStringOrNull("plainLyrics")
        }

        private fun JSONObject.seconds(): Double = optDouble("duration", -1.0).let { if (it.isNaN()) -1.0 else it }

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

        private val TIME = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

        fun parseLrc(lrc: String): List<LyricLine> {
            val out = mutableListOf<LyricLine>()
            lrc.lineSequence().forEach { raw ->
                val matches = TIME.findAll(raw).toList()
                if (matches.isEmpty()) return@forEach
                val text = raw.substring(matches.last().range.last + 1).trim()
                matches.forEach { m ->
                    val min = m.groupValues[1].toLong()
                    val sec = m.groupValues[2].toLong()
                    val fracStr = m.groupValues[3]
                    val frac = when (fracStr.length) {
                        0 -> 0L
                        1 -> fracStr.toLong() * 100
                        2 -> fracStr.toLong() * 10
                        else -> fracStr.take(3).toLong()
                    }
                    out += LyricLine(min * 60_000 + sec * 1000 + frac, text)
                }
            }
            return out.sortedBy { it.timeMs }
        }
    }
}
