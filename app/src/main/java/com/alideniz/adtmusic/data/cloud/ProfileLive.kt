package com.alideniz.adtmusic.data.cloud

import android.content.Context
import androidx.compose.runtime.Immutable
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Insights
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.Social.Companion.fields
import com.alideniz.adtmusic.data.db.HistoryRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Calendar

/**
 * Son 30 günün özeti. Arkadaş yalnızca burada yazanı görür: süre, ilk üç sanatçı, en çok dinlenen vakit.
 * [artistKeys] ve [songKeys] benzerlik içindir ve özetlenmiş (hash) gider: arkadaş yalnızca kendisinde de olanı tanır,
 * ötekilerin ne olduğunu göremez.
 */
@Immutable
data class ListenStats(
    val minutes: Int = 0,
    /** Sanatçı ve o sanatçıyla geçen dakika, çoktan aza. */
    val artists: List<Pair<String, Int>> = emptyList(),
    /** [PARTS] içindeki sıra; belli değilse -1 */
    val part: Int = -1,
    val artistKeys: List<String> = emptyList(),
    val songKeys: List<String> = emptyList(),
) {
    /** Gösterilecek kadar dinleme var mı. */
    val hasSummary: Boolean get() = minutes >= MIN_MINUTES && artists.isNotEmpty()

    fun toCloud(): Map<String, Any?> = mapOf(
        "min" to minutes.toLong(), "part" to part.toLong(),
        "top" to artists.map { mapOf("n" to it.first, "m" to it.second.toLong()) },
        "ka" to artistKeys, "ks" to songKeys,
    )

    companion object {
        const val MIN_MINUTES = 10
        const val DAYS = 30
        val PARTS = listOf("sabah", "öğleden sonra", "akşam", "gece")

        fun fromCloud(f: Map<String, Any?>) = ListenStats(
            minutes = (f["min"] as? Long ?: 0L).coerceIn(0, DAYS * 1440L).toInt(),
            artists = (f["top"] as? List<*>).orEmpty().mapNotNull { x ->
                val m = x as? Map<*, *> ?: return@mapNotNull null
                val n = (m["n"] as? String)?.trim()?.take(80)?.ifBlank { null } ?: return@mapNotNull null
                n to (m["m"] as? Long ?: 0L).coerceIn(0, DAYS * 1440L).toInt()
            }.take(3),
            part = (f["part"] as? Long ?: -1L).toInt().takeIf { it in PARTS.indices } ?: -1,
            artistKeys = keys(f["ka"], 30), songKeys = keys(f["ks"], 50),
        )

        private fun keys(raw: Any?, max: Int) = (raw as? List<*>).orEmpty().filterIsInstance<String>().filter { it.length == 12 }.take(max)

        /** [rows]: son 30 günün dinlemeleri. */
        fun of(rows: List<HistoryRow>, artistKeys: List<String> = emptyList(), songKeys: List<String> = emptyList()): ListenStats {
            val heard = rows.filter { it.listenedMs > 0 }
            val byArtist = LinkedHashMap<String, Long>()
            val byPart = LongArray(PARTS.size)
            val cal = Calendar.getInstance()
            heard.forEach { r ->
                Insights.artistsOf(r.song.artist).firstOrNull()?.takeIf { it.isNotBlank() }?.let { byArtist[it] = (byArtist[it] ?: 0L) + r.listenedMs }
                cal.timeInMillis = r.playedAt
                byPart[when (cal.get(Calendar.HOUR_OF_DAY)) { in 6..11 -> 0; in 12..17 -> 1; in 18..23 -> 2; else -> 3 }] += r.listenedMs
            }
            val total = heard.sumOf { it.listenedMs }
            val best = byPart.indices.maxByOrNull { byPart[it] } ?: -1
            return ListenStats(
                minutes = (total / 60_000).toInt(),
                artists = byArtist.entries.sortedByDescending { it.value }.take(3).map { it.key.take(80) to (it.value / 60_000).toInt() },
                // Bir vakit gerçekten öne çıkıyorsa söylenir
                part = if (total >= 60 * 60_000L && byPart[best] * 10 >= total * 4) best else -1,
                artistKeys = artistKeys.take(30), songKeys = songKeys.take(50),
            )
        }

        fun hash(key: String): String =
            MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(6).joinToString("") { "%02x".format(it) }
    }
}

/** Arkadaşla benzerlik; yalnızca iki tarafta da yeterli dinleme varsa hesaplanır. */
@Immutable
data class TasteMatch(val percent: Int, val artists: List<String>, val songs: Int) {
    companion object {
        const val MIN_ARTISTS = 5
        const val MIN_SONGS = 10

        /** [names]: benim sanatçılarımın adları, [artistKeys] ile aynı sırada. */
        fun of(names: List<String>, artistKeys: List<String>, songKeys: List<String>, friend: ListenStats): TasteMatch? {
            if (minOf(artistKeys.size, friend.artistKeys.size) < MIN_ARTISTS || minOf(songKeys.size, friend.songKeys.size) < MIN_SONGS) return null
            val theirs = friend.artistKeys.toSet()
            return TasteMatch(
                Insights.likeness(artistKeys, songKeys, friend.artistKeys, friend.songKeys),
                artistKeys.indices.filter { artistKeys[it] in theirs }.mapNotNull { names.getOrNull(it) },
                (songKeys.toSet() intersect friend.songKeys.toSet()).size,
            )
        }
    }
}

/** Arkadaşın şu an çaldığı. [until] geçince kendiliğinden kalkar: uygulama kapansa da takılı kalmaz. */
@Immutable
data class NowPlaying(val song: Song, val from: Long, val until: Long) {
    fun alive(now: Long = CloudClock.now()) = now < until && from <= now + 60_000
    fun positionMs(now: Long = CloudClock.now()): Long = (now - from).coerceAtLeast(0)

    companion object {
        fun fromCloud(f: Map<String, Any?>): NowPlaying? {
            val s = ProfileCard.cloudSong(f) ?: return null
            val from = f["from"] as? Long ?: return null
            // Yanlış saatli bir telefon günlerce "çalıyor" göstermesin
            val until = (f["until"] as? Long ?: return null).coerceAtMost(from + 6 * 3_600_000L)
            return NowPlaying(s, from, until)
        }
    }
}

/**
 * Ne zaman yazılacağına karar verir; buluta giden yazma sayısını şarkı başına bire, duraklatınca bir silmeye indirir.
 * Hızlıca geçilen şarkılar hiç yazılmaz.
 */
class NowRule {
    sealed interface Act {
        data class Write(val song: Song, val from: Long, val until: Long) : Act
        data object Clear : Act
    }

    private var candidate: String? = null
    private var since = 0L
    private var stopped = 0L
    private var shown: String? = null
    private var until = 0L
    private var lastWrite = Long.MIN_VALUE / 2

    /** Arkadaşların şu an gördüğü bir şarkı var mı. */
    fun showing(now: Long) = shown != null && now < until

    fun tick(now: Long, song: Song?, playing: Boolean, posMs: Long, durMs: Long, allowed: Boolean): Act? {
        if (shown != null && now >= until) shown = null
        if (!allowed) return clear()
        if (!playing || song == null) {
            candidate = null
            if (stopped == 0L) stopped = now
            return if (now - stopped >= PAUSE_MS) clear() else null
        }
        stopped = 0L
        if (candidate != song.id) { candidate = song.id; since = now }
        if (shown == song.id || now - since < SETTLE_MS || now - lastWrite < GAP_MS) return null
        val left = if (durMs > 0) (durMs - posMs).coerceIn(0, 3 * 3_600_000L) else 4 * 60_000L
        shown = song.id; lastWrite = now; until = now + left + GRACE_MS
        return Act.Write(song, now - posMs.coerceAtLeast(0), until)
    }

    /** Yazma başarısız oldu: [GAP_MS] sonra yeniden denensin. */
    fun failed() { shown = null }

    private fun clear(): Act? = if (shown == null) null else { shown = null; Act.Clear }

    companion object {
        const val SETTLE_MS = 15_000L
        const val GAP_MS = 45_000L
        const val PAUSE_MS = 20_000L
        const val GRACE_MS = 25_000L
    }
}

/**
 * Profilin kendiliğinden güncellenen kısmı. İki belge, ikisi de `profiles/{uid}/songs/` altında:
 * firestore.rules bu yolu yalnızca sahibine yazdırır, sahibine ve kabul edilmiş arkadaşlarına okutur.
 * - `_simdi`: şu an çalan şarkı. Şarkı başına en çok bir yazma (bkz. [NowRule]), günde en çok [DAY_WRITES].
 * - `_ozet`: son 30 günün özeti. En çok 6 saatte bir ve yalnızca değiştiyse.
 * Hiç arkadaşı olmayan, gizli modda olan ya da kapatan kimse için hiçbir şey yazılmaz.
 */
class ProfileLive(private val app: AppContainer) {
    private val prefs by lazy { app.context.getSharedPreferences("adt_profile_live", Context.MODE_PRIVATE) }
    private val lock = Mutex()
    private val rule = NowRule()

    init {
        app.appScope.launch {
            while (true) {
                if (!rule.showing(CloudClock.now())) app.player.state.first { it.isPlaying }
                runCatching { tick() }
                delay(TICK_MS)
            }
        }
    }

    private val nowAllowed: Boolean
        get() = app.account.signedIn && app.cards.mine.value.showNow && app.social.showActivity && !app.settings.pauseHistory.value

    val statsAllowed: Boolean get() = app.cards.mine.value.showStats && app.social.showTop

    private suspend fun tick() {
        val s = app.player.state.value
        val song = s.current
        val act = rule.tick(CloudClock.now(), song, s.isPlaying, app.player.positionMs(), (song?.durationSec ?: 0L) * 1000, nowAllowed) ?: return
        val uid = app.account.uid ?: return
        try {
            when (act) {
                is NowRule.Act.Write -> {
                    if (!app.network.online.value || !hasFriends() || !spend()) { rule.failed(); return }
                    app.account.api.set(app.account.token(), nowPath(uid), act.song.fields().toMap() + mapOf("from" to act.from, "until" to act.until))
                }
                NowRule.Act.Clear -> app.account.api.delete(app.account.token(), nowPath(uid))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            rule.failed()
        }
    }

    /** Ayar kapatılınca beklemeden kaldırır. */
    suspend fun hideNow() {
        val uid = app.account.uid ?: return
        rule.failed()
        app.account.api.delete(app.account.token(), nowPath(uid))
    }

    /** Arkadaş listesi her şarkıda okunmasın: sonuç 6 saat, arkadaş yoksa 1 saat saklanır. */
    private suspend fun hasFriends(): Boolean {
        val uid = app.account.uid ?: return false
        val now = System.currentTimeMillis()
        val had = prefs.getBoolean("f_$uid", false)
        if (now - prefs.getLong("fa_$uid", 0L) < (if (had) 6 else 1) * 3_600_000L) return had
        val has = app.social.friendUids().isNotEmpty()
        prefs.edit().putBoolean("f_$uid", has).putLong("fa_$uid", now).apply()
        return has
    }

    private fun spend(): Boolean {
        val day = System.currentTimeMillis() / 86_400_000L
        val n = if (prefs.getLong("day", 0L) == day) prefs.getInt("n", 0) else 0
        if (n >= DAY_WRITES) return false
        prefs.edit().putLong("day", day).putInt("n", n + 1).apply()
        return true
    }

    /** Kendi özetim; telefondaki geçmişten hesaplanır. */
    suspend fun myStats(): ListenStats = withContext(Dispatchers.IO) {
        val (a, s) = Insights.likenessKeys(Insights.myProfile(app.dao, ""))
        ListenStats.of(app.dao.historySince(System.currentTimeMillis() - ListenStats.DAYS * 86_400_000L), a.map(ListenStats::hash), s.map(ListenStats::hash))
    }

    /** Özeti arkadaşlara yazar ya da kapalıysa kaldırır. */
    suspend fun publishStats(force: Boolean = false) = lock.withLock {
        val uid = app.account.uid ?: return@withLock
        val there = prefs.getString("s_$uid", null)
        if (!statsAllowed) {
            if (there != "") { app.account.api.delete(app.account.token(), statsPath(uid)); prefs.edit().putString("s_$uid", "").remove("sa_$uid").apply() }
            return@withLock
        }
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("sa_$uid", 0L) < STATS_TTL) return@withLock
        if (!hasFriends()) return@withLock
        val s = myStats()
        val sign = s.hashCode().toString()
        if (s.artistKeys.isNotEmpty() && sign != there) app.account.api.set(app.account.token(), statsPath(uid), s.toCloud())
        prefs.edit().putString("s_$uid", sign).putLong("sa_$uid", now).apply()
    }

    suspend fun statsOf(friendUid: String): ListenStats? =
        app.account.api.get(app.account.token(), statsPath(friendUid))?.let { ListenStats.fromCloud(it.fields) }

    suspend fun nowOf(friendUid: String): NowPlaying? =
        app.account.api.get(app.account.token(), nowPath(friendUid))?.let { NowPlaying.fromCloud(it.fields) }?.takeIf { it.alive() }

    suspend fun matchWith(friend: ListenStats): TasteMatch? = withContext(Dispatchers.IO) {
        val p = Insights.myProfile(app.dao, "")
        val (a, s) = Insights.likenessKeys(p)
        // Anahtarın görünen adı: aynı sırayla, aynı ayıklamayla
        val names = p.artists.flatMap(Insights::artistsOf).distinctBy { Insights.mainArtistKey(it) }.associateBy { Insights.mainArtistKey(it) }
        TasteMatch.of(a.map { names[it] ?: it }, a.map(ListenStats::hash), s.map(ListenStats::hash), friend)
    }

    companion object {
        private const val TICK_MS = 5_000L
        private const val STATS_TTL = 6 * 3_600_000L
        private const val DAY_WRITES = 250
        fun nowPath(uid: String) = "profiles/$uid/songs/_simdi"
        fun statsPath(uid: String) = "profiles/$uid/songs/_ozet"
    }
}
