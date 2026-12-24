package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.platform.Context
import com.alideniz.adtmusic.platform.getSharedPreferences
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.core.MixOrder
import com.alideniz.adtmusic.data.Compatibility
import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.TasteProfile
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Calendar
import kotlin.random.Random

@Immutable
data class BlendInfo(
    val code: String,
    val owner: String,
    val members: List<String>,
    val names: Map<String, String>,
    val createdAt: Long,
) {
    val full: Boolean get() = members.size >= 2
    fun friendOf(me: String): String? = members.firstOrNull { it != me }
    fun nameOf(uid: String?): String = names[uid]?.ifBlank { null } ?: "Arkadaşın"
}

/** Blend listesindeki bir şarkı ve kimin zevkinden geldiği. */
@Immutable
data class BlendTrack(val song: Song, val from: Set<String>)

@Immutable
data class BlendView(
    val info: BlendInfo,
    val friendName: String,
    val tracks: List<BlendTrack>,
    val match: Compatibility?,
)

/**
 * Blend (Spotify tarzı): biri davet linki paylaşır, arkadaşı dokununca katılır,
 * ikisinin zevkinden ortak bir liste oluşur ve her gün tazelenir.
 *
 * Sunucu yok: her üye kendi "zevk özetini" (en çok dinlediği 25 şarkı + 15 sanatçı)
 * Firestore'daki blend belgesine yazar; liste iki telefonda da aynı kurala göre,
 * aynı günlük tohumla hesaplanır, yani ikisi de aynı listeyi görür.
 */
class Blends(context: Context, private val app: AppContainer) {

    private val account get() = app.account
    private val api get() = account.api
    private val prefs = context.getSharedPreferences("adt_blends", Context.MODE_PRIVATE)

    /** Giriş yapılmadan açılan davet linki; giriş yapılınca otomatik katılınır. */
    val pendingInvite = MutableStateFlow<String?>(null)

    companion object {
        /**
         * Ortak şarkılar başta, sonra sırayla bir senden bir ondan; aynı sanatçı arka arkaya gelmez.
         * Birinin çok sevdiği ve öbürünün de tanıdığı sanatçılar daha çok öne çıkar. Aynı şarkının klibi ile
         * albüm kaydı tek şarkı sayılır. Liste her gün değişir ama o gün iki üye için de aynıdır.
         */
        fun mix(code: String, day: String, a: Pair<String, TasteProfile>, b: Pair<String, TasteProfile>): List<BlendTrack> {
            val seed = "$code-$day".hashCode()
            val aKeys = a.second.songs.map(Insights::songKey).toSet()
            val bKeys = b.second.songs.map(Insights::songKey).toSet()
            val aArtists = Insights.artistKeys(a.second)
            val bArtists = Insights.artistKeys(b.second)
            fun List<Song>.daily(salt: Int, known: Set<String>) =
                MixOrder.daily(this, seed + salt, Insights::songKey) { Insights.mainArtistKey(it.artist) in known }
            val common = a.second.songs.filter { Insights.songKey(it) in bKeys }.daily(2, emptySet())
            val aOnly = a.second.songs.filter { Insights.songKey(it) !in bKeys }.daily(0, bArtists)
            val bOnly = b.second.songs.filter { Insights.songKey(it) !in aKeys }.daily(1, aArtists)
            val out = common.map { BlendTrack(it, setOf(a.first, b.first)) }.toMutableList()
            for (i in 0 until maxOf(aOnly.size, bOnly.size)) {
                aOnly.getOrNull(i)?.let { out += BlendTrack(it, setOf(a.first)) }
                bOnly.getOrNull(i)?.let { out += BlendTrack(it, setOf(b.first)) }
            }
            return MixOrder.spread(out.distinctBy { Insights.songKey(it.song) }.take(50)) { Insights.mainArtistKey(it.song.artist) }
        }

        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        /** WhatsApp vb. yalnızca https linkleri tıklanabilir yapar; sayfa uygulamayı açar ya da indirtir. */
        const val LINK_PREFIX = "https://alideniz.me/mixtape/?k="

        /** Metnin içinden blend kodunu çıkarır (link, "Kod: X7K2P9" ya da yalnızca kod). */
        fun codeOf(text: String): String? {
            val t = text.trim()
            Regex("(?:blend/|[?&]k=)([A-Za-z0-9]{6})").find(t)?.let { return it.groupValues[1].uppercase() }
            // Metnin içinde tek başına duran 6 karakterlik kod ("Kod: X7K2P9", "katıl: x7k2p9")
            val up = t.uppercase()
            Regex("(?<![A-Z0-9])([A-HJ-NP-Z2-9]{6})(?![A-Z0-9])").findAll(up).lastOrNull()?.let { return it.groupValues[1] }
            val clean = up.filter { it.isLetterOrDigit() }
            return clean.takeIf { it.length == 6 && it.all { ch -> ch in ALPHABET } }
        }

        fun inviteText(code: String, name: String) =
            "${name.ifBlank { "Bir arkadaşın" }} seni ADT Music'te Mixtape'e davet ediyor: ikinizin zevkinden ortak bir liste.\n\n" +
                "Katılmak için dokun: $LINK_PREFIX$code\n" +
                "ya da Kütüphane → Mixtape → Koda katıl: $code"
    }

    private fun newCode() = (1..6).map { ALPHABET[Random.nextInt(ALPHABET.length)] }.joinToString("")

    private fun me(): String = account.uid ?: throw FirebaseApi.CloudException("NOT_SIGNED_IN", 401, "Mixtape için önce giriş yap.")
    private fun myName(): String = account.user.value?.name?.ifBlank { null } ?: app.settings.profileName.value.ifBlank { "ADT dinleyicisi" }

    // ------------------------------------------------------------ yerel kod listesi (yedek)

    private fun localCodes(): Set<String> = prefs.getStringSet("codes_${account.uid}", emptySet()) ?: emptySet()
    private fun rememberCode(code: String) = prefs.edit().putStringSet("codes_${account.uid}", localCodes() + code).apply()
    private fun forget(code: String) = prefs.edit().putStringSet("codes_${account.uid}", localCodes() - code).apply()

    private fun FirebaseApi.Doc.toInfo(): BlendInfo = BlendInfo(
        code = id,
        owner = str("owner"),
        members = list("members").filterIsInstance<String>(),
        names = map("names").mapValues { it.value as? String ?: "" },
        createdAt = long("createdAt"),
    )

    // ------------------------------------------------------------ zevk özeti

    private suspend fun myTaste(): TasteProfile = Insights.myProfile(app.dao, myName())

    private suspend fun uploadTaste(code: String, taste: TasteProfile? = null) {
        val t = taste ?: myTaste()
        api.set(
            account.token(), "blends/$code/taste/${me()}",
            mapOf("name" to t.name, "mix" to Insights.encode(t), "updatedAt" to System.currentTimeMillis()),
        )
    }

    /** Dinledikçe değişen zevk özetini üyesi olunan tüm blend'lere yazar (açılışta, en fazla 6 saatte bir). */
    suspend fun refreshMyTaste(force: Boolean = true) {
        if (!account.signedIn) return
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("taste_at", 0L) < 6 * 3600_000L) return
        val list = mine()
        if (list.isEmpty()) return
        val taste = myTaste()
        list.forEach { runCatching { uploadTaste(it.code, taste) } }
        // Ad değiştiyse blend belgesindeki adı da güncelle
        list.filter { it.names[me()] != taste.name }.forEach { b ->
            runCatching { api.update(account.token(), "blends/${b.code}", mapOf("names" to b.names + (me() to taste.name))) }
        }
        prefs.edit().putLong("taste_at", now).apply()
    }

    // ------------------------------------------------------------ oluştur / katıl / ayrıl

    suspend fun create(): BlendInfo {
        val uid = me()
        repeat(4) {
            val code = newCode()
            try {
                val doc = api.create(
                    account.token(), "blends", code,
                    mapOf(
                        "owner" to uid,
                        "members" to listOf(uid),
                        "names" to mapOf(uid to myName()),
                        "createdAt" to System.currentTimeMillis(),
                    ),
                )
                rememberCode(code)
                runCatching { uploadTaste(code) }
                return doc.toInfo()
            } catch (e: FirebaseApi.CloudException) {
                if (e.status != 409) throw e // kod çakıştı: yenisini dene
            }
        }
        throw FirebaseApi.CloudException("ALREADY_EXISTS", 409, "Davet oluşturulamadı, tekrar dene.")
    }

    suspend fun join(rawCode: String): BlendInfo {
        val code = codeOf(rawCode) ?: throw FirebaseApi.CloudException("BAD_CODE", 400, "Kod 6 karakter olmalı (ör. X7K2P9).")
        val uid = me()
        repeat(3) {
            val doc = api.get(account.token(), "blends/$code")
                ?: throw FirebaseApi.CloudException("NOT_FOUND", 404, "Bu kodla bir Mixtape bulunamadı. Arkadaşın silmiş olabilir.")
            val info = doc.toInfo()
            if (uid in info.members) {
                rememberCode(code)
                runCatching { uploadTaste(code) }
                return info
            }
            if (info.full) throw FirebaseApi.CloudException("FULL", 409, "Bu Mixtape dolu: zaten iki kişi var.")
            try {
                val updated = api.update(
                    account.token(), "blends/$code",
                    mapOf("members" to info.members + uid, "names" to info.names + (uid to myName())),
                    updateTime = doc.updateTime,
                )
                rememberCode(code)
                runCatching { uploadTaste(code) }
                return updated.toInfo()
            } catch (e: FirebaseApi.CloudException) {
                // Aynı anda biri daha katıldıysa baştan oku
                if (e.code != "FAILED_PRECONDITION" && e.code != "ABORTED" && e.status != 409) throw e
            }
        }
        throw FirebaseApi.CloudException("ABORTED", 409, "Katılınamadı, tekrar dene.")
    }

    /** Blend'den ayrıl: iki kişilik olduğu için blend herkes için silinir (Spotify'daki gibi). */
    suspend fun leave(code: String) {
        val t = account.token()
        runCatching { api.list(t, "blends/$code/taste").forEach { api.delete(t, it.path) } }
        runCatching { api.list(t, "blends/$code/shared", 200).forEach { api.delete(t, it.path) } }
        api.delete(t, "blends/$code")
        forget(code)
    }

    suspend fun leaveAll() {
        mine().forEach { runCatching { leave(it.code) } }
    }

    /** Üyesi olduğum blend'ler (en yeni önce). */
    suspend fun mine(): List<BlendInfo> {
        val uid = me()
        val t = account.token()
        val query = runCatching { api.arrayContains(t, "blends", "members", uid).map { it.toInfo() } }
        // Bağlantı yoksa hatayı göster; yerel kodları silme (çevrimdışıyken "Henüz yok" görünmesin)
        if (query.exceptionOrNull() is java.io.IOException) throw query.exceptionOrNull()!!
        val found = query.getOrDefault(emptyList())
        val missing = localCodes() - found.map { it.code }.toSet()
        val extra = missing.mapNotNull { code ->
            val r = runCatching { api.get(t, "blends/$code") }
            val d = r.getOrNull()
            when {
                r.isFailure -> null // ağ hatası: yerel kaydı koru
                d == null -> { forget(code); null } // gerçekten silinmiş
                else -> d.toInfo().takeIf { uid in it.members }
            }
        }
        val all = (found + extra).distinctBy { it.code }.sortedByDescending { it.createdAt }
        prefs.edit().putStringSet("codes_$uid", all.map { it.code }.toSet()).apply()
        return all
    }

    // ------------------------------------------------------------ liste

    suspend fun open(code: String): BlendView {
        val uid = me()
        val t = account.token()
        val info = api.get(t, "blends/$code")?.toInfo()
            ?: throw FirebaseApi.CloudException("NOT_FOUND", 404, "Bu Mixtape artık yok.")
        if (uid !in info.members) throw FirebaseApi.CloudException("PERMISSION_DENIED", 403, "Bu Mixtape'in üyesi değilsin.")
        // Kendi özetimi tazele ki arkadaşım güncel listemi görsün
        runCatching { uploadTaste(code) }
        val friend = info.friendOf(uid)
        if (friend == null) return BlendView(info, "", emptyList(), null)

        val tastes = api.list(t, "blends/$code/taste").associate { d -> d.id to Insights.decode(d.str("mix")) }
        val mine = tastes[uid] ?: myTaste()
        val theirs = tastes[friend]
        val friendName = theirs?.name?.ifBlank { null } ?: info.nameOf(friend)
        if (theirs == null) return BlendView(info, friendName, emptyList(), null)

        // Sıra iki telefonda da aynı olsun: üyeleri kimliğe göre diz
        val (aId, bId) = listOf(uid, friend).sorted().let { it[0] to it[1] }
        val a = if (aId == uid) mine else theirs
        val b = if (bId == uid) mine else theirs
        val tracks = mix(code, dayKey(), aId to a, bId to b)

        val m1 = Insights.compare(mine, theirs)
        val m2 = Insights.compare(theirs, mine)
        val pct = if (m1.percent < 0 || m2.percent < 0) -1 else (m1.percent + m2.percent) / 2
        val match = m1.copy(percent = pct, label = Insights.labelFor(pct), friendName = friendName)
        return BlendView(info, friendName, tracks, match)
    }

    /** İki telefonda aynı gün sayılsın diye UTC'ye göre (saat dilimi farkı sırayı bozmasın). */
    private fun dayKey(): String {
        val c = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        return "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
    }
}
