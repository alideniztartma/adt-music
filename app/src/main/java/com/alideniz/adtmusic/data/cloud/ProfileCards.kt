package com.alideniz.adtmusic.data.cloud

import android.content.Context
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.Social.Companion.fields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
    /** Rozetler dinleme alışkanlığını gösterir: arkadaşlara ancak kullanıcı isterse açılır. */
    val showBadges: Boolean = false,
    /** Kazanılan rozetlerin kimlikleri (bkz. Insights.badges); gizliyken boş. */
    val badges: List<String> = emptyList(),
    /** Haftanın şarkısı: [WEEK_MS] sonra kendiliğinden kalkar. */
    val week: Song? = null,
    val weekAt: Long = 0L,
    /** Müzik özeti (son 30 gün) ve benzerlik arkadaşlara açık mı; bkz. [ProfileLive]. */
    val showStats: Boolean = true,
    /** Şu an çalan şarkı arkadaşlara açık mı. */
    val showNow: Boolean = true,
    /** Sabitlenen listeler, sanatçılar, kapak ve bölüm sırası; ayrı belgede durur. */
    val show: Showcase = Showcase(),
    val at: Long = 0L,
) {
    val isEmpty: Boolean get() = bio.isBlank() && color == 0 && favs.isEmpty() && !showBadges && week == null

    /** Süresi dolmamış haftanın şarkısı. */
    fun weekSong(now: Long = CloudClock.now()): Song? = week?.takeIf { now - weekAt in -86_400_000L until WEEK_MS }

    /** Sınırlara uydurur: uzunluk, renk, en çok [MAX_FAVS] farklı şarkı. */
    fun clean() = copy(
        bio = bio.replace(Regex("\\s+"), " ").trim().take(MAX_BIO),
        color = color.takeIf { it in COLORS.indices } ?: 0,
        favs = favs.filter { SONG_ID.matches(it.id) }.distinctBy { it.id }.take(MAX_FAVS)
            .map { it.short() },
        badges = if (showBadges) badges.filter { it.length in 1..20 }.distinct().take(MAX_BADGES) else emptyList(),
        week = week?.takeIf { SONG_ID.matches(it.id) }?.short(),
        weekAt = if (week == null) 0L else weekAt,
        show = show.clean(),
    )

    private fun Song.short() = copy(title = title.take(200), artist = artist.take(200))

    /** Arkadaşların okuduğu belge: gizlenen hiçbir şey içinde yok. */
    fun forFriends(): Map<String, Any?> = mapOf(
        "bio" to bio, "color" to color.toLong(), "favs" to (if (showFavs) favs else emptyList()).map { it.fields() }, "at" to at,
    ) + extras()

    private fun extras(): Map<String, Any?> = buildMap {
        if (badges.isNotEmpty()) put("badges", badges)
        week?.let { put("week", it.fields()); put("weekAt", weekAt) }
    }

    /** Yalnızca sahibinin okuduğu belge. */
    fun forMe(): Map<String, Any?> = mapOf(
        "bio" to bio, "color" to color.toLong(), "favs" to favs.map { it.fields() }, "showFavs" to showFavs, "showBadges" to showBadges,
        "showStats" to showStats, "showNow" to showNow, "show" to show.toCloud(forFriend = false), "at" to at,
    ) + extras()

    fun toJson(): String = JSONObject()
        .put("bio", bio).put("color", color).put("showFavs", showFavs).put("at", at)
        .put("favs", JSONArray().apply { favs.forEach { put(it.json()) } })
        .put("showBadges", showBadges).put("badges", JSONArray(badges))
        .put("week", week?.json()).put("weekAt", weekAt)
        .put("showStats", showStats).put("showNow", showNow).put("show", show.toJson())
        .toString()

    companion object {
        const val MAX_FAVS = 10
        const val MAX_BIO = 80
        const val MAX_BADGES = 20
        const val WEEK_MS = 7 * 86_400_000L
        /** Kartın rengi; ilk sıra "vurgu rengi" demek. */
        val COLORS = listOf(0L, 0xFFE5383B, 0xFFE07A00, 0xFF18945A, 0xFF2F6BFF, 0xFF7B4DFF, 0xFFD13C72)
        private val SONG_ID = Regex("[A-Za-z0-9_-]{11}")

        private fun Song.json() = JSONObject().put("id", id).put("t", title).put("a", artist).put("c", thumbnail ?: "").put("d", durationSec)
        private fun songFrom(o: JSONObject) = Song(o.getString("id"), o.optString("t"), o.optString("a"), o.optString("c").ifBlank { null }, o.optLong("d", -1))

        fun fromJson(text: String?): ProfileCard = runCatching {
            val o = JSONObject(text ?: return ProfileCard())
            val a = o.optJSONArray("favs") ?: JSONArray()
            ProfileCard(
                o.optString("bio"), o.optInt("color"),
                (0 until a.length()).map { songFrom(a.getJSONObject(it)) },
                o.optBoolean("showFavs", true), o.optBoolean("showBadges", false),
                (o.optJSONArray("badges") ?: JSONArray()).let { b -> (0 until b.length()).map { b.optString(it) } },
                o.optJSONObject("week")?.let { songFrom(it) }, o.optLong("weekAt"),
                o.optBoolean("showStats", true), o.optBoolean("showNow", true), Showcase.fromJson(o.optJSONObject("show")), o.optLong("at"),
            ).clean()
        }.getOrDefault(ProfileCard())

        fun fromCloud(f: Map<String, Any?>): ProfileCard = ProfileCard(
            bio = f["bio"] as? String ?: "",
            color = (f["color"] as? Long)?.toInt() ?: 0,
            favs = (f["favs"] as? List<*>).orEmpty().mapNotNull { cloudSong(it) },
            showFavs = f["showFavs"] != false,
            // Arkadaşın belgesinde yalnızca açıksa rozet bulunur
            showBadges = f["showBadges"] == true || (f["badges"] as? List<*>)?.isNotEmpty() == true,
            badges = (f["badges"] as? List<*>).orEmpty().filterIsInstance<String>(),
            week = cloudSong(f["week"]),
            weekAt = f["weekAt"] as? Long ?: 0L,
            showStats = f["showStats"] != false,
            showNow = f["showNow"] != false,
            show = @Suppress("UNCHECKED_CAST") (f["show"] as? Map<String, Any?>)?.let { Showcase.fromCloud(it) } ?: Showcase(),
            at = f["at"] as? Long ?: 0L,
        ).clean()

        /** Başkasının yazdığı şarkı: kimliği ve kapağı denetlenir. */
        @Suppress("UNCHECKED_CAST")
        internal fun cloudSong(raw: Any?): Song? =
            (raw as? Map<String, Any?>)?.let { Social.songOf(it) }?.takeIf { SONG_ID.matches(it.id) }?.let { it.copy(thumbnail = safeCover(it)) }

        /** Kapak yalnızca YouTube'un resim sunucularından yüklenir: başkasının yazdığı adrese istek gitmesin. */
        internal fun safeCover(s: Song): String? {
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

    // init'ten önce durmalı: aşağıdaki akış girişli kullanıcıda kurulurken hemen çalışır
    private val _weeks = MutableStateFlow<List<FriendWeek>>(emptyList())
    /** Ana sayfadaki raf: son yedi günde şarkı seçen arkadaşlar, yeniden eskiye. */
    val weeks: StateFlow<List<FriendWeek>> = _weeks.asStateFlow()
    private var weeksAt = 0L

    init {
        app.appScope.launch {
            app.account.user.map { it?.uid }.distinctUntilChanged().collect { uid ->
                job?.cancel()
                weeksAt = 0L
                _weeks.value = emptyList()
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

    fun setWeek(song: Song?) = edit { it.copy(week = song, weekAt = if (song == null) 0L else CloudClock.now()) }

    /** Rozetleri arkadaşlara açar ya da gizler. */
    fun showBadges(on: Boolean) = edit { it.copy(showBadges = on, badges = if (on) earned() else emptyList()) }

    /** Yeni rozet kazanılınca: açıksa arkadaşların gördüğü liste de yenilenir. Kazanılan rozet geri alınmaz. */
    fun badgesChanged() {
        val c = _mine.value
        val all = (c.badges + earned()).distinct()
        if (c.showBadges && all != c.badges) edit { it.copy(badges = all) }
    }

    private fun earned() = app.settings.unlockedBadges.value.split(",").filter { it.isNotBlank() }

    /** Bekleyen değişikliği buluta yazar. Önce arkadaşların gördüğü belge: gizlenen şey bir an önce oradan kalksın. */
    suspend fun push() = lock.withLock {
        val uid = app.account.uid ?: return@withLock
        if (!dirty(uid)) return@withLock
        val c = local(uid)
        val api = app.account.api
        if (c.isEmpty || (c.bio.isBlank() && c.color == 0 && (!c.showFavs || c.favs.isEmpty()) && c.badges.isEmpty() && c.week == null)) api.delete(app.account.token(), friendPath(uid))
        else api.set(app.account.token(), friendPath(uid), c.forFriends())
        // Vitrin ayrı belge: yalnızca değiştiyse yazılır
        val sign = if (c.show.isEmpty) "" else c.show.toCloud(forFriend = true).hashCode().toString()
        if (sign != prefs.getString("v_$uid", null)) {
            if (c.show.isEmpty) api.delete(app.account.token(), showPath(uid)) else api.set(app.account.token(), showPath(uid), c.show.toCloud(forFriend = true))
            prefs.edit().putString("v_$uid", sign).apply()
        }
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

    suspend fun showcaseOf(friendUid: String): Showcase =
        app.account.api.get(app.account.token(), showPath(friendUid))?.let { Showcase.fromCloud(it.fields) } ?: Showcase()

    fun editShow(change: (Showcase) -> Showcase) = edit { it.copy(show = change(it.show)) }

    /** Listeyi profile sabitler ya da kaldırır; yer yoksa ya da liste boşsa false. */
    suspend fun toggleList(id: Long, name: String): Boolean {
        val show = _mine.value.show
        if (show.lists.any { it.localId == id }) { editShow { s -> s.copy(lists = s.lists.filter { it.localId != id }) }; return true }
        val songs = app.dao.playlistSongsOnce(id).map { it.toSong() }
        if (songs.isEmpty() || show.lists.size >= Showcase.MAX_LISTS) return false
        editShow { it.copy(lists = it.lists + ShownList(id, name, songs)) }
        return true
    }

    /** Sabitlenen listelerin bu telefondaki hâli değiştiyse profile de yansır; silinen liste olduğu gibi kalır. */
    suspend fun refreshLists() {
        val show = _mine.value.show
        if (show.lists.isEmpty()) return
        val names = app.dao.playlistsOnce().associate { it.id to it.name }
        val fresh = show.lists.map { l ->
            val name = names[l.localId] ?: return@map l
            val songs = app.dao.playlistSongsOnce(l.localId).map { it.toSong() }
            // Başka telefonda aynı numara başka bir liste olabilir: adı da tutmuyorsa ortak şarkı aranır
            if (songs.isEmpty() || (name != l.name && songs.none { s -> l.songs.any { it.id == s.id } })) l else l.copy(name = name, songs = songs)
        }
        if (show.copy(lists = fresh).clean() != show) editShow { it.copy(lists = fresh) }
    }

    // ------------------------------------------------------------ arkadaşların haftası

    /** Bir arkadaşın haftanın şarkısı. */
    @Immutable
    data class FriendWeek(val uid: String, val name: String, val song: Song, val at: Long)

    /** Her arkadaş için bir okuma; bu yüzden en çok [WEEKS_TTL]'de bir ve en çok [WEEKS_FRIENDS] arkadaş. */
    suspend fun refreshWeeks(force: Boolean = false) {
        val uid = app.account.uid ?: return
        val now = System.currentTimeMillis()
        if (!force && now - weeksAt < WEEKS_TTL) return
        val friends = app.social.friendUids().take(WEEKS_FRIENDS)
        val list = kotlinx.coroutines.coroutineScope {
            friends.map { f ->
                async {
                    val k = runCatching { of(f) }.getOrNull() ?: return@async null
                    val song = k.weekSong() ?: return@async null
                    FriendWeek(f, runCatching { app.social.profile(f) }.getOrNull()?.display ?: "Arkadaşın", song, k.weekAt)
                }
            }.awaitAll().filterNotNull().sortedByDescending { it.at }
        }
        if (app.account.uid != uid) return
        weeksAt = now
        _weeks.value = list
    }

    /** Hesap silinirken. Arkadaşların gördüğü belge [Social.deleteProfile] ile gider. */
    suspend fun delete(uid: String) {
        job?.cancel()
        prefs.edit().remove("k_$uid").remove("d_$uid").remove("v_$uid").apply()
        _mine.value = ProfileCard()
        app.account.api.delete(app.account.token(), minePath(uid))
    }

    companion object {
        /** Şarkı kimlikleri 11 karakter olduğu için bu ad hiçbir şarkıyla karışmaz. */
        const val DOC = "_kart"
        private const val WEEKS_TTL = 3 * 3_600_000L
        private const val WEEKS_FRIENDS = 30
        fun friendPath(uid: String) = "profiles/$uid/songs/$DOC"
        fun showPath(uid: String) = "profiles/$uid/songs/_vitrin"
        fun minePath(uid: String) = "users/$uid/data/profile"
    }
}
