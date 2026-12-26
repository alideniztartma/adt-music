package com.alideniz.adtmusic.data

import com.alideniz.adtmusic.data.db.AdtDao
import com.alideniz.adtmusic.data.db.HistoryRow
import com.alideniz.adtmusic.data.db.PlaylistSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Kütüphane ekranlarının ortak akışları. null: henüz okunmadı. Böylece bir ekran açılırken "liste boş"
 * yazısı bir an görünmez; geri dönünce de son hâl hemen oradadır, kaydırma yeri kaymaz.
 */
class LibraryFlows(dao: AdtDao, private val scope: CoroutineScope) {
    private fun <T> Flow<T>.keep(): StateFlow<T?> =
        flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(10_000), null)

    val liked: StateFlow<List<Song>?> = dao.likedSongs().map { l -> l.map { it.toSong() } }.keep()
    val playlists: StateFlow<List<PlaylistSummary>?> = dao.playlists().keep()
    val history: StateFlow<List<HistoryRow>?> = dao.history().keep()
    val recent: StateFlow<List<Song>?> = dao.recentSongs(12).map { l -> l.map { it.toSong() } }.keep()
    val totalPlays: StateFlow<Int?> = dao.totalPlays().keep()
    val momentCount: StateFlow<Int?> = dao.momentCount().keep()
}
