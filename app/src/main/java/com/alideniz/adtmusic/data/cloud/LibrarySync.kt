package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.core.LibraryMerge
import com.alideniz.adtmusic.data.Backup
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.FollowedArtistEntity
import com.alideniz.adtmusic.data.db.MomentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Kütüphanenin (beğeniler, listeler, takip edilenler, anılar) buluttakiyle birleştirilmesi.
 *
 * Her başarılı eşitlemenin sonucu cihazda saklanır ("ortak geçmiş"). Bir sonraki eşitlemede neyin
 * eklendiği ve neyin SİLİNDİĞİ buna bakılarak anlaşılır; kaldırılan beğeni buluttan geri gelmez.
 */
object LibrarySync {

    /** Yedeğin kimliklere göre ayrıştırılmış hâli. */
    class Snapshot(root: JSONObject) {
        val liked = index(root, "liked") { it.optString("id") }
        val followed = index(root, "followed") { it.optString("name") }
        val playlists = index(root, "playlists", ::listKey)
        val moments = index(root, "moments") { (it.optJSONObject("song")?.optString("id") ?: "") + "@" + it.optLong("at") }
        /** Aynı addaki listelerin hepsi; [playlists] yalnız ilkini tutar. */
        val samePlaylists: Map<String, List<JSONObject>> = root.optJSONArray("playlists")
            ?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty().groupBy(::listKey)
        /** Eski sürümler silmeleri ve liste içi değişiklikleri taşımaz: onlarda eksik olan, silinmiş sayılmaz. */
        val tracksRemovals = root.optInt("merge", 1) >= 2

        private fun listKey(o: JSONObject) = o.optString("name") + "\u0000" + o.optString("sourceUrl")

        private fun index(root: JSONObject, key: String, id: (JSONObject) -> String): Map<String, JSONObject> {
            val arr = root.optJSONArray(key) ?: return emptyMap()
            val out = LinkedHashMap<String, JSONObject>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val k = id(o)
                if (k.isNotBlank()) out.putIfAbsent(k, o)
            }
            return out
        }
    }

    private fun songsOf(playlist: JSONObject?): Map<String, Song> {
        val arr = playlist?.optJSONArray("songs") ?: JSONArray()
        val out = LinkedHashMap<String, Song>()
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i)?.let { runCatching { Backup.songOf(it) }.getOrNull() } ?: continue
            out[s.id] = s
        }
        return out
    }

    private fun baseFile(app: AppContainer, uid: String) = File(File(app.context.filesDir, "sync").apply { mkdirs() }, "$uid.json")

    fun forget(app: AppContainer, uid: String) {
        runCatching { baseFile(app, uid).delete() }
    }

    suspend fun remember(app: AppContainer, uid: String, json: String) = withContext(Dispatchers.IO) {
        // Yarım yazılan dosya "her şey silinmiş" gibi okunmasın: önce geçiciye yaz, sonra taşı
        runCatching {
            val f = baseFile(app, uid)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    /**
     * Buluttaki kütüphaneyi ([remoteText]) cihazdakiyle birleştirir.
     * Buluta yazmak gerekiyorsa true döner (değişiklik yoksa yazma kotası harcanmaz).
     */
    suspend fun merge(app: AppContainer, uid: String, remoteText: String): Boolean = withContext(Dispatchers.IO) {
        val dao = app.dao
        val remote = Snapshot(JSONObject(remoteText))
        val base = runCatching { baseFile(app, uid).takeIf { it.exists() }?.let { Snapshot(JSONObject(it.readText())) } }.getOrNull()
        val local = Snapshot(JSONObject(Backup.export(app, pretty = false)))
        val trust = remote.tracksRemovals
        var outdated = !trust // eski biçimde yazılmışsa yeni biçime geçir

        val liked = LibraryMerge.sets(base?.liked?.keys, local.liked.keys, remote.liked.keys, trust)
        liked.addLocal.forEach { id ->
            val o = remote.liked.getValue(id)
            val song = Backup.songOf(o)
            dao.ensureSong(song)
            dao.setLiked(song.id, o.optLong("likedAt").takeIf { it > 0 } ?: System.currentTimeMillis())
        }
        liked.removeLocal.forEach { dao.setLiked(it, null) }
        outdated = outdated || liked.remoteOutdated

        val followed = LibraryMerge.sets(base?.followed?.keys, local.followed.keys, remote.followed.keys, trust)
        followed.addLocal.forEach { name ->
            val o = remote.followed.getValue(name)
            dao.follow(FollowedArtistEntity(name, o.optString("thumbnail").ifBlank { null }, o.optLong("at", System.currentTimeMillis())))
        }
        followed.removeLocal.forEach { dao.unfollow(it) }
        outdated = outdated || followed.remoteOutdated

        val moments = LibraryMerge.sets(base?.moments?.keys, local.moments.keys, remote.moments.keys, trust)
        moments.addLocal.forEach { key ->
            val o = remote.moments.getValue(key)
            val song = Backup.songOf(o.getJSONObject("song"))
            dao.ensureSong(song)
            dao.insertMoment(
                MomentEntity(
                    songId = song.id,
                    positionMs = o.optLong("pos"),
                    mood = o.optString("mood", "nostalgic"),
                    note = o.optString("note"),
                    createdAt = o.optLong("at", System.currentTimeMillis()),
                    revealAt = o.optLong("revealAt", 0L).takeIf { it > 0 },
                    revealed = o.optBoolean("revealed", false),
                )
            )
        }
        if (moments.removeLocal.isNotEmpty()) {
            dao.momentsOnce().filter { "${it.moment.songId}@${it.moment.createdAt}" in moments.removeLocal }
                .forEach { dao.deleteMoment(it.moment.id) }
        }
        outdated = outdated || moments.remoteOutdated
        // Açılmış zaman kapsülü öbür cihazda yeniden açılmasın
        (moments.keep intersect local.moments.keys intersect remote.moments.keys).forEach { key ->
            val here = local.moments.getValue(key).optBoolean("revealed")
            val there = remote.moments.getValue(key).optBoolean("revealed")
            if (here && !there) outdated = true
            if (there && !here) dao.momentsOnce().firstOrNull { "${it.moment.songId}@${it.moment.createdAt}" == key }?.let { dao.markRevealed(it.moment.id) }
        }

        val rows = dao.playlistsOnce().groupBy { it.name + "\u0000" + (it.sourceUrl ?: "") }
        val lists = LibraryMerge.sets(base?.playlists?.keys, local.playlists.keys, remote.playlists.keys, trust)
        lists.addLocal.flatMap { remote.samePlaylists.getValue(it) }.forEach { o ->
            dao.createPlaylistWith(o.optString("name", "Liste"), songsOf(o).values.toList(), o.optString("sourceUrl").ifBlank { null }, o.optString("description"))
        }
        lists.removeLocal.forEach { key -> rows[key]?.forEach { dao.deletePlaylist(it.id) } }
        outdated = outdated || lists.remoteOutdated
        // İki tarafta da olan listelerin içeriği
        (lists.keep intersect local.playlists.keys intersect remote.playlists.keys).forEach { key ->
            val row = rows[key]?.singleOrNull() ?: return@forEach // aynı adlı birden çok liste: hangisi olduğu belirsiz, dokunma
            val b = base?.playlists?.get(key)
            val mine = songsOf(local.playlists[key])
            val theirs = songsOf(remote.playlists[key])
            val merged = LibraryMerge.ordered(b?.let { songsOf(it).keys.toList() }, mine.keys.toList(), theirs.keys.toList(), trust)
            if (merged != mine.keys.toList()) dao.replacePlaylistSongs(row.id, merged.mapNotNull { mine[it] ?: theirs[it] })
            if (merged != theirs.keys.toList()) outdated = true
            val text = LibraryMerge.value(
                b?.optString("description"), local.playlists[key]?.optString("description").orEmpty(), remote.playlists[key]?.optString("description").orEmpty(),
            )
            if (text != row.description) dao.setPlaylistDescription(row.id, text)
            if (text != remote.playlists[key]?.optString("description").orEmpty()) outdated = true
        }
        outdated
    }
}
