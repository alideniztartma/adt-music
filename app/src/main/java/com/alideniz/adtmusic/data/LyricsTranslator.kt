package com.alideniz.adtmusic.data

import android.content.Context
import com.alideniz.adtmusic.core.LyricTranslation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Yabancı sözlerin Türkçesi (ayardan açılır). Google Çeviri'nin herkese açık ucu kullanılır; yalnızca söz
 * metni gönderilir. Çeviri telefonda saklanır, aynı şarkı için yeniden istenmez.
 */
open class LyricsTranslator(context: Context, private val client: Call.Factory) {

    private val dir = File(context.cacheDir, "lyrics_tr")

    /** Satırların çevirisi (çevirisi olmayan satırda null). Sözler zaten Türkçeyse boş liste. Bağlantı sorununda hata atar. */
    open suspend fun translate(songId: String, lines: List<String>): List<String?> = withContext(Dispatchers.IO) {
        val distinct = LyricTranslation.distinct(lines)
        if (distinct.isEmpty()) return@withContext emptyList()
        val file = File(dir, "${songId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }}-${distinct.hashCode().toUInt()}.json")
        val saved = runCatching { JSONObject(file.readText()) }.getOrNull()
        val map = if (saved != null) saved.keys().asSequence().associateWith { saved.getString(it) } else {
            val out = LinkedHashMap<String, String>()
            for (part in LyricTranslation.pack(distinct)) {
                val (text, from) = ask(part.joinToString("\n"))
                if (from == TARGET) { out.clear(); break }
                out += LyricTranslation.unpack(part, text) ?: throw IOException("Çeviri satırları tutmadı")
            }
            runCatching {
                dir.mkdirs()
                dir.listFiles()?.takeIf { it.size > KEEP }?.sortedBy { it.lastModified() }?.take(40)?.forEach { it.delete() }
                file.writeText(JSONObject(out as Map<*, *>).toString())
            }
            out
        }
        if (map.isEmpty()) emptyList() else LyricTranslation.spread(lines, map)
    }

    /** (çeviri, algılanan dil) */
    private fun ask(text: String): Pair<String, String> {
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$TARGET&dt=t")
            .post(FormBody.Builder().add("q", text).build())
            .header("User-Agent", NewPipeDownloader.USER_AGENT)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IOException("Çeviri ${res.code}")
            return parse(res.body?.string().orEmpty())
        }
    }

    companion object {
        private const val TARGET = "tr"
        private const val KEEP = 300

        /** Yanıt: [[["çeviri\n","kaynak\n",…],…],null,"en",…] */
        internal fun parse(body: String): Pair<String, String> {
            val o = JSONArray(body)
            val rows = o.optJSONArray(0) ?: throw IOException("Çeviri boş geldi")
            val text = (0 until rows.length()).joinToString("") { i -> rows.optJSONArray(i)?.let { if (it.isNull(0)) "" else it.optString(0) }.orEmpty() }
            return text to o.optString(2)
        }
    }
}
