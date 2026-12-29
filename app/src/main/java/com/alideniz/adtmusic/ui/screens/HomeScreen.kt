package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.HomeFeed
import com.alideniz.adtmusic.data.without
import com.alideniz.adtmusic.data.Mood
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.CollectionCard
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.PullRefresh
import com.alideniz.adtmusic.ui.components.DETAIL_BAR
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.SkeletonShelf
import com.alideniz.adtmusic.data.Song
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SongCard
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.alideniz.adtmusic.data.HomeCache
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.greeting
import kotlinx.coroutines.launch

val MOODS = listOf(
    Mood("Türkçe Pop", "türkçe pop hit şarkılar"),
    Mood("Rap", "türkçe rap"),
    Mood("Rock", "türkçe rock"),
    Mood("Anadolu Rock", "anadolu rock"),
    Mood("Arabesk", "arabesk"),
    Mood("Lo-fi", "lofi hip hop"),
    Mood("Odak", "focus study music"),
    Mood("Spor", "workout motivation music"),
    Mood("Chill", "chill vibes"),
    Mood("Romantik", "aşk şarkıları"),
    Mood("Parti", "party hits"),
    Mood("Elektronik", "electronic dance music"),
    Mood("Akustik", "akustik cover"),
    Mood("Klasik", "classical music"),
)

class HomeViewModel(private val app: AppContainer) : ViewModel() {
    var feed by mutableStateOf<HomeFeed?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Son 7 günün özeti; yeni bir dinleme olunca arka planda yeniden hesaplanır. */
    var weekly by mutableStateOf<com.alideniz.adtmusic.data.Weekly?>(null)
        private set
    private var weeklyFor = -1 to -1

    fun refreshWeekly(plays: Int) {
        // Gün dönünce "bugün" satırı da sıfırlansın
        val key = plays to java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        if (key == weeklyFor) return
        weeklyFor = key
        viewModelScope.launch {
            // Hesap arka planda, atama ana iş parçacığında: liste ölçülürken durum değişirse uygulama çöker
            weekly = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching { com.alideniz.adtmusic.data.Insights.weekly(app.dao.historySince(System.currentTimeMillis() - 15L * 86_400_000L)) }.getOrNull()
            }
        }
    }

    init {
        viewModelScope.launch {
            // Son görülen ana sayfa hemen açılsın; yenisi arka planda gelsin
            val saved = app.homeCache.read()
            if (saved != null && feed == null) feed = saved.feed
            val at = saved?.at ?: 0L
            feedAt = at
            if (System.currentTimeMillis() - at !in 0..FRESH_MS) load(byUser = false)
        }
        // Açılışta internet yoktu: bağlanınca kendiliğinden dolsun
        viewModelScope.launch {
            app.network.online.collect { online -> if (online && error != null) load(byUser = false) }
        }
    }

    /** Gösterilen sayfanın indirildiği an; null: kayıtlı sayfa henüz okunmadı. */
    private var feedAt: Long? = null

    /** Müzik çaldıkça uygulama günlerce kapanmaz: ekrana dönülünce sayfa eskimişse kendiliğinden yenilensin. */
    fun refreshIfOld() {
        val at = feedAt ?: return
        if (System.currentTimeMillis() - at in 0..STALE_MS || !app.network.online.value || app.guard.state.value.limited) return
        load(byUser = false)
    }

    fun load(byUser: Boolean = true) {
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            val result = runCatching {
                val seed = app.dao.lastPlayed()?.toSong()
                val followed = app.dao.followedArtistsOnce().map { it.name }
                app.youtube.home(seed, followed)
            }
            val fresh = result.getOrNull()
            if (fresh != null && !HomeCache.isEmpty(fresh)) {
                // Bir raf bu kez gelmediyse eskisi kalsın, sayfa birden boşalmasın
                val old = feed
                feed = if (old == null) fresh else fresh.copy(
                    quickPicks = fresh.quickPicks.ifEmpty { old.quickPicks },
                    quickPicksSeed = if (fresh.quickPicks.isEmpty()) old.quickPicksSeed else fresh.quickPicksSeed,
                    trending = fresh.trending.ifEmpty { old.trending },
                    featured = fresh.featured.ifEmpty { old.featured },
                    newReleases = fresh.newReleases.ifEmpty { old.newReleases },
                )
                feedAt = System.currentTimeMillis()
                feed?.let { app.homeCache.write(it) }
                // YouTube oynatıcı çözücüsünü ısıt: ilk şarkı anında açılsın.
                (fresh.quickPicks.firstOrNull() ?: fresh.trending.firstOrNull())?.let { s -> app.media.warmUrl(s.id) }
            } else {
                error = result.exceptionOrNull()?.let { com.alideniz.adtmusic.util.friendlyError(it) } ?: "YouTube Music'e ulaşılamadı."
                if (byUser && feed != null) app.toast(if (app.network.online.value) "Yenilenemedi, biraz sonra tekrar dene" else "İnternet yok; son görülen sayfa gösteriliyor")
            }
            loading = false
        }
    }

    private companion object {
        /** Bu kadar taze sayfa açılışta yeniden indirilmez (YouTube'a daha az istek). */
        const val FRESH_MS = 20 * 60_000L
        /** Uygulama açık dururken sayfa bu kadar eskiyince ekrana dönüşte yenilenir. */
        const val STALE_MS = 2 * 3600_000L
    }
}

@Composable
fun HomeScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val activity = LocalContext.current as ComponentActivity
    // Etkinlik düzeyinde: sekme değişince ana sayfa yeniden yüklenmez.
    val vm: HomeViewModel = viewModel(viewModelStoreOwner = activity) { HomeViewModel(app) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) { vm.refreshIfOld() }
    val showRecent by app.settings.homeShowRecent.flow.collectAsState()
    val showFollowed by app.settings.homeShowFollowed.flow.collectAsState()
    val showTrending by app.settings.homeShowTrending.flow.collectAsState()
    val showAlbums by app.settings.homeShowAlbums.flow.collectAsState()
    val totalPlays by app.library.totalPlays.collectAsState()
    val incognito by app.settings.pauseHistory.flow.collectAsState()
    val guard by app.guard.state.collectAsState()
    androidx.compose.runtime.LaunchedEffect(totalPlays) { vm.refreshWeekly(totalPlays ?: return@LaunchedEffect) }
    val recent by app.library.recent.collectAsState()
    // Yalnızca satırların ihtiyacı olanlar okunur: oynatıcının her olayı sayfayı baştan kurmasın
    val now by remember { app.player.state.map { it.current?.id to it.isPlaying }.distinctUntilChanged() }
        .collectAsState(app.player.state.value.let { it.current?.id to it.isPlaying })
    val likedIds by app.likedIds.collectAsState()
    val unwanted by app.notWanted.songs.collectAsState()
    val feed = remember(vm.feed, unwanted) { vm.feed?.without(unwanted.mapTo(HashSet()) { it.id }) }
    // Liste içeriği bu sabit değerlerden kurulur. Durumlar listenin içinde okunsaydı, ölçüm sürerken değişen
    // bir değer satır sayısını oynatıp uygulamayı çökertebilirdi (nadir IndexOutOfBounds).
    val recentShelf = if (showRecent) recent.orEmpty() else emptyList()
    val weekly = vm.weekly?.takeIf { it.minutes > 0 }
    // Wrapped yılın sonunda öne çıkar; öbür aylarda Kütüphane'de durur
    val wrapped = (totalPlays ?: 0) >= 5 && wrappedSeason()
    // Yılın son günlerinde, bir kez açılana kadar yukarıda
    val seenWrapped by app.settings.seenWrapped.flow.collectAsState()
    val wrappedFirst = wrapped && wrappedNew(seenWrapped)
    val friendWeeks by app.cards.weeks.collectAsState()
    androidx.compose.runtime.LaunchedEffect(app.account.user.collectAsState().value?.uid) { runCatching { app.cards.refreshWeeks() } }
    val loading = vm.loading
    val failed = vm.error != null
    val followedShelf = showFollowed
    val trendingShelf = showTrending
    val albumShelf = showAlbums
    val listState = rememberLazyListState()
    ScrollTopEffect(listState)

    PullRefresh(refreshing = vm.loading, onRefresh = { vm.load() }) {
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), state = listState) {
        item(key = "ust") {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Wordmark()
                Spacer(Modifier.width(12.dp))
                if (incognito) {
                    Row(
                        Modifier
                            .clip(AdtTheme.smallShape)
                            .background(c.ink)
                            .press(label = "Gizli modu kapat") {
                                app.settings.pauseHistory.set(false)
                                app.toast("Gizli mod kapandı")
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdtIcon(AdtIcons.Incognito, null, tint = c.paper, size = 14.dp)
                        Spacer(Modifier.width(6.dp))
                        Txt("GİZLİ", AdtTheme.type.label, color = c.paper)
                    }
                }
                Spacer(Modifier.weight(1f))
                IconBtn(AdtIcons.Settings, "Ayarlar", { ui.navigate(Routes.SETTINGS) })
                ProfileButton()
            }
            if (guard.limited) {
                Row(
                    Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .clip(AdtTheme.shape)
                        .background(c.accent)
                        .press(label = "Bağlantı ayrıntıları") { SettingsSection.next = "calma"; ui.navigate(Routes.SETTINGS) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Txt("Müzik servisi geçici olarak yavaşladı", AdtTheme.type.bodyStrong, color = c.onAccent)
                        Txt(
                            "Birkaç dakika içinde kendiliğinden düzelir. İndirilenler çalmaya devam eder.",
                            AdtTheme.type.caption, color = c.onAccent.copy(alpha = 0.85f),
                        )
                    }
                }
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp)) {
                Txt("${greeting()}.", AdtTheme.type.display)
                Spacer(Modifier.height(5.dp))
                Txt(todayLine(vm.weekly), AdtTheme.type.body, color = c.muted, modifier = Modifier.press(label = "İstatistikler") { ui.navigate(Routes.STATS) })
            }
            OfflineCard()
            NewsCard()
            QuickGrid(hasHistory = !recent.isNullOrEmpty())
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MOODS, key = { it.label }) { mood ->
                    Chip(mood.label, false, { ui.navigate(Routes.mood(mood.label, mood.query)) })
                }
            }
        }

        if (wrappedFirst) item(key = "wrapped") {
            Spacer(Modifier.height(20.dp))
            WrappedBanner { ui.navigate(Routes.WRAPPED) }
        }

        if (recentShelf.isNotEmpty()) {
            item(key = "tekrar") {
                val songs = recentShelf
                Spacer(Modifier.height(SHELF_GAP))
                SectionTitle("Tekrar dinle", action = "Geçmiş", onAction = { ui.navigate(Routes.HISTORY) })
                Spacer(Modifier.height(14.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                        SongCard(
                            s,
                            onClick = { app.player.play(songs, i) },
                            onLongClick = { ui.show(SheetSpec.SongOptions(s, fromHistory = true)) },
                            width = 132.dp,
                        )
                    }
                }
            }
        }

        if (friendWeeks.isNotEmpty()) item(key = "haftanin") {
            Spacer(Modifier.height(SHELF_GAP))
            FriendWeeksShelf(friendWeeks)
        }

        if (feed != null && feed.quickPicks.isNotEmpty()) {
            item(key = "senin") {
                Spacer(Modifier.height(SHELF_GAP))
                SectionTitle("Senin için", action = "Hepsini çal", onAction = { app.player.play(feed.quickPicks) })
                feed.quickPicksSeed?.let {
                    Txt(
                        "“${it.title}” temel alınarak", AdtTheme.type.caption, color = c.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp), maxLines = 1,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val pages = remember(feed.quickPicks) { feed.quickPicks.chunked(4) }
                val rowState = rememberLazyListState()
                LazyRow(state = rowState, flingBehavior = rememberSnapFlingBehavior(rowState)) {
                    itemsIndexed(pages) { pageIndex, page ->
                        Column(Modifier.fillParentMaxWidth(0.9f)) {
                            page.forEachIndexed { i, s ->
                                val index = pageIndex * 4 + i
                                SongRow(
                                    song = s,
                                    swipe = false,
                                    onClick = { app.player.play(feed.quickPicks, index) },
                                    onMore = { ui.show(SheetSpec.SongOptions(s)) },
                                    isCurrent = now.first == s.id,
                                    isPlaying = now.second,
                                    liked = s.id in likedIds,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "karisim") {
            Spacer(Modifier.height(SHELF_GAP))
            MixShelf()
        }

        val wrappedHere = wrapped && !wrappedFirst
        if (weekly != null || wrappedHere) {
            item(key = "ozet") {
                Spacer(Modifier.height(SHELF_GAP))
                if (weekly != null) WeeklyCard(weekly) { ui.navigate(Routes.STATS) }
                if (weekly != null && wrappedHere) Spacer(Modifier.height(12.dp))
                if (wrappedHere) WrappedBanner { ui.navigate(Routes.WRAPPED) }
            }
        }

        when {
            feed == null && loading -> item(key = "yukleniyor") {
                Spacer(Modifier.height(SHELF_GAP))
                SkeletonShelf()
                Spacer(Modifier.height(SHELF_GAP))
                SkeletonRows(5)
            }
            (feed == null || (feed.quickPicks.isEmpty() && feed.trending.isEmpty() && feed.featured.isEmpty() && feed.newReleases.isEmpty())) && failed -> item {
                MessageBlock(
                    "Bağlantı kurulamadı",
                    "İnternetini kontrol et. İndirdiğin şarkılar Kütüphane'de çevrimdışı çalar.",
                    icon = AdtIcons.Offline,
                    action = "Tekrar dene",
                    onAction = { vm.load() },
                )
            }
        }

        if (feed != null) {
            if (followedShelf && feed.followedSongs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(SHELF_GAP))
                    SectionTitle("Takip ettiklerinden", action = "Sanatçılar", onAction = { ui.navigate(Routes.FOLLOWING) })
                    Spacer(Modifier.height(14.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(feed.followedSongs, key = { _, s -> "f-${s.id}" }) { i, s ->
                            SongCard(
                                s,
                                onClick = { app.player.play(feed.followedSongs, i) },
                                onLongClick = { ui.show(SheetSpec.SongOptions(s)) },
                            )
                        }
                    }
                }
            }

            if (trendingShelf && feed.trending.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(SHELF_GAP))
                    SectionTitle("Trendler", action = "Tümü", onAction = { ui.navigate(Routes.mood("Trendler", TRENDING_QUERY)) })
                    Txt(
                        "Türkiye'de şu an en çok dinlenenler", AdtTheme.type.caption, color = c.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                itemsIndexed(feed.trending.take(10), key = { _, s -> "t-${s.id}" }) { i, s ->
                    SongRow(
                        song = s,
                        onClick = { app.player.play(feed.trending, i) },
                        onMore = { ui.show(SheetSpec.SongOptions(s)) },
                        index = i + 1,
                        isCurrent = now.first == s.id,
                        isPlaying = now.second,
                        liked = s.id in likedIds,
                    )
                }
            }

            if (feed.featured.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(SHELF_GAP))
                    SectionTitle("Öne çıkan listeler")
                    Spacer(Modifier.height(14.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(feed.featured.distinctBy { it.url }, key = { it.url }) { ref ->
                            CollectionCard(ref, { ui.navigate(Routes.collection(ref.url, ref.kind)) })
                        }
                    }
                }
            }

            if (albumShelf && feed.newReleases.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(SHELF_GAP))
                    SectionTitle("Albümler")
                    Spacer(Modifier.height(14.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(feed.newReleases.distinctBy { it.url }, key = { it.url }) { ref ->
                            CollectionCard(ref, { ui.navigate(Routes.collection(ref.url, ref.kind)) })
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(40.dp))
            Txt(
                // Yanlış söz verme: hesap açıksa yedek bulutta da durur, kullanım sayıları açıksa toplamlar gider
                if (app.account.signedIn) "Reklam yok." else "Reklam yok. Kütüphanen ve geçmişin yalnızca bu cihazda.",
                AdtTheme.type.caption, color = c.faint,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
        }
    }
    }
}

/** Selamın altındaki satır: bugün ne kadar dinlendi, kaç gündür ara verilmedi. */
internal fun todayLine(w: com.alideniz.adtmusic.data.Weekly?): String {
    if (w == null || w.todayMinutes < 1) return "Dinlemek istediğin her şey burada."
    val m = w.todayMinutes
    val time = if (m < 60) "$m dakika" else "${m / 60} saat" + if (m % 60 > 0) " ${m % 60} dakika" else ""
    return "Bugün $time dinledin" + when {
        w.streakDays >= 14 -> ", 2 haftadır ara vermedin."
        w.streakDays >= 3 -> ", ${w.streakDays} gündür ara vermedin."
        else -> "."
    }
}

/** Raflar arasındaki boşluk: bütün ana sayfada aynı. */
private val SHELF_GAP = 32.dp

/** Aralık ve ocakta yılın özeti ana sayfada görünür. */
private fun wrappedSeason(): Boolean = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH).let { it == 11 || it == 0 }

/** 20 Aralık'tan ocak sonuna kadar, o yılın özeti henüz açılmadıysa. Ocakta biten yıl sayılır. */
internal fun wrappedNew(seen: Int, now: Long = System.currentTimeMillis()): Boolean {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
    val month = cal.get(java.util.Calendar.MONTH)
    if (month != 0 && !(month == 11 && cal.get(java.util.Calendar.DAY_OF_MONTH) >= 20)) return false
    return seen < wrappedYear(now)
}

internal fun wrappedYear(now: Long = System.currentTimeMillis()): Int =
    java.util.Calendar.getInstance().apply { timeInMillis = now }.let { it.get(java.util.Calendar.YEAR) - if (it.get(java.util.Calendar.MONTH) == 0) 1 else 0 }

/** Etkin sekmeye yeniden dokununca liste yumuşakça başa döner. */
@Composable
fun ScrollTopEffect(state: LazyListState) {
    val ui = LocalAppUi.current
    val start = remember { ui.scrollTop }
    androidx.compose.runtime.LaunchedEffect(ui.scrollTop) {
        if (ui.scrollTop == start) return@LaunchedEffect
        // Çok aşağıdaysa bütün listeyi akıtmak yerine yakına atla, sonra kaydır
        if (state.firstVisibleItemIndex > 12) state.scrollToItem(12)
        state.animateScrollToItem(0)
    }
}

/** İnternet yokken: ne çalınabileceğini söyler ve indirilenleri tek dokunuşla başlatır. */
@Composable
private fun OfflineCard() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val online by app.network.online.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val ready = remember(downloads) { downloads.filter { it.value.state == com.alideniz.adtmusic.playback.DlState.DONE }.keys }
    androidx.compose.animation.AnimatedVisibility(!online) {
        Row(
            Modifier
                .padding(horizontal = 20.dp).padding(bottom = 16.dp)
                .fillMaxWidth()
                .clip(AdtTheme.shape)
                .background(c.surface)
                .press(label = "İndirilenler") { ui.navigate(Routes.DOWNLOADS) }
                .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdtIcon(AdtIcons.Offline, null, tint = c.accent, size = 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Txt("Çevrimdışısın", AdtTheme.type.bodyStrong)
                Txt(
                    if (ready.isEmpty()) "Bağlanınca kaldığın yerden sürer." else "${ready.size} indirilen şarkı çalmaya hazır.",
                    AdtTheme.type.caption, color = c.muted,
                )
            }
            if (ready.isNotEmpty()) IconBtn(AdtIcons.Shuffle, "İndirilenleri karışık çal", {
                app.appScope.launch {
                    app.player.play(app.dao.songsByIds(ready.take(500)).map { it.toSong() }, shuffle = true)
                }
            }, tint = c.accent)
        }
    }
}

/**
 * Hızlı erişim: beğenilenler, indirilenler, son listeler ve karışımlar. En çok altı kutu;
 * dar ekranda ikişer, yan tutulan telefonda ve tablette üçer. Eksik satır öğeleri korunur.
 */
@Composable
private fun QuickGrid(hasHistory: Boolean) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val likedIds by app.likedIds.collectAsState()
    val playlists by app.library.playlists.collectAsState()
    val mixCovers = rememberMixCovers()
    val downloads by app.downloads.states.collectAsState()
    val hasDownloads = remember(downloads) { downloads.any { it.value.state == com.alideniz.adtmusic.playback.DlState.DONE } }
    val tiles = buildList<QuickTile> {
        if (likedIds.isNotEmpty()) add(QuickTile("Beğenilenler", null, AdtIcons.HeartFilled) { ui.navigate(Routes.LIKED) })
        if (hasDownloads) add(QuickTile("İndirilenler", null, AdtIcons.Download) { ui.navigate(Routes.DOWNLOADS) })
        playlists.orEmpty().take(4).forEach { p -> add(QuickTile(p.playlist.name, p.cover, AdtIcons.Note, onLong = { ui.show(SheetSpec.PlaylistMenu(p.playlist.id, fromLibrary = true)) }) { ui.navigate(Routes.playlist(p.playlist.id)) }) }
        // Boş kalan yerleri kişisel karışımlar doldurur (son çalınanlar zaten hemen altta)
        if (hasHistory) com.alideniz.adtmusic.data.Mixes.MIXES.take(3).forEach { m -> add(QuickTile(m.title, mixCovers[m.kind]?.firstOrNull(), AdtIcons.Mix, m.color, badge = true) { ui.navigate(Routes.mix(m.kind)) }) }
    }.take(6)
    if (tiles.isEmpty()) return
    BoxWithConstraints(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).fillMaxWidth()) {
        val gridWidth = maxWidth
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val regular = AdtTheme.type.bodyStrong
        val compact = AdtTheme.type.caption.copy(fontWeight = FontWeight.Bold)
        fun widthOf(text: String, style: TextStyle) = with(density) {
            measurer.measure(AnnotatedString(text), style = style, softWrap = false, maxLines = 1).size.width.toDp()
        }
        // Real font and content width, not character counts: both app and system text size are respected.
        val labels = listOf("Beğenilenler", "İndirilenler")
        val standardWidth = labels.maxOf { widthOf(it, regular) } + 78.dp
        val compactWidth = labels.maxOf { widthOf(it, compact) } + 58.dp
        val preferred = if (maxWidth >= 660.dp) 3 else 2
        val preferredWidth = (maxWidth - 8.dp * (preferred - 1)) / preferred
        val columns = if (preferredWidth < compactWidth) 1 else preferred
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("HIZLI ERİŞİM", AdtTheme.type.label, color = c.muted)
            tiles.chunked(columns).forEach { pair ->
                val slots = if (pair.size == 1) 1 else columns
                val tileWidth = (gridWidth - 8.dp * (slots - 1)) / slots
                val tight = tileWidth < standardWidth
                val artSize = if (tight) 42.dp else 56.dp
                val horizontal = if (tight) 7.dp else 10.dp
                val type = if (tight) compact else regular
                val textWidth = (tileWidth - artSize - horizontal * 2).coerceAtLeast(0.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t ->
                        // Only intentional word breaks; a long, unbroken custom name gets one ellipsis,
                        // never a lonely character wrapping to a second line.
                        val words = t.title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                        val twoLines = words.size > 1 && words.all { widthOf(it, type) <= textWidth }
                        Row(
                            Modifier.weight(1f).heightIn(min = 58.dp).clip(AdtTheme.shape).background(c.surface)
                                .border(1.dp, c.line.copy(alpha = 0.65f), AdtTheme.shape)
                                .press(label = t.title, onLongClick = t.onLong, onClick = t.onClick),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (t.cover != null) Box(contentAlignment = Alignment.Center) {
                                Cover(t.cover, Modifier.size(artSize, 56.dp), shape = androidx.compose.ui.graphics.RectangleShape)
                                if (t.badge) {
                                    Box(Modifier.size(artSize, 56.dp).background((t.color ?: c.accent).copy(alpha = 0.55f)))
                                    AdtIcon(t.icon, null, tint = Color.White, size = if (tight) 20.dp else 22.dp)
                                }
                            }
                            else Box(Modifier.size(artSize, 56.dp).background((t.color ?: c.accent).copy(alpha = 0.19f)), contentAlignment = Alignment.Center) {
                                AdtIcon(t.icon, null, tint = c.ink, size = if (tight) 20.dp else 22.dp)
                            }
                            Txt(t.title, type, maxLines = if (twoLines) 2 else 1,
                                modifier = Modifier.weight(1f).padding(horizontal = horizontal, vertical = 6.dp))
                        }
                    }
                    if (pair.size > 1) repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private class QuickTile(
    val title: String,
    val cover: String?,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: androidx.compose.ui.graphics.Color? = null,
    /** Kapağın üstünde simge de dursun (karışım bir şarkıyla karışmasın). */
    val badge: Boolean = false,
    /** Basılı tutunca (yalnızca kendi listelerin): liste menüsü. */
    val onLong: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

const val TRENDING_QUERY = "__trending__"

/** Ana sayfadaki "Wrapped" kartı. */
@Composable
fun WrappedBanner(onClick: () -> Unit) {
    val c = AdtTheme.colors
    Row(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(AdtTheme.shape)
            .background(c.ink)
            .press(label = "ADT Wrapped", onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt("ADT WRAPPED", AdtTheme.type.label, color = c.accent)
            Spacer(Modifier.height(4.dp))
            Txt("Müzik yılın hazır.", AdtTheme.type.headline, color = c.paper)
            Txt("Kaydır, gör, paylaş.", AdtTheme.type.caption, color = c.paper.copy(alpha = 0.7f))
        }
        Box(Modifier.size(52.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            AdtIcon(AdtIcons.Wrapped, null, tint = c.onAccent, size = 26.dp)
        }
    }
}

/** "ADT" yazısı ve turuncu daire içinde nota: uygulamanın logosu. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Txt("ADT", AdtTheme.type.headline.copy(fontSize = AdtTheme.type.headline.fontSize * 1.15f))
        Spacer(Modifier.width(6.dp))
        Column(horizontalAlignment = Alignment.Start, modifier = Modifier.padding(bottom = 3.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                AdtIcon(AdtIcons.Note, null, tint = c.onAccent, size = 8.dp)
            }
            Spacer(Modifier.height(2.dp))
            Txt("MUSIC", AdtTheme.type.label.copy(fontSize = AdtTheme.type.label.fontSize * 0.8f))
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    /** Üstte sabit bir çubuk varsa: düğme satırının yeri boş bırakılır. */
    space: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    val c = AdtTheme.colors
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        if (space) Spacer(Modifier.height(DETAIL_BAR))
        else Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconBtn(AdtIcons.Back, "Geri", onBack) else Spacer(Modifier.width(12.dp))
            Spacer(Modifier.weight(1f))
            actions()
        }
        Txt(title, AdtTheme.type.display, modifier = Modifier.padding(horizontal = 20.dp), maxLines = 2)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Txt(subtitle, AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp), maxLines = 2)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Basılabilir metin bağlantısı. */
@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Txt(text.uppercase(java.util.Locale("tr")), AdtTheme.type.label, modifier = modifier.press(label = text, onClick = onClick).padding(8.dp))
}
