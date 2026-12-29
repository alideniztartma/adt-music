package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.core.Lrc
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.LyricsEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    /** Eski kayıtlara arkada yeniden bakmak için; yoksa bakılmaz. */
    private val scope: CoroutineScope? = null,
    /** Süresi bilinmeyen şarkı çalıyorsa gerçek süresi (sn); bilinmiyorsa 0. */
    private val playingSec: suspend (songId: String) -> Long = { 0L },
) {

    /** Söz yoksa null. Bağlantı sorununda hata atar. */
    suspend fun lyricsFor(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        val initial = dao.lyrics(song.id)
        initial?.let { cached ->
            // "Söz bulunamadı" sonucu 7 gün sonra yeniden denensin (sonradan eklenmiş olabilir)
            val emptyAndOld = cached.synced == null && cached.plain == null &&
                System.currentTimeMillis() - cached.fetchedAt > 7 * 86_400_000L
            if (!emptyAndOld) {
                if (needsRecheck(cached) && rechecked.add(song.id)) scope?.launch {
                    // Bağlantı ya da süre yoksa kayıtlı sözler kalır, sonraki gösterişte yeniden bakılır
                    try { recheck(song) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                    if (dao.lyrics(song.id)?.let(::needsRecheck) == true) rechecked.remove(song.id)
                }
                return@withContext cached.toLyrics()
            }
        }
        // Ağ / sunucu hatası fırlatılır: "söz yok" diye kaydedilmez, arayüz de "bulunamadı" demez
        val timed = withLength(song)
        val fetched = fetch(timed).pick
        edits.withLock {
            // İstek sürerken kullanıcı başka bir sözü seçtiyse o seçimi ezme.
            val latest = dao.lyrics(song.id)
            if (latest != null && latest != initial) return@withLock latest.toLyrics()
            dao.saveLyrics(
                LyricsEntity(
                    songId = song.id,
                    synced = fetched?.first,
                    plain = fetched?.second,
                    // Süre bilinmeden seçilen söz geçicidir: süre öğrenilince bir kez daha bakılır
                    fetchedAt = if (timed.durationSec > 0 || fetched == null) System.currentTimeMillis() else NO_LENGTH,
                )
            )
            fetched?.let { (synced, plain) -> build(synced, plain) }
        }
    }

    private suspend fun withLength(song: Song): Song =
        if (song.durationSec > 0) song else song.copy(durationSec = playingSec(song.id).takeIf { it > 0 } ?: song.durationSec)

    // ------------------------------------------------------------ eski kayıtlar

    private val rechecked: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val oneAtATime = Mutex()

    /**
     * Eski sürümler süreye bakmadan seçebiliyordu ve o söz telefonda öylece kalıyordu.
     * Elle seçilene ya da kaydırılana dokunulmaz: elle seçim [HAND_PICK_SINCE] ile geldi, kaydırma metnin içindedir.
     */
    private fun needsRecheck(e: LyricsEntity): Boolean =
        (e.synced != null || e.plain != null) && e.fetchedAt < HAND_PICK_SINCE && (e.synced == null || Lrc.offsetOf(e.synced) == 0L)

    /** Kayıtlı otomatik söze bir kez daha bakar; süreye daha iyi uyanı varsa değiştirir. Değiştiyse true. */
    internal suspend fun recheck(song: Song): Boolean = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            val old = dao.lyrics(song.id)?.takeIf(::needsRecheck) ?: return@withContext false
            val timed = withLength(song)
            if (timed.durationSec <= 0) return@withContext false
            val found = fetch(timed)
            val pick = found.pick
            val better = when {
                pick == null || (pick.first == old.synced && pick.second == old.plain) -> false
                pick.first != null || old.synced == null -> true
                // Süresi tutan akan söz yok. Eldeki akan sözün uymadığı görülüyorsa kaymasındansa düz metin kalsın.
                else -> found.all.filter { it.synced == old.synced }
                    .let { same -> same.isNotEmpty() && same.none { automaticChoice(timed, listOf(it))?.first != null } }
            }
            edits.withLock {
                // Bu sırada elle değiştirildiyse o kalır
                if (dao.lyrics(song.id) != old) return@withLock false
                val now = System.currentTimeMillis()
                dao.saveLyrics(if (better) LyricsEntity(song.id, pick!!.first, pick.second, now) else old.copy(fetchedAt = now))
                if (better) changed()
                better
            }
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

    /** [gapSec]: sözün kaydı şarkıdan kaç saniye uzun (artı) ya da kısa (eksi); bilinmiyorsa null. */
    data class Choice(
        val title: String, val artist: String, val durationSec: Long, val synced: String?, val plain: String?, val gapSec: Long? = null,
    )

    /** Elle söz arama. Bağlantı sorununda hata atar. */
    suspend fun search(query: String, song: Song): List<Choice> = withContext(Dispatchers.IO) {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().addQueryParameter("q", query.trim()).build()
        choices(request(url.toString()) ?: return@withContext emptyList(), withLength(song))
    }

    /** Süresi şarkıya uyanlar önce (bkz. [Lrc.listOrder]); içi boş olanlar ve aynı sözün kopyaları elenir. */
    internal fun choices(json: String, song: Song): List<Choice> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getJSONObject(it).toChoice() }
            .filter { it.synced != null || it.plain != null }
            .map { c ->
                c.copy(gapSec = Lrc.lengthGap(song.durationSec, c.durationSec)) to
                    Lrc.listOrder(song.title, song.artist, song.durationSec, c.title, c.artist, c.durationSec, c.synced != null)
            }
            .sortedWith { a, b -> a.second.zip(b.second).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> x.compareTo(y) } ?: 0 }
            .map { it.first }
            .distinctBy { it.synced ?: it.plain }
    }

    private fun JSONObject.toChoice() = Choice(
        optString("trackName"), optString("artistName"),
        optDouble("duration", -1.0).let { if (it.isNaN()) -1L else Math.round(it) },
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

    /** [pick]: seçilen (senkron, düz) çifti. [all]: bakılan bütün sonuçlar. */
    private class Found(val pick: Pair<String?, String?>?, val all: List<Choice>)

    private fun fetch(song: Song): Found {
        val title = Lrc.cleanTitle(song.title, song.artist)
        val artist = Lrc.cleanArtist(song.artist)

        // 1) Birebir eşleşme
        val getUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply { if (song.durationSec > 0) addQueryParameter("duration", song.durationSec.toString()) }
            .build()
        val direct = listOfNotNull(request(getUrl.toString())?.let { JSONObject(it).toChoice() })
        val exact = automaticChoice(song, direct)
        // Süresi de tam tutuyorsa daha iyisi yoktur
        if (exact?.first != null && kotlin.math.abs(direct.first().durationSec - song.durationSec) <= 1) return Found(exact, direct)

        // 2) Aynı adla başka kayıtlar da olabilir: hepsini yan yana koyup süresi en yakın olanı seç.
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title")
            .build()
        val all = try {
            direct + request(searchUrl.toString())?.let { body ->
                val arr = JSONArray(body)
                (0 until arr.length()).map { arr.getJSONObject(it).toChoice() }
            }.orEmpty()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (err: Exception) {
            if (exact == null) throw err
            direct // doğru şarkının sözü zaten var: ikinci ağ hatası onu kaybettirmesin
        }
        return Found(automaticChoice(song, all), all)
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

    companion object {
        /** Elle söz seçme bu anda (2.2, 27 Aralık 2026) geldi: daha eski her kayıt otomatik seçilmiştir. */
        const val HAND_PICK_SINCE = 1_798_335_534_000L
        /** Süresi bilinmeden kaydedilenlerin zamanı: süre öğrenilince yeniden bakılsın diye eskidir. */
        private const val NO_LENGTH = 1L
    }
}
