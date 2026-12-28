package com.alideniz.adtmusic.ui.screens

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.Mood
import com.alideniz.adtmusic.data.SearchCursor
import com.alideniz.adtmusic.data.SearchFilter
import com.alideniz.adtmusic.data.SearchItem
import com.alideniz.adtmusic.data.YouTubeRepository
import com.alideniz.adtmusic.data.db.SearchHistoryEntity
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.ArtistRow
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.CollectionRow
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.matchesQuery
import com.alideniz.adtmusic.ui.components.pressRow
import com.alideniz.adtmusic.ui.components.queryWords
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.compositeOver
import com.alideniz.adtmusic.ui.theme.readableOn
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchViewModel(private val app: AppContainer) : ViewModel() {
    var query by mutableStateOf("")
        private set
    var submitted by mutableStateOf("")
        private set
    /** null: "Tümü" (şarkılar, en yakın sanatçı ve albümler birlikte). */
    var filter by mutableStateOf<SearchFilter?>(null)
        private set
    var topArtist by mutableStateOf<com.alideniz.adtmusic.data.ArtistRef?>(null)
        private set
    var albums by mutableStateOf<List<com.alideniz.adtmusic.data.CollectionRef>>(emptyList())
        private set
    /** Yazarken cihazdaki şarkılardan anında bulunanlar (internet gerekmez). */
    var local by mutableStateOf<List<com.alideniz.adtmusic.data.Song>>(emptyList())
        private set
    private var localJob: Job? = null
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var results by mutableStateOf<List<SearchItem>>(emptyList())
        private set
    var correction by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var cursor: SearchCursor? = null
    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var moreJob: Job? = null

    fun onQueryChange(q: String) {
        if (q.isBlank()) {
            clear()
            return
        }
        query = q
        suggestJob?.cancel()
        localJob?.cancel()
        // A previous query's suggestions cannot remain tappable while a new one loads.
        suggestions = emptyList()
        local = emptyList()
        localJob = viewModelScope.launch {
            delay(80)
            val matches = libraryMatches(q, 4)
            if (query == q && submitted != q) local = matches
        }
        if (!app.settings.searchSuggestions.value) return
        suggestJob = viewModelScope.launch {
            delay(220)
            val found = app.youtube.suggestions(q)
            if (query == q && submitted != q) suggestions = found
        }
    }

    private suspend fun libraryMatches(q: String, limit: Int): List<com.alideniz.adtmusic.data.Song> {
        val words = queryWords(q)
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            app.dao.allSongsOnce().map { it.toSong() }.filter { it.matchesQuery(words) }.take(limit)
        }
    }

    fun clear() {
        ++generation
        searchJob?.cancel(); moreJob?.cancel(); suggestJob?.cancel(); localJob?.cancel()
        query = ""
        submitted = ""
        suggestions = emptyList()
        local = emptyList()
        results = emptyList()
        topArtist = null
        albums = emptyList()
        correction = null
        error = null
        loading = false
        loadingMore = false
        cursor = null
        filter = null
    }

    /** Arama ya da yapıştırılan YouTube bağlantısı. */
    fun submit(q: String = query, ui: AppUi) {
        val text = q.trim()
        if (text.isEmpty()) return
        if (handleLink(text, ui)) return
        suggestJob?.cancel(); localJob?.cancel()
        query = text
        submitted = text
        suggestions = emptyList()
        local = emptyList()
        if (app.settings.saveSearchHistory.value && !app.settings.pauseHistory.value) {
            viewModelScope.launch { app.dao.saveSearch(SearchHistoryEntity(text, System.currentTimeMillis())) }
        }
        runSearch()
    }

    fun chooseFilter(f: SearchFilter?) {
        if (f == filter) return
        filter = f
        if (submitted.isNotBlank()) runSearch()
    }

    /** Her yeni aramada artar; eski isteklerin sonuçları yok sayılır. */
    private var generation = 0

    private fun runSearch() {
        searchJob?.cancel()
        moreJob?.cancel()
        loading = true
        loadingMore = false
        error = null
        results = emptyList()
        cursor = null
        correction = null
        topArtist = null
        albums = emptyList()
        val q = submitted
        val f = filter
        val gen = ++generation
        searchJob = viewModelScope.launch {
            // "Tümü"nde sanatçı ve albümler de aynı anda aranır; gelmezlerse şarkılar yine gösterilir
            val artistJob = if (f == null) async { runCatching { app.youtube.search(q, SearchFilter.ARTISTS).items }.getOrNull() } else null
            val albumJob = if (f == null) async { app.youtube.searchCollections(q, SearchFilter.ALBUMS) } else null
            runCatching { app.youtube.search(q, f ?: SearchFilter.SONGS) }
                .onSuccess {
                    if (gen != generation) return@onSuccess
                    // Şarkılar hazırsa sanatçı/albüm servisleri yüzünden ekran beklemez.
                    results = it.items
                    cursor = it.cursor
                    correction = it.correction
                    if (results.isNotEmpty() || f != null) loading = false
                    kotlinx.coroutines.coroutineScope {
                        launch {
                            val artist = withTimeoutOrNull(1_800) { artistJob?.await() }?.firstNotNullOfOrNull { a -> (a as? SearchItem.ArtistItem)?.ref }
                            if (gen != generation) return@launch
                            val wanted = queryWords(q)
                            val firstArtist = it.items.firstNotNullOfOrNull { a -> (a as? SearchItem.SongItem)?.song?.artist }.orEmpty()
                            topArtist = artist?.takeIf { a ->
                                val name = queryWords(a.name)
                                name.any { w -> w in wanted } || (name.isNotEmpty() && queryWords(firstArtist).containsAll(name))
                            }
                            if (topArtist != null) loading = false
                        }
                        launch {
                            val found = withTimeoutOrNull(8_000) { albumJob?.await() }.orEmpty()
                            if (gen != generation) return@launch
                            albums = found.distinctBy { a -> a.url }.take(10)
                            if (albums.isNotEmpty()) loading = false
                        }
                    }
                }
                .onFailure {
                    // İptal edilen eski arama yeni aramanın üstüne hata yazmasın
                    if (gen == generation && it !is kotlinx.coroutines.CancellationException) {
                        // İnternet yoksa kütüphanedekiler yine bulunur
                        val mine = libraryMatches(q, 30)
                        if (gen != generation) return@onFailure
                        local = mine
                        error = com.alideniz.adtmusic.util.friendlyError(it)
                    }
                }
            artistJob?.cancel(); albumJob?.cancel()
            if (gen == generation) loading = false
        }
    }

    fun loadMore() {
        val cur = cursor ?: return
        if (loadingMore || loading || !cur.hasMore) return
        loadingMore = true
        val f = filter
        val gen = generation
        moreJob = viewModelScope.launch {
            runCatching { app.youtube.searchMore(cur, f ?: SearchFilter.SONGS) }
                .onFailure { if (gen == generation && it !is kotlinx.coroutines.CancellationException) app.toast("Daha fazla sonuç yüklenemedi") }
                .onSuccess { page ->
                    // Bu arada yeni bir arama başladıysa eski sayfayı ekleme
                    if (gen != generation) return@onSuccess
                    val existing = results
                    // Sayfalar arasında aynı sonuç iki kez gelmesin
                    results = (existing + page.items).distinctBy { item ->
                        when (item) {
                            is com.alideniz.adtmusic.data.SearchItem.SongItem -> "s:" + item.song.id
                            is com.alideniz.adtmusic.data.SearchItem.CollectionItem -> "c:" + item.ref.url
                            is com.alideniz.adtmusic.data.SearchItem.ArtistItem -> "a:" + item.ref.url
                        }
                    }
                    cursor = page.cursor
                }
            if (gen == generation) loadingMore = false
        }
    }

    private fun handleLink(text: String, ui: AppUi): Boolean {
        if (!text.contains("youtu")) return false
        com.alideniz.adtmusic.core.SharedList.parse(text)?.let { shared ->
            app.appScope.launch { openSharedList(app, ui, shared) }
            clear()
            return true
        }
        val list = YouTubeRepository.playlistIdOf(text)
        val video = YouTubeRepository.videoIdOf(text)
        if (list != null && !list.startsWith("RD") && video == null) {
            clear()
            ui.navigate(Routes.collection("https://www.youtube.com/playlist?list=$list", CollectionKind.PLAYLIST))
            return true
        }
        if (video != null) {
            viewModelScope.launch {
                runCatching { app.youtube.song(video) }
                    .onSuccess { app.player.playRadio(it); ui.openPlayer() }
                    .onFailure { app.toast("Bağlantı açılamadı") }
            }
            clear()
            return true
        }
        return false
    }
}

@Composable
fun SearchScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val activity = LocalContext.current as ComponentActivity
    val vm: SearchViewModel = viewModel(viewModelStoreOwner = activity) { SearchViewModel(app) }
    val history by remember { app.dao.searchHistory() }.collectAsState(initial = emptyList())
    val player by app.player.state.collectAsState()
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val pending by app.pendingSearch.collectAsState()
    androidx.compose.runtime.LaunchedEffect(pending) {
        val q = pending ?: return@LaunchedEffect
        app.pendingSearch.value = null
        vm.submit(q, ui)
    }
    // Telefonun kendi ses tanıması: izin istemez, söyleneni yazıya çevirip arar
    val canSpeak = remember { speechIntent().resolveActivity(activity.packageManager) != null }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { vm.submit(it, ui) }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val typing = vm.query.isNotBlank() && vm.query != vm.submitted
    val showResults = vm.submitted.isNotBlank() && !typing

    // Sekmeye yeniden dokununca: başa dön ve klavyeyi aç. İlk girişte "Göz at" görünsün diye klavye açılmaz.
    val firstTap = remember { ui.scrollTop }
    LaunchedEffect(Unit) {
        if (ui.focusSearch) { ui.focusSearch = false; runCatching { focus.requestFocus() } }
    }
    LaunchedEffect(ui.scrollTop) {
        if (ui.scrollTop == firstTap) return@LaunchedEffect
        listState.animateScrollToItem(0)
        runCatching { focus.requestFocus() }
    }

    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, showResults, vm.loading, vm.results.size) {
        if (nearEnd && showResults && !vm.loading) vm.loadMore()
    }

    val moodColumns = if (LocalConfiguration.current.screenWidthDp >= 700) 3 else 2
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 16.dp)) {
                Txt("Ara", AdtTheme.type.display, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(16.dp))
                TextInput(
                    value = vm.query,
                    onValueChange = vm::onQueryChange,
                    placeholder = if (canSpeak) "Şarkı, sanatçı ya da albüm" else "Şarkı, sanatçı, albüm ya da bağlantı",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    style = AdtTheme.type.bodyStrong,
                    focusRequester = focus,
                    onSubmit = {
                        vm.submit(ui = ui)
                        focusManager.clearFocus()
                    },
                    leading = { AdtIcon(AdtIcons.Search, null, size = 20.dp) },
                    trailing = {
                        if (vm.query.isNotEmpty()) IconBtn(AdtIcons.Close, "Temizle", { vm.clear(); runCatching { focus.requestFocus() } }, size = 36.dp, iconSize = 18.dp)
                        else if (canSpeak) IconBtn(AdtIcons.Mic, "Sesle ara", {
                            focusManager.clearFocus()
                            runCatching { speech.launch(speechIntent()) }.onFailure { app.toast("Ses tanıma açılamadı") }
                        }, tint = c.muted, size = 36.dp, iconSize = 20.dp)
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        when {
            typing -> {
                if (vm.local.isNotEmpty()) {
                    item(key = "yerel") { Txt("KÜTÜPHANENDE", AdtTheme.type.label, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                    items(vm.local, key = { "y-${it.id}" }) { s ->
                        SongRow(
                            song = s,
                            onClick = { focusManager.clearFocus(); app.player.playRadio(s) },
                            onMore = { focusManager.clearFocus(); ui.show(SheetSpec.SongOptions(s)) },
                            liked = s.id in likedIds,
                            download = downloads[s.id],
                        )
                    }
                    item(key = "yerelAlt") { Line(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
                }
                items(vm.suggestions.distinct(), key = { "sg-$it" }) { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressRow(label = s) { vm.submit(s, ui); focusManager.clearFocus() }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdtIcon(AdtIcons.Search, null, tint = c.faint, size = 18.dp)
                        Spacer(Modifier.width(16.dp))
                        Txt(s, AdtTheme.type.body, modifier = Modifier.weight(1f), maxLines = 1)
                        AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 16.dp)
                    }
                }
            }

            showResults -> {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(listOf<SearchFilter?>(null) + SearchFilter.entries) { f ->
                            Chip(f?.label ?: "Tümü", f == vm.filter, { vm.chooseFilter(f) })
                        }
                    }
                    vm.correction?.let { fix ->
                        Txt(
                            "Bunu mu demek istedin: $fix", AdtTheme.type.caption, color = c.accent,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp).press { vm.submit(fix, ui) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                when {
                    vm.loading -> item { SkeletonRows(8, round = vm.filter == SearchFilter.ARTISTS) }
                    vm.error != null -> {
                        if (vm.local.isNotEmpty()) {
                            item(key = "yerel") { Txt("KÜTÜPHANENDE", AdtTheme.type.label, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                            itemsIndexed(vm.local, key = { _, s -> "y-${s.id}" }) { i, s ->
                                SongRow(
                                    song = s,
                                    onClick = { app.player.play(vm.local, i) },
                                    onMore = { ui.show(SheetSpec.SongOptions(s)) },
                                    isCurrent = player.current?.id == s.id,
                                    isPlaying = player.isPlaying,
                                    liked = s.id in likedIds,
                                    download = downloads[s.id],
                                )
                            }
                        }
                        item {
                            MessageBlock(
                                if (vm.local.isEmpty()) "Arama yapılamadı" else "YouTube'da aranamadı", vm.error ?: "",
                                icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { vm.submit(vm.submitted, ui) },
                            )
                        }
                    }
                    vm.results.isEmpty() && vm.topArtist == null && vm.albums.isEmpty() -> item {
                        MessageBlock("Sonuç yok", "“${vm.submitted}” için ${(vm.filter ?: SearchFilter.SONGS).label.lowercase(java.util.Locale("tr"))} bulunamadı. Başka bir filtre dene.")
                    }
                    else -> {
                        val songs = vm.results.mapNotNull { (it as? SearchItem.SongItem)?.song }
                        vm.topArtist?.let { a ->
                            item(key = "sanatci") { ArtistRow(a) { ui.navigate(Routes.artist(a.name, a.thumbnail)) } }
                        }
                        itemsIndexed(vm.results, key = { i, item -> "r-$i-${item.hashCode()}" }) { i, item ->
                            Column {
                            if (i == ALBUMS_AFTER && vm.albums.isNotEmpty()) {
                                SearchAlbums(vm.albums) { ref -> ui.navigate(Routes.collection(ref.url, ref.kind)) }
                                Spacer(Modifier.height(20.dp))
                                com.alideniz.adtmusic.ui.components.SectionTitle("Diğer şarkılar")
                                Spacer(Modifier.height(8.dp))
                            }
                            when (item) {
                                is SearchItem.SongItem -> SongRow(
                                    song = item.song,
                                    onClick = {
                                        val idx = songs.indexOfFirst { it.id == item.song.id }
                                        if (vm.filter == null || vm.filter == SearchFilter.SONGS || vm.filter == SearchFilter.VIDEOS) {
                                            app.player.playRadio(item.song)
                                        } else {
                                            app.player.play(songs, idx.coerceAtLeast(0))
                                        }
                                    },
                                    onMore = { ui.show(SheetSpec.SongOptions(item.song)) },
                                    isCurrent = player.current?.id == item.song.id,
                                    isPlaying = player.isPlaying,
                                    liked = item.song.id in likedIds,
                                    download = downloads[item.song.id],
                                )
                                is SearchItem.CollectionItem -> CollectionRow(item.ref) {
                                    ui.navigate(Routes.collection(item.ref.url, item.ref.kind))
                                }
                                is SearchItem.ArtistItem -> ArtistRow(item.ref) {
                                    ui.navigate(Routes.artist(item.ref.name, item.ref.thumbnail))
                                }
                            }
                            }
                        }
                        if (vm.albums.isNotEmpty() && vm.results.size <= ALBUMS_AFTER) item(key = "albums-tail") {
                            SearchAlbums(vm.albums) { ref -> ui.navigate(Routes.collection(ref.url, ref.kind)) }
                        }
                        if (vm.loadingMore) item { SkeletonRows(2) }
                    }
                }
            }

            else -> {
                if (history.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Txt("SON ARAMALAR", AdtTheme.type.label, color = c.muted, modifier = Modifier.weight(1f))
                            TextLink("Temizle", {
                                ui.show(SheetSpec.Confirm("Arama geçmişi silinsin mi?", "Son aramaların silinecek.", "Sil") {
                                    app.appScope.launch { app.dao.clearSearches() }
                                })
                            })
                        }
                    }
                    items(history, key = { "h-$it" }) { h ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressRow(label = h) { vm.submit(h, ui) }
                                .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AdtIcon(AdtIcons.History, null, tint = c.faint, size = 18.dp)
                            Spacer(Modifier.width(16.dp))
                            Txt(h, AdtTheme.type.body, modifier = Modifier.weight(1f), maxLines = 1)
                            IconBtn(AdtIcons.Close, "Sil", {
                                scope.launch { app.dao.deleteSearch(h) }
                            }, size = 40.dp, iconSize = 16.dp, tint = c.faint)
                        }
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
                item(key = "goz") {
                    Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 16.dp)) {
                        Txt("Yeni bir ses keşfet", AdtTheme.type.headline)
                        Txt("Ruh haline göre bir tür seç.", AdtTheme.type.body, color = c.muted)
                    }
                }
                items(MOODS.chunked(moodColumns), key = { "m-${it.first().label}" }) { pair ->
                    Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { mood -> MoodTile(mood, Modifier.weight(1f)) { ui.navigate(Routes.mood(mood.label, mood.query)) } }
                        repeat(moodColumns - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        item { Box(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

/** "Tümü" sonuçlarında albüm rafı bu kadar şarkıdan sonra gelir. */
private const val ALBUMS_AFTER = 5

@Composable
private fun SearchAlbums(albums: List<com.alideniz.adtmusic.data.CollectionRef>, onClick: (com.alideniz.adtmusic.data.CollectionRef) -> Unit) {
    Spacer(Modifier.height(18.dp))
    com.alideniz.adtmusic.ui.components.SectionTitle("Albümler")
    Spacer(Modifier.height(12.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(albums, key = { it.url }) { ref ->
            com.alideniz.adtmusic.ui.components.CollectionCard(ref, { onClick(ref) })
        }
    }
}

/** Türler, renk kadar her birinin farklı ses deseninden de tanınır. */
@Composable
private fun MoodTile(mood: Mood, modifier: Modifier, onClick: () -> Unit) {
    val c = AdtTheme.colors
    val index = remember(mood) { MOODS.indexOf(mood).coerceAtLeast(0) }
    val hues = listOf(8f, 271f, 354f, 37f, 321f, 169f, 214f, 22f, 193f, 338f, 290f, 238f, 130f, 46f)
    val base = Color.hsl(hues[index % hues.size], 0.72f, if (c.isDark) 0.62f else 0.43f)
    val bg = base.copy(alpha = if (c.isDark) 0.17f else 0.16f).compositeOver(c.paper)
    val ink = base.readableOn(bg, 4.5f)
    Box(
        modifier.heightIn(min = 104.dp).clip(AdtTheme.cardShape).background(bg)
            .drawBehind {
                val center = Offset(size.width * 0.85f, size.height * 0.86f)
                val unit = size.height.coerceAtMost(size.width) / 6f
                val faint = base.copy(alpha = if (c.isDark) 0.55f else 0.40f)
                when (index % 4) {
                    0 -> repeat(5) { i -> drawCircle(faint, unit * (0.7f + i * 0.48f), center, style = Stroke(1.6.dp.toPx())) }
                    1 -> repeat(7) { i ->
                        val x = size.width * 0.61f + i * unit * 0.33f
                        val h = unit * (1f + (i * 5 % 7) * 0.23f)
                        drawLine(faint, Offset(x, size.height - 11.dp.toPx()), Offset(x, size.height - 11.dp.toPx() - h), 5.dp.toPx(), StrokeCap.Round)
                    }
                    2 -> rotate(-34f, center) {
                        repeat(4) { i ->
                            val w = unit * (1.4f + i * 0.75f)
                            val h = w * 0.58f
                            drawOval(faint, center - Offset(w / 2, h / 2), Size(w, h), style = Stroke(2.dp.toPx()))
                        }
                    }
                    else -> rotate(-36f, center) {
                        repeat(6) { i ->
                            val x = center.x - unit * 2.8f + i * unit * 0.72f
                            drawLine(faint, Offset(x, center.y - unit), Offset(x, center.y + unit * 1.8f), 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }.press(label = mood.label, onClick = onClick).padding(14.dp),
    ) {
        Column(Modifier.align(Alignment.TopStart)) {
            Txt(mood.label, AdtTheme.type.title, color = c.ink, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            AdtIcon(AdtIcons.ChevronRight, null, tint = ink, size = 20.dp)
        }
    }
}

private fun speechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Şarkı, sanatçı ya da albüm söyle")
