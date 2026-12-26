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
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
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
import com.alideniz.adtmusic.util.shareSong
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
                    SheetSpec.Speed -> SpeedContent(ui)
                    SheetSpec.Queue -> QueueContent(ui)
                    is SheetSpec.Input -> InputContent(s, ui)
                    is SheetSpec.AddMoment -> com.alideniz.adtmusic.ui.screens.AddMomentContent(s, ui)
                    is SheetSpec.Capsule -> com.alideniz.adtmusic.ui.screens.CapsuleContent(s, ui)
                    SheetSpec.Update -> com.alideniz.adtmusic.ui.screens.UpdateContent(ui)
                    is SheetSpec.Confirm -> ConfirmContent(s, ui)
                    is SheetSpec.EditPlaylist -> com.alideniz.adtmusic.ui.screens.EditPlaylistContent(s, ui)
                    is SheetSpec.PlaylistCover -> com.alideniz.adtmusic.ui.screens.PlaylistCoverContent(s, ui)
                    is SheetSpec.Comments -> com.alideniz.adtmusic.ui.screens.CommentsContent(s, ui)
                    is SheetSpec.SongInfo -> com.alideniz.adtmusic.ui.screens.SongInfoContent(s, ui)
                    is SheetSpec.LyricCard -> com.alideniz.adtmusic.ui.screens.LyricCardContent(s, ui)
                    is SheetSpec.Recommend -> com.alideniz.adtmusic.ui.screens.RecommendContent(s, ui)
                    null -> Unit
                }
            }
        }
    }
}

@Composable
private fun SheetItem(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = AdtTheme.colors.ink) {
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

@Composable
private fun SheetTitle(text: String) {
    Txt(text, AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
}

@Composable
private fun SongOptionsContent(spec: SheetSpec.SongOptions, ui: AppUi) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val song = spec.song
    val likedIds by app.likedIds.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val liked = song.id in likedIds
    val dl = downloads[song.id]

    Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(song.thumbnail, Modifier.size(56.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(song.title, AdtTheme.type.title, maxLines = 2)
            Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
        }
    }
    Line(Modifier.padding(vertical = 6.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        SheetItem(AdtIcons.Play, "Sıradaki olarak çal", { app.player.playNext(song); ui.dismiss() })
        SheetItem(AdtIcons.Queue, "Sıraya ekle", { app.player.addToQueue(listOf(song)); ui.dismiss() })
        SheetItem(AdtIcons.Radio, "Radyo başlat", { app.player.playRadio(song); ui.dismiss() })
        SheetItem(
            if (liked) AdtIcons.HeartFilled else AdtIcons.Heart,
            if (liked) "Beğenilenlerden çıkar" else "Beğen",
            {
                scope.launch {
                    app.dao.ensureSong(song)
                    app.dao.setLiked(song.id, if (liked) null else System.currentTimeMillis())
                }
                ui.dismiss()
            },
            tint = if (liked) c.accent else c.ink,
        )
        SheetItem(AdtIcons.PlaylistAdd, "Çalma listesine ekle", { ui.show(SheetSpec.AddToPlaylist(listOf(song))) })
        when (dl?.state) {
            DlState.DONE -> SheetItem(AdtIcons.Trash, "İndirmeyi sil", {
                ui.show(SheetSpec.Confirm("İndirme silinsin mi?", "\"${song.title}\" cihazdan silinir; çevrimdışı dinlenemez.", "Sil") { app.downloads.remove(song.id) })
            })
            DlState.DOWNLOADING, DlState.QUEUED -> SheetItem(AdtIcons.Close, "İndiriliyor… %${((dl?.progress ?: 0f) * 100).toInt()} · İptal et", { app.downloads.remove(song.id); ui.dismiss() })
            else -> SheetItem(AdtIcons.Download, "İndir", {
                app.downloads.download(song)
                app.toast("İndirme başladı")
                ui.dismiss()
            })
        }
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
        if (spec.queueIndex != null) {
            SheetItem(AdtIcons.Close, "Sıradan çıkar", { app.player.removeAt(spec.queueIndex); ui.dismiss() })
        }
        SheetItem(AdtIcons.Info, "Şarkı hakkında", { ui.show(SheetSpec.SongInfo(song)) })
        SheetItem(AdtIcons.Comment, "Yorumlar", { ui.show(SheetSpec.Comments(song)) })
        SheetItem(AdtIcons.Share, "Paylaş", { shareSong(context, song); ui.dismiss() })
        if (app.account.available) SheetItem(AdtIcons.Following, "Arkadaşına öner", { ui.show(SheetSpec.Recommend(song)) })
    }
}

@Composable
private fun AddToPlaylistContent(spec: SheetSpec.AddToPlaylist, ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val playlists = app.library.playlists.collectAsState().value.orEmpty()

    SheetTitle("Çalma listesine ekle")
    SheetItem(AdtIcons.Plus, "Yeni çalma listesi", {
        ui.show(
            SheetSpec.Input("Yeni çalma listesi", "", "Oluştur") { name ->
                // Panel değişince bu bileşenin scope'u iptal olur; uygulama scope'unu kullan.
                app.appScope.launch {
                    app.dao.createPlaylistWith(name.ifBlank { "Yeni çalma listesi" }, spec.songs, null)
                    app.toast("\"$name\" oluşturuldu")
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
                        scope.launch {
                            spec.songs.forEach { app.dao.addToPlaylist(p.playlist.id, it) }
                            app.toast("${p.playlist.name} listesine eklendi")
                        }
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
    val app = LocalContext.current.container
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
            modifier = Modifier.press(label = "Sıfırla") { app.player.resetSpeedAndPitch() }.padding(8.dp),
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
            Spacer(Modifier.weight(1f))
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
            "Ton, şarkının hızını değiştirmeden sesi inceltir ya da kalınlaştırır. Karaoke için kendi sesine uygun tonu bulabilirsin. Ayarların sonraki şarkılarda da geçerli kalır.",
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
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { rowHeight.toPx() }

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

    // Sürükle-bırak durumu
    var dragFrom by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }
    val dragTo = if (dragFrom >= 0) (dragFrom + kotlin.math.round(dragOffset / rowPx).toInt()).coerceIn(0, (rows.size - 1).coerceAtLeast(0)) else -1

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
    Line(Modifier.padding(top = 6.dp))
    LazyColumn(state = listState, modifier = Modifier.heightIn(max = 520.dp)) {
        itemsIndexed(rows, key = { _, r -> r.key }, contentType = { _, _ -> "song" }) { i, row ->
            val song = row.song
            val current = i == position
            val dragging = i == dragFrom
            // Sürüklenen satırın geçtiği yerdeki satırlar yer açar
            val shiftTarget = when {
                dragFrom < 0 || dragging -> 0f
                dragFrom < dragTo && i in (dragFrom + 1)..dragTo -> -rowPx
                dragFrom > dragTo && i in dragTo until dragFrom -> rowPx
                else -> 0f
            }
            val shift = androidx.compose.animation.core.animateFloatAsState(shiftTarget, androidx.compose.animation.core.spring(stiffness = 600f), label = "shift")
            Row(
                Modifier
                    .then(if (dragFrom < 0) Modifier.animateItem() else Modifier)
                    .fillMaxWidth()
                    .height(rowHeight)
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        // Bırakılınca satırlar zaten yeni yerinde: geri kayma animasyonu gösterme
                        translationY = if (dragging) dragOffset else if (dragFrom < 0) 0f else shift.value
                        shadowElevation = if (dragging) 16f else 0f
                    }
                    .background(if (dragging || current) c.surface else c.paper)
                    .press(label = song.title) { app.player.skipTo(row.index) }
                    .padding(start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tutma kolu
                Box(
                    Modifier
                        .size(40.dp)
                        .pointerInput(i, rows.size) {
                            detectDragGestures(
                                onDragStart = { dragFrom = i; dragOffset = 0f },
                                onDragEnd = {
                                    val to = (dragFrom + kotlin.math.round(dragOffset / rowPx).toInt()).coerceIn(0, (rows.size - 1).coerceAtLeast(0))
                                    if (dragFrom >= 0 && to != dragFrom) app.player.move(dragFrom, to)
                                    dragFrom = -1; dragOffset = 0f
                                },
                                onDragCancel = { dragFrom = -1; dragOffset = 0f },
                                onDrag = { change, amount -> change.consume(); dragOffset += amount.y },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AdtIcon(AdtIcons.DragHandle, "Sürükleyerek sırala", tint = c.faint, size = 20.dp)
                }
                Cover(song.thumbnail, Modifier.size(44.dp).graphicsLayer { alpha = if (i < position) 0.5f else 1f }, shape = AdtTheme.smallShape)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(song.title, AdtTheme.type.bodyStrong, color = if (current) c.accent else if (i < position) c.muted else c.ink, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DownloadBadge(downloads[song.id])
                        Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                    }
                }
                if (current) {
                    PlayingBars(c.accent, state.isPlaying, Modifier.padding(horizontal = 12.dp))
                } else {
                    IconBtn(AdtIcons.Close, "Sıradan çıkar", { app.player.removeAt(row.index) }, size = 40.dp, iconSize = 18.dp, tint = c.muted)
                }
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
