package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.data.Backup.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.json.JSONArray

/**
 * "Bir daha önerme" denen şarkılar. Radyo, karışımlar ve ana sayfa önerileri bunları atlar;
 * kullanıcının kendi listelerine, aramasına ve elle açtığı şarkılara dokunmaz.
 */
class NotWanted(private val settings: Settings, scope: CoroutineScope) {

    val songs: StateFlow<List<Song>> = settings.notWanted.flow.map(::read).stateIn(scope, SharingStarted.Eagerly, read(settings.notWanted.value))

    /** Arka plandan da okunur: her zaman son kaydedilen hâl. */
    private val ids: Set<String> get() = read(settings.notWanted.value).mapTo(HashSet()) { it.id }

    @Synchronized
    fun add(song: Song) = write(listOf(song) + read(settings.notWanted.value).filter { it.id != song.id })

    @Synchronized
    fun remove(id: String) = write(read(settings.notWanted.value).filter { it.id != id })

    fun filter(list: List<Song>): List<Song> {
        val out = ids
        return if (out.isEmpty()) list else list.filter { it.id !in out }
    }

    private fun write(list: List<Song>) =
        settings.notWanted.set(if (list.isEmpty()) "" else JSONArray().apply { list.take(MAX).forEach { put(it.json()) } }.toString())

    private fun read(s: String): List<Song> = if (s.isBlank()) emptyList() else runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { Backup.songOf(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private companion object { const val MAX = 300 }
}

/** Ana sayfadaki önerilerden istenmeyenleri çıkarır. */
fun HomeFeed.without(unwanted: Set<String>): HomeFeed = if (unwanted.isEmpty()) this else copy(
    quickPicks = quickPicks.filter { it.id !in unwanted },
    trending = trending.filter { it.id !in unwanted },
    followedSongs = followedSongs.filter { it.id !in unwanted },
)
