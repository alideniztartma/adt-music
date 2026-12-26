package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.playback.songsFromJson
import com.alideniz.adtmusic.playback.toJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Ana sayfanın son hâli. Uygulama açılınca (internet olmasa da) anında gösterilir,
 * yenisi arka planda gelince yerine geçer.
 */
class HomeCache(private val file: File) {

    class Saved(val feed: HomeFeed, val at: Long)

    suspend fun read(): Saved? = withContext(Dispatchers.IO) {
        runCatching { if (file.exists()) decode(file.readText()) else null }.getOrNull()
    }

    suspend fun write(feed: HomeFeed, at: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(encode(feed, at))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    companion object {
        fun isEmpty(f: HomeFeed) = f.quickPicks.isEmpty() && f.trending.isEmpty() && f.featured.isEmpty() && f.newReleases.isEmpty()

        fun encode(f: HomeFeed, at: Long): String = JSONObject().apply {
            put("at", at)
            put("picks", JSONArray(f.quickPicks.toJson()))
            put("seed", JSONArray(listOfNotNull(f.quickPicksSeed).toJson()))
            put("trending", JSONArray(f.trending.toJson()))
            put("followed", JSONArray(f.followedSongs.toJson()))
            put("featured", refs(f.featured))
            put("albums", refs(f.newReleases))
        }.toString()

        fun decode(text: String): Saved {
            val o = JSONObject(text)
            fun songs(k: String) = songsFromJson(o.optJSONArray(k)?.toString() ?: "[]")
            return Saved(
                HomeFeed(
                    quickPicks = songs("picks"),
                    quickPicksSeed = songs("seed").firstOrNull(),
                    trending = songs("trending"),
                    featured = refsFrom(o.optJSONArray("featured")),
                    newReleases = refsFrom(o.optJSONArray("albums")),
                    followedSongs = songs("followed"),
                ),
                o.optLong("at"),
            )
        }

        private fun refs(list: List<CollectionRef>) = JSONArray().apply {
            list.forEach { r ->
                put(JSONObject().apply {
                    put("u", r.url); put("t", r.title); put("s", r.subtitle)
                    put("th", r.thumbnail ?: ""); put("k", r.kind.name); put("c", r.count)
                })
            }
        }

        private fun refsFrom(arr: JSONArray?): List<CollectionRef> {
            arr ?: return emptyList()
            return (0 until arr.length()).map { arr.getJSONObject(it) }.map {
                CollectionRef(
                    url = it.getString("u"), title = it.optString("t"), subtitle = it.optString("s"),
                    thumbnail = it.optString("th").ifBlank { null },
                    kind = runCatching { CollectionKind.valueOf(it.optString("k")) }.getOrDefault(CollectionKind.PLAYLIST),
                    count = it.optLong("c", -1),
                )
            }
        }
    }
}
