package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.CloudClock
import com.alideniz.adtmusic.data.cloud.ListenStats
import com.alideniz.adtmusic.data.cloud.Showcase
import com.alideniz.adtmusic.data.cloud.ShownArtist
import com.alideniz.adtmusic.data.cloud.ShownList
import com.alideniz.adtmusic.data.cloud.TasteMatch
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Avatar
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.PlayingBars
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme

/*
 * Profil sayfasının parçaları. Kendi profilim de arkadaşın sayfası da bunlardan kurulur: aynı düzen, aynı sıra.
 * Hepsi yalnızca veri alır.
 */

private val BANNER = 156.dp

/** Dar ekran ya da büyük yazı: yan yana düğmeler alt alta iner, kutular ikişerli dizilir. */
@Composable
internal fun tightScreen(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / it.fontScale < 340f }

/** Üst bant (kapaklardan şerit ya da düz renk), solda resim, altında büyük ad. */
@Composable
internal fun ProfileHeader(
    name: String,
    subtitle: String?,
    avatar: String?,
    bio: String,
    tone: Color?,
    covers: List<String>,
    show: Showcase = Showcase(),
    online: Boolean = false,
    bioHint: String? = null,
    onAvatar: (() -> Unit)? = null,
    identity: com.alideniz.adtmusic.data.cloud.ProfileIdentity = com.alideniz.adtmusic.data.cloud.ProfileIdentity(),
) {
    val c = AdtTheme.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxWidth()) {
        Banner(tone, if (show.cover == Showcase.COVERS) covers else emptyList(), show.photo.takeIf { show.cover == Showcase.PHOTO }, Modifier.fillMaxWidth().height(top + BANNER))
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = top + BANNER - 56.dp)) {
            Box(
                Modifier.size(104.dp).background(c.paper, CircleShape).then(if (onAvatar != null) Modifier.press(label = "Profili düzenle", onClick = onAvatar) else Modifier),
                contentAlignment = Alignment.Center,
            ) { UserAvatar(name, avatar, 94.dp, online = online) }
            Spacer(Modifier.height(10.dp))
            IdentityName(name, identity, AdtTheme.type.display, maxLines = 2)
            IdentityLabels(identity)
            if (!subtitle.isNullOrBlank()) Txt(subtitle, AdtTheme.type.caption, color = c.muted, maxLines = 1)
            val line = bio.ifBlank { bioHint.orEmpty() }
            if (line.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Txt(line, AdtTheme.type.body, color = if (bio.isBlank()) c.muted else c.ink, maxLines = 3)
            }
        }
    }
}

@Composable
internal fun IdentityName(name: String, identity: com.alideniz.adtmusic.data.cloud.ProfileIdentity,
                          style: androidx.compose.ui.text.TextStyle, maxLines: Int = 1, color: Color = AdtTheme.colors.ink) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Txt(name, style, modifier = Modifier.weight(1f, fill = false), color = color, maxLines = maxLines)
        if (identity.verified || identity.role != null) {
            Box(Modifier.size(19.dp).clip(CircleShape).background(Color(0xFF1677E8)), contentAlignment = Alignment.Center) {
                AdtIcon(AdtIcons.Check, "Onaylı profil", tint = Color.White, size = 13.dp)
            }
        }
    }
}
@Composable
internal fun IdentityLabels(identity: com.alideniz.adtmusic.data.cloud.ProfileIdentity, color: Color = AdtTheme.colors.muted) {
    identity.role?.let { Txt(it, AdtTheme.type.caption, color = color, maxLines = 1) }
    if (identity.title.isNotBlank()) Txt(identity.title, AdtTheme.type.caption, color = color, maxLines = 2)
}

@Composable
internal fun Banner(tone: Color?, covers: List<String>, photo: String?, modifier: Modifier) {
    val c = AdtTheme.colors
    val bmp = remember(photo) { com.alideniz.adtmusic.data.cloud.Social.decodeAvatar(photo)?.asImageBitmap() }
    Box(modifier.clip(RectangleShape).background(c.surface)) {
        if (bmp != null) {
            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.paper.copy(alpha = 0.62f), 0.4f to c.paper.copy(alpha = 0.08f), 0.7f to c.paper.copy(alpha = 0.2f), 1f to c.paper)))
        } else if (covers.size >= 3) {
            Row(Modifier.fillMaxSize()) {
                covers.take(4).forEach { Cover(it, Modifier.weight(1f).fillMaxHeight(), shape = RectangleShape) }
            }
            // Üstteki düğmeler ve alttaki ad okunsun
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.paper.copy(alpha = 0.78f), 0.45f to c.paper.copy(alpha = 0.30f), 1f to c.paper)))
            if (tone != null) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to tone.copy(alpha = 0.34f), 1f to Color.Transparent)))
        } else {
            // Henüz kapak yok: plak olukları
            val col = tone ?: c.ink
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(0f to col.copy(alpha = if (tone != null) 0.55f else 0.10f), 1f to Color.Transparent))
                val o = Offset(size.width * 0.86f, size.height * 0.62f)
                repeat(9) { i -> drawCircle(col.copy(alpha = if (tone != null) 0.30f else 0.12f), 26.dp.toPx() + i * 13.dp.toPx(), o, style = Stroke(1.5.dp.toPx())) }
                drawCircle(col.copy(alpha = if (tone != null) 0.6f else 0.2f), 9.dp.toPx(), o)
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp).background(Brush.verticalGradient(listOf(Color.Transparent, c.paper))))
        }
    }
}

/** Şu an çalan şarkı. [from]: şarkının başladığı an; doluysa altta ilerleme çizgisi yürür. */
@Composable
internal fun NowCard(label: String, song: Song, from: Long?, hint: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val dur = song.durationSec * 1000
    var now by remember { mutableLongStateOf(CloudClock.now()) }
    if (from != null && dur > 0) LaunchedEffect(from) { while (true) { now = CloudClock.now(); kotlinx.coroutines.delay(1_000) } }
    Column(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).press(label = "$label: ${song.title}", onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(song.thumbnail, Modifier.size(60.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayingBars(c.accent, playing = true)
                    Spacer(Modifier.width(6.dp))
                    Txt(label, AdtTheme.type.label, color = c.accent, maxLines = 1)
                }
                Spacer(Modifier.height(2.dp))
                Txt(song.title, AdtTheme.type.title, maxLines = 1)
                Txt(if (hint.isBlank()) song.artist else "${song.artist} · $hint", AdtTheme.type.caption, color = c.muted, maxLines = 1)
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) { AdtIcon(AdtIcons.Play, null, tint = c.onAccent, size = 20.dp) }
            Spacer(Modifier.width(4.dp))
        }
        if (from != null && dur > 0) Box(Modifier.fillMaxWidth().height(3.dp).background(c.line)) {
            Box(Modifier.fillMaxWidth(((now - from).toFloat() / dur).coerceIn(0f, 1f)).fillMaxHeight().background(c.accent))
        }
    }
}

/** Son 30 günün özeti: büyük süre, en çok dinlenen vakit, ilk üç sanatçı ve payları. */
@Composable
internal fun StatsCard(s: ListenStats, note: String, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    val ui = LocalAppUi.current
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).padding(18.dp)) {
        Txt("SON 30 GÜN", AdtTheme.type.label, color = c.muted)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "${s.minutes} dakika dinleme" }, verticalAlignment = Alignment.Bottom) {
            Txt(grouped(s.minutes), AdtTheme.type.hero, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            Txt("dakika", AdtTheme.type.title, color = c.muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (s.part >= 0) Txt("En çok ${ListenStats.PARTS[s.part]} dinliyor".let { if (note.isBlank()) it else it.replace("dinliyor", "dinliyorsun") }, AdtTheme.type.caption, color = c.muted)
        Spacer(Modifier.height(12.dp))
        val most = s.artists.maxOf { it.second }.coerceAtLeast(1)
        s.artists.forEachIndexed { i, (name, min) ->
            Column(Modifier.fillMaxWidth().press(label = name) { ui.navigate(Routes.artist(name, null)) }.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("${i + 1}", AdtTheme.type.bodyStrong, color = c.accent, modifier = Modifier.width(22.dp))
                    Txt(name, AdtTheme.type.bodyStrong, maxLines = 1, modifier = Modifier.weight(1f))
                    Txt("${grouped(min)} dk", AdtTheme.type.caption, color = c.muted)
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.padding(start = 22.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(c.line)) {
                    Box(Modifier.fillMaxWidth((min.toFloat() / most).coerceIn(0.03f, 1f)).fillMaxHeight().clip(CircleShape).background(if (i == 0) c.accent else c.accent.copy(alpha = 0.55f)))
                }
            }
        }
        if (note.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Txt(note, AdtTheme.type.caption, color = c.muted)
        }
    }
}

/** Zevkimizin ne kadar benzediği. Yalnızca gerçek ortak dinlemeden hesaplanır (bkz. TasteMatch). */
@Composable
internal fun MatchCard(m: TasteMatch, friend: String, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    Row(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (m.percent > 0) {
            Txt("%${m.percent}", AdtTheme.type.display, color = c.accent, maxLines = 1)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Txt("MÜZİK ZEVKİ", AdtTheme.type.label, color = c.muted)
            Txt(if (m.percent > 0) com.alideniz.adtmusic.data.Insights.labelFor(m.percent) else "Henüz ortak sanatçınız yok", AdtTheme.type.title)
            if (m.artists.isNotEmpty()) {
                val shown = m.artists.take(3).joinToString(", ")
                Txt("İkiniz de dinliyorsunuz: $shown" + (if (m.artists.size > 3) " ve ${m.artists.size - 3} sanatçı daha" else ""), AdtTheme.type.caption, color = c.muted, maxLines = 3)
            } else if (m.percent == 0) Txt("Birbirinize şarkı önerin, burası dolsun.", AdtTheme.type.caption, color = c.muted)
        }
    }
}

internal class ProfileStep(val icon: ImageVector, val title: String, val text: String, val onClick: () -> Unit)

/** Boş profil: neyin eksik olduğunu tek kartta sayar, bitince kaybolur. */
@Composable
internal fun ProfileSteps(steps: List<ProfileStep>, total: Int, modifier: Modifier = Modifier) {
    val c = AdtTheme.colors
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface).padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
            Txt("PROFİLİNİ TAMAMLA", AdtTheme.type.label, color = c.muted, modifier = Modifier.weight(1f))
            Txt("${total - steps.size}/$total", AdtTheme.type.label, color = c.accent)
        }
        steps.forEach { s ->
            Row(Modifier.fillMaxWidth().press(label = s.title, onClick = s.onClick).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(premiumShape(11.dp)).background(c.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { AdtIcon(s.icon, null, tint = c.accent, size = 20.dp) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(s.title, AdtTheme.type.bodyStrong, maxLines = 2)
                    Txt(s.text, AdtTheme.type.caption, color = c.muted, maxLines = 2)
                }
                AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
            }
        }
    }
}

// ================================================================== vitrin

/** Sabitlenen listeler: dört kapaklı kartlar; dokununca şarkıları açılır. */
@Composable
internal fun ListShelf(lists: List<ShownList>, owner: String) {
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(lists) { _, l ->
            Column(Modifier.width(148.dp).press(label = "${l.name}, ${l.songs.size} şarkı") { ui.show(SheetSpec.SharedList(l.name, owner, l.songs)) }) {
                val covers = l.songs.mapNotNull { it.thumbnail }.distinct()
                Box(Modifier.size(148.dp).clip(premiumShape(16.dp)).background(c.surface)) {
                    if (covers.size >= 4) Column {
                        repeat(2) { y -> Row(Modifier.weight(1f)) { repeat(2) { x -> Cover(covers[y * 2 + x], Modifier.weight(1f).fillMaxHeight(), shape = RectangleShape) } } }
                    } else Cover(covers.firstOrNull(), Modifier.fillMaxSize(), shape = RectangleShape)
                }
                Spacer(Modifier.height(8.dp))
                Txt(l.name, AdtTheme.type.bodyStrong, maxLines = 1)
                Txt("${l.songs.size} şarkı", AdtTheme.type.caption, color = c.muted, maxLines = 1)
            }
        }
    }
}

/** Sabitlenen sanatçılar: yuvarlak resim ve ad. */
@Composable
internal fun ArtistShelf(artists: List<ShownArtist>) {
    val ui = LocalAppUi.current
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(artists, key = { it.name }) { a ->
            Column(Modifier.width(84.dp).press(label = a.name) { ui.navigate(Routes.artist(a.name, null)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                ArtistFace(a, 84.dp)
                Spacer(Modifier.height(8.dp))
                Txt(a.name, AdtTheme.type.caption, maxLines = 2, align = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun ArtistFace(a: ShownArtist, size: androidx.compose.ui.unit.Dp) {
    if (a.image != null) Cover(a.image, Modifier.size(size), shape = CircleShape) else Avatar(a.name, size = size)
}

/** Sabitlenen listenin içi. */
@Composable
internal fun SharedListContent(spec: SheetSpec.SharedList, ui: com.alideniz.adtmusic.ui.AppUi) {
    val app = LocalContext.current.container
    val player by app.player.state.collectAsState()
    Column(Modifier.navigationBarsPadding()) {
        Txt(spec.name, AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp), maxLines = 2)
        Txt(listOf(spec.owner, "${spec.songs.size} şarkı").filter { it.isNotBlank() }.joinToString(" · "), AdtTheme.type.caption, color = AdtTheme.colors.muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Btn("Çal", { app.player.play(spec.songs); ui.dismiss() }, Modifier.weight(1f), icon = AdtIcons.Play, style = BtnStyle.ACCENT)
            Btn("Karıştır", { app.player.play(spec.songs, shuffle = true); ui.dismiss() }, Modifier.weight(1f), icon = AdtIcons.Shuffle, style = BtnStyle.OUTLINE)
            IconBtn(AdtIcons.PlaylistAdd, "Listeye kaydet", { ui.show(SheetSpec.AddToPlaylist(spec.songs)) })
        }
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            itemsIndexed(spec.songs, key = { _, s -> s.id }) { i, s ->
                SongRow(s, onClick = { app.player.play(spec.songs, i) }, onMore = { ui.show(SheetSpec.SongOptions(s)) }, isCurrent = player.current?.id == s.id, isPlaying = player.isPlaying)
            }
        }
    }
}
