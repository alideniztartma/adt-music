package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.playback.DlState
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.DownloadButton
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.ListFilterField
import com.alideniz.adtmusic.ui.components.matchesQuery
import com.alideniz.adtmusic.ui.components.matchesTextQuery
import com.alideniz.adtmusic.ui.components.queryWords
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.RemoveAction
import com.alideniz.adtmusic.ui.components.SelectionBars
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.rememberSelection
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatBytes
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.alideniz.adtmusic.data.sortedAs
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.rememberLazyListState
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.pressRow
import com.alideniz.adtmusic.ui.components.DetailBar
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val likedIds by app.likedIds.collectAsState()
    val stored by app.library.playlists.collectAsState()
    val pinned = app.library.pinned.collectAsState().value.orEmpty()
    val playlists = stored.orEmpty()
    val downloads by app.downloads.states.collectAsState()
    val totalPlays by app.library.totalPlays.collectAsState()
    val doneCount = remember(downloads) { downloads.count { it.value.state == DlState.DONE } }
    val followed by app.followed.collectAsState()
    val momentCount by app.library.momentCount.collectAsState()
    val listState = rememberLazyListState()
    ScrollTopEffect(listState)
    val incognito by app.settings.pauseHistory.flow.collectAsState()
    var allPlaylists by rememberSaveable { mutableStateOf(false) }
    var playlistQuery by rememberSaveable { mutableStateOf("") }
    val words = remember(playlistQuery) { queryWords(playlistQuery) }
    val matching = remember(playlists, words) {
        playlists.filter { p ->
            matchesTextQuery("${p.playlist.name} ${p.playlist.description}", words)
        }
    }
    val filtering = words.isNotEmpty()

    fun newPlaylist() = ui.show(
        SheetSpec.Input("Yeni çalma listesi", "", "Oluştur") { name ->
            scope.launch {
                val id = app.dao.createPlaylistWith(name.ifBlank { "Yeni çalma listesi" }, emptyList(), null)
                ui.navigate(Routes.playlist(id))
            }
        }
    )

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), state = listState) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt("Kütüphane", AdtTheme.type.display, modifier = Modifier.weight(1f))
                IconBtn(
                    AdtIcons.Incognito, if (incognito) "Gizli modu kapat" else "Gizli mod",
                    {
                        val on = !app.settings.pauseHistory.value
                        app.settings.pauseHistory.set(on)
                        app.toast(if (on) "Gizli mod açık: dinlediklerin kaydedilmez" else "Gizli mod kapandı")
                    },
                    tint = if (incognito) c.accent else c.ink,
                )
                IconBtn(AdtIcons.Settings, "Ayarlar", { ui.navigate(Routes.SETTINGS) })
                ProfileButton()
            }
            if (incognito) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp).clip(AdtTheme.smallShape).background(c.ink).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AdtIcon(AdtIcons.Incognito, null, tint = c.paper, size = 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Txt("GİZLİ MOD AÇIK", AdtTheme.type.label, color = c.paper)
                }
            }
            Spacer(Modifier.height(16.dp))
            // Sık açılanlar: büyük sayılarla dört kutu
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LibraryTile(AdtIcons.Heart, "Beğenilenler", likedIds.size.toString(), Modifier.weight(1f)) { ui.navigate(Routes.LIKED) }
                    LibraryTile(AdtIcons.Download, "İndirilenler", doneCount.toString(), Modifier.weight(1f)) { ui.navigate(Routes.DOWNLOADS) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LibraryTile(AdtIcons.History, "Geçmiş", totalPlays?.toString().orEmpty(), Modifier.weight(1f)) { ui.navigate(Routes.HISTORY) }
                    LibraryTile(AdtIcons.Moment, "Anıların", momentCount?.toString().orEmpty(), Modifier.weight(1f)) { ui.navigate(Routes.MOMENTS) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(
                    if (playlists.isEmpty()) "ÇALMA LİSTELERİM" else "ÇALMA LİSTELERİM · ${playlists.size}",
                    AdtTheme.type.label, color = c.accent, modifier = Modifier.weight(1f),
                )
                TextLink("Aktar", { ui.navigate(Routes.IMPORT) })
                Spacer(Modifier.width(18.dp))
                TextLink("+ Yeni", { newPlaylist() })
            }
        }
        if (stored == null) {
            item { SkeletonRows(3) }
        } else if (playlists.isEmpty()) {
            item {
                MessageBlock(
                    "Henüz listen yok",
                    "Spotify ya da YouTube'daki listelerini getirebilir, yenisini + Yeni'den oluşturabilirsin.",
                    icon = AdtIcons.PlaylistAdd,
                    action = "Listemi getir",
                    onAction = { ui.navigate(Routes.IMPORT) },
                )
            }
        } else {
            if (playlists.size > PLAYLIST_PREVIEW || filtering) item {
                ListFilterField(playlistQuery, { playlistQuery = it }, Modifier.padding(horizontal = 16.dp, vertical = 5.dp), "Listelerimde ara")
            }
            if (filtering && matching.isNotEmpty()) item {
                Txt("${matching.size} eşleşen liste", AdtTheme.type.caption, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = c.muted)
            }
            if (matching.isEmpty()) item {
                Txt("Bu adla liste bulunamadı.", AdtTheme.type.body, Modifier.padding(horizontal = 24.dp, vertical = 16.dp), color = c.muted)
            }
            val shown = if (allPlaylists || filtering) matching else matching.take(PLAYLIST_PREVIEW)
            val hasMoreRow = !filtering && playlists.size > PLAYLIST_PREVIEW
            // Büyük kütüphanelerde yalnızca ekrandaki listeler kurulur; her satır kendi sabit kimliğine sahip.
            itemsIndexed(shown, key = { _, p -> "playlist-${p.playlist.id}" }) { i, p ->
                val corner = premiumShape(18.dp)
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) corner.topStart else androidx.compose.foundation.shape.ZeroCornerSize,
                    topEnd = if (i == 0) corner.topEnd else androidx.compose.foundation.shape.ZeroCornerSize,
                    bottomStart = if (i == shown.lastIndex && !hasMoreRow) corner.bottomStart else androidx.compose.foundation.shape.ZeroCornerSize,
                    bottomEnd = if (i == shown.lastIndex && !hasMoreRow) corner.bottomEnd else androidx.compose.foundation.shape.ZeroCornerSize,
                )
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape).background(c.surface)) {
                    Row(Modifier.fillMaxWidth()
                        .pressRow(label = p.playlist.name, onLongClick = { ui.show(SheetSpec.PlaylistMenu(p.playlist.id, fromLibrary = true)) }) { ui.navigate(Routes.playlist(p.playlist.id)) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val art = Modifier.size(52.dp)
                        if (p.cover != null) Cover(p.cover, art, shape = premiumShape(10.dp)) else MosaicCover(emptyList(), art, premiumShape(10.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(p.playlist.name, AdtTheme.type.bodyStrong, maxLines = 2)
                            Txt(listOfNotNull("${p.songCount} şarkı", p.playlist.description.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() })
                                .joinToString(" · "), AdtTheme.type.caption, color = c.muted, maxLines = 1)
                        }
                        if (p.playlist.id in pinned) { AdtIcon(AdtIcons.Pin, "Başa tutturuldu", tint = c.accent, size = 16.dp); Spacer(Modifier.width(6.dp)) }
                        AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
                    }
                    if (i < shown.lastIndex || hasMoreRow) Box(Modifier.padding(start = 78.dp).fillMaxWidth().height(1.dp).background(c.line))
                }
            }
            if (hasMoreRow) item(key = "more-lists") {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(bottomStart = AdtTheme.corner, bottomEnd = AdtTheme.corner))
                        .background(c.surface).press(label = if (allPlaylists) "Daha az göster" else "Tümünü gör") { allPlaylists = !allPlaylists }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Txt(if (allPlaylists) "Daha az göster" else "Tümünü gör (${playlists.size})", AdtTheme.type.bodyStrong, color = c.accent)
                }
            }
        }

        item {
            LibraryCluster(
                "SOSYAL",
                listOf(
                    LibraryEntry(AdtIcons.Account, "Arkadaşlar", "Birlikte dinle, mesajlaş, öneri gönder") { ui.navigate(Routes.FRIENDS) },
                    LibraryEntry(AdtIcons.Cassette, "Mixtape", "Arkadaşınla ortak liste") { ui.navigate(Routes.BLENDS) },
                ),
            )
            LibraryCluster(
                "SENİN İÇİN",
                listOf(
                    LibraryEntry(AdtIcons.Following, "Takip ettiğin sanatçılar", "Yeni çıkanlardan haberin olur", followed.size.toString()) { ui.navigate(Routes.FOLLOWING) },
                    LibraryEntry(AdtIcons.Wrapped, "ADT Wrapped", "Dinleme yılın, tek tek") { ui.navigate(Routes.WRAPPED) },
                    LibraryEntry(AdtIcons.Guess, "Şarkıyı tahmin et", "10 saniye dinle, hangisi olduğunu bul") { ui.navigate(Routes.GUESS) },
                ),
            )
            Spacer(Modifier.height(28.dp))
            SmartShelf()
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

/** Kütüphanenin üstünde ilk gösterilen liste sayısı; fazlası "Tümünü gör" ile açılır. */
private const val PLAYLIST_PREVIEW = 4

/** Sık açılan yerler: simge, büyük sayı ve ad. */
@Composable
private fun LibraryTile(icon: ImageVector, label: String, count: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Column(
        modifier
            .clip(premiumShape(18.dp))
            .background(c.surface)
            .press(label = label, onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(premiumShape(10.dp)).background(c.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                AdtIcon(icon, null, tint = c.accent, size = 18.dp)
            }
            Spacer(Modifier.weight(1f))
            Txt(count, AdtTheme.type.headline, maxLines = 1)
        }
        Spacer(Modifier.height(14.dp))
        Txt(label, AdtTheme.type.bodyStrong, maxLines = 1)
    }
}

internal class LibraryEntry(val icon: ImageVector, val title: String, val subtitle: String, val count: String = "", val onClick: () -> Unit)

/** Küçük başlık ve altında yuvarlak köşeli bir kart içinde satırlar (Ayarlar'daki gibi). */
@Composable
internal fun LibraryCluster(label: String, entries: List<LibraryEntry>) {
    val c = AdtTheme.colors
    Txt(label, AdtTheme.type.label, color = c.accent, modifier = Modifier.padding(start = 28.dp, end = 20.dp, top = 26.dp, bottom = 8.dp))
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface)) {
        entries.forEachIndexed { i, e ->
            Row(
                Modifier.fillMaxWidth().pressRow(label = e.title, onClick = e.onClick).padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(premiumShape(11.dp)).background(c.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    AdtIcon(e.icon, null, tint = c.accent, size = 20.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(e.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt(e.subtitle, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                if (e.count.isNotEmpty()) {
                    Txt(e.count, AdtTheme.type.bodyStrong, color = c.accent)
                    Spacer(Modifier.width(8.dp))
                }
                AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
            }
            if (i < entries.lastIndex) Box(Modifier.padding(start = 66.dp).fillMaxWidth().height(1.dp).background(c.line))
        }
    }
}

@Composable
fun SongListScreen(
    title: String,
    subtitle: String?,
    /** null: henüz okunmadı; "liste boş" yazısı yerine iskelet satırlar görünür. */
    songs: List<Song>?,
    emptyTitle: String,
    emptyMessage: String,
    emptyIcon: ImageVector,
    extra: (@Composable () -> Unit)? = null,
    /** Satırları gruplamak için (ör. geçmişte gün). Grup değişince başlık gösterilir. */
    groupOf: ((Int) -> String)? = null,
    /** Birden çok seçince, seçilenleri bu listeden kaldıran işlem. */
    remove: RemoveAction? = null,
    /** Şarkının menüsünde "Geçmişten çıkar" da bulunsun. */
    fromHistory: Boolean = false,
    /** Verilirse arama kutusunun altında sıra seçimi görünür. */
    sort: com.alideniz.adtmusic.data.Settings.Pref<String>? = null,
) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val loading = songs == null
    @Suppress("NAME_SHADOWING")
    val songs = songs.orEmpty()
    val now by remember { app.player.state.map { it.current?.id to it.isPlaying }.distinctUntilChanged() }
        .collectAsState(app.player.state.value.let { it.current?.id to it.isPlaying })
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = remember(likedIds) { likedIds.toSet() }
    var query by rememberSaveable { mutableStateOf("") }
    val words = remember(query) { queryWords(query) }
    // Görünen satırların asıl listedeki sırası
    val shown = remember(songs, words) {
        if (words.isEmpty()) songs.indices.toList()
        else songs.indices.filter { songs[it].matchesQuery(words) }
    }
    val shownSongs = remember(songs, shown) { shown.map { songs[it] } }
    val selection = rememberSelection()

    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            ScreenHeader(title, subtitle, space = true)
            if (songs.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Btn("Çal", { if (shownSongs.isNotEmpty()) app.player.play(shownSongs) }, icon = AdtIcons.Play, style = BtnStyle.ACCENT)
                    Btn("Karıştır", { if (shownSongs.isNotEmpty()) app.player.play(shownSongs, shuffle = true) }, icon = AdtIcons.Shuffle, style = BtnStyle.OUTLINE)
                    Spacer(Modifier.weight(1f))
                    extra?.invoke()
                }
                if (songs.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    ListFilterField(query, { query = it }, Modifier.padding(horizontal = 20.dp))
                    sort?.let { SortLine(it) }
                }
                Spacer(Modifier.height(if (sort != null && songs.size > 1) 6.dp else 14.dp))
                Line()
            }
        }
        if (loading) {
            item { SkeletonRows(8) }
        } else if (songs.isEmpty()) {
            item { MessageBlock(emptyTitle, emptyMessage, icon = emptyIcon) }
        } else if (shown.isEmpty()) {
            item { MessageBlock("Sonuç yok", "\"$query\" bu listede bulunamadı.", icon = AdtIcons.Search) }
        }
        itemsIndexed(shownSongs, key = { j, s -> "${shown[j]}-${s.id}" }) { j, s ->
            Column {
                groupOf?.let { g ->
                    val header = g(shown[j])
                    if (j == 0 || g(shown[j - 1]) != header) {
                        Txt(
                            header.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.muted,
                            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp),
                        )
                    }
                }
                SongRow(
                    song = s,
                    // Arama yokken tüm listeyi, varsa yalnızca bulunanları sıraya koy
                    onClick = { if (selection.active) selection.toggle(s.id) else app.player.play(shownSongs, j) },
                    onMore = { if (selection.active) selection.toggle(s.id) else ui.show(SheetSpec.SongOptions(s, onSelect = { selection.start(s) }, fromHistory = fromHistory)) },
                    selected = if (selection.active) s.id in selection.ids else null,
                    isCurrent = now.first == s.id,
                    isPlaying = now.second,
                    liked = s.id in liked,
                    download = downloads[s.id],
                )
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + if (selection.active) 110.dp else 24.dp)) }
    }
    DetailBar(title, listState, { ui.back() }, from = 36.dp)
    SelectionBars(selection, shownSongs, songs, remove)
    }
}

/** Listenin şimdiki sırası; dokununca değiştirilir. */
@Composable
private fun SortLine(pref: com.alideniz.adtmusic.data.Settings.Pref<String>) {
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val by = com.alideniz.adtmusic.core.SongSort.of(pref.flow.collectAsState().value)
    Row(
        Modifier.padding(start = 12.dp, top = 6.dp).clip(AdtTheme.smallShape)
            .press(label = "Sırala: ${by.label}") { ui.show(SheetSpec.SortSongs(pref)) }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdtIcon(AdtIcons.Sort, null, tint = c.muted, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        Txt(by.label, AdtTheme.type.caption, color = c.muted, maxLines = 1)
    }
}

@Composable
fun LikedScreen() {
    val app = LocalContext.current.container
    val liked by app.library.liked.collectAsState()
    val songs = liked.orEmpty()
    SongListScreen(
        title = "Beğenilenler",
        subtitle = liked?.let { "${it.size} şarkı" } ?: " ",
        songs = liked,
        emptyTitle = "Henüz beğeni yok",
        emptyMessage = "Çalan şarkıda kalbe dokun, burada birikir.",
        emptyIcon = AdtIcons.Heart,
        sort = app.settings.likedSort,
        extra = {
            val downloads by app.downloads.states.collectAsState()
            DownloadButton(aggregateDownload(songs, downloads), {
                app.downloads.downloadAll(songs)
                app.toast("Beğenilenler indiriliyor")
            })
        },
    )
}

@Composable
fun DownloadsScreen() {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val ui = LocalAppUi.current
    val states by app.downloads.states.collectAsState()
    val ids = remember(states) { states.keys.toList() }
    val entities by remember(ids) { app.dao.songsByIdsFlow(ids) }.collectAsState(initial = null)
    val by by app.settings.downloadsSort.flow.collectAsState()
    // Durumlar indirildikleri sırada durur: en son indirilen en üstte. İlerleme yüzdesi sırayı yeniden kurdurmaz.
    val order by produceState<List<Song>?>(null, entities, by) {
        val found = entities ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val map = found.associateBy { it.id }
            ids.asReversed().mapNotNull { map[it] }.sortedAs(com.alideniz.adtmusic.core.SongSort.of(by)).map { it.toSong() }
        }
    }
    // İnenler ve bekleyenler her sırada üstte
    val unfinished = remember(states) { states.filterValues { it.state != DlState.DONE }.keys.toSet() }
    val songs = remember(order, unfinished) { order?.sortedBy { if (it.id in unfinished) 0 else 1 } }
    val done = states.count { it.value.state == DlState.DONE }
    val active = states.count { it.value.state == DlState.DOWNLOADING || it.value.state == DlState.QUEUED }
    val failed = states.count { it.value.state == DlState.FAILED }
    SongListScreen(
        title = "İndirilenler",
        subtitle = buildString {
            append("$done şarkı · ${formatBytes(app.media.downloadCacheBytes())}")
            if (active > 0) append(" · $active indiriliyor")
            if (failed > 0) append(" · $failed inemedi")
        },
        songs = songs,
        emptyTitle = "İndirme yok",
        emptyMessage = "Bir şarkının menüsünden \"İndir\"i seç; internetsiz de dinlersin.",
        emptyIcon = AdtIcons.Download,
        sort = app.settings.downloadsSort,
        extra = {
            if (failed > 0) IconBtn(AdtIcons.Refresh, "İnemeyenleri yeniden dene", {
                if (app.network.online.value) { app.downloads.retryFailed(); app.toast("$failed şarkı yeniden deneniyor") } else app.toast("İnternet yok; bağlanınca yeniden dene")
            }, tint = c.accent)
            IconBtn(AdtIcons.Trash, "Tümünü sil", {
                ui.show(SheetSpec.Confirm("İndirmeler silinsin mi?", "İndirilen tüm şarkılar cihazdan silinecek.", "Tümünü sil") {
                    app.downloads.removeAll()
                })
            })
        },
        remove = RemoveAction("Sil", AdtIcons.Trash) { picked ->
            ui.show(SheetSpec.Confirm("İndirmeler silinsin mi?", "${picked.size} şarkı cihazdan silinir; çevrimdışı dinlenemez.", "Sil") {
                picked.forEach { app.downloads.remove(it.id) }
            })
        },
    )
}

@Composable
fun HistoryScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val scope = rememberCoroutineScope()
    val stored by app.library.history.collectAsState()
    val rows = stored.orEmpty()
    val paused by app.settings.pauseHistory.flow.collectAsState()
    val songs = remember(rows) { rows.map { it.song.toSong() } }
    val dayFormat = remember { SimpleDateFormat("d MMMM EEEE", Locale("tr")) }
    val days = remember(rows) { rows.map { dayLabel(it.playedAt, dayFormat) } }
    SongListScreen(
        title = "Geçmiş",
        subtitle = when {
            paused -> "Geçmiş kaydı duraklatıldı"
            app.account.signedIn -> "Hesabınla öbür cihazlarına da geçer"
            else -> "Yalnızca bu cihazda saklanır"
        },
        songs = songs.takeIf { stored != null },
        emptyTitle = "Geçmiş boş",
        emptyMessage = "Dinlediğin şarkılar burada görünür.",
        emptyIcon = AdtIcons.History,
        extra = {
            IconBtn(AdtIcons.Trash, "Geçmişi temizle", {
                ui.show(SheetSpec.Confirm("Geçmiş temizlensin mi?", "Dinleme geçmişin ve istatistiklerin silinecek.", "Temizle") {
                    app.appScope.launch { app.dao.clearHistoryAndStats(); com.alideniz.adtmusic.data.cloud.HistorySync.markCleared(app) }
                })
            })
        },
        groupOf = { i -> days[i] },
        fromHistory = true,
        remove = RemoveAction("Çıkar", AdtIcons.Trash) { picked -> app.forgetPlays(picked) },
    )
}

private fun dayLabel(at: Long, format: SimpleDateFormat): String {
    // Gün sınırı yerel saate göre (UTC'ye göre gece 03:00'te değişmesin)
    val dayMs = 24 * 3600_000L
    val tz = java.util.TimeZone.getDefault()
    val now = System.currentTimeMillis()
    val today = (now + tz.getOffset(now)) / dayMs
    val d = (at + tz.getOffset(at)) / dayMs
    return when (today - d) {
        0L -> "Bugün"
        1L -> "Dün"
        else -> format.format(Date(at))
    }
}

@Composable
fun FollowingScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val stored by remember { app.dao.followedArtists() }.collectAsState(initial = null)
    val artists = stored.orEmpty()
    val dateFormat = remember { SimpleDateFormat("d MMMM yyyy", Locale("tr")) }

    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenHeader("Sanatçıların", stored?.let { "${it.size} sanatçı takip ediyorsun" } ?: " ", onBack = { ui.back() }) }
        if (stored == null) {
            item { SkeletonRows(6, round = true) }
        } else if (artists.isEmpty()) {
            item {
                MessageBlock(
                    "Henüz kimseyi takip etmiyorsun",
                    "Bir sanatçının sayfasında \"Takip et\"e dokun. Yeni şarkıları ana sayfanda görünür.",
                    icon = AdtIcons.FollowAdd,
                    action = "Sanatçı ara",
                    onAction = { ui.navigate(Routes.SEARCH) },
                )
            }
        }
        items(artists, key = { it.name }) { a ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressRow(label = a.name) { ui.navigate(Routes.artist(a.name, a.thumbnail)) }
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(a.thumbnail, Modifier.size(60.dp), shape = androidx.compose.foundation.shape.CircleShape)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(a.name, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt("${dateFormat.format(Date(a.followedAt))} tarihinden beri", AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                IconBtn(AdtIcons.Close, "Takibi bırak", {
                    app.appScope.launch { app.dao.unfollow(a.name) }
                    app.toastUndo("${a.name} takipten çıkarıldı") { app.appScope.launch { app.dao.follow(a) } }
                }, tint = c.faint, iconSize = 18.dp)
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}
