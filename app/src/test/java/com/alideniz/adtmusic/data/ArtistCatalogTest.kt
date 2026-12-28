package com.alideniz.adtmusic.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ArtistCatalogTest {
    private fun song(id: String, artist: String) = SearchItem.SongItem(Song(id, "Parça $id", artist, null, 120))
    private fun album(id: String, artist: String) = SearchItem.CollectionItem(
        CollectionRef("album:$id", "Albüm $id", artist, null, CollectionKind.ALBUM),
    )
    private fun artist(name: String, image: String?) = SearchItem.ArtistItem(ArtistRef("artist:$name", name, image))

    private class Fake(private val response: (SearchFilter) -> List<SearchItem>) : YouTubeRepository() {
        override suspend fun search(query: String, filter: SearchFilter) = SearchPage(response(filter), null, null)
    }

    @Test fun sanatcininKendiEserleriVeAvatarSecilir() = runBlocking {
        val fake = Fake { filter ->
            when (filter) {
                SearchFilter.SONGS -> listOf(song("1", "Candan"), song("2", "CAN - Topic"), song("3", "Biri feat. Can"), song("2", "Can"), song("4", "Bambaşka"))
                SearchFilter.ALBUMS -> listOf(album("1", "Candan"), album("2", "Can"), album("2", "Can"))
                SearchFilter.ARTISTS -> listOf(artist("Candan", "wrong"), artist("Can", null), artist("CAN", "right"))
                else -> emptyList()
            }
        }
        val result = fake.artist("Can", "old")
        assertEquals(listOf("2", "3"), result.songs.map { it.id })
        assertEquals(listOf("album:2"), result.albums.map { it.url })
        assertEquals("right", result.thumbnail)
        assertFalse(result.songsUnavailable)
        assertFalse(result.albumsUnavailable)
    }

    @Test fun ilgisizSonucKendiEseriOlarakGosterilmez() = runBlocking {
        val fake = Fake { filter ->
            when (filter) {
                SearchFilter.SONGS -> listOf(song("1", "Biri"))
                SearchFilter.ALBUMS -> listOf(album("1", "Biri"))
                SearchFilter.ARTISTS -> listOf(artist("Biri", "wrong"))
                else -> emptyList()
            }
        }
        val result = fake.artist("Can", null)
        assertTrue(result.songs.isEmpty())
        assertTrue(result.albums.isEmpty())
        assertNull(result.thumbnail)
        assertFalse(result.songsUnavailable)
    }

    @Test fun kismiAgHatasiBosKatalogDegildir() = runBlocking {
        val fake = Fake { filter ->
            when (filter) {
                SearchFilter.SONGS -> throw IOException("synthetic")
                SearchFilter.ALBUMS -> listOf(album("1", "Can"))
                else -> emptyList()
            }
        }
        val result = fake.artist("Can", "artist-thumb")
        assertTrue(result.songsUnavailable)
        assertFalse(result.albumsUnavailable)
        assertEquals(1, result.albums.size)
        assertEquals("artist-thumb", result.thumbnail)
        val allFailed = Fake { throw IOException("synthetic") }
        val error = runCatching { allFailed.artist("Can", null) }.exceptionOrNull()
        assertTrue(error is IOException)
        val cancelled = Fake { throw CancellationException("synthetic") }
        val cancellation = runCatching { cancelled.artist("Can", null) }.exceptionOrNull()
        assertTrue(cancellation is CancellationException)
    }
}
