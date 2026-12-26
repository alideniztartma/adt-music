package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.HomeFeed
import com.alideniz.adtmusic.data.Mood
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.CollectionCard
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SongCard
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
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

    init {
        viewModelScope.launch {
            // Son görülen ana sayfa hemen açılsın; yenisi arka planda gelsin
            val saved = app.homeCache.read()
            if (saved != null && feed == null) feed = saved.feed
            val age = System.currentTimeMillis() - (saved?.at ?: 0L)
            if (saved == null || age !in 0..FRESH_MS) load(byUser = false)
        }
        // Açılışta internet yoktu: bağlanınca kendiliğinden dolsun
        viewModelScope.launch {
            app.network.online.collect { online -> if (online && error != null) load(byUser = false) }
        }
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
    val showRecent by app.settings.homeShowRecent.flow.collectAsState()
    val showFollowed by app.settings.homeShowFollowed.flow.collectAsState()
    val showTrending by app.settings.homeShowTrending.flow.collectAsState()
    val showAlbums by app.settings.homeShowAlbums.flow.collectAsState()
    val totalPlays by remember { app.dao.totalPlays() }.collectAsState(initial = 0)
    val incognito by app.settings.pauseHistory.flow.collectAsState()
    val guard by app.guard.state.collectAsState()
    val insights by androidx.compose.runtime.produceState<Pair<com.alideniz.adtmusic.data.Streak, com.alideniz.adtmusic.data.Weekly>?>(null, totalPlays) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val rows = app.dao.historySince(System.currentTimeMillis() - 400L * 86_400_000L)
            com.alideniz.adtmusic.data.Insights.streak(rows) to com.alideniz.adtmusic.data.Insights.weekly(rows)
        }
    }
    val recent by remember { app.dao.recentSongs(12) }.collectAsState(initial = emptyList())
    val player by app.player.state.collectAsState()
    val likedIds by app.likedIds.collectAsState()
    val feed = vm.feed

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Wordmark()
                Spacer(Modifier.width(12.dp))
                if (incognito) {
                    Row(
                        Modifier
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
                val turn by androidx.compose.animation.core.animateFloatAsState(
                    if (vm.loading) 360f else 0f,
                    if (vm.loading) androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing))
                    else androidx.compose.animation.core.snap(),
                    label = "refresh",
                )
                IconBtn(AdtIcons.Refresh, "Yenile", { vm.load() }, modifier = Modifier.graphicsLayer { rotationZ = turn })
                IconBtn(AdtIcons.Settings, "Ayarlar", { ui.navigate(Routes.SETTINGS) })
            }
            if (guard.limited) {
                Row(
                    Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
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
            Box(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 6.dp)) {
                Txt("${greeting()}.", AdtTheme.type.display)
            }
            Txt(
                "Bugün ne dinlemek istersin?", AdtTheme.type.body, color = c.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(16.dp))
            // ---- arama çubuğu (Ara sekmesine götürür)
            Row(
                Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(AdtTheme.shape)
                    .background(c.surface)
                    .press(label = "Ara") { ui.navigate(Routes.SEARCH) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdtIcon(AdtIcons.Search, null, size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Txt("Şarkı, sanatçı, albüm ara", AdtTheme.type.bodyStrong, color = c.faint, modifier = Modifier.weight(1f), maxLines = 1)
            }
            Spacer(Modifier.height(16.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MOODS) { mood ->
                    Chip(mood.label, false, { ui.navigate(Routes.mood(mood.label, mood.query)) })
                }
            }
        }

        insights?.second?.takeIf { it.minutes > 0 }?.let { w ->
            item {
                Spacer(Modifier.height(22.dp))
                WeeklyCard(w) { ui.navigate(Routes.STATS) }
            }
        }

        if (totalPlays >= 5) {
            item {
                Spacer(Modifier.height(14.dp))
                WrappedBanner { ui.navigate(Routes.WRAPPED) }
            }
        }

        if (showRecent && recent.isNotEmpty()) {
            item {
                Spacer(Modifier.height(30.dp))
                SectionTitle("Tekrar dinle", action = "Geçmiş", onAction = { ui.navigate(Routes.HISTORY) })
                Spacer(Modifier.height(14.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val songs = recent.map { it.toSong() }
                    itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                        SongCard(
                            s,
                            onClick = { app.player.play(songs, i) },
                            onLongClick = { ui.show(SheetSpec.SongOptions(s)) },
                            width = 132.dp,
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(30.dp))
            MixShelf()
        }

        when {
            feed == null && vm.loading -> item { LoadingBlock() }
            (feed == null || (feed.quickPicks.isEmpty() && feed.trending.isEmpty() && feed.featured.isEmpty() && feed.newReleases.isEmpty())) && vm.error != null -> item {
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
            if (feed.quickPicks.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
                    SectionTitle("Senin için", action = "Hepsini çal", onAction = { app.player.play(feed.quickPicks) })
                    feed.quickPicksSeed?.let {
                        Txt(
                            "“${it.title}” temel alınarak", AdtTheme.type.caption, color = c.muted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp), maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val pages = feed.quickPicks.chunked(4)
                    LazyRow {
                        itemsIndexed(pages) { pageIndex, page ->
                            Column(Modifier.width(330.dp)) {
                                page.forEachIndexed { i, s ->
                                    val index = pageIndex * 4 + i
                                    SongRow(
                                        song = s,
                                        onClick = { app.player.play(feed.quickPicks, index) },
                                        onMore = { ui.show(SheetSpec.SongOptions(s)) },
                                        isCurrent = player.current?.id == s.id,
                                        isPlaying = player.isPlaying,
                                        liked = s.id in likedIds,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showFollowed && feed.followedSongs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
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

            if (showTrending && feed.trending.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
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
                        isCurrent = player.current?.id == s.id,
                        isPlaying = player.isPlaying,
                        liked = s.id in likedIds,
                    )
                }
            }

            if (feed.featured.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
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

            if (showAlbums && feed.newReleases.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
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
                "Takipçi yok. Analiz yok. Tüm verilerin bu cihazda.",
                AdtTheme.type.caption, color = c.faint,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
        }
    }
}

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
    actions: @Composable () -> Unit = {},
) {
    val c = AdtTheme.colors
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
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
