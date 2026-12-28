package com.alideniz.adtmusic.device

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.data.SearchFilter
import com.alideniz.adtmusic.data.SearchItem
import com.alideniz.adtmusic.data.SearchPage
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.YouTubeRepository
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.screens.SearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Uses a synthetic catalog; no external request or playback. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class SearchStateTest {
    @Test fun clearedQueryCannotBringBackOldResults() = runTest {
        val app = ApplicationProvider.getApplicationContext<AdtApp>().container
        val old = app.youtube
        app.settings.saveSearchHistory.set(false)
        app.youtube = object : YouTubeRepository() {
            override suspend fun search(query: String, filter: SearchFilter): SearchPage {
                delay(if (query == "eski" || filter != SearchFilter.SONGS) 500 else 10)
                return SearchPage(if (filter == SearchFilter.SONGS)
                    listOf(SearchItem.SongItem(Song(query, query, "Örnek", null))) else emptyList(), null, null)
            }
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = SearchViewModel(app)
            val ui = AppUi({}, {})
            vm.submit("eski", ui)
            runCurrent()
            assertTrue(vm.loading)
            vm.clear()
            assertEquals("", vm.query)
            assertEquals("", vm.submitted)
            assertFalse(vm.loading)
            assertTrue(vm.results.isEmpty())
            vm.submit("yeni", ui)
            advanceTimeBy(20)
            runCurrent()
            // A slow artist/album lookup must not delay the song results.
            assertFalse(vm.loading)
            assertEquals("yeni", vm.submitted)
            assertEquals(listOf("yeni"), vm.results.map { (it as SearchItem.SongItem).song.id })
            assertFalse(vm.loading)
            advanceTimeBy(600)
            runCurrent()
            vm.onQueryChange("")
            assertTrue(vm.results.isEmpty())
            assertNull(vm.filter)
            assertNull(vm.error)
        } finally {
            app.youtube = old
            Dispatchers.resetMain()
        }
    }
}
