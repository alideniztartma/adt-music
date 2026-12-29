package com.alideniz.adtmusic.data.cloud

import android.content.Context
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.Social.Companion.fields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Profile elle eklenenler: kısa söz, kart rengi ve sıralı favori şarkılar. Yalnızca arkadaşlar görür. */
@Immutable
data class ProfileCard(
    val bio: String = "",
    /** [ProfileCard.COLORS] içindeki sıra; 0 = uygulamanın vurgu rengi */
    val color: Int = 0,
    val favs: List<Song> = emptyList(),
    /** Kapalıysa favoriler arkadaşların okuyabildiği belgeye hiç yazılmaz. */
    val showFavs: Boolean = true,
    val at: Long = 0L,
) {
    val isEmpty: Boolean get() = bio.isBlank() && color == 0 && favs.isEmpty()

    /** Sınırlara uydurur: uzunluk, renk, en çok [MAX_FAVS] farklı şarkı. */
    fun clean() = copy(
        bio = bio.replace(Regex("\\s+"), " ").trim().take(MAX_BIO),
        color = color.takeIf { it in COLORS.indices } ?: 0,
        favs = favs.filter { SONG_ID.matches(it.id) }.distinctBy { it.id }.take(MAX_FAVS)
            .map { it.copy(title = it.title.take(200), artist = it.artist.take(200)) },
    )

    /** Arkadaşların okuduğu belge: gizlenen hiçbir şey içinde yok. */
    fun forFriends(): Map<String, Any?> = mapOf(
        "bio" to bio, "color" to color.toLong(), "favs" to (if (showFavs) favs else emptyList()).map { it.fields() }, "at" to at,
    )

    /** Yalnızca sahibinin okuduğu belge. */
    fun forMe(): Map<String, Any?> = mapOf(
        "bio" to bio, "color" to color.toLong(), "favs" to favs.map { it.fields() }, "showFavs" to showFavs, "at" to at,
    )

    fun toJson(): String = JSONObject()
        .put("bio", bio).put("color", color).put("showFavs", showFavs).put("at", at)
        .put("favs", JSONArray().apply {
            favs.forEach { s -> put(JSONObject().put("id", s.id).put("t", s.title).put("a", s.artist).put("c", s.thumbnail ?: "").put("d", s.durationSec)) }
        }).toString()

    companion object {
        const val MAX_FAVS = 10
        const val MAX_BIO = 80
        /** Kartın rengi; ilk sıra "vurgu rengi" demek. */
        val COLORS = listOf(0L, 0xFFE5383B, 0xFFE07A00, 0xFF18945A, 0xFF2F6BFF, 0xFF7B4DFF, 0xFFD13C72)
        private val SONG_ID = Regex("[A-Za-z0-9_-]{11}")

        fun fromJson(text: String?): ProfileCard = runCatching {
            val o = JSONObject(text ?: return ProfileCard())
            val a = o.optJSONArray("favs") ?: JSONArray()
            ProfileCard(
                o.optString("bio"), o.optInt("color"),
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { Song(it.getString("id"), it.optString("t"), it.optString("a"), it.optString("c").ifBlank { null }, it.optLong("d", -1)) }
                },
                o.optBoolean("showFavs", true), o.optLong("at"),
            ).clean()
        }.getOrDefault(ProfileCard())

        fun fromCloud(f: Map<String, Any?>): ProfileCard = ProfileCard(
            bio = f["bio"] as? String ?: "",
            color = (f["color"] as? Long)?.toInt() ?: 0,
            favs = (f["favs"] as? List<*>).orEmpty().mapNotNull { raw ->
                @Suppress("UNCHECKED_CAST")
                (raw as? Map<String, Any?>)?.let { Social.songOf(it) }?.let { it.copy(thumbnail = safeCover(it)) }
            },
            showFavs = f["showFavs"] != false,
            at = f["at"] as? Long ?: 0L,
        ).clean()

        /** Kapak yalnızca YouTube'un resim sunucularından yüklenir: başkasının yazdığı adrese istek gitmesin. */
        private fun safeCover(s: Song): String? {
            val u = s.thumbnail ?: return null
            if (!u.startsWith("http")) return u
            val host = u.substringAfter("://").substringBefore('/').substringBefore('?')
            val ok = u.startsWith("https://") && listOf("ytimg.com", "googleusercontent.com", "ggpht.com").any { host == it || host.endsWith(".$it") }
            return if (ok) u else "https://i.ytimg.com/vi/${s.id}/hqdefault.jpg"
        }
    }
}

/**
 * Profil kartının saklandığı yer. Değişiklik önce telefona yazılır (internetsiz de görünür), sonra iki belgeye gider:
 * - `profiles/{uid}/songs/_kart`: arkadaşların gördüğü. firestore.rules bu yolu yalnızca sahibine yazdırır,
 *   sahibine ve kabul edilmiş arkadaşlarına okutur. "updatedAt" alanı bilerek yok: yorum bildirimleri ona göre sorar.
 * - `users/{uid}/data/profile`: gizlenenler dahil hepsi, yalnızca sahibi okur (öbür cihazına gelsin diye).
 */
class ProfileCards(private val app: AppContainer) {
    private val prefs by lazy { app.context.getSharedPreferences("adt_profile_card", Context.MODE_PRIVATE) }
    private val lock = Mutex()
    private var job: Job? = null

    private val _mine = MutableStateFlow(ProfileCard())
    /** Kendi kartım; misafirse boş. */
    val mine: StateFlow<ProfileCard> = _mine.asStateFlow()

    init {
        app.appScope.launch {
            app.account.user.map { it?.uid }.distinctUntilChanged().collect { uid ->
                job?.cancel()
                _mine.value = if (uid == null) ProfileCard() else local(uid)
            }
        }
        // İnternetsiz yapılan değişiklik bağlantı gelince gitsin
        app.appScope.launch {
            app.network.online.collect { on -> if (on && dirty(app.account.uid)) runCatching { push() } }
        }
    }

    private fun local(uid: String) = ProfileCard.fromJson(prefs.getString("k_$uid", null))
    private fun dirty(uid: String?) = uid != null && prefs.getBoolean("d_$uid", false)
    private fun store(uid: String, c: ProfileCard, dirty: Boolean) {
        prefs.edit().putString("k_$uid", c.toJson()).putBoolean("d_$uid", dirty).apply()
        if (app.account.uid == uid) _mine.value = c
    }

    /** Kartı değiştirir; art arda dokunuşlar tek yazmada toplanır. */
    fun edit(change: (ProfileCard) -> ProfileCard) {
        val uid = app.account.uid ?: return
        val old = local(uid)
        val new = change(old).clean()
        if (new == old) return
        store(uid, new.copy(at = maxOf(CloudClock.now(), old.at + 1)), dirty = true)
        job?.cancel()
        job = app.appScope.launch {
            delay(1_200)
            try {
                push()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.toast(if (e is java.io.IOException) "Kaydedildi. İnternet gelince arkadaşların da görecek." else cloudMessage(e))
            }
        }
    }

    fun isFav(id: String) = _mine.value.favs.any { it.id == id }

    /** Ekler ya da çıkarır; liste doluysa false döner. */
    fun toggle(song: Song): Boolean {
        val c = _mine.value
        if (isFav(song.id)) { edit { it.copy(favs = it.favs.filter { s -> s.id != song.id }) }; return true }
        if (c.favs.size >= ProfileCard.MAX_FAVS) return false
        edit { it.copy(favs = it.favs + song) }
        return true
    }

    /** Bekleyen değişikliği buluta yazar. Önce arkadaşların gördüğü belge: gizlenen şey bir an önce oradan kalksın. */
    suspend fun push() = lock.withLock {
        val uid = app.account.uid ?: return@withLock
        if (!dirty(uid)) return@withLock
        val c = local(uid)
        val api = app.account.api
        if (c.isEmpty || (c.bio.isBlank() && c.color == 0 && !c.showFavs)) api.delete(app.account.token(), friendPath(uid))
        else api.set(app.account.token(), friendPath(uid), c.forFriends())
        api.set(app.account.token(), minePath(uid), c.forMe())
        if (local(uid).at == c.at) prefs.edit().putBoolean("d_$uid", false).apply()
    }

    /** Açılışta ve profil sayfasında: öbür cihazda yapılan değişikliği getirir ya da bekleyeni gönderir. */
    suspend fun sync() {
        val uid = app.account.uid ?: return
        val remote = app.account.api.get(app.account.token(), minePath(uid))?.let { ProfileCard.fromCloud(it.fields) }
        if (app.account.uid != uid) return
        if (remote != null && remote.at > local(uid).at) store(uid, remote, dirty = false)
        else if (dirty(uid)) push()
    }

    /** Arkadaşın kartı; hiç doldurmadıysa boş. Arkadaş değilsek Firestore izin vermez. */
    suspend fun of(friendUid: String): ProfileCard =
        app.account.api.get(app.account.token(), friendPath(friendUid))?.let { ProfileCard.fromCloud(it.fields) } ?: ProfileCard()

    /** Hesap silinirken. Arkadaşların gördüğü belge [Social.deleteProfile] ile gider. */
    suspend fun delete(uid: String) {
        job?.cancel()
        prefs.edit().remove("k_$uid").remove("d_$uid").apply()
        _mine.value = ProfileCard()
        app.account.api.delete(app.account.token(), minePath(uid))
    }

    companion object {
        /** Şarkı kimlikleri 11 karakter olduğu için bu ad hiçbir şarkıyla karışmaz. */
        const val DOC = "_kart"
        fun friendPath(uid: String) = "profiles/$uid/songs/$DOC"
        fun minePath(uid: String) = "users/$uid/data/profile"
    }
}
