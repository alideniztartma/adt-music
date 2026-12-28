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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.CollectionKind
import com.alideniz.adtmusic.data.ListDef
import com.alideniz.adtmusic.data.Mixes
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme

// ------------------------------------------------------------------ vitrin kartları

@Composable
private fun ListTile(def: ListDef, icon: androidx.compose.ui.graphics.vector.ImageVector, covers: List<String> = emptyList(), onClick: () -> Unit) {
    val onColor = if (def.color == Color(0xFFFFB400)) Color(0xFF111111) else Color.White
    Box(
        Modifier
            .size(width = 160.dp, height = 188.dp)
            .clip(AdtTheme.shape)
            .background(def.color)
            .press(label = def.title, onClick = onClick)
    ) {
        // Listenin içinden kapaklar: sağ üstte yelpaze gibi durur
        if (covers.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 14.dp).size(width = 104.dp, height = 72.dp)) {
            covers.take(3).reversed().let { shown ->
                shown.forEachIndexed { i, url ->
                    val back = shown.size - 1 - i
                    com.alideniz.adtmusic.ui.components.Cover(
                        url,
                        Modifier.align(Alignment.CenterStart).padding(start = (back * 21).dp).size((62 - back * 6).dp)
                            .graphicsLayer { rotationZ = -7f + back * 8f }
                            .shadow(6.dp, AdtTheme.smallShape),
                        shape = AdtTheme.smallShape,
                    )
                }
            }
        }
        Box(Modifier.padding(12.dp).size(30.dp).clip(CircleShape).background(onColor.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            AdtIcon(icon, null, tint = onColor, size = 16.dp)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Txt(def.title, AdtTheme.type.title, color = onColor, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Txt(def.subtitle, AdtTheme.type.caption, color = onColor.copy(alpha = 0.85f), maxLines = 2)
        }
    }
}

/** Kartların kapakları telefondaki geçmişten gelir; dinledikçe yenilenir. */
@Composable
internal fun rememberMixCovers(): Map<String, List<String>> {
    val app = LocalContext.current.container
    val plays by app.library.totalPlays.collectAsState()
    val out by produceState(app.mixes.lastCovers, plays) {
        val n = plays ?: return@produceState
        try { value = app.mixes.covers(n) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { /* kart kapaksız kalır */ }
    }
    return out
}

/** Ana sayfa rafı: kişisel karışımlar. */
@Composable
fun MixShelf() {
    val ui = LocalAppUi.current
    val covers = rememberMixCovers()
    Column {
        SectionTitle("Senin için karışımlar")
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(Mixes.MIXES) { def -> ListTile(def, AdtIcons.Mix, covers[def.kind].orEmpty()) { ui.navigate(Routes.mix(def.kind)) } }
        }
    }
}

/** Kütüphane rafı: akıllı listeler. */
@Composable
fun SmartShelf() {
    val ui = LocalAppUi.current
    val covers = rememberMixCovers()
    Column {
        SectionTitle("Akıllı listeler")
        Txt(
            "Dinledikçe kendiliğinden güncellenir.", AdtTheme.type.caption, color = AdtTheme.colors.muted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(Mixes.SMART) { def -> ListTile(def, AdtIcons.Stats, covers[def.kind].orEmpty()) { ui.navigate(Routes.smart(def.kind)) } }
        }
    }
}

// ------------------------------------------------------------------ karışım / akıllı liste ekranı

@Composable
fun MixScreen(kind: String, smart: Boolean) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val def = Mixes.def(kind)
    var reload by remember { mutableIntStateOf(0) }
    val state by produceState<Load<List<Song>>>(Load.Loading, kind, reload) {
        value = Load.Loading
        value = runCatching {
            if (smart) app.mixes.smart(kind) else app.mixes.mix(kind, refresh = reload > 0)
        }.fold({ Load.Ok(it) }, { Load.Err(com.alideniz.adtmusic.util.friendlyError(it)) })
    }
    when (val s = state) {
        Load.Loading -> Column(Modifier.fillMaxSize()) {
            ScreenHeader(def?.title ?: "", def?.subtitle, onBack = { ui.back() })
            com.alideniz.adtmusic.ui.components.SkeletonRows(8)
        }
        is Load.Err -> Column(Modifier.fillMaxSize()) {
            ScreenHeader(def?.title ?: "", def?.subtitle, onBack = { ui.back() })
            MessageBlock("Hazırlanamadı", "İnternet bağlantını kontrol et.", icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
        }
        is Load.Ok -> SongListScreen(
            title = def?.title ?: "",
            subtitle = "${def?.subtitle ?: ""} · ${s.data.size} şarkı",
            songs = s.data,
            emptyTitle = "Henüz yeterli veri yok",
            emptyMessage = "Biraz daha müzik dinle; bu liste dinlediklerine göre oluşur.",
            emptyIcon = if (smart) AdtIcons.Stats else AdtIcons.Mix,
            extra = {
                if (!smart) IconBtn(AdtIcons.Refresh, "Yeniden karıştır", { reload++ })
            },
        )
    }
}

// ------------------------------------------------------------------ içe aktarma

@Composable
fun ImportScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val st by app.importer.state.collectAsState()
    var link by remember { mutableStateOf(st.url) }
    // Bağlantı başka uygulamadan paylaşıldıysa kutuda görünsün
    androidx.compose.runtime.LaunchedEffect(st.url) { if (st.url.isNotEmpty()) link = st.url }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun start(text: String = link) { focus.clearFocus(); app.importer.start(text) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Liste aktar", "Spotify ya da YouTube listen kütüphanene gelsin", onBack = { ui.back() })
        Column(Modifier.padding(horizontal = 20.dp)) {
            TextInput(
                value = link,
                onValueChange = { link = it },
                placeholder = "Liste bağlantısı",
                style = AdtTheme.type.bodyStrong,
                onSubmit = { start() },
                leading = { AdtIcon(AdtIcons.Link, null, size = 20.dp) },
                trailing = {
                    if (link.isNotEmpty() && !st.running) IconBtn(AdtIcons.Close, "Temizle", { link = "" }, size = 36.dp, iconSize = 18.dp)
                },
            )
            Spacer(Modifier.height(14.dp))
            when {
                st.running -> Btn("Durdur", { app.importer.cancel() }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE)
                // Kutu boşken tek dokunuş: panodaki bağlantıyı al ve başlat
                link.isBlank() -> Btn("Kopyaladığım bağlantıyı yapıştır", {
                    val clip = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                        ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (clip.isBlank()) app.toast("Önce listenin bağlantısını kopyala") else { link = clip.trim(); start(clip) }
                }, Modifier.fillMaxWidth(), icon = AdtIcons.Link, style = BtnStyle.ACCENT)
                // Bitince öne çıkan düğme "Listeyi aç" olsun
                st.listId != null && link == st.url -> Btn("Yenilerini getir", { start() }, Modifier.fillMaxWidth(), icon = AdtIcons.Refresh, style = BtnStyle.OUTLINE)
                else -> Btn("Aktar", { start() }, Modifier.fillMaxWidth(), icon = AdtIcons.Import, style = BtnStyle.ACCENT)
            }
            if (st.running || st.total > 0) ImportProgress(st)
            st.error?.let {
                Spacer(Modifier.height(14.dp))
                Txt(it, AdtTheme.type.bodyStrong, color = c.accent)
            }
            if (!st.running && st.listId == null) {
                Spacer(Modifier.height(28.dp))
                listOf(
                    "Spotify'da ya da YouTube'da listeni aç" to "Liste herkese açık olmalı.",
                    "Paylaş'a dokun" to "ADT Music'i seçersen aktarma kendiliğinden başlar. Ya da bağlantıyı kopyala.",
                    "Gerisini uygulama yapar" to "Şarkılar tek tek bulunur; sen başka sayfada gezebilirsin.",
                ).forEachIndexed { i, (title, text) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Txt("${i + 1}", AdtTheme.type.headline, color = c.accent, modifier = Modifier.width(32.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(title, AdtTheme.type.bodyStrong)
                            Txt(text, AdtTheme.type.caption, color = c.muted)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
    }
}

/** Aktarma sürerken ilerleme, bitince sonuç: listeyi aç ve bulunamayanlar. */
@Composable
private fun ImportProgress(st: com.alideniz.adtmusic.data.ListImport.State) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    Spacer(Modifier.height(22.dp))
    Column(Modifier.fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).padding(18.dp)) {
        Txt(st.title.ifBlank { "Liste okunuyor…" }, AdtTheme.type.title, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        Txt(
            when {
                st.listId != null && st.added == 0 -> "Kütüphanendeki liste zaten güncel"
                st.listId != null -> "${st.added} şarkı eklendi"
                st.total == 0 -> "Birkaç saniye sürer"
                else -> "${st.done} / ${st.total} şarkı arandı"
            },
            AdtTheme.type.caption, color = c.muted,
        )
        if (st.running) {
            val f by androidx.compose.animation.core.animateFloatAsState(if (st.total > 0) st.done.toFloat() / st.total else 0f, label = "aktar")
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.line)) {
                Box(Modifier.fillMaxWidth(f).height(6.dp).clip(CircleShape).background(c.accent))
            }
        }
        if (st.maybeCut) {
            Spacer(Modifier.height(8.dp))
            Txt("Listen daha uzunsa Spotify yalnızca ilk 100 şarkıyı gösteriyor.", AdtTheme.type.caption, color = c.muted)
        }
        st.listId?.let { id ->
            Spacer(Modifier.height(14.dp))
            Btn("Listeyi aç", { ui.navigate(Routes.playlist(id)) }, Modifier.fillMaxWidth(), style = BtnStyle.INK)
        }
    }
    if (!st.running && st.missing.isNotEmpty()) {
        Spacer(Modifier.height(22.dp))
        Txt("BULUNAMAYANLAR · ${st.missing.size}", AdtTheme.type.label, color = c.muted)
        Txt("Dokun, kendin ara.", AdtTheme.type.caption, color = c.muted)
        Spacer(Modifier.height(4.dp))
        st.missing.take(50).forEach { m ->
            Row(
                Modifier.fillMaxWidth().press(label = "Ara: $m") { app.pendingSearch.value = m.replace(" · ", " "); ui.navigate(Routes.SEARCH) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(m, AdtTheme.type.body, modifier = Modifier.weight(1f), maxLines = 1)
                AdtIcon(AdtIcons.Search, null, tint = c.faint, size = 18.dp)
            }
        }
    }
}
