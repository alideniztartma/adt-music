package com.alideniz.adtmusic.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.ProfileCard
import com.alideniz.adtmusic.data.cloud.Social
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.data.db.SongEntity
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.DETAIL_BAR
import com.alideniz.adtmusic.ui.components.DetailBar
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.REORDER_HANDLE
import com.alideniz.adtmusic.ui.components.ReorderList
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SelectMark
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.SongCard
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Toggle
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.matchesQuery
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.components.pressRow
import com.alideniz.adtmusic.ui.components.queryWords
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Kendi profilim: arkadaşların gördüğü sayfa, düzenleme ve favori şarkı seçme.
 * Favoriler, kısa söz ve renk yalnızca arkadaşlara açık (bkz. ProfileCards).
 */

// ================================================================== ortak parçalar

/** Seçilen kart rengi; "vurgu rengi" seçiliyse null. */
internal fun cardTone(index: Int): Color? = ProfileCard.COLORS.getOrNull(index)?.takeIf { it != 0L }?.let { Color(it) }

internal fun shareUsername(context: Context, username: String) =
    shareText(context, "ADT Music", "ADT Music'te beni arkadaş olarak ekle: @$username\n(Kütüphane → Arkadaşlar → arama çubuğuna yaz)")

/** Ana sayfa ve Kütüphane'nin üst köşesi: profil resmim; misafirken hesap simgesi. */
@Composable
internal fun ProfileButton() {
    val app = LocalContext.current.container
    if (!app.account.available) return
    val ui = LocalAppUi.current
    val user by app.account.user.collectAsState()
    val me by app.social.shown.collectAsState()
    if (user == null) IconBtn(AdtIcons.Account, "Profil", { ui.navigate(Routes.PROFILE) })
    else Box(Modifier.size(44.dp).semantics { contentDescription = "Profil" }.press(label = "Profil") { ui.navigate(Routes.PROFILE) }, contentAlignment = Alignment.Center) {
        UserAvatar(me?.display ?: user!!.name, me?.avatar, 30.dp)
    }
}

/** Misafire hesabın ne kazandırdığını üç satırda anlatır, altında iki düğme. */
@Composable
internal fun AccountPitch(modifier: Modifier = Modifier) {
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    Column(modifier.padding(horizontal = 20.dp)) {
        Column(Modifier.fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
            PitchRow(AdtIcons.Heart, "Profilini doldur", "Favori şarkılarını seç, arkadaşların görüp çalsın")
            PitchRow(AdtIcons.Radio, "Arkadaşlarınla dinle", "Aynı anda aynı şarkı, sohbet ve ortak liste")
            PitchRow(AdtIcons.Refresh, "Kütüphanen yedeklensin", "Beğenilerin ve listelerin yeni telefonda geri gelsin")
        }
        Spacer(Modifier.height(18.dp))
        Btn("Hesap aç", { ui.navigate(Routes.account("signup")) }, Modifier.fillMaxWidth(), style = BtnStyle.ACCENT, height = 52.dp)
        Spacer(Modifier.height(10.dp))
        Btn("Giriş yap", { ui.navigate(Routes.account("login")) }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE, height = 52.dp)
        Spacer(Modifier.height(12.dp))
        Txt("Hesap şart değil. Şu ana kadarki müziğin kaybolmaz, hesabına taşınır.", AdtTheme.type.caption, color = c.muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun PitchRow(icon: ImageVector, title: String, text: String) {
    val c = AdtTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(premiumShape(11.dp)).background(c.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            AdtIcon(icon, null, tint = c.accent, size = 20.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, AdtTheme.type.bodyStrong)
            Txt(text, AdtTheme.type.caption, color = c.muted)
        }
    }
}

/** Arkadaşın favorileri: yana kayan kapaklar. Dokununca çalar, altındaki düğmeyle tepki bırakılır. */
@Composable
internal fun FriendFavorites(songs: List<Song>, friendship: com.alideniz.adtmusic.data.cloud.Friendship) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val mine by app.cards.mine.collectAsState()
    val common = remember(mine, songs) { songs.filter { s -> mine.favs.any { it.id == s.id } } }
    var given by remember(songs, friendship.id) { mutableStateOf(app.social.favReactions(friendship.id, songs)) }
    var choosing by remember { mutableStateOf<Song?>(null) }

    fun react(song: Song, emoji: String?) {
        val before = given
        given = if (emoji == null) given - song.id else given + (song.id to emoji)
        choosing = null
        // Uygulama kapsamında: sayfadan hemen çıkılsa da gitsin
        app.appScope.launch {
            runCatching { app.social.reactToFav(friendship, song, emoji) }.onFailure { given = before; app.toast(cloudMessage(it)) }
        }
    }

    SectionTitle("Favori şarkıları", action = "Çal", onAction = { app.player.play(songs) })
    if (common.isNotEmpty()) Txt(
        if (common.size == 1) "“${common[0].title}” ikinizin de favorisi" else "${common.size} favoriniz ortak",
        AdtTheme.type.caption, color = c.accent, maxLines = 1, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
    )
    Spacer(Modifier.height(12.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            Column(Modifier.width(112.dp)) {
                SongCard(s, onClick = { app.player.play(songs, i) }, onLongClick = { ui.show(SheetSpec.SongOptions(s)) }, width = 112.dp)
                Spacer(Modifier.height(8.dp))
                val e = given[s.id]
                val open = choosing?.id == s.id
                Box(
                    Modifier.height(36.dp).clip(CircleShape).background(if (open || e != null) c.accent.copy(alpha = 0.16f) else c.surface)
                        .press(label = if (e != null) "Tepkin $e, değiştir: ${s.title}" else "Tepki bırak: ${s.title}") { choosing = if (open) null else s }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (e != null) androidx.compose.foundation.text.BasicText(e, style = AdtTheme.type.title)
                    else Txt("Tepki", AdtTheme.type.caption, color = c.ink, maxLines = 1)
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(choosing != null) {
        val song = choosing
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Txt("“${song?.title.orEmpty()}” için tepkin sohbete düşer", AdtTheme.type.caption, color = c.muted, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Social.FAV_REACTIONS.forEach { emoji ->
                    val on = song != null && given[song.id] == emoji
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(if (on) c.accent.copy(alpha = 0.25f) else Color.Transparent)
                            .press(label = if (on) "$emoji, geri al" else emoji) { song?.let { react(it, if (on) null else emoji) } },
                        contentAlignment = Alignment.Center,
                    ) { androidx.compose.foundation.text.BasicText(emoji, style = AdtTheme.type.headline) }
                }
            }
        }
    }
}

/** Haftanın şarkısı kartı: kapak, ad, çalma düğmesi. */
@Composable
internal fun WeekCard(song: Song, note: String, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val c = AdtTheme.colors
    Row(
        modifier.fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).press(onLongClick = onLongClick, label = "Haftanın şarkısı: ${song.title}", onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.thumbnail, Modifier.size(72.dp), shape = AdtTheme.shape)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt("HAFTANIN ŞARKISI", AdtTheme.type.label, color = c.accent, maxLines = 2)
            Spacer(Modifier.height(2.dp))
            Txt(song.title, AdtTheme.type.title, maxLines = 1)
            Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
            if (note.isNotBlank()) Txt(note, AdtTheme.type.caption, color = c.muted, maxLines = 1)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) { AdtIcon(AdtIcons.Play, null, tint = c.onAccent, size = 20.dp) }
        Spacer(Modifier.width(4.dp))
    }
}

/** Ana sayfa rafı: arkadaşların bu hafta seçtiği şarkılar. */
@Composable
internal fun FriendWeeksShelf(weeks: List<com.alideniz.adtmusic.data.cloud.ProfileCards.FriendWeek>) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val songs = remember(weeks) { weeks.map { it.song }.distinctBy { it.id } }
    SectionTitle("Arkadaşların bu hafta", action = "Çal", onAction = { app.player.play(songs) })
    Spacer(Modifier.height(14.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(weeks, key = { _, w -> w.uid }) { _, w ->
            Column(Modifier.width(132.dp)) {
                SongCard(w.song, onClick = { app.player.play(songs, songs.indexOfFirst { it.id == w.song.id }.coerceAtLeast(0)) }, onLongClick = { ui.show(SheetSpec.SongOptions(w.song)) }, width = 132.dp)
                Txt(w.name, AdtTheme.type.caption, color = c.accent, maxLines = 1, modifier = Modifier.press(label = "${w.name}, profil") { ui.navigate(Routes.friend(w.uid)) }.padding(vertical = 6.dp))
            }
        }
    }
}

/** Kazanılmış rozetler, yana kayan küçük kartlar. */
@Composable
internal fun BadgeStrip(ids: List<String>) {
    val c = AdtTheme.colors
    val badges = remember(ids) { ids.mapNotNull { com.alideniz.adtmusic.data.Insights.badgeInfo(it) } }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(badges, key = { _, b -> b.id }) { _, b ->
            Column(
                Modifier.width(92.dp).clip(premiumShape(16.dp)).background(c.accent.copy(alpha = 0.14f)).semantics(mergeDescendants = true) { contentDescription = "${b.title}: ${b.description}" }.padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) { Txt(b.icon, AdtTheme.type.title, color = c.onAccent) }
                Spacer(Modifier.height(8.dp))
                Txt(b.title, AdtTheme.type.caption, maxLines = 2, align = TextAlign.Center)
            }
        }
    }
}

// ================================================================== profilim

/** Kendi profilim, arkadaşların gördüğü düzende. Misafire hesabı anlatır. */
@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val user by app.account.user.collectAsState()
    if (!app.account.available || user == null) {
        NeedAccount("Profil", "Kendine bir profil aç, arkadaşlarınla paylaş.")
        return
    }
    val me by app.social.shown.collectAsState()
    val card by app.cards.mine.collectAsState()
    val unlocked by app.settings.unlockedBadges.flow.collectAsState()
    val earned = remember(unlocked, card.badges) { (card.badges + unlocked.split(",").filter { it.isNotBlank() }).distinct() }
    val player by app.player.state.collectAsState()
    val listState = rememberLazyListState()
    LaunchedEffect(user!!.uid) {
        if (app.social.me.value == null) runCatching { app.social.ensureProfile() }
        runCatching { app.cards.sync() }
        runCatching { app.social.updateTopArtists() }
    }
    val quiet by app.settings.pauseHistory.flow.collectAsState()
    val stats by produceState<com.alideniz.adtmusic.data.cloud.ListenStats?>(null, user!!.uid) { value = runCatching { app.live.myStats() }.getOrNull() }
    val name = me?.display ?: user!!.name.ifBlank { "ADT dinleyicisi" }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            item(key = "kart") {
                ProfileHeader(
                    name, me?.username?.let { "@$it" }, me?.avatar, card.bio, cardTone(card.color), covers = remember(card.favs) { card.favs.mapNotNull { it.thumbnail }.distinct() },
                    bioHint = "Kendini bir cümleyle anlat", onAvatar = { ui.navigate(Routes.PROFILE_EDIT) },
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Düzenle", { ui.navigate(Routes.PROFILE_EDIT) }, Modifier.weight(1f), icon = AdtIcons.Edit, style = BtnStyle.ACCENT)
                    Btn("Paylaş", { me?.let { shareUsername(context, it.username) } }, Modifier.weight(1f), icon = AdtIcons.Share, style = BtnStyle.OUTLINE)
                }
                Spacer(Modifier.height(16.dp))
                val steps = buildList {
                    if (card.favs.isEmpty()) add(ProfileStep(AdtIcons.Plus, "Favori şarkılarını ekle", "En çok ${ProfileCard.MAX_FAVS} şarkı, arkadaşların buradan çalar") { ui.navigate(Routes.FAVORITES) })
                    if (card.weekSong() == null) add(ProfileStep(AdtIcons.Star, "Haftanın şarkısını seç", "7 gün arkadaşlarının ana sayfasında görünür") { ui.navigate(Routes.WEEK) })
                    if (card.bio.isBlank()) add(ProfileStep(AdtIcons.Edit, "Kısa bir söz yaz", "Adının altında durur") { ui.navigate(Routes.PROFILE_EDIT) })
                    if (me != null && me!!.avatar == null) add(ProfileStep(AdtIcons.Account, "Resim ekle", "Arkadaşların seni tanısın") { ui.navigate(Routes.PROFILE_EDIT) })
                }
                if (steps.isNotEmpty()) { ProfileSteps(steps, 4); Spacer(Modifier.height(12.dp)) }
                val playing = player.current
                if (playing != null && player.isPlaying) {
                    NowCard(
                        "ŞU AN ÇALIYOR", playing, null,
                        if (card.showNow && app.social.showActivity && !quiet) "arkadaşların görüyor" else "gizli", onClick = { ui.openPlayer() },
                    )
                    Spacer(Modifier.height(12.dp))
                }
                stats?.takeIf { it.hasSummary }?.let {
                    StatsCard(it, if (app.live.statsAllowed && card.showStats) "Arkadaşların görür. Kapatmak için Düzenle'ye dokun." else "Gizli: yalnızca sen görüyorsun.")
                    Spacer(Modifier.height(12.dp))
                }
                if (card.favs.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    SectionTitle("Favorilerin", action = "Düzenle", onAction = { ui.navigate(Routes.FAVORITES) })
                    Txt(
                        if (card.showFavs) "Arkadaşların görür ve buradan çalabilir" else "Gizli: yalnızca sen görüyorsun",
                        AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
            itemsIndexed(card.favs, key = { _, s -> "f" + s.id }) { i, s ->
                SongRow(
                    s, onClick = { app.player.play(card.favs, i) }, onMore = { ui.show(SheetSpec.SongOptions(s)) },
                    index = i + 1, isCurrent = player.current?.id == s.id, isPlaying = player.isPlaying,
                )
            }
            item(key = "alt") {
                val week = card.weekSong()
                if (week != null) Spacer(Modifier.height(24.dp))
                if (week != null) WeekCard(
                    week, "${((ProfileCard.WEEK_MS - (com.alideniz.adtmusic.data.cloud.CloudClock.now() - card.weekAt)) / 86_400_000L + 1).coerceIn(1, 7)} gün daha görünür",
                    onClick = { app.player.playRadio(week) }, modifier = Modifier.padding(horizontal = 16.dp), onLongClick = { ui.show(SheetSpec.SongOptions(week)) },
                )
                if (week != null) Row(Modifier.padding(horizontal = 12.dp)) {
                    TextLink("Değiştir", { ui.navigate(Routes.WEEK) })
                    TextLink("Kaldır", { app.cards.setWeek(null); app.toast("Haftanın şarkısı kaldırıldı") })
                }
                if (earned.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    SectionTitle("Rozetlerin", action = "Tümü", onAction = { ui.navigate(Routes.BADGES) })
                    Txt(
                        if (card.showBadges) "Arkadaşların görüyor" else "Şimdilik yalnızca sen görüyorsun",
                        AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    BadgeStrip(earned)
                    if (!card.showBadges) {
                        Spacer(Modifier.height(12.dp))
                        Btn("Arkadaşlarıma göster", { app.cards.showBadges(true) }, Modifier.padding(horizontal = 20.dp), style = BtnStyle.OUTLINE, height = 44.dp)
                    }
                }
                LibraryCluster(
                    "ARKADAŞLAR VE HESAP",
                    listOf(
                        LibraryEntry(AdtIcons.Following, "Arkadaşlar", "Ara, ekle, birlikte dinle") { ui.navigate(Routes.FRIENDS) },
                        LibraryEntry(AdtIcons.Account, "Hesap", user!!.email) { ui.navigate(Routes.account()) },
                    ),
                )
                Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
            }
        }
        DetailBar(name, listState, { ui.back() }, from = 150.dp, fillFrom = 8.dp) {
            IconBtn(AdtIcons.Edit, "Profili düzenle", { ui.navigate(Routes.PROFILE_EDIT) })
        }
    }
}

// ================================================================== favori şarkılar

/** Favorileri sıralama ve çıkarma; "Şarkı ekle" aynı sayfada seçme görünümünü açar. */
@Composable
fun FavoritesScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val user by app.account.user.collectAsState()
    if (user == null) { NeedAccount("Favori şarkılar", "Favori şarkılarını profilinde göstermek için hesap gerekiyor."); return }
    val card by app.cards.mine.collectAsState()
    var adding by rememberSaveable { mutableStateOf(card.favs.isEmpty()) }
    BackHandler(enabled = adding && card.favs.isNotEmpty() && !ui.playerExpanded) { adding = false }
    if (adding) { PickFavorites(card.favs) { if (card.favs.isEmpty()) ui.back() else adding = false }; return }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Favori şarkıların", "${card.favs.size}/${ProfileCard.MAX_FAVS} · soldan tutup sürükleyerek sırala", onBack = { ui.back() })
        Btn("Şarkı ekle", { adding = true }, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), icon = AdtIcons.Plus, style = if (card.favs.size < 3) BtnStyle.ACCENT else BtnStyle.OUTLINE)
        Spacer(Modifier.height(10.dp))
        ReorderList(
            card.favs, key = { it.id }, rowHeight = 62.dp,
            onMove = { from, to -> app.cards.edit { k -> k.copy(favs = k.favs.toMutableList().apply { if (from in indices) add(to.coerceAtMost(size - 1), removeAt(from)) }) } },
            modifier = Modifier.weight(1f).padding(bottom = LocalBottomInset.current),
        ) { i, song, dragging ->
            Row(Modifier.fillMaxSize().background(if (dragging) c.surface else c.paper).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(REORDER_HANDLE), contentAlignment = Alignment.Center) { AdtIcon(AdtIcons.DragHandle, "Sürükleyerek sırala", tint = c.faint, size = 20.dp) }
                Cover(song.thumbnail, Modifier.size(46.dp), shape = AdtTheme.smallShape)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(song.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                IconBtn(AdtIcons.Close, "Favorilerden çıkar", {
                    app.cards.edit { k -> k.copy(favs = k.favs.filter { it.id != song.id }) }
                    app.toastUndo("Favorilerden çıkarıldı: ${song.title}") {
                        app.cards.edit { k -> if (k.favs.any { it.id == song.id }) k else k.copy(favs = k.favs.toMutableList().apply { add(i.coerceAtMost(size), song) }) }
                    }
                }, tint = c.muted, size = 44.dp, iconSize = 18.dp)
            }
        }
    }
}

private class PickShelf(val label: String, val songs: List<Song>)

/** Haftanın şarkısını seçme: dokunulan şarkı seçilir ve sayfa kapanır. */
@Composable
fun WeekPickScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val user by app.account.user.collectAsState()
    if (user == null) { NeedAccount("Haftanın şarkısı", "Arkadaşlarına şarkı göstermek için hesap gerekiyor."); return }
    val card by app.cards.mine.collectAsState()
    PickSongs("Haftanın şarkısı", "Arkadaşların 7 gün boyunca ana sayfasında görür", setOfNotNull(card.weekSong()?.id), { ui.back() }) { s ->
        app.cards.setWeek(s)
        app.toast("Haftanın şarkısı: ${s.title}")
        ui.back()
    }
}

/** Kütüphaneden ya da YouTube Music'ten şarkı seçme; dokununca işaretlenir. */
@Composable
private fun PickFavorites(chosen: List<Song>, onDone: () -> Unit) {
    val app = LocalContext.current.container
    PickSongs("Şarkı seç", "${chosen.size}/${ProfileCard.MAX_FAVS} seçildi", remember(chosen) { chosen.mapTo(HashSet()) { it.id } }, onDone, done = chosen.isNotEmpty()) { s ->
        if (!app.cards.toggle(s)) app.toast("En çok ${ProfileCard.MAX_FAVS} şarkı olur. Önce birini çıkar.")
    }
}

@Composable
private fun PickSongs(title: String, subtitle: String, ids: Set<String>, onBack: () -> Unit, done: Boolean = false, onPick: (Song) -> Unit) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val library by produceState<List<SongEntity>?>(null) { value = runCatching { app.dao.allSongsOnce() }.getOrDefault(emptyList()) }
    val words = remember(query) { queryWords(query) }
    // Boşken: en çok dinlenenler ve beğenilenler; yazınca kütüphanede geçenler
    val local = remember(library, words) {
        val all = library.orEmpty()
        if (words.isEmpty()) {
            val top = all.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(12)
            val seen = top.mapTo(HashSet()) { it.id }
            listOf(
                PickShelf("EN ÇOK DİNLEDİKLERİN", top.map { it.toSong() }),
                PickShelf("BEĞENDİKLERİN", all.filter { it.likedAt != null && it.id !in seen }.sortedByDescending { it.likedAt }.take(20).map { it.toSong() }),
            )
        } else listOf(PickShelf("KÜTÜPHANENDE", all.sortedByDescending { it.playCount }.map { it.toSong() }.filter { it.matchesQuery(words) }.take(8)))
    }
    val online by produceState<Load<List<Song>>?>(null, query) {
        value = null
        if (query.isBlank()) return@produceState
        value = Load.Loading
        delay(450)
        value = runCatching { app.youtube.searchSongs(query.trim(), 20) }.fold({ Load.Ok(it) }, {
            if (it is kotlinx.coroutines.CancellationException) throw it
            Load.Err(com.alideniz.adtmusic.util.friendlyError(it))
        })
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(title, subtitle, onBack = onBack) {
            if (done) TextLink("Bitti", onBack, Modifier.padding(end = 8.dp))
        }
        TextInput(
            query, { query = it.take(60) }, "Şarkı ya da sanatçı ara", Modifier.padding(horizontal = 20.dp), style = AdtTheme.type.bodyStrong,
            leading = { AdtIcon(AdtIcons.Search, null, tint = c.muted, size = 20.dp) },
            trailing = if (query.isNotEmpty()) ({ IconBtn(AdtIcons.Close, "Aramayı temizle", { query = "" }, tint = c.muted, size = 40.dp, iconSize = 18.dp) }) else null,
        )
        // Liste sonradan dolunca ya da arama değişince hep baştan başlar
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(query, library == null) { list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
            val shown = HashSet<String>()
            local.filter { it.songs.isNotEmpty() }.forEach { shelf ->
                item(key = "b" + shelf.label) { PickLabel(shelf.label) }
                items(shelf.songs.filter { shown.add(it.id) }, key = { it.id }) { s -> PickRow(s, s.id in ids) { onPick(s) } }
            }
            when (val o = online) {
                null -> if (library != null && local.all { it.songs.isEmpty() }) item(key = "bos") {
                    Txt("Kütüphanen henüz boş. Yukarıdan bir şarkı ara.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                }
                Load.Loading -> item(key = "yukleniyor") { PickLabel("YOUTUBE MUSIC"); SkeletonRows(5) }
                is Load.Err -> item(key = "hata") {
                    PickLabel("YOUTUBE MUSIC")
                    Txt(o.message, AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                is Load.Ok -> {
                    val fresh = o.data.filter { shown.add(it.id) }
                    if (fresh.isNotEmpty()) {
                        item(key = "bnet") { PickLabel("YOUTUBE MUSIC") }
                        items(fresh, key = { it.id }) { s -> PickRow(s, s.id in ids) { onPick(s) } }
                    } else if (local.all { it.songs.isEmpty() }) item(key = "yok") {
                        Txt("“${query.trim()}” için şarkı bulunamadı.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
        }
    }
}

@Composable
private fun PickLabel(text: String) =
    Txt(text, AdtTheme.type.label, color = AdtTheme.colors.accent, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp))

@Composable
private fun PickRow(song: Song, on: Boolean, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Row(
        Modifier.fillMaxWidth().pressRow(label = if (on) "${song.title}: çıkar" else "${song.title}: ekle", onClick = onClick).padding(start = 20.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.thumbnail, Modifier.size(48.dp), shape = AdtTheme.smallShape)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(song.title, AdtTheme.type.bodyStrong, maxLines = 1)
            Txt(song.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
        }
        SelectMark(on)
    }
}

// ================================================================== profil düzenleme

/** Resim, ad, kullanıcı adı, kısa söz ve renk "Kaydet" ile birlikte; kimin ne göreceği anahtarlarla hemen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val me by app.social.me.collectAsState()
    val seen by app.social.shown.collectAsState()
    val card by app.cards.mine.collectAsState()

    if (!app.account.available || user == null) {
        NeedAccount("Profil", "Kendine bir profil aç, arkadaşlarınla paylaş.")
        return
    }
    LaunchedEffect(Unit) {
        if (app.social.me.value == null) runCatching { app.social.ensureProfile() }
        runCatching { app.social.updateTopArtists(force = true) }
    }
    var showTop by remember { mutableStateOf(app.social.showTop) }
    var showActivity by remember { mutableStateOf(app.social.showActivity) }

    val startName = user!!.name.ifBlank { seen?.name.orEmpty() }
    var name by rememberSaveable(startName) { mutableStateOf(startName) }
    var username by rememberSaveable(seen?.username) { mutableStateOf(seen?.username.orEmpty()) }
    var bio by rememberSaveable(card.bio) { mutableStateOf(card.bio) }
    var color by rememberSaveable(card.color) { mutableStateOf(card.color) }
    var saving by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        photoBusy = true
        app.appScope.launch {
            runCatching {
                val bmp = withContext(Dispatchers.IO) {
                    com.alideniz.adtmusic.util.readPhoto(context, uri, 720)
                } ?: error("Fotoğraf okunamadı")
                app.social.setAvatar(bmp)
            }.onSuccess { app.toast("Profil resmin güncellendi") }.onFailure { app.toast(cloudMessage(it)) }
            photoBusy = false
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val cleanU = Social.cleanUsername(username.removePrefix("@"))
    val nameChanged = name.trim() != startName.trim()
    val userChanged = seen != null && cleanU != seen!!.username
    val changed = nameChanged || userChanged || bio.trim() != card.bio || color != card.color

    fun save() {
        if (saving) return
        err = null
        if (name.isBlank()) { err = "Adın boş olamaz."; return }
        if (seen != null && cleanU.length < 3) { err = "Kullanıcı adı en az 3 karakter olmalı (harf, rakam, _ ya da .)."; return }
        saving = true
        val b = bio; val k = color
        scope.launch {
            runCatching {
                if (nameChanged) app.account.rename(name)
                if (userChanged) app.social.setUsername(cleanU)
            }.onSuccess {
                app.cards.edit { it.copy(bio = b, color = k) }
                app.toast("Profilin kaydedildi"); ui.back()
            }.onFailure { err = cloudMessage(it) }
            saving = false
        }
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        ScreenHeader("Profili düzenle", null, onBack = { ui.back() })
        // Büyük profil resmi: dokununca fotoğraf seç
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.press(label = "Profil resmini değiştir") { pick() }) {
                UserAvatar(name.ifBlank { seen?.display ?: "?" }, seen?.avatar, 104.dp)
                Box(
                    Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(c.accent).border(3.dp, c.paper, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { AdtIcon(AdtIcons.Edit, null, tint = c.onAccent, size = 16.dp) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn(if (photoBusy) "…" else "Fotoğraf seç", { pick() }, height = 40.dp, style = BtnStyle.OUTLINE)
                if (me?.avatar != null) Btn("Kaldır", {
                    app.appScope.launch { runCatching { app.social.setAvatar(null) }.onFailure { app.toast(cloudMessage(it)) } }
                }, height = 40.dp, style = BtnStyle.OUTLINE)
            }
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Field("AD")
            TextInput(name, { name = it.take(24) }, "Adın", style = AdtTheme.type.bodyStrong)
            Spacer(Modifier.height(18.dp))
            Field("KULLANICI ADI")
            TextInput(
                username, { username = Social.cleanUsername(it.removePrefix("@")) }, "kullaniciadi",
                style = AdtTheme.type.bodyStrong,
                leading = { Txt("@", AdtTheme.type.bodyStrong, color = c.muted) },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii,
            )
            Spacer(Modifier.height(18.dp))
            Field("KISA SÖZ", "${bio.length}/${ProfileCard.MAX_BIO}")
            TextInput(bio, { bio = it.replace('\n', ' ').take(ProfileCard.MAX_BIO) }, "Örn. Yağmurda yürürken hep aynı liste", style = AdtTheme.type.body)
            Spacer(Modifier.height(6.dp))
            Txt("Yalnızca arkadaşların görür. Yine de telefon, adres ya da okul yazma.", AdtTheme.type.caption, color = c.muted)
            Spacer(Modifier.height(18.dp))
            Field("KART RENGİ")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileCard.COLORS.indices.forEach { i ->
                    val on = i == color
                    val tone = cardTone(i) ?: c.accent
                    Box(
                        Modifier.size(38.dp).border(2.dp, if (on) c.ink else Color.Transparent, CircleShape).padding(4.dp).clip(CircleShape).background(tone)
                            .press(label = if (i == 0) "Uygulamanın rengi" else "Renk $i") { color = i },
                        contentAlignment = Alignment.Center,
                    ) { if (on) AdtIcon(AdtIcons.Check, "Seçili", tint = if (i == 0) c.onAccent else Color.White, size = 16.dp) }
                }
            }
            err?.let { Spacer(Modifier.height(14.dp)); Txt(it, AdtTheme.type.bodyStrong, color = c.accent) }
            Spacer(Modifier.height(22.dp))
            Btn(if (saving) "Kaydediliyor…" else "Kaydet", { save() }, Modifier.fillMaxWidth(), style = if (changed) BtnStyle.ACCENT else BtnStyle.OUTLINE)
            Spacer(Modifier.height(30.dp))
            Txt("ARKADAŞLARIN NE GÖRSÜN", AdtTheme.type.label, color = c.muted)
            Spacer(Modifier.height(4.dp))
            VisibilityRow(
                "Favori şarkıların",
                when {
                    card.favs.isEmpty() -> "Henüz eklemedin"
                    card.showFavs -> "${card.favs.size} şarkı profilinde görünüyor"
                    else -> "Gizli: listen duruyor, yalnızca sen görüyorsun"
                },
                card.showFavs,
            ) { v -> app.cards.edit { it.copy(showFavs = v) } }
            VisibilityRow("Rozetlerin", if (card.showBadges) "Kazandıkça profiline eklenir" else "Gizli: yalnızca sen görüyorsun", card.showBadges) { app.cards.showBadges(it) }
            VisibilityRow("Şu an çaldığın", if (card.showNow && showActivity) "Profiline giren arkadaşın görür ve açabilir" else "Gizli", card.showNow && showActivity) { v ->
                app.cards.edit { it.copy(showNow = v) }
                // Etkinlik durumu kapalıyken bu da gizlidir: açınca ikisi birlikte açılır
                if (v && !showActivity) { showActivity = true; app.social.showActivity = true; app.appScope.launch { runCatching { app.social.touchPresence() } } }
                if (!v) app.appScope.launch { runCatching { app.live.hideNow() } }
            }
            VisibilityRow(
                "Müzik özetin", if (card.showStats && showTop) "Son 30 günde kaç dakika, en çok kimi dinlediğin ve zevkinizin benzerliği" else "Gizli: yalnızca sen görüyorsun",
                card.showStats && showTop,
            ) { v ->
                showTop = v
                app.social.showTop = v
                app.cards.edit { it.copy(showStats = v) }
                app.appScope.launch { runCatching { app.live.publishStats(force = true) }.onFailure { app.toast(cloudMessage(it)) } }
            }
            VisibilityRow(
                "Etkinlik durumu",
                if (showActivity) "Çevrimiçi olduğun ve son görülmen"
                else "Kapalı: sen de başkalarınınkini göremezsin, çaldığın da gizlenir",
                showActivity,
            ) { v ->
                showActivity = v
                app.social.showActivity = v
                app.appScope.launch { runCatching { app.social.touchPresence() }; if (!v) runCatching { app.live.hideNow() } }
            }
        }
        Spacer(Modifier.height(LocalBottomInset.current + 32.dp))
    }
}

@Composable
private fun Field(label: String, side: String? = null) {
    val c = AdtTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Txt(label, AdtTheme.type.label, color = c.muted, modifier = Modifier.weight(1f))
        if (side != null) Txt(side, AdtTheme.type.caption, color = c.faint)
    }
}

@Composable
private fun VisibilityRow(title: String, text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = AdtTheme.colors
    Row(
        Modifier.fillMaxWidth().press(role = androidx.compose.ui.semantics.Role.Switch, label = title) { onChange(!on) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Txt(title, AdtTheme.type.bodyStrong)
            Txt(text, AdtTheme.type.caption, color = c.muted)
        }
        Toggle(on, onChange)
    }
}
