package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import com.alideniz.adtmusic.ui.components.CoverHeader
import com.alideniz.adtmusic.ui.components.DETAIL_BAR
import com.alideniz.adtmusic.ui.components.DetailBar
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.components.SkeletonDetail
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.icons.AdtIcon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.ArtistDetail
import com.alideniz.adtmusic.data.CollectionDetail
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.CollectionRef
import com.alideniz.adtmusic.data.SearchFilter
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.playback.DlState
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.CollectionCard
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.DownloadButton
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.ListFilterField
import com.alideniz.adtmusic.ui.components.matchesQuery
import com.alideniz.adtmusic.ui.components.queryWords
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.components.RemoveAction
import com.alideniz.adtmusic.ui.components.SelectionBars
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.SongSelection
import com.alideniz.adtmusic.ui.components.rememberSelection
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatDuration
import com.alideniz.adtmusic.util.shareText
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import androidx.compose.animation.togetherWith

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val data: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

/** Şarkı listesi: numara, çalan şarkı vurgusu, beğeni ve indirme rozetleri. */
fun LazyListScope.songList(
    songs: List<Song>,
    currentId: String?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloads: Map<String, com.alideniz.adtmusic.playback.DlInfo>,
    numbered: Boolean,
    onPlay: (Int) -> Unit,
    onMore: (Song) -> Unit,
    keyPrefix: String = "s",
    selection: SongSelection? = null,
) {
    itemsIndexed(songs, key = { i, s -> "$keyPrefix-$i-${s.id}" }) { i, s ->
        SongRow(
            song = s,
            onClick = { if (selection?.active == true) selection.toggle(s.id) else onPlay(i) },
            onMore = { if (selection?.active == true) selection.toggle(s.id) else onMore(s) },
            selected = if (selection?.active == true) s.id in selection.ids else null,
            index = if (numbered) i + 1 else null,
            isCurrent = currentId == s.id,
            isPlaying = isPlaying,
            liked = s.id in likedIds,
            download = downloads[s.id],
        )
    }
}

@Composable
private fun PlayButtons(
    songs: List<Song>,
    extra: @Composable () -> Unit = {},
) {
    val app = LocalContext.current.container
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Btn("Çal", { app.player.play(songs) }, icon = AdtIcons.Play, style = BtnStyle.ACCENT)
        Btn("Karıştır", { app.player.play(songs, shuffle = true) }, icon = AdtIcons.Shuffle, style = BtnStyle.OUTLINE)
        Spacer(Modifier.weight(1f))
        extra()
    }
}

@Composable
fun CollectionScreen(url: String, kind: CollectionKind) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    var saving by remember { mutableStateOf(false) } // çift dokunuş iki kopya oluşturmasın
    var reload by remember { mutableIntStateOf(0) }
    val state by produceState(app.youtube.collectionNow(url)?.let { Load.Ok(it) } ?: Load.Loading as Load<CollectionDetail>, url, reload) {
        app.youtube.collectionNow(url)?.let { value = Load.Ok(it); return@produceState }
        value = Load.Loading
        value = runCatching { app.youtube.collection(url) }
            .fold({ Load.Ok(it) }, { Load.Err(com.alideniz.adtmusic.util.friendlyError(it)) })
    }
    val player by app.player.state.collectAsState()
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = remember(likedIds) { likedIds.toSet() }

    val listState = rememberLazyListState()
    val selection = rememberSelection(url)
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        when (val s = state) {
            Load.Loading -> item { SkeletonDetail() }
            is Load.Err -> item {
                Spacer(Modifier.statusBarsPadding().height(DETAIL_BAR))
                MessageBlock("Liste açılamadı", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
            }
            is Load.Ok -> {
                val d = s.data
                item {
                    CoverHeader(d.thumbnail, { LargeCover(d.thumbnail, it) }) {
                        Txt(if (kind == CollectionKind.ALBUM) "ALBÜM" else "ÇALMA LİSTESİ", AdtTheme.type.label, color = c.accent)
                        Spacer(Modifier.height(6.dp))
                        Txt(d.title, AdtTheme.type.display, maxLines = 3)
                        Spacer(Modifier.height(6.dp))
                        val total = d.songs.sumOf { it.durationSec.coerceAtLeast(0) }
                        Txt(
                            listOfNotNull(
                                d.subtitle.ifBlank { null },
                                if (d.complete || d.count <= d.songs.size) "${d.songs.size} şarkı" else "${d.count} şarkının ilk ${d.songs.size} tanesi",
                                formatDuration(total).ifBlank { null },
                            ).joinToString(" · "),
                            AdtTheme.type.body, color = c.muted,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    PlayButtons(d.songs) {
                        DownloadButton(aggregateDownload(d.songs, downloads), {
                            app.downloads.downloadAll(d.songs)
                            app.toast("${d.songs.size} şarkı indirme sırasına alındı")
                        })
                        IconBtn(AdtIcons.PlaylistAdd, "Kütüphaneye kaydet", {
                            if (!saving) app.appScope.launch { // sayfadan çıkılsa da kayıt yarıda kalmasın
                                saving = true
                                // Aynı liste ikinci kez kaydedilmesin: varsa ona git
                                val existing = app.dao.playlistsOnce().firstOrNull { it.sourceUrl == d.url }
                                // Sayfada uzun listenin yalnızca başı var: kaydederken tamamı alınır
                                if (existing == null && !d.complete) app.toast("Listenin tamamı alınıyor…")
                                val whole = if (existing != null || d.complete) d else runCatching { app.youtube.collection(url, com.alideniz.adtmusic.data.WHOLE_LIST) }.getOrDefault(d)
                                val id = existing?.id ?: app.dao.createPlaylistWith(d.title, whole.songs, d.url)
                                app.toast(if (existing != null) "Bu liste zaten kütüphanende" else "Kütüphaneye kaydedildi")
                                ui.navigate(Routes.playlist(id))
                                saving = false
                            }
                        })
                        IconBtn(AdtIcons.Share, "Paylaş", {
                            shareText(app.context, d.title, d.url.replace("www.youtube.com", "music.youtube.com"))
                        })
                    }
                    Spacer(Modifier.height(14.dp))
                    Line()
                }
                songList(
                    d.songs, player.current?.id, player.isPlaying, liked, downloads,
                    numbered = kind == CollectionKind.ALBUM,
                    onPlay = { app.player.play(d.songs, it) },
                    onMore = { ui.show(SheetSpec.SongOptions(it, onSelect = { selection.start(it) })) },
                    selection = selection,
                )
                if (kind == CollectionKind.ALBUM) {
                    item {
                        Spacer(Modifier.height(24.dp))
                        val artist = d.subtitle.removeSuffix(" - Topic").ifBlank { d.songs.firstOrNull()?.artist.orEmpty() }
                        AlbumBio(d.title.removePrefix("Album - ").removePrefix("Albüm - "), artist)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + if (selection.active) 110.dp else 24.dp)) }
    }
    DetailBar((state as? Load.Ok<CollectionDetail>)?.data?.title.orEmpty(), listState, { ui.back() }, from = 280.dp, fillFrom = 8.dp)
    SelectionBars(selection, (state as? Load.Ok<CollectionDetail>)?.data?.songs.orEmpty())
    }
}

@Composable
fun ArtistScreen(name: String, thumb: String?) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    var reload by remember(name) { mutableIntStateOf(0) }
    var showAll by remember(name) { mutableStateOf(false) }
    val state by produceState(app.youtube.artistNow(name)?.let { Load.Ok(it) } ?: Load.Loading as Load<ArtistDetail>, name, thumb, reload) {
        app.youtube.artistNow(name)?.let { value = Load.Ok(it); return@produceState }
        value = Load.Loading
        value = try {
            Load.Ok(app.youtube.artist(name, thumb))
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (err: Exception) {
            Load.Err(com.alideniz.adtmusic.util.friendlyError(err))
        }
    }
    val player by app.player.state.collectAsState()
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = remember(likedIds) { likedIds.toSet() }
    val bio by produceState<com.alideniz.adtmusic.data.Bio?>(null, name) {
        value = null
        value = app.wiki.artist(name)
    }
    // Kısa telefonlarda sanatçı adı ve oynatma araçları ilk ekrana daha yakın.
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val heroHeight = if (screenHeight in 1..740) (screenHeight * .53f).coerceAtLeast(260f).dp else 440.dp

    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().testTag("artist-catalog-list"), state = listState) {
        item {
            val art = (state as? Load.Ok<ArtistDetail>)?.data?.thumbnail ?: thumb
            val wikiImg = bio?.image
            // Büyük YouTube görseli başarısızsa özgün küçük görsel, ardından Wikipedia.
            // Hiçbiri yoksa yanlışlıkla bir şarkının kapağını sanatçı portresi diye gösterme.
            val candidates = remember(art, wikiImg) { listOfNotNull(art?.let(::hiRes), art, wikiImg).distinct() }
            var failed by remember(name, candidates) { mutableStateOf(emptySet<String>()) }
            val hero = candidates.firstOrNull { it !in failed }
            Box(Modifier.fillMaxWidth().height(heroHeight).clipToBounds().background(c.surface)) {
                if (hero != null) {
                    coil.compose.AsyncImage(
                        model = coil.request.ImageRequest.Builder(LocalContext.current).data(hero).crossfade(400)
                            // Wikimedia, tanıtıcı User-Agent olmadan görsel vermiyor
                            .apply { if (hero == wikiImg) addHeader("User-Agent", "ADTMusic/1.4 (https://github.com/alideniztartma/adt-music; Android)") }
                            .build(),
                        onError = { failed = failed + hero },
                        contentDescription = name,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        // Kaydırınca fotoğraf yarı hızda gider: derinlik hissi
                        modifier = Modifier.matchParentSize().graphicsLayer {
                            if (listState.firstVisibleItemIndex == 0) translationY = listState.firstVisibleItemScrollOffset * 0.4f
                        },
                    )
                } else {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                        AdtIcon(AdtIcons.Artist, null, tint = c.muted.copy(alpha = .38f), size = 94.dp)
                    }
                }
                Box(
                    Modifier.matchParentSize().background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                            0.22f to androidx.compose.ui.graphics.Color.Transparent,
                            0.55f to androidx.compose.ui.graphics.Color.Transparent,
                            0.82f to c.paper.copy(alpha = 0.75f),
                            1f to c.paper,
                        )
                    )
                )
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)) {
                    Txt("SANATÇI", AdtTheme.type.label, color = c.accent)
                    Spacer(Modifier.height(4.dp))
                    Txt(name, AdtTheme.type.hero, maxLines = 2)
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(10.dp))
                ArtistBioShort(name, bio)
                Spacer(Modifier.height(10.dp))
                FollowButton(name, art)
            }
            Spacer(Modifier.height(18.dp))
        }
        when (val s = state) {
            Load.Loading -> item { SkeletonRows(6) }
            is Load.Err -> item {
                MessageBlock("Sanatçı yüklenemedi", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
            }
            is Load.Ok -> {
                val d = s.data
                if (d.songs.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Btn("Radyo", { app.player.playRadio(d.songs.first()) }, Modifier.weight(1f), icon = AdtIcons.Radio, style = BtnStyle.ACCENT)
                            Btn("Karıştır", { app.player.play(d.songs, shuffle = true) }, Modifier.weight(1f), icon = AdtIcons.Shuffle, style = BtnStyle.OUTLINE)
                        }
                        Spacer(Modifier.height(24.dp))
                        SectionTitle(
                            "Popüler",
                            action = if (d.songs.size > 6) (if (showAll) "Daha az" else "Tümü") else null,
                            onAction = { showAll = !showAll },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    val shown = if (showAll) d.songs else d.songs.take(6)
                    songList(
                        shown, player.current?.id, player.isPlaying, liked, downloads, numbered = true,
                        onPlay = { app.player.play(d.songs, it) },
                        onMore = { ui.show(SheetSpec.SongOptions(it)) },
                    )
                } else item {
                    if (d.songsUnavailable) MessageBlock("Şarkılar yüklenemedi", "Bağlantını kontrol edip tekrar deneyebilirsin.",
                        icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
                    else MessageBlock("Şarkı bulunamadı", "Bu sanatçıya ait doğrulanabilen şarkı sonucu yok.")
                }
                if (d.albums.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(28.dp))
                        SectionTitle("Albümler ve tekliler")
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(d.albums.distinctBy { it.url }, key = { it.url }) { ref ->
                                CollectionCard(ref, { ui.navigate(Routes.collection(ref.url, ref.kind)) })
                            }
                        }
                    }
                } else if (d.albumsUnavailable) item {
                    MessageBlock("Albümler yüklenemedi", "Şarkıları dinleyebilirsin; albümleri yeniden dene.",
                        icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
                }
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
    DetailBar(name, listState, { ui.back() }, from = heroHeight - 110.dp, onArt = androidx.compose.ui.graphics.Color.White)
    }
}

/** Ruh hali / tür sayfası (ana sayfadaki kutucuklar). */
@Composable
fun MoodScreen(label: String, query: String) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    var reload by remember { mutableIntStateOf(0) }
    val state by produceState(app.youtube.moodNow(query)?.let { Load.Ok(it) } ?: Load.Loading as Load<Pair<List<Song>, List<CollectionRef>>>, query, reload) {
        app.youtube.moodNow(query)?.let { value = Load.Ok(it); return@produceState }
        value = Load.Loading
        value = runCatching {
            app.youtube.mood(query) {
                if (query == TRENDING_QUERY) app.youtube.trending() to emptyList()
                else kotlinx.coroutines.coroutineScope {
                    // İkisi birden aranır: sayfa iki arama kadar değil, en uzunu kadar bekler
                    val lists = async { app.youtube.searchCollections(query, SearchFilter.PLAYLISTS).take(10) }
                    app.youtube.searchSongs(query, 40) to lists.await()
                }
            }
        }.fold({ found ->
            // Aramalar bağlantı hatasında boş döner: sayfa boş kalmasın, nedenini söylesin
            if (found.first.isEmpty() && found.second.isEmpty()) Load.Err(
                if (app.network.online.value) "YouTube Music şu an sonuç vermedi. Biraz sonra yeniden dene."
                else "İnternet yok. İndirdiğin şarkılar Kütüphane'de çalar."
            ) else Load.Ok(found)
        }, { Load.Err(com.alideniz.adtmusic.util.friendlyError(it)) })
    }
    val player by app.player.state.collectAsState()
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = remember(likedIds) { likedIds.toSet() }

    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenHeader(label, onBack = { ui.back() }) }
        when (val s = state) {
            Load.Loading -> item { SkeletonRows(8) }
            is Load.Err -> item {
                MessageBlock("Yüklenemedi", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
            }
            is Load.Ok -> {
                val (songs, lists) = s.data
                item {
                    PlayButtons(songs)
                    Spacer(Modifier.height(10.dp))
                }
                if (lists.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        SectionTitle("Listeler")
                        Spacer(Modifier.height(14.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(lists.distinctBy { it.url }, key = { it.url }) { ref ->
                                CollectionCard(ref, { ui.navigate(Routes.collection(ref.url, ref.kind)) })
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        SectionTitle("Şarkılar")
                        Spacer(Modifier.height(8.dp))
                    }
                }
                songList(
                    songs, player.current?.id, player.isPlaying, liked, downloads,
                    numbered = query == TRENDING_QUERY,
                    onPlay = { app.player.play(songs, it) },
                    onMore = { ui.show(SheetSpec.SongOptions(it)) },
                )
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

/** Kullanıcının kendi çalma listesi. */
@Composable
fun LocalPlaylistScreen(id: Long) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val playlist by remember(id) { app.dao.playlist(id) }.collectAsState(initial = null)
    val entities by remember(id) { app.dao.playlistSongs(id) }.collectAsState(initial = null)
    val songs = remember(entities) { entities.orEmpty().map { it.toSong() } }
    val player by app.player.state.collectAsState()
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = remember(likedIds) { likedIds.toSet() }
    val name = playlist?.name ?: ""
    var query by rememberSaveable(id) { mutableStateOf("") }
    val selection = rememberSelection(id)
    val words = remember(query) { queryWords(query) }
    val shownSongs = remember(songs, words) { if (words.isEmpty()) songs else songs.filter { it.matchesQuery(words) } }
    val ideas = remember(id) { IdeasState() }

    fun editCover() = ui.show(
        SheetSpec.PlaylistCover(
            id, name, songs.size, songs.map { it.thumbnail }.take(12),
            hasCustom = playlist?.coverPath != null,
        )
    )
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            val customCover = playlist?.coverPath
            CoverHeader(customCover ?: songs.firstOrNull()?.thumbnail, { size ->
                val m = size.press(label = "Kapak oluştur") { editCover() }
                if (customCover != null) Cover(customCover, m) else MosaicCover(songs.map { it.thumbnail }, m)
            }) {
                Txt("ÇALMA LİSTEN", AdtTheme.type.label, color = c.accent)
                Spacer(Modifier.height(6.dp))
                Txt(name, AdtTheme.type.display, maxLines = 3)
                Spacer(Modifier.height(8.dp))
                val description = playlist?.description.orEmpty()
                if (description.isNotBlank()) {
                    Txt(
                        description,
                        AdtTheme.type.body,
                        color = c.ink,
                        modifier = Modifier.press(label = "Açıklamayı düzenle") {
                            ui.show(SheetSpec.EditPlaylist(id, name, description))
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                val total = songs.sumOf { it.durationSec.coerceAtLeast(0) }
                Txt(
                    listOfNotNull("${songs.size} şarkı", formatDuration(total).ifBlank { null }).joinToString(" · "),
                    AdtTheme.type.body, color = c.muted,
                )
            }
            Spacer(Modifier.height(18.dp))
            if (songs.isNotEmpty()) {
                PlayButtons(songs) {
                    DownloadButton(aggregateDownload(songs, downloads), {
                        app.downloads.downloadAll(songs)
                        app.toast("İndirme sırasına alındı")
                    })
                    IconBtn(AdtIcons.Queue, "Sıraya ekle", { app.player.addToQueue(songs) })
                }
                if (songs.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ListFilterField(query, { query = it }, Modifier.weight(1f))
                        Spacer(Modifier.width(4.dp))
                        IconBtn(AdtIcons.DragHandle, "Sırala", { ui.show(SheetSpec.SortPlaylist(id, name)) })
                    }
                }
                Spacer(Modifier.height(14.dp))
                Line()
            }
        }
        if (entities == null) {
            item { SkeletonRows(6) }
        } else if (songs.isEmpty() && playlist != null) {
            item {
                MessageBlock(
                    "Liste boş",
                    "Bir şarkının yanındaki üç noktaya dokun ve \"Çalma listesine ekle\"yi seç.",
                    icon = AdtIcons.PlaylistAdd,
                    action = "Şarkı ara",
                    onAction = { ui.navigate(Routes.SEARCH) },
                )
            }
        }
        if (songs.isNotEmpty() && shownSongs.isEmpty()) {
            item { MessageBlock("Sonuç yok", "\"$query\" bu listede bulunamadı.", icon = AdtIcons.Search) }
        }
        songList(
            shownSongs, player.current?.id, player.isPlaying, liked, downloads, numbered = words.isEmpty(),
            onPlay = { app.player.play(shownSongs, it) },
            onMore = { ui.show(SheetSpec.SongOptions(it, playlistId = id, onSelect = { selection.start(it) })) },
            selection = selection,
        )
        if (words.isEmpty() && !selection.active) listIdeas(ideas, songs, player.current?.id, player.isPlaying, liked, downloads,
            onPlay = { l, i -> app.player.play(l, i) },
            onMore = { ui.show(SheetSpec.SongOptions(it)) },
            onAdd = { s -> app.appScope.launch { app.dao.addToPlaylist(id, s); app.toast("Listeye eklendi: ${s.title}") } })
        item { Spacer(Modifier.height(LocalBottomInset.current + if (selection.active) 110.dp else 24.dp)) }
    }
    DetailBar(name, listState, { ui.back() }, from = 280.dp, fillFrom = 8.dp) {
        IconBtn(AdtIcons.More, "Liste seçenekleri", { ui.show(SheetSpec.PlaylistMenu(id, onDeleted = { ui.back() })) })
    }
    SelectionBars(selection, shownSongs, songs, RemoveAction("Çıkar", AdtIcons.Trash) { picked ->
        app.appScope.launch {
            val before = app.dao.playlistSongsOnce(id).map { it.toSong() }
            picked.forEach { app.dao.removeFromPlaylist(id, it.id) }
            app.toastUndo(if (picked.size == 1) "Listeden çıkarıldı: ${picked[0].title}" else "${picked.size} şarkı listeden çıkarıldı") {
                app.appScope.launch { app.dao.replacePlaylistSongs(id, before) }
            }
        }
    })
    }
}

/** Liste sonundaki öneriler; listenin sonuna inilene kadar hiçbir şey istenmez. */
private class IdeasState {
    var round by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var songs by mutableStateOf<List<Song>>(emptyList())
    var loadedRound = -1
}

private const val IDEAS_SHOWN = 6

private fun androidx.compose.foundation.lazy.LazyListScope.listIdeas(
    st: IdeasState,
    songs: List<Song>,
    currentId: String?,
    isPlaying: Boolean,
    liked: Set<String>,
    downloads: Map<String, com.alideniz.adtmusic.playback.DlInfo>,
    onPlay: (List<Song>, Int) -> Unit,
    onMore: (Song) -> Unit,
    onAdd: (Song) -> Unit,
) {
    if (songs.size < 3) return
    val have = songs.mapTo(HashSet()) { it.id }
    val shown = st.songs.filter { it.id !in have }.take(IDEAS_SHOWN)
    item(key = "oneri-baslik") {
        val app = LocalContext.current.container
        val online by app.network.online.collectAsState()
        // Eklene eklene azalınca kendiliğinden yenileri gelir
        LaunchedEffect(st.round, online, shown.size < 2) {
            if (!online || (st.loadedRound == st.round && shown.size >= 2)) return@LaunchedEffect
            if (st.loadedRound == st.round) { if (st.songs.isNotEmpty()) st.round++; return@LaunchedEffect }
            st.loading = true
            try { app.listIdeas.load(songs, st.round).let { if (it.isNotEmpty()) st.songs = it }; st.loadedRound = st.round } finally { st.loading = false }
        }
        if (shown.isNotEmpty() || st.loading) Column {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 26.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("Bunlar da yakışır", AdtTheme.type.title)
                    Txt("Listendeki şarkılara göre", AdtTheme.type.caption, color = AdtTheme.colors.muted)
                }
                IconBtn(AdtIcons.Refresh, "Başka öneriler", { if (!st.loading) st.round++ }, tint = AdtTheme.colors.muted, size = 40.dp, iconSize = 20.dp)
            }
            if (st.loading) SkeletonRows(4)
        }
    }
    if (!st.loading) itemsIndexed(shown, key = { _, s -> "oneri-${s.id}" }) { i, s ->
        SongRow(
            song = s, onClick = { onPlay(shown, i) }, onMore = { onMore(s) },
            isCurrent = currentId == s.id, isPlaying = isPlaying, liked = s.id in liked, download = downloads[s.id],
            onAdd = { onAdd(s) },
        )
    }
}

/** Dört kapaktan oluşan kare liste görseli. */
@Composable
fun MosaicCover(urls: List<String?>, modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = AdtTheme.shape) {
    val c = AdtTheme.colors
    val distinct = urls.filterNotNull().distinct()
    if (distinct.size < 4) {
        Box(modifier.clip(shape).background(c.surface), contentAlignment = Alignment.Center) {
            if (distinct.isNotEmpty()) Cover(distinct.first(), Modifier.fillMaxSize(), shape = RectangleShape)
            else AdtIcon(AdtIcons.Note, null, tint = c.accent, modifier = Modifier.fillMaxSize(0.42f))
        }
        return
    }
    Column(modifier.clip(shape)) {
        for (r in 0..1) Row(Modifier.weight(1f)) {
            for (k in 0..1) Cover(distinct[r * 2 + k], Modifier.weight(1f).aspectRatio(1f), shape = RectangleShape)
        }
    }
}

/** Bir listenin toplam indirme durumu: hepsi indiyse tik, iniyorsa ortalama ilerleme. */
fun aggregateDownload(songs: List<Song>, downloads: Map<String, com.alideniz.adtmusic.playback.DlInfo>): com.alideniz.adtmusic.playback.DlInfo? {
    if (songs.isEmpty()) return null
    val infos = songs.map { downloads[it.id] }
    if (infos.all { it?.state == DlState.DONE }) return com.alideniz.adtmusic.playback.DlInfo(DlState.DONE, 1f)
    val active = infos.any { it?.state == DlState.DOWNLOADING || it?.state == DlState.QUEUED }
    if (!active) return null
    val progress = infos.sumOf { (if (it?.state == DlState.DONE) 1f else it?.progress ?: 0f).toDouble() } / songs.size
    return com.alideniz.adtmusic.playback.DlInfo(DlState.DOWNLOADING, progress.toFloat())
}

/** Sanatçıyı takip et / takibi bırak. Takip ettiklerin ana sayfada "Takip ettiklerinden" rafında görünür. */
@Composable
fun FollowButton(name: String, thumbnail: String?) {
    val app = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val followed by app.followed.collectAsState()
    val isFollowing = name in followed
    androidx.compose.animation.AnimatedContent(
        targetState = isFollowing,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
                androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.6f), initialScale = 0.9f)) togetherWith
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
        },
        label = "follow",
    ) { following ->
        Btn(
            if (following) "Takip ediliyor" else "Takip et",
            {
                scope.launch {
                    if (following) {
                        app.dao.unfollow(name)
                    } else {
                        app.dao.follow(com.alideniz.adtmusic.data.db.FollowedArtistEntity(name, thumbnail))
                        app.toast("$name takip ediliyor")
                    }
                }
            },
            icon = if (following) AdtIcons.Following else AdtIcons.FollowAdd,
            style = if (following) BtnStyle.OUTLINE else BtnStyle.INK,
            height = 42.dp,
        )
    }
}


/** YouTube/Google görsel adresini büyük boyuta çevirir (ör. =w120-h120 → =w1080-h1080). */
private fun hiRes(url: String): String =
    if (url.contains("googleusercontent.com") || url.contains("ggpht.com")) url.replace(Regex("=w\\d+-h\\d+"), "=w1080-h1080").replace(Regex("=s\\d+"), "=s1080")
    else url
