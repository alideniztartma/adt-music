package com.alideniz.adtmusic.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.WakePlan
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.playback.WakeAlarm
import com.alideniz.adtmusic.playback.WakeService
import com.alideniz.adtmusic.playback.song
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import kotlin.math.abs

/** Alarm kurma paneli: saat, günler ve uyandıracak şarkı. */
@Composable
fun WakeContent(spec: SheetSpec.Wake, ui: AppUi, now: () -> ZonedDateTime = ZonedDateTime::now) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val saved = remember { app.wake.plan.value }
    var hour by remember { mutableIntStateOf(saved?.hour ?: 7) }
    var minute by remember { mutableIntStateOf(saved?.minute ?: 0) }
    var days by remember { mutableStateOf(saved?.days ?: emptySet()) }
    var gentle by remember { mutableStateOf(saved?.gentle ?: true) }
    var song by remember { mutableStateOf(spec.song ?: saved?.song() ?: app.player.state.value.current) }
    val liked by app.likedIds.collectAsState()
    val choices by produceState(listOfNotNull(song), liked) {
        val more = runCatching { app.dao.likedSongsOnce().sortedByDescending { it.likedAt ?: 0L }.take(24).map { it.toSong() } }.getOrDefault(emptyList())
        value = (listOfNotNull(song, app.player.state.value.current) + more).distinctBy { it.id }
        if (song == null) song = value.firstOrNull()
    }
    // "8 saat 20 dakika sonra" yazısı panel açık dururken de doğru kalsın
    val clock by produceState(now()) { while (true) { delay(10_000); value = now() } }

    val askNotice = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) app.toast("Bildirim izni olmadan alarm çalar ama ekranda görünmez")
    }

    fun save() {
        val s = song ?: return
        if (!app.wake.exact) {
            app.toast("Önce ADT Music'e alarm izni ver")
            runCatching {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotice.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val plan = WakePlan(true, hour, minute, days, s.id, s.title, s.artist, s.thumbnail, s.durationSec, gentle)
        app.wake.set(plan)
        // İnternet olmasa da çalsın
        if (!app.media.isDownloaded(s.id)) app.downloads.download(s)
        val at = now()
        app.toast("Alarm kuruldu: ${WakePlan.until(at, plan.next(at))}")
        ui.dismiss()
    }

    Column(Modifier.verticalScroll(rememberScrollState()).testTag("wake-sheet")) {
        Txt("Şarkıyla uyan", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        val s = song
        Txt(
            if (s == null) "Uyanmak istediğin şarkıyı önce beğen ya da çal, burada görünsün."
            else WakePlan.until(clock, WakePlan(true, hour, minute, days, "", "", "").next(clock)),
            AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(horizontal = 24.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Wheel(24, hour, "Saat") { hour = it }
            Txt(":", AdtTheme.type.hero.copy(fontSize = 44.sp, lineHeight = 50.sp), modifier = Modifier.padding(horizontal = 6.dp))
            Wheel(60, minute, "Dakika") { minute = it }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WakePlan.SHORT.forEachIndexed { i, name ->
                val on = (i + 1) in days
                Box(
                    Modifier.weight(1f).height(44.dp).clip(AdtTheme.shape).background(if (on) c.accent else c.surface)
                        .press(role = androidx.compose.ui.semantics.Role.Checkbox, label = name) { days = if (on) days - (i + 1) else days + (i + 1) },
                    contentAlignment = Alignment.Center,
                ) { Txt(name, AdtTheme.type.caption, color = if (on) c.onAccent else c.ink, maxLines = 1) }
            }
        }
        Txt(
            when {
                days.isEmpty() -> "Gün seçmezsen bir kez çalar."
                days.size == 7 -> "Her gün çalar."
                days == setOf(1, 2, 3, 4, 5) || days == setOf(6, 7) -> "Her ${WakePlan.daysText(days).lowercase(java.util.Locale("tr"))} çalar."
                else -> "Her hafta ${WakePlan.daysText(days)} çalar."
            },
            AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
        )
        if (choices.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                items(choices, key = { it.id }) { item ->
                    val on = item.id == song?.id
                    Box(
                        Modifier.size(72.dp).clip(AdtTheme.shape)
                            .border(if (on) 3.dp else 0.dp, if (on) c.accent else Color.Transparent, AdtTheme.shape)
                            .press(label = item.title) { song = item },
                    ) {
                        Cover(item.thumbnail, Modifier.fillMaxSize().padding(if (on) 5.dp else 0.dp), shape = AdtTheme.shape)
                    }
                }
            }
            s?.let {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Txt(it.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt("${it.artist} · telefona indirilir, internetsiz de çalar", AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
            }
        }
        Box(Modifier.padding(horizontal = 8.dp)) { SwitchRow("Yavaş yavaş açılsın", "Kısık başlar, 40 saniyede tam sese çıkar.", gentle) { gentle = it } }
        if (WakeService.alarmMuted(context)) {
            Row(
                Modifier.fillMaxWidth().press(label = "Ses ayarlarını aç") {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AdtIcon(AdtIcons.Info, null, tint = c.accent, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Txt("Telefonunun alarm sesi kapalı. Açmak için dokun.", AdtTheme.type.caption, color = c.ink)
            }
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (s != null) Btn(if (saved?.on == true) "Kaydet" else "Alarmı kur", ::save, Modifier.fillMaxWidth(), icon = AdtIcons.Alarm, style = BtnStyle.ACCENT)
            if (saved?.on == true) Btn("Nasıl çalacağını dinle", { WakeService.start(context, test = true); ui.dismiss() }, Modifier.fillMaxWidth(), icon = AdtIcons.Play, style = BtnStyle.OUTLINE)
            if (saved?.on == true || app.wake.snoozed) Btn("Alarmı kapat", { app.wake.turnOff(); app.toast("Alarm kapatıldı"); ui.dismiss() }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE)
        }
    }
}

private val WHEEL_ROW = 50.dp

/** Parmakla çevrilen sayı tekerleği; sonuna gelince başa döner. */
@Composable
private fun Wheel(count: Int, value: Int, label: String, onChange: (Int) -> Unit) {
    val c = AdtTheme.colors
    val base = remember { count * 200 }
    // İlk görünen satır seçilenin bir üstüdür
    val state = rememberLazyListState(base + value - 1)
    val change by rememberUpdatedState(onChange)
    val centre by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: (base + value)
        }
    }
    LaunchedEffect(state) { snapshotFlow { centre }.collect { change(it % count) } }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.width(104.dp).height(WHEEL_ROW * 3).clearAndSetSemantics {
            contentDescription = "$label $value"
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..(count - 1f), count - 2)
            setProgress { v -> scope.launch { state.scrollToItem(base + v.toInt().coerceIn(0, count - 1) - 1) }; true }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(WHEEL_ROW + 8.dp).clip(AdtTheme.shape).background(c.surface))
        LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state), modifier = Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            items(count * 400) { i ->
                val on = i == centre
                Box(
                    Modifier.width(104.dp).height(WHEEL_ROW).press(label = "%02d".format(i % count)) { scope.launch { state.animateScrollToItem(i - 1) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(
                        "%02d".format(i % count), AdtTheme.type.hero.copy(fontSize = 44.sp, lineHeight = 50.sp), color = if (on) c.ink else c.faint,
                        modifier = Modifier.graphicsLayer { val k = if (on) 1f else 0.62f; scaleX = k; scaleY = k },
                    )
                }
            }
        }
    }
}

/** Alarm çalarken açılan tam ekran: saat, şarkı ve üç büyük düğme. */
@Composable
fun WakeScreen(r: WakeService.Ringing, time: ZonedDateTime, onSnooze: () -> Unit, onStop: () -> Unit, onContinue: () -> Unit) {
    val p = r.plan
    Box(Modifier.fillMaxSize().background(Color(0xFF111111)).testTag("wake-screen")) {
        MeshBackground(p.cover, Color.Black.copy(alpha = 0.34f), running = true)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Txt(if (r.test) "DENEME" else "GÜNAYDIN", AdtTheme.type.label, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 12.dp))
            Txt(
                "%02d:%02d".format(java.util.Locale.ROOT, time.hour, time.minute),
                AdtTheme.type.hero.copy(fontSize = 92.sp, lineHeight = 100.sp), color = Color.White,
            )
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                LargeCover(p.cover, Modifier.size(minOf(maxWidth, maxHeight, 320.dp)), shape = AdtTheme.shape)
            }
            Txt(p.title, AdtTheme.type.headline, color = Color.White, maxLines = 2, align = TextAlign.Center)
            Txt(
                if (r.fallback) "Şarkı yüklenemedi, telefonunun alarm sesi çalıyor" else p.artist,
                AdtTheme.type.body, color = Color.White.copy(alpha = 0.78f), maxLines = 2, align = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(26.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WakeButton("${WakeAlarm.SNOOZE_MIN} dk ertele", Color.White.copy(alpha = 0.18f), Color.White, Modifier.weight(1f), onSnooze)
                WakeButton("Kapat", Color.White, Color(0xFF111111), Modifier.weight(1f), onStop)
            }
            Box(Modifier.padding(top = 10.dp).clip(CircleShape).press(label = "Dinlemeye devam et", onClick = onContinue).padding(horizontal = 20.dp, vertical = 14.dp)) {
                Txt("Dinlemeye devam et", AdtTheme.type.bodyStrong, color = Color.White)
            }
        }
    }
}

@Composable
private fun WakeButton(text: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(72.dp).clip(AdtTheme.shape).background(bg).press(label = text, onClick = onClick), contentAlignment = Alignment.Center) {
        Txt(text, AdtTheme.type.title, color = fg, maxLines = 1)
    }
}
