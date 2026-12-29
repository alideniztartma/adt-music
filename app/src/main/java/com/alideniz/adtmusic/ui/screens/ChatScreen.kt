package com.alideniz.adtmusic.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.cloud.ChatMessage
import com.alideniz.adtmusic.data.cloud.CloudClock
import com.alideniz.adtmusic.data.cloud.Profile
import com.alideniz.adtmusic.data.cloud.Social
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.yonelme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private val REACTIONS = listOf("❤️", "😂", "😮", "😢", "🔥", "👍")

/** Sohbet teması (Instagram'daki gibi; iki taraf da aynısını görür). Renkler null ise uygulamanın kendi renkleri. */
private data class ChatTheme(
    val id: String,
    val label: String,
    val bg: Pair<Color, Color>? = null,
    val mine: Pair<Color, Color>? = null,
    val mineText: Color? = null,
    val theirs: Color? = null,
    val theirsText: Color? = null,
    val onBg: Color? = null,
)

private val THEMES = listOf(
    ChatTheme("varsayilan", "Varsayılan"),
    ChatTheme("gece", "Gece", Color(0xFF0B1026) to Color(0xFF1F2A5C), Color(0xFF6A5CFF) to Color(0xFF3D8BFF), Color.White, Color(0xFF262F5E), Color.White, Color(0xB3FFFFFF)),
    ChatTheme("gunbatimi", "Gün batımı", Color(0xFFFFE6C9) to Color(0xFFFFC4D6), Color(0xFFFF7A59) to Color(0xFFE8457C), Color.White, Color.White, Color(0xFF2A1A1F), Color(0xFF7A4A55)),
    ChatTheme("okyanus", "Okyanus", Color(0xFF03263A) to Color(0xFF07697F), Color(0xFF00C2D1) to Color(0xFF1E88E5), Color.White, Color(0xFF0F4257), Color.White, Color(0xB3FFFFFF)),
    ChatTheme("orman", "Orman", Color(0xFFE8F3E3) to Color(0xFFCDE5C3), Color(0xFF34A065) to Color(0xFF1F6B45), Color.White, Color.White, Color(0xFF14301F), Color(0xFF3D5A45)),
    ChatTheme("lavanta", "Lavanta", Color(0xFFF3ECFF) to Color(0xFFE2D2FF), Color(0xFF9B5CFF) to Color(0xFFD15CFF), Color.White, Color.White, Color(0xFF2B1B40), Color(0xFF5E4A7A)),
    ChatTheme("kiraz", "Kiraz", Color(0xFF2A0A12) to Color(0xFF52112A), Color(0xFFFF3B6B) to Color(0xFFFF7A9C), Color.White, Color(0xFF41172A), Color.White, Color(0xB3FFFFFF)),
    ChatTheme("mono", "Siyah beyaz", Color(0xFF101010) to Color(0xFF101010), Color(0xFFF2F2F2) to Color(0xFFDADADA), Color.Black, Color(0xFF2A2A2A), Color.White, Color(0x99FFFFFF)),
)

private fun themeOf(id: String?) = THEMES.firstOrNull { it.id == id } ?: THEMES.first()

/** Temanın o anki (yumuşak geçişli) renkleri. */
private data class ChatColors(
    val bgTop: Color, val bgBottom: Color,
    val mineTop: Color, val mineBottom: Color, val mineText: Color,
    val theirs: Color, val theirsText: Color, val onBg: Color,
    val themed: Boolean,
)
private const val HEART = "❤️"
private const val THUMB = "👍"

/** Sohbet listesindeki satır: gün ayırıcı ya da mesaj (gruplama bilgisiyle). */
private sealed interface ChatRow {
    val key: String
    data class Day(val label: String, val day: Int) : ChatRow { override val key get() = "d-$day" }
    data class Msg(val m: ChatMessage, val top: Boolean, val bottom: Boolean) : ChatRow { override val key get() = m.id }
}

private fun dayKey(ms: Long): Int = Calendar.getInstance().apply { timeInMillis = ms }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

private fun dayLabel(ms: Long): String {
    val now = System.currentTimeMillis()
    return when (dayKey(ms)) {
        dayKey(now) -> "Bugün"
        dayKey(now - 86_400_000L) -> "Dün"
        else -> java.text.SimpleDateFormat("d MMMM", Locale("tr")).format(java.util.Date(ms))
    }
}

private fun clock(ms: Long): String = java.text.SimpleDateFormat("HH:mm", Locale("tr")).format(java.util.Date(ms))

/** Art arda aynı kişiden ve 5 dk içinde gelen mesajlar tek grup (Instagram'daki gibi). */
private fun buildRows(list: List<ChatMessage>): List<ChatRow> {
    val out = ArrayList<ChatRow>(list.size + 4)
    list.forEachIndexed { i, m ->
        val prev = list.getOrNull(i - 1)
        val next = list.getOrNull(i + 1)
        val newDay = prev == null || dayKey(prev.at) != dayKey(m.at)
        if (newDay) out += ChatRow.Day(dayLabel(m.at), dayKey(m.at))
        val top = newDay || prev!!.from != m.from || m.at - prev.at > 5 * 60_000
        val bottom = next == null || next.from != m.from || next.at - m.at > 5 * 60_000 || dayKey(next.at) != dayKey(m.at)
        out += ChatRow.Msg(m, top, bottom)
    }
    return out
}

/** Yalnızca 1-3 emojiden oluşan mesaj: balonsuz, büyük gösterilir. */
internal fun isBigEmoji(m: ChatMessage): Boolean {
    if (m.song != null || m.replyId != null) return false
    val t = m.text.trim()
    if (t.isEmpty() || t.length > 12) return false
    // "?!" ya da "..." yazı sayılır; emojiler U+2190'dan başlar (U+200D: birleşik emojilerin bağı)
    if (t.any { it.code < 0x2190 && it.code != 0x200D }) return false
    return t.codePointCount(0, t.length) <= 6
}

@Composable
fun ChatScreen(friendUid: String) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val user by app.account.user.collectAsState()
    val player by app.player.state.collectAsState()
    if (user == null) { NeedAccount("Sohbet", "Mesajlaşmak için giriş yap."); return }
    val myUid = user!!.uid
    val pair = Social.pairId(myUid, friendUid)
    val lovedSet by app.listen.loved.collectAsState()
    val love = friendUid in lovedSet
    val quick = if (love) HEART else THUMB
    var text by rememberSaveable { mutableStateOf("") }
    var msgs by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var pending by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var poke by remember { mutableIntStateOf(0) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var flash by remember { mutableStateOf<String?>(null) }
    var friendSeen by remember { mutableLongStateOf(0L) }
    val openedAt = remember { CloudClock.now() }
    val tipPrefs = remember { app.context.getSharedPreferences("adt_chat_tip", android.content.Context.MODE_PRIVATE) }
    var showTip by remember { mutableStateOf(!tipPrefs.getBoolean("seen", false)) }
    val themePrefs = remember { app.context.getSharedPreferences("adt_chat_theme", android.content.Context.MODE_PRIVATE) }
    var themeId by remember { mutableStateOf(themePrefs.getString(pair, null)) }
    var themePicker by remember { mutableStateOf(false) }
    val theme = themeOf(themeId)
    val anim = tween<Color>(450)
    val cc = ChatColors(
        bgTop = androidx.compose.animation.animateColorAsState(theme.bg?.first ?: c.paper, anim, label = "bgT").value,
        bgBottom = androidx.compose.animation.animateColorAsState(theme.bg?.second ?: c.paper, anim, label = "bgB").value,
        mineTop = androidx.compose.animation.animateColorAsState(theme.mine?.first ?: c.accent, anim, label = "mT").value,
        mineBottom = androidx.compose.animation.animateColorAsState(theme.mine?.second ?: c.accent, anim, label = "mB").value,
        mineText = androidx.compose.animation.animateColorAsState(theme.mineText ?: c.onAccent, anim, label = "mX").value,
        theirs = androidx.compose.animation.animateColorAsState(theme.theirs ?: c.surface, anim, label = "tB").value,
        theirsText = androidx.compose.animation.animateColorAsState(theme.theirsText ?: c.ink, anim, label = "tX").value,
        onBg = androidx.compose.animation.animateColorAsState(theme.onBg ?: c.muted, anim, label = "oB").value,
        themed = theme.bg != null,
    )
    fun applyTheme(id: String?) {
        if (id == null || id == themeId) return
        themeId = id
        themePrefs.edit().putString(pair, id).apply()
    }

    val friend by produceState<Profile?>(null, friendUid) {
        while (true) {
            runCatching { app.social.profile(friendUid, fresh = true) }.getOrNull()?.let { value = it }
            delay(20_000)
            app.player.awaitVisible()
        }
    }
    val friendName = friend?.display ?: "Arkadaşın"
    val listState = rememberLazyListState()

    DisposableEffect(pair) {
        app.social.openChat = pair
        onDispose { if (app.social.openChat == pair) app.social.openChat = null }
    }

    // Okuma tasarrufu: ilk açılışta ve 30 sn'de bir son 60 mesaj (ifadeler, silinenler, görüldü), arada yalnızca yeniler
    LaunchedEffect(pair, poke) {
        var tick = 0
        var activeTick = 0
        while (true) {
            // Uygulama arka plandayken Firestore'a hiç sorma
            if (!app.social.foreground && msgs != null) { delay(4000); continue }
            val cur = msgs
            if (cur == null || tick % 20 == 0) {
                runCatching { app.social.messages(pair, 30) }
                    .onSuccess { new -> msgs = new; error = null; pending = pending.filter { p -> new.none { it.from == p.from && it.text == p.text && it.at >= p.at - 60_000 } } }
                    .onFailure { if (msgs == null) error = cloudMessage(it) }
                runCatching { app.social.seenBy(pair, friendUid) }.onSuccess { friendSeen = it }
                runCatching { app.social.chatTheme(pair) }.onSuccess { applyTheme(it) }
            } else {
                val lastAt = cur.lastOrNull()?.at ?: 0L
                runCatching { app.social.messagesAfter(pair, lastAt - 15_000) }.onSuccess { new ->
                    val byId = new.associateBy { it.id }
                    val known = cur.map { it.id }.toHashSet()
                    val added = new.filter { it.id !in known }
                    val merged = cur.map { old -> byId[old.id]?.takeIf { it.reactions != old.reactions } ?: old }
                    if (added.isNotEmpty() || merged.indices.any { merged[it] !== cur[it] }) {
                        activeTick = tick
                        msgs = (merged + added).sortedBy { it.at }
                    }
                    // Arkadaşın yeni bir şey yazdıysa "görüldü" bilgisini de tazele
                    if (added.any { it.from == myUid } || tick % 6 == 0) runCatching { app.social.seenBy(pair, friendUid) }.onSuccess { friendSeen = it }
                    // Arkadaşın temayı değiştirdiyse hemen uygula
                    if (added.any { it.sys }) runCatching { app.social.chatTheme(pair) }.onSuccess { applyTheme(it) }
                }
            }
            // Gördüm: arkadaşın son mesajının zamanını yaz (değişmediyse yazmaz)
            msgs?.lastOrNull { it.from != myUid }?.let { last ->
                app.social.prefsSeen(pair, last.at)
                runCatching { app.social.markSeen(pair, last.at) }
            }
            tick++
            // Sessizleşince seyrek sor (Firestore okuma kotasını korur)
            delay(if (tick - activeTick < 10) 3000 else if (tick - activeTick < 40) 6000 else 12000)
        }
    }

    val all = remember(msgs, pending) { (msgs.orEmpty() + pending).sortedBy { it.at } }
    val rows = remember(all) { buildRows(all) }
    val count = rows.size
    LaunchedEffect(count) {
        if (count == 0) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (lastVisible < 0 || lastVisible >= count - 4) listState.animateScrollToItem(count - 1)
    }
    var sendingSong by remember { mutableStateOf(false) }

    fun setReaction(m: ChatMessage, emoji: String?) {
        // Hemen göster, sonra buluta yaz
        msgs = msgs?.map { if (it.id == m.id) it.copy(reactions = if (emoji == null) it.reactions - myUid else it.reactions + (myUid to emoji)) else it }
        app.appScope.launch {
            runCatching { app.social.react(pair, m.id, emoji) }.onFailure { app.toast(cloudMessage(it)); poke++ }
        }
    }

    fun send(body: String = text.trim(), song: Song? = null) {
        if (body.isEmpty() && song == null) return
        if (song != null && sendingSong) return
        if (song != null) sendingSong = true
        val quote = replyTo
        if (body == text.trim()) text = ""
        replyTo = null
        val temp = ChatMessage("tmp-${System.nanoTime()}", myUid, body, song, CloudClock.now(), replyId = quote?.id, replyText = quote?.text.orEmpty(), replyFrom = quote?.from.orEmpty())
        pending = pending + temp
        // Uygulama kapsamında: gönderip hemen geri çıkınca mesaj yarı yolda kalmasın
        app.appScope.launch {
            runCatching { app.social.sendMessage(pair, body, song, quote) }
                .onSuccess { poke++ }
                .onFailure {
                    pending = pending - temp
                    if (song == null && body != quick) text = if (text.isBlank()) body else "$body $text" // bu arada yazılan silinmesin
                    app.toast(cloudMessage(it))
                }
            sendingSong = false
        }
    }

    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val bottomSpace = maxOf(imeBottom, LocalBottomInset.current)
    Column(Modifier.fillMaxSize().padding(bottom = bottomSpace)) {
        // ---- başlık
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(AdtIcons.Back, "Geri", { ui.back() })
            Row(
                Modifier.weight(1f).press(label = "Profil") { ui.navigate(Routes.friend(friendUid)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(friendName, friend?.avatar, 36.dp, online = friend?.online == true)
                Spacer(Modifier.width(10.dp))
                Column {
                    Txt(friend?.display ?: "…", AdtTheme.type.title, maxLines = 1)
                    friend?.let {
                        Txt(
                            it.presence.ifBlank { "@${it.username}" }, AdtTheme.type.caption,
                            color = if (it.online) Color(0xFF18B36B) else c.muted, maxLines = 1,
                        )
                    }
                }
            }
            IconBtn(AdtIcons.Palette, "Sohbet teması", { themePicker = !themePicker }, tint = if (themePicker) c.accent else c.ink)
        }
        Line()

        // ---- tema seçici
        AnimatedVisibility(themePicker, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().background(c.paper).padding(vertical = 12.dp)) {
                Txt("SOHBET TEMASI · ikiniz de görürsünüz", AdtTheme.type.label, color = c.muted, modifier = Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(THEMES.size) { i ->
                        val t = THEMES[i]
                        val selected = t.id == theme.id
                        val ring by androidx.compose.animation.core.animateDpAsState(if (selected) 3.dp else 0.dp, label = "ring")
                        Column(
                            Modifier.press(label = t.label) {
                                if (t.id != theme.id) {
                                    applyTheme(t.id)
                                    app.appScope.launch {
                                        runCatching { app.social.setChatTheme(pair, t.id, t.label) }
                                            .onSuccess { poke++ }
                                            .onFailure { app.toast(cloudMessage(it)) }
                                    }
                                }
                                themePicker = false
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(54.dp).clip(CircleShape)
                                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(t.bg?.first ?: c.surface, t.bg?.second ?: c.surface)))
                                    .border(ring, c.ink, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape)
                                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(t.mine?.first ?: c.accent, t.mine?.second ?: c.accent)))
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Txt(t.label, AdtTheme.type.caption, color = if (selected) c.ink else c.muted, maxLines = 1)
                        }
                    }
                }
            }
        }

        // ---- ipucu (bir kez)
        AnimatedVisibility(showTip, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(c.surface).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(
                    "İki kez dokun: ❤️  ·  Basılı tut: ifade, yanıtla, kopyala  ·  Sağa kaydır: yanıtla",
                    AdtTheme.type.caption, color = c.ink, modifier = Modifier.weight(1f),
                )
                IconBtn(AdtIcons.Close, "İpucunu kapat", {
                    showTip = false
                    tipPrefs.edit().putBoolean("seen", true).apply()
                }, tint = c.muted, size = 36.dp, iconSize = 16.dp)
            }
        }

        // ---- mesajlar
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(cc.bgTop, cc.bgBottom))),
        ) {
            val l = msgs
            when {
                l == null && error != null -> MessageBlock("Açılamadı", error!!, icon = AdtIcons.Offline)
                l == null -> LoadingBlock()
                all.isEmpty() -> MessageBlock("Henüz mesaj yok", "İlk mesajı sen at. Çalan şarkıyı da 🎵 ile gönderebilirsin.", icon = AdtIcons.Comment)
                else -> {
                    val lastMine = all.lastOrNull { !it.sys }?.takeIf { it.from == myUid }
                    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(vertical = 10.dp)) {
                        itemsIndexed(rows, key = { _, r -> r.key }) { _, r ->
                            when (r) {
                                is ChatRow.Day -> Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Txt(r.label.uppercase(Locale("tr")), AdtTheme.type.label, color = cc.onBg)
                                }
                                is ChatRow.Msg -> if (r.m.sys) {
                                    // Sistem satırı: "Ali sohbet temasını … yaptı"
                                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
                                        Txt(
                                            (if (r.m.from == myUid) "Sen " else "$friendName ") + r.m.text.replaceFirstChar { it.lowercase() },
                                            AdtTheme.type.caption, color = cc.onBg, maxLines = 2,
                                        )
                                    }
                                } else {
                                    val m = r.m
                                    val mine = m.from == myUid
                                    val isPending = m.id.startsWith("tmp-")
                                    ChatBubble(
                                        answer = if (m.duel?.isAnswer == false) all.firstOrNull { it.duel?.of == m.id && it.from != m.from }?.duel else null,
                                        onDuel = { ui.navigate(Routes.duel(friendUid, m.id)) },
                                        m = m, mine = mine, myUid = myUid, friendName = friendName, friend = friend, cc = cc,
                                        top = r.top, bottom = r.bottom, pending = isPending,
                                        animateIn = m.at > openedAt - 3_000,
                                        menuOpen = menuFor == m.id,
                                        highlighted = flash == m.id,
                                        onMenu = { open ->
                                            if (open && !isPending) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuFor = if (open && !isPending) m.id else null
                                        },
                                        onReact = { e -> if (!isPending) setReaction(m, if (m.reactions[myUid] == e) null else e); menuFor = null },
                                        onDoubleTap = {
                                            if (isPending) return@ChatBubble false
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val adding = m.reactions[myUid] != HEART
                                            setReaction(m, if (adding) HEART else null)
                                            adding
                                        },
                                        onReply = { if (!isPending) { replyTo = m; menuFor = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress) } },
                                        onDelete = {
                                            menuFor = null
                                            msgs = msgs?.filter { it.id != m.id }
                                            app.appScope.launch {
                                                runCatching { app.social.deleteMessage(pair, m.id) }
                                                    .onSuccess { app.toast("Mesaj geri alındı") }
                                                    .onFailure { app.toast(cloudMessage(it)); poke++ }
                                            }
                                        },
                                        onQuote = { id ->
                                            val idx = rows.indexOfFirst { it is ChatRow.Msg && it.m.id == id }
                                            if (idx >= 0) scope.launch {
                                                listState.animateScrollToItem(idx)
                                                flash = id
                                                delay(900)
                                                if (flash == id) flash = null
                                            } else app.toast("Bu mesaj artık görünmüyor")
                                        },
                                    )
                                    // Son mesaj benimse altında durum (Instagram: Gönderildi / Görüldü)
                                    if (m === lastMine || (lastMine != null && m.id == lastMine.id)) {
                                        val status = when {
                                            isPending -> "Gönderiliyor…"
                                            friendSeen >= m.at -> "Görüldü"
                                            else -> "Gönderildi"
                                        }
                                        AnimatedContent(status, label = "seen", transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }) { st ->
                                            Box(Modifier.fillMaxWidth().padding(end = 18.dp, top = 2.dp), contentAlignment = Alignment.CenterEnd) {
                                                Txt(st, AdtTheme.type.caption, color = cc.onBg)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- yanıt önizlemesi
        AnimatedVisibility(replyTo != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            val q = replyTo
            Row(
                Modifier.fillMaxWidth().background(c.surface).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(3.dp).height(34.dp).background(c.accent))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Txt(if (q?.from == myUid) "Kendine yanıt veriyorsun" else "${friendName.yonelme()} yanıt", AdtTheme.type.caption, color = c.accent, maxLines = 1)
                    Txt(q?.text?.ifBlank { q.song?.let { "🎵 ${it.title}" } ?: "" }.orEmpty(), AdtTheme.type.body, color = c.ink, maxLines = 1)
                }
                IconBtn(AdtIcons.Close, "Yanıtı iptal et", { replyTo = null }, tint = c.muted, size = 40.dp, iconSize = 18.dp)
            }
        }

        // ---- yazma alanı
        Line()
        Row(Modifier.fillMaxWidth().background(c.paper).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(AdtIcons.Note, "Çalan şarkıyı gönder", {
                val s = player.current
                if (s == null) app.toast("Şu an çalan şarkı yok") else send(text.trim(), s)
            }, tint = if (player.current != null) c.accent else c.faint)
            TextInput(
                text, { text = it.take(500) }, "Mesaj yaz…", Modifier.weight(1f),
                style = AdtTheme.type.body, onSubmit = { send() },
            )
            Spacer(Modifier.width(6.dp))
            // Boşken tek dokunuşla 👍 (Sevgilim'de ❤️), yazınca gönder düğmesi
            val empty = text.isBlank()
            AnimatedContent(
                empty, label = "sendBtn",
                transitionSpec = { (scaleIn(spring(dampingRatio = 0.55f)) + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            ) { isEmpty ->
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(if (isEmpty) listOf(Color.Transparent, Color.Transparent) else listOf(cc.mineTop, cc.mineBottom)))
                        .press(label = if (!isEmpty) "Gönder" else if (love) "Kalp gönder" else "Beğeni gönder") { if (isEmpty) send(quick) else send() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isEmpty) BasicText(quick, style = AdtTheme.type.title.copy(fontSize = 24.sp))
                    else AdtIcon(AdtIcons.Send, null, tint = cc.mineText, size = 20.dp)
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    /** Tahmin yarışı davetiyse karşı tarafın puanı; henüz oynamadıysa null. */
    answer: com.alideniz.adtmusic.core.Duel?,
    onDuel: () -> Unit,
    m: ChatMessage,
    mine: Boolean,
    myUid: String,
    friendName: String,
    friend: Profile?,
    cc: ChatColors,
    top: Boolean,
    bottom: Boolean,
    pending: Boolean,
    animateIn: Boolean,
    menuOpen: Boolean,
    highlighted: Boolean,
    onMenu: (Boolean) -> Unit,
    onReact: (String) -> Unit,
    /** true: kalp eklendi (patlama animasyonu oynar) */
    onDoubleTap: () -> Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onQuote: (String) -> Unit,
) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Giriş animasyonu: yeni mesaj aşağıdan yaylanarak gelir
    val enter = remember { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(Unit) { if (enter.value < 1f) enter.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) }

    // Çift dokunuş kalbi
    val burst = remember { Animatable(0f) }
    // Sağa kaydırınca yanıtla
    val drag = remember { Animatable(0f) }
    val maxDrag = with(density) { 72.dp.toPx() }
    val trigger = with(density) { 52.dp.toPx() }
    // Alıntıya gidince kısa vurgu
    val glow by animateFloatAsState(if (highlighted) 1f else 0f, tween(if (highlighted) 150 else 700), label = "glow")

    val big = isBigEmoji(m)
    val r = 20.dp
    val s = 6.dp
    val shape = if (mine) RoundedCornerShape(topStart = r, topEnd = if (top) r else s, bottomEnd = if (bottom) r else s, bottomStart = r)
    else RoundedCornerShape(topStart = if (top) r else s, topEnd = r, bottomEnd = r, bottomStart = if (bottom) r else s)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = if (top) 6.dp else 1.dp, bottom = if (bottom && m.reactions.isEmpty()) 2.dp else 1.dp)
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 40f
                val sc = 0.85f + 0.15f * enter.value
                scaleX = sc; scaleY = sc
                transformOrigin = TransformOrigin(if (mine) 1f else 0f, 1f)
            },
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    ) {
        // ---- basılı tut menüsü: ifadeler (sırayla zıplayarak açılır)
        AnimatedVisibility(menuOpen, enter = fadeIn(tween(120)) + expandVertically(), exit = fadeOut(tween(100)) + shrinkVertically()) {
            Row(
                Modifier.padding(bottom = 6.dp, start = if (mine) 0.dp else 34.dp).clip(CircleShape).background(c.ink).padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                REACTIONS.forEachIndexed { i, e ->
                    val pop = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { delay(i * 35L); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) }
                    val chosen = m.reactions[myUid] == e
                    Box(
                        Modifier.size(40.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                            .clip(CircleShape).background(if (chosen) c.accent else Color.Transparent)
                            .press(label = e) { onReact(e) },
                        contentAlignment = Alignment.Center,
                    ) { BasicText(e, style = AdtTheme.type.title.copy(fontSize = 22.sp)) }
                }
            }
        }

        Row(verticalAlignment = Alignment.Bottom) {
            // Arkadaşın grubundaki son mesajın yanında küçük profil resmi
            if (!mine) {
                Box(Modifier.width(34.dp)) {
                    if (bottom) UserAvatar(friendName, friend?.avatar, 28.dp)
                }
            }
            Box(contentAlignment = Alignment.CenterStart) {
                // Kaydırınca beliren yanıt simgesi
                val p = (drag.value / trigger).coerceIn(0f, 1f)
                if (p > 0f) AdtIcon(
                    AdtIcons.Reply, null, tint = if (p >= 1f) cc.mineTop else cc.onBg, size = 22.dp,
                    modifier = Modifier.graphicsLayer { alpha = p; scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p },
                )
                Box(
                    Modifier
                        .offset { IntOffset(drag.value.roundToInt(), 0) }
                        .pointerInput(m.id, pending) {
                            if (pending) return@pointerInput
                            var fired = false
                            detectHorizontalDragGestures(
                                onDragStart = { fired = false },
                                onDragEnd = {
                                    if (drag.value >= trigger && !fired) { fired = true; onReply() }
                                    scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) }
                                },
                                onDragCancel = { scope.launch { drag.animateTo(0f, spring()) } },
                            ) { change, dx ->
                                change.consume()
                                scope.launch { drag.snapTo((drag.value + dx * 0.6f).coerceIn(0f, maxDrag)) }
                            }
                        }
                        .pointerInput(m.id, menuOpen, pending) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (onDoubleTap()) scope.launch {
                                        burst.snapTo(0f)
                                        burst.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
                                        burst.snapTo(0f)
                                    }
                                },
                                onLongPress = { onMenu(!menuOpen) },
                                onTap = { if (menuOpen) onMenu(false) },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bg = when {
                        big -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        mine -> androidx.compose.ui.graphics.Brush.verticalGradient(listOf(cc.mineTop, cc.mineBottom))
                        else -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(cc.theirs, cc.theirs))
                    }
                    val fg = when {
                        big -> if (cc.themed) cc.theirsText else c.ink
                        mine -> cc.mineText
                        else -> cc.theirsText
                    }
                    Column(
                        Modifier
                            .widthIn(max = 290.dp)
                            .clip(shape)
                            .background(bg)
                            .background(c.ink.copy(alpha = 0.18f * glow))
                            .graphicsLayer { alpha = if (pending) 0.6f else 1f }
                            .padding(horizontal = if (big) 2.dp else 12.dp, vertical = if (big) 0.dp else 8.dp),
                    ) {
                        // Alıntı (yanıtlanan mesaj)
                        m.replyId?.let { rid ->
                            Row(
                                Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(10.dp)).background(fg.copy(alpha = 0.12f))
                                    .press(label = "Alıntılanan mesaja git") { onQuote(rid) }.padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Box(Modifier.width(3.dp).height(30.dp).background(fg.copy(alpha = 0.6f)))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Txt(if (m.replyFrom == myUid) "Sen" else friendName, AdtTheme.type.caption, color = fg, maxLines = 1)
                                    Txt(m.replyText.ifBlank { "Mesaj" }, AdtTheme.type.caption, color = fg.copy(alpha = 0.8f), maxLines = 2)
                                }
                            }
                        }
                        m.song?.let { song ->
                            Row(
                                Modifier.press(label = song.title) { app.player.playRadio(song) }.padding(bottom = if (m.text.isNotBlank()) 6.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Cover(song.thumbnail, Modifier.size(44.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f, fill = false)) {
                                    Txt(song.title, AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
                                    Txt(song.artist, AdtTheme.type.caption, color = fg.copy(alpha = 0.75f), maxLines = 1)
                                }
                                Spacer(Modifier.width(8.dp))
                                AdtIcon(AdtIcons.Play, "Çal", tint = fg, size = 20.dp)
                            }
                        }
                        val duel = m.duel?.takeIf { !it.isAnswer }
                        if (duel != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AdtIcon(AdtIcons.Guess, null, tint = fg, size = 20.dp)
                                Spacer(Modifier.width(8.dp))
                                Txt("Tahmin yarışı", AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
                            }
                            Spacer(Modifier.height(8.dp))
                            if (answer != null) {
                                // Davet eden solda: iki telefonda da aynı sıra
                                DuelScore(if (mine) "Sen" else friendName, duel, if (mine) friendName else "Sen", answer, fg, fg, Modifier.widthIn(max = 240.dp))
                                Spacer(Modifier.height(6.dp))
                                val lead = duel.compare(answer)
                                Txt(
                                    when { lead == 0 -> "Berabere"; (lead > 0) == mine -> "Sen kazandın"; else -> "$friendName kazandı" },
                                    AdtTheme.type.bodyStrong, color = fg, maxLines = 1,
                                )
                            } else {
                                Txt("${grouped(duel.score)} puan · ${duel.correct} / ${duel.total} doğru", AdtTheme.type.body, color = fg, maxLines = 1)
                                Spacer(Modifier.height(8.dp))
                                if (mine) Txt("$friendName henüz oynamadı", AdtTheme.type.caption, color = fg.copy(alpha = 0.75f), maxLines = 1)
                                else Box(Modifier.clip(CircleShape).background(fg).press(label = "Yarışı oyna", onClick = onDuel).padding(horizontal = 22.dp, vertical = 11.dp)) {
                                    Txt("Oyna", AdtTheme.type.bodyStrong, color = if (cc.themed) cc.theirs else c.surface)
                                }
                            }
                        }
                        else if (big) BasicText(m.text.trim(), style = AdtTheme.type.title.copy(fontSize = 44.sp))
                        else if (m.text.isNotBlank()) Txt(m.text, AdtTheme.type.body, color = fg)
                        if (bottom && !big) Txt(clock(m.at), AdtTheme.type.caption, color = fg.copy(alpha = 0.6f))
                    }
                    // Çift dokunuş: ortada büyüyüp sönen kalp
                    if (burst.value > 0f) {
                        val v = burst.value
                        val scale = if (v < 0.35f) 0.3f + v / 0.35f * 1.0f else 1.3f - (v - 0.35f) * 0.45f
                        val a = if (v < 0.7f) 1f else 1f - (v - 0.7f) / 0.3f
                        BasicText(
                            HEART,
                            style = AdtTheme.type.title.copy(fontSize = 54.sp),
                            modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = a; translationY = -v * 30f },
                        )
                    }
                }
            }
        }

        // ---- ifadeler: değişince zıplar
        if (m.reactions.isNotEmpty()) {
            val grouped = m.reactions.values.groupingBy { it }.eachCount()
            val label = grouped.entries.joinToString(" ") { (e, n) -> if (n > 1) "$e$n" else e }
            AnimatedContent(
                label, label = "reactions",
                transitionSpec = { scaleIn(spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), initialScale = 0.4f) togetherWith fadeOut(tween(90)) },
                modifier = Modifier.offset(y = (-6).dp).padding(start = if (mine) 0.dp else 40.dp, end = if (mine) 8.dp else 0.dp),
            ) { lbl ->
                Box(
                    Modifier.clip(CircleShape).background(cc.theirs).border(2.dp, cc.bgBottom, CircleShape)
                        .press(label = "İfadeler") { onMenu(!menuOpen) }.padding(horizontal = 8.dp, vertical = 3.dp),
                ) { BasicText(lbl, style = AdtTheme.type.caption.copy(color = cc.theirsText, fontSize = 14.sp)) }
            }
        }

        // ---- basılı tut menüsü: işlemler
        AnimatedVisibility(menuOpen, enter = fadeIn(tween(140)) + expandVertically(), exit = fadeOut(tween(100)) + shrinkVertically()) {
            Row(
                Modifier.padding(top = 4.dp, start = if (mine) 0.dp else 34.dp).clip(RoundedCornerShape(14.dp)).background(c.surface),
            ) {
                MenuItem("Yanıtla") { onReply() }
                if (m.text.isNotBlank()) MenuItem("Kopyala") {
                    clipboard.setText(AnnotatedString(m.text)); app.toast("Kopyalandı"); onMenu(false)
                }
                if (mine) MenuItem("Geri al", danger = true) { onDelete() }
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Txt(
        label, AdtTheme.type.bodyStrong, color = if (danger) c.accent else c.ink,
        modifier = Modifier.press(label = label, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}
