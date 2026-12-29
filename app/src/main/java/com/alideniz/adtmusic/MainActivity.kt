package com.alideniz.adtmusic

import android.Manifest
import android.app.SearchManager
import android.provider.MediaStore
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.draw.clip
import com.alideniz.adtmusic.ui.screens.FollowingScreen
import com.alideniz.adtmusic.ui.screens.WrappedScreen
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alideniz.adtmusic.core.UsageFeature
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.YouTubeRepository
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.components.SheetHost
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.screens.ArtistScreen
import com.alideniz.adtmusic.ui.screens.CollectionScreen
import com.alideniz.adtmusic.ui.screens.DownloadsScreen
import com.alideniz.adtmusic.ui.screens.EqualizerScreen
import com.alideniz.adtmusic.ui.screens.HistoryScreen
import com.alideniz.adtmusic.ui.screens.HomeScreen
import com.alideniz.adtmusic.ui.screens.LibraryScreen
import com.alideniz.adtmusic.ui.screens.LikedScreen
import com.alideniz.adtmusic.ui.screens.LocalPlaylistScreen
import com.alideniz.adtmusic.ui.screens.MINI_PLAYER_SPACE
import com.alideniz.adtmusic.ui.screens.MiniPlayer
import com.alideniz.adtmusic.ui.PlayerSheet
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import com.alideniz.adtmusic.ui.screens.MoodScreen
import com.alideniz.adtmusic.ui.screens.PlayerScreen
import com.alideniz.adtmusic.ui.screens.SearchScreen
import com.alideniz.adtmusic.ui.screens.SettingsScreen
import com.alideniz.adtmusic.ui.screens.StatsScreen
import com.alideniz.adtmusic.ui.theme.AdtOrange
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.ui.theme.readableOn
import com.alideniz.adtmusic.ui.theme.rememberCoverAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingLink by mutableStateOf<String?>(null)
    private var pendingOpenPlayer by mutableStateOf(false)
    private var pendingShortcut by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Döndürme / tema değişiminde aynı bağlantı ya da kısayol yeniden işlenmesin
        if (savedInstanceState == null) handleIntent(intent)
        container.player.connect()

        setContent {
            val settings = container.settings
            val themeMode by settings.theme.flow.collectAsState()
            val dynamic by settings.dynamicColor.flow.collectAsState()
            val accentInt by settings.accentColor.flow.collectAsState()
            val pureBlack by settings.pureBlack.flow.collectAsState()
            val cornerStyle by settings.cornerStyle.flow.collectAsState()
            val fontScale by settings.fontScale.flow.collectAsState()
            val reduceMotion by settings.reduceMotion.flow.collectAsState()
            val frameRate by settings.frameRate.flow.collectAsState()
            // Love: elle seçildiyse ya da "Sevgilim" ile birlikte dinlerken (ayar açıksa)
            val loveAuto by settings.loveAuto.flow.collectAsState()
            val loveSession by container.listen.loveActive.collectAsState()
            val love = themeMode == "love" || (loveAuto && loveSession)
            // Yalnızca kapak değişince: oynatıcının her durum değişikliği bütün uygulamayı yeniden kurmasın
            val coverUrl by remember { container.player.state.map { it.current?.thumbnail }.distinctUntilChanged() }
                .collectAsState(container.player.state.value.current?.thumbnail)
            val fixedAccent = Color(accentInt)
            val coverAccent = rememberCoverAccent(coverUrl, fallback = fixedAccent)
            val dark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            // Kapaktan gelen renk yazılarda da kullanılıyor: koyu mavi siyahta, sarı beyazda kaybolmasın
            val shownAccent = when {
                !dynamic || coverAccent == fixedAccent -> fixedAccent
                dark -> remember(coverAccent) { coverAccent.readableOn(Color(0xFF1B1B1B), 4.5f) }
                else -> remember(coverAccent) { coverAccent.readableOn(Color(0xFFF4F2EE), 3.2f) }
            }

            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            LaunchedEffect(frameRate) { applyRefreshRate(frameRate != "low") }

            AdtTheme(
                themeMode = themeMode,
                accent = shownAccent,
                pureBlack = pureBlack,
                corner = when (cornerStyle) {
                    "soft" -> 12.dp
                    "round" -> 22.dp
                    else -> 0.dp
                },
                fontScale = fontScale,
                reduceMotion = reduceMotion,
                love = love,
            ) {
                AdtRoot(
                    pendingLink = pendingLink,
                    onLinkHandled = { pendingLink = null },
                    openPlayer = pendingOpenPlayer,
                    onOpenPlayerHandled = { pendingOpenPlayer = false },
                    shortcut = pendingShortcut,
                    onShortcutHandled = { pendingShortcut = null },
                )
            }
        }
    }

    private var wantHighRefresh = true

    /**
     * Ekranın desteklediği en yüksek yenileme hızını (90/120/144 Hz) ister.
     * Bazı telefonlar (Xiaomi, Samsung, OnePlus) uygulamalara varsayılan olarak 60 Hz verir;
     * pencere için tercih edilen ekran modunu açıkça seçmek bunu aşar.
     */
    private fun applyRefreshRate(high: Boolean) {
        wantHighRefresh = high
        runCatching {
            @Suppress("DEPRECATION")
            val d = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
            d ?: return
            val current = d.mode
            val modes = d.supportedModes.toList()
            val best = if (high) {
                val sameRes = modes.filter {
                    it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
                }.maxByOrNull { it.refreshRate }
                val fastest = modes.maxWithOrNull(
                    compareBy<android.view.Display.Mode> { it.refreshRate }
                        .thenBy { it.physicalWidth * it.physicalHeight }
                )
                // Aynı çözünürlükte en yüksek hız yoksa (ör. 144 Hz yalnızca FHD'de) en hızlı modu seç.
                if (fastest != null && sameRes != null && fastest.refreshRate > sameRes.refreshRate + 1f) fastest else sameRes
            } else {
                // Düşük: aynı çözünürlükte 60 Hz'e en yakın mod
                modes.filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                    .minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
            }
            val attrs = window.attributes
            attrs.preferredDisplayModeId = best?.modeId ?: 0
            attrs.preferredRefreshRate = best?.refreshRate ?: 0f
            window.attributes = attrs

            // Android 15+: görünüm ağacının yüksek kare hızı istediğini bildir.
            if (Build.VERSION.SDK_INT >= 35) {
                val category = if (high) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH else View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
                window.decorView.setRequestedFrameRate(category)
                findViewById<ViewGroup>(android.R.id.content)?.let { root ->
                    root.setRequestedFrameRate(category)
                    for (i in 0 until root.childCount) root.getChildAt(i).setRequestedFrameRate(category)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        visibleOwner = java.lang.ref.WeakReference(this)
        container.player.uiVisible.value = true
        container.usage.opened()
    }

    override fun onResume() {
        super.onResume()
        container.social.foreground = true
        // "Bildirimler her zaman anında" açıksa servis çalışsın (ön plandayken başlatılabilir)
        com.alideniz.adtmusic.data.cloud.InstantService.sync(this)
        if (container.account.signedIn) container.appScope.launch { runCatching { container.social.touchPresence() } }
        applyRefreshRate(wantHighRefresh)
    }

    override fun onStop() {
        super.onStop()
        val app = container
        // Yeni pencere açılmışken eskisi geç kapanırsa ilerleme durmasın
        if (visibleOwner?.get().let { it == null || it === this }) app.player.uiVisible.value = false
        app.social.foreground = false
        if (!isChangingConfigurations && app.account.signedIn) app.appScope.launch { runCatching { app.social.touchPresence(active = false) } }
        runCatching { app.dataUsage.flush() }
        if (!isChangingConfigurations) app.usage.left()
        if (!isChangingConfigurations && app.account.signedIn) {
            app.appScope.launch { app.account.autoSync() }
        }
        if (!isChangingConfigurations) {
            val s = app.settings
            runCatching { com.alideniz.adtmusic.util.AppIcon.apply(applicationContext, s.accentColor.value, s.iconFollowsAccent.value) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyRefreshRate(wantHighRefresh)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        // Son uygulamalardan dönüldü: Android ilk açılışın isteğini yineler, aynı bağlantı bir daha çalınmasın
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) pendingOpenPlayer = true
        intent.getStringExtra("shortcut")?.let { pendingShortcut = it }
        val link = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            // "Ok Google, ADT Music'te … çal"
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> { playSpoken(intent.getStringExtra(SearchManager.QUERY).orEmpty()); null }
            else -> null
        }
        if (!link.isNullOrBlank()) pendingLink = link
    }

    private fun playSpoken(spoken: String) {
        val app = container
        pendingOpenPlayer = true
        app.appScope.launch {
            val found = com.alideniz.adtmusic.playback.VoiceRequest(app).find(spoken)
            if (found == null) app.toast(if (spoken.isBlank()) "Çalacak bir şey bulunamadı" else "\"$spoken\" bulunamadı")
            else app.player.play(found.songs, found.index, positionMs = found.positionMs)
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
        private var visibleOwner: java.lang.ref.WeakReference<MainActivity>? = null
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.HOME, "Ana sayfa", AdtIcons.Home),
    Tab(Routes.SEARCH, "Ara", AdtIcons.Search),
    Tab(Routes.LIBRARY, "Kütüphane", AdtIcons.Library),
)

@Composable
private fun AdtRoot(
    pendingLink: String?,
    onLinkHandled: () -> Unit,
    openPlayer: Boolean,
    onOpenPlayerHandled: () -> Unit,
    shortcut: String?,
    onShortcutHandled: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val reduce = AdtTheme.reduceMotion
    val nav = rememberNavController()
    fun newUi(expanded: Boolean = false, lyrics: Boolean = false) = AppUi(
        navigateImpl = { route -> navigateTo(nav, route) },
        backImpl = { nav.popBackStack() },
        startExpanded = expanded, startLyrics = lyrics,
    )
    // Telefon döndürülünce ya da tema değişince açık oynatıcı kapanmasın
    val ui = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver(
            save = { listOf(it.playerExpanded, it.lyricsMode) },
            restore = { (expanded, lyrics) -> newUi(expanded && app.player.state.value.current != null, lyrics) },
        ),
    ) { newUi() }
    val playerFlow = app.player.state
    val songId by remember { playerFlow.map { it.current?.id }.distinctUntilChanged() }.collectAsState(playerFlow.value.current?.id)
    val isPlaying by remember { playerFlow.map { it.isPlaying }.distinctUntilChanged() }.collectAsState(playerFlow.value.isPlaying)
    val hasSong = songId != null
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    // Hangi sekmeden gelindiyse o işaretli kalır: aramadan açılan albümde Ara, ana sayfadan açılan listede Ana sayfa
    var lastTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Routes.HOME) }
    val activeTab = currentRoute?.takeIf { r -> TABS.any { it.route == r } } ?: lastTab
    androidx.compose.runtime.SideEffect { lastTab = activeTab }
    val keepOnLyrics by app.settings.keepScreenOnLyrics.flow.collectAsState()
    val haptics by app.settings.haptics.flow.collectAsState()

    // Bildirim izni (Android 13+): çalma kontrolleri bildirimde görünsün.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Açılış işleri yalnızca bir kez (döndürmede tekrar etmesin)
    var startupDone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (startupDone) return@LaunchedEffect
        // Uygulama zorla durdurulduysa Android alarmı da siler: ilk açılışta geri kurulur
        runCatching { app.wake.afterBoot() }
        // Karşılama ekranı açılacaksa bildirim izni onun üstüne çıkmasın; seçim yapılınca sorulur
        val welcomeComing = app.account.available && !app.account.onboarded && !app.account.signedIn
        if (!welcomeComing && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val start = app.settings.startTab.value
        if (start != Routes.HOME && TABS.any { it.route == start }) navigateTo(nav, start)
    }

    // Ana ekran kısayolları
    LaunchedEffect(shortcut) {
        val sc = shortcut ?: return@LaunchedEffect
        onShortcutHandled() // anahtar null olur, bu efekt iptal edilir: askıya alan iş appScope'ta
        when (sc) {
            "search" -> { ui.focusSearch = true; ui.navigate(Routes.SEARCH) }
            "shuffle_liked" -> app.appScope.launch {
                val liked = app.dao.likedSongsOnce().map { it.toSong() }
                if (liked.isNotEmpty()) { app.player.play(liked, shuffle = true); ui.openPlayer() }
                else app.toast("Henüz beğendiğin şarkı yok")
            }
            "daily" -> ui.navigate(Routes.mix("daily"))
            "weekly" -> ui.navigate(Routes.STATS)
            "wake" -> ui.show(com.alideniz.adtmusic.ui.SheetSpec.Wake())
            "desk" -> DeskClockActivity.open(context)
            "guess" -> ui.navigate(Routes.GUESS)
            "friends" -> ui.navigate(Routes.FRIENDS)
            "profile" -> ui.navigate(Routes.PROFILE)
            else -> when {
                sc.startsWith("playlist:") -> app.appScope.launch {
                    val id = sc.removePrefix("playlist:").toLongOrNull()
                    if (id != null && app.dao.playlistsOnce().any { it.id == id }) ui.navigate(Routes.playlist(id)) else app.toast("Bu liste artık yok")
                }
                sc.startsWith("friend:") -> ui.navigate(Routes.friend(sc.removePrefix("friend:")))
                sc.startsWith("chat:") -> ui.navigate(Routes.chat(sc.removePrefix("chat:")))
                // "settings" ya da "settings:bildirimler": Ayarlar'ı (istenirse bir kategorisiyle) açar
                sc == "settings" || sc.startsWith("settings:") -> {
                    com.alideniz.adtmusic.ui.screens.SettingsSection.next = sc.substringAfter(":", "").ifBlank { null }
                    ui.navigate(Routes.SETTINGS)
                }
            }
        }
    }

    // Zaman kapsülleri ve güncelleme denetimi (açılışta)
    LaunchedEffect(Unit) {
        if (startupDone) return@LaunchedEffect
        kotlinx.coroutines.delay(1500)
        startupDone = true
        // Arka plan işleri kapsül olsa da olmasa da başlasın
        com.alideniz.adtmusic.data.cloud.FriendInbox.startLoop(context)
        app.social.watchCurrentSong()
        app.appScope.launch { app.downloads.resumePending() }
        app.social.startPresence()
        if (app.account.signedIn) app.appScope.launch {
            runCatching { app.social.ensureProfile() }
            runCatching { app.cards.sync() }
            app.account.autoSync()
            runCatching { app.blends.refreshMyTaste(force = false) }
        }
        val due = runCatching { app.dao.dueCapsules(System.currentTimeMillis()) }.getOrDefault(emptyList())
        if (due.isNotEmpty()) {
            val first = due.first()
            app.dao.markRevealed(first.moment.id)
            ui.show(com.alideniz.adtmusic.ui.SheetSpec.Capsule(first.copy(moment = first.moment.copy(revealed = true))))
            return@LaunchedEffect // kapsülün üstüne güncelleme paneli açılmasın
        }
        app.checkBadges()
        if (app.settings.autoUpdateCheck.value) {
            val info = runCatching { app.updater.check() }.getOrNull()
            if (info != null) ui.show(com.alideniz.adtmusic.ui.SheetSpec.Update)
        }
    }

    // İsimsiz kullanım sayıları: hangi sayfa ve panel açıldı
    LaunchedEffect(currentRoute) { usageOf(currentRoute)?.let(app.usage::feature) }
    LaunchedEffect(ui.playerExpanded && ui.lyricsMode) { if (ui.playerExpanded && ui.lyricsMode) app.usage.feature(UsageFeature.LYRICS) }

    // Sözler açıkken ekran kapanmasın
    val keepScreenOn = keepOnLyrics && ui.playerExpanded && ui.lyricsMode && isPlaying
    DisposableEffect(keepScreenOn) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { }
    }

    // Dışarıdan gelen YouTube bağlantıları
    LaunchedEffect(pendingLink) {
        val link = pendingLink ?: return@LaunchedEffect
        onLinkHandled()
        // Mixtape daveti: https://alideniz.me/mixtape/?k=KOD ya da adtmusic://blend/KOD
        if (link.contains("alideniz.me/mixtape") || link.contains("adtmusic://blend")) {
            val code = com.alideniz.adtmusic.data.cloud.Blends.codeOf(link)
            if (code == null) { app.toast("Davet linki bozuk"); return@LaunchedEffect }
            app.blends.pendingInvite.value = code
            app.account.onboarded = true
            ui.navigate(Routes.BLENDS)
            return@LaunchedEffect
        }
        com.alideniz.adtmusic.core.SharedList.parse(link)?.let { shared ->
            app.appScope.launch { com.alideniz.adtmusic.ui.screens.openSharedList(app, ui, shared) }
            return@LaunchedEffect
        }
        // Spotify listesi paylaşıldı: aktarma kendiliğinden başlar
        if ("spotify.com/" in link || "spotify.link/" in link) {
            app.importer.start(link)
            ui.navigate(Routes.IMPORT)
            return@LaunchedEffect
        }
        val list = YouTubeRepository.playlistIdOf(link)
        val video = YouTubeRepository.videoIdOf(link)
        when {
            video != null -> app.appScope.launch {
                runCatching { app.youtube.song(video) }
                    .onSuccess { app.player.playRadio(it); ui.openPlayer() }
                    .onFailure { if (it !is kotlinx.coroutines.CancellationException) app.toast("Bağlantı açılamadı") }
            }
            list != null -> ui.navigate(
                Routes.collection("https://www.youtube.com/playlist?list=$list", CollectionKind.PLAYLIST)
            )
            else -> app.toast("Bu bağlantı tanınmadı")
        }
    }
    LaunchedEffect(openPlayer, hasSong) {
        if (openPlayer && hasSong) {
            ui.openPlayer()
            onOpenPlayerHandled()
        }
    }

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Wrapped bir hikâye: ekranın tamamını kaplar (alt çubuk Paylaş düğmelerinin üstüne binmesin)
    val immersive = currentRoute == Routes.WRAPPED || currentRoute == Routes.GUESS || currentRoute == Routes.DUEL
    // Yan tutulan telefonda yükseklik az, tablette genişlik bol: mini oynatıcı sekmelerin yanına, aynı satıra geçer
    val oneRow = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp && (it.screenHeightDp < 500 || it.screenWidthDp >= 900) }
    val roomy = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 500
    val miniSpace = if (oneRow) 0.dp else MINI_PLAYER_SPACE
    val bottomInset = if (immersive) navBarInset else navBarInset + 61.dp + if (hasSong) miniSpace else 0.dp

    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val pageAnim by app.settings.pageTransition.flow.collectAsState()
    val openAnim by app.settings.playerOpenAnimation.flow.collectAsState()
    val pressAnim by app.settings.pressAnimation.flow.collectAsState()
    val animSpeed by app.settings.animationSpeed.flow.collectAsState()
    val navLabels by app.settings.navLabels.flow.collectAsState()
    /** Süreyi animasyon hızı ayarına göre ölçekler. */
    fun d(ms: Int): Int = (ms / animSpeed.coerceIn(0.25f, 3f)).toInt()
    val pageKind = if (reduce) "fade" else pageAnim

    CompositionLocalProvider(
        LocalAppUi provides ui,
        LocalBottomInset provides bottomInset,
        com.alideniz.adtmusic.ui.components.LocalHapticsEnabled provides haptics,
        com.alideniz.adtmusic.ui.components.LocalPressStyle provides (if (reduce) "none" else pressAnim),
    ) {
        val miniTop = with(androidx.compose.ui.platform.LocalDensity.current) { (navBarInset + 61.dp + miniSpace).toPx() }
        Box(
            Modifier.fillMaxSize().background(c.paper).onGloballyPositioned {
                ui.player.root = it
                ui.player.travel = (it.size.height - miniTop).coerceAtLeast(1f)
            }
        ) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                // Eski sayfa önce söner, yenisi hemen ardından belirir: iki sayfa üst üste bulanık görünmez
                enterTransition = {
                    when (if (tabSwitch()) "tab" else pageKind) {
                        "tab" -> fadeIn(tween(d(210), delayMillis = d(60))) + androidx.compose.animation.scaleIn(tween(d(270), delayMillis = d(60), easing = emphasized), initialScale = 0.985f)
                        "none" -> androidx.compose.animation.EnterTransition.None
                        "fade" -> fadeIn(tween(d(220)))
                        "zoom" -> androidx.compose.animation.scaleIn(tween(d(340), easing = emphasized), initialScale = 0.92f) + fadeIn(tween(d(230), delayMillis = d(70)))
                        "rise" -> slideInVertically(tween(d(380), easing = emphasized)) { it / 8 } + fadeIn(tween(d(230), delayMillis = d(70)))
                        else -> slideInHorizontally(tween(d(380), easing = emphasized)) { it / 5 } + fadeIn(tween(d(230), delayMillis = d(70)))
                    }
                },
                exitTransition = {
                    when (if (tabSwitch()) "tab" else pageKind) {
                        "tab" -> fadeOut(tween(d(90)))
                        "none" -> androidx.compose.animation.ExitTransition.None
                        "fade" -> fadeOut(tween(d(160)))
                        "zoom" -> androidx.compose.animation.scaleOut(tween(d(340), easing = emphasized), targetScale = 1.06f) + fadeOut(tween(d(110)))
                        "rise" -> fadeOut(tween(d(110)))
                        else -> slideOutHorizontally(tween(d(380), easing = emphasized)) { -it / 12 } + fadeOut(tween(d(110)))
                    }
                },
                popEnterTransition = {
                    when (if (tabSwitch()) "tab" else pageKind) {
                        "tab" -> fadeIn(tween(d(210), delayMillis = d(60)))
                        "none" -> androidx.compose.animation.EnterTransition.None
                        "fade" -> fadeIn(tween(d(220)))
                        "zoom" -> androidx.compose.animation.scaleIn(tween(d(340), easing = emphasized), initialScale = 1.06f) + fadeIn(tween(d(230), delayMillis = d(70)))
                        "rise" -> fadeIn(tween(d(230), delayMillis = d(70)))
                        else -> slideInHorizontally(tween(d(380), easing = emphasized)) { -it / 12 } + fadeIn(tween(d(230), delayMillis = d(70)))
                    }
                },
                popExitTransition = {
                    when (if (tabSwitch()) "tab" else pageKind) {
                        "tab" -> fadeOut(tween(d(90)))
                        "none" -> androidx.compose.animation.ExitTransition.None
                        "fade" -> fadeOut(tween(d(160)))
                        "zoom" -> androidx.compose.animation.scaleOut(tween(d(300), easing = emphasized), targetScale = 0.92f) + fadeOut(tween(d(110)))
                        "rise" -> slideOutVertically(tween(d(320), easing = emphasized)) { it / 8 } + fadeOut(tween(d(110)))
                        else -> slideOutHorizontally(tween(d(320), easing = emphasized)) { it / 5 } + fadeOut(tween(d(110)))
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(Routes.HOME) { HomeScreen() }
                composable(Routes.SEARCH) { SearchScreen() }
                composable(Routes.LIBRARY) { LibraryScreen() }
                composable(Routes.LIKED) { LikedScreen() }
                composable(Routes.DOWNLOADS) { DownloadsScreen() }
                composable(Routes.HISTORY) { HistoryScreen() }
                composable(Routes.STATS) { StatsScreen() }
                composable(Routes.USAGE) { com.alideniz.adtmusic.ui.screens.UsageScreen() }
                composable(Routes.SETTINGS) { SettingsScreen() }
                composable(Routes.EQUALIZER) { EqualizerScreen() }
                composable(Routes.WRAPPED) { WrappedScreen() }
                composable(Routes.GUESS) { com.alideniz.adtmusic.ui.screens.GuessScreen() }
                composable(Routes.FOLLOWING) { FollowingScreen() }
                composable(Routes.MOMENTS) { com.alideniz.adtmusic.ui.screens.MomentsScreen() }
                composable(Routes.BADGES) { com.alideniz.adtmusic.ui.screens.BadgesScreen() }
                composable(Routes.IMPORT) { com.alideniz.adtmusic.ui.screens.ImportScreen() }
                composable(
                    Routes.ACCOUNT,
                    arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "login" }),
                ) { e -> com.alideniz.adtmusic.ui.screens.AccountScreen(e.arguments?.getString("mode") ?: "login") }
                composable(Routes.FRIENDS) { com.alideniz.adtmusic.ui.screens.FriendsScreen() }
                composable(Routes.PROFILE) { com.alideniz.adtmusic.ui.screens.ProfileScreen() }
                composable(Routes.PROFILE_EDIT) { com.alideniz.adtmusic.ui.screens.ProfileEditScreen() }
                composable(Routes.WEEK) { com.alideniz.adtmusic.ui.screens.WeekPickScreen() }
                composable(
                    Routes.DUEL,
                    arguments = listOf(navArgument("uid") { type = NavType.StringType }, navArgument("game") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { e -> com.alideniz.adtmusic.ui.screens.GuessScreen(e.arguments?.getString("uid"), e.arguments?.getString("game")) }
                composable(Routes.FAVORITES) { com.alideniz.adtmusic.ui.screens.FavoritesScreen() }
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
                    val kind = runCatching {
                        CollectionKind.valueOf(entry.arguments?.getString("kind").orEmpty())
                    }.getOrDefault(CollectionKind.PLAYLIST)
                    CollectionScreen(url, kind)
                }
                composable(
                    Routes.ARTIST,
                    arguments = listOf(
                        navArgument("name") { type = NavType.StringType; defaultValue = "" },
                        navArgument("thumb") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    ArtistScreen(
                        entry.arguments?.getString("name").orEmpty(),
                        entry.arguments?.getString("thumb")?.ifBlank { null },
                    )
                }
                composable(
                    Routes.PLAYLIST,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    LocalPlaylistScreen(entry.arguments?.getLong("id") ?: -1L)
                }
                composable(
                    Routes.MOOD,
                    arguments = listOf(
                        navArgument("label") { type = NavType.StringType; defaultValue = "" },
                        navArgument("query") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    MoodScreen(
                        entry.arguments?.getString("label").orEmpty(),
                        entry.arguments?.getString("query").orEmpty(),
                    )
                }
            }

            // ---- alt bölüm: mini oynatıcı + sekmeler
            val barsAway = androidx.compose.animation.core.animateFloatAsState(if (immersive) 1f else 0f, tween(d(260), easing = emphasized), label = "bars")
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    // Oynatıcı yükselirken alt bölüm aşağı iner; tam ekran sayfada bütünüyle çekilir
                    .graphicsLayer { translationY = maxOf(ui.player.fraction.value.coerceIn(0f, 1f) * 0.6f, barsAway.value) * size.height }
            ) {
                val onTab: (String) -> Unit = { route ->
                    // Zaten bu sekmenin kökündeysek listeyi başa al
                    if (currentRoute == route) ui.scrollTop++ else navigateTo(nav, route)
                }
                val mini: @Composable (Modifier) -> Unit = { m ->
                    AnimatedVisibility(
                        visible = hasSong,
                        modifier = m,
                        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
                    ) {
                        MiniPlayer(inBar = oneRow)
                    }
                }
                if (oneRow) BottomTabs(activeTab, labels = navLabels && roomy, onSelect = onTab, beside = { mini(Modifier.weight(3f)) })
                else {
                    mini(Modifier)
                    BottomTabs(activeTab, navLabels, onSelect = onTab)
                }
            }

            // ---- tam ekran oynatıcı (mini oynatıcıdan yukarı çekilir)
            val coverUrl by remember { playerFlow.map { it.current?.thumbnail }.distinctUntilChanged() }.collectAsState(playerFlow.value.current?.thumbnail)
            PlayerSheet(ui, hasSong, coverUrl, kind = if (reduce) "fade" else openAnim, speed = animSpeed, reduce = reduce) {
                // Arkadaş yorumları: ilerleme çubuğunda noktalar + o saniyede baloncuk
                val nowComments by app.social.nowComments.collectAsState()
                val durationMs by remember { app.player.progress.map { it.duration }.distinctUntilChanged() }
                    .collectAsState(app.player.progress.value.duration)
                val markers = remember(nowComments, durationMs, songId) {
                    val (id, list) = nowComments ?: return@remember emptyList<Float>()
                    if (id != songId || durationMs <= 0) emptyList()
                    else list.filter { it.positionMs >= 0 }.map { it.positionMs.toFloat() / durationMs }
                }
                CompositionLocalProvider(com.alideniz.adtmusic.ui.components.LocalSeekMarkers provides markers) {
                    PlayerScreen()
                    com.alideniz.adtmusic.ui.screens.FriendCommentBubble(
                        Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp)
                    )
                }
            }

            // Birlikte dinleme şeridi (mini oynatıcının hemen üstünde)
            if (!ui.playerExpanded) {
                com.alideniz.adtmusic.ui.screens.ListenBanner(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 6.dp)
                )
            }

            // Birlikte dinlerken gönderilen/gelen kalpler (dokunmaları engellemez)
            com.alideniz.adtmusic.ui.screens.LoveHeartsOverlay()
            // Love temasında arada süzülen kalpler ve beğenince kalp patlaması (dokunmaları engellemez)
            com.alideniz.adtmusic.ui.screens.LoveAmbientHearts()

            // Geri tuşu önce açık paneli, sonra oynatıcıyı (PlayerSheet) kapatır: sonra eklenen işleyici önceliklidir.
            SheetHost(ui)
            // Bildirimler en üstte: tam ekran oynatıcı ya da panel açıkken de görünür (o zaman yukarıda)
            val covered = ui.playerExpanded || ui.sheet != null
            MessageHost(
                fromTop = covered,
                modifier = if (covered) Modifier.align(Alignment.TopCenter).statusBarsPadding()
                else Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset),
            )

            // İlk açılış: hesap aç / giriş yap / misafir devam et (bir kez)
            var showWelcome by remember {
                mutableStateOf(app.account.available && !app.account.onboarded && !app.account.signedIn && pendingLink == null)
            }
            if (showWelcome) {
                fun choose(mode: String?) {
                    app.account.onboarded = true
                    showWelcome = false
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    if (mode != null) ui.navigate(Routes.account(mode))
                }
                BackHandler { choose(null) }
                com.alideniz.adtmusic.ui.screens.WelcomeOverlay(onChoice = { choose(it) })
            }
            // Kullanım sayıları hakkında bir kerelik bilgi: engellemez, yalnızca sekmelerde ve üstü boşken görünür
            com.alideniz.adtmusic.ui.screens.UsageNotice(
                visible = startupDone && !showWelcome && !ui.playerExpanded && ui.sheet == null && TABS.any { it.route == currentRoute },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 6.dp),
            )
            val showFps by app.settings.showFps.flow.collectAsState()
            if (showFps) FpsOverlay(Modifier.align(Alignment.TopEnd))
        }
    }
}

private fun usageOf(route: String?): UsageFeature? = when (route) {
    Routes.SEARCH -> UsageFeature.SEARCH
    Routes.WRAPPED -> UsageFeature.WRAPPED
    Routes.GUESS -> UsageFeature.GAME
    Routes.STATS -> UsageFeature.STATS
    Routes.MOMENTS -> UsageFeature.MOMENTS
    Routes.IMPORT -> UsageFeature.IMPORT
    Routes.BLENDS, Routes.BLEND -> UsageFeature.MIXTAPE
    Routes.FRIENDS, Routes.FRIEND, Routes.CHAT -> UsageFeature.FRIENDS
    else -> null
}

/**
 * Alt sekmeler her ekrandan çalışır: sekmeye dokununca o sekmenin
 * köküne dönülür (ayarlar, albüm, sanatçı vb. sayfalar kapanır).
 */
private fun navigateTo(nav: NavHostController, route: String) {
    if (TABS.any { it.route == route }) {
        val startId = nav.graph.findStartDestination().id
        nav.navigate(route) {
            popUpTo(startId) { inclusive = false }
            launchSingleTop = true
        }
    } else {
        nav.navigate(route) { launchSingleTop = true }
    }
}

/** İki alt sekme arasında mı geçiliyor? O zaman sayfa yana kaymaz, yumuşakça değişir. */
private fun androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.tabSwitch(): Boolean =
    TABS.any { it.route == initialState.destination.route } && TABS.any { it.route == targetState.destination.route }

@Composable
private fun BottomTabs(
    activeTab: String,
    labels: Boolean,
    onSelect: (String) -> Unit,
    beside: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val c = AdtTheme.colors
    Column(Modifier.fillMaxWidth().background(c.paper)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().height(60.dp)) {
            TABS.forEach { tab ->
                val selected = activeTab == tab.route
                val barWidth by animateDpAsState(if (selected) 28.dp else 0.dp, spring(dampingRatio = 0.6f), label = "tabBar")
                val tint by animateColorAsState(if (selected) c.ink else c.faint, tween(200), label = "tabTint")
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .press(label = tab.label) { onSelect(tab.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.width(barWidth).height(3.dp).clip(AdtTheme.smallShape).background(c.accent))
                    Spacer(Modifier.height(if (labels) 9.dp else 15.dp))
                    AdtIcon(tab.icon, tab.label, tint = tint, size = if (labels) 22.dp else 26.dp)
                    if (labels) {
                        Spacer(Modifier.height(4.dp))
                        Txt(tab.label.uppercase(java.util.Locale("tr")), AdtTheme.type.label.copy(fontSize = AdtTheme.type.label.fontSize * 0.85f), color = tint)
                    }
                }
            }
            beside()
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** Kısa bildirimler (ör. "Sıraya eklendi"). */
@Composable
private fun MessageHost(fromTop: Boolean, modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    var message by remember { mutableStateOf<UiMessage?>(null) }
    LaunchedEffect(Unit) {
        app.messages.collect { m -> message = m }
    }
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        // Uzun metin ve "Geri al" için okumaya / dokunmaya vakit kalsın
        delay(if (m.action != null) 5_000L else 2_200L + m.text.length * 25L)
        message = null
    }
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = 500f)) { if (fromTop) -it else it } + fadeIn(),
        exit = slideOutVertically(tween(200)) { if (fromTop) -it / 2 else it / 2 } + fadeOut(tween(200)),
    ) {
        var last by remember { mutableStateOf<UiMessage?>(null) }
        message?.let { last = it }
        val shown = last ?: return@AnimatedVisibility
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(AdtTheme.shape)
                .background(c.ink)
                .press(label = "Kapat") { message = null }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(shown.text, AdtTheme.type.bodyStrong, color = c.paper, maxLines = 4, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
            if (shown.action != null) {
                Txt(
                    shown.action.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.accent,
                    modifier = Modifier
                        .press(label = shown.action) { message = null; shown.onAction?.invoke() }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                )
            } else Spacer(Modifier.width(16.dp))
        }
    }
}

/** Ekranın o anki yenileme hızı ve uygulamanın çizdiği kare sayısı (Ayarlar → Animasyon ve akıcılık). */
@Composable
private fun FpsOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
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
                    @Suppress("DEPRECATION")
                    val d = if (Build.VERSION.SDK_INT >= 30) (context as? Activity)?.display
                    else (context as? Activity)?.windowManager?.defaultDisplay
                    hz = d?.refreshRate ?: 0f
                }
            }
        }
    }
    Box(
        modifier
            .statusBarsPadding()
            .padding(8.dp)
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.7f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Txt("${hz.toInt()} Hz · $fps FPS", AdtTheme.type.label, color = androidx.compose.ui.graphics.Color(0xFF7CFF8A))
    }
}
