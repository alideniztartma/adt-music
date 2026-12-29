package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.Lrc
import com.alideniz.adtmusic.data.LyricsRepository
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatMs
import kotlinx.coroutines.launch

/** Söz animasyonları: hem Ayarlar'da hem söz ekranındaki panelde. */
internal val LYRIC_ANIMATIONS = listOf(
    "apple" to "Apple Music", "letters" to "Harf harf", "word" to "Kelime kelime", "fill" to "Dolgu", "glow" to "Parlama", "focus" to "Odak",
)
internal val LYRIC_SIZES = listOf(22 to "Küçük", 26 to "Orta", 32 to "Büyük", 38 to "Dev")

/** Bir dokunuş sözleri bu kadar kaydırır. */
private const val STEP_MS = 250L

/** "0,5 sn öne alındı" gibi kısa anlatım. */
internal fun shiftText(ms: Long): String {
    if (ms == 0L) return "Zamanı değiştirilmedi"
    val a = kotlin.math.abs(ms)
    val sec = java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols(java.util.Locale("tr"))).format(a / 1000.0)
    return "$sec sn ${if (ms > 0) "öne alındı" else "geri alındı"}"
}

/** Sözün kaydı şarkıdan uzun mu kısa mı: aynı addaki iki sürüm buradan ayırt edilir. */
internal fun gapText(gapSec: Long?): String? {
    val a = kotlin.math.abs(gapSec ?: return null)
    if (a <= Lrc.SAME_LENGTH_SEC) return "süresi uyuyor"
    val amount = if (a < 60) "$a sn" else "${a / 60} dk" + if (a % 60 > 0) " ${a % 60} sn" else ""
    return "$amount ${if (gapSec > 0) "uzun" else "kısa"}"
}

/** Söz ayarı: kayan sözü öne/geriye al, yanlış sözün yerine başkasını seç. İkisi de şarkıyla birlikte saklanır. */
@Composable
fun LyricsToolsContent(spec: SheetSpec.LyricsTools, ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val song = spec.song
    val scope = rememberCoroutineScope()
    val version by app.lyrics.version.collectAsState()
    var offset by remember(song.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(song.id, version) { offset = app.lyrics.offset(song.id) }

    var query by remember(song.id) { mutableStateOf("${Lrc.cleanArtist(song.artist)} ${Lrc.cleanTitle(song.title, song.artist)}".trim()) }
    var asked by remember(song.id) { mutableIntStateOf(0) }
    var results by remember(song.id) { mutableStateOf<Load<List<LyricsRepository.Choice>>?>(null) }
    LaunchedEffect(song.id, asked) {
        if (asked == 0 || query.isBlank()) return@LaunchedEffect
        results = Load.Loading
        results = try {
            Load.Ok(app.lyrics.search(query, song))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Err(com.alideniz.adtmusic.util.friendlyError(e))
        }
    }

    Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 10.dp)) {
        Txt("Söz ayarı", AdtTheme.type.headline)
        // Panel açıkken şarkı değişebilir: hangisinin sözü olduğu belli olsun
        Txt("${song.title} · ${song.artist}", AdtTheme.type.caption, color = c.muted, maxLines = 1)
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        offset?.let { ms ->
            // Çalan satır burada da akar: kaydırınca sonucu hemen görülür
            if (app.player.state.collectAsState().value.current?.id == song.id) {
                Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.CenterStart) {
                    LyricLinePreview(song, app.player.progress.collectAsState()) { ui.dismiss() }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShiftTile("−0,25 sn", "Söz önden gidiyor", Modifier.weight(1f)) { scope.launch { app.lyrics.shift(song.id, -STEP_MS) } }
                ShiftTile("+0,25 sn", "Söz geç kalıyor", Modifier.weight(1f)) { scope.launch { app.lyrics.shift(song.id, STEP_MS) } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(shiftText(ms), AdtTheme.type.caption, Modifier.weight(1f).padding(vertical = 12.dp), color = c.muted)
                if (ms != 0L) Txt(
                    "SIFIRLA", AdtTheme.type.label, color = c.accent,
                    modifier = Modifier.press(label = "Sıfırla") { scope.launch { app.lyrics.resetOffset(song.id) } }.padding(vertical = 12.dp, horizontal = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        if (offset != null) LyricsAppearance(app)

        Txt(if (offset == null) "Şarkıcı ve şarkı adıyla ara" else "Sözler yanlış mı? Başkasını seç", AdtTheme.type.bodyStrong)
        if (song.durationSec > 0) Txt(
            "Bu şarkı ${formatMs(song.durationSec * 1000)}. Süresi uyanlar üstte.",
            AdtTheme.type.caption, Modifier.padding(top = 2.dp), color = c.muted,
        )
        Spacer(Modifier.height(10.dp))
        TextInput(
            query, { query = it }, "Şarkıcı ve şarkı", style = AdtTheme.type.body, onSubmit = { asked++ },
            trailing = { IconBtn(AdtIcons.Search, "Söz ara", { asked++ }, size = 40.dp, iconSize = 20.dp) },
        )
        Spacer(Modifier.height(8.dp))
        when (val r = results) {
            null -> Unit
            Load.Loading -> Box(Modifier.fillMaxWidth().height(96.dp)) { LoadingBlock() }
            is Load.Err -> Txt(r.message, AdtTheme.type.body, Modifier.padding(vertical = 16.dp), color = c.muted)
            is Load.Ok ->
                if (r.data.isEmpty()) Txt("Bu adla söz bulunamadı. Yalnızca şarkı adını yazmayı dene.", AdtTheme.type.body, Modifier.padding(vertical = 16.dp), color = c.muted)
                else r.data.take(12).forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().press(label = "Bu sözleri kullan") {
                            app.appScope.launch { app.lyrics.choose(song.id, o); app.toast("Sözler değişti") }
                            ui.dismiss()
                        }.padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Txt(o.title, AdtTheme.type.bodyStrong, maxLines = 1)
                            Txt(o.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                            if (o.durationSec > 0) Txt(
                                listOfNotNull(formatMs(o.durationSec * 1000), gapText(o.gapSec)).joinToString(" · "),
                                AdtTheme.type.caption, maxLines = 1,
                                color = if (o.gapSec != null && kotlin.math.abs(o.gapSec) <= Lrc.SAME_LENGTH_SEC) c.accent else c.muted,
                            )
                        }
                        Txt(
                            if (o.synced != null) "Akan söz" else "Düz metin", AdtTheme.type.caption,
                            Modifier.padding(start = 12.dp).clip(AdtTheme.smallShape).background(c.surface).padding(horizontal = 8.dp, vertical = 4.dp),
                            color = if (o.synced != null) c.accent else c.muted, maxLines = 1, align = TextAlign.Center,
                        )
                    }
                }
        }
        Spacer(Modifier.height(20.dp))
        if (offset == null) LyricsAppearance(app)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LyricsAppearance(app: com.alideniz.adtmusic.AppContainer) {
    // Görünüm, senkron olmayan sözlerde de erişilebilir.
    val chosen by app.settings.lyricsAnimation.flow.collectAsState()
    val size by app.settings.lyricsTextSize.flow.collectAsState()
    val apple = app.settings.playerStyle.flow.collectAsState().value == "apple"
    Pick(if (apple) LYRIC_ANIMATIONS.take(2) else LYRIC_ANIMATIONS, if (apple && chosen != "letters") "apple" else chosen, "Animasyon") { app.settings.lyricsAnimation.set(it) }
    Pick(LYRIC_SIZES, size, "Yazı boyutu") { app.settings.lyricsTextSize.set(it) }
    val translate by app.settings.lyricsTranslate.flow.collectAsState()
    Row(
        Modifier.fillMaxWidth().press(role = androidx.compose.ui.semantics.Role.Switch, label = "Türkçesini göster") { app.settings.lyricsTranslate.set(!translate) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Txt("Türkçesini göster", AdtTheme.type.bodyStrong)
            Txt("Yabancı sözlerin altında, küçük yazıyla", AdtTheme.type.caption, color = AdtTheme.colors.muted)
        }
        com.alideniz.adtmusic.ui.components.Toggle(translate, { app.settings.lyricsTranslate.set(it) })
    }
    Spacer(Modifier.height(14.dp))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> Pick(options: List<Pair<T, String>>, selected: T, title: String, onSelect: (T) -> Unit) {
    Txt(title, AdtTheme.type.bodyStrong)
    Spacer(Modifier.height(8.dp))
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { options.forEach { (value, label) -> com.alideniz.adtmusic.ui.components.Chip(label, value == selected, { onSelect(value) }) } }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun ShiftTile(amount: String, reason: String, modifier: Modifier, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Column(
        modifier.clip(premiumShape(16.dp)).background(c.surface).press(label = reason, onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(amount, AdtTheme.type.title, color = c.accent, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Txt(reason, AdtTheme.type.caption, maxLines = 2, align = TextAlign.Center)
    }
}
