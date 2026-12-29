package com.alideniz.adtmusic.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.GuessGame
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.LargeCover
import com.alideniz.adtmusic.ui.components.LocalHapticsEnabled
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SkeletonRows
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareText
import com.alideniz.adtmusic.util.yonelme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Beyaz yazıyla okunan doğru ve yanlış renkleri. */
private val RIGHT = Color(0xFF15803D)
private val WRONG = Color(0xFFC62828)

/**
 * Kendi müziğinden 10 soru: kısa bir parça çalar, dört şıktan hangisi olduğu bulunur.
 * [rivalUid]: arkadaşla yarış. [duelId]: arkadaşın davetine yanıt, onun soruları sorulur.
 */
@Composable
fun GuessScreen(rivalUid: String? = null, duelId: String? = null) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val vm: GuessViewModel = viewModel { GuessViewModel(app, rivalUid, duelId) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.resume() }
    val leave = { if (!vm.back()) ui.back() }
    BackHandler(enabled = !ui.playerExpanded && ui.sheet == null) { leave() }
    Box(Modifier.fillMaxSize().background(AdtTheme.colors.paper)) {
        when (vm.phase) {
            GuessViewModel.Phase.LISTEN, GuessViewModel.Phase.ANSWERED -> GuessPlay(vm, leave)
            GuessViewModel.Phase.RESULT -> GuessResult(vm, leave)
            else -> if (vm.answering) DuelSetup(vm, leave) else GuessSetup(vm, leave)
        }
    }
}

// ------------------------------------------------------------------ başlangıç

@Composable
private fun GuessSetup(vm: GuessViewModel, onBack: () -> Unit) {
    val c = AdtTheme.colors
    val sources = vm.sources
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item(key = "bas") {
                if (vm.rivalUid == null) ScreenHeader("Şarkıyı tahmin et", "10 soru. Parça başlar, doğru şıkkı ne kadar çabuk bulursan o kadar puan.", onBack = onBack)
                else ScreenHeader("Tahmin yarışı", "Önce sen oyna. Sonra aynı 10 parça sohbetten ${vm.rivalName.yonelme()} gider, puanlar karşılaşır.", onBack = onBack)
                vm.message?.let {
                    Row(
                        Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.surface).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdtIcon(AdtIcons.Offline, null, tint = c.accent, size = 22.dp)
                        Spacer(Modifier.width(12.dp))
                        Txt(it, AdtTheme.type.body, modifier = Modifier.weight(1f))
                    }
                }
                if (vm.best > 0) Row(
                    Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.surface).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AdtIcon(AdtIcons.Badge, null, tint = c.accent, size = 24.dp)
                    Spacer(Modifier.width(12.dp))
                    Txt("Rekorun", AdtTheme.type.body, color = c.muted, modifier = Modifier.weight(1f))
                    Txt(grouped(vm.best), AdtTheme.type.headline)
                }
            }
            when {
                sources == null -> item(key = "bekle") { SkeletonRows(4) }
                sources.isEmpty() -> item(key = "bos") {
                    MessageBlock(
                        "Önce biraz müzik",
                        "Oyun kendi şarkılarından soru sorar. En az ${GuessGame.MIN_SONGS} farklı şarkı dinleyince burada başlatabilirsin.",
                        icon = AdtIcons.Guess,
                    )
                }
                else -> {
                    item(key = "nereden") { SectionTitle("Nereden sorayım?"); Spacer(Modifier.height(10.dp)) }
                    items(sources, key = { it.key }) { s -> SourceRow(s, s.key == vm.selected) { vm.selected = s.key } }
                }
            }
            item(key = "son") { Spacer(Modifier.height(20.dp)) }
        }
        if (!sources.isNullOrEmpty()) Btn(
            "Başla", { vm.start() },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            icon = AdtIcons.Play, style = BtnStyle.ACCENT, height = 56.dp,
        )
    }
}

@Composable
private fun SourceRow(source: GuessSource, selected: Boolean, onClick: () -> Unit) {
    val c = AdtTheme.colors
    val bg by animateColorAsState(if (selected) c.accent.copy(alpha = 0.14f) else c.surface, tween(180), label = "guessSource")
    Row(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp).fillMaxWidth().clip(AdtTheme.shape).background(bg)
            .press(role = androidx.compose.ui.semantics.Role.RadioButton, label = source.label, onClick = onClick)
            .semantics { stateDescription = if (selected) "Seçili" else "Seçili değil" }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Üst üste üç küçük kapak: hangi şarkılardan sorulacağı görünsün
        Box(Modifier.size(width = 76.dp, height = 46.dp)) {
            source.songs.mapNotNull { it.thumbnail }.distinct().take(3).asReversed().let { list ->
                list.forEachIndexed { i, url ->
                    Cover(url, Modifier.offset(x = 15.dp * (list.lastIndex - i)).size(46.dp), shape = AdtTheme.smallShape)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(source.label, AdtTheme.type.bodyStrong, maxLines = 1)
            Txt("${source.count} şarkı", AdtTheme.type.caption, color = c.muted, maxLines = 1)
        }
        if (selected) AdtIcon(AdtIcons.Check, null, tint = c.accent, size = 22.dp)
        Spacer(Modifier.width(6.dp))
    }
}

/** Arkadaşın daveti: kaç yaptığı ve "Oyna". */
@Composable
private fun DuelSetup(vm: GuessViewModel, onBack: () -> Unit) {
    val c = AdtTheme.colors
    val d = vm.duel
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Tahmin yarışı", "${vm.rivalName} seni çağırdı. Aynı parçalar, aynı şıklar.", onBack = onBack)
        when {
            vm.duelError != null -> MessageBlock("Açılamadı", vm.duelError!!, icon = AdtIcons.Guess, action = "Sohbete dön", onAction = onBack)
            d == null -> SkeletonRows(3)
            else -> {
                vm.message?.let { Txt(it, AdtTheme.type.body, color = c.accent, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp)) }
                Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(AdtTheme.cardShape).background(c.surface).padding(20.dp)) {
                    Txt("GEÇMEN GEREKEN PUAN", AdtTheme.type.label, color = c.muted)
                    Spacer(Modifier.height(6.dp))
                    Txt(grouped(d.score), AdtTheme.type.hero, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    Txt("${vm.rivalName} ${d.total} sorudan ${d.correct} bildi", AdtTheme.type.body, color = c.muted)
                }
                Spacer(Modifier.height(14.dp))
                Txt("Bir kez oynanır. Bitince puanın ${vm.rivalName.yonelme()} gider.", AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.weight(1f))
                Btn(
                    "Oyna", { vm.start() },
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    icon = AdtIcons.Play, style = BtnStyle.ACCENT, height = 56.dp,
                )
            }
        }
    }
}

/** Yarış sonucu: iki puan yan yana, önde olan renkli. */
@Composable
internal fun DuelScore(leftName: String, left: com.alideniz.adtmusic.core.Duel, rightName: String, right: com.alideniz.adtmusic.core.Duel, ink: Color, accent: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(Triple(leftName, left, left.compare(right)), Triple(rightName, right, right.compare(left))).forEach { (name, d, lead) ->
            Column(Modifier.weight(1f)) {
                Txt(name, AdtTheme.type.caption, color = ink.copy(alpha = 0.75f), maxLines = 1)
                Txt(grouped(d.score), AdtTheme.type.headline, color = if (lead > 0) accent else ink, maxLines = 1)
                Txt("${d.correct} / ${d.total} doğru", AdtTheme.type.caption, color = ink.copy(alpha = 0.75f), maxLines = 1)
            }
        }
    }
}

/** Sonuç sayfasındaki yarış kartı: davette gönderme düğmesi, yanıtta karşılaştırma. */
@Composable
private fun DuelResult(vm: GuessViewModel, correct: Int) {
    val c = AdtTheme.colors
    val mine = com.alideniz.adtmusic.core.Duel(vm.score, correct, vm.answers.size)
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp).fillMaxWidth().clip(AdtTheme.cardShape).background(c.surface).padding(18.dp)) {
        val theirs = vm.duel
        if (theirs != null) {
            Txt(when (mine.compare(theirs)) { 1 -> "Kazandın"; 0 -> "Berabere"; else -> "${vm.rivalName} kazandı" }, AdtTheme.type.title)
            Spacer(Modifier.height(10.dp))
            DuelScore("Sen", mine, vm.rivalName, theirs, c.ink, c.accent)
            Spacer(Modifier.height(10.dp))
            when (vm.sending) {
                GuessViewModel.Sending.SENT -> Txt("Puanın ${vm.rivalName.yonelme()} gitti", AdtTheme.type.caption, color = c.muted)
                GuessViewModel.Sending.FAILED -> Btn("Puanımı gönder", { vm.send() }, Modifier.fillMaxWidth(), icon = AdtIcons.Refresh, height = 48.dp)
                else -> Txt("Puanın gönderiliyor…", AdtTheme.type.caption, color = c.muted)
            }
        } else if (vm.answers.size < com.alideniz.adtmusic.core.Duel.MIN_ROUNDS) {
            Txt("Yarış için en az ${com.alideniz.adtmusic.core.Duel.MIN_ROUNDS} soru yanıtla.", AdtTheme.type.body, color = c.muted)
        } else {
            Txt("Sıra onda", AdtTheme.type.title)
            Txt("${vm.rivalName} aynı ${vm.answers.size} parçayı dinler. Davet, şarkılar ve puanın sohbete düşer.", AdtTheme.type.caption, color = c.muted)
            Spacer(Modifier.height(12.dp))
            Btn(
                when (vm.sending) { GuessViewModel.Sending.BUSY -> "Gönderiliyor…"; GuessViewModel.Sending.SENT -> "Gönderildi"; else -> "Yarışa çağır" },
                { vm.send() }, Modifier.fillMaxWidth(), icon = if (vm.sending == GuessViewModel.Sending.SENT) AdtIcons.Check else AdtIcons.Guess,
                style = if (vm.sending == GuessViewModel.Sending.SENT) BtnStyle.OUTLINE else BtnStyle.ACCENT, height = 52.dp,
            )
        }
    }
}

// ------------------------------------------------------------------ oyun

@Composable
private fun GuessPlay(vm: GuessViewModel, onClose: () -> Unit) {
    val round = vm.round ?: return
    val answered = vm.answers.lastOrNull().takeIf { vm.phase == GuessViewModel.Phase.ANSWERED }
    val haptic = LocalHapticFeedback.current
    val haptics = LocalHapticsEnabled.current
    LaunchedEffect(answered) { if (answered != null && haptics) haptic.performHapticFeedback(if (answered.correct) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress) }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().testTag("guess")) {
        val wide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            GuessTop(vm, onClose)
            if (wide) Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(0.9f).fillMaxHeight()) { Stage(vm, round, answered, Modifier.weight(1f)) }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("options")) { Options(vm, round, answered) }
            } else {
                Stage(vm, round, answered, Modifier.weight(1f).padding(horizontal = 20.dp))
                Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).widthIn(max = 560.dp).align(Alignment.CenterHorizontally).testTag("options")) { Options(vm, round, answered) }
            }
        }
    }
}

/** Kapat, kaçıncı soru, puan ve altta soru soru ilerleme. */
@Composable
private fun GuessTop(vm: GuessViewModel, onClose: () -> Unit) {
    val c = AdtTheme.colors
    val shown by animateFloatAsState(vm.score.toFloat(), tween(if (AdtTheme.reduceMotion) 0 else 500, easing = FastOutSlowInEasing), label = "guessScore")
    val at = minOf(vm.answers.size + if (vm.phase == GuessViewModel.Phase.LISTEN) 1 else 0, vm.total)
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(AdtIcons.Close, "Oyunu bitir", onClose)
        Spacer(Modifier.width(8.dp))
        Txt("$at / ${vm.total}", AdtTheme.type.title, modifier = Modifier.weight(1f))
        if (vm.streak >= 2) {
            Box(Modifier.clip(CircleShape).background(c.accent).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Txt("${vm.streak} üst üste", AdtTheme.type.caption, color = c.onAccent)
            }
            Spacer(Modifier.width(12.dp))
        }
        Txt(grouped(shown.toInt()), AdtTheme.type.headline, modifier = Modifier.semantics { contentDescription = "${vm.score} puan" })
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(vm.total) { i ->
            val a = vm.answers.getOrNull(i)
            val color = when {
                a == null -> if (i == vm.answers.size) c.ink else c.line
                a.correct -> RIGHT
                else -> WRONG
            }
            Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(color))
        }
    }
}

/** Ortadaki sahne: çalarken süre halkası ve oynayan çubuklar, yanıttan sonra şarkının kapağı. */
@Composable
private fun Stage(vm: GuessViewModel, round: GuessGame.Round, answered: GuessAnswer?, modifier: Modifier) {
    val c = AdtTheme.colors
    val reduce = AdtTheme.reduceMotion
    val clock = rememberGuessClock(vm)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size: Dp = min(min(maxWidth * 0.72f, maxHeight * 0.9f), 340.dp)
            if (answered == null) {
                Canvas(Modifier.size(size)) {
                    val stroke = 10.dp.toPx()
                    val inset = stroke / 2
                    val box = Size(this.size.width - stroke, this.size.height - stroke)
                    drawArc(c.surface, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                    val left = clock.value
                    drawArc(if (left < 0.3f) WRONG else c.accent, -90f, 360f * left, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                GuessBars(vm.heard && !vm.paused, clock, size)
            } else {
                val pop = remember(round) { Animatable(if (reduce) 1f else 0.72f) }
                LaunchedEffect(round) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
                Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                    LargeCover(vm.songOf(round.answer)?.thumbnail, Modifier.size(size), shape = AdtTheme.cardShape, pixels = 720)
                }
            }
        }
        val line = when {
            answered == null && !vm.heard -> "Parça geliyor…"
            answered == null -> "Hangi şarkı bu?"
            answered.correct -> "Doğru! +${grouped(answered.points)}"
            answered.picked == null -> "Süre doldu"
            else -> "Yanlış"
        }
        Txt(
            line, AdtTheme.type.headline, align = TextAlign.Center, maxLines = 1,
            color = when { answered == null -> c.ink; answered.correct -> if (c.isDark) Color(0xFF4ADE80) else RIGHT; else -> if (c.isDark) Color(0xFFFF7A7A) else WRONG },
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Kalan sürenin oranı (1 → 0); yalnız çizimde okunur. */
@Composable
private fun rememberGuessClock(vm: GuessViewModel): State<Float> {
    val left = remember { mutableFloatStateOf(1f) }
    val running = vm.phase == GuessViewModel.Phase.LISTEN && vm.heard && !vm.paused
    LaunchedEffect(vm.round, running, vm.startedAt) {
        if (!running) { if (!vm.heard) left.floatValue = 1f; return@LaunchedEffect }
        while (true) {
            withFrameMillis { }
            left.floatValue = (1f - (SystemClock.elapsedRealtime() - vm.startedAt).toFloat() / GuessGame.LIMIT_MS).coerceIn(0f, 1f)
        }
    }
    return left
}

@Composable
private fun GuessBars(playing: Boolean, clock: State<Float>, size: Dp) {
    val ink = AdtTheme.colors.ink
    val reduce = AdtTheme.reduceMotion
    val level by animateFloatAsState(if (playing) 1f else 0.18f, tween(350), label = "guessBars")
    Box(
        Modifier.size(size * 0.42f, size * 0.34f).drawBehind {
            val n = 5
            val gap = this.size.width / (n * 2 - 1)
            for (i in 0 until n) {
                // Süre saati aynı zamanda çubukları oynatır: ayrı bir animasyon döngüsü çalışmaz
                val t = clock.value * 34f
                val wave = if (reduce) 0.5f + 0.1f * i else 0.3f + 0.7f * abs(sin((t * (0.55f + i * 0.13f) + i * 0.9f) * PI)).toFloat()
                val h = this.size.height * (0.12f + 0.88f * wave * level)
                drawRoundRect(ink, Offset(i * 2 * gap, (this.size.height - h) / 2), Size(gap, h), CornerRadius(gap / 2))
            }
        }
    )
}

@Composable
private fun Options(vm: GuessViewModel, round: GuessGame.Round, answered: GuessAnswer?) {
    val c = AdtTheme.colors
    round.options.forEachIndexed { i, option ->
        val right = answered != null && option.id == round.answer.id
        val wrong = answered != null && !right && option.id == answered.picked?.id
        val bg by animateColorAsState(when { right -> RIGHT; wrong -> WRONG; else -> c.surface }, tween(if (answered == null) 0 else 200), label = "guessOption")
        val fg = if (right || wrong) Color.White else c.ink
        val dim by animateFloatAsState(if (answered != null && !right && !wrong) 0.45f else 1f, tween(if (answered == null) 0 else 200), label = "guessDim")
        Row(
            Modifier.fillMaxWidth().graphicsLayer { alpha = dim }.clip(AdtTheme.shape).background(bg)
                .press(enabled = vm.heard || answered != null, label = option.title) { if (answered == null) vm.answer(option) else vm.next() }
                .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Txt(option.title, AdtTheme.type.title, color = fg, maxLines = 1)
                Txt(option.artist, AdtTheme.type.caption, color = if (right || wrong) Color.White.copy(alpha = 0.85f) else c.muted, maxLines = 1)
            }
            if (right) AdtIcon(AdtIcons.Check, "Doğru yanıt", tint = Color.White, size = 24.dp)
            else if (wrong) AdtIcon(AdtIcons.Close, "Senin yanıtın", tint = Color.White, size = 22.dp)
        }
        if (i < round.options.lastIndex) Spacer(Modifier.height(10.dp))
    }
}

// ------------------------------------------------------------------ sonuç

@Composable
private fun GuessResult(vm: GuessViewModel, onBack: () -> Unit) {
    val app = LocalContext.current.container
    val context = LocalContext.current
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val correct = vm.answers.count { it.correct }
    val reduce = AdtTheme.reduceMotion
    val count = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { count.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val songs = remember(vm.answers.size) { vm.answers.mapNotNull { vm.songOf(it.round.answer) } }
    val fastest = vm.answers.filter { it.correct }.minByOrNull { it.elapsedMs }

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "puan") {
            ScreenHeader(GuessGame.verdict(correct, vm.answers.size), "$correct / ${vm.answers.size} doğru", onBack = onBack)
            Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(AdtTheme.cardShape).background(c.accent).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("PUAN", AdtTheme.type.label, color = c.onAccent.copy(alpha = 0.8f), modifier = Modifier.weight(1f))
                    if (vm.record) Box(Modifier.clip(CircleShape).background(c.onAccent).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Txt("Yeni rekor", AdtTheme.type.caption, color = c.accent)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Txt(grouped((vm.score * count.value).toInt()), AdtTheme.type.hero, color = c.onAccent, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                val lines = listOfNotNull(
                    fastest?.let { "En çabuk: ${it.round.answer.title}, ${seconds(it.elapsedMs)} sn" },
                    if (!vm.record && vm.best > 0) "Rekorun ${grouped(vm.best)}" else null,
                )
                lines.forEach { Txt(it, AdtTheme.type.body, color = c.onAccent, maxLines = 2) }
            }
            if (vm.rivalUid != null) DuelResult(vm, correct)
            Spacer(Modifier.height(12.dp))
            if (!vm.answering) Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Yeniden oyna", { vm.start() }, Modifier.weight(1f), icon = AdtIcons.Refresh, height = 52.dp)
                Btn("Paylaş", {
                    shareText(context, "Puanını paylaş", "ADT Music'te şarkı tahmininde ${grouped(vm.score)} puan aldım, ${vm.answers.size} sorudan $correct doğru. Sen kaç yaparsın?")
                }, icon = AdtIcons.Share, style = BtnStyle.OUTLINE, height = 52.dp)
            }
            Spacer(Modifier.height(28.dp))
            SectionTitle("Sorulan şarkılar", action = "Çal", onAction = { app.player.play(songs) })
            Spacer(Modifier.height(8.dp))
        }
        itemsIndexed(vm.answers.toList(), key = { _, a -> a.round.answer.id }) { _, a ->
            val song = vm.songOf(a.round.answer) ?: return@itemsIndexed
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(start = 20.dp).size(26.dp).clip(CircleShape).background(if (a.correct) RIGHT else WRONG), contentAlignment = Alignment.Center) {
                    AdtIcon(if (a.correct) AdtIcons.Check else AdtIcons.Close, if (a.correct) "Bildin" else "Bilemedin", tint = Color.White, size = 16.dp)
                }
                SongRow(
                    song, onClick = { app.player.play(songs, songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)) },
                    onMore = { ui.show(SheetSpec.SongOptions(song)) }, modifier = Modifier.weight(1f), swipe = false,
                )
            }
        }
        item(key = "son") { Spacer(Modifier.navigationBarsPadding().height(32.dp)) }
    }
}

internal fun grouped(n: Int): String = java.text.NumberFormat.getIntegerInstance(java.util.Locale("tr")).format(n)
private fun seconds(ms: Long): String = String.format(java.util.Locale("tr"), "%.1f", ms / 1000.0)
