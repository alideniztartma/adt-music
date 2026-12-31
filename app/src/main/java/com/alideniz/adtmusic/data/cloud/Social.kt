package com.alideniz.adtmusic.data.cloud

import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/** Herkese görünen profil: ad, kullanıcı adı ve küçük profil resmi. */
@Immutable
data class Profile(
    val uid: String, val name: String, val username: String, val avatar: String?,
    val lastSeen: Long = 0L, val active: Boolean = false,
    /** Profil vitrini: en çok dinlediği 3 sanatçı (gizlediyse boş) */
    val top: List<String> = emptyList(),
    val identity: ProfileIdentity = ProfileIdentity(),
) {
    val display: String get() = name.ifBlank { "@$username" }
    /** Son 2 dakikada uygulamayı açık tuttuysa çevrimiçi sayılır. Kendi durumunu gizleyen başkasınınkini de göremez. */
    val online: Boolean get() = PresenceVisibility.enabled && active && lastSeen > 0 && CloudClock.now() - lastSeen < 120_000
    /** "Çevrimiçi" / "5 dk önce çevrimiçiydi" / "dün" … */
    val presence: String get() {
        if (!PresenceVisibility.enabled || lastSeen <= 0) return ""
        if (online) return "Çevrimiçi"
        val m = (CloudClock.now() - lastSeen) / 60_000
        return when {
            m < 1 -> "Az önce çevrimiçiydi"
            m < 60 -> "$m dk önce çevrimiçiydi"
            m < 24 * 60 -> "${m / 60} saat önce çevrimiçiydi"
            m < 48 * 60 -> "Dün çevrimiçiydi"
            else -> "${m / (24 * 60)} gün önce çevrimiçiydi"
        }
    }
}

/** İki kişi arasındaki arkadaşlık (istek ya da kabul edilmiş). */
@Immutable
data class Friendship(
    val id: String,
    val members: List<String>,
    val from: String,
    val accepted: Boolean,
    val mixtape: String?,
    val createdAt: Long,
) {
    fun other(me: String): String = members.firstOrNull { it != me } ?: me
}

/** Arkadaşa önerilen şarkı ya da paylaşılan anı. */
@Immutable
data class SharedItem(
    val id: String,
    val from: String,
    val song: Song,
    val note: String,
    val positionMs: Long,
    val at: Long,
)

/** Arkadaşların bir şarkıya bıraktığı (saniyeli) yorum. */
@Immutable
data class SongComment(
    val uid: String,
    val name: String,
    val avatar: String?,
    val text: String,
    val positionMs: Long,
    val at: Long,
    val mine: Boolean,
)

/** Arkadaşla mesaj; isteğe bağlı bir şarkı kartı taşır. */
@Immutable
data class ChatMessage(
    val id: String,
    val from: String,
    val text: String,
    val song: Song?,
    val at: Long,
    /** uid → ifade (❤️, 😂 …) */
    val reactions: Map<String, String> = emptyMap(),
    /** Sistem satırı (ör. tema değişti) — balon değil, ortada küçük yazı */
    val sys: Boolean = false,
    /** Yanıtlanan mesaj (Instagram'daki gibi alıntı) */
    val replyId: String? = null,
    val replyText: String = "",
    val replyFrom: String = "",
    /** Favori şarkına bırakılan tepki. */
    val fav: Boolean = false,
    /** Tahmin yarışı daveti ya da yanıtı. */
    val duel: com.alideniz.adtmusic.core.Duel? = null,
    /** Yarıştaki şarkıların kapakları. */
    val duelCovers: Map<String, String> = emptyMap(),
)

/** Birlikte dinleme durumu: dinletenin o an çaldığı şarkı ve konumu. */
@Immutable
data class LiveState(
    val host: String,
    val song: Song?,
    val positionMs: Long,
    val playing: Boolean,
    val at: Long,
    /** Dinletenin hız ve ton ayarı: dinleyen de tam aynısını duysun. */
    val speed: Float = 1f,
    val semitones: Float = 0f,
    /** Dinletenin bu oturumda gönderdiği kalp sayısı (artınca dinleyende kalp uçar). */
    val hearts: Int = 0,
    /** Dinletenin sırasındaki bir sonraki şarkı: dinleyen önceden yükler, geçişte bekleme olmaz. */
    val next: Song? = null,
    /** Dinletenin sürümü bunları biliyor mu: 2 = sıradaki şarkı ve arkadaşın sıraya eklemesi. */
    val proto: Int = 0,
) {
    val alive: Boolean get() = CloudClock.now() - at < 45_000
    fun expectedPosition(now: Long = CloudClock.now()): Long =
        if (playing) positionMs + ((now - at).coerceAtLeast(0) * speed).toLong() else positionMs
}

/**
 * Arkadaşlık, öneriler, ortak anılar, birlikte dinleme ve Mixtape ortak listesi.
 * Hepsi Firestore'da; sunucu yok. Kurallar: firestore.rules.
 */
/** "Etkinlik durumunu göster" kapalıysa başkalarının durumu da gösterilmez (Instagram'daki gibi karşılıklı). */
object PresenceVisibility {
    @Volatile var enabled: Boolean = true
}

class Social(private val app: AppContainer) {

    private val activityPrefs by lazy { app.context.getSharedPreferences("adt_activity", android.content.Context.MODE_PRIVATE) }
    /** Etkinlik durumu (çevrimiçi / son görülme) paylaşılsın mı */
    var showActivity: Boolean
        get() = activityPrefs.getBoolean("show", true).also { PresenceVisibility.enabled = it }
        set(v) { activityPrefs.edit().putBoolean("show", v).apply(); PresenceVisibility.enabled = v }

    // ---- sohbet teması: friends/{pair}/live/theme → { id, by, at } (iki taraf da aynı temayı görür)
    suspend fun chatTheme(pair: String): String? = api.get(t(), "friends/$pair/live/theme")?.str("id")?.ifBlank { null }

    suspend fun setChatTheme(pair: String, id: String, label: String) {
        api.set(t(), "friends/$pair/live/theme", mapOf("id" to id, "by" to uid(), "at" to CloudClock.now()))
        // Sohbette kısa bir bilgi satırı olarak görünür
        api.add(t(), "friends/$pair/msgs", mapOf("from" to uid(), "text" to "Sohbet temasını “$label” yaptı", "sys" to true, "at" to CloudClock.now()))
    }

    private val account get() = app.account
    private val api get() = account.api
    private val profileCache = ConcurrentHashMap<String, Profile>()

    private val _me = MutableStateFlow<Profile?>(null)
    val me: StateFlow<Profile?> = _me.asStateFlow()

    // Son görülen kendi profilim: açılışta ve internetsizken resim ile ad boş kalmasın.
    // Yalnızca göstermek için; yazarken her zaman [me] (buluttan gelen) kullanılır.
    private val mePrefs by lazy { app.context.getSharedPreferences("adt_me", android.content.Context.MODE_PRIVATE) }
    private val _shown by lazy {
        MutableStateFlow(mePrefs.getString("uid", null)?.takeIf { it == account.uid }?.let { id ->
            Profile(id, mePrefs.getString("name", "").orEmpty(), mePrefs.getString("username", "").orEmpty(), mePrefs.getString("avatar", null)?.ifBlank { null },
                top = mePrefs.getString("top", "").orEmpty().split("\n").filter { it.isNotBlank() })
        })
    }
    val shown: StateFlow<Profile?> get() = _shown

    private fun setMe(p: Profile?) {
        _me.value = p
        _shown.value = p
        mePrefs.edit().clear().apply {
            if (p != null) { putString("uid", p.uid); putString("name", p.name); putString("username", p.username); putString("avatar", p.avatar.orEmpty()); putString("top", p.top.joinToString("\n")) }
        }.apply()
    }

    private fun uid(): String = account.uid ?: throw FirebaseApi.CloudException("NOT_SIGNED_IN", 401, "Önce giriş yap.")
    private suspend fun t() = account.token()

    companion object {
        /** Favori şarkıya bırakılabilen ifadeler. */
        val FAV_REACTIONS = listOf("❤️", "🔥", "😍", "🎶", "💃", "👏")
        private const val FAV_DAILY = 10

        fun pairId(a: String, b: String) = if (a < b) "${a}_$b" else "${b}_$a"

        /** Çiftteki öbür kişi. */
        fun otherOf(pair: String, me: String) = if (pair.startsWith("${me}_")) pair.removePrefix("${me}_") else pair.removeSuffix("_$me")

        fun cleanUsername(s: String) = s.lowercase()
            .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c')
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }
            .take(20)

        /** Fotoğrafı ortadan kare kırpıp 160 piksele küçültür, JPEG olarak base64'e çevirir (~10 KB). */
        fun encodeAvatar(src: Bitmap): String {
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val small = Bitmap.createScaledBitmap(square, 160, 160, true)
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 82, out)
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }

        private val avatarCache = ConcurrentHashMap<Int, Bitmap>()

        fun decodeAvatar(b64: String?): Bitmap? {
            if (b64.isNullOrBlank()) return null
            val key = b64.hashCode()
            avatarCache[key]?.let { return it }
            return runCatching {
                val bytes = Base64.decode(b64, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()?.also { avatarCache[key] = it }
        }

        internal fun Song.fields(): Map<String, Any?> = mapOf(
            "songId" to id, "title" to title, "artist" to artist,
            "thumb" to (thumbnail ?: ""), "duration" to durationSec,
        )

        private fun FirebaseApi.Doc.song(): Song? = songOf(fields)

        internal fun songOf(f: Map<String, Any?>): Song? {
            fun str(k: String) = f[k] as? String ?: ""
            val id = str("songId").ifBlank { return null }
            return Song(id, str("title"), str("artist"), str("thumb").ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }, (f["duration"] as? Long)?.takeIf { it > 0 } ?: -1)
        }

        /** Birlikte dinleme belgesinin sürümü (bkz. [LiveState.proto]). */
        const val LIVE_PROTO = 2
    }

    private suspend fun publicIdentityDoc(path: String): FirebaseApi.Doc? = try {
        api.get(t(), path)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null // Older rules or offline: show no verification.
    }

    private suspend fun identityOf(id: String): ProfileIdentity = coroutineScope {
        val role = async { publicIdentityDoc("admins/$id") }
        val badge = async { publicIdentityDoc("profileBadges/$id") }
        ProfileIdentity.fromCloud(role.await()?.fields, badge.await()?.fields)
    }

    suspend fun canManageProfiles(): Boolean =
        account.uid?.let { runCatching { api.get(t(), "admins/$it") != null }.getOrDefault(false) } ?: false

    suspend fun setProfileBadge(target: String, verified: Boolean, title: String) {
        val token = t()
        if (!canManageProfiles()) error("Yönetici yetkisi gerekiyor.")
        val clean = ProfileIdentity.cleanTitle(title)
        if (!verified && clean.isEmpty()) api.delete(token, "profileBadges/$target")
        else api.set(token, "profileBadges/$target", mapOf("verified" to verified, "title" to clean))
        profileCache.remove(target)
        if (target == account.uid) ensureProfile()
    }

    suspend fun removeOwnBadge() {
        val id = uid()
        api.delete(t(), "profileBadges/$id")
        profileCache.remove(id)
        ensureProfile()
    }

    private fun FirebaseApi.Doc.toProfile() = Profile(
        id, str("name"), str("username"), str("avatar").ifBlank { null }, long("lastSeen"), fields["active"] == true,
        list("top").filterIsInstance<String>().take(3),
    )

    private fun FirebaseApi.Doc.toFriendship() = Friendship(
        id = id,
        members = list("members").filterIsInstance<String>(),
        from = str("from"),
        accepted = str("status") == "accepted",
        mixtape = str("mixtape").ifBlank { null },
        createdAt = long("createdAt"),
    )

    // ============================================================ profil

    /** Profil yoksa oluşturur (ad + boş olmayan benzersiz kullanıcı adı). Girişten sonra ve açılışta çağrılır. */
    suspend fun ensureProfile(): Profile {
        val uid = uid()
        api.get(t(), "profiles/$uid")?.toProfile()?.let { p ->
            val fixed = if (p.username.isBlank()) claimFresh(p.name) else p.copy(identity = identityOf(uid))
            profileCache[uid] = fixed; setMe(fixed)
            return fixed
        }
        val name = account.user.value?.name?.ifBlank { null } ?: "ADT dinleyicisi"
        return claimFresh(name)
    }

    private suspend fun claimFresh(name: String): Profile {
        // Kurallar en az 3 karakter istiyor: "Su" gibi kısa adlar "su_dinler" olur
        val clean = cleanUsername(name).take(14)
        val base = when {
            clean.isEmpty() -> "dinleyici"
            clean.length < 3 -> "${clean}_dinler"
            else -> clean
        }
        repeat(6) { i ->
            val candidate = if (i == 0) base else "$base${Random.nextInt(10, 9999)}"
            if (claim(candidate)) return saveProfile(name, candidate, _me.value?.avatar)
        }
        throw FirebaseApi.CloudException("ABORTED", 409, "Kullanıcı adı alınamadı, tekrar dene.")
    }

    /** Kullanıcı adını ayırır. Başkasınınsa false. */
    private suspend fun claim(username: String): Boolean {
        val uid = uid()
        return try {
            api.create(t(), "usernames", username, mapOf("uid" to uid))
            true
        } catch (e: FirebaseApi.CloudException) {
            if (e.status == 409) api.get(t(), "usernames/$username")?.str("uid") == uid else throw e
        }
    }

    private suspend fun saveProfile(name: String, username: String, avatar: String?): Profile {
        val uid = uid()
        val fields = mapOf(
            "name" to name, "username" to username, "avatar" to (avatar ?: ""), "updatedAt" to CloudClock.now(),
            "lastSeen" to CloudClock.now(), "active" to true,
        )
        // Yalnızca bu alanları güncelle (belgedeki diğer alanlar silinmesin); belge yoksa oluştur
        try {
            api.update(t(), "profiles/$uid", fields)
        } catch (e: FirebaseApi.CloudException) {
            if (e.status == 404 || e.code == "NOT_FOUND") api.set(t(), "profiles/$uid", fields) else throw e
        }
        return Profile(uid, name, username, avatar, top = _me.value?.top.orEmpty(), identity = identityOf(uid)).also { profileCache[uid] = it; setMe(it) }
    }

    suspend fun setUsername(raw: String): Profile {
        val u = cleanUsername(raw)
        if (u.length < 3) throw FirebaseApi.CloudException("BAD", 400, "Kullanıcı adı en az 3 harf/rakam olmalı.")
        val cur = _me.value ?: ensureProfile()
        if (u == cur.username) return cur
        if (!claim(u)) throw FirebaseApi.CloudException("TAKEN", 409, "@$u alınmış, başka bir tane dene.")
        val p = saveProfile(cur.name, u, cur.avatar)
        runCatching { api.delete(t(), "usernames/${cur.username}") }
        return p
    }

    suspend fun setName(name: String) {
        val cur = _me.value ?: ensureProfile()
        saveProfile(name.trim().take(24), cur.username, cur.avatar)
    }

    suspend fun setAvatar(bitmap: Bitmap?) {
        val cur = _me.value ?: ensureProfile()
        val b64 = bitmap?.let { withContext(Dispatchers.Default) { encodeAvatar(it) } }
        saveProfile(cur.name, cur.username, b64)
    }

    suspend fun profile(uid: String, fresh: Boolean = false): Profile? {
        if (!fresh) profileCache[uid]?.let { return it }
        return api.get(t(), "profiles/$uid")?.toProfile()?.let { it.copy(identity = identityOf(uid)) }?.also { profileCache[uid] = it }
    }

    suspend fun findByUsername(raw: String): Profile? {
        val u = cleanUsername(raw.removePrefix("@"))
        if (u.isBlank()) return null
        val owner = api.get(t(), "usernames/$u")?.str("uid") ?: return null
        return profile(owner, fresh = true)
    }

    /**
     * Sosyal medyadaki gibi kullanıcı arama: yazılanla başlayan kullanıcı adları (en fazla 10).
     * Kurallar henüz yayınlanmadıysa ya da sorgu başarısızsa tam eşleşmeye düşer.
     */
    suspend fun searchUsers(raw: String): List<Profile> = coroutineScope {
        val u = cleanUsername(raw.trim().removePrefix("@"))
        if (u.isEmpty()) return@coroutineScope emptyList()
        val me = uid()
        val uids = runCatching { api.prefixIds(t(), "usernames", u, 10).mapNotNull { it.str("uid") } }
            .getOrElse { listOfNotNull(api.get(t(), "usernames/$u")?.str("uid")) }
            .distinct().filter { it != me }
        uids.map { async { runCatching { profile(it, fresh = true) }.getOrNull() } }.awaitAll().filterNotNull()
    }

    /** Hesap silinirken: profil ve kullanıcı adı. */
    suspend fun deleteProfile() {
        val uid = uid()
        val p = runCatching { api.get(t(), "profiles/$uid")?.toProfile() }.getOrNull()
        // Arkadaşlıklar alt koleksiyonlarıyla (mesaj, öneri, anı) birlikte silinir
        runCatching { friendships().forEach { f -> runCatching { remove(f) } } }
        // Şarkı yorumların
        runCatching { deleteAll("profiles/$uid/songs") }
        p?.username?.takeIf { it.isNotBlank() }?.let { runCatching { api.delete(t(), "usernames/$it") } }
        runCatching { api.delete(t(), "profileBadges/$uid") }
        runCatching { api.delete(t(), "profiles/$uid") }
        setMe(null)
    }

    fun clear() { setMe(null); profileCache.clear(); friendsCache = null; _now.value = null }

    // ============================================================ arkadaşlık

    suspend fun friendships(): List<Friendship> =
        api.arrayContains(t(), "friends", "members", uid()).map { it.toFriendship() }.sortedByDescending { it.createdAt }
            .also { list ->
                val ok = list.filter { it.accepted }.map { it.id }
                app.push.noteFriends(ok.isNotEmpty())
                // Bu telefona haber verilebilsin diye kanal ve jeton her arkadaşa bir kez yazılır (yazıldıysa istek yok)
                if (ok.isNotEmpty()) app.appScope.launch { runCatching { app.push.publish(ok) } }
            }

    /** Arkadaşına "yeni bir şey var" der: uygulaması kapalıysa bile bildirimi birkaç saniyede düşer. */
    private fun nudge(pair: String) {
        val me = account.uid ?: return
        app.push.ping(pair, otherOf(pair, me), Push.INBOX)
    }

    suspend fun friendship(otherUid: String): Friendship? = api.get(t(), "friends/${pairId(uid(), otherUid)}")?.toFriendship()

    /** İstek gönderir. Karşı taraf zaten istek attıysa doğrudan kabul eder. */
    suspend fun addFriend(other: Profile): Friendship {
        val me = uid()
        if (other.uid == me) throw FirebaseApi.CloudException("SELF", 400, "Kendini ekleyemezsin :)")
        val id = pairId(me, other.uid)
        val existing = api.get(t(), "friends/$id")?.toFriendship()
        if (existing != null) {
            if (!existing.accepted && existing.from != me) return accept(existing)
            return existing
        }
        val members = listOf(me, other.uid).sorted()
        friendsCache = null
        return api.create(t(), "friends", id, mapOf(
            "members" to members, "from" to me, "status" to "pending", "createdAt" to CloudClock.now(),
        )).toFriendship()
    }

    suspend fun accept(f: Friendship): Friendship {
        friendsCache = null
        return api.update(t(), "friends/${f.id}", mapOf("status" to "accepted")).toFriendship().also {
            app.push.noteFriends(true)
            runCatching { app.push.publish(listOf(f.id)) }
        }
    }

    /** İsteği reddet / iptal et ya da arkadaşlıktan çıkar. Öneriler ve anılar da silinir. */
    suspend fun remove(f: Friendship) {
        val tok = t()
        friendsCache = null
        listOf("recs", "moments", "live", "msgs").forEach { sub -> runCatching { deleteAll("friends/${f.id}/$sub") } }
        api.delete(tok, "friends/${f.id}")
    }

    /** Koleksiyondaki bütün belgeleri siler (sayfa sayfa; 100'den fazlası da gider). */
    private suspend fun deleteAll(collectionPath: String) {
        repeat(50) {
            val page = api.list(t(), collectionPath, 100)
            if (page.isEmpty()) return
            page.forEach { runCatching { api.delete(t(), it.path) } }
        }
    }

    /** Arkadaşla Mixtape: yeni bir Mixtape kurar ve kodunu arkadaşlığa yazar; arkadaş tek dokunuşla katılır. */
    suspend fun startMixtape(f: Friendship): String {
        f.mixtape?.let { code -> if (runCatching { app.blends.open(code) }.isSuccess) return code }
        val info = app.blends.create()
        api.update(t(), "friends/${f.id}", mapOf("mixtape" to info.code))
        return info.code
    }

    // ============================================================ öneriler ve anılar

    suspend fun recommend(f: Friendship, song: Song, note: String) {
        api.add(t(), "friends/${f.id}/recs", song.fields() + mapOf(
            "from" to uid(), "note" to note.take(200), "at" to CloudClock.now(),
        ))
        app.push.ping(f.id, f.other(uid()), Push.INBOX)
    }

    suspend fun shareMoment(f: Friendship, song: Song, positionMs: Long, note: String) {
        api.add(t(), "friends/${f.id}/moments", song.fields() + mapOf(
            "from" to uid(), "note" to note.take(300), "pos" to positionMs, "at" to CloudClock.now(),
        ))
        nudge(f.id)
    }

    private suspend fun items(f: Friendship, sub: String): List<SharedItem> =
        api.list(t(), "friends/${f.id}/$sub", 100).mapNotNull { d ->
            val song = d.song() ?: return@mapNotNull null
            SharedItem(d.id, d.str("from"), song, d.str("note"), d.long("pos"), d.long("at"))
        }.sortedByDescending { it.at }

    suspend fun recs(f: Friendship) = items(f, "recs")

    /** Yalnızca [since]'ten sonra eklenenler (bildirim kontrolü ucuz olsun). */
    private suspend fun itemsAfter(f: Friendship, sub: String, since: Long): List<SharedItem> =
        api.after(t(), "friends/${f.id}", sub, "at", since, 20).mapNotNull { d ->
            val song = d.song() ?: return@mapNotNull null
            SharedItem(d.id, d.str("from"), song, d.str("note"), d.long("pos"), d.long("at"))
        }
    suspend fun moments(f: Friendship) = items(f, "moments")

    suspend fun deleteItem(f: Friendship, sub: String, id: String) = api.delete(t(), "friends/${f.id}/$sub/$id")

    // ============================================================ birlikte dinleme (durum belgesi)

    suspend fun writeLive(pair: String, s: LiveState) {
        api.set(t(), "friends/$pair/live/state", (s.song?.fields() ?: emptyMap()) + mapOf(
            "host" to s.host, "pos" to s.positionMs, "playing" to s.playing, "at" to s.at,
            "speed" to s.speed.toDouble(), "semi" to s.semitones.toDouble(), "hh" to s.hearts.toLong(),
            "next" to s.next?.fields(), "v" to LIVE_PROTO,
        ))
    }

    suspend fun readLive(pair: String): LiveState? = api.get(t(), "friends/$pair/live/state")?.let { d ->
        LiveState(
            d.str("host"), d.song(), d.long("pos"), d.fields["playing"] == true, d.long("at"),
            speed = ((d.fields["speed"] as? Number)?.toFloat() ?: 1f).coerceIn(0.25f, 4f),
            semitones = ((d.fields["semi"] as? Number)?.toFloat() ?: 0f).coerceIn(-12f, 12f),
            hearts = (d.fields["hh"] as? Number)?.toInt() ?: 0,
            next = songOf(d.map("next")),
            proto = d.long("v").toInt(),
        )
    }

    suspend fun endLive(pair: String) {
        api.delete(t(), "friends/$pair/live/state")
        runCatching { api.delete(t(), "friends/$pair/live/invite") }
    }

    /** Davet (kimden, ne zaman). 30 dk'dan eskiyse yok sayılır. */
    data class Invite(val from: String, val name: String, val at: Long)

    suspend fun readInvite(pair: String): Invite? = api.get(t(), "friends/$pair/live/invite")?.let { d ->
        Invite(d.str("from"), d.str("name"), d.long("at")).takeIf { CloudClock.now() - it.at < 30 * 60_000 }
    }

    /** Dinleyenin dinletenin sırasına eklemek istediği şarkı. [next]: hemen sıradaki mi, sona mı. */
    @Immutable
    data class Ask(val song: Song, val at: Long, val next: Boolean)

    /**
     * Davet edilenin cevabı: "joined", "declined" ya da "left". [hearts]: bu oturumda gönderdiği kalp sayısı.
     * [asks]: sıraya eklenmesini istediği son şarkılar (belge her yazmada baştan yazıldığı için hep birlikte gider).
     */
    suspend fun writeGuest(pair: String, status: String, hearts: Int = 0, asks: List<Ask> = emptyList()) {
        api.set(t(), "friends/$pair/live/guest", mapOf(
            "uid" to uid(), "status" to status, "at" to CloudClock.now(), "gh" to hearts.toLong(),
            "asks" to asks.map { it.song.fields() + mapOf("at" to it.at, "next" to it.next) },
        ))
    }

    data class GuestState(val status: String, val at: Long, val hearts: Int, val asks: List<Ask> = emptyList())

    suspend fun readGuest(pair: String): GuestState? =
        api.get(t(), "friends/$pair/live/guest")?.let { d ->
            GuestState(
                d.str("status"), d.long("at"), (d.fields["gh"] as? Number)?.toInt() ?: 0,
                d.list("asks").mapNotNull { raw ->
                    @Suppress("UNCHECKED_CAST")
                    val m = raw as? Map<String, Any?> ?: return@mapNotNull null
                    songOf(m)?.let { Ask(it, m["at"] as? Long ?: 0L, m["next"] == true) }
                },
            )
        }

    // ---- "Bizim şarkımız": friends/{pair}/live/ours → şarkı + kim seçti (iki tarafta da aynı görünür)
    data class OurSong(val song: Song, val by: String, val at: Long)

    suspend fun ourSong(pair: String): OurSong? = api.get(t(), "friends/$pair/live/ours")?.let { d ->
        d.song()?.let { OurSong(it, d.str("by"), d.long("at")) }
    }

    suspend fun setOurSong(pair: String, song: Song) {
        api.set(t(), "friends/$pair/live/ours", song.fields() + mapOf("by" to uid(), "at" to CloudClock.now()))
        // Sohbette kısa bir bilgi satırı (sohbet teması gibi)
        runCatching {
            api.add(t(), "friends/$pair/msgs", mapOf("from" to uid(), "text" to "♥ Bizim şarkımız artık “${song.title.take(80)}”", "sys" to true, "at" to CloudClock.now()))
            nudge(pair)
        }
    }

    suspend fun clearOurSong(pair: String) = api.delete(t(), "friends/$pair/live/ours")

    // ---- anlık uyandırma kanalı (Push): friends/{pair}/live/push_{uid} → yalnızca bu arkadaş görebilir
    suspend fun writePushTopic(pair: String, topic: String) {
        api.set(t(), "friends/$pair/live/push_${uid()}", mapOf("topic" to topic, "at" to CloudClock.now()))
    }

    suspend fun readPushTopic(pair: String, friendUid: String): String? =
        api.get(t(), "friends/$pair/live/push_$friendUid")?.str("topic")?.ifBlank { null }

    /** Bu telefonun bildirim jetonu ([Fcm]). Aynı hesabın öteki telefonları korunur, [keepAfter]'dan eskiler düşer. */
    suspend fun writeDevice(pair: String, device: String, token: String, keepAfter: Long, max: Int) {
        val path = "friends/$pair/live/fcm_${uid()}"
        val old = api.get(t(), path)?.map("t").orEmpty().filter { (id, v) ->
            id != device && ((v as? Map<*, *>)?.get("at") as? Long ?: 0L) > keepAfter
        }.entries.sortedByDescending { ((it.value as? Map<*, *>)?.get("at") as? Long) ?: 0L }.take(max - 1).associate { it.key to it.value }
        val now = CloudClock.now()
        api.set(t(), path, mapOf("t" to old + (device to mapOf("k" to token, "at" to now)), "at" to now))
    }

    suspend fun clearGuest(pair: String) = api.delete(t(), "friends/$pair/live/guest")

    // ============================================================ davet ve gelen kutusu (bildirimler)

    /** "Seninle şarkı dinlemek istiyor" daveti. Arkadaşın telefonu bunu görünce bildirim gösterir. */
    suspend fun inviteToListen(f: Friendship) {
        val name = _me.value?.display ?: account.user.value?.name ?: "Arkadaşın"
        api.set(t(), "friends/${f.id}/live/invite", mapOf("from" to uid(), "name" to name, "at" to CloudClock.now()))
        // Arkadaşın uygulaması açıksa ya da müzik çalıyorsa bildirim anında düşsün
        app.push.ping(f.id, f.other(uid()), Push.INBOX)
    }

    @Immutable
    data class InboxItem(val key: String, val title: String, val text: String, val shortcut: String)

    /**
     * [since]'ten sonra gelen davetler, öneriler ve arkadaşlık istekleri.
     * Anlık sinyal Push (ntfy.sh) ile gelir; yedek olarak uygulama açıkken 2 dk'da bir, kapalıyken 15 dk'da bir bakılır.
     */
    suspend fun inbox(since: Long): List<InboxItem> {
        val me = uid()
        val out = mutableListOf<InboxItem>()
        val list = friendships()
        for (f in list) collect(f, me, since, out)
        return out
    }

    /** Yalnızca bu arkadaştan gelenler (FCM onun için uyandırdı). */
    suspend fun inboxFrom(friendUid: String, since: Long): List<InboxItem> {
        val f = friendship(friendUid) ?: return emptyList()
        return mutableListOf<InboxItem>().also { collect(f, uid(), since, it) }
    }

    private suspend fun collect(f: Friendship, me: String, since: Long, out: MutableList<InboxItem>) {
        val other = f.other(me)
        if (!f.accepted) {
            if (f.from != me && f.createdAt > since) {
                val p = runCatching { profile(other) }.getOrNull()
                out += InboxItem("req-${f.id}-${f.createdAt}", "Arkadaşlık isteği", "${p?.display ?: "Biri"} seni ADT Music'te eklemek istiyor.", "friends")
            }
            return
        }
        val name by lazy { profileCache[other]?.display ?: "Arkadaşın" }
        runCatching { profile(other) }
        runCatching { api.get(t(), "friends/${f.id}/live/invite") }.getOrNull()?.let { d ->
            val at = d.long("at")
            if (d.str("from") != me && at > since && at > inviteDismissedAt(f.id) && CloudClock.now() - at < 30 * 60_000) {
                out += InboxItem("inv-${f.id}-$at", "${d.str("name").ifBlank { name }} seninle şarkı dinlemek istiyor", "Katılmak için dokun.", "friend:$other")
            }
        }
        runCatching { itemsAfter(f, "recs", since) }.getOrDefault(emptyList()).filter { it.from != me }.forEach { r ->
            out += InboxItem("rec-${r.id}", "$name sana bir şarkı önerdi", "${r.song.title} · ${r.song.artist}" + (if (r.note.isNotBlank()) "\n“${r.note}”" else ""), "friend:$other")
        }
        // Beğendiğim bir şarkıya yorum yazdıysa
        runCatching { recentCommentsOf(other) }.getOrDefault(emptyList()).forEach { (song, c) ->
            val at = (c["at"] as? Long) ?: 0L
            if (at <= since) return@forEach
            val liked = runCatching { app.dao.song(song.id)?.likedAt != null }.getOrDefault(false)
            if (!liked) return@forEach
            val pos = (c["pos"] as? Long) ?: -1L
            val tag = if (pos >= 0) " (${pos / 60_000}:${"%02d".format((pos / 1000) % 60)})" else ""
            out += InboxItem("cmt-${song.id}-$at", "$name beğendiğin şarkıya yorum yazdı", "${song.title}$tag: “${c["t"]}”", "friend:$other")
        }
        // Sohbet ekranda açıkken bildirimi gerekmez; uygulama arka plana geçtiyse gerekir
        if (openChat != f.id || !foreground) {
            val (favs, newMsgs) = runCatching { messagesAfter(f.id, since) }.getOrDefault(emptyList()).filter { it.from != me && it.at > since }.partition { it.fav }
            // Favori tepkileri: arkadaş başına günde bir bildirim, kaç şarkıya bırakırsa bıraksın
            favs.lastOrNull()?.let { m ->
                out += InboxItem("fav-${f.id}-${m.at / 86_400_000L}", "$name favori şarkına tepki bıraktı", listOfNotNull(m.text.substringAfterLast(' ').takeIf { it in FAV_REACTIONS }, m.song?.title).joinToString(" "), "chat:$other")
            }
            // Sohbette okuduğum mesaj için sonradan bildirim düşmesin
            val unread = newMsgs.filter { it.at > lastSeen(f.id) }
            if (unread.isNotEmpty()) {
                val text = unread.takeLast(3).joinToString("\n") { m -> m.text.ifBlank { "🎵 ${m.song?.title ?: "Şarkı"}" } }
                out += InboxItem("msg-${unread.last().id}", name, text, "chat:$other")
            }
        }
        runCatching { itemsAfter(f, "moments", since) }.getOrDefault(emptyList()).filter { it.from != me }.take(1).forEach { m ->
            out += InboxItem("mom-${m.id}", "$name bir anı paylaştı", m.song.title + (if (m.note.isNotBlank()) " · “${m.note}”" else ""), "friend:$other")
        }
    }

    // ============================================================ arkadaş yorumları (şarkıya, saniyeli)
    // Her kullanıcının yorumları kendi profilinin altında: profiles/{uid}/songs/{songId} → comments[]
    // Yalnızca kendisi ve kabul edilmiş arkadaşları okuyabilir (firestore.rules).

    private var friendsCache: Pair<Long, List<String>>? = null

    /** Kabul edilmiş arkadaşların uid'leri (2 dk önbellek). */
    suspend fun friendUids(): List<String> {
        val now = CloudClock.now()
        friendsCache?.let { (at, list) -> if (now - at < 120_000) return list }
        val me = uid()
        val list = friendships().filter { it.accepted }.map { it.other(me) }
        friendsCache = now to list
        return list
    }

    @Suppress("UNCHECKED_CAST")
    private fun FirebaseApi.Doc.comments(): List<Map<String, Any?>> = list("comments").mapNotNull { it as? Map<String, Any?> }

    /** Kendi belgem okunamazsa (ağ hatası) fırlatır; arkadaşlarınki tek tek okunamazsa atlanır. */
    suspend fun songComments(songId: String): List<SongComment> {
        val me = uid()
        api.get(t(), "profiles/$me/songs/$songId") // bağlantı yoksa burada hata verir
        val people = listOf(me) + runCatching { friendUids() }.getOrDefault(emptyList())
        val out = java.util.Collections.synchronizedList(mutableListOf<SongComment>())
        kotlinx.coroutines.coroutineScope {
            people.forEach { u ->
                launch(Dispatchers.IO) {
                    val d = runCatching { api.get(t(), "profiles/$u/songs/$songId") }.getOrNull() ?: return@launch
                    val p = runCatching { profile(u) }.getOrNull()
                    d.comments().forEach { m ->
                        out += SongComment(
                            uid = u,
                            name = if (u == me) "Sen" else p?.display ?: "Arkadaşın",
                            avatar = p?.avatar,
                            text = m["t"] as? String ?: "",
                            positionMs = (m["pos"] as? Long) ?: -1L,
                            at = (m["at"] as? Long) ?: 0L,
                            mine = u == me,
                        )
                    }
                }
            }
        }
        return out.sortedWith(compareBy<SongComment> { if (it.positionMs < 0) Long.MAX_VALUE else it.positionMs }.thenBy { it.at })
    }

    /**
     * Yorum listesini güvenle değiştirir: okuma başarısızsa hiçbir şey yazılmaz (eski yorumlar silinmesin),
     * yazma "okuduğumdan beri değişmediyse" yapılır; aynı anda başka cihaz yazdıysa baştan okunur.
     */
    private suspend fun editComments(song: Song, change: (List<Map<String, Any?>>) -> List<Map<String, Any?>>) {
        val me = uid()
        val path = "profiles/$me/songs/${song.id}"
        repeat(3) {
            val doc = api.get(t(), path) // hata olursa fırlar → yazılmaz
            val next = change(doc?.comments() ?: emptyList())
            val fields = song.fields() + mapOf("comments" to next, "updatedAt" to CloudClock.now())
            try {
                when {
                    doc == null && next.isEmpty() -> Unit
                    doc == null -> api.create(t(), "profiles/$me/songs", song.id, fields)
                    next.isEmpty() -> api.delete(t(), path)
                    else -> api.update(t(), path, fields, updateTime = doc.updateTime)
                }
                return
            } catch (e: FirebaseApi.CloudException) {
                if (e.status != 409 && e.code != "FAILED_PRECONDITION" && e.code != "ABORTED" && e.code != "ALREADY_EXISTS") throw e
            }
        }
        throw FirebaseApi.CloudException("ABORTED", 409, "Aynı anda başka bir değişiklik oldu, tekrar dene.")
    }

    /** [positionMs] < 0 ise saniyesiz yorum. */
    suspend fun addComment(song: Song, text: String, positionMs: Long) {
        val c = mapOf("t" to text.trim().take(200), "pos" to positionMs, "at" to CloudClock.now())
        editComments(song) { (it + c).takeLast(30) }
        refreshNow(song.id)
    }

    suspend fun deleteComment(song: Song, at: Long) {
        editComments(song) { list -> list.filter { (it["at"] as? Long) != at } }
        refreshNow(song.id)
    }

    /** Arkadaşın son yorumladığı şarkılar (bildirim için). */
    suspend fun recentCommentsOf(friend: String, limit: Int = 5): List<Pair<Song, Map<String, Any?>>> =
        api.recent(t(), "profiles/$friend", "songs", "updatedAt", limit).mapNotNull { d ->
            val song = d.song() ?: return@mapNotNull null
            val last = d.comments().maxByOrNull { (it["at"] as? Long) ?: 0L } ?: return@mapNotNull null
            song to last
        }

    // ---- çalan şarkının arkadaş yorumları (oynatıcıdaki işaretler ve baloncuk için)

    private val _now = MutableStateFlow<Pair<String, List<SongComment>>?>(null)
    /** (şarkı kimliği, yorumlar) — yalnızca giriş yapılmışken ve arkadaş varsa dolar. */
    val nowComments: StateFlow<Pair<String, List<SongComment>>?> = _now.asStateFlow()
    private var watching = false

    private suspend fun refreshNow(songId: String) {
        if (app.player.state.value.current?.id != songId) return
        // Ağ hatasında eldekini koru (yorum işaretleri birden kaybolmasın)
        val list = runCatching { songComments(songId) }.getOrElse { return }
        // Bu arada şarkı değiştiyse eski sonucu yazma
        if (app.player.state.value.current?.id == songId) _now.value = songId to list
    }

    /** Çalan şarkı değişince yorumlarını getirir (bir kez başlatılır). */
    fun watchCurrentSong() {
        if (watching) return
        watching = true
        app.appScope.launch {
            var last: String? = null
            app.player.state.collect { st ->
                val id = st.current?.id
                if (id == last) return@collect
                last = id
                _now.value = null
                if (id == null || !account.signedIn) return@collect
                refreshNow(id)
            }
        }
    }

    // ============================================================ mesajlaşma

    private fun FirebaseApi.Doc.toChat() = ChatMessage(
        id, str("from"), str("text"), song(), long("at"),
        map("reactions").mapValues { it.value as? String ?: "" }.filterValues { it.isNotEmpty() },
        sys = fields["sys"] == true,
        replyId = str("replyId").ifBlank { null }, replyText = str("replyText"), replyFrom = str("replyFrom"),
        fav = fields["fav"] == true,
        duel = com.alideniz.adtmusic.core.Duel.from(fields["game"]), duelCovers = com.alideniz.adtmusic.core.Duel.covers(fields["game"]),
    )

    suspend fun messages(pair: String, limit: Int = 60): List<ChatMessage> =
        api.recent(t(), "friends/$pair", "msgs", "at", limit).map { it.toChat() }.sortedBy { it.at }

    /** Yalnızca [after]'dan yeni mesajlar (sohbet açıkken 3 sn'de bir; yeni mesaj yoksa 1 okuma). */
    suspend fun messagesAfter(pair: String, after: Long): List<ChatMessage> =
        api.after(t(), "friends/$pair", "msgs", "at", after, 50).map { it.toChat() }

    suspend fun sendMessage(pair: String, text: String, song: Song? = null, reply: ChatMessage? = null) {
        val quote = reply?.let {
            mapOf(
                "replyId" to it.id, "replyFrom" to it.from,
                "replyText" to (it.text.ifBlank { it.song?.let { s -> "🎵 ${s.title}" } ?: "" }).take(120),
            )
        } ?: emptyMap()
        api.add(t(), "friends/$pair/msgs", (song?.fields() ?: emptyMap()) + quote + mapOf(
            "from" to uid(), "text" to text.trim().take(500), "at" to CloudClock.now(),
        ))
        prefsSeen(pair, CloudClock.now())
        nudge(pair)
    }

    // ---- favori şarkıya tepki: sohbete şarkıyla birlikte düşer, aynı şarkıya bir kişiden bir tepki

    private val reactPrefs by lazy { app.context.getSharedPreferences("adt_fav_react", android.content.Context.MODE_PRIVATE) }
    private fun reactKey(pair: String, songId: String) = "${account.uid}|$pair|$songId"

    /** Arkadaşımın favorilerine bıraktığım tepkiler: şarkı kimliği → emoji. */
    fun favReactions(pair: String, songs: List<Song>): Map<String, String> =
        songs.mapNotNull { s -> reactPrefs.getString(reactKey(pair, s.id), null)?.let { s.id to it.substringBefore('|') } }.toMap()

    /** [emoji] null: geri al. Bir arkadaşa günde en çok [FAV_DAILY] yeni tepki; değiştirmek sayılmaz ve yeniden bildirim göndermez. */
    suspend fun reactToFav(f: Friendship, song: Song, emoji: String?) {
        val me = uid()
        val key = reactKey(f.id, song.id)
        val path = "friends/${f.id}/msgs/fav_${me}_${song.id}"
        val old = reactPrefs.getString(key, null)
        if (emoji == null) {
            api.delete(t(), path)
            reactPrefs.edit().remove(key).apply()
            return
        }
        val day = "n|$me|${f.id}|${System.currentTimeMillis() / 86_400_000L}"
        val used = reactPrefs.getInt(day, 0)
        if (old == null && used >= FAV_DAILY) throw FirebaseApi.CloudException("LIMIT", 429, "Bugünlük bu kadar tepki yeter, yarın devam edersin.")
        val at = old?.substringAfter('|')?.toLongOrNull() ?: CloudClock.now()
        api.set(t(), path, song.fields() + mapOf("from" to me, "text" to "Favori şarkın $emoji", "fav" to true, "at" to at))
        reactPrefs.edit().putString(key, "$emoji|$at").apply { if (old == null) putInt(day, used + 1) }.apply()
        if (old == null) app.push.ping(f.id, f.other(me), Push.INBOX)
    }

    // ---- tahmin yarışı

    /** Yarış daveti: oynadığım soruları ve puanımı sohbete bırakır. */
    suspend fun sendDuel(friendUid: String, d: com.alideniz.adtmusic.core.Duel, cover: (com.alideniz.adtmusic.core.GuessGame.Track) -> String?) {
        val me = uid()
        val pair = pairId(me, friendUid)
        val now = CloudClock.now()
        api.set(t(), "friends/$pair/msgs/oyun_${me}_$now", mapOf(
            "from" to me, "at" to now, "game" to d.toMap(cover),
            "text" to "Şarkı tahmininde yarışalım mı? ${d.total} sorudan ${d.correct} bildim, ${d.score} puan. Sıra sende!",
        ))
        prefsSeen(pair, now)
        app.push.ping(pair, friendUid, Push.INBOX)
    }

    /** Davete yanıt; belge adı davetten türediği için aynı yarışa ikinci puan yazılmaz. */
    suspend fun answerDuel(friendUid: String, d: com.alideniz.adtmusic.core.Duel) {
        val me = uid()
        val pair = pairId(me, friendUid)
        val now = CloudClock.now()
        try {
            api.create(t(), "friends/$pair/msgs", "${d.of}_y", mapOf(
                "from" to me, "at" to now, "game" to d.toMap { null },
                "text" to "Ben de oynadım: ${d.total} sorudan ${d.correct}, ${d.score} puan.",
            ))
        } catch (e: FirebaseApi.CloudException) {
            if (e.code != "ALREADY_EXISTS" && e.status != 409) throw e
            return
        }
        prefsSeen(pair, now)
        app.push.ping(pair, friendUid, Push.INBOX)
    }

    suspend fun message(pair: String, id: String): ChatMessage? = api.get(t(), "friends/$pair/msgs/$id")?.toChat()

    /** Kendi mesajını geri al (herkesten silinir). */
    suspend fun deleteMessage(pair: String, msgId: String) = api.delete(t(), "friends/$pair/msgs/$msgId")

    // ---- görüldü: friends/{pair}/live/seen_{uid} → at
    private val seenWritten = HashMap<String, Long>()

    /** Sohbet açıkken arkadaşın mesajını gördüğümü yazar (aynı değeri tekrar yazmaz). */
    suspend fun markSeen(pair: String, at: Long) {
        if (seenWritten[pair]?.let { it >= at } == true) return
        api.set(t(), "friends/$pair/live/seen_${uid()}", mapOf("at" to at))
        seenWritten[pair] = at
    }

    /** Arkadaşın sohbeti en son ne zamana kadar gördü (0: bilinmiyor). */
    suspend fun seenBy(pair: String, friendUid: String): Long =
        api.get(t(), "friends/$pair/live/seen_$friendUid")?.long("at") ?: 0L

    // ---- profil vitrini: en çok dinlenen 3 sanatçı
    private val vitrinPrefs by lazy { app.context.getSharedPreferences("adt_vitrin", android.content.Context.MODE_PRIVATE) }
    var showTop: Boolean
        get() = vitrinPrefs.getBoolean("show", true)
        set(v) { vitrinPrefs.edit().putBoolean("show", v).putLong("at", 0L).apply() }

    /**
     * Müzik özetini yeniler ([ProfileLive]: yalnızca arkadaşlar okur). Eski sürümlerin herkese açık profile yazdığı
     * ilk üç sanatçı da silinir: dinleme bilgisi arkadaş olmayana görünmesin.
     */
    suspend fun updateTopArtists(force: Boolean = false) {
        if (!account.signedIn) return
        val me = _me.value ?: ensureProfile()
        if (me.top.isNotEmpty() || !vitrinPrefs.getBoolean("moved_${me.uid}", false)) {
            api.update(t(), "profiles/${uid()}", mapOf("top" to emptyList<String>()), maskPaths = listOf("top"))
            setMe(me.copy(top = emptyList()).also { profileCache[it.uid] = it })
            vitrinPrefs.edit().putBoolean("moved_${me.uid}", true).apply()
        }
        app.live.publishStats(force)
    }

    /** Mesaja ifade bırak; aynı ifadeye tekrar basınca kaldırılır ([emoji] null). */
    suspend fun react(pair: String, msgId: String, emoji: String?) {
        val me = uid()
        api.update(
            t(), "friends/$pair/msgs/$msgId",
            if (emoji == null) emptyMap() else mapOf("reactions" to mapOf(me to emoji)),
            maskPaths = listOf("reactions.$me"),
        )
    }

    // ---- çevrimiçi durumu

    /** Uygulama ön plandayken 60 sn'de bir, arka plana geçerken bir kez "son görülme" yazılır. */
    suspend fun touchPresence(active: Boolean = true) {
        if (!account.signedIn) return
        val me = uid()
        if (_me.value == null) runCatching { ensureProfile() }
        // Durumunu gizlediysen hiçbir iz bırakma
        if (!showActivity) api.update(t(), "profiles/$me", mapOf("lastSeen" to 0L, "active" to false))
        else api.update(t(), "profiles/$me", mapOf("lastSeen" to CloudClock.now(), "active" to active))
    }

    @Volatile var foreground = false
    private var presenceStarted = false

    fun startPresence() {
        if (presenceStarted) return
        presenceStarted = true
        showActivity // tercihi oku (PresenceVisibility)
        app.appScope.launch {
            while (true) {
                if (foreground) {
                    runCatching { touchPresence() }
                    runCatching { updateTopArtists() }
                }
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    private val seenPrefs by lazy { app.context.getSharedPreferences("adt_chat_seen", android.content.Context.MODE_PRIVATE) }
    fun prefsSeen(pair: String, at: Long) = seenPrefs.edit().putLong(pair, at).apply()
    fun lastSeen(pair: String): Long = seenPrefs.getLong(pair, 0L)

    /** Bu davete cevap verildi (katıldı/reddetti/ayrıldı): kart ve bildirim bir daha çıkmasın. */
    fun dismissInvite(pair: String) = seenPrefs.edit().putLong("inv_$pair", CloudClock.now()).apply()
    fun inviteDismissedAt(pair: String): Long = seenPrefs.getLong("inv_$pair", 0L)

    /** Sohbet ekranı açıkken o sohbetin bildirimi gösterilmesin. */
    @Volatile var openChat: String? = null

    // ============================================================ Mixtape ortak listesi

    suspend fun sharedList(code: String): List<SharedItem> =
        api.list(t(), "blends/$code/shared", 200).mapNotNull { d ->
            val song = d.song() ?: return@mapNotNull null
            SharedItem(d.id, d.str("from"), song, "", 0, d.long("at"))
        }.sortedBy { it.at }

    suspend fun addToShared(code: String, song: Song) {
        // Aynı şarkı iki kez eklenmesin: belge kimliği şarkı kimliği
        api.set(t(), "blends/$code/shared/${song.id}", song.fields() + mapOf("from" to uid(), "at" to CloudClock.now()))
    }

    suspend fun removeFromShared(code: String, songId: String) = api.delete(t(), "blends/$code/shared/$songId")
}
