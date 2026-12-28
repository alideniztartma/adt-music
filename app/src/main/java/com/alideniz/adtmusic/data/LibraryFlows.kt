package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.core.SongSort
import com.alideniz.adtmusic.core.sortSongs
import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.HistoryRow
import com.alideniz.adtmusic.data.db.PlaylistSummary
import com.alideniz.adtmusic.data.db.SongEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Kütüphane ekranlarının ortak akışları. null: henüz okunmadı. Böylece bir ekran açılırken "liste boş"
 * yazısı bir an görünmez; geri dönünce de son hâl hemen oradadır, kaydırma yeri kaymaz.
 */
class LibraryFlows(dao: AdtDao, private val settings: Settings, private val scope: CoroutineScope) {
    private fun <T> Flow<T>.keep(): StateFlow<T?> =
        flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(10_000), null)

    val liked: StateFlow<List<Song>?> = combine(dao.likedSongs(), settings.likedSort.flow) { l, by ->
        l.sortedAs(SongSort.of(by)).map { it.toSong() }
    }.distinctUntilChanged().keep()
    val playlists: StateFlow<List<PlaylistSummary>?> = combine(dao.playlists(), settings.pinnedLists.flow) { l, pins -> pinnedFirst(l, idList(pins)) { it.playlist.id } }.keep()

    /** Başa tutturulan listelerin numaraları (en son tutturulan en üstte). */
    val pinned: StateFlow<List<Long>?> = settings.pinnedLists.flow.map(::idList).keep()

    fun setPinned(id: Long, on: Boolean) {
        val rest = idList(settings.pinnedLists.value) - id
        settings.pinnedLists.set((if (on) listOf(id) + rest else rest).joinToString(","))
    }
    val history: StateFlow<List<HistoryRow>?> = dao.history().keep()
    val recent: StateFlow<List<Song>?> = dao.recentSongs(12).map { l -> l.map { it.toSong() } }.keep()
    val totalPlays: StateFlow<Int?> = dao.totalPlays().keep()
    val momentCount: StateFlow<Int?> = dao.momentCount().keep()
}

/** En son eklenenden başlayan kayıtları seçilen sıraya koyar. */
fun List<SongEntity>.sortedAs(by: SongSort): List<SongEntity> = sortSongs(this, by, { it.title }, { it.artist }, { it.playCount }, { it.lastPlayedAt })

/** Ayarlarda virgülle saklanan liste numaraları. */
internal fun idList(s: String): List<Long> = s.split(',').mapNotNull { it.trim().toLongOrNull() }.distinct()

/** Tutturulanlar tutturulma sırasıyla başa gelir, ötekilerin düzeni bozulmaz. */
internal fun <T> pinnedFirst(items: List<T>, pins: List<Long>, id: (T) -> Long): List<T> {
    if (pins.isEmpty()) return items
    val byId = items.associateBy(id)
    return pins.mapNotNull { byId[it] } + items.filter { id(it) !in pins }
}
