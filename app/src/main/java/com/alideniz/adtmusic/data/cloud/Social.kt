package com.alideniz.adtmusic.data.cloud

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
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/** Herkese görünen profil: ad, kullanıcı adı ve küçük profil resmi. */
@Immutable
data class Profile(val uid: String, val name: String, val username: String, val avatar: String?) {
    val display: String get() = name.ifBlank { "@$username" }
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

/** Birlikte dinleme durumu: dinletenin o an çaldığı şarkı ve konumu. */
@Immutable
data class LiveState(val host: String, val song: Song?, val positionMs: Long, val playing: Boolean, val at: Long) {
    val alive: Boolean get() = System.currentTimeMillis() - at < 45_000
    fun expectedPosition(now: Long = System.currentTimeMillis()): Long =
        if (playing) positionMs + (now - at).coerceAtLeast(0) else positionMs
}

/**
 * Arkadaşlık, öneriler, ortak anılar, birlikte dinleme ve Mixtape ortak listesi.
 * Hepsi Firestore'da; sunucu yok. Kurallar: firestore.rules.
 */
class Social(private val app: AppContainer) {

    private val account get() = app.account
    private val api get() = account.api
    private val profileCache = ConcurrentHashMap<String, Profile>()

    private val _me = MutableStateFlow<Profile?>(null)
    val me: StateFlow<Profile?> = _me.asStateFlow()

    private fun uid(): String = account.uid ?: throw FirebaseApi.CloudException("NOT_SIGNED_IN", 401, "Önce giriş yap.")
    private suspend fun t() = account.token()

    companion object {
        fun pairId(a: String, b: String) = if (a < b) "${a}_$b" else "${b}_$a"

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

        private fun Song.fields(): Map<String, Any?> = mapOf(
            "songId" to id, "title" to title, "artist" to artist,
            "thumb" to (thumbnail ?: ""), "duration" to durationSec,
        )

        private fun FirebaseApi.Doc.song(): Song? {
            val id = str("songId").ifBlank { return null }
            return Song(id, str("title"), str("artist"), str("thumb").ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" }, long("duration").takeIf { it > 0 } ?: -1)
        }
    }

    private fun FirebaseApi.Doc.toProfile() = Profile(id, str("name"), str("username"), str("avatar").ifBlank { null })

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
            val fixed = if (p.username.isBlank()) claimFresh(p.name) else p
            profileCache[uid] = fixed; _me.value = fixed
            return fixed
        }
        val name = account.user.value?.name?.ifBlank { null } ?: "ADT dinleyicisi"
        return claimFresh(name)
    }

    private suspend fun claimFresh(name: String): Profile {
        val base = cleanUsername(name).ifBlank { "dinleyici" }.take(14)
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
        api.set(t(), "profiles/$uid", mapOf(
            "name" to name, "username" to username, "avatar" to (avatar ?: ""), "updatedAt" to System.currentTimeMillis(),
        ))
        return Profile(uid, name, username, avatar).also { profileCache[uid] = it; _me.value = it }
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
        return api.get(t(), "profiles/$uid")?.toProfile()?.also { profileCache[uid] = it }
    }

    suspend fun findByUsername(raw: String): Profile? {
        val u = cleanUsername(raw.removePrefix("@"))
        if (u.isBlank()) return null
        val owner = api.get(t(), "usernames/$u")?.str("uid") ?: return null
        return profile(owner, fresh = true)
    }

    /** Hesap silinirken: profil ve kullanıcı adı. */
    suspend fun deleteProfile() {
        val uid = uid()
        val p = runCatching { api.get(t(), "profiles/$uid")?.toProfile() }.getOrNull()
        runCatching { friendships().forEach { api.delete(t(), "friends/${it.id}") } }
        p?.username?.takeIf { it.isNotBlank() }?.let { runCatching { api.delete(t(), "usernames/$it") } }
        runCatching { api.delete(t(), "profiles/$uid") }
        _me.value = null
    }

    fun clear() { _me.value = null; profileCache.clear() }

    // ============================================================ arkadaşlık

    suspend fun friendships(): List<Friendship> =
        api.arrayContains(t(), "friends", "members", uid()).map { it.toFriendship() }.sortedByDescending { it.createdAt }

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
        return api.create(t(), "friends", id, mapOf(
            "members" to members, "from" to me, "status" to "pending", "createdAt" to System.currentTimeMillis(),
        )).toFriendship()
    }

    suspend fun accept(f: Friendship): Friendship =
        api.update(t(), "friends/${f.id}", mapOf("status" to "accepted")).toFriendship()

    /** İsteği reddet / iptal et ya da arkadaşlıktan çıkar. Öneriler ve anılar da silinir. */
    suspend fun remove(f: Friendship) {
        val tok = t()
        listOf("recs", "moments", "live", "listen").forEach { sub ->
            runCatching { api.list(tok, "friends/${f.id}/$sub", 100).forEach { api.delete(tok, it.path) } }
        }
        api.delete(tok, "friends/${f.id}")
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
            "from" to uid(), "note" to note.take(200), "at" to System.currentTimeMillis(),
        ))
    }

    suspend fun shareMoment(f: Friendship, song: Song, positionMs: Long, note: String) {
        api.add(t(), "friends/${f.id}/moments", song.fields() + mapOf(
            "from" to uid(), "note" to note.take(300), "pos" to positionMs, "at" to System.currentTimeMillis(),
        ))
    }

    private suspend fun items(f: Friendship, sub: String): List<SharedItem> =
        api.list(t(), "friends/${f.id}/$sub", 100).mapNotNull { d ->
            val song = d.song() ?: return@mapNotNull null
            SharedItem(d.id, d.str("from"), song, d.str("note"), d.long("pos"), d.long("at"))
        }.sortedByDescending { it.at }

    suspend fun recs(f: Friendship) = items(f, "recs")
    suspend fun moments(f: Friendship) = items(f, "moments")

    suspend fun deleteItem(f: Friendship, sub: String, id: String) = api.delete(t(), "friends/${f.id}/$sub/$id")

    // ============================================================ birlikte dinleme (durum belgesi)

    suspend fun writeLive(pair: String, s: LiveState) {
        api.set(t(), "friends/$pair/live/state", (s.song?.fields() ?: emptyMap()) + mapOf(
            "host" to s.host, "pos" to s.positionMs, "playing" to s.playing, "at" to s.at,
        ))
    }

    suspend fun readLive(pair: String): LiveState? = api.get(t(), "friends/$pair/live/state")?.let { d ->
        LiveState(d.str("host"), d.song(), d.long("pos"), d.fields["playing"] == true, d.long("at"))
    }

    suspend fun endLive(pair: String) = api.delete(t(), "friends/$pair/live/state")

    // ============================================================ davet ve gelen kutusu (bildirimler)

    /** "Seninle şarkı dinlemek istiyor" daveti. Arkadaşın telefonu bunu görünce bildirim gösterir. */
    suspend fun inviteToListen(f: Friendship) {
        val name = _me.value?.display ?: account.user.value?.name ?: "Arkadaşın"
        api.set(t(), "friends/${f.id}/live/invite", mapOf("from" to uid(), "name" to name, "at" to System.currentTimeMillis()))
    }

    @Immutable
    data class InboxItem(val key: String, val title: String, val text: String, val shortcut: String)

    /**
     * [since]'ten sonra gelen davetler, öneriler ve arkadaşlık istekleri.
     * Sunucu olmadığı için anlık push yok: uygulama açıkken 45 sn'de bir, kapalıyken 15 dk'da bir bakılır.
     */
    suspend fun inbox(since: Long): List<InboxItem> {
        val me = uid()
        val out = mutableListOf<InboxItem>()
        val list = friendships()
        for (f in list) {
            val other = f.other(me)
            if (!f.accepted) {
                if (f.from != me && f.createdAt > since) {
                    val p = runCatching { profile(other) }.getOrNull()
                    out += InboxItem("req-${f.id}", "Arkadaşlık isteği", "${p?.display ?: "Biri"} seni ADT Music'te eklemek istiyor.", "friends")
                }
                continue
            }
            val name by lazy { profileCache[other]?.display ?: "Arkadaşın" }
            runCatching { profile(other) }
            runCatching { api.get(t(), "friends/${f.id}/live/invite") }.getOrNull()?.let { d ->
                val at = d.long("at")
                if (d.str("from") != me && at > since && System.currentTimeMillis() - at < 30 * 60_000) {
                    out += InboxItem("inv-${f.id}", "${d.str("name").ifBlank { name }} seninle şarkı dinlemek istiyor", "Katılmak için dokun.", "friend:$other")
                }
            }
            runCatching { recs(f) }.getOrDefault(emptyList()).filter { it.from != me && it.at > since }.forEach { r ->
                out += InboxItem("rec-${r.id}", "$name sana bir şarkı önerdi", "${r.song.title} · ${r.song.artist}" + (if (r.note.isNotBlank()) "\n“${r.note}”" else ""), "friend:$other")
            }
            runCatching { moments(f) }.getOrDefault(emptyList()).filter { it.from != me && it.at > since }.take(1).forEach { m ->
                out += InboxItem("mom-${m.id}", "$name bir anı paylaştı", m.song.title + (if (m.note.isNotBlank()) " · “${m.note}”" else ""), "friend:$other")
            }
        }
        return out
    }

    // ============================================================ Mixtape ortak listesi

    suspend fun sharedList(code: String): List<SharedItem> =
        api.list(t(), "blends/$code/shared", 200).mapNotNull { d ->
            val song = d.song() ?: return@mapNotNull null
            SharedItem(d.id, d.str("from"), song, "", 0, d.long("at"))
        }.sortedBy { it.at }

    suspend fun addToShared(code: String, song: Song) {
        // Aynı şarkı iki kez eklenmesin: belge kimliği şarkı kimliği
        api.set(t(), "blends/$code/shared/${song.id}", song.fields() + mapOf("from" to uid(), "at" to System.currentTimeMillis()))
    }

    suspend fun removeFromShared(code: String, songId: String) = api.delete(t(), "blends/$code/shared/$songId")
}
