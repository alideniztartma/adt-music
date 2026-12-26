package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.alideniz.adtmusic.util.formatListenTime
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

    fun newPlaylist() = ui.show(
        SheetSpec.Input("Yeni çalma listesi", "", "Oluştur") { name ->
            scope.launch {
                val id = app.dao.createPlaylistWith(name.ifBlank { "Yeni çalma listesi" }, emptyList(), null)
                ui.navigate(Routes.playlist(id))
            }
        }
    )

    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt("Kütüphane", AdtTheme.type.display, modifier = Modifier.weight(1f))
                IconBtn(
                    AdtIcons.Incognito, if (incognito) "Gizli modu kapat" else "Gizli mod",
                    {
                        app.settings.pauseHistory.set(!incognito)
                        app.toast(if (!incognito) "Gizli mod açık: dinlediklerin kaydedilmez" else "Gizli mod kapandı")
                    },
                    tint = if (incognito) c.accent else c.ink,
                )
                IconBtn(AdtIcons.Settings, "Ayarlar", { ui.navigate(Routes.SETTINGS) })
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
                Modifier.fillMaxWidth().padding(start = 28.dp, end = 20.dp, top = 26.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(
                    if (playlists.isEmpty()) "ÇALMA LİSTELERİM" else "ÇALMA LİSTELERİM · ${playlists.size}",
                    AdtTheme.type.label, color = c.accent, modifier = Modifier.weight(1f),
                )
                TextLink("+ Yeni", { newPlaylist() })
            }
        }
        if (stored == null) {
            item { SkeletonRows(3) }
        } else if (playlists.isEmpty()) {
            item {
                MessageBlock(
                    "Henüz listen yok",
                    "Kendi listelerini oluştur ya da bir albümü kaydet.",
                    icon = AdtIcons.PlaylistAdd,
                    action = "Liste oluştur",
                    onAction = { newPlaylist() },
                )
            }
        } else {
            item {
                val shown = if (allPlaylists) playlists else playlists.take(PLAYLIST_PREVIEW)
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface)) {
                    shown.forEachIndexed { i, p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressRow(label = p.playlist.name) { ui.navigate(Routes.playlist(p.playlist.id)) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val art = Modifier.size(52.dp)
                            if (p.cover != null) Cover(p.cover, art, shape = premiumShape(10.dp)) else MosaicCover(emptyList(), art, premiumShape(10.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Txt(p.playlist.name, AdtTheme.type.bodyStrong, maxLines = 1)
                                Txt(
                                    listOfNotNull("${p.songCount} şarkı", p.playlist.description.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() })
                                        .joinToString(" · "),
                                    AdtTheme.type.caption, color = c.muted, maxLines = 1,
                                )
                            }
                            AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
                        }
                        if (i < shown.lastIndex) Box(Modifier.padding(start = 78.dp).fillMaxWidth().height(1.dp).background(c.line))
                    }
                    if (playlists.size > PLAYLIST_PREVIEW) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                        Row(
                            Modifier.fillMaxWidth().press(label = if (allPlaylists) "Daha az göster" else "Tümünü gör") { allPlaylists = !allPlaylists }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Txt(
                                if (allPlaylists) "Daha az göster" else "Tümünü gör (${playlists.size})",
                                AdtTheme.type.bodyStrong, color = c.accent,
                            )
                        }
                    }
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

private class LibraryEntry(val icon: ImageVector, val title: String, val subtitle: String, val count: String = "", val onClick: () -> Unit)

/** Küçük başlık ve altında yuvarlak köşeli bir kart içinde satırlar (Ayarlar'daki gibi). */
@Composable
private fun LibraryCluster(label: String, entries: List<LibraryEntry>) {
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
                }
                Spacer(Modifier.height(14.dp))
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
                    onMore = { if (selection.active) selection.toggle(s.id) else ui.show(SheetSpec.SongOptions(s, onSelect = { selection.start(s) })) },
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
    val ui = LocalAppUi.current
    val states by app.downloads.states.collectAsState()
    val ids = remember(states) { states.keys.toList() }
    val entities by remember(ids) { app.dao.songsByIdsFlow(ids) }.collectAsState(initial = null)
    val songs = remember(entities, states) {
        val found = entities ?: return@remember null
        val order = states.entries.sortedBy { if (it.value.state == DlState.DONE) 1 else 0 }.map { it.key }
        val map = found.associateBy { it.id }
        order.mapNotNull { map[it]?.toSong() }
    }
    val done = states.count { it.value.state == DlState.DONE }
    val active = states.count { it.value.state == DlState.DOWNLOADING || it.value.state == DlState.QUEUED }
    SongListScreen(
        title = "İndirilenler",
        subtitle = buildString {
            append("$done şarkı · ${formatBytes(app.media.downloadCacheBytes())}")
            if (active > 0) append(" · $active indiriliyor")
        },
        songs = songs,
        emptyTitle = "İndirme yok",
        emptyMessage = "Bir şarkının menüsünden \"İndir\"i seç; internetsiz de dinlersin.",
        emptyIcon = AdtIcons.Download,
        extra = {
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
        subtitle = if (paused) "Geçmiş kaydı duraklatıldı" else "Yalnızca bu cihazda saklanır",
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
fun StatsScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val plays by remember { app.dao.totalPlays() }.collectAsState(initial = 0)
    val listenMs by remember { app.dao.totalListenMs() }.collectAsState(initial = 0L)
    val distinct by remember { app.dao.distinctSongs() }.collectAsState(initial = 0)
    val topSongs by remember { app.dao.topSongs(10) }.collectAsState(initial = null)
    val topArtists by remember { app.dao.topArtists(8) }.collectAsState(initial = emptyList())
    val songs = remember(topSongs) { topSongs.orEmpty().map { it.toSong() } }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader("İstatistikler", "Tamamen cihazında hesaplanır", onBack = { ui.back() })
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigNumber(formatListenTime(listenMs), "dinleme", Modifier.weight(1f))
                BigNumber(plays.toString(), "çalma", Modifier.weight(1f))
                BigNumber(distinct.toString(), "şarkı", Modifier.weight(1f))
            }
            Spacer(Modifier.height(32.dp))
        }
        if (topArtists.isNotEmpty()) {
            item {
                Txt("En çok dinlediğin sanatçılar", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
            }
            val max = topArtists.maxOf { it.plays }.coerceAtLeast(1)
            itemsIndexed(topArtists, key = { _, a -> "a-${a.artist}" }) { i, a ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .pressRow(label = a.artist) { ui.navigate(Routes.artist(a.artist, null)) }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt("%02d".format(i + 1), AdtTheme.type.caption, color = c.faint, modifier = Modifier.width(30.dp))
                        Txt(a.artist, AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f), maxLines = 1)
                        Txt("${a.plays}", AdtTheme.type.caption, color = c.muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.padding(start = 30.dp).fillMaxWidth().height(6.dp).clip(AdtTheme.smallShape).background(c.surface)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(a.plays.toFloat() / max).clip(AdtTheme.smallShape).background(if (i == 0) c.accent else c.ink))
                    }
                }
            }
            item { Spacer(Modifier.height(28.dp)) }
        }
        if (songs.isNotEmpty()) {
            item {
                Txt("En çok dinlediğin şarkılar", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(8.dp))
            }
            itemsIndexed(songs, key = { _, s -> "ts-${s.id}" }) { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SongRow(
                            song = s,
                            onClick = { app.player.play(songs, i) },
                            onMore = { ui.show(SheetSpec.SongOptions(s)) },
                            index = i + 1,
                        )
                    }
                }
            }
        } else if (topSongs == null) {
            item { SkeletonRows(6) }
        } else {
            item { MessageBlock("Henüz veri yok", "Biraz müzik dinle, istatistiklerin burada oluşsun.", icon = AdtIcons.Stats) }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

@Composable
private fun BigNumber(value: String, label: String, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    Column(modifier.clip(AdtTheme.shape).background(c.surface).padding(14.dp)) {
        Txt(value, AdtTheme.type.title, maxLines = 1)
        Txt(label.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.muted, maxLines = 1)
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
                    scope.launch { app.dao.unfollow(a.name) }
                    app.toast("${a.name} takipten çıkarıldı")
                }, tint = c.faint, iconSize = 18.dp)
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}
