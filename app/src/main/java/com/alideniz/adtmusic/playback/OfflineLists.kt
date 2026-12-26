package com.alideniz.adtmusic.playback

import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.db.AdtDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * "İnternetsiz hazır tut" denen listeler: açılınca hepsi iner, sonradan eklenen şarkı da kendiliğinden iner.
 * Kullanıcının elle sildiği indirme geri gelmez; yalnızca listeye yeni giren şarkıya bakılır.
 */
class OfflineLists(private val settings: Settings, private val dao: AdtDao, private val downloads: DownloadTracker) {

    val ids: Flow<Set<Long>> = settings.offlineLists.flow.map(::decode)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) = scope.launch {
        var before = emptyMap<Long, Set<String>>()
        ids.flatMapLatest { set ->
            if (set.isEmpty()) flowOf(emptyMap<Long, Set<String>>())
            else combine(set.map { id -> dao.playlistSongs(id).map { l -> id to l.map { it.id }.toSet() } }) { it.toMap() }
        }.collect { now ->
            val fresh = added(before, now)
            before = now
            if (fresh.isNotEmpty()) downloads.downloadAll(dao.songsByIds(fresh.toList()).map { it.toSong() })
        }
    }

    suspend fun set(id: Long, on: Boolean) {
        val now = decode(settings.offlineLists.value)
        settings.offlineLists.set((if (on) now + id else now - id).sorted().joinToString(","))
        if (on) downloads.downloadAll(dao.playlistSongsOnce(id).map { it.toSong() })
    }

    companion object {
        internal fun decode(s: String): Set<Long> = s.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

        /** İki bakış arasında listelere yeni giren şarkılar. İlk kez görülen liste karşılaştırma için yalnızca kaydedilir. */
        internal fun added(before: Map<Long, Set<String>>, now: Map<Long, Set<String>>): Set<String> =
            now.flatMap { (id, songs) -> before[id]?.let { songs - it }.orEmpty() }.toSet()
    }
}
