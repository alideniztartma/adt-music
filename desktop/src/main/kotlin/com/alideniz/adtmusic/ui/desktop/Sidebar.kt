package com.alideniz.adtmusic.ui.desktop

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.platform.LocalContext
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.launch

/** Kenar çubuğunda işaretli öğe: rota şablonu + (çalma listesiyse) kimliği. */
data class NavMark(val route: String?, val playlistId: Long? = null)

private data class NavEntry(val route: String, val label: String, val icon: ImageVector)

private val MAIN = listOf(
    NavEntry(Routes.HOME, "Ana sayfa", AdtIcons.Home),
    NavEntry(Routes.SEARCH, "Ara", AdtIcons.Search),
    NavEntry(Routes.LIBRARY, "Kütüphane", AdtIcons.Library),
)

private val YOURS = listOf(
    NavEntry(Routes.LIKED, "Beğenilenler", AdtIcons.Heart),
    NavEntry(Routes.DOWNLOADS, "İndirilenler", AdtIcons.Download),
    NavEntry(Routes.HISTORY, "Geçmiş", AdtIcons.History),
    NavEntry(Routes.FOLLOWING, "Sanatçılar", AdtIcons.Artist),
    NavEntry(Routes.MOMENTS, "Anılar", AdtIcons.Moment),
)

private val DISCOVER = listOf(
    NavEntry(Routes.WRAPPED, "Wrapped", AdtIcons.Wrapped),
    NavEntry(Routes.STATS, "İstatistikler", AdtIcons.Stats),
    NavEntry(Routes.BADGES, "Rozetler", AdtIcons.Badge),
)

private val SOCIAL = listOf(
    NavEntry(Routes.FRIENDS, "Arkadaşlar", AdtIcons.Account),
    NavEntry(Routes.BLENDS, "Mixtape", AdtIcons.Cassette),
)

@Composable
fun Sidebar(mark: NavMark, collapsed: Boolean, onNavigate: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val desk = LocalDeskUi.current
    val c = AdtTheme.colors
    val width by animateDpAsState(if (collapsed) 76.dp else 252.dp, tween(220), label = "sidebar")
    val playlists by remember { app.dao.playlists() }.collectAsState(initial = emptyList())
    val social = app.account.available

    Column(modifier.width(width).fillMaxHeight().background(c.paper)) {
        // ---- logo
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(start = 22.dp).press(label = "Ana sayfa") { onNavigate(Routes.HOME) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource("icon.png"), "ADT Music", Modifier.size(30.dp))
            if (!collapsed) {
                Spacer(Modifier.width(12.dp))
                Txt("ADT", AdtTheme.type.headline.copy(fontSize = 22.sp, letterSpacing = (-0.5).sp))
                Txt(" MUSIC", AdtTheme.type.headline.copy(fontSize = 22.sp, letterSpacing = (-0.5).sp), color = c.accent)
            }
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item {
                Spacer(Modifier.height(6.dp))
                MAIN.forEach { NavItem(it, mark.route == it.route, collapsed, onNavigate) }
                SectionLabel("Kütüphanen", collapsed)
                YOURS.forEach { NavItem(it, mark.route == it.route, collapsed, onNavigate) }
                SectionLabel("Keşfet", collapsed)
                NavItem(NavEntry(Routes.mix("daily"), "Günlük karışım", AdtIcons.Mix), mark.route == Routes.MIX, collapsed, onNavigate)
                DISCOVER.forEach { NavItem(it, mark.route == it.route, collapsed, onNavigate) }
                if (social) {
                    SectionLabel("Sosyal", collapsed)
                    SOCIAL.forEach { NavItem(it, mark.route == it.route || (it.route == Routes.FRIENDS && mark.route in setOf(Routes.FRIEND, Routes.CHAT)) || (it.route == Routes.BLENDS && mark.route == Routes.BLEND), collapsed, onNavigate) }
                }
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Listelerin", collapsed, Modifier.weight(1f))
                    if (!collapsed) {
                        BarIcon(AdtIcons.Plus, "Yeni çalma listesi", tint = c.muted, size = 30.dp, iconSize = 16.dp) {
                            ui.show(SheetSpec.Input("Yeni çalma listesi", "", "Oluştur") { name ->
                                app.appScope.launch {
                                    val id = app.dao.createPlaylistWith(name.ifBlank { "Yeni çalma listesi" }, emptyList(), null)
                                    onNavigate(Routes.playlist(id))
                                }
                            })
                        }
                    }
                }
            }
            items(playlists, key = { it.playlist.id }) { p ->
                val selected = mark.route == Routes.PLAYLIST && mark.playlistId == p.playlist.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 1.dp)
                        .hoverSurface(selected = selected, shape = AdtTheme.shape)
                        .press(label = p.playlist.name) { onNavigate(Routes.playlist(p.playlist.id)) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(p.cover, Modifier.size(36.dp))
                    if (!collapsed) {
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(p.playlist.name, AdtTheme.type.bodyStrong.copy(fontSize = 14.sp), color = if (selected) c.accent else c.ink, maxLines = 1)
                            Txt("${p.songCount} şarkı", AdtTheme.type.caption.copy(fontSize = 12.sp), color = c.faint, maxLines = 1)
                        }
                    }
                }
            }
            if (playlists.isEmpty() && !collapsed) {
                item {
                    Txt(
                        "Henüz listen yok. + ile oluştur ya da bir şarkıyı listeye ekle.",
                        AdtTheme.type.caption, color = c.faint, modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }

        // ---- alt: ayarlar + daralt
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!collapsed) {
                NavItem(NavEntry(Routes.SETTINGS, "Ayarlar", AdtIcons.Settings), mark.route == Routes.SETTINGS || mark.route == Routes.EQUALIZER, false, onNavigate, Modifier.weight(1f), padH = 0.dp)
            }
            BarIcon(
                AdtIcons.ChevronRight, if (collapsed) "Kenar çubuğunu aç" else "Kenar çubuğunu daralt", tint = c.muted,
                size = 36.dp, iconSize = 18.dp,
            ) { desk.sidebarCollapsed = !collapsed }
        }
    }
}

@Composable
private fun SectionLabel(text: String, collapsed: Boolean, modifier: Modifier = Modifier) {
    if (collapsed) {
        Box(modifier.padding(horizontal = 24.dp, vertical = 14.dp).width(28.dp).height(1.dp).background(AdtTheme.colors.line))
    } else {
        Txt(
            text.uppercase(java.util.Locale("tr")), AdtTheme.type.label.copy(fontSize = 11.sp, letterSpacing = 1.2.sp),
            color = AdtTheme.colors.faint, modifier = modifier.padding(start = 22.dp, top = 22.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun NavItem(
    e: NavEntry,
    selected: Boolean,
    collapsed: Boolean,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    padH: androidx.compose.ui.unit.Dp = 10.dp,
) {
    val c = AdtTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = padH, vertical = 1.dp)
            .height(40.dp)
            .hoverSurface(selected = selected, shape = AdtTheme.shape)
            .press(label = e.label) { onNavigate(e.route) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(20.dp).background(if (selected) c.accent else Color.Transparent))
        Spacer(Modifier.width(if (collapsed) 20.dp else 13.dp))
        AdtIcon(e.icon, if (collapsed) e.label else null, tint = if (selected) c.ink else c.muted, size = 20.dp)
        if (!collapsed) {
            Spacer(Modifier.width(14.dp))
            Txt(
                e.label, if (selected) AdtTheme.type.bodyStrong.copy(fontSize = 15.sp) else AdtTheme.type.body.copy(fontSize = 15.sp),
                color = if (selected) c.ink else c.muted, maxLines = 1,
            )
        }
    }
}
