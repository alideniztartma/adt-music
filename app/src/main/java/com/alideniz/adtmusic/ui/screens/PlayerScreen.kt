package com.alideniz.adtmusic.ui.screens

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.Size
import com.alideniz.adtmusic.core.LetterTiming
import com.alideniz.adtmusic.core.Lrc
import com.alideniz.adtmusic.core.SmoothClock
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Lyrics
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.playback.DlState
import com.alideniz.adtmusic.playback.PlayerUiState
import com.alideniz.adtmusic.playback.Progress
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.fullCoverSpot
import com.alideniz.adtmusic.ui.miniCoverSpot
import com.alideniz.adtmusic.ui.settlePlayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.PlayingBars
import com.alideniz.adtmusic.ui.components.SeekBar
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.tint
import com.alideniz.adtmusic.util.formatMs
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PlayerScreen() {
    val app = LocalContext.current.container
    val playerStyle by app.settings.playerStyle.flow.collectAsState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Yan çevrilmiş telefonda bütün tarzlar aynı iki sütunlu düzeni kullanır (dikey tasarımlar sığmıyor)
        val style = if (maxWidth > maxHeight * 1.15f) "minimal" else playerStyle
        when (style) {
            "apple" -> ApplePlayerScreen()
            "vinyl" -> VinylPlayerScreen()
            "cassette" -> CassettePlayerScreen()
            "glass" -> GlassPlayerScreen()
            "neon" -> NeonPlayerScreen()
            "ipod" -> IpodPlayerScreen()
            "brutal" -> BrutalPlayerScreen()
            else -> MinimalPlayerScreen()
        }
        // Ayardaki parçacık efekti (kar, yıldız…) her oynatıcının üstünde süzülür
        ParticleLayer()
    }
}

/**
 * Varsayılan oynatıcı. Dikeyde: kapak, ad, ilerleme, ortalı kontroller ve altta adlarıyla araçlar.
 * Yatayda kapak solda, kontroller sağda durur.
 */
@Composable
private fun MinimalPlayerScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    // Saniyede 5 kez değişir: burada okunmaz, gösteren parçalara kaynak olarak verilir
    val progress = app.player.progress.collectAsState()
    val song = state.current ?: return
    val karaoke by app.karaoke.collectAsState()
    val soundChanged = karaoke || kotlin.math.abs(state.speed - 1f) > 0.001f || kotlin.math.abs(state.semitones) > 0.05f
    val songMomentsAll by remember(song.id) { app.dao.momentsForSong(song.id) }.collectAsState(initial = emptyList())
    val nowMs = System.currentTimeMillis()
    val songMoments = songMomentsAll.filter { it.revealAt == null || it.revealed || it.revealAt <= nowMs }
    MomentToaster(song, songMoments, progress)
    val bgStyle by app.settings.playerBackground.flow.collectAsState()
    val coverSize by app.settings.coverSize.flow.collectAsState()
    val placement by app.settings.lyricsPlacement.flow.collectAsState()
    AutoOpenLyrics(song, placement)
    val liveMode by app.settings.liveCover.flow.collectAsState()
    var clipBack by remember { mutableStateOf(false) }
    BarIcons(white = if (clipBack) true else null)

    androidx.compose.runtime.CompositionLocalProvider(com.alideniz.adtmusic.ui.theme.LocalAdtColors provides if (clipBack) overClipColors(c) else c) {
    BoxWithConstraints(Modifier.fillMaxSize().background(c.paper)) {
        MinimalBackdrop(bgStyle, song, state.isPlaying && !clipBack)
        if (liveMode == "back") LiveBackdrop(song, state.isPlaying, enabled = !ui.lyricsMode) { clipBack = it }
        val wide = maxWidth > maxHeight * 1.15f
        val short = maxHeight < 660.dp
        if (wide) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Crossfade(ui.lyricsMode, label = "lyricsMode", modifier = Modifier.weight(0.82f).fillMaxHeight()) { lyricsMode ->
                    if (lyricsMode) LyricsPane(song, progress, Modifier.fillMaxSize())
                    else SwipeCover(song, state, Modifier.fillMaxSize(), live = liveMode == "cover", hidden = clipBack)
                }
                Spacer(Modifier.width(32.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PlayerTopBar(state, song)
                    Spacer(Modifier.weight(1f))
                    PlayerTitle(song, big = false)
                    Spacer(Modifier.height(10.dp))
                    MinimalProgress(state, progress, songMoments, soundChanged)
                    Spacer(Modifier.height(6.dp))
                    PlayerControls(state, compact = true)
                    Spacer(Modifier.weight(1f))
                    PlayerTools(state, song, progress, songMoments.isNotEmpty(), soundChanged, labels = false)
                }
            }
        } else {
            val tall = maxHeight > 600.dp
            val side = if (maxWidth < 360.dp) 16.dp else 24.dp
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = side)) {
                PlayerTopBar(state, song)
                Spacer(Modifier.height(if (short) 4.dp else 10.dp))
                Crossfade(ui.lyricsMode, label = "lyricsMode", modifier = Modifier.weight(1f)) { lyricsMode ->
                    if (lyricsMode) {
                        Column(Modifier.fillMaxSize()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Cover(song.thumbnail, Modifier.size(56.dp), shape = AdtTheme.smallShape)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Txt(song.title, AdtTheme.type.title, maxLines = 1)
                                    Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                                }
                                PlayerHeart(song)
                            }
                            Spacer(Modifier.height(8.dp))
                            LyricsPane(song, progress, Modifier.weight(1f))
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            if (coverSize == "none") {
                                CoverlessTitle(song, Modifier.fillMaxWidth().weight(1f))
                                PlayerVisualizer(state.isPlaying)
                            } else {
                                // Kapak kalan alanın ortasında durur: uzun ekranda altta boşluk birikmez
                                SwipeCover(
                                    song, state, Modifier.fillMaxWidth().weight(1f),
                                    fraction = when (coverSize) { "small" -> 0.62f; "medium" -> 0.82f; else -> 1f },
                                    live = liveMode == "cover", hidden = clipBack,
                                )
                                PlayerVisualizer(state.isPlaying)
                                PlayerTitle(song, big = !short)
                            }
                            if (placement == "preview") {
                                Spacer(Modifier.height(10.dp))
                                LyricLinePreview(song, progress) { ui.lyricsMode = true }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(if (short) 6.dp else 14.dp))
                MinimalProgress(state, progress, songMoments, soundChanged)
                Spacer(Modifier.height(if (short) 6.dp else 14.dp))
                PlayerControls(state, compact = short)
                Spacer(Modifier.height(if (short) 8.dp else 20.dp))
                PlayerTools(state, song, progress, songMoments.isNotEmpty(), soundChanged, labels = tall)
                Spacer(Modifier.height(if (short) 6.dp else 12.dp))
            }
        }
    }
    }
}

/** Zemin: varsayılanda kapağın rengi üstten süzülüp kâğıda karışır. */
@Composable
private fun MinimalBackdrop(style: String, song: Song, playing: Boolean) {
    val c = AdtTheme.colors
    when (style) {
        "plain" -> Unit
        "mesh" -> MeshBackground(song.thumbnail, c.paper.copy(alpha = if (c.isDark) 0.52f else 0.66f), running = playing)
        "blur" -> {
            coil.compose.AsyncImage(
                model = song.thumbnail,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(70.dp).graphicsLayer { alpha = 0.55f },
            )
            Box(Modifier.fillMaxSize().background(c.paper.copy(alpha = if (c.isDark) 0.55f else 0.62f)))
        }
        else -> {
            val top by animateColorAsState(c.tint(if (c.isDark) 0.36f else 0.30f), tween(700), label = "bgTop")
            val mid by animateColorAsState(c.tint(if (c.isDark) 0.13f else 0.10f), tween(700), label = "bgMid")
            val low by animateColorAsState(c.tint(if (c.isDark) 0.05f else 0.04f), tween(700), label = "bgLow")
            Canvas(Modifier.fillMaxSize()) { drawRect(Brush.verticalGradient(0f to top, 0.55f to mid, 1f to low)) }
        }
    }
}

/** Küçült · ne çaldığı ve sıradaki · yorumlar, seçenekler. */
@Composable
private fun PlayerTopBar(state: PlayerUiState, song: Song) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val showNext by app.settings.showUpNext.flow.collectAsState()
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(AdtIcons.ChevronDown, "Küçült", { ui.playerExpanded = false }, modifier = Modifier.graphicsLayer { translationX = -10.dp.toPx() })
        // Sağdaki iki düğmeyle aynı genişlik: yazı tam ortada kalsın
        Spacer(Modifier.width(44.dp))
        Column(
            Modifier.weight(1f).press(label = "Sıra") { ui.show(SheetSpec.Queue) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Txt("ŞU AN ÇALIYOR", AdtTheme.type.label, color = c.muted, maxLines = 1)
            val next = state.upNext
            Txt(
                if (showNext && next != null) "Sıradaki: ${next.title}"
                else "${(state.index + 1).coerceAtLeast(1)} / ${state.queue.size}",
                AdtTheme.type.caption, color = c.ink, maxLines = 1,
            )
        }
        IconBtn(AdtIcons.Comment, "Yorumlar", { ui.show(SheetSpec.Comments(song)) }, iconSize = 22.dp)
        IconBtn(AdtIcons.More, "Seçenekler", { ui.show(SheetSpec.SongOptions(song, queueIndex = null)) }, modifier = Modifier.graphicsLayer { translationX = 10.dp.toPx() })
    }
}

/** Şarkı adı, sanatçı ve kalp. */
@Composable
private fun PlayerTitle(song: Song, big: Boolean) {
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = song,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(160)) },
            label = "title",
            modifier = Modifier.weight(1f),
        ) { s ->
            Column {
                val base = AdtTheme.type.display
                val style = when {
                    !big -> AdtTheme.type.headline
                    s.title.length <= 16 -> base
                    s.title.length <= 34 -> base.copy(fontSize = base.fontSize * 0.79f, lineHeight = base.lineHeight * 0.82f)
                    else -> AdtTheme.type.headline
                }
                Txt(s.title, style, maxLines = if (big) 2 else 1)
                Spacer(Modifier.height(if (big) 6.dp else 2.dp))
                Txt(
                    s.artist, AdtTheme.type.body.copy(fontSize = 16.sp), color = c.muted, maxLines = 1,
                    modifier = Modifier.press(label = "Sanatçıya git") { ui.navigate(Routes.artist(s.artist, null)) }.padding(vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        PlayerHeart(song)
    }
}

/** Beğen düğmesi: yalnızca beğenilince zıplar. */
@Composable
private fun PlayerHeart(song: Song) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val likedIds by app.likedIds.collectAsState()
    val liked = song.id in likedIds
    val scale = remember { Animatable(1f) }
    val reduceMotion = AdtTheme.reduceMotion
    var first by remember(song.id) { mutableStateOf(true) }
    LaunchedEffect(liked, song.id, reduceMotion) {
        // Bir önceki animasyon yarıda kesildiğinde yeni şarkının kalbi büyük kalmasın.
        scale.snapTo(1f)
        if (first) { first = false; return@LaunchedEffect }
        if (liked && !reduceMotion) {
            scale.animateTo(1.35f, spring(dampingRatio = 0.5f, stiffness = 800f))
            scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f))
        }
    }
    IconBtn(
        if (liked) AdtIcons.HeartFilled else AdtIcons.Heart, if (liked) "Beğenmekten vazgeç" else "Beğen",
        {
            app.appScope.launch {
                app.dao.ensureSong(song)
                app.dao.setLiked(song.id, if (liked) null else System.currentTimeMillis())
            }
        },
        tint = if (liked) c.accent else c.ink, size = 48.dp, iconSize = 28.dp,
        modifier = Modifier.graphicsLayer { translationX = 8.dp.toPx(); scaleX = scale.value; scaleY = scale.value },
    )
}

/** Karıştır · önceki · çal · sonraki · tekrarla: başparmağın altında, ortalı. */
@Composable
private fun PlayerControls(state: PlayerUiState, compact: Boolean) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Five independent touch targets must fit; the old fixed 294dp row clipped controls on 320dp phones.
        val tight = compact || maxWidth < 304.dp
        val navSize = if (tight) 48.dp else 60.dp
        val playSize = (if (tight) 64.dp else 78.dp).coerceAtMost((maxWidth - 96.dp - navSize * 2).coerceAtLeast(48.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ModeButton(AdtIcons.Shuffle, "Karıştır", state.shuffle, "player-shuffle") { app.player.toggleShuffle() }
            IconBtn(AdtIcons.Previous, "Önceki", { app.player.previous() }, size = navSize, iconSize = if (tight) 26.dp else 32.dp, modifier = Modifier.testTag("player-previous"))
            Box(
                Modifier.size(playSize).testTag("player-play")
                    .clip(if (AdtTheme.corner <= 0.dp) AdtTheme.shape else androidx.compose.foundation.shape.RoundedCornerShape(playSize * 0.34f))
                    .background(c.accent)
                    .press(label = if (state.active) "Duraklat" else "Çal") { app.player.togglePlay() },
                contentAlignment = Alignment.Center,
            ) { PlayPauseIcon(state.active, c.onAccent, playSize * 0.44f) }
            IconBtn(
                AdtIcons.Next, "Sonraki", { app.player.next() }, size = navSize, iconSize = if (tight) 26.dp else 32.dp,
                enabled = state.hasNext || state.repeatMode != Player.REPEAT_MODE_OFF,
                modifier = Modifier.testTag("player-next"),
            )
            ModeButton(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) AdtIcons.RepeatOne else AdtIcons.Repeat, "Tekrarla",
                state.repeatMode != Player.REPEAT_MODE_OFF, "player-repeat",
            ) { app.player.cycleRepeat() }
        }
    }
}

/** Açıkken altında nokta duran küçük düğme. */
@Composable
private fun ModeButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, on: Boolean, tag: String, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Box(contentAlignment = Alignment.BottomCenter) {
        IconBtn(icon, desc, onClick, tint = if (on) c.accent else c.ink, size = 48.dp, iconSize = 22.dp, modifier = Modifier.testTag(tag))
        Box(Modifier.padding(bottom = 4.dp).size(4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) c.accent else Color.Transparent))
    }
}

/** Alttaki araçlar: simge ve altında adı. */
@Composable
private fun PlayerTools(state: PlayerUiState, song: Song, progress: State<Progress>, hasMoments: Boolean, soundChanged: Boolean, labels: Boolean) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val downloads by app.downloads.states.collectAsState()
    val sleep by app.sleepTimer.remaining.collectAsState()
    val dl = downloads[song.id]
    Row(Modifier.fillMaxWidth()) {
        val m = Modifier.weight(1f)
        Tool("Sözler", labels, ui.lyricsMode, m, { ui.lyricsMode = !ui.lyricsMode }) { AdtIcon(AdtIcons.Lyrics, "Sözler", tint = it, size = 22.dp) }
        Tool("Sıra", labels, false, m, { ui.show(SheetSpec.Queue) }) { AdtIcon(AdtIcons.Queue, "Sıra", tint = it, size = 22.dp) }
        Tool(if (dl?.state == DlState.DONE) "İndirildi" else "İndir", labels, false, m, {
            when (dl?.state) {
                DlState.DONE -> app.toast("Bu şarkı indirildi")
                DlState.DOWNLOADING, DlState.QUEUED -> app.toast("İndiriliyor… %${((dl?.progress ?: 0f) * 100).toInt()}")
                else -> { app.downloads.download(song); app.toast("İndirme başladı") }
            }
        }) { com.alideniz.adtmusic.ui.components.DownloadGlyph(dl, Modifier.size(22.dp), tint = it) }
        Tool("Anı", labels, hasMoments, m, { ui.show(SheetSpec.AddMoment(song, progress.value.position)) }) { AdtIcon(AdtIcons.Moment, "Anı oluştur", tint = it, size = 22.dp) }
        Tool("Hız", labels, soundChanged, m, { ui.show(SheetSpec.Speed) }) { AdtIcon(AdtIcons.Speed, "Hız ve ton", tint = it, size = 22.dp) }
        Tool("Uyku", labels, sleep != null, m, { ui.show(SheetSpec.SleepTimer) }) { AdtIcon(AdtIcons.Moon, "Uyku zamanlayıcısı", tint = it, size = 22.dp) }
    }
}

@Composable
private fun Tool(label: String, labels: Boolean, on: Boolean, modifier: Modifier, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val c = AdtTheme.colors
    val tint by animateColorAsState(if (on) c.accent else c.ink, tween(180), label = "tool")
    Column(
        modifier.press(label = label, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon(tint)
        if (labels) {
            Spacer(Modifier.height(5.dp))
            Txt(label, AdtTheme.type.caption.copy(fontSize = AdtTheme.type.caption.fontSize * 0.86f), color = if (on) c.accent else c.muted, maxLines = 1)
        }
    }
}

/** İlerleme çubuğu ve süreler: oynatıcının saniyede birkaç kez yenilenen tek parçası. */
@Composable
private fun MinimalProgress(
    state: PlayerUiState,
    source: State<Progress>,
    songMoments: List<com.alideniz.adtmusic.data.db.MomentEntity>,
    soundChanged: Boolean,
) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val progress = source.value
    val online by app.network.online.collectAsState()
    var dragPreview by remember { mutableStateOf<Float?>(null) }
    MomentMarkers(songMoments, progress.duration) { m ->
        app.player.seekTo(m.positionMs)
        app.toast("✦ ${moodOf(m.mood).label}" + if (m.note.isNotBlank()) " · ${m.note}" else "")
    }
    SeekBar(
        fraction = progress.fraction,
        bufferedFraction = if (progress.duration > 0) progress.buffered.toFloat() / progress.duration else 0f,
        onSeek = { app.player.seekTo((it * progress.duration).toLong()) },
        color = c.ink,
        onDragChange = { dragPreview = it },
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val shown = dragPreview?.let { (it * progress.duration).toLong() } ?: progress.position
        Txt(formatMs(shown), AdtTheme.type.caption, color = c.muted)
        Spacer(Modifier.weight(1f))
        if (state.isBuffering) {
            Txt(if (online) "YÜKLENİYOR" else "İNTERNET BEKLENİYOR", AdtTheme.type.label, color = c.accent)
        } else if (soundChanged) {
            val karaoke by app.karaoke.collectAsState()
            Txt(
                soundLabel(state, karaoke).orEmpty().uppercase(java.util.Locale("tr")),
                AdtTheme.type.label, color = c.accent,
                modifier = Modifier.press(label = "Hız ve ton") { ui.show(SheetSpec.Speed) },
            )
        }
        // Uzun kayıtta parmakla küçük sıçrama zor: iki küçük düğme
        else if (com.alideniz.adtmusic.core.LongTracks.isLong(progress.duration / 1000)) {
            IconBtn(AdtIcons.SkipBack10, "15 saniye geri", { app.player.seekBy(-15_000) }, tint = c.muted, size = 36.dp, iconSize = 18.dp)
            Txt("15 sn", AdtTheme.type.caption, color = c.faint)
            IconBtn(AdtIcons.SkipFwd10, "15 saniye ileri", { app.player.seekBy(15_000) }, tint = c.muted, size = 36.dp, iconSize = 18.dp)
        }
        Spacer(Modifier.weight(1f))
        Txt(formatMs(progress.duration), AdtTheme.type.caption, color = c.muted)
    }
}

/** Çalarken bir anının saniyesine gelince notunu kısaca gösterir. */
@Composable
private fun MomentToaster(song: Song, moments: List<com.alideniz.adtmusic.data.db.MomentEntity>, progress: State<Progress>) {
    if (moments.isEmpty()) return
    val app = LocalContext.current.container
    val shown = remember(song.id) { mutableSetOf<Long>() }
    LaunchedEffect(song.id, moments) {
        snapshotFlow { progress.value.position }.collect { pos ->
            val m = moments.firstOrNull { it.id !in shown && pos in it.positionMs..(it.positionMs + 1500) } ?: return@collect
            shown += m.id
            app.toast("✦ ${moodOf(m.mood).label}" + if (m.note.isNotBlank()) " · ${m.note}" else "")
        }
    }
}

/** Kapak: sağa/sola kaydırınca şarkı değişir, çift dokununca beğenilir. */
@Composable
private fun SwipeCover(song: Song, state: PlayerUiState, modifier: Modifier = Modifier, fraction: Float = 1f, live: Boolean = false, hidden: Boolean = false) {
    val app = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val c = AdtTheme.colors
    var heart by remember { mutableIntStateOf(0) }
    val heartAlpha = remember { Animatable(0f) }

    LaunchedEffect(heart) {
        if (heart > 0) {
            heartAlpha.snapTo(1f)
            heartAlpha.animateTo(0f, tween(700))
        }
    }

    // Kapak animasyonu: nefes (yavaş büyüyüp küçülme) ya da ritme göre atım
    val anim by app.settings.coverAnimation.flow.collectAsState()
    val mode = if (AdtTheme.reduceMotion) "off" else anim
    // Oynatıcı açılırken kapak tam boyda uçup yerine oturur; nefes ondan sonra başlar
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(700); settled = true }
    val amount by animateFloatAsState(
        if (settled && state.isPlaying && mode != "off") 1f else 0f, tween(900), label = "coverAmt",
    )
    val beatMode = mode == "beat" && app.spectrum.hasPermission()
    if (beatMode) {
        DisposableEffect(Unit) {
            app.spectrum.acquire()
            onDispose { app.spectrum.release() }
        }
    }
    val beatActive by app.spectrum.active.collectAsState()
    val level = app.spectrum.level.collectAsState()
    val breath = if (mode != "off" && (state.isPlaying || amount > 0f)) { // dururken boşuna kare istemesin
        com.alideniz.adtmusic.ui.components.rememberCalmPhase(4800)
    } else null
    val useBeat = beatMode && beatActive

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight - 12.dp) * fraction
        val shape = AdtTheme.cardShape
        Box(
            Modifier
                .size(side)
                .fullCoverSpot(AdtTheme.corner * 1.5f)
                .graphicsLayer {
                    val pulse = when {
                        amount == 0f -> 0f
                        useBeat -> level.value
                        // Bir yarısında büyür, öbüründe küçülür
                        else -> breath?.let { FastOutSlowInEasing.transform(1f - kotlin.math.abs(it.value * 2f - 1f)) } ?: 0f
                    }
                    val sc = 1f - 0.035f * amount + 0.035f * amount * pulse
                    scaleX = sc; scaleY = sc
                    translationX = offset.value
                    alpha = 1f - (abs(offset.value) / 900f).coerceIn(0f, 0.6f)
                    rotationZ = offset.value / 90f
                }
                .pointerInput(song.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val v = offset.value
                                when {
                                    v < -160f -> { offset.animateTo(-1200f, tween(160)); app.player.next(); offset.snapTo(0f) }
                                    v > 160f -> { offset.animateTo(1200f, tween(160)); app.player.previous(); offset.snapTo(0f) }
                                    else -> offset.animateTo(0f)
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            scope.launch { offset.snapTo(offset.value + dx) }
                        },
                    )
                }
                .pointerInput(song.id) {
                    detectTapGestures(onDoubleTap = {
                        val already = song.id in app.likedIds.value
                        scope.launch {
                            app.dao.ensureSong(song)
                            app.dao.setLiked(song.id, System.currentTimeMillis())
                        }
                        if (!already) app.toast("Beğenilenlere eklendi")
                        heart++
                    })
                },
        ) {
            // Klip arkada oynarken kapak çekilir; kaydırma ve çift dokunma yerinde kalır
            val plain by animateFloatAsState(if (hidden) 0f else 1f, tween(500), label = "coverPlain")
            if (plain > 0f) {
                val look = Modifier.fillMaxSize().graphicsLayer { alpha = plain }.shadow(if (AdtTheme.corner <= 0.dp || plain < 1f) 0.dp else 18.dp, shape)
                if (live) LiveCover(song, state.isPlaying, look, shape)
                else LargeCover(song.thumbnail, look, shape = shape, contentDescription = song.title)
            }
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = heartAlpha.value },
                contentAlignment = Alignment.Center,
            ) {
                AdtIcon(AdtIcons.HeartFilled, null, tint = c.accent, size = 96.dp)
            }
        }
    }
}

private fun lyricWeight(pref: String) = when (pref) {
    "medium" -> FontWeight.Medium
    "bold" -> FontWeight.Bold
    else -> FontWeight.ExtraBold
}

/** Kapaksız mod: şarkı adı dev yazıyla alanı kaplar. */
@Composable
private fun CoverlessTitle(song: Song, modifier: Modifier) {
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    Box(modifier, contentAlignment = Alignment.BottomStart) {
        AnimatedContent(
            targetState = song,
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
            label = "bigTitle",
        ) { s ->
            Column {
                Txt("ŞİMDİ", AdtTheme.type.label, color = c.accent)
                Spacer(Modifier.height(8.dp))
                val big = when {
                    s.title.length > 40 -> 40.sp
                    s.title.length > 22 -> 52.sp
                    else -> 68.sp
                }
                Txt(
                    s.title.uppercase(java.util.Locale("tr")),
                    AdtTheme.type.hero.copy(fontSize = big, lineHeight = big * 0.94f, fontWeight = FontWeight.ExtraBold),
                    maxLines = 6,
                )
                Spacer(Modifier.height(12.dp))
                Box(Modifier.width(56.dp).height(6.dp).background(c.accent))
                Spacer(Modifier.height(12.dp))
                Txt(
                    s.artist,
                    AdtTheme.type.headline,
                    color = c.muted,
                    maxLines = 2,
                    modifier = Modifier.press(label = "Sanatçıya git") { ui.navigate(Routes.artist(s.artist, null)) },
                )
            }
        }
    }
}

/** Kapağın altında çalan müziğe göre hareket eden çubuklar ya da dalga. */
@Composable
private fun PlayerVisualizer(playing: Boolean) {
    val app = LocalContext.current.container
    val style by app.settings.visualizerStyle.flow.collectAsState()
    val c = AdtTheme.colors
    if (style == "off" || !app.spectrum.hasPermission()) {
        Spacer(Modifier.height(24.dp))
        return
    }
    DisposableEffect(Unit) {
        app.spectrum.acquire()
        onDispose { app.spectrum.release() }
    }
    val bands = app.spectrum.bands.collectAsState()
    val shown by animateFloatAsState(if (playing) 1f else 0.15f, tween(400), label = "vizAmt")
    val accent = c.accent
    val faint = c.line
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).height(36.dp)
    ) {
        val b = bands.value
        val n = b.size
        if (n == 0) return@Canvas
        val h = size.height
        if (style == "wave") {
            val step = size.width / (n - 1)
            val path = androidx.compose.ui.graphics.Path()
            val fill = androidx.compose.ui.graphics.Path()
            fun y(i: Int) = h - (h * 0.08f + h * 0.92f * b[i] * shown)
            path.moveTo(0f, y(0)); fill.moveTo(0f, h); fill.lineTo(0f, y(0))
            for (i in 1 until n) {
                val x0 = (i - 1) * step; val x1 = i * step
                val cx = (x0 + x1) / 2f
                path.cubicTo(cx, y(i - 1), cx, y(i), x1, y(i))
                fill.cubicTo(cx, y(i - 1), cx, y(i), x1, y(i))
            }
            fill.lineTo(size.width, h); fill.close()
            drawPath(fill, accent.copy(alpha = 0.16f))
            drawPath(path, accent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()))
        } else {
            val gap = 4.dp.toPx()
            val w = (size.width - gap * (n - 1)) / n
            for (i in 0 until n) {
                val bh = (h * b[i] * shown).coerceAtLeast(2.dp.toPx())
                val x = i * (w + gap)
                drawRect(faint, topLeft = androidx.compose.ui.geometry.Offset(x, h - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(w, 2.dp.toPx()))
                drawRect(accent, topLeft = androidx.compose.ui.geometry.Offset(x, h - bh), size = androidx.compose.ui.geometry.Size(w, bh))
            }
        }
    }
}

/** Senkron sözler: çalan satır kayan bir dolguyla vurgulanır, satıra dokununca oraya atlar. */
@Composable
fun LyricsPane(song: Song, progress: State<Progress>, modifier: Modifier = Modifier, animationOverride: String? = null) {
    // Yeni şarkıda eskisinin satırı bir kare bile görünmesin; aynı şarkının zaman ayarı korunur.
    androidx.compose.runtime.key(song.id) { LyricsPaneForSong(song, progress, modifier, animationOverride) }
}

@Composable
private fun LyricsPaneForSong(song: Song, progress: State<Progress>, modifier: Modifier, animationOverride: String?) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val chosenSize by app.settings.lyricsTextSize.flow.collectAsState()
    // Tablette yer bol ve ekran uzakta durur: sözler biraz daha büyük
    val textSize = if (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) (chosenSize * 1.35f).toInt() else chosenSize
    val weightPref by app.settings.lyricsWeight.flow.collectAsState()
    val upper by app.settings.lyricsUppercase.flow.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    val version by app.lyrics.version.collectAsState()
    val shownFor = remember { arrayOf("") }
    val lyrics by produceState<Load<Lyrics?>>(Load.Loading, song.id, reload, version) {
        // Zamanı kaydırınca sayfa bir an boşalmasın: yalnızca başka şarkıda ya da yeniden denemede beklet
        if (shownFor[0] != "${song.id}#$reload") value = Load.Loading
        shownFor[0] = "${song.id}#$reload"
        value = try {
            Load.Ok(app.lyrics.lyricsFor(song))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Err(com.alideniz.adtmusic.util.friendlyError(e))
        }
    }

    Box(modifier.fillMaxWidth()) {
        when (val l = lyrics) {
            Load.Loading -> LoadingBlock()
            is Load.Err -> LyricsMessage("Sözler yüklenemedi", "İnternet bağlantını kontrol et.") { reload++ }
            is Load.Ok -> {
                val data = l.data
                when {
                    data == null -> LyricsMessage("Söz bulunamadı", "Başka bir adla aramayı deneyebilirsin.", action = "Söz ara") {
                        ui.show(SheetSpec.LyricsTools(song))
                    }
                    !data.synced -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Txt(
                            "SENKRON DEĞİL", AdtTheme.type.label, color = c.muted,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        val translated = rememberTranslation(song, data)
                        data.lines.forEachIndexed { at, line ->
                            Txt(
                                line.text.ifBlank { " " }.let { if (upper) it.uppercase(java.util.Locale("tr")) else it },
                                AdtTheme.type.title.copy(
                                    fontSize = (textSize * 0.75f).sp,
                                    lineHeight = (textSize * 1.05f).sp,
                                    fontWeight = lyricWeight(weightPref),
                                ),
                                modifier = if (line.text.isBlank()) Modifier else Modifier.press(
                                    label = "Söz kartı",
                                    onLongClick = { ui.show(SheetSpec.LyricCard.of(song, data.lines, at)) },
                                ) {},
                            )
                            translated.getOrNull(at)?.let { Translated(it, textSize * 0.75f, TextAlign.Start, c.muted, Modifier.padding(bottom = 8.dp)) }
                        }
                        Spacer(Modifier.height(40.dp))
                    }
                    else -> SyncedLyrics(song, data, progress, textSize, animationOverride)
                }
                // Köşede iki küçük, soluk düğme: karaoke (vokali kıs) ve söz ayarı (kaymışsa ya da yanlışsa)
                // Kendi koyu zemini olan oynatıcıda (açık temada) düğmeler beyaz üstüne beyaz kalmasın
                val corner = if (c.ink.luminance() > 0.5f && c.surface.luminance() > 0.5f) Color.Black.copy(alpha = 0.25f) else c.surface.copy(alpha = 0.85f)
                if (data != null) Row(Modifier.align(Alignment.BottomEnd).padding(bottom = 4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(corner)) {
                    val karaoke by app.karaoke.collectAsState()
                    IconBtn(AdtIcons.Mic, if (karaoke) "Karaokeyi kapat" else "Karaoke: vokali kıs", {
                        val on = !app.karaoke.value
                        app.karaoke.value = on
                        app.toast(if (on) "Vokal kısıldı, sıra sende" else "Vokal geri geldi")
                    }, tint = if (karaoke) c.accent else c.muted, size = 40.dp, iconSize = 18.dp)
                    IconBtn(AdtIcons.Settings, "Söz ayarı", { ui.show(SheetSpec.LyricsTools(song)) }, tint = c.muted, size = 40.dp, iconSize = 18.dp)
                }
            }
        }
    }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
private fun SyncedLyrics(song: Song, lyrics: Lyrics, progress: State<Progress>, textSize: Int, animationOverride: String? = null) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val animationPref by app.settings.lyricsAnimation.flow.collectAsState()
    // Oynatıcının kendi söz animasyonu olsa da ayarlardan seçilen "Harf harf" geçerlidir
    val animation = if (animationPref == "letters") animationPref else animationOverride ?: animationPref
    val soft = animation == "apple" || animation == "letters"
    val weightPref by app.settings.lyricsWeight.flow.collectAsState()
    val spacing by app.settings.lyricsSpacing.flow.collectAsState()
    val upper by app.settings.lyricsUppercase.flow.collectAsState()
    val highlightPref by app.settings.lyricsHighlight.flow.collectAsState()
    val blurPref by app.settings.lyricsBlur.flow.collectAsState()
    val hi = if (highlightPref == "ink" || soft) c.ink else c.accent
    val lineFactor = when (spacing) { "tight" -> 1.05f; "wide" -> 1.32f; else -> 1.15f }
    val linePad = when (spacing) { "tight" -> 5.dp; "wide" -> 16.dp; else -> 10.dp }
    val align by app.settings.lyricsAlign.flow.collectAsState()
    val textAlign = if (align == "center") TextAlign.Center else TextAlign.Start
    // Pil tasarrufunda telefon yavaşlar: bulanıklık her karede yeniden çizildiği için bırakılır
    val context = LocalContext.current
    val saver = remember { context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true }
    val listState = rememberLazyListState()
    val lines = lyrics.lines
    val translated = rememberTranslation(song, lyrics)
    val times = remember(lyrics) { LongArray(lines.size) { lines[it].timeMs } }
    val position = rememberSmoothPosition(progress)
    // Satırlar yalnızca çalan satır değişince yeniden kurulur (küçük öne alma: geçiş daha doğal görünür)
    val currentIndex by remember(lyrics) { derivedStateOf { Lrc.indexAt(times, position.longValue + LYRIC_LEAD_MS) } }
    val density = LocalDensity.current
    var userScrolling by remember { mutableStateOf(false) }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    val moving = listState.isScrollInProgress
    val reduceMotion = AdtTheme.reduceMotion

    LaunchedEffect(dragged, moving, userScrolling) {
        if (dragged) userScrolling = true
        else if (userScrolling && !moving) {
            // Parmak kalktıktan sonra başlayan kayma da bitsin.
            kotlinx.coroutines.delay(3200)
            userScrolling = false
        }
    }
    LaunchedEffect(currentIndex, userScrolling, reduceMotion) {
        if (currentIndex >= 0 && !userScrolling) {
            val anchor = with(density) { 120.dp.roundToPx() }
            val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == currentIndex }
            if (reduceMotion) {
                listState.scrollToItem(currentIndex, -anchor)
            } else if (visible != null) {
                // Görünüyorsa yaylı kaydırma: Apple Music'teki gibi yumuşak "yerine oturma"
                val delta = (visible.offset - anchor).toFloat()
                listState.animateScrollBy(delta, spring(dampingRatio = 0.86f, stiffness = 140f))
            } else {
                listState.animateScrollToItem(currentIndex, -anchor)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 120.dp, bottom = 240.dp),
        modifier = Modifier.fillMaxSize().fadingEdges(),
    ) {
        itemsIndexed(lines, key = { i, l -> "$i-${l.timeMs}" }) { i, line ->
            val isCurrent = i == currentIndex
            val distance = if (currentIndex < 0) i + 1 else kotlin.math.abs(i - currentIndex)
            val baseStyle = AdtTheme.type.headline.copy(
                fontSize = textSize.sp,
                lineHeight = (textSize * lineFactor).sp,
                fontWeight = lyricWeight(weightPref),
                textAlign = textAlign,
            )
            val text = line.text.ifBlank { "♪" }.let { if (upper) it.uppercase(java.util.Locale("tr")) else it }
            val next = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
            // Satırın ne kadarı söylendi: yalnızca çalan satır her karede okur
            val sung: () -> Float = {
                ((position.longValue + LYRIC_LEAD_MS - line.timeMs).toFloat() / Lrc.singMs(line.text, next - line.timeMs)).coerceIn(0f, 1f)
            }

            val targetScale = when {
                soft -> if (isCurrent) 1f else 0.965f
                !isCurrent -> 1f
                animation == "glow" -> 1.06f
                animation == "focus" -> 1.04f
                else -> 1f
            }
            val targetAlpha = when (animation) {
                "focus" -> if (isCurrent) 1f else (1f - distance * 0.22f).coerceAtLeast(0.15f)
                "glow" -> if (isCurrent) 1f else 0.35f
                "apple", "letters" -> if (isCurrent) 1f else if (i < currentIndex) 0.3f else (0.5f - distance * 0.04f).coerceAtLeast(0.28f)
                else -> 1f
            }.let { if (userScrolling && !isCurrent) maxOf(it, 0.88f) else it }
            val scale by animateFloatAsState(targetScale, spring(dampingRatio = 0.7f, stiffness = 220f), label = "lyScale")
            val alpha by animateFloatAsState(targetAlpha, tween(420), label = "lyAlpha")
            // Parmakla gezerken bütün satırlar okunur olsun
            val wantsBlur = !saver && !userScrolling && (animation == "focus" || soft || blurPref) && !isCurrent && Build.VERSION.SDK_INT >= 31
            val blurTarget = if (wantsBlur) (distance * if (soft) 1.4f else 1.2f).coerceAtMost(if (soft) 5f else 4f) else 0f
            val blurAnim by animateFloatAsState(blurTarget, tween(420), label = "lyBlur")
            val blur = blurAnim.dp

            val below = translated.getOrNull(i)
            val modifier = Modifier
                .fillMaxWidth()
                .press(
                    label = "Buraya atla",
                    onLongClick = if (line.text.isBlank()) null else ({ ui.show(SheetSpec.LyricCard.of(song, lyrics.lines, i)) }),
                ) { app.player.seekTo(line.timeMs) }
                .padding(top = linePad, bottom = if (below == null) linePad else 2.dp)
                .graphicsLayer {
                    scaleX = scale; scaleY = scale; this.alpha = alpha
                    // Harf harf: yükselen harf ve parıltısı satırın kenarında kesilmesin
                    if (animation == "letters") compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (textAlign == TextAlign.Center) 0.5f else 0f, 0.5f)
                }
                .then(when {
                    blur <= 0.3.dp -> Modifier
                    animation == "letters" -> Modifier.blur(blur, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                    else -> Modifier.blur(blur)
                })

            Column(Modifier.fillMaxWidth()) {
            val pastColor = if (animation == "fill" || animation == "word") c.faint else c.muted
            when {
                line.text.isBlank() && next - line.timeMs >= 3_000 && i < lines.lastIndex -> BreakDots(
                    isCurrent, { position.longValue + LYRIC_LEAD_MS - line.timeMs }, next - line.timeMs,
                    textSize, lineFactor, centered = textAlign == TextAlign.Center, color = if (isCurrent) hi else c.muted, modifier = modifier,
                )
                animation == "letters" -> {
                    val plan = remember(line, text, next) {
                        val words = line.words.map { it.copy(timeMs = it.timeMs - line.timeMs) }
                        val placed = if (upper) LetterTiming.upperWords(line.text, words) { it.uppercase(java.util.Locale("tr")) } else words
                        LetterTiming.plan(text, next - line.timeMs, placed)
                    }
                    LetterLine(text, plan, isCurrent, { (position.longValue + LYRIC_LEAD_MS - line.timeMs).toFloat() }, baseStyle, modifier)
                }
                isCurrent && animation in SUNG_STYLES -> SungLine(text, animation, sung, hi, baseStyle, modifier)
                isCurrent -> Txt(text, baseStyle, modifier = modifier, color = c.ink)
                animation == "apple" -> Txt(text, baseStyle, modifier = modifier, color = c.ink)
                else -> Txt(text, baseStyle, modifier = modifier, color = if (i < currentIndex) pastColor else c.muted)
            }
            if (below != null) Translated(
                below, textSize.toFloat(), textAlign, if (isCurrent) c.ink else c.muted,
                Modifier.press(label = "Buraya atla") { app.player.seekTo(line.timeMs) }.padding(bottom = linePad)
                    .graphicsLayer { this.alpha = if (isCurrent) 0.82f else alpha * 0.9f }
                    .then(if (blur <= 0.3.dp) Modifier else Modifier.blur(blur, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)),
            )
            }
        }
    }
        if (userScrolling && currentIndex >= 0) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape).background(c.surface)
                    .press(label = "Çalan söze dön") { userScrolling = false }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdtIcon(AdtIcons.Lyrics, null, tint = c.accent, size = 16.dp)
                Spacer(Modifier.width(8.dp))
                Txt("Çalan söze dön", AdtTheme.type.bodyStrong, color = c.ink)
            }
        }
    }
}

/** Söz satırının altındaki küçük Türkçesi. */
@Composable
private fun Translated(text: String, size: Float, align: TextAlign, color: Color, modifier: Modifier) = Txt(
    text,
    AdtTheme.type.body.copy(fontSize = (size * 0.62f).coerceAtLeast(13f).sp, lineHeight = (size * 0.82f).coerceAtLeast(17f).sp, fontWeight = FontWeight.Medium),
    modifier = Modifier.fillMaxWidth().then(modifier), color = color, align = align,
)

/** Ayar açıksa sözlerin satır satır Türkçesi; kapalıyken, yüklenirken ya da sözler zaten Türkçeyse boş. */
@Composable
private fun rememberTranslation(song: Song, lyrics: Lyrics): List<String?> {
    val app = LocalContext.current.container
    val on by app.settings.lyricsTranslate.flow.collectAsState()
    val out by produceState(emptyList<String?>(), lyrics, on) {
        value = emptyList()
        if (!on) return@produceState
        value = try {
            app.translator.translate(song.id, lyrics.lines.map { it.text })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            app.toast("Çeviri şu an alınamadı")
            emptyList()
        }
    }
    return out
}

/** Kaydırılan içeriğin üst ve alt kenarı yumuşakça kaybolur. */
fun Modifier.fadingEdges(top: androidx.compose.ui.unit.Dp = 36.dp, bottom: androidx.compose.ui.unit.Dp = 64.dp): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val t = (top.toPx() / size.height).coerceIn(0f, 0.5f)
        val b = (bottom.toPx() / size.height).coerceIn(0f, 0.5f)
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, t to Color.Black, 1f - b to Color.Black, 1f to Color.Transparent),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

private const val LYRIC_LEAD_MS = 250L
private val SUNG_STYLES = setOf("fill", "word", "apple", "glow")

/** Çalan satır: her karede yalnızca bu bileşen yenilenir, listenin kalanı yerinde durur. */
@Composable
private fun SungLine(text: String, animation: String, sung: () -> Float, hi: Color, baseStyle: TextStyle, modifier: Modifier) {
    val c = AdtTheme.colors
    val f = if (animation == "glow") 1f else sung()
    when {
        animation == "fill" -> {
            val brush = Brush.horizontalGradient(
                0f to hi, f to hi, (f + 0.02f).coerceAtMost(1f) to c.ink, 1f to c.ink,
            )
            androidx.compose.foundation.text.BasicText(text, modifier, style = baseStyle.merge(TextStyle(brush = brush)))
        }
        animation == "word" -> {
            // Kelime kelime: süre, harf sayısına göre kelimelere paylaştırılır.
            val words = text.split(" ")
            val total = words.sumOf { it.length + 1 }.coerceAtLeast(1)
            val annotated = androidx.compose.ui.text.buildAnnotatedString {
                var acc = 0
                words.forEachIndexed { wi, w ->
                    val start = acc.toFloat() / total
                    acc += w.length + 1
                    val end = acc.toFloat() / total
                    val color = when {
                        f >= end -> hi
                        f > start -> androidx.compose.ui.graphics.lerp(c.ink, hi, ((f - start) / (end - start)).coerceIn(0f, 1f))
                        else -> c.ink
                    }
                    withStyle(androidx.compose.ui.text.SpanStyle(color = color)) { append(w) }
                    if (wi < words.size - 1) append(" ")
                }
            }
            androidx.compose.foundation.text.BasicText(annotated, modifier, style = baseStyle)
        }
        animation == "apple" -> {
            // Apple Music: kelimeler sırayla soluktan parlağa döner
            val words = text.split(" ")
            val total = words.sumOf { it.length + 1 }.coerceAtLeast(1)
            val annotated = androidx.compose.ui.text.buildAnnotatedString {
                var acc = 0
                words.forEachIndexed { wi, w ->
                    val start = acc.toFloat() / total
                    acc += w.length + 1
                    val end = acc.toFloat() / total
                    val t = ((f - start) / (end - start)).coerceIn(0f, 1f)
                    withStyle(androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.lerp(c.ink.copy(alpha = 0.38f), c.ink, t))) { append(w) }
                    if (wi < words.size - 1) append(" ")
                }
            }
            androidx.compose.foundation.text.BasicText(
                annotated, modifier,
                style = baseStyle.copy(shadow = androidx.compose.ui.graphics.Shadow(c.ink.copy(alpha = 0.25f * f), blurRadius = 18f)),
            )
        }
        animation == "glow" -> {
            androidx.compose.foundation.text.BasicText(
                text, modifier,
                style = baseStyle.copy(
                    color = hi,
                    shadow = androidx.compose.ui.graphics.Shadow(hi.copy(alpha = 0.7f), blurRadius = 28f),
                ),
            )
        }
    }
}

/**
 * Oynatıcının konumu saniyede 5 kez gelir; sözler akıcı olsun diye aradaki kareler geçen süreye
 * ve çalma hızına göre doldurulur ([SmoothClock]: sarma olmadıkça geri gitmez).
 */
@Composable
private fun rememberSmoothPosition(progress: State<Progress>): LongState {
    val app = LocalContext.current.container
    val clock = remember { SmoothClock(progress.value.position) }
    val out = remember { mutableLongStateOf(progress.value.position) }
    val playing by remember { app.player.state.map { it.isPlaying to it.speed }.distinctUntilChanged() }
        .collectAsState(app.player.state.value.let { it.isPlaying to it.speed })
    LaunchedEffect(playing) {
        val (run, speed) = playing
        if (!run) {
            snapshotFlow { progress.value }.collect { out.longValue = clock.rest(it.position, it.seek).coerceIn(0, it.duration.takeIf { d -> d > 0 } ?: Long.MAX_VALUE) }
            return@LaunchedEffect
        }
        while (true) {
            val frame = withFrameMillis { it }
            val p = progress.value
            val age = if (p.at == 0L) 0L else System.nanoTime() / 1_000_000 - p.at
            out.longValue = clock.frame(frame, p.position, age, speed, p.seek).coerceIn(0, p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)
        }
    }
    return out
}

@Composable
private fun LyricsMessage(title: String, message: String, action: String = "Tekrar dene", onRetry: () -> Unit) {
    val c = AdtTheme.colors
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Txt(title, AdtTheme.type.headline)
        Spacer(Modifier.height(6.dp))
        Txt(message, AdtTheme.type.body, color = c.muted)
        Spacer(Modifier.height(14.dp))
        Txt(action.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.accent, modifier = Modifier.press(label = action, onClick = onRetry).padding(vertical = 8.dp))
    }
}

/** Mini oynatıcının listelerin altında kapladığı yer (kart + altındaki boşluk). */
val MINI_PLAYER_SPACE = 72.dp

/**
 * Alt menünün üstünde duran küçük oynatıcı: çalan şarkının renginden hafifçe boyanan bir kart.
 * Yukarı çekince parmağı izleyerek açılır, yana kaydırınca şarkı değişir, aşağı çekince çalma biter.
 * [inBar]: yan tutulan telefonda sekmelerle aynı satırdadır (altında liste yok, gölge ve geçiş gerekmez).
 */
@Composable
fun MiniPlayer(modifier: Modifier = Modifier, inBar: Boolean = false) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val state by app.player.state.collectAsState()
    val progress = app.player.progress.collectAsState()
    // Kapanırken (sıra boşalınca) kart son şarkıyla birlikte insin
    var last by remember { mutableStateOf(state.current) }
    state.current?.let { last = it }
    val song = last ?: return
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val showProgress by app.settings.miniPlayerProgress.flow.collectAsState()
    val online by app.network.online.collectAsState()
    val shape = AdtTheme.cardShape
    val coverSize = if (inBar) 40.dp else 46.dp
    val bg by animateColorAsState(c.tint(if (c.isDark) 0.20f else 0.16f), tween(if (AdtTheme.reduceMotion) 0 else 450), label = "miniBg")
    val fade = c.paper

    Box(
        modifier
            .fillMaxWidth()
            .height(if (inBar) 60.dp else MINI_PLAYER_SPACE)
            // Listenin sonu kartın arkasında yumuşakça kaybolsun
            .then(if (inBar) Modifier else Modifier.background(Brush.verticalGradient(0f to fade.copy(alpha = 0f), 0.55f to fade.copy(alpha = 0.92f), 1f to fade)))
            .graphicsLayer {
                translationY = dragY.value.coerceAtLeast(0f)
                alpha = (1f - (dragY.value / 260f).coerceIn(0f, 0.85f)) * (1f - (ui.player.fraction.value / 0.2f).coerceIn(0f, 1f))
            }
            .padding(horizontal = 8.dp)
            .padding(top = if (inBar) 4.dp else 0.dp, bottom = if (inBar) 4.dp else 8.dp)
            .shadow(if (c.isDark || inBar) 0.dp else 6.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(shape)
            .background(bg)
            .border(1.dp, c.line.copy(alpha = 0.7f), shape)
            .pointerInput(Unit) {
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var sum = 0f
                var opening = false
                detectVerticalDragGestures(
                    onDragStart = { tracker.resetTracking(); sum = 0f; opening = false },
                    onDragEnd = {
                        scope.launch {
                            when {
                                opening -> settlePlayer(ui, tracker.calculateVelocity().y)
                                // Yeterince aşağı çekildi ya da hızla aşağı atıldı
                                dragY.value > 56.dp.toPx() || (dragY.value > 12.dp.toPx() && tracker.calculateVelocity().y > 900.dp.toPx()) -> {
                                    dragY.animateTo(400f, tween(160))
                                    app.player.stopAndClear()
                                    kotlinx.coroutines.delay(260)
                                    dragY.snapTo(0f)
                                }
                                else -> dragY.animateTo(0f, spring(dampingRatio = 0.6f))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { if (opening) settlePlayer(ui, 0f) else dragY.animateTo(0f) } },
                    onVerticalDrag = { ch, dy ->
                        ch.consume()
                        sum += dy
                        tracker.addPosition(ch.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, sum))
                        if (!opening && dy < 0f && dragY.value <= 0f) opening = true
                        scope.launch { if (opening) ui.player.drag(dy) else dragY.snapTo(dragY.value + dy) }
                    },
                )
            }
            .press(label = "Oynatıcıyı aç") { ui.openPlayer() },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 9.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .graphicsLayer { translationX = offset.value; alpha = 1f - (abs(offset.value) / 600f).coerceIn(0f, 0.7f) }
                    .pointerInput(song.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    when {
                                        offset.value < -48.dp.toPx() -> app.player.next()
                                        offset.value > 48.dp.toPx() -> app.player.previous()
                                    }
                                    offset.animateTo(0f)
                                }
                            },
                            onDragCancel = { scope.launch { offset.animateTo(0f) } },
                            onHorizontalDrag = { ch, dx -> ch.consume(); scope.launch { offset.snapTo(offset.value + dx) } },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(coverSize).miniCoverSpot(AdtTheme.corner * 0.6f), contentAlignment = Alignment.Center) {
                    Crossfade(song.thumbnail, animationSpec = tween(260), label = "miniCover") { Cover(it, Modifier.size(coverSize), shape = AdtTheme.smallShape) }
                    // İlk çalmada / ararken yükleniyor olduğu görülsün
                    if (state.isBuffering) {
                        Box(Modifier.size(coverSize).clip(AdtTheme.smallShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            PlayingBars(Color.White, true)
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(song.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt(if (state.isBuffering) (if (online) "Yükleniyor…" else "İnternet bekleniyor…") else song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
            }
            Box(
                Modifier.size(48.dp).press(label = if (state.active) "Duraklat" else "Çal") { app.player.togglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                PlayPauseIcon(state.active, c.ink, 26.dp)
            }
            IconBtn(AdtIcons.Next, "Sonraki", { app.player.next() }, iconSize = 24.dp, enabled = state.hasNext || state.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF)
        }
        if (showProgress) {
            val fill = c.accent
            val track = c.ink.copy(alpha = 0.10f)
            // Yalnızca çizimde okunur: çubuk ilerlerken mini oynatıcı yeniden kurulmaz
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp).height(2.dp)) {
                drawRect(track)
                drawRect(fill, size = Size(size.width * progress.value.fraction.coerceIn(0f, 1f), size.height))
            }
        }
    }
}

/** Çal/Duraklat simgesi: dönerek ve büyüyerek değişir. */
@Composable
fun PlayPauseIcon(playing: Boolean, tint: Color, size: androidx.compose.ui.unit.Dp) {
    if (AdtTheme.reduceMotion) {
        AdtIcon(if (playing) AdtIcons.Pause else AdtIcons.Play, if (playing) "Duraklat" else "Çal", tint = tint, size = size)
        return
    }
    AnimatedContent(
        targetState = playing,
        transitionSpec = {
            (scaleIn(spring(dampingRatio = 0.55f, stiffness = 600f), initialScale = 0.4f) + fadeIn(tween(120))) togetherWith
                (scaleOut(tween(120), targetScale = 0.4f) + fadeOut(tween(100)))
        },
        label = "playPause",
    ) { p ->
        AdtIcon(if (p) AdtIcons.Pause else AdtIcons.Play, if (p) "Duraklat" else "Çal", tint = tint, size = size)
    }
}
