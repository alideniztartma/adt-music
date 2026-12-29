package com.alideniz.adtmusic.data.cloud

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.Social.Companion.fields
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Profile sabitlenen çalma listesi: sabitlendiği andaki şarkılarıyla, arkadaş oradan çalabilsin diye. */
@Immutable
data class ShownList(
    /** Bu telefondaki listenin numarası; arkadaşa gitmez, yalnızca içeriği tazelemek için. */
    val localId: Long,
    val name: String,
    val songs: List<Song>,
)

/** Profile sabitlenen sanatçı. */
@Immutable
data class ShownArtist(val name: String, val image: String? = null)

/**
 * Vitrin: sabitlenen listeler ve sanatçılar, üstteki kapak ve bölümlerin sırası.
 * `profiles/{uid}/songs/_vitrin` belgesinde durur; o yolu yalnızca sahibi yazar, sahibi ve kabul edilmiş arkadaşları okur.
 */
@Immutable
data class Showcase(
    val lists: List<ShownList> = emptyList(),
    val artists: List<ShownArtist> = emptyList(),
    /** [COVERS] / [PLAIN] / [PHOTO] */
    val cover: String = COVERS,
    /** Kapak fotoğrafı, küçültülmüş JPEG (Base64). */
    val photo: String? = null,
    /** Bölümlerin sırası; eksik olanlar varsayılan yerlerinde. */
    val order: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = lists.isEmpty() && artists.isEmpty() && cover == COVERS && photo == null && order.isEmpty()

    /** Gösterilecek sıra: bilinmeyenler atılır, sonradan eklenen bölümler varsayılan sırasıyla sona gelir. */
    val sections: List<String> get() = order.filter { it in SECTIONS }.distinct().let { o -> if (o.isEmpty()) SECTIONS else o + (SECTIONS - o.toSet()) }

    fun clean() = copy(
        lists = lists.map { l -> l.copy(name = l.name.trim().take(60).ifBlank { "Liste" }, songs = l.songs.filter { SONG_ID.matches(it.id) }.distinctBy { it.id }.take(MAX_SONGS).map { it.copy(title = it.title.take(120), artist = it.artist.take(120)) }) }
            .filter { it.songs.isNotEmpty() }.take(MAX_LISTS),
        artists = artists.map { it.copy(name = it.name.trim().take(80)) }.filter { it.name.isNotEmpty() }.distinctBy { it.name.lowercase() }.take(MAX_ARTISTS),
        cover = if (cover == PHOTO && photo == null) COVERS else cover.takeIf { it in listOf(COVERS, PLAIN, PHOTO) } ?: COVERS,
        photo = photo?.takeIf { it.length <= MAX_PHOTO },
        order = order.filter { it in SECTIONS }.distinct().let { if (it == SECTIONS) emptyList() else it },
    )

    /** [forFriend]: telefondaki liste numarası ve kullanılmayan fotoğraf arkadaşa gitmez. */
    fun toCloud(forFriend: Boolean): Map<String, Any?> = mapOf(
        "lists" to lists.map { l -> mapOf("n" to l.name, "s" to l.songs.map { it.fields() }) + if (forFriend) emptyMap() else mapOf("id" to l.localId) },
        "artists" to artists.map { mapOf("n" to it.name, "i" to it.image.orEmpty()) },
        "cover" to cover, "photo" to (if (forFriend && cover != PHOTO) "" else photo.orEmpty()), "order" to order,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("lists", JSONArray().apply { lists.forEach { l -> put(JSONObject().put("id", l.localId).put("n", l.name).put("s", JSONArray().apply { l.songs.forEach { put(JSONArray().put(it.id).put(it.title).put(it.artist).put(it.thumbnail ?: "").put(it.durationSec)) } })) } })
        .put("artists", JSONArray().apply { artists.forEach { put(JSONObject().put("n", it.name).put("i", it.image ?: "")) } })
        .put("cover", cover).put("photo", photo ?: "").put("order", JSONArray(order))

    companion object {
        const val COVERS = "kapaklar"
        const val PLAIN = "renk"
        const val PHOTO = "foto"
        const val MAX_LISTS = 3
        const val MAX_ARTISTS = 6
        const val MAX_SONGS = 60
        const val MAX_PHOTO = 90_000
        private val SONG_ID = Regex("[A-Za-z0-9_-]{11}")

        const val NOW = "simdi"
        const val MATCH = "uyum"
        const val STATS = "ozet"
        const val WEEK = "hafta"
        const val FAVS = "favoriler"
        const val LISTS = "listeler"
        const val ARTISTS = "sanatcilar"
        const val BADGES = "rozetler"
        /** Varsayılan sıra. */
        val SECTIONS = listOf(NOW, MATCH, STATS, WEEK, FAVS, LISTS, ARTISTS, BADGES)

        fun fromJson(o: JSONObject?): Showcase = if (o == null) Showcase() else runCatching {
            fun arr(a: JSONArray?) = a ?: JSONArray()
            val l = arr(o.optJSONArray("lists")); val r = arr(o.optJSONArray("artists")); val d = arr(o.optJSONArray("order"))
            Showcase(
                (0 until l.length()).map { l.getJSONObject(it) }.map { x ->
                    val s = arr(x.optJSONArray("s"))
                    ShownList(x.optLong("id"), x.optString("n"), (0 until s.length()).map { s.getJSONArray(it) }.map { Song(it.getString(0), it.optString(1), it.optString(2), it.optString(3).ifBlank { null }, it.optLong(4, -1)) })
                },
                (0 until r.length()).map { r.getJSONObject(it) }.map { ShownArtist(it.optString("n"), it.optString("i").ifBlank { null }) },
                o.optString("cover", COVERS), o.optString("photo").ifBlank { null }, (0 until d.length()).map { d.optString(it) },
            ).clean()
        }.getOrDefault(Showcase())

        fun fromCloud(f: Map<String, Any?>): Showcase = Showcase(
            lists = (f["lists"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { m ->
                ShownList(m["id"] as? Long ?: 0L, m["n"] as? String ?: "", (m["s"] as? List<*>).orEmpty().mapNotNull { ProfileCard.cloudSong(it) })
            },
            artists = (f["artists"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { ShownArtist(it["n"] as? String ?: "", safeImage(it["i"] as? String)) },
            cover = f["cover"] as? String ?: COVERS,
            photo = (f["photo"] as? String)?.ifBlank { null },
            order = (f["order"] as? List<*>).orEmpty().filterIsInstance<String>(),
        ).clean()

        /** Başkasının yazdığı resim adresi: yalnızca YouTube'un sunucuları. */
        internal fun safeImage(u: String?): String? {
            if (u.isNullOrBlank() || !u.startsWith("https://")) return null
            val host = u.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':').substringAfterLast('@')
            return u.takeIf { listOf("ytimg.com", "googleusercontent.com", "ggpht.com").any { host == it || host.endsWith(".$it") } }
        }

        /** Kapak fotoğrafı: ortadan 5:2 kesilir, 900 piksele iner; [MAX_PHOTO] sınırına sığana kadar sıkıştırılır. */
        fun encodeCover(src: Bitmap): String {
            val w = src.width; val h = minOf(src.height, w * 2 / 5).coerceAtLeast(1)
            val cw = minOf(w, h * 5 / 2)
            val crop = Bitmap.createBitmap(src, (w - cw) / 2, (src.height - h) / 2, cw, h)
            var width = minOf(900, cw)
            while (true) {
                val b = Bitmap.createScaledBitmap(crop, width, (width * 2 / 5).coerceAtLeast(1), true)
                for (q in listOf(80, 65, 50)) {
                    val text = Base64.encodeToString(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray(), Base64.NO_WRAP)
                    if (text.length <= MAX_PHOTO) return text
                }
                width = width * 3 / 4
            }
        }
    }
}
