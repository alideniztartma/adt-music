package com.alideniz.adtmusic.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.alideniz.adtmusic.core.SongSort
import com.alideniz.adtmusic.core.SheetMath
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.playback.DlState
import com.alideniz.adtmusic.playback.SleepTimer
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatMs
import kotlinx.coroutines.launch

@Composable
fun SheetHost(ui: AppUi) {
    val c = AdtTheme.colors
    val spec = ui.sheet
    var last by remember { mutableStateOf<SheetSpec?>(null) }
    if (spec != null) last = spec
    val visible = spec != null

    BackHandler(enabled = visible) { ui.dismiss() }

    // Panel parmakla aşağı çekilince ne kadar indiği (piksel) ve boyu
    val pulled = remember { Animatable(0f) }
    var height by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val reduce = AdtTheme.reduceMotion
    LaunchedEffect(spec) { if (spec != null) pulled.snapTo(0f) }
    fun pull(dy: Float) = scope.launch { pulled.snapTo((pulled.value + dy).coerceAtLeast(0f)) }
    fun release(velocity: Float) {
        if (SheetMath.dismisses(pulled.value, height.toFloat(), velocity)) ui.dismiss()
        else scope.launch { pulled.animateTo(0f, spring(stiffness = 600f)) }
    }
    // İçindeki liste en üstteyken aşağı çekmek paneli indirir
    val nested = remember(ui) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pulled.value <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                val used = available.y.coerceAtLeast(-pulled.value)
                pull(used)
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                pull(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled.value <= 0f) return Velocity.Zero
                release(available.y)
                return available
            }
        }
    }

    AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - (pulled.value / height.coerceAtLeast(1)).coerceIn(0f, 1f) * 0.8f }
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Kapat") { ui.dismiss() }
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible,
            enter = if (reduce) fadeIn(tween(120)) else slideInVertically(spring(dampingRatio = 0.92f, stiffness = 380f)) { it },
            exit = if (reduce) fadeOut(tween(120)) else slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it },
        ) {
            val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.88f
            val r = AdtTheme.corner * 1.7f
            val shape = if (r <= 0.dp) RectangleShape else RoundedCornerShape(topStart = r, topEnd = r)
            Column(
                Modifier
                    // Yatayda ve tablette panel boydan boya uzamaz
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxH)
                    .onSizeChanged { height = it.height }
                    .graphicsLayer { translationY = pulled.value }
                    .clip(shape)
                    .background(c.paper)
                    .border(1.dp, c.line, shape)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .nestedScroll(nested)
                    .draggable(
                        rememberDraggableState { pull(it) }, Orientation.Vertical,
                        onDragStopped = { release(it) },
                    )
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = 12.dp)
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(36.dp).height(4.dp).clip(AdtTheme.smallShape).background(c.faint))
                }
                when (val s = last) {
                    is SheetSpec.SongOptions -> SongOptionsContent(s, ui)
                    is SheetSpec.AddToPlaylist -> AddToPlaylistContent(s, ui)
                    SheetSpec.SleepTimer -> SleepTimerContent(ui)
                    is SheetSpec.Wake -> com.alideniz.adtmusic.ui.screens.WakeContent(s, ui)
                    SheetSpec.Speed -> SpeedContent(ui)
                    SheetSpec.Queue -> QueueContent(ui)
                    is SheetSpec.Input -> InputContent(s, ui)
                    is SheetSpec.AddMoment -> com.alideniz.adtmusic.ui.screens.AddMomentContent(s, ui)
                    is SheetSpec.Capsule -> com.alideniz.adtmusic.ui.screens.CapsuleContent(s, ui)
                    is SheetSpec.LyricsTools -> com.alideniz.adtmusic.ui.screens.LyricsToolsContent(s, ui)
                    SheetSpec.NotWanted -> com.alideniz.adtmusic.ui.screens.NotWantedContent(ui)
                    SheetSpec.News -> com.alideniz.adtmusic.ui.screens.NewsContent(ui)
                    SheetSpec.Update -> com.alideniz.adtmusic.ui.screens.UpdateContent(ui)
                    is SheetSpec.PlaylistMenu -> com.alideniz.adtmusic.ui.screens.PlaylistMenuContent(s, ui)
                    is SheetSpec.Confirm -> ConfirmContent(s, ui)
                    is SheetSpec.FriendMenu -> FriendMenuContent(s, ui)
                    is SheetSpec.SharedList -> com.alideniz.adtmusic.ui.screens.SharedListContent(s, ui)
                    is SheetSpec.EditPlaylist -> com.alideniz.adtmusic.ui.screens.EditPlaylistContent(s, ui)
                    is SheetSpec.SortSongs -> SortSongsContent(s, ui)
                    is SheetSpec.SortPlaylist -> com.alideniz.adtmusic.ui.screens.SortPlaylistContent(s, ui)
                    is SheetSpec.PlaylistCover -> com.alideniz.adtmusic.ui.screens.PlaylistCoverContent(s, ui)
                    is SheetSpec.Comments -> com.alideniz.adtmusic.ui.screens.CommentsContent(s, ui)
                    is SheetSpec.SongInfo -> com.alideniz.adtmusic.ui.screens.SongInfoContent(s, ui)
                    is SheetSpec.ShareSong -> com.alideniz.adtmusic.ui.screens.ShareSongContent(s, ui)
                    is SheetSpec.LyricCard -> com.alideniz.adtmusic.ui.screens.LyricCardContent(s, ui)
                    is SheetSpec.Recommend -> com.alideniz.adtmusic.ui.screens.RecommendContent(s, ui)
                    null -> Unit
                }
            }
        }
    }
}

@Composable
internal fun SheetItem(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = AdtTheme.colors.ink) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressRow(label = label, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdtIcon(icon, null, tint = tint, size = 22.dp)
        Spacer(Modifier.width(18.dp))
        Txt(label, AdtTheme.type.bodyStrong, color = tint)
    }
}

/** Panelin hangi şarkıyla ilgili olduğu: kapak, ad, sanatçı. */
@Composable
internal fun SheetSong(song: com.alideniz.adtmusic.data.Song, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(song.thumbnail, Modifier.size(56.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(song.title, AdtTheme.type.title, maxLines = 2)
            Txt(song.artist, AdtTheme.type.caption, color = AdtTheme.colors.muted, maxLines = 1)
        }
    }
}

/** Simge üstte, ad altta: yan yana duran küçük işlem kutusu. */
@Composable
internal fun ActionTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Column(
        modifier.clip(com.alideniz.adtmusic.ui.screens.premiumShape(16.dp)).background(c.surface).press(label = label, onClick = onClick).padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AdtIcon(icon, null, tint = c.accent, size = 24.dp)
        Spacer(Modifier.height(8.dp))
        Txt(label, AdtTheme.type.caption, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun SheetTitle(text: String) {
    Txt(text, AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
}

@Composable
private fun SongOptionsContent(spec: SheetSpec.SongOptions, ui: AppUi) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val song = spec.song
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = song.id in likedIds
    val dl = downloads[song.id]

    Row(verticalAlignment = Alignment.CenterVertically) {
        SheetSong(song, Modifier.weight(1f))
        IconBtn(
            if (liked) AdtIcons.HeartFilled else AdtIcons.Heart, if (liked) "Beğenilenlerden çıkar" else "Beğen",
            {
                app.appScope.launch {
                    app.dao.ensureSong(song)
                    app.dao.setLiked(song.id, if (liked) null else System.currentTimeMillis())
                }
            },
            tint = if (liked) c.accent else c.ink, iconSize = 24.dp,
        )
        Spacer(Modifier.width(14.dp))
    }
    // En çok kullanılanlar yan yana, gerisi altta: menü ekranı doldurmasın
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val tile = Modifier.weight(1f).fillMaxHeight() // büyük yazıda biri iki satıra inerse hepsi eşit kalsın
        ActionTile(AdtIcons.PlayNext, "Sıradaki yap", tile) { app.player.playNext(song); ui.dismiss() }
        ActionTile(AdtIcons.Queue, "Sıraya ekle", tile) { app.player.addToQueue(listOf(song)); ui.dismiss() }
        ActionTile(AdtIcons.PlaylistAdd, "Listeye ekle", tile) { ui.show(SheetSpec.AddToPlaylist(listOf(song))) }
        when (dl?.state) {
            DlState.DONE -> ActionTile(AdtIcons.Trash, "İndirmeyi sil", tile) {
                ui.show(SheetSpec.Confirm("İndirme silinsin mi?", "\"${song.title}\" cihazdan silinir; çevrimdışı dinlenemez.", "Sil") { app.downloads.remove(song.id) })
            }
            DlState.DOWNLOADING, DlState.QUEUED -> ActionTile(AdtIcons.Close, "İptal %${((dl?.progress ?: 0f) * 100).toInt()}", tile) { app.downloads.remove(song.id); ui.dismiss() }
            else -> ActionTile(AdtIcons.Download, "İndir", tile) { app.downloads.download(song); app.toast("İndirme başladı"); ui.dismiss() }
        }
    }
    Spacer(Modifier.height(4.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SheetItem(AdtIcons.Radio, "Radyo başlat", { app.player.playRadio(song); ui.dismiss() })
        spec.onSelect?.let { select -> SheetItem(AdtIcons.Check, "Birden çok seç", { select(); ui.dismiss() }) }
        if (song.artist.isNotBlank()) {
            SheetItem(AdtIcons.Artist, "Sanatçıya git", { ui.navigate(Routes.artist(song.artist, null)) })
        }
        if (spec.playlistId != null) {
            SheetItem(AdtIcons.Trash, "Bu listeden çıkar", {
                val list = spec.playlistId
                app.appScope.launch {
                    val before = app.dao.playlistSongsOnce(list).map { it.toSong() }
                    app.dao.removeFromPlaylist(list, song.id)
                    app.toastUndo("Listeden çıkarıldı: ${song.title}") { app.appScope.launch { app.dao.replacePlaylistSongs(list, before) } }
                }
                ui.dismiss()
            })
        }
        if (spec.fromHistory) SheetItem(AdtIcons.History, "Geçmişten çıkar", { app.forgetPlays(listOf(song)); ui.dismiss() })
        if (spec.queueIndex != null) {
            SheetItem(AdtIcons.Close, "Sıradan çıkar", { app.player.removeAt(spec.queueIndex, song.id); ui.dismiss() })
        }
        // Beğendiğin ya da kendi listendeki şarkı zaten senin seçimin: orada sorulmaz
        if (!liked && spec.playlistId == null) {
            if (app.notWanted.songs.collectAsState().value.none { it.id == song.id }) SheetItem(AdtIcons.NotWanted, "Bir daha önerme", {
                app.notWanted.add(song); app.player.dropUnwanted(song.id)
                app.toastUndo("Artık önerilmeyecek: ${song.title}") { app.notWanted.remove(song.id) }
                ui.dismiss()
            }) else SheetItem(AdtIcons.Plus, "Yeniden önerilebilsin", { app.notWanted.remove(song.id); app.toast("Yeniden önerilebilir"); ui.dismiss() })
        }
        // Yanlış ya da hoşa gitmeyen klip: bu şarkıda hep kapak görünsün
        if (app.clips.showing.collectAsState().value == song.id) SheetItem(AdtIcons.Close, "Bu şarkıda hareketli kapağı kapat", {
            app.clips.block(song.id)
            app.toastUndo("Bu şarkıda kapak görünecek") { app.clips.unblock(song.id) }
            ui.dismiss()
        })
        // Birlikte dinlerken müzik iki telefonda birden durmasın diye klip o sırada açılmaz
        if (app.listen.session.collectAsState().value == null) SheetItem(AdtIcons.Clip, "Klibi izle", {
            ui.dismiss()
            app.toast("Klip aranıyor…")
            app.appScope.launch {
                val clip = app.clips.findToWatch(song)
                if (clip != null) com.alideniz.adtmusic.ClipActivity.open(context, song, clip)
                else app.toast(if (app.network.online.value) "Bu şarkının resmî klibini bulamadım" else "Klip için internet gerekli")
            }
        })
        SheetItem(AdtIcons.Alarm, "Bununla uyan", { ui.show(SheetSpec.Wake(song)) })
        SheetItem(AdtIcons.Info, "Şarkı hakkında", { ui.show(SheetSpec.SongInfo(song)) })
        SheetItem(AdtIcons.Comment, "Yorumlar", { ui.show(SheetSpec.Comments(song)) })
        SheetItem(AdtIcons.Share, "Paylaş", { ui.show(SheetSpec.ShareSong(song)) })
        if (app.account.user.collectAsState().value != null) {
            val fav = app.cards.mine.collectAsState().value.favs.any { it.id == song.id }
            SheetItem(AdtIcons.Account, if (fav) "Profilimden çıkar" else "Profilime ekle", {
                if (!app.cards.toggle(song)) app.toastAction("Profilinde yer kalmadı, önce birini çıkar", "Aç") { ui.navigate(Routes.FAVORITES) }
                else app.toastAction(if (fav) "Favori şarkılarından çıkarıldı" else "Favori şarkılarına eklendi", "Profil") { ui.navigate(Routes.PROFILE) }
                ui.dismiss()
            })
            if (app.cards.mine.collectAsState().value.weekSong()?.id != song.id) SheetItem(AdtIcons.Star, "Haftanın şarkısı yap", {
                val old = app.cards.mine.value
                app.cards.setWeek(song)
                app.toastUndo("Haftanın şarkısı: ${song.title}. Arkadaşların 7 gün görür.") { app.cards.edit { it.copy(week = old.week, weekAt = old.weekAt) } }
                ui.dismiss()
            })
        }
        if (app.account.available) SheetItem(AdtIcons.Following, "Arkadaşına öner", { ui.show(SheetSpec.Recommend(song)) })
    }
}

@Composable
private fun AddToPlaylistContent(spec: SheetSpec.AddToPlaylist, ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val playlists = app.library.playlists.collectAsState().value.orEmpty()

    SheetTitle("Çalma listesine ekle")
    SheetItem(AdtIcons.Plus, "Yeni çalma listesi", {
        ui.show(
            SheetSpec.Input("Yeni çalma listesi", "", "Oluştur") { name ->
                // Panel değişince bu bileşenin scope'u iptal olur; uygulama scope'unu kullan.
                app.appScope.launch {
                    app.dao.createPlaylistWith(name.ifBlank { "Yeni çalma listesi" }, spec.songs, null)
                    app.toast("\"${name.ifBlank { "Yeni çalma listesi" }}\" oluşturuldu")
                    spec.onDone()
                }
            }
        )
    }, tint = c.accent)
    Line(Modifier.padding(vertical = 4.dp))
    LazyColumn(Modifier.heightIn(max = 380.dp)) {
        itemsIndexed(playlists, key = { _, p -> p.playlist.id }) { _, p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressRow(label = p.playlist.name) {
                        // Uygulama scope'u: panel kapanınca uzun listenin eklenmesi yarıda kalmasın
                        app.appScope.launch {
                            val there = app.dao.playlistSongsOnce(p.playlist.id).map { it.id }.toSet()
                            val new = spec.songs.filter { it.id !in there }
                            new.forEach { app.dao.addToPlaylist(p.playlist.id, it) }
                            app.toast(
                                when {
                                    new.isEmpty() -> if (spec.songs.size == 1) "Zaten ${p.playlist.name} listesinde" else "Hepsi zaten ${p.playlist.name} listesinde"
                                    spec.songs.size == 1 -> "${p.playlist.name} listesine eklendi"
                                    new.size < spec.songs.size -> "${new.size} şarkı ${p.playlist.name} listesine eklendi, ${spec.songs.size - new.size} tanesi zaten vardı"
                                    else -> "${new.size} şarkı ${p.playlist.name} listesine eklendi"
                                }
                            )
                        }
                        spec.onDone()
                        ui.dismiss()
                    }
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(p.cover, Modifier.size(44.dp), shape = AdtTheme.smallShape)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(p.playlist.name, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt("${p.songCount} şarkı", AdtTheme.type.caption, color = c.muted)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerContent(ui: AppUi) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val remaining by app.sleepTimer.remaining.collectAsState()
    SheetTitle("Uyku zamanlayıcısı")
    Txt(
        when (val r = remaining) {
            null -> "Müzik seçtiğin sürenin sonunda yavaşça kısılıp durur."
            SleepTimer.END_OF_SONG -> "Çalan şarkı bitince duracak."
            else -> "Kalan süre: ${formatMs(r ?: 0L)} · sonuna doğru yavaşça kısılır"
        },
        AdtTheme.type.body, color = c.muted,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
    Spacer(Modifier.height(14.dp))
    FlowRow(
        Modifier.padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(5, 10, 15, 30, 45, 60, 90).forEach { m ->
            Chip("$m dk", false, { app.sleepTimer.start(m); app.toast("$m dakika sonra duracak"); ui.dismiss() })
        }
        Chip("Şarkı bitince", remaining == SleepTimer.END_OF_SONG, { app.sleepTimer.endOfSong(); ui.dismiss() })
    }
    if (remaining != null) {
        Spacer(Modifier.height(12.dp))
        if (remaining != SleepTimer.END_OF_SONG) SheetItem(AdtIcons.Plus, "10 dakika uzat", { app.sleepTimer.extend(10) })
        SheetItem(AdtIcons.Close, "Zamanlayıcıyı kapat", { app.sleepTimer.cancel(); ui.dismiss() }, tint = c.accent)
    }
    // Uykuya dalarken akla gelen ikinci şey: sabah kaçta
    Spacer(Modifier.height(8.dp))
    SheetItem(AdtIcons.Alarm, "Şarkıyla uyan", { ui.show(SheetSpec.Wake()) })
    SheetItem(AdtIcons.Clock, "Masa saati", { ui.dismiss(); com.alideniz.adtmusic.DeskClockActivity.open(context) })
    Spacer(Modifier.height(8.dp))
}

private data class SoundPreset(val name: String, val speed: Float, val semitones: Float)

private val SOUND_PRESETS = listOf(
    SoundPreset("Normal", 1f, 0f),
    SoundPreset("Slowed", 0.85f, -2.8f),
    SoundPreset("Daycore", 0.8f, -4f),
    SoundPreset("Nightcore", 1.25f, 3.9f),
    SoundPreset("Hızlı (ton aynı)", 1.25f, 0f),
    SoundPreset("Yavaş (ton aynı)", 0.75f, 0f),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedContent(ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    val speed = state.speed
    val semis = state.semitones
    val semisRounded = kotlin.math.round(semis * 10f) / 10f

    Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt("Hız ve ton", AdtTheme.type.headline, modifier = Modifier.weight(1f))
        Txt(
            "SIFIRLA", AdtTheme.type.label, color = c.accent,
            modifier = Modifier.press(label = "Sıfırla") { app.player.resetSpeedAndPitch(); app.karaoke.value = false }.padding(8.dp),
        )
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        // ---- ön ayarlar
        FlowRow(
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SOUND_PRESETS.forEach { p ->
                val active = kotlin.math.abs(speed - p.speed) < 0.01f && kotlin.math.abs(semis - p.semitones) < 0.15f
                Chip(p.name, active, { app.player.setSpeedAndPitch(p.speed, p.semitones) })
            }
        }

        // ---- karaoke
        val karaoke by app.karaoke.collectAsState()
        Box(Modifier.padding(horizontal = 8.dp)) { com.alideniz.adtmusic.ui.screens.SwitchRow("Karaoke", "Vokali kısar, müzik kalır. Sonuç şarkıdan şarkıya değişir.", karaoke) { app.karaoke.value = it } }

        // ---- hız
        Spacer(Modifier.height(14.dp))
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("HIZ", AdtTheme.type.label, color = c.muted)
                Txt("%.2fx".format(speed), AdtTheme.type.display)
            }
            StepButton("−", "Yavaşlat") { app.player.setSpeed((((speed - 0.05f) * 20).let { kotlin.math.round(it) } / 20f).coerceIn(0.5f, 2f)) }
            Spacer(Modifier.width(8.dp))
            StepButton("+", "Hızlandır") { app.player.setSpeed((((speed + 0.05f) * 20).let { kotlin.math.round(it) } / 20f).coerceIn(0.5f, 2f)) }
        }
        AdtSlider(
            value = speed,
            onChange = { v -> app.player.setSpeed(kotlin.math.round(v * 20f) / 20f) },
            range = 0.5f..2f,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Row(Modifier.padding(horizontal = 24.dp)) {
            Txt("0.5x", AdtTheme.type.caption, color = c.faint)
            Spacer(Modifier.weight(1f))
            Txt("1x", AdtTheme.type.caption, color = c.faint)
            Spacer(Modifier.weight(2f)) // 0,5 ile 2 arasında 1x üçte birde durur
            Txt("2x", AdtTheme.type.caption, color = c.faint)
        }

        // ---- ton
        Spacer(Modifier.height(22.dp))
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("TON", AdtTheme.type.label, color = c.muted)
                Txt(
                    when {
                        kotlin.math.abs(semisRounded) < 0.05f -> "Orijinal"
                        semisRounded > 0 -> "+${formatSemis(semisRounded)} yarım ton"
                        else -> "−${formatSemis(-semisRounded)} yarım ton"
                    },
                    AdtTheme.type.display,
                )
            }
            StepButton("−", "Tonu düşür") { app.player.setSemitones(kotlin.math.round(semis) - 1f) }
            Spacer(Modifier.width(8.dp))
            StepButton("+", "Tonu yükselt") { app.player.setSemitones(kotlin.math.round(semis) + 1f) }
        }
        AdtSlider(
            value = semis,
            onChange = { v -> app.player.setSemitones(kotlin.math.round(v)) },
            range = -12f..12f,
            centered = true,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Row(Modifier.padding(horizontal = 24.dp)) {
            Txt("−12", AdtTheme.type.caption, color = c.faint)
            Spacer(Modifier.weight(1f))
            Txt("0", AdtTheme.type.caption, color = c.faint)
            Spacer(Modifier.weight(1f))
            Txt("+12", AdtTheme.type.caption, color = c.faint)
        }
        Spacer(Modifier.height(12.dp))
        Txt(
            "Ton, şarkının hızını değiştirmeden sesi inceltir ya da kalınlaştırır. Karaokede kendi sesine uygun tonu bulabilirsin. Hız ve ton sonraki şarkılarda da geçerli kalır.",
            AdtTheme.type.caption, color = c.muted,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(12.dp))
    }
}

private fun formatSemis(v: Float): String =
    if (kotlin.math.abs(v - kotlin.math.round(v)) < 0.05f) kotlin.math.round(v).toInt().toString()
    else "%.1f".format(v)

@Composable
private fun StepButton(text: String, label: String, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Box(
        Modifier
            .size(48.dp)
            .clip(AdtTheme.shape)
            .background(c.surface)
            .press(label = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, AdtTheme.type.headline)
    }
}

@Composable
private fun QueueContent(ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val rowHeight = 60.dp

    // Liste, çalınacağı düzende gösterilir: karıştırma açıkken de "sıradaki" gerçekten sıradakidir.
    // Anahtar: şarkı + kaçıncı kez geçtiği; satır çıkarılınca kalanlar yerine kayar, baştan kurulmaz.
    val rows = remember(state.queue, state.order) {
        val seen = HashMap<String, Int>()
        state.order.mapNotNull { i ->
            val song = state.queue.getOrNull(i) ?: return@mapNotNull null
            val n = seen.merge(song.id, 1) { a, b -> a + b }
            QueueRow("${song.id}#$n", i, song)
        }
    }
    val position = rows.indexOfFirst { it.index == state.index }
    val left = (rows.size - position - 1).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (position - 1).coerceAtLeast(0))

    Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt("Sıra", AdtTheme.type.headline)
            val minutes = rows.drop(position + 1).sumOf { it.song.durationSec.coerceAtLeast(0) } / 60
            Txt(
                if (left == 0) "Sırada başka şarkı yok" else "Sırada $left şarkı" + if (minutes > 0) " · $minutes dk" else "",
                AdtTheme.type.caption, color = c.muted,
            )
        }
        IconBtn(AdtIcons.Shuffle, if (state.shuffle) "Karıştırmayı kapat" else "Karıştır", { app.player.toggleShuffle() }, tint = if (state.shuffle) c.accent else c.ink)
        if (rows.isNotEmpty()) {
            IconBtn(AdtIcons.PlaylistAdd, "Sırayı liste olarak kaydet", {
                val songs = rows.map { it.song }.distinctBy { it.id }
                ui.show(
                    SheetSpec.Input("Sırayı liste olarak kaydet", "", "Kaydet", placeholder = "Liste adı") { name ->
                        app.appScope.launch {
                            val title = name.ifBlank { "Kaydedilen sıra" }
                            app.dao.createPlaylistWith(title, songs, null)
                            app.toast("\"$title\" kaydedildi · ${songs.size} şarkı")
                        }
                    }
                )
            })
        }
        if (left > 0) {
            Txt(
                "TEMİZLE", AdtTheme.type.label,
                modifier = Modifier.press(label = "Sıradakileri temizle") { app.player.clearUpcoming(); ui.dismiss() }
                    .padding(horizontal = 8.dp, vertical = 14.dp),
            )
        }
    }
    val previous by app.player.previousQueue.collectAsState()
    previous?.takeIf { !app.listen.following }?.let { q ->
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.surface)
                .press(label = "Önceki sırana dön") { app.player.restorePreviousQueue(); ui.dismiss() }.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdtIcon(AdtIcons.Reply, null, tint = c.accent, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt("Önceki sırana dön", AdtTheme.type.bodyStrong, maxLines = 1)
                Txt("${q.title} · ${q.count} şarkı", AdtTheme.type.caption, color = c.muted, maxLines = 1)
            }
        }
    }
    Line(Modifier.padding(top = 6.dp))
    ReorderList(
        rows, key = { it.key }, rowHeight = rowHeight, state = listState,
        onMove = { from, to -> app.player.move(from, to) },
        modifier = Modifier.heightIn(max = 520.dp),
    ) { i, row, dragging ->
            val song = row.song
            val current = i == position
            Row(
                Modifier
                    .fillMaxSize()
                    .background(if (dragging || current) c.surface else c.paper)
                    .pressRow(label = song.title) { app.player.skipTo(row.index) }
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(REORDER_HANDLE), contentAlignment = Alignment.Center) {
                    AdtIcon(AdtIcons.DragHandle, "Sürükleyerek sırala", tint = c.faint, size = 20.dp)
                }
                Cover(song.thumbnail, Modifier.size(44.dp).graphicsLayer { alpha = if (i < position) 0.5f else 1f }, shape = AdtTheme.smallShape)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(song.title, AdtTheme.type.bodyStrong, color = if (current) c.accent else if (i < position) c.muted else c.ink, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DownloadBadge(downloads[song.id])
                        val subtitle = when {
                            current -> "Şu an · ${song.artist}"
                            position >= 0 && i == position + 1 -> "Sıradaki · ${song.artist}"
                            else -> song.artist
                        }
                        Txt(subtitle, AdtTheme.type.caption, color = if (current || position >= 0 && i == position + 1) c.accent else c.muted, maxLines = 1)
                    }
                }
                if (current) {
                    PlayingBars(c.accent, state.isPlaying, Modifier.padding(horizontal = 12.dp))
                } else {
                    if (position >= 0 && i != position + 1 && !app.listen.following) {
                        IconBtn(AdtIcons.PlayNext, "Sıradaki yap: ${song.title}", { app.player.moveNext(row.index, song.id) }, size = 40.dp, iconSize = 18.dp, tint = c.muted)
                    }
                    IconBtn(AdtIcons.Close, "Sıradan çıkar", { app.player.removeAt(row.index, song.id) }, size = 40.dp, iconSize = 18.dp, tint = c.muted)
                }
            }
    }
}

/** Sıra ekranındaki satır. [index]: oynatıcının sırasındaki yeri (karıştırma açıkken ekrandaki yerinden farklıdır). */
private class QueueRow(val key: String, val index: Int, val song: com.alideniz.adtmusic.data.Song)

@Composable
private fun InputContent(spec: SheetSpec.Input, ui: AppUi) {
    var text by remember(spec) { mutableStateOf(spec.initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(spec) { runCatching { focus.requestFocus() } }
    SheetTitle(spec.title)
    spec.song?.let { SheetSong(it) }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        TextInput(
            value = text,
            onValueChange = { text = it },
            placeholder = spec.placeholder,
            focusRequester = focus,
            password = spec.password,
            onSubmit = { spec.onConfirm(if (spec.password) text else text.trim()); ui.dismiss() },
        )
        Spacer(Modifier.height(14.dp))
        Btn(spec.confirm, { spec.onConfirm(if (spec.password) text else text.trim()); ui.dismiss() }, Modifier.fillMaxWidth(), style = BtnStyle.INK)
    }
}

@Composable
private fun SortSongsContent(spec: SheetSpec.SortSongs, ui: AppUi) {
    val c = AdtTheme.colors
    val now = SongSort.of(spec.pref.flow.collectAsState().value)
    SheetTitle("Sırala")
    SongSort.entries.forEach { s ->
        Row(
            Modifier.fillMaxWidth()
                .semantics { selected = s == now }
                .pressRow(label = s.label) { spec.pref.set(s.id); ui.dismiss() }
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(s.label, AdtTheme.type.bodyStrong, color = if (s == now) c.accent else c.ink, modifier = Modifier.weight(1f))
            if (s == now) AdtIcon(AdtIcons.Check, null, tint = c.accent, size = 20.dp)
        }
    }
}

@Composable
private fun FriendMenuContent(spec: SheetSpec.FriendMenu, ui: AppUi) {
    SheetTitle(spec.name)
    SheetItem(
        if (spec.loved) AdtIcons.HeartFilled else AdtIcons.Heart, if (spec.loved) "Sevgilim işaretini kaldır" else "Sevgilim olarak işaretle",
        { ui.dismiss(); spec.onLoved() }, tint = if (spec.loved) AdtTheme.colors.accent else AdtTheme.colors.ink,
    )
    // Love teması yalnızca işaretlenen kişinin menüsünde: tek dokunuşla açılır, yine tek dokunuşla eski temaya döner
    if (spec.loved) SheetItem(AdtIcons.Palette, if (spec.loveTheme) "Love temasını kapat" else "Love temasını aç", { ui.dismiss(); spec.onTheme() })
    SheetItem(AdtIcons.Trash, "Arkadaşlıktan çıkar", { spec.onRemove() })
}

@Composable
private fun ConfirmContent(spec: SheetSpec.Confirm, ui: AppUi) {
    val c = AdtTheme.colors
    SheetTitle(spec.title)
    Txt(spec.message, AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 24.dp))
    Spacer(Modifier.height(18.dp))
    Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("Vazgeç", { ui.dismiss() }, Modifier.weight(1f), style = BtnStyle.OUTLINE)
        Btn(spec.confirm, { ui.dismiss(); spec.onConfirm() }, Modifier.weight(1f), style = BtnStyle.ACCENT)
    }
}
