package com.alideniz.adtmusic.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.launch

/** Bir listede birden çok şarkı seçme durumu. */
@Stable
class SongSelection {
    var ids by mutableStateOf(emptySet<String>())
        private set
    var active by mutableStateOf(false)
        private set

    fun start(song: Song) { ids = setOf(song.id); active = true }
    fun toggle(id: String) { ids = if (id in ids) ids - id else ids + id }
    /** Görünenlerin hepsini seçer; zaten hepsi seçiliyse bırakır. */
    fun toggleAll(songs: List<Song>) {
        val all = songs.map { it.id }.toSet()
        ids = if (ids.containsAll(all)) ids - all else ids + all
    }
    fun clear() { active = false; ids = emptySet() }

    /** Seçilenler, listedeki sıralarıyla (aynı şarkı bir kez). */
    fun pick(songs: List<Song>): List<Song> = songs.filter { it.id in ids }.distinctBy { it.id }
}

@Composable
fun rememberSelection(key: Any? = Unit): SongSelection = remember(key) { SongSelection() }

/** Seçim kipinde satırın sonundaki yuvarlak işaret. */
@Composable
fun SelectMark(on: Boolean) {
    val c = AdtTheme.colors
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(if (on) c.accent else Color.Transparent)
                .border(1.5.dp, if (on) c.accent else c.faint, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (on) AdtIcon(AdtIcons.Check, null, tint = c.onAccent, size = 15.dp) }
    }
}

/** Seçilenleri bulunduğu listeden kaldıran düğme (ör. "Çıkar", "Sil"). */
class RemoveAction(val label: String, val icon: ImageVector, val run: (List<Song>) -> Unit)

/** Bir seçim kipi: üstte sayı, altta seçilenlerle yapılacaklar. Listenin bulunduğu kutunun içine en son konur. */
@Composable
fun BoxScope.SelectionBars(sel: SongSelection, shown: List<Song>, all: List<Song> = shown, remove: RemoveAction? = null) {
    val c = AdtTheme.colors
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    BackHandler(enabled = sel.active && !ui.playerExpanded) { sel.clear() }
    val picked = sel.pick(all)

    AnimatedVisibility(sel.active, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(140)), exit = fadeOut(tween(140))) {
        Column(Modifier.fillMaxWidth().background(c.paper).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(DETAIL_BAR).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(AdtIcons.Close, "Seçimi bitir", { sel.clear() })
                Spacer(Modifier.width(4.dp))
                Txt(if (picked.isEmpty()) "Şarkı seç" else "${picked.size} seçili", AdtTheme.type.title, maxLines = 1, modifier = Modifier.weight(1f))
                val every = shown.isNotEmpty() && shown.all { it.id in sel.ids }
                Txt(
                    if (every) "HİÇBİRİ" else "TÜMÜ", AdtTheme.type.label,
                    modifier = Modifier.press(label = if (every) "Hiçbirini seçme" else "Tümünü seç") { sel.toggleAll(shown) }.padding(12.dp),
                )
            }
            Line()
        }
    }

    AnimatedVisibility(
        sel.active, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalBottomInset.current),
        enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 500f)) { it } + fadeIn(tween(140)),
        exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
    ) {
        val likedIds by app.likedIds.collectAsState()
        val allLiked = picked.isNotEmpty() && picked.all { it.id in likedIds }
        fun act(block: (List<Song>) -> Unit) { val p = picked; if (p.isEmpty()) app.toast("Önce şarkı seç") else { block(p); sel.clear() } }
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp).fillMaxWidth()
                .shadow(if (c.isDark) 0.dp else 8.dp, AdtTheme.cardShape)
                .clip(AdtTheme.cardShape).background(c.surface).padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val m = Modifier.weight(1f)
            SelectTool(AdtIcons.Play, "Çal", m) { act { app.player.play(it) } }
            SelectTool(AdtIcons.Queue, "Sıraya", m) { act { app.player.addToQueue(it) } }
            SelectTool(AdtIcons.PlaylistAdd, "Listeye", m) {
                // Vazgeçilirse seçim dursun; eklenince bitsin
                if (picked.isEmpty()) app.toast("Önce şarkı seç") else ui.show(SheetSpec.AddToPlaylist(picked) { sel.clear() })
            }
            SelectTool(AdtIcons.Download, "İndir", m) { act { app.downloads.downloadAll(it); app.toast("${it.size} şarkı indirme sırasına alındı") } }
            if (remove == null) SelectTool(if (allLiked) AdtIcons.HeartFilled else AdtIcons.Heart, if (allLiked) "Çıkar" else "Beğen", m) {
                act { songs -> if (allLiked) unlike(app, songs) else like(app, songs) }
            }
            if (remove != null) SelectTool(remove.icon, remove.label, m) { act(remove.run) }
        }
    }
}

private fun like(app: AppContainer, songs: List<Song>) = app.appScope.launch {
    // Listede üstte olan beğenilerde de üstte dursun; zaten beğenilenlerin tarihi değişmesin
    val now = System.currentTimeMillis()
    songs.forEachIndexed { i, s ->
        app.dao.ensureSong(s)
        if (app.dao.song(s.id)?.likedAt == null) app.dao.setLiked(s.id, now - i)
    }
    app.toast(if (songs.size == 1) "Beğenildi" else "${songs.size} şarkı beğenildi")
}

private fun unlike(app: AppContainer, songs: List<Song>) = app.appScope.launch {
    val before = songs.map { it.id to app.dao.song(it.id)?.likedAt }
    before.forEach { app.dao.setLiked(it.first, null) }
    app.toastUndo(if (songs.size == 1) "Beğenilenlerden çıkarıldı" else "${songs.size} şarkı beğenilenlerden çıkarıldı") {
        app.appScope.launch { before.forEach { (id, at) -> app.dao.setLiked(id, at) } }
    }
}

@Composable
private fun SelectTool(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.press(label = label, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AdtIcon(icon, null, size = 22.dp)
        Spacer(Modifier.height(4.dp))
        Txt(label, AdtTheme.type.caption.copy(fontSize = AdtTheme.type.caption.fontSize * 0.88f), maxLines = 1)
    }
}
