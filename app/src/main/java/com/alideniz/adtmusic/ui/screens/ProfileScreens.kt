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
import com.alideniz.adtmusic.data.cloud.Showcase
import com.alideniz.adtmusic.data.cloud.ShownArtist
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
        runCatching { app.social.ensureProfile() }
        runCatching { app.cards.sync() }
        runCatching { app.cards.refreshLists() }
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
                    show = card.show, identity = me?.identity ?: com.alideniz.adtmusic.data.cloud.ProfileIdentity(), bioHint = "Kendini bir cümleyle anlat", onAvatar = { ui.navigate(Routes.PROFILE_EDIT) },
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Düzenle", { ui.navigate(Routes.PROFILE_EDIT) }, Modifier.weight(1f), icon = AdtIcons.Edit.takeUnless { tightScreen() }, style = BtnStyle.ACCENT)
                    Btn("Paylaş", { me?.let { shareUsername(context, it.username) } }, Modifier.weight(1f), icon = AdtIcons.Share.takeUnless { tightScreen() }, style = BtnStyle.OUTLINE)
                }
                if (me?.identity?.let { it.verified || it.title.isNotBlank() } == true) {
                    Spacer(Modifier.height(8.dp))
                    Btn("Özel rozetimi kaldır", {
                        ui.show(SheetSpec.Confirm("Özel rozet kaldırılsın mı?", "Mavi tik ve özel unvan kaldırılır. Yönetici rolün değişmez.", "Kaldır") {
                            app.appScope.launch {
                                runCatching { app.social.removeOwnBadge() }
                                    .onSuccess { app.toast("Özel rozet kaldırıldı") }
                                    .onFailure { app.toast(cloudMessage(it)) }
                            }
                        })
                    }, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), style = BtnStyle.OUTLINE)
                }
                Spacer(Modifier.height(16.dp))
                val steps = buildList {
                    if (card.favs.isEmpty()) add(ProfileStep(AdtIcons.Plus, "Favori şarkılarını ekle", "En çok ${ProfileCard.MAX_FAVS} şarkı, arkadaşların buradan çalar") { ui.navigate(Routes.FAVORITES) })
                    if (card.weekSong() == null) add(ProfileStep(AdtIcons.Star, "Haftanın şarkısını seç", "7 gün arkadaşlarının ana sayfasında görünür") { ui.navigate(Routes.WEEK) })
                    if (card.bio.isBlank()) add(ProfileStep(AdtIcons.Edit, "Kısa bir söz yaz", "Adının altında durur") { ui.navigate(Routes.PROFILE_EDIT) })
                    if (me != null && me!!.avatar == null) add(ProfileStep(AdtIcons.Account, "Resim ekle", "Arkadaşların seni tanısın") { ui.navigate(Routes.PROFILE_EDIT) })
                }
                if (steps.isNotEmpty()) { ProfileSteps(steps, 4); Spacer(Modifier.height(12.dp)) }
            }
            card.show.sections.forEach { sec ->
                when (sec) {
                    Showcase.NOW -> player.current?.takeIf { player.isPlaying }?.let { playing ->
                        item(key = sec) {
                            NowCard(
                                "ŞU AN ÇALIYOR", playing, null,
                                if (card.showNow && app.social.showActivity && !quiet) "arkadaşların görüyor" else "gizli", onClick = { ui.openPlayer() },
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    Showcase.STATS -> stats?.takeIf { it.hasSummary }?.let {
                        item(key = sec) {
                            StatsCard(it, if (app.live.statsAllowed) "Arkadaşların görür. Kapatmak için aşağıda Bölümler'e dokun." else "Gizli: yalnızca sen görüyorsun.")
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    Showcase.FAVS -> if (card.favs.isNotEmpty()) {
                        item(key = sec) {
                            Spacer(Modifier.height(14.dp))
                            SectionTitle("Favorilerin", action = "Düzenle", onAction = { ui.navigate(Routes.FAVORITES) })
                            Txt(
                                if (card.showFavs) "Arkadaşların görür ve buradan çalabilir" else "Gizli: yalnızca sen görüyorsun",
                                AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        itemsIndexed(card.favs, key = { _, s -> "f" + s.id }) { i, s ->
                            SongRow(
                                s, onClick = { app.player.play(card.favs, i) }, onMore = { ui.show(SheetSpec.SongOptions(s)) },
                                index = i + 1, isCurrent = player.current?.id == s.id, isPlaying = player.isPlaying,
                            )
                        }
                        item(key = "favs-alt") { Spacer(Modifier.height(16.dp)) }
                    }
                    Showcase.WEEK -> card.weekSong()?.let { week ->
                        item(key = sec) {
                            WeekCard(
                                week, "${((ProfileCard.WEEK_MS - (com.alideniz.adtmusic.data.cloud.CloudClock.now() - card.weekAt)) / 86_400_000L + 1).coerceIn(1, 7)} gün daha görünür",
                                onClick = { app.player.playRadio(week) }, modifier = Modifier.padding(horizontal = 16.dp), onLongClick = { ui.show(SheetSpec.SongOptions(week)) },
                            )
                            Row(Modifier.padding(horizontal = 12.dp)) {
                                TextLink("Değiştir", { ui.navigate(Routes.WEEK) })
                                TextLink("Kaldır", { app.cards.setWeek(null); app.toast("Haftanın şarkısı kaldırıldı") })
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    Showcase.LISTS -> if (card.show.lists.isNotEmpty()) item(key = sec) {
                        Spacer(Modifier.height(14.dp))
                        SectionTitle("Listelerin", action = "Seç", onAction = { ui.navigate(Routes.SHOWCASE) })
                        Spacer(Modifier.height(10.dp))
                        ListShelf(card.show.lists, "")
                        Spacer(Modifier.height(16.dp))
                    }
                    Showcase.ARTISTS -> if (card.show.artists.isNotEmpty()) item(key = sec) {
                        Spacer(Modifier.height(14.dp))
                        SectionTitle("Sanatçıların", action = "Seç", onAction = { ui.navigate(Routes.SHOWCASE) })
                        Spacer(Modifier.height(10.dp))
                        ArtistShelf(card.show.artists)
                        Spacer(Modifier.height(16.dp))
                    }
                    Showcase.BADGES -> if (earned.isNotEmpty()) item(key = sec) {
                        Spacer(Modifier.height(14.dp))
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
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            item(key = "alt") {
                Spacer(Modifier.height(8.dp))
                ProfileTools(card)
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

/** Profilin altındaki kısa yollar: vitrini doldur, bölümleri sırala. */
@Composable
private fun ProfileTools(card: ProfileCard) {
    val ui = LocalAppUi.current
    LibraryCluster(
        "PROFİLİNİ DÜZENLE",
        listOf(
            LibraryEntry(AdtIcons.PlaylistAdd, "Vitrin", if (card.show.lists.isEmpty() && card.show.artists.isEmpty()) "Listelerini ve sanatçılarını sabitle" else "${card.show.lists.size} liste, ${card.show.artists.size} sanatçı") { ui.navigate(Routes.SHOWCASE) },
            LibraryEntry(AdtIcons.DragHandle, "Bölümler", "Sırala, istediğini gizle") { ui.navigate(Routes.PROFILE_SECTIONS) },
        ),
    )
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
            Spacer(Modifier.height(18.dp))
            Field("KAPAK")
            CoverChoice(card, cardTone(color))
            err?.let { Spacer(Modifier.height(14.dp)); Txt(it, AdtTheme.type.bodyStrong, color = c.accent) }
            Spacer(Modifier.height(22.dp))
            Btn(if (saving) "Kaydediliyor…" else "Kaydet", { save() }, Modifier.fillMaxWidth(), style = if (changed) BtnStyle.ACCENT else BtnStyle.OUTLINE)
            Spacer(Modifier.height(30.dp))
            Txt("ARKADAŞLARIN NE GÖRSÜN", AdtTheme.type.label, color = c.muted)
            Spacer(Modifier.height(4.dp))
            LinkRow("Bölümler", "Çalan şarkın, müzik özetin, favorilerin ve rozetlerin: sırala, istediğini gizle") { ui.navigate(Routes.PROFILE_SECTIONS) }
            LinkRow("Vitrin", "Profiline sabitlediğin listeler ve sanatçılar") { ui.navigate(Routes.SHOWCASE) }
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

/** Üst bandın görünümü: favori kapakları, düz renk ya da kendi fotoğrafı. Dokununca hemen uygulanır. */
@Composable
private fun CoverChoice(card: ProfileCard, tone: Color?) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        app.appScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { Showcase.encodeCover(com.alideniz.adtmusic.util.readPhoto(context, uri, 1080) ?: error("Fotoğraf okunamadı")) }
            }.onSuccess { b64 -> app.cards.editShow { it.copy(cover = Showcase.PHOTO, photo = b64) } }.onFailure { app.toast(cloudMessage(it)) }
            busy = false
        }
    }
    val covers = remember(card.favs) { card.favs.mapNotNull { it.thumbnail }.distinct() }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Showcase.COVERS to "Favorilerin", Showcase.PLAIN to "Düz renk", Showcase.PHOTO to if (busy) "…" else "Fotoğraf").forEach { (id, label) ->
            val on = card.show.cover == id
            Column(
                Modifier.weight(1f).press(role = androidx.compose.ui.semantics.Role.RadioButton, label = "Kapak: $label") {
                    if (id == Showcase.PHOTO) { if (!busy) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } else app.cards.editShow { it.copy(cover = id) }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(56.dp).border(2.dp, if (on) c.ink else Color.Transparent, premiumShape(14.dp)).padding(4.dp).clip(premiumShape(11.dp)), contentAlignment = Alignment.Center) {
                    Banner(tone, if (id == Showcase.COVERS) covers else emptyList(), card.show.photo.takeIf { id == Showcase.PHOTO }, Modifier.fillMaxSize())
                    if (id == Showcase.PHOTO && card.show.photo == null) AdtIcon(AdtIcons.Plus, null, tint = c.ink, size = 20.dp)
                }
                Spacer(Modifier.height(6.dp))
                Txt(label, AdtTheme.type.caption, color = if (on) c.ink else c.muted, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Txt(
        when (card.show.cover) {
            Showcase.PHOTO -> "Kapağını yalnızca arkadaşların görür. Değiştirmek için yeniden dokun."
            Showcase.PLAIN -> "Kart renginle boyanır."
            else -> if (covers.size >= 3) "Favori şarkılarının kapaklarından oluşur." else "En az 3 favori şarkı ekleyince kapaklar görünür."
        },
        AdtTheme.type.caption, color = c.muted,
    )
}

@Composable
private fun LinkRow(title: String, text: String, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Row(Modifier.fillMaxWidth().press(label = title, onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Txt(title, AdtTheme.type.bodyStrong)
            Txt(text, AdtTheme.type.caption, color = c.muted)
        }
        AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
    }
}

// ================================================================== bölümler

/** Profildeki bölümlerin sırası ve arkadaşlara görünürlüğü. Arkadaş da bu sırayla görür. */
@Composable
fun ProfileSectionsScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val user by app.account.user.collectAsState()
    if (user == null) { NeedAccount("Bölümler", "Profilini düzenlemek için hesap gerekiyor."); return }
    val card by app.cards.mine.collectAsState()
    var showTop by remember { mutableStateOf(app.social.showTop) }
    var active by remember { mutableStateOf(app.social.showActivity) }
    fun move(from: Int, to: Int) = app.cards.editShow { s -> s.copy(order = s.sections.toMutableList().apply { if (from in indices) add(to.coerceIn(0, size - 1), removeAt(from)) }) }

    fun setNow(v: Boolean) {
        app.cards.edit { it.copy(showNow = v) }
        // Etkinlik durumu kapalıyken çalan da gizlidir: açınca ikisi birlikte açılır
        if (v && !active) { active = true; app.social.showActivity = true; app.appScope.launch { runCatching { app.social.touchPresence() } } }
        if (!v) app.appScope.launch { runCatching { app.live.hideNow() } }
    }
    fun setStats(v: Boolean) {
        showTop = v; app.social.showTop = v
        app.cards.edit { it.copy(showStats = v) }
        app.appScope.launch { runCatching { app.live.publishStats(force = true) }.onFailure { app.toast(cloudMessage(it)) } }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Bölümler", "Soldan tutup sürükle, sağdan gizle. Arkadaşların da bu sırayla görür.", onBack = { ui.back() })
        ReorderList(
            card.show.sections, key = { it }, rowHeight = 70.dp, onMove = ::move,
            modifier = Modifier.weight(1f).padding(bottom = LocalBottomInset.current),
        ) { _, id, dragging ->
            val stats = card.showStats && showTop
            val (title, text) = when (id) {
                Showcase.NOW -> "Şu an çaldığın" to if (card.showNow && active) "Profiline giren arkadaşın görür ve açar" else "Gizli"
                Showcase.MATCH -> "Müzik zevki yüzdesi" to if (stats) "Arkadaşının sayfasında, özetinle birlikte" else "Müzik özetin gizliyken hesaplanmaz"
                Showcase.STATS -> "Müzik özetin" to if (stats) "Son 30 günde kaç dakika, en çok kim" else "Gizli: yalnızca sen görüyorsun"
                Showcase.WEEK -> "Haftanın şarkısı" to (card.weekSong()?.title ?: "Henüz seçmedin")
                Showcase.FAVS -> "Favori şarkıların" to when { card.favs.isEmpty() -> "Henüz eklemedin"; card.showFavs -> "${card.favs.size} şarkı"; else -> "Gizli: yalnızca sen görüyorsun" }
                Showcase.LISTS -> "Listelerin" to if (card.show.lists.isEmpty()) "Henüz sabitlemedin" else "${card.show.lists.size} liste"
                Showcase.ARTISTS -> "Sanatçıların" to if (card.show.artists.isEmpty()) "Henüz sabitlemedin" else "${card.show.artists.size} sanatçı"
                else -> "Rozetlerin" to if (card.showBadges) "Kazandıkça eklenir" else "Gizli: yalnızca sen görüyorsun"
            }
            Row(Modifier.fillMaxSize().background(if (dragging) c.surface else c.paper).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(REORDER_HANDLE), contentAlignment = Alignment.Center) { AdtIcon(AdtIcons.DragHandle, "$title: sürükleyerek sırala", tint = c.faint, size = 20.dp) }
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Txt(title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt(text, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                val toggle: Pair<Boolean, (Boolean) -> Unit>? = when (id) {
                    Showcase.NOW -> (card.showNow && active) to ::setNow
                    Showcase.STATS -> stats to ::setStats
                    Showcase.FAVS -> card.showFavs to { v -> app.cards.edit { it.copy(showFavs = v) } }
                    Showcase.BADGES -> card.showBadges to { v -> app.cards.showBadges(v) }
                    else -> null
                }
                if (toggle != null) Box(Modifier.semantics { contentDescription = "$title görünsün" }) { Toggle(toggle.first, toggle.second) }
                else if (id != Showcase.MATCH) IconBtn(AdtIcons.Edit, "$title: seç", { ui.navigate(if (id == Showcase.WEEK) Routes.WEEK else Routes.SHOWCASE) }, tint = c.muted, size = 44.dp, iconSize = 18.dp)
            }
        }
    }
}

// ================================================================== vitrin

/** Profile sabitlenecek listeler ve sanatçılar; dokununca eklenir ya da çıkar. */
@Composable
fun ShowcaseScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    if (user == null) { NeedAccount("Vitrin", "Profiline liste ve sanatçı sabitlemek için hesap gerekiyor."); return }
    val card by app.cards.mine.collectAsState()
    val lists by app.library.playlists.collectAsState()
    // Takip edilenler önce (resimleri var), sonra en çok dinlenenler
    val artists by produceState<List<ShownArtist>?>(null) {
        value = runCatching {
            val followed = app.dao.followedArtistsOnce().map { ShownArtist(it.name, Showcase.safeImage(it.thumbnail)) }
            val top = com.alideniz.adtmusic.data.Insights.myProfile(app.dao, "").artists.map { ShownArtist(it) }
            (followed + top).distinctBy { it.name.lowercase() }.take(40)
        }.getOrDefault(emptyList())
    }
    val shownLists = card.show.lists
    val shownArtists = card.show.artists
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "ust") {
            ScreenHeader("Vitrin", "Seçtiklerini yalnızca arkadaşların görür", onBack = { ui.back() })
            PickLabel("LİSTELER · ${shownLists.size}/${Showcase.MAX_LISTS}")
            if (lists?.isEmpty() == true && shownLists.isEmpty()) Txt("Henüz listen yok. Kütüphane'den bir liste yapınca burada çıkar.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        // Başka telefonda sabitlenip burada olmayan liste de çıkarılabilsin
        val here = lists.orEmpty().map { it.playlist.id }.toSet()
        items(shownLists.filter { it.localId !in here }, key = { "u" + it.localId }) { l ->
            PickLine(l.name, "${l.songs.size} şarkı · bu telefonda yok", true, { Cover(l.songs.firstOrNull()?.thumbnail, Modifier.size(48.dp), shape = AdtTheme.smallShape) }) { app.cards.editShow { s -> s.copy(lists = s.lists.filter { it.localId != l.localId }) } }
        }
        items(lists.orEmpty(), key = { "l" + it.playlist.id }) { p ->
            val on = shownLists.any { it.localId == p.playlist.id }
            PickLine(p.playlist.name, if (p.songCount > Showcase.MAX_SONGS) "${p.songCount} şarkı · ilk ${Showcase.MAX_SONGS} tanesi görünür" else "${p.songCount} şarkı", on, { Cover(p.cover, Modifier.size(48.dp), shape = AdtTheme.smallShape) }) {
                scope.launch {
                    if (!app.cards.toggleList(p.playlist.id, p.playlist.name)) app.toast(if (p.songCount == 0) "Bu liste boş" else "En çok ${Showcase.MAX_LISTS} liste olur. Önce birini çıkar.")
                }
            }
        }
        item(key = "sanat") {
            Spacer(Modifier.height(8.dp))
            PickLabel("SANATÇILAR · ${shownArtists.size}/${Showcase.MAX_ARTISTS}")
            if (artists?.isEmpty() == true) Txt("Biraz müzik dinleyince sanatçıların burada çıkar.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        items((shownArtists + artists.orEmpty()).distinctBy { it.name.lowercase() }, key = { "s" + it.name }) { a ->
            val on = shownArtists.any { it.name.equals(a.name, ignoreCase = true) }
            PickLine(a.name, null, on, { ArtistFace(a, 48.dp) }) {
                if (!on && shownArtists.size >= Showcase.MAX_ARTISTS) app.toast("En çok ${Showcase.MAX_ARTISTS} sanatçı olur. Önce birini çıkar.")
                else app.cards.editShow { s -> s.copy(artists = if (on) s.artists.filter { !it.name.equals(a.name, ignoreCase = true) } else s.artists + a) }
            }
        }
        item(key = "son") { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

@Composable
private fun PickLine(title: String, text: String?, on: Boolean, face: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressRow(label = if (on) "$title: çıkar" else "$title: ekle", onClick = onClick).padding(start = 20.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        face()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, AdtTheme.type.bodyStrong, maxLines = 1)
            if (text != null) Txt(text, AdtTheme.type.caption, color = AdtTheme.colors.muted, maxLines = 1)
        }
        SelectMark(on)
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
