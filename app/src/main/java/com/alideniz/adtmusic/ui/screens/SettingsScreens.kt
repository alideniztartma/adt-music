package com.alideniz.adtmusic.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateFloat
import com.alideniz.adtmusic.data.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.BuildConfig
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.playback.AudioEffects
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.AdtSlider
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.foldForSearch
import com.alideniz.adtmusic.ui.components.Toggle
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.formatBytes
import com.alideniz.adtmusic.util.formatMs
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen() {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val fx = app.effects
    val enabled by app.settings.eqEnabled.flow.collectAsState()
    val preset by app.settings.eqPreset.flow.collectAsState()
    val bands by fx.bands.collectAsState()
    val levels by fx.levels.collectAsState()
    val bass by app.settings.bassBoost.flow.collectAsState()
    val virt by app.settings.virtualizer.flow.collectAsState()
    val available by fx.available.collectAsState()
    val boostEq by app.settings.volumeBoost.flow.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Ekolayzer", "Sesi kulağına göre ayarla", onBack = { ui.back() }) {
            Toggle(enabled, { fx.setEnabled(it) }, Modifier.padding(end = 12.dp))
        }
        if (!available) {
            MessageBlock(
                "Ekolayzer hazır değil",
                "Bir şarkı çalmaya başladığında cihazının ses efektleri etkinleşir.",
                icon = AdtIcons.Equalizer,
            )
        }
        Group("Bantlar") {
            EqCurve(bands.map { it.centerHz }, levels, bands.firstOrNull()?.minMb ?: -1500, bands.firstOrNull()?.maxMb ?: 1500, enabled) { i, v -> fx.setBand(i, v) }
            Line()
            FlowRow(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AudioEffects.PRESETS.keys.forEach { name ->
                    Chip(name, name == preset, {
                        if (!enabled) fx.setEnabled(true)
                        fx.applyPreset(name)
                    })
                }
                if (preset == "Özel") Chip("Özel", true, {})
            }
            Line()
        }
        Group("Efektler") {
            EffectSlider("Bas güçlendirme", bass, enabled) { fx.setBass(it) }
            Line()
            EffectSlider("Sanal surround", virt, enabled) { fx.setVirtualizer(it) }
            Line()
            EffectSlider("Ses yükseltme", boostEq, true) { fx.setVolumeBoost(it) }
            Line()
        }
        Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
    }
}

/**
 * Ekolayzer eğrisi: noktaları (ya da üstündeki herhangi bir yeri) yukarı aşağı sürükleyerek ayarlanır.
 * [levels] ve sınırlar milibel; yazılar desibel.
 */
@Composable
private fun EqCurve(hz: List<Int>, levels: List<Int>, min: Int, max: Int, enabled: Boolean, onChange: (Int, Int) -> Unit) {
    if (hz.isEmpty()) return
    val c = AdtTheme.colors
    val n = hz.size
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val on by androidx.compose.runtime.rememberUpdatedState(enabled)
    // Ön ayar değişince eğri yeni şekline akar; sürüklerken gecikmez
    var dragging by remember { mutableStateOf(-1) }
    val shown = List(n) { i ->
        val target = (levels.getOrNull(i) ?: 0).toFloat()
        androidx.compose.animation.core.animateFloatAsState(
            target,
            if (dragging >= 0) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 300f),
            label = "bant",
        )
    }
    val line = if (enabled) c.accent else c.faint
    Column(Modifier.padding(horizontal = 8.dp).padding(top = 14.dp, bottom = 12.dp)) {
        Box(Modifier.fillMaxWidth().height(190.dp)) {
            androidx.compose.foundation.Canvas(
                Modifier.matchParentSize().pointerInput(n, min, max) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (!on) return@awaitEachGesture
                        val i = (down.position.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1)
                        fun set(y: Float) {
                            val f = 1f - (y / size.height).coerceIn(0f, 1f)
                            // Yarım desibellik adımlar; sıfıra yakınken sıfıra oturur
                            val v = (kotlin.math.round((min + f * (max - min)) / 50f) * 50).toInt()
                            change(i, if (kotlin.math.abs(v) <= 50) 0 else v)
                        }
                        down.consume(); dragging = i; set(down.position.y)
                        try {
                            while (true) {
                                val e = awaitPointerEvent()
                                val p = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!p.pressed) break
                                p.consume(); set(p.position.y)
                            }
                        } finally { dragging = -1 }
                    }
                },
            ) {
                val w = size.width / n
                fun y(v: Float) = size.height * (1f - (v - min) / (max - min).toFloat())
                val pts = List(n) { androidx.compose.ui.geometry.Offset(w * (it + 0.5f), y(shown[it].value)) }
                for (k in 0..4) {
                    val gy = size.height * k / 4f
                    drawLine(c.line, androidx.compose.ui.geometry.Offset(0f, gy), androidx.compose.ui.geometry.Offset(size.width, gy), if (k == 2) 2.dp.toPx() else 1.dp.toPx())
                }
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, pts[0].y); lineTo(pts[0].x, pts[0].y)
                    for (k in 1 until n) { val a = pts[k - 1]; val b = pts[k]; val m = (a.x + b.x) / 2; cubicTo(m, a.y, m, b.y, b.x, b.y) }
                    lineTo(size.width, pts.last().y)
                }
                val fill = androidx.compose.ui.graphics.Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(line.copy(alpha = 0.38f), line.copy(alpha = 0.03f))))
                drawPath(path, line, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                pts.forEachIndexed { i, p ->
                    drawCircle(line, (if (i == dragging) 11.dp else 7.dp).toPx(), p)
                    drawCircle(c.surface, (if (i == dragging) 5.dp else 3.dp).toPx(), p)
                }
            }
            // Ekran okuyucu her bandı ayrı bir sürgü olarak görür
            Row(Modifier.matchParentSize()) {
                hz.forEachIndexed { i, h ->
                    Box(Modifier.weight(1f).fillMaxHeight().semantics {
                        contentDescription = bandName(h)
                        progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo((levels.getOrNull(i) ?: 0) / 100f, min / 100f..max / 100f)
                        setProgress { v -> if (on) { change(i, (v * 100).toInt()); true } else false }
                    })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            hz.forEachIndexed { i, h ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val db = (levels.getOrNull(i) ?: 0) / 100f
                    Txt(if (db == 0f) "0" else "%+.1f".format(db).removeSuffix(",0").removeSuffix(".0"), AdtTheme.type.bodyStrong, color = if (i == dragging) c.accent else c.ink, maxLines = 1)
                    Txt(bandName(h), AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
            }
        }
    }
}

private fun bandName(hz: Int): String =
    if (hz >= 1000) { val k = hz / 1000f; if (k % 1f == 0f) "${k.toInt()} kHz" else "%.1f kHz".format(k) } else "$hz Hz"

@Composable
private fun EffectSlider(label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val c = AdtTheme.colors
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Txt(label, AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f))
            Txt("%${value / 10}", AdtTheme.type.caption, color = c.muted)
        }
        AdtSlider(value.toFloat(), { onChange(it.toInt()) }, range = 0f..1000f, enabled = enabled)
    }
}

@Composable
private fun DataUsageCard(mobile: Long, wifi: Long, onReset: () -> Unit) {
    val c = AdtTheme.colors
    val total = (mobile + wifi).coerceAtLeast(1)
    Column(
        Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("BU AYKİ VERİ KULLANIMI", AdtTheme.type.label, color = c.accent, modifier = Modifier.weight(1f))
            Txt("SIFIRLA", AdtTheme.type.label, color = c.faint, modifier = Modifier.press(label = "Sıfırla", onClick = onReset).padding(4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Column(Modifier.weight(1f)) {
                Txt("MOBİL", AdtTheme.type.label, color = c.muted)
                Txt(com.alideniz.adtmusic.playback.DataUsage.format(mobile), AdtTheme.type.headline)
            }
            Column(Modifier.weight(1f)) {
                Txt("WI-FI", AdtTheme.type.label, color = c.muted)
                Txt(com.alideniz.adtmusic.playback.DataUsage.format(wifi), AdtTheme.type.headline)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(6.dp).clip(AdtTheme.smallShape).background(c.line)) {
            val f = mobile.toFloat() / total
            if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(c.accent))
            if (f < 1f) Box(Modifier.weight(1f - f).fillMaxHeight().background(c.ink))
        }
        Spacer(Modifier.height(6.dp))
        Txt("Akış ve indirmeler dahil. Ay başında kendiliğinden sıfırlanır.", AdtTheme.type.caption, color = c.muted)
    }
}

/** YouTube bağlantı durumu: sınırlama varsa ne zaman biteceği ve elle yeniden bağlanma. */
@Composable
private fun ConnectionCard() {
    val app = androidx.compose.ui.platform.LocalContext.current.container
    val c = AdtTheme.colors
    val g by app.guard.state.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(g.limitedUntil) {
        while (System.currentTimeMillis() < g.limitedUntil) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }
        now = System.currentTimeMillis()
    }
    val limited = now < g.limitedUntil
    Column(
        Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (limited) c.accent else Color(0xFF18B36B)))
            Spacer(Modifier.width(10.dp))
            Txt(
                if (limited) "YouTube geçici olarak sınırladı" else "YouTube bağlantısı normal",
                AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        val left = ((g.limitedUntil - now) / 1000).coerceAtLeast(0)
        Txt(
            if (limited) "Arka plan istekleri durduruldu. Yaklaşık ${left / 60} dk ${left % 60} sn sonra kendiliğinden yeniden denenecek."
            else "Uygulama istekleri az tutar ve aynı oturumu kullanır; sınırlama görülürse kendiliğinden geri çekilir.",
            AdtTheme.type.caption, color = c.muted,
        )
        g.lastError?.let {
            Spacer(Modifier.height(4.dp))
            Txt("Son sorun: $it", AdtTheme.type.caption, color = c.faint)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn(
                "Yeniden bağlan",
                {
                    app.youtube.resetSession()
                    app.toast("Yeni YouTube oturumu açıldı")
                },
                style = BtnStyle.OUTLINE, height = 40.dp,
            )
        }
    }
}

/** Oynatıcı tarzı seçimi: her oynatıcının küçük önizlemesiyle, yana kaydırmalı. */
@Composable
private fun PlayerStylePicker(selected: String, onSelect: (String) -> Unit) {
    PlayerStyleGallery(selected, onSelect)
}

private val ACCENTS = listOf(
    0xFFFF5A1F.toInt(), 0xFFE5383B.toInt(), 0xFFFF4D8D.toInt(), 0xFF8A5CFF.toInt(),
    0xFF2F6BFF.toInt(), 0xFF00A6A6.toInt(), 0xFF18B36B.toInt(), 0xFFFFB400.toInt(),
)

private val COUNTRIES = listOf(
    "TR" to "Türkiye", "US" to "ABD", "GB" to "İngiltere", "DE" to "Almanya", "FR" to "Fransa",
    "NL" to "Hollanda", "AZ" to "Azerbaycan", "KR" to "Kore", "JP" to "Japonya", "BR" to "Brezilya",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val s = app.settings
    val scope = rememberCoroutineScope()

    val theme by s.theme.flow.collectAsState()
    val pureBlack by s.pureBlack.flow.collectAsState()
    val dynamic by s.dynamicColor.flow.collectAsState()
    val accentInt by s.accentColor.flow.collectAsState()
    val corner by s.cornerStyle.flow.collectAsState()
    val fontScale by s.fontScale.flow.collectAsState()
    val playerBg by s.playerBackground.flow.collectAsState()
    val miniProgress by s.miniPlayerProgress.flow.collectAsState()
    val startTab by s.startTab.flow.collectAsState()
    val showRecent by s.homeShowRecent.flow.collectAsState()
    val showFollowed by s.homeShowFollowed.flow.collectAsState()
    val showTrending by s.homeShowTrending.flow.collectAsState()
    val showAlbums by s.homeShowAlbums.flow.collectAsState()
    val country by s.contentCountry.flow.collectAsState()
    val lyricsAnim by s.lyricsAnimation.flow.collectAsState()
    val lyricsAlign by s.lyricsAlign.flow.collectAsState()
    val lyricsSize by s.lyricsTextSize.flow.collectAsState()
    val keepScreen by s.keepScreenOnLyrics.flow.collectAsState()
    val highRefresh by s.highRefreshRate.flow.collectAsState()
    val frameRate by s.frameRate.flow.collectAsState()
    val crossfade by s.crossfadeSec.flow.collectAsState()
    val normalize by s.normalizeVolume.flow.collectAsState()
    val deskDim by s.deskDim.flow.collectAsState()
    val headset by s.headsetGestures.flow.collectAsState()
    val autoUpdate by s.autoUpdateCheck.flow.collectAsState()
    val showFps by s.showFps.flow.collectAsState()
    val visualizer by s.visualizerStyle.flow.collectAsState()
    val coverAnim by s.coverAnimation.flow.collectAsState()
    val liveCover by s.liveCover.flow.collectAsState()
    val liveWifi by s.liveCoverWifi.flow.collectAsState()
    val releaseNotify by s.releaseNotifications.flow.collectAsState()
    val weeklyNotify by s.weeklyNotification.flow.collectAsState()
    val mobileQuality by s.mobileQuality.flow.collectAsState()
    val usage by app.dataUsage.usage.collectAsState()
    val btAuto by s.btAutoPlay.flow.collectAsState()
    val iconFollows by s.iconFollowsAccent.flow.collectAsState()
    val playerStyle by s.playerStyle.flow.collectAsState()
    val coverSize by s.coverSize.flow.collectAsState()
    val lyricsPlacement by s.lyricsPlacement.flow.collectAsState()
    val volumeBar by s.playerVolumeBar.flow.collectAsState()
    val lyricsWeight by s.lyricsWeight.flow.collectAsState()
    val lyricsSpacing by s.lyricsSpacing.flow.collectAsState()
    val lyricsUpper by s.lyricsUppercase.flow.collectAsState()
    val lyricsHighlight by s.lyricsHighlight.flow.collectAsState()
    val lyricsBlur by s.lyricsBlur.flow.collectAsState()
    val lyricsTranslate by s.lyricsTranslate.flow.collectAsState()
    val btPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { s.btAutoPlay.set(true); app.toast("Bluetooth bağlanınca müzik kendiliğinden başlayacak") }
        else app.toast("Bluetooth izni olmadan bağlantı algılanamaz")
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var pendingVisualizer by remember { mutableStateOf<String?>(null) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val want = pendingVisualizer
        pendingVisualizer = null
        if (granted && want != null) s.visualizerStyle.set(want)
        else if (!granted) app.toast("Görselleştirici için ses izni gerekli (yalnızca çalan müziği okur)")
    }
    val reduceMotion by s.reduceMotion.flow.collectAsState()
    val haptics by s.haptics.flow.collectAsState()
    val quality by s.audioQuality.flow.collectAsState()
    val dataSaver by s.mobileDataSaver.flow.collectAsState()
    val preload by s.preloadNext.flow.collectAsState()
    val autoplay by s.autoplay.flow.collectAsState()
    val skipSilence by s.skipSilence.flow.collectAsState()
    val pauseOnDisconnect by s.pauseOnDisconnect.flow.collectAsState()
    val resume by s.resumeOnStart.flow.collectAsState()
    val boost by s.volumeBoost.flow.collectAsState()
    val cacheMb by s.cacheSizeMb.flow.collectAsState()
    val wifiOnly by s.downloadWifiOnly.flow.collectAsState()
    val autoDl by s.autoDownloadLiked.flow.collectAsState()
    val saveSearch by s.saveSearchHistory.flow.collectAsState()
    val suggestions by s.searchSuggestions.flow.collectAsState()
    val pauseHistory by s.pauseHistory.flow.collectAsState()
    val sleep by app.sleepTimer.remaining.collectAsState()
    val player by app.player.state.collectAsState()
    var cacheUsed by remember { mutableLongStateOf(app.media.playerCacheBytes()) }
    var version by remember { mutableIntStateOf(0) }
    val adminUser by app.account.user.collectAsState()
    val canManage by androidx.compose.runtime.produceState(false, adminUser?.uid) {
        value = false
        if (adminUser != null) value = app.social.canManageProfiles()
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.appScope.launch { // sayfadan çıkılsa da yarım kalmasın
            runCatching {
                val json = Backup.export(app, full = true)
                withContext(Dispatchers.IO) {
                    // "wt": var olan bir dosyanın üstüne yazılırsa sonunda eski yedekten artık kalmasın
                    val out = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull() ?: context.contentResolver.openOutputStream(uri)
                    (out ?: error("Dosya açılamadı")).use { it.write(json.toByteArray()) }
                }
            }.onSuccess { app.toast("Yedek kaydedildi") }.onFailure { app.toast("Yedek kaydedilemedi") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.appScope.launch { // sayfadan çıkılsa da yarım kalmasın
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                } ?: error("Dosya okunamadı")
                Backup.import(app, text)
            }.onSuccess { r ->
                app.toast(r.message())
                r.settings?.let { saved ->
                    ui.show(
                        SheetSpec.Confirm(
                            "Ayarların da gelsin mi?",
                            "Yedekte tema, oynatıcı ve ses ayarların da var. Getirirsen şimdiki ayarlarının yerine geçer.",
                            "Ayarları getir",
                        ) {
                            app.settings.restore(saved)
                            app.downloads.setWifiOnly(app.settings.downloadWifiOnly.value)
                            app.toast("Ayarların geri geldi")
                        }
                    )
                }
            }.onFailure { app.toast("Bu dosya bir ADT Music yedeği değil") }
        }
    }

    // Ayarlar iki katlı: önce kategori listesi, dokununca o kategorinin ayarları (geri tuşu listeye döner)
    var sec by rememberSaveable { mutableStateOf(SettingsSection.consume()) }
    BackHandler(enabled = sec != null) { sec = null }
    val current = SETTINGS_SECTIONS.firstOrNull { it.key == sec }
    androidx.compose.runtime.key(sec) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(
            current?.title ?: "Ayarlar",
            current?.subtitle ?: "Uygulamayı kendine göre ayarla",
            onBack = { if (sec != null) sec = null else ui.back() },
        )

        if (sec == null) {
            // ------------------------------------------------------------ kategori listesi
            if (app.account.available) {
                val account by app.account.user.collectAsState()
                val me by app.social.shown.collectAsState()
                AccountCard(
                    account?.name?.ifBlank { null } ?: if (account != null) "Hesabın" else "Misafir",
                    if (account != null) "Hesap, yedek ve şifre" else "Profil, arkadaşlar ve yedek için hesap aç",
                    guest = account == null, avatar = me?.avatar,
                ) { ui.navigate(if (account != null) Routes.account() else Routes.PROFILE) }
            }
            if (canManage) Group("Yönetici") {
                NavRow("Uygulamanın kullanımı", "Anonim kullanım istatistikleri") { ui.navigate(Routes.USAGE) }
                NavRow("Profil rozetleri", "Mavi tik ve özel unvan yönetimi") { ui.navigate(Routes.FRIENDS) }
            }
            var find by rememberSaveable { mutableStateOf("") }
            com.alideniz.adtmusic.ui.components.TextInput(
                value = find, onValueChange = { find = it }, placeholder = "Ayarlarda ara", style = AdtTheme.type.bodyStrong,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 6.dp),
                leading = { AdtIcon(AdtIcons.Search, null, tint = c.muted, size = 18.dp) },
                trailing = { if (find.isNotEmpty()) com.alideniz.adtmusic.ui.components.IconBtn(AdtIcons.Close, "Temizle", { find = "" }, size = 36.dp, iconSize = 18.dp) },
            )
            val words = remember(find) { com.alideniz.adtmusic.ui.components.queryWords(find) }
            if (words.isEmpty()) SETTINGS_CLUSTERS.forEach { (label, keys) ->
                SectionCluster(label, SETTINGS_SECTIONS.filter { it.key in keys }) { sec = it }
            } else {
                val hits = remember(words) { searchSettings(words) }
                if (hits.isEmpty()) MessageBlock("Bulunamadı", "Başka bir sözcük dene, ör. \"kalite\" ya da \"köşe\".", icon = AdtIcons.Search)
                else {
                    Spacer(Modifier.height(16.dp))
                    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface)) {
                        hits.forEach { (key, title) -> NavRow(title, SETTINGS_SECTIONS.first { it.key == key }.title) { sec = key } }
                    }
                }
            }
        }

        if (sec == "gorunum") {
            // ------------------------------------------------------------ görünüm
            Group("Tema") {
                Choice("Tema", listOf("system" to "Sistem", "light" to "Açık", "dark" to "Koyu", "love" to "Love"), theme) { s.theme.set(it) }
                val loveAuto by s.loveAuto.flow.collectAsState()
                SwitchRow(
                    "Sevgilinle dinlerken Love",
                    "Arkadaş sayfasındaki ⋯ menüsünden sevgilin olarak işaretlediğin kişiyle birlikte dinlerken uygulama Love temasına geçer, bitince geri döner.",
                    loveAuto,
                ) { s.loveAuto.set(it) }
                val loveHearts by s.loveHearts.flow.collectAsState()
                SwitchRow(
                    "Love'da kalpler",
                    "Love teması açıkken ekranın altından arada birkaç kalp süzülür, bir şarkıyı beğenince kalpler fışkırır. Dokunmaları engellemez; \"Animasyonları azalt\" açıksa süzülme durur.",
                    loveHearts,
                ) { s.loveHearts.set(it) }
                SwitchRow("Saf siyah (AMOLED)", "Koyu temada tam siyah zemin; OLED ekranda pil tasarrufu.", pureBlack) { s.pureBlack.set(it) }
                SwitchRow("Renkleri kapaktan al", "Vurgu rengi çalan şarkının kapağına göre değişir.", dynamic) { s.dynamicColor.set(it) }
            }
            Group("Renkler") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Txt(if (dynamic) "Kapak rengi yoksa kullanılacak renk" else "Vurgu rengi", AdtTheme.type.bodyStrong)
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ACCENTS.forEach { col ->
                            val selected = col == accentInt
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(col))
                                    .border(if (selected) 3.dp else 0.dp, c.ink, CircleShape)
                                    .press(label = "Renk") { s.accentColor.set(col) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) AdtIcon(AdtIcons.Check, null, tint = Color.White, size = 18.dp)
                            }
                        }
                    }
                }
                SwitchRow(
                    "Uygulama simgesi vurgu rengini izlesin",
                    "Simgedeki daire seçtiğin renge bürünür. Değişiklik uygulamadan çıkınca görünür; başlatıcı simgeyi birkaç saniye içinde yeniler.",
                    iconFollows,
                ) { s.iconFollowsAccent.set(it) }
            }
            Group("Düzen") {
                Choice("Köşeler", listOf("sharp" to "Keskin", "soft" to "Yumuşak", "round" to "Yuvarlak"), corner) { s.cornerStyle.set(it) }
                Choice("Yazı boyutu", listOf(0.9f to "Küçük", 1f to "Normal", 1.1f to "Büyük", 1.2f to "Çok büyük"), fontScale) { s.fontScale.set(it) }
                Choice("Açılış sayfası", listOf(Routes.HOME to "Ana sayfa", Routes.SEARCH to "Ara", Routes.LIBRARY to "Kütüphane"), startTab) { s.startTab.set(it) }
            }

                // ------------------------------------------------------------ uygulamayı açmadan
            Group("Uygulamayı açmadan") {
                NavRow("Ana ekrana widget ekle", "Çalan şarkı ve düğmeler ana ekranında") { com.alideniz.adtmusic.playback.PlayTile.offerWidget(context) }
                if (android.os.Build.VERSION.SDK_INT >= 33) NavRow("Hızlı ayarlara düğme ekle", "Ekranı yukarıdan indir, tek dokunuşla çal ya da durdur") { com.alideniz.adtmusic.playback.PlayTile.offer(context) }
            }

                // ------------------------------------------------------------ ana sayfa
            Group("Ana sayfa") {
                SwitchRow("Tekrar dinle", null, showRecent) { s.homeShowRecent.set(it) }
                SwitchRow("Takip ettiklerinden", null, showFollowed) { s.homeShowFollowed.set(it) }
                SwitchRow("Trendler", null, showTrending) { s.homeShowTrending.set(it) }
                SwitchRow("Albümler", null, showAlbums) { s.homeShowAlbums.set(it) }
                Choice("İçerik ülkesi (trendler)", COUNTRIES, country) {
                    app.setCountry(it)
                    app.toast("Ana sayfayı yenileyince geçerli olur")
                }
            }

        }
        if (sec == "oynatici") {
            // ------------------------------------------------------------ oynatıcı düzeni
            Group("Oynatıcı") {
                PlayerStylePicker(playerStyle) { s.playerStyle.set(it) }
                Choice("Oynatıcı arka planı", listOf("tint" to "Renkli", "mesh" to "Hareketli renk", "blur" to "Bulanık kapak", "plain" to "Düz"), playerBg) { s.playerBackground.set(it) }
                SwitchRow("Mini oynatıcıda ilerleme çizgisi", null, miniProgress) { s.miniPlayerProgress.set(it) }
                Choice(
                    "Kapak",
                    listOf("large" to "Büyük", "medium" to "Orta", "small" to "Küçük", "none" to "Kapaksız"),
                    coverSize,
                ) { s.coverSize.set(it) }
                Note(
                    "Kapaksız modda şarkı adı dev yazıyla ekranı kaplar.",
                )
                Choice(
                    "Sözler nerede görünsün",
                    listOf("button" to "Düğmeyle", "preview" to "Kapağın altında", "auto" to "Otomatik aç"),
                    lyricsPlacement,
                ) { s.lyricsPlacement.set(it) }
                SwitchRow("Ses çubuğu", "Oynatıcıda cihaz sesini ayarlayan çubuk (Apple Music tarzında).", volumeBar) { s.playerVolumeBar.set(it) }

                PlayerStyleOptions(playerStyle)
            }

                // ------------------------------------------------------------ oynatıcı görselleri
            Group("Oynatıcı görselleri") {
                Choice(
                    "Kapak animasyonu",
                    listOf("off" to "Kapalı", "breathe" to "Nefes", "beat" to "Ritme göre"),
                    coverAnim,
                ) { s.coverAnimation.set(it) }
                Choice(
                    "Hareketli kapak",
                    listOf("off" to "Kapalı", "cover" to "Kapakta", "back" to "Arka planda"),
                    liveCover,
                ) { s.liveCover.set(it) }
                Note(
                    "Resmî klibi olan şarkılarda klipten kısa, sessiz bir bölüm döner. Klibi olmayan şarkıda kapak olduğu gibi kalır. " +
                        "Her yeni şarkıda yaklaşık 1 MB indirir; pil tasarrufunda, pil %15'in altındayken ve sözler açıkken durur.",
                )
                if (liveCover != "off") {
                    SwitchRow("Hareketli kapağı yalnız Wi-Fi'da indir", "Daha önce inmiş olanlar mobil veride de oynar.", liveWifi) { s.liveCoverWifi.set(it) }
                }
                Choice(
                    "Ses görselleştirici",
                    listOf("off" to "Kapalı", "bars" to "Çubuklar", "wave" to "Dalga"),
                    visualizer,
                ) { style ->
                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                        ctx, android.Manifest.permission.RECORD_AUDIO,
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (style == "off" || granted) s.visualizerStyle.set(style)
                    else { pendingVisualizer = style; micPermission.launch(android.Manifest.permission.RECORD_AUDIO) }
                }
                Note(
                    "Görselleştirici ve ritim animasyonu, Android'in ses analiz aracını kullanır; bu yüzden ses izni ister. Mikrofon dinlenmez, yalnızca çalan müzik okunur.",
                )
            }

        }
        if (sec == "sozler") {
            // ------------------------------------------------------------ sözler
            Group("Sözler") {
                Choice(
                    "Animasyon",
                    LYRIC_ANIMATIONS,
                    lyricsAnim,
                ) { s.lyricsAnimation.set(it) }
                LyricsPreview(lyricsAnim, lyricsAlign)
                Choice("Hizalama", listOf("start" to "Sola", "center" to "Ortala"), lyricsAlign) { s.lyricsAlign.set(it) }
                Choice("Yazı boyutu", LYRIC_SIZES, lyricsSize) { s.lyricsTextSize.set(it) }
                Choice("Kalınlık", listOf("medium" to "İnce", "bold" to "Kalın", "extrabold" to "Çok kalın"), lyricsWeight) { s.lyricsWeight.set(it) }
                Choice("Satır aralığı", listOf("tight" to "Sıkı", "normal" to "Normal", "wide" to "Geniş"), lyricsSpacing) { s.lyricsSpacing.set(it) }
                Choice("Çalan satırın rengi", listOf("accent" to "Vurgu rengi", "ink" to "Yazı rengi"), lyricsHighlight) { s.lyricsHighlight.set(it) }
                SwitchRow("Sözlerin Türkçesi", "Yabancı şarkılarda her satırın altında küçük yazıyla durur. Google Çeviri kullanır, yalnız söz metni gönderilir.", lyricsTranslate) { s.lyricsTranslate.set(it) }
                SwitchRow("BÜYÜK HARF", "Sözleri büyük harfle gösterir.", lyricsUpper) { s.lyricsUppercase.set(it) }
                SwitchRow("Uzak satırları bulanıklaştır", "Çalan satıra odaklanır (Android 12 ve üstü).", lyricsBlur) { s.lyricsBlur.set(it) }
                SwitchRow("Sözler açıkken ekran kapanmasın", null, keepScreen) { s.keepScreenOnLyrics.set(it) }
            }

        }
        if (sec == "animasyon") {
            // ------------------------------------------------------------ akıcılık
            Group("Akıcılık") {
                Choice(
                    "Kare hızı",
                    listOf("high" to "Yüksek (en yüksek, ör. 144 Hz)", "low" to "Düşük (60 Hz, pil dostu)"),
                    frameRate,
                ) { s.frameRate.set(it) }
                Note(
                    "Yüksekte tüm arayüz ve animasyonlar ekranın en yüksek hızında çizilir.",
                )
                SwitchRow("Hız göstergesi", "Köşede ekran yenileme hızını (Hz) ve kare sayısını (FPS) gösterir.", showFps) { s.showFps.set(it) }
                SwitchRow("Animasyonları azalt", "Geçişler sade ve kısa olur.", reduceMotion) { s.reduceMotion.set(it) }
                SwitchRow("Dokunma titreşimi", "Düğmelere basınca hafif titreşim.", haptics) { s.haptics.set(it) }

            }
            AnimationSettings()

        }
        if (sec == "calma") {
            // ------------------------------------------------------------ çalma
            Group("Çalma") {
                Choice("Wi-Fi'da ses kalitesi", listOf("high" to "Yüksek", "normal" to "Normal", "low" to "Tasarruf"), quality) { s.audioQuality.set(it) }
                Choice(
                    "Mobil veride ses kalitesi",
                    listOf("same" to "Wi-Fi ile aynı", "high" to "Yüksek", "normal" to "Normal", "low" to "Tasarruf"),
                    if (mobileQuality == "same" && dataSaver) "low" else mobileQuality,
                ) { s.mobileQuality.set(it); s.mobileDataSaver.set(false) }
                DataUsageCard(usage.mobileBytes, usage.wifiBytes) { app.dataUsage.reset(); app.toast("Sayaç sıfırlandı") }
                Line()
                ConnectionCard()
                Line()
                SwitchRow(
                    "Bluetooth bağlanınca çal",
                    "Kulaklık, hoparlör ya da araba bağlanınca kaldığın yerden başlar.",
                    btAuto,
                ) { on ->
                    if (!on) s.btAutoPlay.set(false)
                    else if (android.os.Build.VERSION.SDK_INT >= 31 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.BLUETOOTH_CONNECT) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) btPermission.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                    else s.btAutoPlay.set(true)
                }
                SwitchRow("Sıradaki şarkıyı önceden yükle", "Geçişte beklemezsin; biraz daha veri kullanır.", preload) { s.preloadNext.set(it) }
                SwitchRow("Otomatik oynatma", "Sıra bitince benzer şarkılarla radyo gibi devam eder.", autoplay) { s.autoplay.set(it) }
                val unwanted by app.notWanted.songs.collectAsState()
                NavRow("Önerilmeyen şarkılar", if (unwanted.isEmpty()) "Bir şarkının ⋯ menüsünden “Bir daha önerme” de" else "${unwanted.size} şarkı radyoda ve karışımlarda çıkmaz") { ui.show(SheetSpec.NotWanted) }
                Choice(
                    "Şarkılar arası geçiş",
                    listOf(0 to "Kapalı", 2 to "2 sn", 4 to "4 sn", 6 to "6 sn", 8 to "8 sn", 12 to "12 sn"),
                    crossfade,
                ) { s.crossfadeSec.set(it) }
                SwitchRow("Ses dengeleme", "Şarkılar arasındaki ses seviyesi farkını otomatik eşitler.", normalize) { s.normalizeVolume.set(it) }
                SwitchRow(
                    "Kulaklık hareketleri",
                    "Kulaklık tuşu: 1 dokunuş çal/duraklat · 2 dokunuş sonraki · 3 dokunuş önceki · basılı tut beğen",
                    headset,
                ) { s.headsetGestures.set(it) }
                SwitchRow("Sessiz kısımları atla", "Şarkı başı ve sonundaki sessizliği atlar.", skipSilence) { s.skipSilence.set(it) }
                SwitchRow("Kulaklık çıkınca durdur", "Kablo çekilince ya da Bluetooth kopunca müzik hoparlörden çalmaz.", pauseOnDisconnect) { s.pauseOnDisconnect.set(it) }
                SwitchRow("Kaldığın yerden devam", "Uygulama açılınca son sıranı hazırlar.", resume) { s.resumeOnStart.set(it) }
                NavRow(
                    "Hız ve ton",
                    "${"%.2f".format(player.speed)}x · ${kotlin.math.round(player.semitones).toInt().let { if (it > 0) "+$it" else "$it" }} yarım ton",
                ) { ui.show(SheetSpec.Speed) }
                NavRow("Ekolayzer", "Ön ayarlar, bantlar, bas") { ui.navigate(Routes.EQUALIZER) }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row {
                        Txt("Ses yükseltme", AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f))
                        Txt(if (boost == 0) "Kapalı" else "+${"%.1f".format(boost / 100f)} dB", AdtTheme.type.caption, color = c.muted)
                    }
                    AdtSlider(boost.toFloat(), { app.effects.setVolumeBoost(((it / 50).toInt()) * 50) }, range = 0f..1000f)
                    Txt("Sesi kısık şarkılar için. Yüksek değerler bozulmaya yol açabilir.", AdtTheme.type.caption, color = c.muted)
                }
                Line()
                NavRow(
                    "Uyku zamanlayıcısı",
                    when (val r = sleep) {
                        null -> "Kapalı"
                        -1L -> "Şarkı bitince"
                        else -> "Kalan ${formatMs(r ?: 0L)}"
                    },
                ) { ui.show(SheetSpec.SleepTimer) }
                Line()
                val wake by app.wake.plan.collectAsState()
                NavRow(
                    "Şarkıyla uyan",
                    wake?.takeIf { it.on }?.let { "${it.clock} · ${com.alideniz.adtmusic.core.WakePlan.daysText(it.days)}" } ?: "Kapalı",
                ) { ui.show(SheetSpec.Wake()) }
                Line()
                NavRow("Masa saati", "Büyük saat, çalan şarkı ve sözler") { com.alideniz.adtmusic.DeskClockActivity.open(context) }
                SwitchRow("Masa saati gece kısılsın", "22.00 ile 07.00 arasında ekran loşlaşır, dokununca açılır.", deskDim) { s.deskDim.set(it) }
            }

        }
        if (sec == "depolama") {
            // ------------------------------------------------------------ depolama
            Group("Depolama ve indirme") {
                Choice(
                    "Akıllı önbellek",
                    listOf(512 to "512 MB", 1024 to "1 GB", 2048 to "2 GB", 4096 to "4 GB"),
                    cacheMb,
                ) {
                    s.cacheSizeMb.set(it)
                    app.toast("Yeni boyut uygulama yeniden açılınca geçerli olur")
                }
                Note(
                    "Dinlediğin şarkılar önbelleğe alınır; yer dolunca en eski dinlenen silinir. Şu an: ${formatBytes(cacheUsed)}",
                )
                NavRow("Önbelleği temizle", "İndirmelerin silinmez") {
                    ui.show(SheetSpec.Confirm("Önbellek temizlensin mi?", "Önbelleğe alınan şarkılar silinir. İndirdiklerin kalır.", "Temizle") {
                        app.appScope.launch {
                            withContext(Dispatchers.IO) { app.media.clearPlayerCache() }
                            cacheUsed = app.media.playerCacheBytes()
                            app.toast("Önbellek temizlendi")
                        }
                    })
                }
                SwitchRow("Yalnızca Wi-Fi ile indir", "Mobil veriyi korur.", wifiOnly) { app.downloads.setWifiOnly(it) }
                SwitchRow("Beğenilenleri otomatik indir", "Kalbe dokunduğun şarkı internetsiz de çalar.", autoDl) { s.autoDownloadLiked.set(it) }
                NavRow("İndirilenler", formatBytes(app.media.downloadCacheBytes())) { ui.navigate(Routes.DOWNLOADS) }
            }

        }
        if (sec == "kutuphane") {
            // ------------------------------------------------------------ istatistik ve araçlar (kütüphaneden taşındı)
            Group("İstatistik ve araçlar") {
                NavRow("Dinleme istatistiklerin", "Sanatçılar, saatler, günler") { ui.navigate(Routes.STATS) }
                NavRow("Rozetler ve seri", "") { ui.navigate(Routes.BADGES) }
                NavRow("Spotify / YouTube listesi aktar", "Başka uygulamadaki listeni kütüphanene taşı") { ui.navigate(Routes.IMPORT) }
            }

                // ------------------------------------------------------------ yedekleme
            Group("Yedekleme") {
                NavRow("Kütüphaneyi yedekle", "Beğeniler, listeler, dinleme geçmişi ve ayarlar tek dosyada") {
                    exportLauncher.launch("adt-music-yedek.json")
                }
                NavRow("Yedekten geri yükle", "Kütüphanene eklenir, hiçbir şey silinmez") {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            }

        }
        if (sec == "bildirimler") {
            // ------------------------------------------------------------ bildirimler
            Group("Bildirimler") {
                SwitchRow("Yeni çıkanlar", "Takip ettiğin sanatçılar yeni şarkı paylaşınca haber verir.", releaseNotify) { s.releaseNotifications.set(it) }
                SwitchRow("Haftalık özet", "Pazar akşamları haftanın dinleme özetini gönderir.", weeklyNotify) { s.weeklyNotification.set(it) }
                if (app.account.available) {
                    val instant by s.instantAlways.flow.collectAsState()
                    var batteryOk by remember { mutableStateOf(com.alideniz.adtmusic.data.cloud.InstantService.batteryFree(context)) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            batteryOk = com.alideniz.adtmusic.data.cloud.InstantService.batteryFree(context)
                            kotlinx.coroutines.delay(1500)
                            app.player.awaitVisible()
                        }
                    }
                    val reachable = app.account.signedIn && app.push.hasFriends()
                    val fcm by app.fcm.active.collectAsState()
                    val service by s.instantService.flow.collectAsState()
                    SwitchRow(
                        "Bildirimler anında gelsin",
                        "Arkadaşının daveti, mesajı, önerisi, tepkisi ya da yarış sonucu birkaç saniyede gelir. " + when {
                            !reachable -> "Giriş yapıp ilk arkadaşını ekleyince başlar."
                            fcm || service -> "Uygulama kapalıyken de. Kapatırsan 15 dakikayı bulabilir."
                            else -> "Uygulama kapalıysa şimdilik en geç 15 dakikada."
                        },
                        instant,
                    ) { on ->
                        s.instantAlways.set(on)
                        app.appScope.launch { app.fcm.settingChanged() }
                        com.alideniz.adtmusic.data.cloud.InstantService.sync(context)
                    }
                    if (instant && reachable && !fcm) SwitchRow(
                        "Kapalıyken de anında",
                        "Uygulama arka planda sürekli bağlı kalır. Android bunun için sessiz bir bildirim gösterir, pil biraz daha fazla gider.",
                        service,
                    ) { on ->
                        s.instantService.set(on)
                        com.alideniz.adtmusic.data.cloud.InstantService.sync(context)
                    }
                    if (instant && reachable && !fcm && service) {
                        if (!batteryOk) NavRow(
                            "Pil kısıtlamasını kaldır",
                            "Bildirim yine de geç geliyorsa dene. Telefon bir kez soracak, \"İzin ver\"e dokun.",
                        ) { com.alideniz.adtmusic.data.cloud.InstantService.askBattery(context) }
                        NavRow("Duran bildirimi gizle", "Telefonun ayarı açılır; oradan kapat. Arkadaşlarından gelenler yine gelir.") {
                            com.alideniz.adtmusic.data.cloud.InstantService.openNoticeSettings(context)
                        }
                    }
                }
            }

        }
        if (sec == "gizlilik") {
            // ------------------------------------------------------------ gizlilik
            Group("Kullanım sayıları") {
                val usageOn by s.usageStats.flow.collectAsState()
                SwitchRow(
                    "Kullanım sayılarını gönder",
                    "Açılış, dinleme süresi, kullanılan özellikler ve hatalar isimsiz sayılır. Kapatınca gönderme hemen durur.",
                    usageOn,
                ) { s.usageStats.set(it) }
                Txt(
                    "Gidenler: o gün kullanıldı mı, açılış ve şarkı sayısı, dinleme dakikası, hangi özelliklerin açıldığı, hata sayısı, uygulama ve Android sürümü. " +
                        "Adın, e-postan, hesabın, dinlediğin şarkılar, aramaların, mesajların ve konumun gitmez. Herkesin sayısı tek bir toplamda birleşir; hangisinin senden geldiği saklanmaz.",
                    AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            Group("Gizlilik") {
                SwitchRow("Arama geçmişini kaydet", null, saveSearch) { s.saveSearchHistory.set(it) }
                SwitchRow("Arama önerileri", "Yazarken öneri göster.", suggestions) { s.searchSuggestions.set(it) }
                SwitchRow(
                    "Gizli mod",
                    "Açıkken dinlediklerin ve aramaların geçmişe, Wrapped'e, istatistiklere ve önerilere yazılmaz. Kütüphane'nin üstünden de açıp kapatabilirsin.",
                    pauseHistory,
                ) { s.pauseHistory.set(it) }
                NavRow("Arama geçmişini temizle", "") { scope.launch { app.dao.clearSearches(); app.toast("Arama geçmişi silindi") } }
                NavRow("Dinleme geçmişini temizle", "Wrapped ve istatistikler de sıfırlanır") {
                    ui.show(SheetSpec.Confirm("Geçmiş silinsin mi?", "Dinleme geçmişin, Wrapped ve istatistiklerin sıfırlanır.", "Sil") {
                        app.appScope.launch { app.dao.clearHistoryAndStats(); com.alideniz.adtmusic.data.cloud.HistorySync.markCleared(app) }
                    })
                }
                Txt(
                    if (app.account.signedIn)
                        "ADT Music reklam ya da reklam takipçisi içermez. Hesabınla giriş yaptığın için kütüphane yedeğin, profilin, arkadaşlıkların, mesajların ve Mixtape özetin bulutta (Firebase) tutulur; dinleme geçmişin de öbür cihazlarınla eşitlensin diye orada saklanır."
                    else
                        "ADT Music reklam ya da reklam takipçisi içermez. Misafir olarak kullandığın için kütüphanen, geçmişin ve aramaların yalnızca bu cihazda saklanır.",
                    AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

        }
        if (sec == "hakkinda") {
            // ------------------------------------------------------------ güncelleme
            Group("Güncelleme") {
                SwitchRow("Güncellemeleri otomatik denetle", "Yeni sürüm çıkınca açılışta haber verir.", autoUpdate) { s.autoUpdateCheck.set(it) }
                NavRow("Şimdi denetle", "Kurulu derleme: ${app.updater.currentBuild}") {
                    scope.launch {
                        val r = runCatching { app.updater.check(force = true) }
                        when {
                            r.isFailure -> app.toast("Denetlenemedi: " + com.alideniz.adtmusic.util.friendlyError(r.exceptionOrNull()!!))
                            r.getOrNull() != null -> ui.show(SheetSpec.Update)
                            else -> app.toast("Uygulaman güncel")
                        }
                    }
                }
            }

                // ------------------------------------------------------------ hakkında
            Group("Hakkında") {
                NavRow("Sürüm", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") { version++ }
                NavRow("Yeni neler var", "Son sürümlerde gelen kolaylıklar") { ui.show(SheetSpec.News) }
                NavRow("Bildirim ayarları", "Çalma kontrolleri için bildirim izni") {
                    val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                }
                NavRow("Kaynak kod", "github.com/alideniztartma/adt-music") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/alideniztartma/adt-music")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                NavRow("Sözler: LRCLIB", "Açık ve ücretsiz senkron söz veritabanı") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://lrclib.net")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                Txt(
                    "Bu proje YouTube, Google LLC veya bağlı kuruluşlarıyla ilişkili değildir ve onlar tarafından onaylanmamıştır. Eğitim ve kişisel kullanım amacıyla geliştirilmiştir. YouTube verilerine NewPipeExtractor ile erişilir.",
                    AdtTheme.type.caption, color = c.faint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                // Sayfa geliştiriciye özel: sayıları sunucu yalnızca onun hesabına verir. Bir kez açan telefonda satır kalır.
                if (canManage || version >= 5) NavRow("Uygulamanın kullanımı", "Yalnızca yöneticiler açabilir") { ui.navigate(Routes.USAGE) }
                if (version >= 5) {
                    Txt("♪ Ali Deniz için yapıldı.", AdtTheme.type.title, color = c.accent, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
        Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
    }
    }
}

// ================================================================== ayar kategorileri

/** Başka bir yerden Ayarlar'ın belli bir kategorisini açmak için (ör. bildirimden "bildirimler"). */
object SettingsSection {
    @Volatile var next: String? = null
    fun consume(): String? = next.also { next = null }?.takeIf { k -> SETTINGS_SECTIONS.any { it.key == k } }
}

private class SettingsCategory(val key: String, val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val SETTINGS_SECTIONS = listOf(
    SettingsCategory("gorunum", "Görünüm", "Tema, Love, renkler, yazı boyutu, ana sayfa", AdtIcons.Palette),
    SettingsCategory("oynatici", "Oynatıcı", "Stil, arka plan, kapak, görselleştirici", AdtIcons.Play),
    SettingsCategory("sozler", "Sözler", "Animasyon, yazı, hizalama", AdtIcons.Lyrics),
    SettingsCategory("animasyon", "Animasyon ve akıcılık", "Kare hızı, geçişler, efektler, titreşim", AdtIcons.Speed),
    SettingsCategory("calma", "Çalma ve ses", "Kalite, geçiş, ekolayzer, uyku ve alarm", AdtIcons.Equalizer),
    SettingsCategory("depolama", "İndirme ve depolama", "Önbellek, indirilenler, Wi-Fi", AdtIcons.Download),
    SettingsCategory("kutuphane", "Kütüphane ve yedek", "İstatistik, rozetler, liste aktar, yedekle", AdtIcons.Library),
    SettingsCategory("bildirimler", "Bildirimler", "Yeni çıkanlar, haftalık özet, arkadaşlar", AdtIcons.Comment),
    SettingsCategory("gizlilik", "Gizlilik", "Geçmiş, gizli mod, kullanım sayıları", AdtIcons.Incognito),
    SettingsCategory("hakkinda", "Güncelleme ve hakkında", "Sürüm, güncelleme, kaynak kod", AdtIcons.Info),
)

/** Aramada bulunabilen ayarlar: bölüm ve başlık. Yeni ayar eklenince buraya da yaz (test denetler). */
internal val SETTINGS_INDEX = listOf(
    "gorunum" to "Tema",
    "gorunum" to "Sevgilinle dinlerken Love",
    "gorunum" to "Love'da kalpler",
    "gorunum" to "Saf siyah (AMOLED)",
    "gorunum" to "Renkleri kapaktan al",
    "gorunum" to "Uygulama simgesi vurgu rengini izlesin",
    "gorunum" to "Köşeler",
    "gorunum" to "Yazı boyutu",
    "gorunum" to "Açılış sayfası",
    "gorunum" to "Ana ekrana widget ekle",
    "gorunum" to "Hızlı ayarlara düğme ekle",
    "gorunum" to "Tekrar dinle",
    "gorunum" to "Takip ettiklerinden",
    "gorunum" to "Trendler",
    "gorunum" to "Albümler",
    "gorunum" to "İçerik ülkesi (trendler)",
    "oynatici" to "Oynatıcı arka planı",
    "oynatici" to "Mini oynatıcıda ilerleme çizgisi",
    "oynatici" to "Kapak boyutu",
    "oynatici" to "Sözler nerede görünsün",
    "oynatici" to "Ses çubuğu",
    "oynatici" to "Kapak animasyonu",
    "oynatici" to "Hareketli kapak",
    "oynatici" to "Hareketli kapağı yalnız Wi-Fi'da indir",
    "oynatici" to "Ses görselleştirici",
    "sozler" to "Söz animasyonu",
    "sozler" to "Hizalama",
    "sozler" to "Söz yazı boyutu",
    "sozler" to "Kalınlık",
    "sozler" to "Satır aralığı",
    "sozler" to "Çalan satırın rengi",
    "sozler" to "Sözlerin Türkçesi",
    "sozler" to "BÜYÜK HARF",
    "sozler" to "Uzak satırları bulanıklaştır",
    "sozler" to "Sözler açıkken ekran kapanmasın",
    "animasyon" to "Kare hızı",
    "animasyon" to "Hız göstergesi",
    "animasyon" to "Animasyonları azalt",
    "animasyon" to "Dokunma titreşimi",
    "calma" to "Wi-Fi'da ses kalitesi",
    "calma" to "Mobil veride ses kalitesi",
    "calma" to "Bluetooth bağlanınca çal",
    "calma" to "Sıradaki şarkıyı önceden yükle",
    "calma" to "Otomatik oynatma",
    "calma" to "Önerilmeyen şarkılar",
    "calma" to "Şarkılar arası geçiş",
    "calma" to "Ses dengeleme",
    "calma" to "Kulaklık hareketleri",
    "calma" to "Sessiz kısımları atla",
    "calma" to "Kulaklık çıkınca durdur",
    "calma" to "Kaldığın yerden devam",
    "calma" to "Hız ve ton",
    "calma" to "Ekolayzer",
    "calma" to "Uyku zamanlayıcısı",
    "calma" to "Şarkıyla uyan",
    "calma" to "Masa saati",
    "calma" to "Masa saati gece kısılsın",
    "depolama" to "Akıllı önbellek",
    "depolama" to "Önbelleği temizle",
    "depolama" to "Yalnızca Wi-Fi ile indir",
    "depolama" to "Beğenilenleri otomatik indir",
    "depolama" to "İndirilenler",
    "kutuphane" to "Dinleme istatistiklerin",
    "kutuphane" to "Rozetler ve seri",
    "kutuphane" to "Spotify / YouTube listesi aktar",
    "kutuphane" to "Kütüphaneyi yedekle",
    "kutuphane" to "Yedekten geri yükle",
    "bildirimler" to "Yeni çıkanlar",
    "bildirimler" to "Haftalık özet",
    "bildirimler" to "Bildirimler anında gelsin",
    "gizlilik" to "Kullanım sayılarını gönder",
    "gizlilik" to "Arama geçmişini kaydet",
    "gizlilik" to "Arama önerileri",
    "gizlilik" to "Gizli mod",
    "gizlilik" to "Arama geçmişini temizle",
    "gizlilik" to "Dinleme geçmişini temizle",
    "hakkinda" to "Güncellemeleri otomatik denetle",
    "hakkinda" to "Şimdi denetle",
    "hakkinda" to "Sürüm",
    "hakkinda" to "Yeni neler var",
    "hakkinda" to "Bildirim ayarları",
    "hakkinda" to "Kaynak kod",
    "hakkinda" to "Sözler: LRCLIB",
    "oynatici" to "Beğenince",
    "oynatici" to "Uzun adlar kaysın",
    "animasyon" to "Animasyon hızı",
    "animasyon" to "Sayfa geçişi",
    "animasyon" to "Oynatıcı açılışı",
    "animasyon" to "Şarkı değişince kapak",
    "animasyon" to "Düğmeye basınca",
    "animasyon" to "Arka plan hareketi",
    "animasyon" to "Alt menüde yazılar",
    "gorunum" to "Vurgu rengi",
    "oynatici" to "Oynatıcı stili",
    "calma" to "Veri kullanımı",
    "calma" to "YouTube bağlantısı",
    "calma" to "Ses yükseltme",
    "animasyon" to "Efektler (kar, yıldız, kalp)",
)

/** Önce başlığı tutan ayarlar; hiçbiri tutmazsa bölümün adı ve açıklamasıyla bulunanlar. */
internal fun searchSettings(words: List<String>): List<Pair<String, String>> {
    if (words.isEmpty()) return emptyList()
    val fold = ::foldForSearch
    val byTitle = SETTINGS_INDEX.filter { (_, title) -> fold(title).let { h -> words.all { it in h } } }
    if (byTitle.isNotEmpty()) return byTitle.take(12)
    return SETTINGS_INDEX.filter { (key, title) ->
        val sec = SETTINGS_SECTIONS.first { it.key == key }
        fold("$title ${sec.title} ${sec.subtitle}").let { h -> words.all { it in h } }
    }.take(12)
}

private val SETTINGS_CLUSTERS = listOf(
    "GÖRÜNÜM" to listOf("gorunum", "oynatici", "sozler", "animasyon"),
    "DİNLEME" to listOf("calma", "depolama", "kutuphane"),
    "UYGULAMA" to listOf("bildirimler", "gizlilik", "hakkinda"),
)

/** Üstte hesap kartı: profil resmi ve ad; misafirken hesap simgesi. */
@Composable
private fun AccountCard(title: String, subtitle: String, guest: Boolean, avatar: String?, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Row(
        Modifier.padding(horizontal = 16.dp).padding(top = 8.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface)
            .press(label = "Hesap", onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (guest) Box(Modifier.size(48.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            AdtIcon(AdtIcons.Account, null, tint = c.accent, size = 26.dp)
        } else UserAvatar(title, avatar, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, AdtTheme.type.title, maxLines = 1)
            Txt(subtitle, AdtTheme.type.caption, color = c.muted, maxLines = 2)
        }
        AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
    }
}

/** Kategoriler: küçük başlık ve altında yuvarlak köşeli bir kart içinde satırlar. */
@Composable
private fun SectionCluster(label: String, items: List<SettingsCategory>, onOpen: (String) -> Unit) {
    val c = AdtTheme.colors
    Txt(label, AdtTheme.type.label, color = c.accent, modifier = Modifier.padding(start = 28.dp, end = 20.dp, top = 22.dp, bottom = 8.dp))
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface)) {
        items.forEachIndexed { i, cat ->
            Row(
                Modifier.fillMaxWidth().press(label = cat.title) { onOpen(cat.key) }.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(premiumShape(11.dp)).background(c.accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    AdtIcon(cat.icon, null, tint = c.accent, size = 20.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(cat.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt(cat.subtitle, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
            }
            if (i < items.lastIndex) Box(Modifier.padding(start = 66.dp).fillMaxWidth().height(1.dp).background(c.line))
        }
    }
}

/** Seçilen söz animasyonunun canlı önizlemesi. */
@Composable
private fun LyricsPreview(animation: String, align: String) {
    val c = AdtTheme.colors
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "lyPrev")
    val f by transition.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2600, easing = androidx.compose.animation.core.LinearEasing)),
        label = "f",
    )
    val text = "Gecenin ortasında yıldızlar söner"
    val style = AdtTheme.type.headline.copy(
        textAlign = if (align == "center") androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
    )
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(AdtTheme.shape)
            .background(c.surface)
            .padding(16.dp)
    ) {
        Txt("Bir tek senin adın kalır", style, color = c.faint, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        when (animation) {
            "fill" -> androidx.compose.foundation.text.BasicText(
                text, Modifier.fillMaxWidth(),
                style = style.merge(androidx.compose.ui.text.TextStyle(brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to c.accent, f to c.accent, (f + 0.02f).coerceAtMost(1f) to c.ink, 1f to c.ink,
                ))),
            )
            "word" -> {
                val words = text.split(" ")
                val total = words.sumOf { it.length + 1 }
                val annotated = androidx.compose.ui.text.buildAnnotatedString {
                    var acc = 0
                    words.forEachIndexed { i, w ->
                        val start = acc.toFloat() / total
                        acc += w.length + 1
                        val end = acc.toFloat() / total
                        val col = when {
                            f >= end -> c.accent
                            f > start -> androidx.compose.ui.graphics.lerp(c.ink, c.accent, (f - start) / (end - start))
                            else -> c.ink
                        }
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = col)); append(w); pop()
                        if (i < words.size - 1) append(" ")
                    }
                }
                androidx.compose.foundation.text.BasicText(annotated, Modifier.fillMaxWidth(), style = style)
            }
            "glow" -> androidx.compose.foundation.text.BasicText(
                text, Modifier.fillMaxWidth(),
                style = style.copy(color = c.accent, shadow = androidx.compose.ui.graphics.Shadow(c.accent.copy(alpha = 0.7f), blurRadius = 24f)),
            )
            "letters" -> LetterLine(
                text, androidx.compose.runtime.remember { com.alideniz.adtmusic.core.LetterTiming.plan(text, 2_200) }, current = true, atMs = { f * 2_600f },
                style = style.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, fontSize = style.fontSize * 1.08f),
                modifier = Modifier.fillMaxWidth(),
            )
            "apple" -> {
                val words = text.split(" ")
                val total = words.sumOf { it.length + 1 }
                val annotated = androidx.compose.ui.text.buildAnnotatedString {
                    var acc = 0
                    words.forEachIndexed { i, w ->
                        val start = acc.toFloat() / total
                        acc += w.length + 1
                        val end = acc.toFloat() / total
                        val t = ((f - start) / (end - start)).coerceIn(0f, 1f)
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.lerp(c.ink.copy(alpha = 0.35f), c.ink, t)))
                        append(w); pop()
                        if (i < words.size - 1) append(" ")
                    }
                }
                androidx.compose.foundation.text.BasicText(
                    annotated, Modifier.fillMaxWidth(),
                    style = style.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, fontSize = style.fontSize * 1.08f),
                )
            }
            else -> Txt(text, style.copy(fontSize = style.fontSize * 1.05f), color = c.ink, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(6.dp))
        Txt("Rüzgâr eser, şehir susar", style, color = c.muted, modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Group(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = AdtTheme.colors
    Txt(
        title.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.accent,
        modifier = Modifier.padding(start = 28.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(premiumShape(18.dp)).background(c.surface)) {
        // Her satır altına ince çizgi çizer; en alttaki çizgi kartın kenarına taşırılıp gizlenir
        Column(
            Modifier.fillMaxWidth().layout { m, k ->
                val b = m.measure(k)
                layout(b.width, (b.height - 1.dp.roundToPx()).coerceAtLeast(0)) { b.place(0, 0) }
            },
            content = content,
        )
    }
}

/** Bir ayarın altındaki açıklama. */
@Composable
private fun Note(text: String) {
    Txt(text, AdtTheme.type.caption, color = AdtTheme.colors.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp))
    Line()
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = AdtTheme.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .press(role = androidx.compose.ui.semantics.Role.Switch, label = title) { onChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Txt(title, AdtTheme.type.bodyStrong)
                if (subtitle != null) Txt(subtitle, AdtTheme.type.caption, color = c.muted)
            }
            Toggle(checked, onChange)
        }
        Line()
    }
}

@Composable
private fun NavRow(title: String, value: String, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .press(label = title, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Txt(title, AdtTheme.type.bodyStrong)
                Txt(value, AdtTheme.type.caption, color = c.muted)
            }
            AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
        }
        Line()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Txt(title, AdtTheme.type.bodyStrong)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (value, label) ->
                    Chip(label, value == selected, { onSelect(value) })
                }
            }
        }
        Line()
    }
}

/** "Yeni sürüm var" paneli. */
@Composable
fun UpdateContent(ui: com.alideniz.adtmusic.ui.AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val info by app.updater.available.collectAsState()
    val progress by app.updater.progress.collectAsState()
    Column(Modifier.padding(horizontal = 24.dp)) {
        Txt("YENİ SÜRÜM", AdtTheme.type.label, color = c.accent)
        Spacer(Modifier.height(4.dp))
        val i = info
        if (i == null) {
            Txt("Uygulaman güncel.", AdtTheme.type.headline)
            Spacer(Modifier.height(16.dp))
            com.alideniz.adtmusic.ui.components.Btn("Tamam", { ui.dismiss() }, Modifier.fillMaxWidth(), style = com.alideniz.adtmusic.ui.components.BtnStyle.OUTLINE)
        } else {
            Txt(i.title, AdtTheme.type.headline)
            Txt("Derleme ${app.updater.currentBuild} → ${i.build} · ${formatBytes(i.sizeBytes)}", AdtTheme.type.caption, color = c.muted)
            if (i.notes.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(AdtTheme.shape)
                        .background(c.surface)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) { Txt(i.notes, AdtTheme.type.body) }
            }
            Spacer(Modifier.height(16.dp))
            if (progress >= 0f) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(AdtTheme.smallShape).background(c.line)) {
                    Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(AdtTheme.smallShape).background(c.accent))
                }
                Spacer(Modifier.height(6.dp))
                Txt("İndiriliyor… %${(progress * 100).toInt()}", AdtTheme.type.caption, color = c.muted)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.alideniz.adtmusic.ui.components.Btn("Sonra", { ui.dismiss() }, Modifier.weight(1f), style = com.alideniz.adtmusic.ui.components.BtnStyle.OUTLINE)
                    com.alideniz.adtmusic.ui.components.Btn("Güncelle", {
                        if (!app.updater.canInstall()) {
                            app.toast("Önce ADT Music'e uygulama yükleme izni ver, sonra tekrar dokun")
                            app.updater.openInstallPermission()
                        } else {
                            app.appScope.launch {
                                runCatching { app.updater.downloadAndInstall(i) }
                                    .onFailure { app.toast("Güncelleme indirilemedi") }
                            }
                        }
                    }, Modifier.weight(1f), icon = AdtIcons.Download, style = com.alideniz.adtmusic.ui.components.BtnStyle.ACCENT)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ============================================================ yeni oynatıcıların ayarları ve animasyonlar

/** Seçili oynatıcıya özel ayarlar + bütün yeni oynatıcılar için ortak olanlar. */
@Composable
private fun PlayerStyleOptions(style: String) {
    val app = LocalContext.current.container
    val s = app.settings
    val c = AdtTheme.colors
    val vinylSpeed by s.vinylSpeed.flow.collectAsState()
    val vinylBase by s.vinylBase.flow.collectAsState()
    val cassette by s.cassetteColor.flow.collectAsState()
    val glassBlur by s.glassBlur.flow.collectAsState()
    val neon by s.neonColor.flow.collectAsState()
    val ipod by s.ipodColor.flow.collectAsState()
    val brutal by s.brutalColor.flow.collectAsState()
    val seek by s.seekStyle.flow.collectAsState()
    val like by s.likeAnimation.flow.collectAsState()
    val marquee by s.titleMarquee.flow.collectAsState()
    val upNext by s.showUpNext.flow.collectAsState()

    when (style) {
        "vinyl" -> {
            Choice("Plak hızı", listOf("33" to "33 devir", "45" to "45 devir", "78" to "78 devir"), vinylSpeed) { s.vinylSpeed.set(it) }
            Choice("Plak çalar zemini", listOf("wood" to "Ahşap", "dark" to "Koyu", "accent" to "Vurgu rengi"), vinylBase) { s.vinylBase.set(it) }
        }
        "cassette" -> Choice(
            "Kaset rengi",
            listOf("black" to "Siyah", "clear" to "Şeffaf", "orange" to "Turuncu", "blue" to "Mavi", "pink" to "Pembe"),
            cassette,
        ) { s.cassetteColor.set(it) }
        "glass" -> SliderRow("Arka plan bulanıklığı", "%$glassBlur", glassBlur.toFloat(), 0f..100f) { s.glassBlur.set(it.toInt()) }
        "neon" -> Choice(
            "Neon rengi",
            listOf("accent" to "Kapaktan", "pink" to "Pembe", "cyan" to "Camgöbeği", "lime" to "Fosforlu yeşil", "purple" to "Mor"),
            neon,
        ) { s.neonColor.set(it) }
        "ipod" -> Choice(
            "Kasa rengi",
            listOf("white" to "Beyaz", "black" to "Siyah", "silver" to "Gümüş", "red" to "Kırmızı", "blue" to "Mavi"),
            ipod,
        ) { s.ipodColor.set(it) }
        "brutal" -> Choice(
            "Zemin rengi",
            listOf("yellow" to "Sarı", "pink" to "Pembe", "lime" to "Yeşil", "blue" to "Mavi", "accent" to "Vurgu rengi"),
            brutal,
        ) { s.brutalColor.set(it) }
    }
    if (style != "minimal" && style != "apple") {
        Choice(
            "İlerleme çubuğu",
            listOf("line" to "İnce çizgi", "thick" to "Kalın", "wave" to "Dalga", "dots" to "Noktalar", "pill" to "Hap"),
            seek,
        ) { s.seekStyle.set(it) }
        SwitchRow("Sıradaki şarkıyı göster", "Kontrollerin altında küçük bir satır.", upNext) { s.showUpNext.set(it) }
        if (style == "ipod") {
            Note(
                "iPod'da tekerin üstünde parmağını döndür: bir tam tur ≈ 30 saniye sarar. MENU sözleri açar, orta düğme beğenir.",
            )
        }
    }
    Choice("Beğenince", listOf("burst" to "Kalp patlaması", "pop" to "Zıplama", "none" to "Sade"), like) { s.likeAnimation.set(it) }
    SwitchRow("Uzun adlar kaysın", "Sığmayan şarkı adları yavaşça kayar.", marquee) { s.titleMarquee.set(it) }
}

@Composable
private fun AnimationSettings() {
    val app = LocalContext.current.container
    val s = app.settings
    val c = AdtTheme.colors
    val cover by s.coverTransition.flow.collectAsState()
    val page by s.pageTransition.flow.collectAsState()
    val open by s.playerOpenAnimation.flow.collectAsState()
    val press by s.pressAnimation.flow.collectAsState()
    val speed by s.animationSpeed.flow.collectAsState()
    val motion by s.backgroundMotion.flow.collectAsState()
    val particles by s.particleEffect.flow.collectAsState()
    val amount by s.particleAmount.flow.collectAsState()
    val labels by s.navLabels.flow.collectAsState()

    Group("Animasyonlar") {
        SliderRow(
            "Animasyon hızı",
            when {
                speed < 0.75f -> "Yavaş"
                speed > 1.4f -> "Hızlı"
                else -> "Normal"
            } + " · %.1fx".format(speed),
            speed, 0.5f..2f,
        ) { s.animationSpeed.set((kotlin.math.round(it * 10f) / 10f)) }
        Choice(
            "Sayfa geçişi",
            listOf("slide" to "Kaydır", "fade" to "Soldur", "zoom" to "Yakınlaş", "rise" to "Yüksel", "none" to "Yok"),
            page,
        ) { s.pageTransition.set(it) }
        Choice(
            "Oynatıcı açılışı",
            listOf("slide" to "Aşağıdan kayar", "zoom" to "Yakınlaşır", "pop" to "Yaylanır", "fade" to "Belirir"),
            open,
        ) { s.playerOpenAnimation.set(it) }
        Choice(
            "Şarkı değişince kapak",
            listOf("slide" to "Kayar", "fade" to "Solar", "zoom" to "Yakınlaşır", "flip" to "Döner (3B)", "spin" to "Fırıl fırıl"),
            cover,
        ) { s.coverTransition.set(it) }
        Note(
            "Kapak geçişi Plak, Kaset, Cam, Neon, iPod ve Brütalist oynatıcılarda çalışır.",
        )
        Choice(
            "Düğmeye basınca",
            listOf("shrink" to "Hafifçe küçülür", "bounce" to "Yaylanır", "pulse" to "Büyür", "none" to "Animasyonsuz"),
            press,
        ) { s.pressAnimation.set(it) }
        Choice(
            "Arka plan hareketi",
            listOf("off" to "Durgun", "slow" to "Yavaş", "normal" to "Normal", "fast" to "Hızlı"),
            motion,
        ) { s.backgroundMotion.set(it) }
        SwitchRow("Alt menüde yazılar", "Kapalıyken yalnızca simgeler görünür.", labels) { s.navLabels.set(it) }
    }

    Group("Efektler") {
        ParticlePicker(particles) { s.particleEffect.set(it) }
        if (particles != "off") {
            SliderRow("Yoğunluk", "%$amount", amount.toFloat(), 10f..100f) { s.particleAmount.set(it.toInt()) }
        }
        Note(
            "Efektler oynatıcının üstünde süzülür, dokunmaları engellemez. \"Animasyonları azalt\" açıkken gösterilmez.",
        )
    }
}

@Composable
private fun SliderRow(title: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val c = AdtTheme.colors
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Txt(title, AdtTheme.type.bodyStrong, modifier = Modifier.weight(1f))
            Txt(value, AdtTheme.type.caption, color = c.muted)
        }
        AdtSlider(current, onChange, range = range)
    }
    Line()
}

/** Efekt seçimi: her kutuda efektin canlı küçük önizlemesi. */
@Composable
private fun ParticlePicker(selected: String, onSelect: (String) -> Unit) {
    val c = AdtTheme.colors
    val items = listOf("off" to "Kapalı", "snow" to "Kar", "stars" to "Yıldızlar", "bubbles" to "Baloncuk", "confetti" to "Konfeti", "hearts" to "Kalpler")
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items.size) { i ->
            val (key, label) = items[i]
            val on = key == selected
            Column(
                Modifier.width(96.dp).clip(AdtTheme.shape).border(if (on) 2.dp else 1.dp, if (on) c.accent else c.line, AdtTheme.shape)
                    .press(label = label) { onSelect(key) }.padding(8.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(70.dp).clip(AdtTheme.smallShape).background(Color(0xFF15131C))) {
                    if (key != "off") ParticlePreview(key)
                }
                Spacer(Modifier.height(6.dp))
                Txt(label, AdtTheme.type.caption, color = if (on) c.accent else c.ink, maxLines = 1)
            }
        }
    }
}
