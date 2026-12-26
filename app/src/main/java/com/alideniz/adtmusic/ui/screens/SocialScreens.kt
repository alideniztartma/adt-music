package com.alideniz.adtmusic.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.cloud.Friendship
import com.alideniz.adtmusic.data.cloud.LiveState
import com.alideniz.adtmusic.data.cloud.PresenceVisibility
import com.alideniz.adtmusic.data.cloud.Profile
import com.alideniz.adtmusic.data.cloud.SharedItem
import com.alideniz.adtmusic.data.cloud.Social
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Avatar
import com.alideniz.adtmusic.ui.components.DetailBar
import androidx.compose.foundation.layout.fillMaxHeight
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareText
import com.alideniz.adtmusic.util.tamlayan
import com.alideniz.adtmusic.util.yonelme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ================================================================== ortak parçalar

/** Profil resmi varsa onu, yoksa baş harfleri gösterir. */
@Composable
fun UserAvatar(name: String, avatar: String?, size: Dp = 40.dp, modifier: Modifier = Modifier, online: Boolean = false, beside: String? = null) {
    if (online) {
        Box(modifier) {
            UserAvatar(name, avatar, size, beside = beside)
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.3f).clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFF18B36B)).border(2.dp, AdtTheme.colors.paper, CircleShape)
            )
        }
        return
    }
    val bmp = remember(avatar) { Social.decodeAvatar(avatar) }
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(), name,
            modifier.size(size).clip(CircleShape).background(AdtTheme.colors.surface),
            contentScale = ContentScale.Crop,
        )
    } else Avatar(name.ifBlank { "?" }, modifier, size, beside)
}

private fun agoShort(ms: Long): String {
    val m = (com.alideniz.adtmusic.data.cloud.CloudClock.now() - ms) / 60_000
    return when {
        m < 1 -> "şimdi"
        m < 60 -> "$m dk"
        m < 24 * 60 -> "${m / 60} sa"
        else -> "${m / (24 * 60)} g"
    }
}

private fun mmss(ms: Long): String = "%d:%02d".format(ms / 60_000, (ms / 1000) % 60)

@Composable
internal fun NeedAccount(title: String, message: String) {
    val ui = LocalAppUi.current
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, null, onBack = { ui.back() })
        MessageBlock(title, message, icon = AdtIcons.Account, action = "Hesap aç / giriş yap", onAction = { ui.navigate(Routes.account("signup")) })
    }
}

private data class FriendRow(val f: Friendship, val p: Profile?)

// ================================================================== arkadaşlar

@Composable
fun FriendsScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val me by app.social.me.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var searchTry by remember { mutableIntStateOf(0) }

    if (!app.account.available || user == null) {
        NeedAccount("Arkadaşlar", "Arkadaş eklemek, şarkı önermek ve birlikte dinlemek için hesap gerekiyor.")
        return
    }
    val myUid = user!!.uid

    val state by produceState<Load<List<FriendRow>>>(Load.Loading, reload, myUid) {
        value = runCatching {
            if (app.social.me.value == null) app.social.ensureProfile()
            val list = app.social.friendships()
            coroutineScope {
                list.map { f -> async { FriendRow(f, runCatching { app.social.profile(f.other(myUid), fresh = true) }.getOrNull()) } }.awaitAll()
            }
        }.fold({ Load.Ok(it) }, { Load.Err(cloudMessage(it)) })
    }

    // Arama: yazdıkça (kısa bir bekleme ile) kullanıcı adlarını getir
    var results by remember { mutableStateOf<Load<List<Profile>>?>(null) }
    LaunchedEffect(query, searchTry) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        results = Load.Loading
        delay(300)
        results = runCatching { app.social.searchUsers(query) }.fold({ Load.Ok(it) }, { Load.Err(cloudMessage(it)) })
    }
    // Çevrimiçi durumları 30 sn'de bir tazele (liste yeniden yüklenmeden)
    val fresh by produceState<Map<String, Profile>>(emptyMap(), state) {
        val ok = state as? Load.Ok ?: return@produceState
        while (true) {
            delay(60_000)
            val ids = ok.data.filter { it.f.accepted }.map { it.f.other(myUid) }
            value = coroutineScope { ids.map { id -> async { runCatching { app.social.profile(id, fresh = true) }.getOrNull() } }.awaitAll() }
                .filterNotNull().associateBy { it.uid }
        }
    }

    // Kişiyle aramızdaki arkadaşlık (varsa) — arama sonucundaki düğme buna göre
    val relation: Map<String, Friendship> = (state as? Load.Ok)?.data?.associate { it.f.other(myUid) to it.f }.orEmpty()

    fun add(p: Profile) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching {
                val f = app.social.addFriend(p)
                if (f.accepted) "${p.display} artık arkadaşın" else "${p.display} kişisine istek gönderildi"
            }.onSuccess { app.toast(it); reload++ }.onFailure { app.toast(cloudMessage(it)) }
            busy = false
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader("Arkadaşlar", "Şarkı öner, anı paylaş, birlikte dinle", onBack = { ui.back() }) {
                IconBtn(AdtIcons.Refresh, "Yenile", { reload++ })
            }
            // Arama çubuğu
            TextInput(
                query, { query = it.take(30) }, "Kullanıcı ara", Modifier.padding(horizontal = 20.dp),
                style = AdtTheme.type.bodyStrong,
                leading = { AdtIcon(AdtIcons.Search, null, tint = c.muted, size = 20.dp) },
                trailing = if (query.isNotEmpty()) ({ IconBtn(AdtIcons.Close, "Aramayı temizle", { query = "" }, tint = c.muted, size = 40.dp, iconSize = 18.dp) }) else null,
            )
            Spacer(Modifier.height(18.dp))
        }
        if (query.isNotBlank()) {
            when (val r = results) {
                null, Load.Loading -> item { com.alideniz.adtmusic.ui.components.SkeletonRows(5, round = true) }
                is Load.Err -> item { MessageBlock("Arama yapılamadı", r.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { searchTry++ }) }
                is Load.Ok -> {
                    if (r.data.isEmpty()) item {
                        Txt("\"${query.removePrefix("@")}\" ile başlayan bir kullanıcı adı bulunamadı.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                    }
                    items(r.data, key = { "s" + it.uid }) { p ->
                        val f = relation[p.uid]
                        PersonRow(p, "@${p.username}", onClick = if (f?.accepted == true) ({ ui.navigate(Routes.friend(p.uid)) }) else null) {
                            when {
                                f == null -> Btn(if (busy) "…" else "Ekle", { add(p) }, height = 38.dp, style = BtnStyle.ACCENT)
                                f.accepted -> Txt("ARKADAŞIN", AdtTheme.type.label, color = c.muted, modifier = Modifier.padding(8.dp))
                                f.from == myUid -> Txt("İSTEK GİTTİ", AdtTheme.type.label, color = c.muted, modifier = Modifier.padding(8.dp))
                                else -> Btn("Kabul et", { add(p) }, height = 38.dp, style = BtnStyle.ACCENT)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
            return@LazyColumn
        }
        item {
            // Profilim: tek dokunuşla düzenleme ekranı
            Row(
                Modifier.fillMaxWidth().press(label = "Profilini düzenle") { ui.navigate(Routes.PROFILE) }.padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(me?.display ?: user!!.name, me?.avatar, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(me?.display ?: user!!.name, AdtTheme.type.title, maxLines = 1)
                    Txt(me?.let { "@${it.username}" } ?: "…", AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                Btn("Düzenle", { ui.navigate(Routes.PROFILE) }, height = 38.dp, style = BtnStyle.OUTLINE)
                IconBtn(AdtIcons.Share, "Kullanıcı adını paylaş", {
                    me?.let { shareText(context, "ADT Music", "ADT Music'te beni arkadaş olarak ekle: @${it.username}\n(Kütüphane → Arkadaşlar → arama çubuğuna yaz)") }
                })
            }
            me?.top?.takeIf { it.isNotEmpty() }?.let {
                Spacer(Modifier.height(12.dp))
                TopArtists("VİTRİNİN", it)
            }
            Spacer(Modifier.height(16.dp))
        }
        when (val s = state) {
            Load.Loading -> item { com.alideniz.adtmusic.ui.components.SkeletonRows(5, round = true) }
            is Load.Err -> item { MessageBlock("Yüklenemedi", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ }) }
            is Load.Ok -> {
                val incoming = s.data.filter { !it.f.accepted && it.f.from != myUid }
                val sent = s.data.filter { !it.f.accepted && it.f.from == myUid }
                // Önce çevrimiçi olanlar, sonra en son görülene göre
                val friends = s.data.filter { it.f.accepted }
                    .map { r -> fresh[r.f.other(myUid)]?.let { r.copy(p = it) } ?: r }
                    .sortedWith(compareByDescending<FriendRow> { it.p?.online == true }.thenByDescending { if (PresenceVisibility.enabled) it.p?.lastSeen ?: 0L else 0L })
                val activeNow = friends.filter { it.p?.online == true }
                if (activeNow.isNotEmpty()) {
                    item {
                        Txt("ŞU AN AKTİF", AdtTheme.type.label, color = androidx.compose.ui.graphics.Color(0xFF18B36B), modifier = Modifier.padding(horizontal = 20.dp))
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.foundation.lazy.LazyRow(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(activeNow, key = { "a" + it.f.id }) { r ->
                                Column(
                                    Modifier.width(64.dp).press(label = "${r.p?.display} ile sohbet") { ui.navigate(Routes.chat(r.f.other(myUid))) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    UserAvatar(r.p?.display ?: "?", r.p?.avatar, 56.dp, online = true)
                                    Spacer(Modifier.height(4.dp))
                                    Txt(r.p?.display ?: "…", AdtTheme.type.caption, maxLines = 1)
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
                if (incoming.isNotEmpty()) {
                    item { SectionTitle("İstekler"); Spacer(Modifier.height(6.dp)) }
                    items(incoming, key = { "in" + it.f.id }) { r ->
                        PersonRow(r.p, "Seni eklemek istiyor") {
                            Btn("Kabul", {
                                app.appScope.launch { runCatching { app.social.accept(r.f) }.onSuccess { reload++ }.onFailure { app.toast(cloudMessage(it)) } }
                            }, height = 38.dp, style = BtnStyle.ACCENT)
                            IconBtn(AdtIcons.Close, "Reddet", {
                                app.appScope.launch { runCatching { app.social.remove(r.f) }.onSuccess { reload++ } }
                            }, tint = c.muted)
                        }
                    }
                    item { Spacer(Modifier.height(18.dp)) }
                }
                item { SectionTitle("Arkadaşların"); Spacer(Modifier.height(6.dp)) }
                if (friends.isEmpty()) item {
                    Txt("Henüz arkadaşın yok. Yukarıdaki arama çubuğuna arkadaşının kullanıcı adını yaz ya da kendininkini paylaş.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                }
                items(friends, key = { "f" + it.f.id }) { r ->
                    PersonRow(
                        r.p,
                        r.p?.presence?.ifBlank { null } ?: "@${r.p?.username ?: "…"}",
                        onClick = { ui.navigate(Routes.friend(r.f.other(myUid))) },
                        subtitleColor = if (r.p?.online == true) androidx.compose.ui.graphics.Color(0xFF18B36B) else null,
                    ) {
                        IconBtn(AdtIcons.Comment, "Mesaj", { ui.navigate(Routes.chat(r.f.other(myUid))) }, tint = c.accent, size = 40.dp, iconSize = 20.dp)
                    }
                }
                if (sent.isNotEmpty()) {
                    item { Spacer(Modifier.height(18.dp)); SectionTitle("Gönderdiğin istekler"); Spacer(Modifier.height(6.dp)) }
                    items(sent, key = { "out" + it.f.id }) { r ->
                        PersonRow(r.p, "Yanıt bekleniyor") {
                            Txt("İPTAL", AdtTheme.type.label, color = c.muted, modifier = Modifier.press(label = "İsteği iptal et") {
                                app.appScope.launch { runCatching { app.social.remove(r.f) }.onSuccess { reload++ } }
                            }.padding(8.dp))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

@Composable
private fun PersonRow(p: Profile?, subtitle: String, onClick: (() -> Unit)? = null, subtitleColor: androidx.compose.ui.graphics.Color? = null, trailing: @Composable () -> Unit) {
    val c = AdtTheme.colors
    Column {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.press(label = p?.display ?: "Arkadaş", onClick = onClick) else Modifier)
                .padding(horizontal = 20.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(p?.display ?: "?", p?.avatar, 46.dp, online = p?.online == true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(p?.display ?: "Bilinmeyen", AdtTheme.type.title, maxLines = 1)
                Txt(subtitle, AdtTheme.type.caption, color = subtitleColor ?: c.muted, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { trailing() }
        }
    }
}

// ================================================================== arkadaş sayfası

private data class FriendPage(
    val f: Friendship,
    val p: Profile?,
    val recs: List<SharedItem>,
    val moments: List<SharedItem>,
    /** Öneri ya da anılar okunamadıysa (boş liste ile karışmasın) */
    val partialError: Boolean = false,
)

@Composable
fun FriendScreen(friendUid: String) {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val user by app.account.user.collectAsState()
    val me by app.social.me.collectAsState()
    val session by app.listen.session.collectAsState()
    val lovedSet by app.listen.loved.collectAsState()
    val player by app.player.state.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var live by remember { mutableStateOf<LiveState?>(null) }
    var invite by remember { mutableStateOf<Social.Invite?>(null) }
    var dismissedInvite by remember { mutableStateOf(0L) }
    var mixBusy by remember { mutableStateOf(false) }
    var inviteBusy by remember { mutableStateOf(false) }
    // Kalp patlaması: başlıktaki kalbin ve karttaki yerinin ekrandaki konumları
    val reduceMotion = AdtTheme.reduceMotion
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var heartOrigin by remember { mutableStateOf(Offset.Zero) }
    var badgeCenter by remember { mutableStateOf(Offset.Zero) }
    var layerOrigin by remember { mutableStateOf(Offset.Zero) }
    var burstKey by remember { mutableIntStateOf(0) }
    var bursting by remember { mutableStateOf(false) }
    val burst = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(burstKey) {
        if (burstKey == 0) return@LaunchedEffect
        bursting = true
        burst.snapTo(0f)
        launch {
            delay((HEART_BURST_MS * 0.22f).toLong())
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        }
        burst.animateTo(1f, androidx.compose.animation.core.tween(HEART_BURST_MS, easing = androidx.compose.animation.core.LinearEasing))
        bursting = false
    }

    if (user == null) { NeedAccount("Arkadaş", "Önce giriş yap."); return }
    val myUid = user!!.uid

    val state by produceState<Load<FriendPage>>(Load.Loading, friendUid, reload) {
        value = runCatching {
            val f = app.social.friendship(friendUid) ?: error("Bu kişiyle arkadaş değilsiniz.")
            if (!f.accepted) error("Arkadaşlık isteği henüz kabul edilmedi.")
            coroutineScope {
                val p = async { app.social.profile(friendUid, fresh = true) }
                val r = async { runCatching { app.social.recs(f) } }
                val m = async { runCatching { app.social.moments(f) } }
                val rr = r.await(); val mm = m.await()
                FriendPage(f, p.await(), rr.getOrDefault(emptyList()), mm.getOrDefault(emptyList()), rr.isFailure || mm.isFailure)
            }
        }.fold({ Load.Ok(it) }, { Load.Err(cloudMessage(it)) })
    }

    // Arkadaş şu an dinletiyor mu? (sayfa açıkken 5 sn'de bir bak)
    val pair = Social.pairId(myUid, friendUid)
    LaunchedEffect(pair) {
        while (true) {
            live = runCatching { app.social.readLive(pair) }.getOrNull()?.takeIf { it.alive }
            invite = runCatching { app.social.readInvite(pair) }.getOrNull()
            delay(8000)
        }
    }

    when (val s = state) {
        Load.Loading -> Column(Modifier.fillMaxSize()) { ScreenHeader("Arkadaş", null, onBack = { ui.back() }); com.alideniz.adtmusic.ui.components.SkeletonRows(6) }
        is Load.Err -> Column(Modifier.fillMaxSize()) {
            ScreenHeader("Arkadaş", null, onBack = { ui.back() })
            MessageBlock("Açılamadı", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
        }
        is Load.Ok -> {
            val d = s.data
            val name = d.p?.display ?: "Arkadaşın"
            val inSession = session?.pair == pair
            /** Davet et ve dinletmeye başla. [justStarted]: şarkı az önce açıldı (oynatıcı durumu henüz gelmemiş olabilir). */
            fun startInvite(justStarted: Boolean) {
                if (inSession) return // zaten birlikte dinleniyor: yeni şarkı arkadaşta da kendiliğinden açılır
                if (!justStarted && player.current == null) { app.toast("Önce bir şarkı çal, $name de onu dinlesin"); return }
                if (inviteBusy) return
                inviteBusy = true
                // Önce davet gitsin; gidemezse oturum hiç başlamasın ("bekleniyor"da asılı kalmasın)
                app.appScope.launch {
                    runCatching { app.social.inviteToListen(d.f) }
                        .onSuccess {
                            app.listen.startHosting(pair, friendUid, name)
                            app.toast("Davet gönderildi. $name katılınca burada göreceksin.")
                        }
                        .onFailure { app.toast(cloudMessage(it)) }
                    inviteBusy = false
                }
            }
            Box(Modifier.fillMaxSize().onGloballyPositioned { layerOrigin = it.boundsInRoot().topLeft }) {
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                item {
                    Spacer(Modifier.statusBarsPadding().height(com.alideniz.adtmusic.ui.components.DETAIL_BAR + 6.dp))
                    FriendHero(
                        name = name,
                        subtitle = d.p?.let { listOfNotNull("@${it.username}", it.presence.ifBlank { null }).joinToString(" · ") },
                        friendAvatar = d.p?.avatar,
                        online = d.p?.online == true,
                        myName = me?.display ?: "Sen",
                        myAvatar = me?.avatar,
                        loved = friendUid in lovedSet,
                        // Kalp uçarken kartta henüz görünmesin; uçuşun sonunda yerine "oturur"
                        showBadge = !bursting || burst.value > 0.86f,
                        onBadgePlaced = { badgeCenter = it },
                    )
                    Spacer(Modifier.height(18.dp))
                    d.p?.top?.takeIf { it.isNotEmpty() }?.let {
                        TopArtists("${name.uppercase(java.util.Locale("tr"))} EN ÇOK BUNLARI DİNLİYOR", it)
                        Spacer(Modifier.height(18.dp))
                    }

                    // Birlikte dinleme durumu: her adım açıkça yazsın
                    val l = live
                    val inv = invite
                    val ses = session
                    when {
                        inSession && ses != null && ses.hosting -> {
                            val (title, sub) = when (ses.guest) {
                                "joined" -> "$name katıldı · birlikte dinliyorsunuz" to "Sen şarkı seçiyorsun, aynısı onda da çalıyor."
                                "declined" -> "$name davetini reddetti" to "Bitir'e basıp sonra yeniden davet edebilirsin."
                                "left" -> "$name ayrıldı" to "Bitir'e basıp yeniden davet edebilirsin."
                                else -> "Davet gönderildi · bekleniyor" to "${name.yonelme()} bildirim gider: uygulaması açıksa ya da müzik dinliyorsa birkaç saniyede, tamamen kapalıysa en geç ~15 dk'da (onun Ayarlar'ında \"Davetler her zaman anında\" açıksa yine birkaç saniyede). \"Katıl\" deyince burada \"katıldı\" yazar."
                            }
                            ListenStatusCard(title, sub, ses.guest == "joined", primary = "Bitir" to { app.listen.stop() }) {
                                if (ses.guest == "joined") Row(verticalAlignment = Alignment.CenterVertically) {
                                    Txt("Kalp gönder", AdtTheme.type.caption, color = androidx.compose.ui.graphics.Color(0xBFF4F2EE), modifier = Modifier.weight(1f))
                                    HeartButton(tint = if (c.isLove) c.accent else androidx.compose.ui.graphics.Color(0xFFFF3D6E), size = 26.dp)
                                }
                            }
                        }
                        inSession && ses != null -> ListenStatusCard(
                            "$name ile birlikte dinliyorsunuz",
                            (l?.song?.let { "Şu an: ${it.title} · ${it.artist}. " } ?: "") + "Şarkıyı $name yönetir; sen durdurursan ya da sararsan hemen tekrar ona uyar. Bir şarkıyı sıraya eklersen $name ile ortak sıraya girer.",
                            true, primary = "Ayrıl" to { app.listen.stop() },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Txt("Kalp gönder", AdtTheme.type.caption, color = androidx.compose.ui.graphics.Color(0xBFF4F2EE), modifier = Modifier.weight(1f))
                                HeartButton(tint = if (c.isLove) c.accent else androidx.compose.ui.graphics.Color(0xFFFF3D6E), size = 26.dp)
                            }
                            SyncFineTune()
                        }
                        inv != null && inv.from == friendUid && inv.at > maxOf(dismissedInvite, app.social.inviteDismissedAt(pair)) && l != null && l.host == friendUid -> ListenStatusCard(
                            "$name seni birlikte dinlemeye çağırıyor",
                            l.song?.let { "Şu an çalıyor: ${it.title} · ${it.artist}" } ?: "Katılınca onun çaldığı şarkı sende de çalar.",
                            false,
                            primary = "Katıl" to { app.listen.join(pair, friendUid, name); ui.openPlayer() },
                            // Yalnızca bu cihazda gizler; karşı tarafa "reddetti" gitmez
                            secondary = "Şimdi değil" to { app.social.dismissInvite(pair); dismissedInvite = com.alideniz.adtmusic.data.cloud.CloudClock.now() },
                        )
                        l != null && l.host == friendUid && l.song != null -> ListenStatusCard(
                            "$name şu an müzik dinletiyor", "${l.song.title} · ${l.song.artist}", false,
                            primary = "Katıl" to { app.listen.join(pair, friendUid, name); ui.openPlayer() },
                        )
                    }

                    // Love: sevgilim işareti, bizim şarkımız, birlikte geçen süre
                    LoveSection(pair, friendUid, name, onListenTogether = { startInvite(true) })

                    // İşlemler
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn(if (inSession) (if (session?.hosting == true) "Bitir" else "Ayrıl") else "Birlikte dinle", {
                                if (inSession) { app.listen.stop(); return@Btn }
                                startInvite(false)
                            }, Modifier.fillMaxWidth(), icon = AdtIcons.Radio, style = BtnStyle.ACCENT)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionTile(AdtIcons.Cassette, if (mixBusy) "Açılıyor…" else "Mixtape", Modifier.weight(1f)) {
                                if (mixBusy) return@ActionTile
                                mixBusy = true
                                app.appScope.launch {
                                    runCatching {
                                        // Eski kod silinmişse (biri ayrıldıysa) yenisini kur
                                        // Yalnızca eski Mixtape gerçekten yoksa ya da başkasıyla dolduysa yenisini kur;
                                        // ağ hatasında ikinci bir Mixtape açma (ikiniz farklı listelere bakarsınız)
                                        val old = d.f.mixtape
                                        val joined = old?.let {
                                            try { app.blends.join(it) } catch (e: com.alideniz.adtmusic.data.cloud.FirebaseApi.CloudException) {
                                                if (e.code == "NOT_FOUND" || e.code == "FULL" || e.code == "BAD_CODE") null else throw e
                                            }
                                        }
                                        joined?.code ?: app.blends.join(app.social.startMixtape(d.f.copy(mixtape = null))).code
                                    }.onSuccess { ui.navigate(Routes.blend(it)) }.onFailure { app.toast(cloudMessage(it)) }
                                    mixBusy = false
                                }
                            }
                            ActionTile(AdtIcons.Share, "Şarkı öner", Modifier.weight(1f)) {
                                val song = player.current
                                if (song == null) app.toast("Çalan şarkı yok. Herhangi bir şarkının ⋯ menüsünden \"Arkadaşına öner\"i de kullanabilirsin.")
                                else ui.show(SheetSpec.Input("${name.yonelme()} not (isteğe bağlı)", "", "Öner", placeholder = "Neden sevdin? (boş bırakabilirsin)") { note ->
                                    app.appScope.launch {
                                        runCatching { app.social.recommend(d.f, song, note) }
                                            .onSuccess { app.toast("\"${song.title}\" önerildi"); reload++ }
                                            .onFailure { app.toast(cloudMessage(it)) }
                                    }
                                })
                            }
                            ActionTile(AdtIcons.Moment, "Anı paylaş", Modifier.weight(1f)) {
                                val song = player.current
                                if (song == null) { app.toast("Anı için bir şarkı çalıyor olmalı"); return@ActionTile }
                                val pos = app.player.positionMs()
                                ui.show(SheetSpec.Input("${mmss(pos)} anı: ne hissettirdi?", "", "Paylaş", placeholder = "Bu an sana ne hatırlatıyor?") { note ->
                                    app.appScope.launch {
                                        runCatching { app.social.shareMoment(d.f, song, pos, note) }
                                            .onSuccess { app.toast("Anı paylaşıldı"); reload++ }
                                            .onFailure { app.toast(cloudMessage(it)) }
                                    }
                                })
                            }
                        }
                    }
                    if (!inSession) Txt(
                        "Birlikte dinlerken şarkıyı sen seçersin, ${name.tamlayan()} telefonunda da aynı anda çalar.",
                        AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    SectionTitle("Öneriler")
                    Spacer(Modifier.height(6.dp))
                    Line()
                    if (d.partialError) Txt("Öneriler ve anılar şu an yüklenemedi. Aşağı çekip ya da sayfayı yeniden açıp tekrar dene.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                    else if (d.recs.isEmpty()) Txt("Henüz öneri yok. Birbirinize şarkı önerin.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                }
                items(d.recs, key = { "r" + it.id }) { r ->
                    SharedRow(r, if (r.from == myUid) "Sen önerdin" else "$name önerdi", onPlay = { app.player.playRadio(r.song) }, mine = r.from == myUid) {
                        app.appScope.launch { runCatching { app.social.deleteItem(d.f, "recs", r.id) }.onSuccess { reload++ } }
                    }
                }
                item {
                    Spacer(Modifier.height(24.dp))
                    SectionTitle("Ortak anılar")
                    Spacer(Modifier.height(6.dp))
                    Line()
                    if (d.moments.isEmpty() && !d.partialError) Txt("Bir şarkının tam o anını paylaşın: \"Anı paylaş\".", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                }
                items(d.moments, key = { "m" + it.id }) { m ->
                    SharedRow(m, "${if (m.from == myUid) "Sen" else name} · ${mmss(m.positionMs)}", onPlay = { app.player.playAt(m.song, m.positionMs); ui.openPlayer() }, mine = m.from == myUid) {
                        app.appScope.launch { runCatching { app.social.deleteItem(d.f, "moments", m.id) }.onSuccess { reload++ } }
                    }
                }
                item {
                    Spacer(Modifier.height(28.dp))
                    Txt(
                        "ARKADAŞLIKTAN ÇIKAR", AdtTheme.type.label, color = c.muted,
                        modifier = Modifier.padding(horizontal = 20.dp).press(label = "Arkadaşlıktan çıkar") {
                            ui.show(SheetSpec.Confirm("Arkadaşlıktan çıkarılsın mı?", "Öneriler, ortak anılar ve mesajlar da silinir.", "Çıkar") {
                                app.appScope.launch {
                                    if (inSession) app.listen.stop(silent = true)
                                    runCatching { app.social.remove(d.f) }.onSuccess { ui.back() }.onFailure { app.toast(cloudMessage(it)) }
                                }
                            })
                        }.padding(vertical = 10.dp),
                    )
                    Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
                }
            }
            DetailBar(name, listState, { ui.back() }, from = 180.dp, fillFrom = 8.dp) {
                // Sevgilim işareti (yalnızca bu telefonda): başlıkta küçük kalp. Basınca ekranda kalp patlar,
                // sonra profil kartındaki yerine uçup oturur. Yazı yok.
                val isLoved = friendUid in lovedSet
                IconBtn(
                    if (isLoved) AdtIcons.HeartFilled else AdtIcons.Heart, if (isLoved) "Sevgilim işaretini kaldır" else "Sevgilim olarak işaretle",
                    {
                        app.listen.setLoved(friendUid, !isLoved)
                        if (!isLoved && !reduceMotion) burstKey++
                    },
                    modifier = Modifier.onGloballyPositioned { heartOrigin = it.boundsInRoot().center },
                    tint = if (isLoved) c.accent else c.ink,
                )
                IconBtn(AdtIcons.Comment, "Mesaj", { ui.navigate(Routes.chat(friendUid)) })
                IconBtn(AdtIcons.Refresh, "Yenile", { reload++ })
            }
            // Kalp patlaması (Sevgilim işaretlenince; dokunmaları engellemez)
            if (bursting) HeartBurstLayer(
                burst.value,
                origin = heartOrigin - layerOrigin,
                target = (if (badgeCenter != Offset.Zero) badgeCenter else heartOrigin) - layerOrigin,
                modifier = Modifier.fillMaxSize(),
            )
            }
        }
    }
}

@Composable
private fun ListenStatusCard(
    title: String,
    subtitle: String,
    live: Boolean,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    val c = AdtTheme.colors
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val dot by pulse.animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "dot")
    // Premium: koyu degrade zemin, köşede vurgu renginde yumuşak ışık; Love'da gül/şarap
    val love = c.isLove
    val bg = if (love) androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF2A0A15), androidx.compose.ui.graphics.Color(0xFF5E0B24)))
    else androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF141414), androidx.compose.ui.graphics.Color(0xFF242424)))
    val fg = androidx.compose.ui.graphics.Color(0xFFF4F2EE)
    val glow = c.accent
    Column(
        Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp).fillMaxWidth().clip(premiumShape()).background(bg)
            .drawBehind {
                drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), androidx.compose.ui.graphics.Color.Transparent), Offset(size.width, 0f), size.width * 0.7f), size.width * 0.7f, Offset(size.width, 0f))
            }
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (live) com.alideniz.adtmusic.ui.components.PlayingBars(c.accent, playing = true, modifier = Modifier.size(14.dp))
            else Box(Modifier.size(10.dp).clip(CircleShape).background(fg.copy(alpha = 0.5f * dot)))
            Spacer(Modifier.width(8.dp))
            Txt(if (live) "CANLI" else "BİRLİKTE DİNLE", AdtTheme.type.label, color = if (live) c.accent else fg.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(10.dp))
        Txt(title, AdtTheme.type.title, color = fg)
        Txt(subtitle, AdtTheme.type.caption, color = fg.copy(alpha = 0.72f))
        if (extra != null) {
            Spacer(Modifier.height(10.dp))
            extra()
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.clip(CircleShape).background(c.accent).press(label = primary.first, onClick = primary.second).padding(horizontal = 20.dp, vertical = 11.dp)) {
                Txt(primary.first, AdtTheme.type.bodyStrong, color = c.onAccent)
            }
            secondary?.let { (label, act) ->
                Box(Modifier.clip(CircleShape).border(1.dp, fg.copy(alpha = 0.45f), CircleShape).press(label = label, onClick = act).padding(horizontal = 20.dp, vertical = 11.dp)) {
                    Txt(label, AdtTheme.type.bodyStrong, color = fg)
                }
            }
        }
    }
}

/** Simge üstte, ad altta: yan yana duran küçük işlem kutusu. */
@Composable
private fun ActionTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = AdtTheme.colors
    Column(
        modifier.clip(premiumShape(16.dp)).background(c.surface).press(label = label, onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AdtIcon(icon, null, tint = c.accent, size = 24.dp)
        Spacer(Modifier.height(8.dp))
        Txt(label, AdtTheme.type.caption, maxLines = 1)
    }
}

@Composable
private fun SharedRow(item: SharedItem, who: String, onPlay: () -> Unit, mine: Boolean = true, onDelete: () -> Unit) {
    val c = AdtTheme.colors
    Column {
        Row(
            Modifier.fillMaxWidth().press(label = item.song.title, onClick = onPlay).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(item.song.thumbnail, Modifier.size(52.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(item.song.title, AdtTheme.type.bodyStrong, maxLines = 1)
                Txt("${item.song.artist} · $who · ${agoShort(item.at)}", AdtTheme.type.caption, color = c.muted, maxLines = 1)
                if (item.note.isNotBlank()) Txt("“${item.note}”", AdtTheme.type.body, maxLines = 3)
            }
            // Yalnızca kendi eklediğini silebilirsin (arkadaşının önerisi/anısı ona ait)
            if (mine) IconBtn(AdtIcons.Trash, "Sil", onDelete, tint = c.faint, size = 40.dp, iconSize = 18.dp)
        }
    }
}

// ================================================================== "Arkadaşına öner" paneli

@Composable
fun RecommendContent(spec: SheetSpec.Recommend, ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val user by app.account.user.collectAsState()
    var note by remember { mutableStateOf("") }
    val myUid = user?.uid
    val friends by produceState<List<FriendRow>?>(null, myUid) {
        value = if (myUid == null) emptyList() else runCatching {
            app.social.friendships().filter { it.accepted }.map { f -> FriendRow(f, runCatching { app.social.profile(f.other(myUid)) }.getOrNull()) }
        }.getOrDefault(emptyList())
    }
    Column(Modifier.navigationBarsPadding()) {
        Txt("Arkadaşına öner", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp))
        Txt("${spec.song.title} · ${spec.song.artist}", AdtTheme.type.caption, color = c.muted, maxLines = 1, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(12.dp))
        if (myUid == null) {
            Txt("Öneri göndermek için hesap gerekiyor.", AdtTheme.type.body, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(10.dp))
            Btn("Hesap aç", { ui.navigate(Routes.account("signup")) }, Modifier.padding(horizontal = 24.dp).fillMaxWidth(), style = BtnStyle.ACCENT)
            return@Column
        }
        TextInput(note, { note = it.take(200) }, "Not ekle (isteğe bağlı)", Modifier.padding(horizontal = 24.dp), style = AdtTheme.type.body)
        Spacer(Modifier.height(8.dp))
        when (val list = friends) {
            null -> LoadingBlock()
            else -> if (list.isEmpty()) {
                Txt("Henüz arkadaşın yok.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(24.dp))
                Btn("Arkadaş ekle", { ui.navigate(Routes.FRIENDS) }, Modifier.padding(horizontal = 24.dp).fillMaxWidth(), style = BtnStyle.OUTLINE)
            } else Column(Modifier.heightIn(max = 380.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                list.forEach { r ->
                    PersonRow(r.p, "@${r.p?.username ?: ""}", onClick = {
                        app.appScope.launch {
                            runCatching { app.social.recommend(r.f, spec.song, note) }
                                .onSuccess { app.toast("${r.p?.display?.yonelme() ?: "Arkadaşına"} önerildi") }
                                .onFailure { app.toast(cloudMessage(it)) }
                        }
                        ui.dismiss()
                    }) { AdtIcon(AdtIcons.Share, null, tint = c.accent, size = 20.dp) }
                }
            }
        }
    }
}

// ================================================================== birlikte dinleme şeridi

/** Birlikte dinlerken mini oynatıcının üstünde duran ince şerit. Sevgiliyle dinlerken gül renkli ve kalpli. */
@Composable
fun ListenBanner(modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val s by app.listen.session.collectAsState()
    val loved by app.listen.loved.collectAsState()
    val session = s ?: return
    val love = c.isLove || session.friendUid in loved
    val fg = if (love) androidx.compose.ui.graphics.Color.White else c.onAccent
    val together = !session.hosting || session.guest == "joined"
    val reduce = AdtTheme.reduceMotion
    // Love: kalp atışı gibi atan simge
    val beat = androidx.compose.animation.core.rememberInfiniteTransition(label = "beat")
    val pulse by beat.animateFloat(
        1f, 1.18f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.keyframes {
                durationMillis = 1100
                1f at 0; 1.18f at 140; 1f at 280; 1.12f at 420; 1f at 600
            },
        ), label = "pulse",
    )
    Row(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(AdtTheme.shape)
            .then(if (love) Modifier.background(LoveGradient) else Modifier.background(c.accent))
            .press(label = "Arkadaş sayfası") { ui.navigate(Routes.friend(session.friendUid)) }
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdtIcon(
            if (love) AdtIcons.HeartFilled else AdtIcons.Radio, null, tint = fg, size = 18.dp,
            modifier = Modifier.graphicsLayer { val k = if (love && !reduce) pulse else 1f; scaleX = k; scaleY = k },
        )
        Spacer(Modifier.width(10.dp))
        Txt(
            when {
                !session.hosting -> if (love) "${session.friendName} ile birlikte dinliyorsunuz ♥" else "${session.friendName} ile birlikte dinliyorsunuz · o seçiyor"
                session.guest == "joined" -> if (love) "${session.friendName} burada · birlikte dinliyorsunuz ♥" else "${session.friendName} katıldı · birlikte dinliyorsunuz"
                session.guest == "declined" -> "${session.friendName} davetini reddetti"
                session.guest == "left" -> "${session.friendName} ayrıldı"
                else -> "Davet gönderildi · ${session.friendName} bekleniyor…"
            },
            AdtTheme.type.caption, color = fg, maxLines = 1, modifier = Modifier.weight(1f),
        )
        if (together) HeartButton(tint = fg, size = 18.dp)
        val endLabel = if (session.hosting) "BİTİR" else "AYRIL"
        Txt(endLabel, AdtTheme.type.label, color = fg, modifier = Modifier.press(label = endLabel) { app.listen.stop() }.padding(horizontal = 8.dp, vertical = 8.dp))
    }
}

// ================================================================== arkadaş yorumları

private fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, (ms / 1000) % 60)

/** Yorumlar panelinin "Arkadaşlar" sekmesi: sadece arkadaşların görür, saniyeli yorum. */
@Composable
fun FriendCommentsPane(song: com.alideniz.adtmusic.data.Song) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val player by app.player.state.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var text by remember(song.id) { mutableStateOf("") }
    var withTime by remember(song.id) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val playingThis = player.current?.id == song.id
    var loadError by remember { mutableStateOf<String?>(null) }
    val list by produceState<List<com.alideniz.adtmusic.data.cloud.SongComment>?>(null, song.id, reload) {
        value = null
        loadError = null
        value = runCatching { app.social.songComments(song.id) }
            .onFailure { loadError = cloudMessage(it) }
            .getOrDefault(emptyList())
    }

    fun send() {
        val t = text.trim()
        if (t.isEmpty() || busy) return
        busy = true
        val pos = if (playingThis && withTime) app.player.positionMs() else -1L
        scope.launch {
            runCatching { app.social.addComment(song, t, pos) }
                .onSuccess { text = ""; reload++ }
                .onFailure { app.toast(cloudMessage(it)) }
            busy = false
        }
    }

    Column(Modifier.padding(horizontal = 24.dp)) {
        TextInput(
            text, { text = it.take(200) }, "Arkadaşlarına bir şey yaz…", style = AdtTheme.type.body, onSubmit = { send() },
            trailing = { IconBtn(AdtIcons.Share, "Gönder", { send() }, tint = c.accent, size = 40.dp, iconSize = 20.dp) },
        )
        if (playingThis) {
            Row(
                Modifier.padding(top = 6.dp).press(label = "Saniyeyi ekle") { withTime = !withTime }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(14.dp).border(1.5.dp, c.ink).background(if (withTime) c.accent else androidx.compose.ui.graphics.Color.Transparent))
                Spacer(Modifier.width(8.dp))
                Txt("Şu anki saniyeye bağla (${clock(app.player.positionMs())})", AdtTheme.type.caption, color = c.muted)
            }
        }
        Txt("Sadece arkadaşların görür.", AdtTheme.type.caption, color = c.faint, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
    }
    Line()
    when (val l = list) {
        null -> LoadingBlock()
        else -> if (loadError != null) {
            MessageBlock("Yorumlar yüklenemedi", loadError!!, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
        } else if (l.isEmpty()) {
            Txt(
                "Bu şarkıya henüz arkadaşların bir şey yazmamış. İlk sen yaz.",
                AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(24.dp),
            )
        } else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 460.dp)) {
            items(l, key = { "${it.uid}-${it.at}" }) { cm ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
                    UserAvatar(cm.name, cm.avatar, 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt(cm.name, AdtTheme.type.bodyStrong, maxLines = 1)
                            if (cm.positionMs >= 0) {
                                Spacer(Modifier.width(8.dp))
                                Txt(
                                    clock(cm.positionMs), AdtTheme.type.label, color = c.accent,
                                    modifier = Modifier.press(label = "O saniyeye git") {
                                        if (playingThis) app.player.seekTo(cm.positionMs) else app.player.playAt(song, cm.positionMs)
                                    },
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Txt(agoShort(cm.at), AdtTheme.type.caption, color = c.faint)
                        }
                        Txt(cm.text, AdtTheme.type.body)
                    }
                    if (cm.mine) IconBtn(AdtIcons.Trash, "Sil", {
                        scope.launch { runCatching { app.social.deleteComment(song, cm.at) }.onSuccess { reload++ } }
                    }, tint = c.faint, size = 36.dp, iconSize = 16.dp)
                }
            }
        }
    }
}

/**
 * Oynatıcının üstünde: şarkı bir arkadaşın yorum bıraktığı saniyeye gelince
 * profil resmiyle küçük bir baloncuk 4 saniye görünür (bütün oynatıcı stillerinde).
 */
@Composable
fun FriendCommentBubble(modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val now by app.social.nowComments.collectAsState()
    val player by app.player.state.collectAsState()
    var shown by remember { mutableStateOf<com.alideniz.adtmusic.data.cloud.SongComment?>(null) }
    val data = now
    LaunchedEffect(data, player.current?.id) {
        shown = null // şarkı değişince eski baloncuk kalmasın
        val (id, list) = data ?: return@LaunchedEffect
        val timed = list.filter { it.positionMs >= 0 && !it.mine }
        if (timed.isEmpty() || player.current?.id != id) return@LaunchedEffect
        val done = HashSet<String>()
        val queue = ArrayDeque<com.alideniz.adtmusic.data.cloud.SongComment>()
        var shownAt = 0L
        try {
            while (true) {
                val pos = app.player.positionMs()
                // O saniyeye gelen yorumlar sıraya girer (aynı anda birden fazla varsa sırayla gösterilir)
                timed.filter { "${it.uid}-${it.at}" !in done && pos in it.positionMs..(it.positionMs + 1500) }.forEach {
                    done += "${it.uid}-${it.at}"; queue.addLast(it)
                }
                val now = System.currentTimeMillis()
                if (shown != null && now - shownAt > 4000) shown = null
                if (shown == null && queue.isNotEmpty()) { shown = queue.removeFirst(); shownAt = now }
                delay(300)
            }
        } finally {
            shown = null
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = shown != null,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { -it / 2 },
        exit = androidx.compose.animation.fadeOut(),
        modifier = modifier,
    ) {
        val s = shown ?: return@AnimatedVisibility
        Row(
            Modifier.padding(horizontal = 16.dp).clip(AdtTheme.shape).background(c.ink).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(s.name, s.avatar, 30.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Txt("${s.name} · ${clock(s.positionMs)}", AdtTheme.type.caption, color = c.accent, maxLines = 1)
                Txt(s.text, AdtTheme.type.bodyStrong, color = c.paper, maxLines = 3)
            }
        }
    }
}

// ================================================================== profil vitrini

/** "En çok dinlediği 3 sanatçı" vitrini: numaralı kartlar, dokununca sanatçı sayfası. */
@Composable
internal fun TopArtists(title: String, artists: List<String>, modifier: Modifier = Modifier) {
    if (artists.isEmpty()) return
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    Column(modifier.padding(horizontal = 20.dp)) {
        Txt(title, AdtTheme.type.label, color = c.muted)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            artists.take(3).forEachIndexed { i, a ->
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(AdtTheme.shape).background(if (i == 0) c.accent else c.surface)
                        .press(label = a) { ui.navigate(Routes.artist(a, null)) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt("${i + 1}", AdtTheme.type.headline, color = if (i == 0) c.onAccent else c.accent)
                    Spacer(Modifier.width(8.dp))
                    Txt(a, AdtTheme.type.bodyStrong, color = if (i == 0) c.onAccent else c.ink, maxLines = 2)
                }
            }
        }
    }
}

// ================================================================== profil düzenleme

/** Profil resmi, ad ve kullanıcı adı tek yerde; "Kaydet" ile hepsi birlikte kaydedilir. */
@Composable
fun ProfileEditScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val me by app.social.me.collectAsState()

    if (!app.account.available || user == null) {
        NeedAccount("Profil", "Profil resmi ve kullanıcı adı için hesap gerekiyor.")
        return
    }
    LaunchedEffect(Unit) {
        if (app.social.me.value == null) runCatching { app.social.ensureProfile() }
        runCatching { app.social.updateTopArtists(force = true) }
    }
    var showTop by remember { mutableStateOf(app.social.showTop) }
    var showActivity by remember { mutableStateOf(app.social.showActivity) }

    val startName = user!!.name.ifBlank { me?.name.orEmpty() }
    var name by rememberSaveable(startName) { mutableStateOf(startName) }
    var username by rememberSaveable(me?.username) { mutableStateOf(me?.username.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        photoBusy = true
        scope.launch {
            runCatching {
                val bmp = withContext(Dispatchers.IO) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                } ?: error("Fotoğraf okunamadı")
                app.social.setAvatar(bmp)
            }.onSuccess { app.toast("Profil resmin güncellendi") }.onFailure { app.toast(cloudMessage(it)) }
            photoBusy = false
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val cleanU = Social.cleanUsername(username.removePrefix("@"))
    val changed = name.trim() != startName.trim() || (me != null && cleanU != me!!.username)

    fun save() {
        if (saving) return
        err = null
        if (name.isBlank()) { err = "Adın boş olamaz."; return }
        if (cleanU.length < 3) { err = "Kullanıcı adı en az 3 karakter olmalı (harf, rakam, _ ya da .)."; return }
        saving = true
        scope.launch {
            runCatching {
                if (name.trim() != startName.trim()) app.account.rename(name)
                if (me != null && cleanU != me!!.username) app.social.setUsername(cleanU)
            }.onSuccess { app.toast("Profilin kaydedildi"); ui.back() }.onFailure { err = cloudMessage(it) }
            saving = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
        ScreenHeader("Profili düzenle", "Arkadaşların seni böyle görür", onBack = { ui.back() })
        Spacer(Modifier.height(8.dp))
        // Büyük profil resmi: dokununca fotoğraf seç
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.press(label = "Profil resmini değiştir") { pick() }) {
                UserAvatar(name.ifBlank { me?.display ?: "?" }, me?.avatar, 112.dp)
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
        Spacer(Modifier.height(28.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Txt("AD", AdtTheme.type.label, color = c.muted)
            Spacer(Modifier.height(8.dp))
            TextInput(name, { name = it.take(24) }, "Adın", style = AdtTheme.type.bodyStrong)
            Spacer(Modifier.height(20.dp))
            Txt("KULLANICI ADI", AdtTheme.type.label, color = c.muted)
            Spacer(Modifier.height(8.dp))
            TextInput(
                username, { username = Social.cleanUsername(it.removePrefix("@")) }, "kullaniciadi",
                style = AdtTheme.type.bodyStrong,
                leading = { Txt("@", AdtTheme.type.bodyStrong, color = c.muted) },
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii,
            )
            Spacer(Modifier.height(6.dp))
            Txt("Arkadaşların seni bununla arar. Küçük harf, rakam, _ ve . kullanabilirsin.", AdtTheme.type.caption, color = c.muted)
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("Vitrin", AdtTheme.type.bodyStrong)
                    Txt("En çok dinlediğin 3 sanatçı profilinde görünsün", AdtTheme.type.caption, color = c.muted)
                }
                com.alideniz.adtmusic.ui.components.Toggle(showTop, { v ->
                    showTop = v
                    app.social.showTop = v
                    app.appScope.launch { runCatching { app.social.updateTopArtists(force = true) }.onFailure { app.toast(cloudMessage(it)) } }
                })
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("Etkinlik durumu", AdtTheme.type.bodyStrong)
                    Txt(
                        if (showActivity) "Arkadaşların çevrimiçi olduğunu ve son görülmeni görür"
                        else "Kapalı: kimse durumunu görmez, sen de başkalarınınkini göremezsin",
                        AdtTheme.type.caption, color = c.muted,
                    )
                }
                com.alideniz.adtmusic.ui.components.Toggle(showActivity, { v ->
                    showActivity = v
                    app.social.showActivity = v
                    app.appScope.launch { runCatching { app.social.touchPresence() } }
                })
            }
        }
        if (showTop) me?.top?.takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(12.dp))
            TopArtists("ARKADAŞLARIN BUNU GÖRÜR", it)
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            err?.let { Spacer(Modifier.height(12.dp)); Txt(it, AdtTheme.type.bodyStrong, color = c.accent) }
            Spacer(Modifier.height(24.dp))
            Btn(if (saving) "Kaydediliyor…" else "Kaydet", { save() }, Modifier.fillMaxWidth(), style = if (changed) BtnStyle.ACCENT else BtnStyle.OUTLINE)
            Spacer(Modifier.height(14.dp))
            Txt(
                "E-posta, şifre ve hesap silme: Ayarlar → Hesap", AdtTheme.type.caption, color = c.muted,
                modifier = Modifier.press(label = "Hesap ayarları") { ui.navigate(Routes.account()) }.padding(vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(LocalBottomInset.current + 32.dp))
    }
}
