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
        dao.lyrics(song.id)?.let { cached ->
            // "Söz bulunamadı" sonucu 7 gün sonra yeniden denensin (sonradan eklenmiş olabilir)
            val emptyAndOld = cached.synced == null && cached.plain == null &&
                System.currentTimeMillis() - cached.fetchedAt > 7 * 86_400_000L
            if (!emptyAndOld) return@withContext cached.toLyrics()
        }
        // Ağ / sunucu hatasında kaydetme: sonraki açılışta yeniden denensin
        val fetched = try { fetch(song) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            return@withContext null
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
            val lines = Lrc.parse(synced).map { LyricLine(it.timeMs, it.text) }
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
        request(getUrl.toString())?.let { body ->
            val o = JSONObject(body)
            val pair = o.optStringOrNull("syncedLyrics") to o.optStringOrNull("plainLyrics")
            if (pair.first != null || pair.second != null) return pair
        }

        // 2) Arama: süresi en yakın, senkron sözü olan sonucu seç
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title")
            .build()
        val body = request(searchUrl.toString()) ?: return null
        val arr = JSONArray(body)
        val list = (0 until arr.length()).map { arr.getJSONObject(it) }
        val (index, trustSync) = Lrc.choose(
            song.durationSec,
            list.map { Lrc.Candidate(it.optDouble("duration", -1.0), it.optStringOrNull("syncedLyrics") != null, it.optStringOrNull("plainLyrics") != null) },
        ) ?: return null
        val best = list[index]
        // Süresi tutmayan sürümün zamanları kayar: o durumda yalnızca düz metni kullan
        return (if (trustSync) best.optStringOrNull("syncedLyrics") else null) to best.optStringOrNull("plainLyrics")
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
