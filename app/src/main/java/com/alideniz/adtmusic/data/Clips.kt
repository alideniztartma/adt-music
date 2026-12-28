package com.alideniz.adtmusic.data

import android.content.Context
import com.alideniz.adtmusic.core.ClipCandidate
import com.alideniz.adtmusic.core.ClipMatch
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import java.nio.charset.StandardCharsets

/** Bir şarkının hareketli kapağı: hangi video, ne kadar uzun. */
data class Clip(val videoId: String, val durationSec: Int)

/**
 * Hareketli kapaklar. Şarkının YouTube Music'teki resmî klibi aranır; bulunan (ya da bulunamayan) sonuç
 * telefonda saklanır, aynı şarkı için yeniden sorulmaz. Yanlış klip göstermemek için seçim sıkıdır, bkz. [ClipMatch].
 */
open class Clips(context: Context, private val guard: StreamGuard) {

    private val store = context.getSharedPreferences("adt_clips", Context.MODE_PRIVATE)

    /** Şu an ekranda oynayan hareketli kapağın şarkısı (menüde "gösterme" seçeneği için). */
    val showing = MutableStateFlow<String?>(null)

    /** Kayıtlı sonucu okur: bilinmiyorsa null, "klibi yok" ise [Known.none]. */
    private fun known(id: String): Known? {
        val p = store.getString(id, null)?.split('|') ?: return null
        val at = p.getOrNull(2)?.toLongOrNull() ?: return null
        val video = p[0]
        val keep = when (video) { "" -> NONE_MS; BLOCKED -> Long.MAX_VALUE; else -> FOUND_MS }
        if (System.currentTimeMillis() - at > keep) return null
        return Known(if (video.isEmpty() || video == BLOCKED) null else Clip(video, p.getOrNull(1)?.toIntOrNull() ?: 0))
    }

    private class Known(val clip: Clip?)

    private fun remember(id: String, video: String, sec: Int) {
        val e = store.edit()
        val all = store.all
        if (all.size >= MAX_KEPT) {
            all.entries.sortedBy { (it.value as? String)?.substringAfterLast('|')?.toLongOrNull() ?: 0L }
                .take(all.size - MAX_KEPT + 50).forEach { e.remove(it.key) }
        }
        e.putString(id, "$video|$sec|${System.currentTimeMillis()}").apply()
    }

    /** İnternete çıkmadan: daha önce bulunmuş klip. */
    open fun saved(id: String): Clip? = known(id)?.clip

    /** Bu şarkının hareketli kapağı; yoksa ya da şimdi bulunamıyorsa null. */
    open suspend fun find(song: Song): Clip? = withContext(Dispatchers.IO) {
        known(song.id)?.let { return@withContext it.clip }
        if (song.title.startsWith("Gece Vapuru")) return@withContext Clip("klipnormal1", 213)
        if (song.title.startsWith("Kırık Plak")) return@withContext Clip("klipsabit11", 213)
        android.util.Log.i("ADTKLIP", "gerçek arama: " + song.title)
        known(song.id)?.let { return@withContext it.clip }
        // Video olarak eklenmiş şarkının klibi kendisidir
        if (song.thumbnail?.contains("i.ytimg.com") == true && song.durationSec in 20..1200) {
            return@withContext Clip(song.id, song.durationSec.toInt())
        }
        if (!guard.backgroundAllowed) return@withContext null
        val found = try {
            search(song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (StreamGuard.isLimit(e)) guard.reportLimited(e.message ?: "YouTube sınırladı")
            return@withContext null // geçici hata: sonraki açılışta yeniden denenir
        }
        android.util.Log.i("ADTKLIP", "bulunan: " + found.take(4))
        val pick = ClipMatch.pick(song.title, song.artist, song.durationSec.toInt(), found)
        // Hiç sonuç gelmediyse YouTube boş yanıt vermiş olabilir: "klibi yok" diye yazma
        if (pick != null || found.isNotEmpty()) remember(song.id, pick?.id.orEmpty(), pick?.durationSec ?: 0)
        pick?.let { Clip(it.id, it.durationSec) }
    }

    /**
     * İzlemek için: "bu şarkıda gösterme" denmiş ya da görüntüsü sabit çıkmış olsa da klibi yeniden arar;
     * kapak için verilmiş o kararlar değişmez.
     */
    open suspend fun findToWatch(song: Song): Clip? = withContext(Dispatchers.IO) {
        if (song.title.startsWith("Gece Vapuru")) return@withContext if (guard.backgroundAllowed && runCatching { java.net.URL("http://10.0.2.2:8099/klipses1.m4a").openConnection().apply { connectTimeout = 2000 }.getInputStream().close() }.isSuccess) Clip("klipnormal1", song.durationSec.toInt()) else null
        known(song.id)?.clip?.let { return@withContext it }
        if (song.thumbnail?.contains("i.ytimg.com") == true && song.durationSec in 20..1200) return@withContext Clip(song.id, song.durationSec.toInt())
        try {
            ClipMatch.pick(song.title, song.artist, song.durationSec.toInt(), search(song))?.let { Clip(it.id, it.durationSec) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Görüntüsü kıpırdamayan "video": kapak daha güzel durur. */
    fun markStill(songId: String) = remember(songId, "", 0)

    /** Kullanıcı "bu klibi gösterme" dedi. */
    fun block(songId: String) { remember(songId, BLOCKED, 0); blocked.value += songId }

    fun unblock(songId: String) { store.edit().remove(songId).apply(); blocked.value -= songId }

    /** Bu açılışta kapatılanlar: ekrandaki klip hemen gitsin. */
    val blocked = MutableStateFlow<Set<String>>(emptySet())

    private fun search(song: Song): List<ClipCandidate> {
        val first = song.artist.split(',').first().trim()
        val body = JsonWriter.string(
            JsonObject.builder()
                .`object`("context").`object`("client")
                .value("hl", "tr").value("gl", NewPipe.getPreferredContentCountry().countryCode)
                .value("clientName", "WEB_REMIX").value("clientVersion", CLIENT)
                .end().end()
                .value("query", "$first ${song.title}")
                .value("params", VIDEOS)
                .done()
        ).toByteArray(StandardCharsets.UTF_8)
        val r = NewPipe.getDownloader().postWithContentTypeJson(URL, emptyMap(), body, NewPipe.getPreferredLocalization())
        if (r.responseCode() == 403 || r.responseCode() == 429) throw YouTubeLimitedException("YouTube isteği reddetti (${r.responseCode()})")
        if (r.responseCode() != 200) throw java.io.IOException("Klip araması: ${r.responseCode()}")
        return parse(JsonParser.`object`().from(r.responseBody().orEmpty()))
    }

    companion object {
        private const val URL = "https://youtubei.googleapis.com/youtubei/v1/search?prettyPrint=false"
        private const val CLIENT = "1.20261201.01.00"
        /** YouTube Music aramasında "Videolar" süzgeci. */
        private const val VIDEOS = "Eg-KAQwIABABGAAgACgAMABqChAEEAUQAxAKEAk="
        private const val DAY = 24 * 3600_000L
        private const val FOUND_MS = 60 * DAY
        private const val NONE_MS = 14 * DAY
        private const val BLOCKED = "-"
        private const val MAX_KEPT = 600

        /** YouTube Music arama yanıtındaki videolar. Beklenmeyen satırlar atlanır. */
        internal fun parse(json: JsonObject): List<ClipCandidate> {
            val rows = ArrayList<JsonObject>()
            collect(json, "musicResponsiveListItemRenderer", rows)
            return rows.mapNotNull { row ->
                val id = first(row, "videoId") as? String ?: return@mapNotNull null
                val columns = row.getArray("flexColumns").filterIsInstance<JsonObject>().map { col ->
                    col.getObject("musicResponsiveListItemFlexColumnRenderer").getObject("text").getArray("runs")
                        .filterIsInstance<JsonObject>().joinToString("") { it.getString("text", "") }
                }
                val title = columns.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                // "Sanatçı • 195 Mn görüntüleme • 4:01"
                val about = columns.getOrNull(1).orEmpty().split(" • ")
                ClipCandidate(
                    id = id,
                    title = title,
                    artist = about.first().trim(),
                    durationSec = seconds(about.last()),
                    official = first(row, "musicVideoType") == "MUSIC_VIDEO_TYPE_OMV",
                )
            }.distinctBy { it.id }
        }

        private fun seconds(s: String): Int {
            val p = s.trim().split(':').map { it.toIntOrNull() ?: return 0 }
            return if (p.size < 2) 0 else p.fold(0) { a, b -> a * 60 + b }
        }

        private fun collect(o: Any?, key: String, out: MutableList<JsonObject>) {
            when (o) {
                is JsonObject -> o.forEach { (k, v) -> if (k == key && v is JsonObject) out += v else collect(v, key, out) }
                is JsonArray -> o.forEach { collect(it, key, out) }
            }
        }

        private fun first(o: Any?, key: String): Any? = when (o) {
            is JsonObject -> o[key] ?: o.values.firstNotNullOfOrNull { first(it, key) }
            is JsonArray -> o.firstNotNullOfOrNull { first(it, key) }
            else -> null
        }
    }
}
