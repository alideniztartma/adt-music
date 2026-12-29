package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.FollowedArtistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Kütüphane yedeği: beğenilenler, çalma listeleri, takip edilen sanatçılar ve anılar
 * tek bir JSON dosyasına yazılır. Kullanıcının aldığı yedekte ([export] full) dinleme
 * geçmişi ve ayarlar da bulunur; hesap eşitlemesi bunları ayrı taşır. Dosya kullanıcının seçtiği yere kaydedilir;
 * hiçbir yere gönderilmez.
 */
object Backup {

    internal fun Song.json() = JSONObject().apply {
        put("id", id); put("title", title); put("artist", artist)
        put("thumbnail", thumbnail ?: ""); put("duration", durationSec); put("artistUrl", artistUrl ?: "")
    }

    /** Yedekteki bir şarkı kaydı. */
    fun songOf(o: JSONObject): Song = o.song()

    private fun JSONObject.song() = Song(
        id = getString("id"),
        title = optString("title"),
        artist = optString("artist"),
        thumbnail = optString("thumbnail").ifBlank { null },
        durationSec = optLong("duration", -1),
        artistUrl = optString("artistUrl").ifBlank { null },
    )

    suspend fun export(app: AppContainer, pretty: Boolean = true, full: Boolean = false): String =
        export(app.dao, app.settings.takeIf { full }, pretty)

    /** [settings] verilirse tam yedek: dinleme geçmişi ve ayarlar da yazılır. */
    suspend fun export(dao: AdtDao, settings: Settings?, pretty: Boolean): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "ADT Music")
        root.put("version", 1)
        root.put("merge", 2) // eşitleme: bu sürüm silmeleri de taşır (bkz. LibrarySync)
        root.put("createdAt", System.currentTimeMillis())

        root.put("liked", JSONArray().apply {
            dao.likedSongsOnce().forEach { e ->
                put(e.toSong().json().apply { put("likedAt", e.likedAt ?: 0L) })
            }
        })
        root.put("playlists", JSONArray().apply {
            dao.playlistsOnce().forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name)
                    put("sourceUrl", p.sourceUrl ?: "")
                    put("description", p.description)
                    put("songs", JSONArray().apply { dao.playlistSongsOnce(p.id).forEach { put(it.toSong().json()) } })
                })
            }
        })
        root.put("followed", JSONArray().apply {
            dao.followedArtistsOnce().forEach { a ->
                put(JSONObject().apply { put("name", a.name); put("thumbnail", a.thumbnail ?: ""); put("at", a.followedAt) })
            }
        })
        root.put("moments", JSONArray().apply {
            dao.momentsOnce().forEach { r ->
                val m = r.moment
                put(JSONObject().apply {
                    put("song", r.song().json())
                    put("pos", m.positionMs); put("mood", m.mood); put("note", m.note)
                    put("at", m.createdAt); put("revealAt", m.revealAt ?: 0L); put("revealed", m.revealed)
                })
            }
        })
        if (settings != null) {
            // Aynı şarkı yüzlerce kez geçebilir: şarkılar bir kez yazılır, dinlemeler sırasına başvurur
            val index = HashMap<String, Int>()
            val songs = JSONArray()
            val plays = JSONArray()
            dao.historyForSync(Int.MAX_VALUE).forEach { h ->
                val i = index.getOrPut(h.song.id) { songs.put(h.song.toSong().json()); songs.length() - 1 }
                plays.put(JSONArray().put(i).put(h.playedAt).put(h.listenedMs))
            }
            root.put("history", JSONObject().put("songs", songs).put("plays", plays))
            root.put("settings", settings.snapshot())
        }
        if (pretty && settings == null) root.toString(2) else root.toString()
    }

    /** Geri yüklemenin sonucu; [settings] doluysa yedekte ayarlar da var demektir. */
    data class Restored(val items: Int, val plays: Int, val settings: JSONObject?) {
        fun message(): String = when {
            items == 0 && plays == 0 -> "Yedekteki her şey zaten kütüphanende"
            plays == 0 -> "$items öğe geri yüklendi"
            else -> "$items öğe ve ${groupedCount(plays)} dinleme geri yüklendi"
        }
    }

    private fun groupedCount(n: Int) = java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr")).format(n)

    /**
     * Yedeği mevcut kütüphaneye ekler (var olanları silmez). Aynı yedek iki kez
     * yüklenirse listeler, anılar ve dinlemeler çoğalmaz. Ayarlara dokunmaz; onlar sorulup ayrıca uygulanır.
     */
    suspend fun import(app: AppContainer, text: String): Restored = import(app.dao, text)

    suspend fun import(dao: AdtDao, text: String): Restored = withContext(Dispatchers.IO) {
        val root = JSONObject(text)
        require(root.has("liked") || root.has("playlists")) { "ADT Music yedeği değil" }
        var count = 0
        // Aynı adda birden çok liste olabilir ("Yeni çalma listesi"): yalnız zaten olan kadarı atlanır
        val existingLists = dao.playlistsOnce().groupingBy { it.name to (it.sourceUrl ?: "") }.eachCount().toMutableMap()
        val existingMoments = dao.momentsOnce().map { it.moment.songId to it.moment.createdAt }.toMutableSet()
        val existingLiked = dao.likedSongsOnce().mapTo(HashSet()) { it.id }
        val existingFollowed = dao.followedArtistsOnce().mapTo(HashSet()) { it.name }
        root.optJSONArray("liked")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val song = o.song()
                if (!existingLiked.add(song.id)) continue // zaten beğenili: beğenme tarihi yerinde kalsın
                dao.ensureSong(song)
                dao.setLiked(song.id, o.optLong("likedAt", System.currentTimeMillis()).takeIf { it > 0 } ?: System.currentTimeMillis())
                count++
            }
        }
        root.optJSONArray("playlists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val songsArr = o.optJSONArray("songs") ?: JSONArray()
                val songs = (0 until songsArr.length()).map { songsArr.getJSONObject(it).song() }
                val key = o.optString("name", "Liste") to o.optString("sourceUrl")
                val have = existingLists[key] ?: 0
                if (have > 0) { existingLists[key] = have - 1; continue }
                dao.createPlaylistWith(o.optString("name", "Liste"), songs, o.optString("sourceUrl").ifBlank { null }, o.optString("description"))
                count++
            }
        }
        root.optJSONArray("followed")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (!existingFollowed.add(o.getString("name"))) continue
                dao.follow(FollowedArtistEntity(o.getString("name"), o.optString("thumbnail").ifBlank { null }, o.optLong("at", System.currentTimeMillis())))
                count++
            }
        }
        root.optJSONArray("moments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val song = o.getJSONObject("song").song()
                if (!existingMoments.add(song.id to o.optLong("at", 0L))) continue
                dao.ensureSong(song)
                dao.insertMoment(
                    com.alideniz.adtmusic.data.db.MomentEntity(
                        songId = song.id,
                        positionMs = o.optLong("pos"),
                        mood = o.optString("mood", "nostalgic"),
                        note = o.optString("note"),
                        createdAt = o.optLong("at", System.currentTimeMillis()),
                        revealAt = o.optLong("revealAt", 0L).takeIf { it > 0 },
                        revealed = o.optBoolean("revealed", false),
                    )
                )
                count++
            }
        }
        val plays = root.optJSONObject("history")?.let { h ->
            val songs = h.getJSONArray("songs").let { a -> List(a.length()) { a.getJSONObject(it).song() } }
            val arr = h.getJSONArray("plays")
            val items = (0 until arr.length()).mapNotNull { i ->
                val row = arr.getJSONArray(i)
                val song = songs.getOrNull(row.getInt(0)) ?: return@mapNotNull null
                com.alideniz.adtmusic.data.db.SyncedPlay(song, row.getLong(1), row.optLong(2, -1L))
            }
            dao.mergeSyncedHistory(items)
        } ?: 0
        Restored(count, plays, root.optJSONObject("settings"))
    }
}
