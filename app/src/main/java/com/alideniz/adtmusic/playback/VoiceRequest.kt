package com.alideniz.adtmusic.playback

import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.data.Mixes
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.foldForSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Sesle istenen: kütüphanedeki bir raf, bir liste, eldeki şarkılar ya da YouTube'da aranacak bir şey. */
internal sealed interface VoicePlan {
    /** "Müzik çal": ne olduğu söylenmedi. */
    data object Anything : VoicePlan
    data object Liked : VoicePlan
    data object Downloads : VoicePlan
    data object Recent : VoicePlan
    data class Playlist(val index: Int) : VoicePlan
    data class Songs(val songs: List<Song>) : VoicePlan
    /** [loose]: kütüphanede tam emin olunamayan eşleşmeler; internet yoksa onlar çalınır. */
    data class Web(val query: String, val loose: List<Song>) : VoicePlan
}

private val COMMAND_WORDS = setOf("cal", "calar", "oynat", "ac", "baslat", "play")
private val LIST_WORDS = setOf("liste", "listesi", "listesini", "listemi", "listem", "calma", "sarki", "sarkisi", "sarkisini", "albumu", "albumunu", "lutfen", "bana")

/** Söylenen sözü kütüphaneyle eşler. Ağ kullanmaz. */
internal fun voicePlan(spoken: String, playlists: List<String>, library: List<Song>): VoicePlan {
    val raw = foldForSearch(spoken).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    // "… çal" sondaki komut sözüdür; başta "play …" olabilir. Tek kelimeyse adın kendisi olabilir ("Aç")
    val words = raw.let { if (it.size > 1 && it.last() in COMMAND_WORDS) it.dropLast(1) else it }
        .let { if (it.size > 1 && it.first() == "play") it.drop(1) else it }
    val core = words.filter { it !in LIST_WORDS }
    if (words.isEmpty() || words == listOf("muzik") || words == listOf("sarki") || (words.size == 1 && words[0] == "cal")) return VoicePlan.Anything

    when (core.joinToString(" ")) {
        "begenilenler", "begenilenleri", "begendiklerim", "begendiklerimi", "favoriler", "favorilerim", "favorilerimi" -> return VoicePlan.Liked
        "indirilenler", "indirilenleri", "indirdiklerim", "indirdiklerimi" -> return VoicePlan.Downloads
        "son dinlenenler", "son dinlenenleri", "son dinlediklerim", "son dinlediklerimi" -> return VoicePlan.Recent
    }

    fun wordsOf(s: String) = foldForSearch(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    val saidList = words.any { it.startsWith("liste") }
    // Türkçe ekler: "Spor'u", "günlük karışımı" da aynı listedir
    fun same(said: List<String>, name: List<String>) = said.size == name.size &&
        said.zip(name).all { (s, n) -> s == n || (n.length >= 3 && s.startsWith(n) && s.length - n.length <= 2) }
    playlists.indexOfFirst { val n = wordsOf(it); n.isNotEmpty() && (same(words, n) || same(core, n)) }.let { if (it >= 0) return VoicePlan.Playlist(it) }
    // "liste" dendiyse adın bir kısmı da yeter: "yol listesini çal" → "Uzun yol"
    if (saidList && core.isNotEmpty()) playlists.indexOfFirst { val n = wordsOf(it); core.all { w -> n.any { x -> x.startsWith(w) } } }
        .let { if (it >= 0) return VoicePlan.Playlist(it) }

    val ask = core.ifEmpty { words }
    class Hit(val song: Song, val title: List<String>, val artist: List<String>)
    val hits = library.map { s -> Hit(s, wordsOf(s.title.substringBefore("(").ifBlank { s.title }), wordsOf(s.artist)) }
        .filter { h -> ask.all { w -> h.title.any { it.startsWith(w) } || h.artist.any { it.startsWith(w) } } }
    // Yalnızca sanatçı adı söylendiyse onun şarkıları (birkaç taneyse YouTube'dan arayıp daha çoğunu bul)
    val ofArtist = hits.filter { it.artist == ask }
    if (ofArtist.size >= 5) return VoicePlan.Songs(ofArtist.map { it.song })
    if (ofArtist.isEmpty()) {
        // Şarkı adı eksiksiz söylendiyse aranan odur
        hits.firstOrNull { h -> h.title.isNotEmpty() && h.title.all { it in words } }?.let { return VoicePlan.Songs(listOf(it.song)) }
    }
    return VoicePlan.Web(ask.let { if (core.size == words.size) spoken.trim().removeCommand() else it.joinToString(" ") }, hits.map { it.song })
}

private fun String.removeCommand(): String {
    val parts = trim().split(Regex("\\s+"))
    return if (parts.size > 1 && foldForSearch(parts.last()) in COMMAND_WORDS) parts.dropLast(1).joinToString(" ") else this
}

/** Google Asistan, Android Auto ve saatten sesle istenen müziği bulur: önce kütüphane, sonra YouTube. */
class VoiceRequest(private val c: AppContainer) {

    class Found(val songs: List<Song>, val index: Int = 0, val positionMs: Long = 0)

    private val mixes = Mixes.MIXES + Mixes.SMART

    /** Bulunamazsa null. */
    suspend fun find(spoken: String): Found? {
        val lists = c.dao.playlists().first()
        val plan = withContext(Dispatchers.Default) { voicePlan(spoken, lists.map { it.playlist.name } + mixes.map { it.title }, c.dao.allSongsOnce().map { it.toSong() }) }
        val songs = when (plan) {
            VoicePlan.Anything -> return anything()
            VoicePlan.Liked -> c.dao.likedSongsOnce().map { it.toSong() }
            VoicePlan.Recent -> c.dao.recentSongs(50).first().map { it.toSong() }
            VoicePlan.Downloads -> downloaded()
            is VoicePlan.Playlist -> lists.getOrNull(plan.index)?.let { l -> c.dao.playlistSongsOnce(l.playlist.id).map { it.toSong() } }
                ?: mixes[plan.index - lists.size].let { m -> quiet { if (m in Mixes.SMART) c.mixes.smart(m.kind) else c.mixes.mix(m.kind) } }
            is VoicePlan.Songs -> plan.songs
            is VoicePlan.Web -> web(plan.query).ifEmpty { plan.loose }
        }
        return songs.takeIf { it.isNotEmpty() }?.let { Found(it) }
    }

    /** Ne çalınacağı söylenmediyse kaldığı yerden; sıra yoksa beğenilenler, o da yoksa indirilenler ya da trendler. */
    private suspend fun anything(): Found? {
        val last = songsFromJson(c.settings.lastQueue.value)
        if (last.isNotEmpty()) {
            val i = c.settings.lastIndex.value.coerceIn(0, last.size - 1)
            return Found(last, i, LastPosition.read(c.context, last[i].id, c.settings.lastPosition.value))
        }
        val songs = c.dao.likedSongsOnce().map { it.toSong() }.shuffled()
            .ifEmpty { downloaded() }
            .ifEmpty { quiet { c.youtube.trending() } }
        return songs.takeIf { it.isNotEmpty() }?.let { Found(it) }
    }

    private suspend fun downloaded(): List<Song> {
        withTimeoutOrNull(3_000) { c.downloads.ready.first { it } }
        val ids = c.downloads.states.value.filterValues { it.state == DlState.DONE }.keys.toList()
        return c.dao.songsByIds(ids).map { it.toSong() }
    }

    private suspend fun web(query: String): List<Song> = quiet { c.youtube.searchSongs(query, 25) }

    private suspend fun quiet(block: suspend () -> List<Song>): List<Song> =
        try { withTimeoutOrNull(12_000) { block() }.orEmpty() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { emptyList() }
}
