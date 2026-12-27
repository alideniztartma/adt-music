package com.alideniz.adtmusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.YouTubeRepository
import com.alideniz.adtmusic.data.cloud.FriendInbox
import com.alideniz.adtmusic.platform.BackDispatcher
import com.alideniz.adtmusic.platform.BackHandler
import com.alideniz.adtmusic.platform.Context
import com.alideniz.adtmusic.platform.LocalContext
import com.alideniz.adtmusic.platform.PrefStore
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.SheetHost
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.desktop.DeskUi
import com.alideniz.adtmusic.ui.desktop.LocalDeskUi
import com.alideniz.adtmusic.ui.desktop.MiniWindow
import com.alideniz.adtmusic.ui.desktop.NavMark
import com.alideniz.adtmusic.ui.desktop.PlayerBar
import com.alideniz.adtmusic.ui.desktop.SidePanel
import com.alideniz.adtmusic.ui.desktop.SidePanelView
import com.alideniz.adtmusic.ui.desktop.Sidebar
import com.alideniz.adtmusic.ui.desktop.TopBar
import com.alideniz.adtmusic.ui.desktop.VLine
import com.alideniz.adtmusic.ui.screens.ArtistScreen
import com.alideniz.adtmusic.ui.screens.CollectionScreen
import com.alideniz.adtmusic.ui.screens.DownloadsScreen
import com.alideniz.adtmusic.ui.screens.EqualizerScreen
import com.alideniz.adtmusic.ui.screens.FollowingScreen
import com.alideniz.adtmusic.ui.screens.HistoryScreen
import com.alideniz.adtmusic.ui.screens.HomeScreen
import com.alideniz.adtmusic.ui.screens.LibraryScreen
import com.alideniz.adtmusic.ui.screens.LikedScreen
import com.alideniz.adtmusic.ui.screens.LocalPlaylistScreen
import com.alideniz.adtmusic.ui.screens.MoodScreen
import com.alideniz.adtmusic.ui.screens.SearchScreen
import com.alideniz.adtmusic.ui.screens.SettingsScreen
import com.alideniz.adtmusic.ui.screens.StatsScreen
import com.alideniz.adtmusic.ui.screens.WrappedScreen
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.rememberCoverAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath

/** Uygulamanın geri gitme işlevi (Esc / fare geri düğmesi / Alt+Sol). */
private var globalBack: () -> Unit = {}

/** Arama kutusuna odaklanma (Ctrl+K / Ctrl+F). */
private var focusSearch: () -> Unit = {}

/** Sağ paneli değiştirme (Ctrl+L sözler, Ctrl+Q sıra). */
private var togglePanel: (SidePanel) -> Unit = {}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    com.alideniz.adtmusic.platform.loadSystemCppFirst()
    applyDisplayScale()
    System.setProperty("skiko.renderApi", System.getProperty("skiko.renderApi") ?: if (com.alideniz.adtmusic.platform.isWindows) "DIRECT3D" else "OPENGL")

    SingletonImageLoader.setSafe { ctx: PlatformContext ->
        ImageLoader.Builder(ctx)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { appContainer.httpClient })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(ctx, 0.2).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(Context.instance.cacheDir.resolve("covers").toOkioPath())
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .crossfade(220)
            .build()
    }
    // Yalnız paketlemede (acilis-arsivi.sh): yüklenen sınıflar arşive yazılsın diye sayfaları gezip kapanır
    if (ArchiveTour.active) kotlin.concurrent.thread(isDaemon = true) {
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(75_000) { ArchiveTour.finished.await() } }
        kotlin.system.exitProcess(0)
    }
    // Veritabanı ve ayarlar burada, yazı tipleri ve arayüz sınıfları yan iş parçacığında: ikisi birlikte biter
    val warmup = startWarmup()
    val container = appContainer
    warmup.join(3_000)
    com.alideniz.adtmusic.platform.setLinuxWindowClass(com.alideniz.adtmusic.platform.dbus.Mpris.DESKTOP_ENTRY)

    application {
        val windowState = rememberWindowState(placement = WindowPlacement.Maximized, size = DpSize(1280.dp, 820.dp) * com.alideniz.adtmusic.ui.components.DeskWindow.extraScale)
        val playerState by container.player.state.collectAsState()
        val song = playerState.current
        val scope = rememberCoroutineScope()
        var closing by remember { mutableStateOf(false) }
        val close: () -> Unit = {
            if (!closing) {
                closing = true
                // Kapanışta bir şey takılırsa uygulama görünmeden açık kalmasın: ayarlar yazılır, süreç biter
                kotlin.concurrent.thread(isDaemon = true, name = "adt-kapanis-bekcisi") {
                    Thread.sleep(8_000)
                    runCatching { PrefStore.flush() }
                    com.alideniz.adtmusic.platform.exitNow()
                }
                // Pencere hemen kaybolur; kayıt ve eşitleme arkada biter (eskiden pencere 4 sn donuk kalabiliyordu)
                scope.launch {
                    delay(30)
                    runCatching { container.player.shutdown() }
                    // Son dinlemeler öbür cihaza geçsin: en fazla 4 sn bekle
                    if (container.account.signedIn) kotlinx.coroutines.withTimeoutOrNull(4_000) {
                        runCatching { container.social.touchPresence(active = false) }
                        runCatching { container.account.sync() }
                    } else delay(150)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PrefStore.flush() }
                    if (com.alideniz.adtmusic.platform.isWindows) exitApplication() else com.alideniz.adtmusic.platform.exitNow()
                }
            }
        }
        com.alideniz.adtmusic.ui.components.DeskWindow.minimized = windowState.isMinimized || MiniWindow.open
        if (MiniWindow.open && !closing) MiniWindow(container)
        Window(
            onCloseRequest = close,
            visible = !closing && !MiniWindow.open,
            state = windowState,
            title = if (song != null) "${song.title} · ${song.artist} — ADT Music" else "ADT Music",
            icon = painterResource("icon.png"),
            onPreviewKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) return@Window false
                val p = container.player
                when {
                    e.key == Key.Escape -> { if (!BackDispatcher.dispatch()) globalBack(); true }
                    e.key == Key.MediaPlayPause -> { p.togglePlay(); true }
                    e.key == Key.MediaNext -> { p.next(); true }
                    e.key == Key.MediaPrevious -> { p.previous(); true }
                    e.key == Key.F11 -> {
                        windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
                        true
                    }
                    e.isAltPressed && e.key == Key.DirectionLeft -> { globalBack(); true }
                    e.isCtrlPressed && (e.key == Key.K || e.key == Key.F) -> { focusSearch(); true }
                    e.isCtrlPressed && e.key == Key.M -> { if (p.state.value.current != null) MiniWindow.open = true; true }
                    e.isCtrlPressed && e.key == Key.L -> { togglePanel(SidePanel.LYRICS); true }
                    e.isCtrlPressed && e.key == Key.Q -> { togglePanel(SidePanel.QUEUE); true }
                    e.isCtrlPressed && e.key == Key.Spacebar -> { p.togglePlay(); true }
                    e.isCtrlPressed && e.isShiftPressed && e.key == Key.DirectionRight -> { p.seekBy(10_000); true }
                    e.isCtrlPressed && e.isShiftPressed && e.key == Key.DirectionLeft -> { p.seekBy(-10_000); true }
                    e.isCtrlPressed && e.key == Key.DirectionRight -> { p.next(); true }
                    e.isCtrlPressed && e.key == Key.DirectionLeft -> { p.previous(); true }
                    e.isCtrlPressed && e.key == Key.DirectionUp -> { p.setVolume(p.volume.value + 0.05f); true }
                    e.isCtrlPressed && e.key == Key.DirectionDown -> { p.setVolume(p.volume.value - 0.05f); true }
                    else -> false
                }
            },
        ) {
            window.minimumSize = com.alideniz.adtmusic.ui.components.DeskWindow.extraScale.let { java.awt.Dimension((900 * it).toInt(), (620 * it).toInt()) }
            LaunchedEffect(Unit) { container.player.connect() }
            LaunchedEffect(Unit) { container.updater.requestExit = close }
            // Linux: klavye medya tuşları, panel ve kilit ekranındaki oynatıcı
            LaunchedEffect(Unit) {
                com.alideniz.adtmusic.playback.runDesktopMedia(
                    container.player,
                    raise = { MiniWindow.open = false; windowState.isMinimized = false; window.toFront(); window.requestFocus() },
                    quit = close,
                )
            }
            // Pencere öndeyken arkadaş bildirimleri ve sohbet daha sık bakar (Android'deki onResume/onStop)
            LaunchedEffect(Unit) {
                container.social.foreground = window.isFocused || window.isActive
                val desk = com.alideniz.adtmusic.ui.components.DeskWindow
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) {
                        container.social.foreground = true
                        desk.focused = true
                        if (container.account.signedIn) container.appScope.launch { runCatching { container.social.touchPresence() } }
                    }
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) {
                        container.social.foreground = false
                        desk.focused = false
                        if (container.account.signedIn) container.appScope.launch { container.account.autoSync() }
                    }
                })
            }
            Box(
                Modifier.fillMaxSize().onPointerEvent(PointerEventType.Press) { ev ->
                    // Farenin "geri" düğmesi
                    if (ev.button == PointerButton.Back) { if (!BackDispatcher.dispatch()) globalBack() }
                }
            ) {
                DeskTheme(container) {
                    DesktopRoot()
                }
            }
        }
    }
}

/** Ayarlardaki tema; ana pencere ve küçük pencere aynı görünsün. */
@Composable
internal fun DeskTheme(container: AppContainer, content: @Composable () -> Unit) {
    val settings = container.settings
    val playerState by container.player.state.collectAsState()
    val themeMode by settings.theme.flow.collectAsState()
    val dynamic by settings.dynamicColor.flow.collectAsState()
    val accentInt by settings.accentColor.flow.collectAsState()
    val pureBlack by settings.pureBlack.flow.collectAsState()
    val cornerStyle by settings.cornerStyle.flow.collectAsState()
    val fontScale by settings.fontScale.flow.collectAsState()
    val reduceMotion by settings.reduceMotion.flow.collectAsState()
    val fixedAccent = Color(accentInt)
    val coverAccent = rememberCoverAccent(playerState.current?.thumbnail, fallback = fixedAccent)

    val base = androidx.compose.ui.platform.LocalDensity.current
    val density = androidx.compose.ui.unit.Density(base.density * com.alideniz.adtmusic.ui.components.DeskWindow.extraScale, base.fontScale)
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides density) {
        AdtTheme(
            themeMode = themeMode,
            accent = if (dynamic) coverAccent else fixedAccent,
            pureBlack = pureBlack,
            corner = when (cornerStyle) {
                "soft" -> 10.dp
                "round" -> 22.dp
                else -> 0.dp
            },
            fontScale = fontScale,
            reduceMotion = reduceMotion,
        ) {
            content()
        }
    }
}

/**
 * Yüksek çözünürlüklü ekranlar: Linux'ta (özellikle KDE/GNOME Wayland altında XWayland) Java sistemin
 * ölçek ayarını görmez ve her şeyi 1x, yani çok küçük çizer. Ölçek sırayla şuradan okunur:
 * ADT_SCALE ortam değişkeni → KDE'nin XWayland ölçeği → GDK_SCALE / QT_SCALE_FACTOR → Xft.dpi.
 * Windows ve macOS ölçeği zaten doğru bildirir, onlara dokunulmaz.
 *
 * Java Linux'ta yalnız tam sayı ölçek bilir, 1,75'i 1'e yuvarlar. Tam kısmı Java'ya, kalanı [DeskWindow.extraScale]
 * ile arayüzün kendisine verilir.
 */
private fun applyDisplayScale() {
    if (com.alideniz.adtmusic.platform.isWindows) return
    if (System.getProperty("os.name").orEmpty().lowercase().contains("mac")) return
    if (System.getProperty("sun.java2d.uiScale") != null) return
    fun f(v: String?) = v?.trim()?.replace(',', '.')?.toFloatOrNull()?.takeIf { it in 0.5f..6f }
    val home = System.getProperty("user.home")
    val scale = f(System.getenv("ADT_SCALE"))
        ?: runCatching {
            val cfg = java.io.File(System.getenv("XDG_CONFIG_HOME")?.ifBlank { null } ?: "$home/.config", "kwinrc")
            var inX = false
            var found: Float? = null
            if (cfg.exists()) cfg.forEachLine { line ->
                val t = line.trim()
                if (t.startsWith("[")) inX = t == "[Xwayland]"
                else if (inX && t.startsWith("Scale=")) found = f(t.substringAfter("="))
            }
            found
        }.getOrNull()
        ?: f(System.getenv("GDK_SCALE"))
        ?: f(System.getenv("QT_SCALE_FACTOR"))
        ?: runCatching {
            val p = ProcessBuilder("xrdb", "-query").redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            Regex("""Xft\.dpi:\s*([0-9.]+)""").find(out)?.groupValues?.get(1)?.toFloatOrNull()?.div(96f)
        }.getOrNull()
    if (scale != null && scale > 1.05f) {
        val (whole, extra) = splitScale(scale)
        System.setProperty("sun.java2d.uiScale", "$whole")
        System.setProperty("sun.java2d.uiScale.enabled", "true")
        com.alideniz.adtmusic.ui.components.DeskWindow.extraScale = extra
    }
}

/** 1,75 → (1, 1,75) · 2,5 → (2, 1,25) · 2 → (2, 1) */
internal fun splitScale(scale: Float): Pair<Int, Float> {
    val whole = scale.toInt().coerceAtLeast(1)
    return whole to scale / whole
}

/** Kenar çubuğundaki ana bölümler: bunlara gidince yığın sıfırlanır. */
private val TOP_LEVEL = setOf(Routes.HOME, Routes.SEARCH, Routes.LIBRARY)

@Composable
private fun DesktopRoot() {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val reduce = AdtTheme.reduceMotion
    val nav = rememberNavController()
    val ui = remember(nav) {
        AppUi(
            navigateImpl = { route -> navigateTo(nav, route) },
            backImpl = { nav.popBackStack() },
        )
    }
    val desk = remember { DeskUi() }
    val playerState by app.player.state.collectAsState()
    val hasSong = playerState.current != null
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val mark = NavMark(
        currentRoute,
        if (currentRoute == Routes.PLAYLIST) backStack?.arguments?.getLong("id") else null,
    )
    val haptics by app.settings.haptics.flow.collectAsState()
    val pressAnim by app.settings.pressAnimation.flow.collectAsState()

    // ---- açılış işleri (bir kez)
    LaunchedEffect(Unit) {
        val start = app.settings.startTab.value
        if (start != Routes.HOME && start in TOP_LEVEL) navigateTo(nav, start)
    }
    LaunchedEffect(Unit) {
        delay(1500)
        FriendInbox.startLoop(context)
        app.social.watchCurrentSong()
        app.social.startPresence()
        if (app.account.signedIn) app.appScope.launch {
            runCatching { app.social.ensureProfile() }
            app.account.autoSync()
            runCatching { app.blends.refreshMyTaste(force = false) }
        }
        // Masaüstü uzun süre açık kalır: telefondaki dinlemeler 5 dakikada bir gelsin
        app.appScope.launch {
            while (true) {
                delay(5 * 60_000L)
                if (app.account.signedIn) app.account.autoSync()
            }
        }
        val due = runCatching { app.dao.dueCapsules(System.currentTimeMillis()) }.getOrDefault(emptyList())
        if (due.isNotEmpty()) {
            val first = due.first()
            app.dao.markRevealed(first.moment.id)
            ui.show(SheetSpec.Capsule(first.copy(moment = first.moment.copy(revealed = true))))
            return@LaunchedEffect
        }
        app.checkBadges()
        if (app.settings.autoUpdateCheck.value) {
            val info = runCatching { app.updater.check() }.getOrNull()
            if (info != null) ui.show(SheetSpec.Update)
        }
    }

    if (ArchiveTour.active) LaunchedEffect(Unit) { ArchiveTour.run(app, ui, desk) }

    // Esc / fare geri düğmesi: önce oynatıcıyı kapat, sonra sayfayı geri al
    globalBack = {
        if (ui.playerExpanded) ui.playerExpanded = false
        else if (nav.previousBackStackEntry != null) nav.popBackStack()
    }
    focusSearch = { runCatching { desk.searchFocus.requestFocus() } }
    togglePanel = { desk.toggle(it) }

    fun search(q: String) {
        val text = q.trim()
        if (text.isEmpty()) return
        // YouTube ya da Mixtape bağlantısı yapıştırıldıysa doğrudan aç
        val video = YouTubeRepository.videoIdOf(text)
        val list = YouTubeRepository.playlistIdOf(text)
        when {
            text.contains("alideniz.me/mixtape") || text.contains("adtmusic://blend") -> {
                val code = com.alideniz.adtmusic.data.cloud.Blends.codeOf(text)
                if (code == null) app.toast("Davet linki bozuk") else {
                    app.blends.pendingInvite.value = code
                    ui.navigate(Routes.BLENDS)
                }
            }
            list != null && text.startsWith("http") -> ui.navigate(Routes.collection("https://www.youtube.com/playlist?list=$list", CollectionKind.PLAYLIST))
            video != null && text.startsWith("http") -> app.appScope.launch {
                runCatching { app.youtube.song(video) }
                    .onSuccess { app.player.playRadio(it) }
                    .onFailure { if (it !is kotlinx.coroutines.CancellationException) app.toast("Bağlantı açılamadı") }
            }
            else -> {
                if (currentRoute != Routes.SEARCH) navigateTo(nav, Routes.SEARCH)
                app.pendingSearch.value = text
            }
        }
    }

    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    CompositionLocalProvider(
        LocalAppUi provides ui,
        LocalDeskUi provides desk,
        LocalBottomInset provides 28.dp,
        com.alideniz.adtmusic.ui.components.LocalHapticsEnabled provides haptics,
        com.alideniz.adtmusic.ui.components.LocalPressStyle provides (if (reduce) "none" else pressAnim),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(c.paper)) {
            val narrow = maxWidth < 1100.dp
            val panelInline = maxWidth >= 1240.dp
            val collapsed = desk.sidebarCollapsed || narrow
            val panel = desk.panel
            // Tam ekran oynatıcı her yeri kapladığında altındaki sayfa çizilmez (yoksa her karede boşuna çiziliyordu)
            var covered by remember { mutableStateOf(false) }

            Column(Modifier.fillMaxSize().drawWithContent { if (!covered) drawContent() }) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Sidebar(mark, collapsed, onNavigate = { ui.navigate(it) })
                    VLine()
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        TopBar(
                            canGoBack = backStack != null && nav.previousBackStackEntry != null,
                            onBack = { globalBack() },
                            onSearch = { search(it) },
                            onNavigate = { ui.navigate(it) },
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            NavHost(
                                navController = nav,
                                startDestination = Routes.HOME,
                                enterTransition = {
                                    if (reduce) fadeIn(tween(150))
                                    else slideInHorizontally(tween(320, easing = emphasized)) { it / 14 } + fadeIn(tween(220))
                                },
                                exitTransition = { fadeOut(tween(140)) },
                                popEnterTransition = {
                                    if (reduce) fadeIn(tween(150))
                                    else slideInHorizontally(tween(320, easing = emphasized)) { -it / 14 } + fadeIn(tween(220))
                                },
                                popExitTransition = {
                                    if (reduce) fadeOut(tween(120))
                                    else slideOutHorizontally(tween(260, easing = emphasized)) { it / 14 } + fadeOut(tween(160))
                                },
                                modifier = Modifier.fillMaxSize(),
                            ) { routes() }

                            // Birlikte dinleme şeridi
                            com.alideniz.adtmusic.ui.screens.ListenBanner(
                                Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).padding(bottom = 12.dp)
                            )
                            MessageHost(Modifier.align(Alignment.BottomEnd)) { sc -> handleShortcut(sc, ui) }
                        }
                    }
                    if (panelInline) {
                        AnimatedVisibility(
                            panel != null,
                            enter = expandHorizontally(tween(220)) + fadeIn(),
                            exit = shrinkHorizontally(tween(200)) + fadeOut(),
                        ) {
                            var last by remember { mutableStateOf(SidePanel.QUEUE) }
                            panel?.let { last = it }
                            Row {
                                VLine()
                                SidePanelView(last, Modifier.width(360.dp))
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                PlayerBar(wide = panelInline)
            }

            // Dar pencerede sağ panel içeriğin üstünde açılır
            if (!panelInline) {
                AnimatedVisibility(
                    panel != null,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 65.dp, bottom = 93.dp),
                    enter = slideInHorizontally(tween(220)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(200)) { it } + fadeOut(),
                ) {
                    var last by remember { mutableStateOf(SidePanel.QUEUE) }
                    panel?.let { last = it }
                    Row(Modifier.drawWithContent { if (!covered) drawContent() }.shadow(24.dp)) {
                        VLine()
                        SidePanelView(last, Modifier.width(360.dp))
                    }
                }
            }

            // ---- tam ekran oynatıcı (telefondaki oynatıcı ve stiller)
            AnimatedVisibility(
                visible = ui.playerExpanded && hasSong,
                enter = if (reduce) fadeIn(tween(150)) else
                    slideInVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) { it / 3 } + fadeIn(tween(200)),
                exit = if (reduce) fadeOut(tween(120)) else
                    slideOutVertically(spring(dampingRatio = 1f, stiffness = 520f)) { it / 3 } + fadeOut(tween(200)),
            ) {
                val open = androidx.compose.animation.EnterExitState.Visible
                val full = transition.currentState == open && transition.targetState == open
                SideEffect { covered = full }
                DisposableEffect(Unit) { onDispose { covered = false } }
                val nowComments by app.social.nowComments.collectAsState()
                val prog by app.player.progress.collectAsState()
                val markers = remember(nowComments, prog.duration, playerState.current?.id) {
                    val (id, list) = nowComments ?: return@remember emptyList<Float>()
                    if (id != playerState.current?.id || prog.duration <= 0) emptyList()
                    else list.filter { it.positionMs >= 0 }.map { it.positionMs.toFloat() / prog.duration }
                }
                CompositionLocalProvider(com.alideniz.adtmusic.ui.components.LocalSeekMarkers provides markers) {
                    Box(Modifier.fillMaxSize().background(c.paper)) {
                        com.alideniz.adtmusic.ui.desktop.NowPlaying()
                        com.alideniz.adtmusic.ui.screens.FriendCommentBubble(
                            Modifier.align(Alignment.TopCenter).padding(top = 56.dp)
                        )
                    }
                }
            }

            BackHandler(enabled = ui.playerExpanded) { ui.playerExpanded = false }
            SheetHost(ui)

            // İlk açılış: hesap aç / giriş yap / misafir devam et (bir kez)
            var showWelcome by remember {
                mutableStateOf(app.account.available && !app.account.onboarded && !app.account.signedIn)
            }
            if (showWelcome) {
                fun choose(mode: String?) {
                    app.account.onboarded = true
                    showWelcome = false
                    if (mode != null) ui.navigate(Routes.account(mode))
                }
                BackHandler { choose(null) }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Box(Modifier.widthIn(max = 520.dp).fillMaxHeight(0.92f).clip(AdtTheme.shape)) {
                        com.alideniz.adtmusic.ui.screens.WelcomeOverlay(onChoice = { choose(it) })
                    }
                }
            }
            val showFps by app.settings.showFps.flow.collectAsState()
            if (showFps) FpsOverlay(Modifier.align(Alignment.TopEnd))
        }
    }
}

private fun androidx.navigation.NavGraphBuilder.routes() {
    composable(Routes.HOME) { HomeScreen() }
    composable(Routes.SEARCH) { SearchScreen() }
    composable(Routes.LIBRARY) { LibraryScreen() }
    composable(Routes.LIKED) { LikedScreen() }
    composable(Routes.DOWNLOADS) { DownloadsScreen() }
    composable(Routes.HISTORY) { HistoryScreen() }
    composable(Routes.STATS) { StatsScreen() }
    composable(Routes.SETTINGS) { SettingsScreen() }
    composable(Routes.EQUALIZER) { EqualizerScreen() }
    composable(Routes.WRAPPED) { WrappedScreen() }
    composable(Routes.FOLLOWING) { FollowingScreen() }
    composable(Routes.MOMENTS) { com.alideniz.adtmusic.ui.screens.MomentsScreen() }
    composable(Routes.BADGES) { com.alideniz.adtmusic.ui.screens.BadgesScreen() }
    composable(Routes.IMPORT) { com.alideniz.adtmusic.ui.screens.ImportScreen() }
    composable(
        Routes.ACCOUNT,
        arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "login" }),
    ) { e -> com.alideniz.adtmusic.ui.screens.AccountScreen(e.arguments?.getString("mode") ?: "login") }
    composable(Routes.FRIENDS) { com.alideniz.adtmusic.ui.screens.FriendsScreen() }
    composable(Routes.PROFILE) { com.alideniz.adtmusic.ui.screens.ProfileEditScreen() }
    composable(Routes.FRIEND, arguments = listOf(navArgument("uid") { type = NavType.StringType })) { e ->
        com.alideniz.adtmusic.ui.screens.FriendScreen(e.arguments?.getString("uid").orEmpty())
    }
    composable(Routes.CHAT, arguments = listOf(navArgument("uid") { type = NavType.StringType })) { e ->
        com.alideniz.adtmusic.ui.screens.ChatScreen(e.arguments?.getString("uid").orEmpty())
    }
    composable(Routes.BLENDS) { com.alideniz.adtmusic.ui.screens.BlendsScreen() }
    composable(Routes.BLEND, arguments = listOf(navArgument("code") { type = NavType.StringType })) { e ->
        com.alideniz.adtmusic.ui.screens.BlendScreen(e.arguments?.getString("code").orEmpty())
    }
    composable(Routes.MIX, arguments = listOf(navArgument("kind") { type = NavType.StringType })) { e ->
        com.alideniz.adtmusic.ui.screens.MixScreen(e.arguments?.getString("kind").orEmpty(), smart = false)
    }
    composable(Routes.SMART, arguments = listOf(navArgument("kind") { type = NavType.StringType })) { e ->
        com.alideniz.adtmusic.ui.screens.MixScreen(e.arguments?.getString("kind").orEmpty(), smart = true)
    }
    composable(
        Routes.COLLECTION,
        arguments = listOf(
            navArgument("url") { type = NavType.StringType; defaultValue = "" },
            navArgument("kind") { type = NavType.StringType; defaultValue = CollectionKind.PLAYLIST.name },
        ),
    ) { entry ->
        val url = entry.arguments?.getString("url").orEmpty()
        val kind = runCatching { CollectionKind.valueOf(entry.arguments?.getString("kind").orEmpty()) }.getOrDefault(CollectionKind.PLAYLIST)
        CollectionScreen(url, kind)
    }
    composable(
        Routes.ARTIST,
        arguments = listOf(
            navArgument("name") { type = NavType.StringType; defaultValue = "" },
            navArgument("thumb") { type = NavType.StringType; defaultValue = "" },
        ),
    ) { entry ->
        ArtistScreen(entry.arguments?.getString("name").orEmpty(), entry.arguments?.getString("thumb")?.ifBlank { null })
    }
    composable(Routes.PLAYLIST, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
        LocalPlaylistScreen(entry.arguments?.getLong("id") ?: -1L)
    }
    composable(
        Routes.MOOD,
        arguments = listOf(
            navArgument("label") { type = NavType.StringType; defaultValue = "" },
            navArgument("query") { type = NavType.StringType; defaultValue = "" },
        ),
    ) { entry ->
        MoodScreen(entry.arguments?.getString("label").orEmpty(), entry.arguments?.getString("query").orEmpty())
    }
}

/** Kenar çubuğundaki ana bölümler yığını sıfırlar; diğer sayfalar üstüne eklenir. */
private fun navigateTo(nav: NavHostController, route: String) {
    if (route in TOP_LEVEL) {
        val startId = nav.graph.findStartDestination().id
        nav.navigate(route) {
            popUpTo(startId) { inclusive = false }
            launchSingleTop = true
        }
    } else {
        nav.navigate(route) { launchSingleTop = true }
    }
}

/** Arkadaş bildirimine tıklanınca ilgili sayfa. */
private fun handleShortcut(sc: String, ui: AppUi) {
    when {
        sc.startsWith("friend:") -> ui.navigate(Routes.friend(sc.removePrefix("friend:")))
        sc.startsWith("chat:") -> ui.navigate(Routes.chat(sc.removePrefix("chat:")))
        sc == "blends" -> ui.navigate(Routes.BLENDS)
        else -> ui.navigate(Routes.FRIENDS)
    }
}

/** Kısa bildirimler ve arkadaş bildirimleri (sağ altta). */
@Composable
private fun MessageHost(modifier: Modifier = Modifier, onInbox: (String) -> Unit) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    var message by remember { mutableStateOf<String?>(null) }
    var inbox by remember { mutableStateOf<com.alideniz.adtmusic.data.cloud.Social.InboxItem?>(null) }
    LaunchedEffect(Unit) { app.messages.collect { message = it } }
    LaunchedEffect(Unit) { FriendInbox.items.collect { inbox = it } }
    LaunchedEffect(message) { if (message != null) { delay(2800); message = null } }
    LaunchedEffect(inbox) { if (inbox != null) { delay(8000); inbox = null } }

    Column(modifier.padding(20.dp).widthIn(max = 380.dp), horizontalAlignment = Alignment.End) {
        AnimatedVisibility(
            visible = inbox != null,
            enter = slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 500f)) { it } + fadeIn(),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.95f),
        ) {
            var last by remember { mutableStateOf<com.alideniz.adtmusic.data.cloud.Social.InboxItem?>(null) }
            inbox?.let { last = it }
            last?.let { item ->
                Column(
                    Modifier
                        .padding(bottom = 10.dp)
                        .shadow(16.dp, AdtTheme.shape)
                        .clip(AdtTheme.shape)
                        .background(c.paper)
                        .press(label = item.title) { onInbox(item.shortcut); inbox = null }
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Txt(item.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Txt(item.text, AdtTheme.type.caption, color = c.muted, maxLines = 3)
                }
            }
        }
        AnimatedVisibility(
            visible = message != null,
            enter = slideInVertically(spring(dampingRatio = 0.75f, stiffness = 500f)) { it } + fadeIn(),
            exit = fadeOut(tween(200)),
        ) {
            var last by remember { mutableStateOf("") }
            message?.let { last = it }
            Box(
                Modifier
                    .shadow(12.dp, AdtTheme.shape)
                    .clip(AdtTheme.shape)
                    .background(c.ink)
                    .press(label = "Kapat") { message = null }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Txt(last, AdtTheme.type.bodyStrong, color = c.paper, maxLines = 3)
            }
        }
    }
}

/** Ekranın yenileme hızı ve çizilen kare sayısı (Ayarlar → Akıcılık). */
@Composable
private fun FpsOverlay(modifier: Modifier = Modifier) {
    var fps by remember { mutableStateOf(0) }
    var hz by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        var frames = 0
        var start = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { t ->
                if (start == 0L) start = t
                frames++
                if (t - start >= 1_000_000_000L) {
                    fps = frames
                    frames = 0
                    start = t
                    hz = runCatching {
                        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.displayMode.refreshRate.toFloat()
                    }.getOrDefault(0f)
                }
            }
        }
    }
    Box(
        modifier
            .padding(8.dp)
            .background(Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Txt("${hz.toInt()} Hz · $fps FPS", AdtTheme.type.label, color = Color(0xFF7CFF8A))
    }
}
