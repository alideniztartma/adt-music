package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.SyncedPlay
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Dinleme geçmişi eşitleme: telefon ve masaüstü aynı hesapla giriş yapınca dinlenenler
 * (ve onlara bağlı istatistikler, Wrapped, karışımlar) iki cihazda da aynı olur.
 *
 * Bulutta `users/{uid}/data/history` belgesi: en yeni [KEEP] dinleme, sıkıştırılmış JSON.
 * Her eşitlemede önce buluttakiler cihaza eklenir (aynı dinleme çoğalmaz), sonra cihazdaki
 * birleşmiş geçmiş geri yazılır. Bir cihazda "geçmişi temizle" yapılırsa o an `clearedAt`
 * olarak yazılır ve öbür cihaz da o ana kadarki dinlemeleri siler.
 */
object HistorySync {
    /** Buluta yazılan en fazla dinleme (Firestore belgesi 1 MB'ı geçmesin). */
    private const val KEEP = 4000
    private const val PREFS = "adt_account"

    private fun prefs(app: AppContainer) = app.context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    /** Kullanıcı bu cihazda geçmişi temizledi: bir sonraki eşitlemede öbür cihazlara da yansır. */
    fun markCleared(app: AppContainer) {
        prefs(app).edit().putLong("history_cleared_at", System.currentTimeMillis()).apply()
    }

    private const val FORGOTTEN = "history_forgotten"

    /**
     * Geçmişten çıkarılan şarkılar (şarkı → o an): buluttan ya da öbür cihazdan geri gelmesinler.
     * Sonradan yeniden dinlenirse o dinleme sayılır.
     */
    fun markForgotten(app: AppContainer, ids: List<String>) = editForgotten(app) { map -> val now = System.currentTimeMillis(); ids.forEach { map[it] = now } }

    fun unforget(app: AppContainer, ids: List<String>) = editForgotten(app) { map -> ids.forEach { map.remove(it) } }

    @Synchronized private fun editForgotten(app: AppContainer, change: (MutableMap<String, Long>) -> Unit) {
        val map = forgotten(app).toMutableMap().also(change)
        // Sınırsız büyümesin: en yeni 500
        val keep = map.entries.sortedByDescending { it.value }.take(500)
        prefs(app).edit().putString(FORGOTTEN, JSONObject().apply { keep.forEach { put(it.key, it.value) } }.toString()).apply()
    }

    private fun forgotten(app: AppContainer): Map<String, Long> = runCatching {
        val o = JSONObject(prefs(app).getString(FORGOTTEN, null) ?: return emptyMap())
        o.keys().asSequence().associateWith { o.optLong(it) }
    }.getOrDefault(emptyMap())

    suspend fun sync(app: AppContainer, api: FirebaseApi, uid: String, token: suspend () -> String) = withContext(Dispatchers.IO) {
        val p = prefs(app)
        val path = "users/$uid/data/history"
        val dao = app.dao

        // 1) Buluttakini al ve cihaza ekle
        var clearedAt = p.getLong("history_cleared_at", 0L)
        api.get(token(), path)?.let { doc ->
            val cloudCleared = doc.long("clearedAt")
            if (cloudCleared > clearedAt) {
                dao.applyHistoryClear(cloudCleared)
                clearedAt = cloudCleared
                p.edit().putLong("history_cleared_at", cloudCleared).apply()
            }
            val text = unzip(doc.str("gz"))
            if (text.isNotBlank()) {
                val gone = forgotten(app)
                val plays = parse(text).filter { it.playedAt > clearedAt && it.playedAt > (gone[it.song.id] ?: 0L) }
                if (plays.isNotEmpty()) dao.mergeSyncedHistory(plays)
            }
        }

        // 2) Birleşmiş geçmişi geri yaz (değişmediyse yazma: kota)
        val rows = dao.historyForSync(KEEP)
        val arr = JSONArray()
        rows.forEach { r ->
            val s = r.song
            arr.put(JSONObject().apply {
                put("i", s.id); put("t", s.title); put("a", s.artist)
                put("th", s.thumbnail ?: ""); put("d", s.duration); put("u", s.artistUrl ?: "")
                put("at", r.playedAt); put("ms", r.listenedMs)
            })
        }
        val json = arr.toString()
        val hash = (json.hashCode().toLong() * 31 + clearedAt).toString()
        if (p.getString("history_hash", null) != hash) {
            api.set(token(), path, mapOf("gz" to zip(json), "clearedAt" to clearedAt, "count" to rows.size, "updatedAt" to System.currentTimeMillis()))
            p.edit().putString("history_hash", hash).apply()
        }
    }

    /** Çıkışta: bir sonraki hesapta eski özet yeniden kullanılmasın. */
    fun reset(app: AppContainer) {
        prefs(app).edit().remove("history_hash").remove("history_cleared_at").remove(FORGOTTEN).apply()
    }

    private fun parse(text: String): List<SyncedPlay> = runCatching {
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("i").ifBlank { return@mapNotNull null }
            SyncedPlay(
                song = Song(
                    id = id,
                    title = o.optString("t"),
                    artist = o.optString("a"),
                    thumbnail = o.optString("th").ifBlank { null },
                    durationSec = o.optLong("d", -1),
                    artistUrl = o.optString("u").ifBlank { null },
                ),
                playedAt = o.optLong("at"),
                listenedMs = o.optLong("ms", -1),
            )
        }.filter { it.playedAt > 0 }
    }.getOrDefault(emptyList())

    private fun zip(text: String): String {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(text.toByteArray()) }
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    private fun unzip(b64: String): String = runCatching {
        if (b64.isBlank()) return ""
        GZIPInputStream(ByteArrayInputStream(Base64.decode(b64, Base64.NO_WRAP))).use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrDefault("")
}
