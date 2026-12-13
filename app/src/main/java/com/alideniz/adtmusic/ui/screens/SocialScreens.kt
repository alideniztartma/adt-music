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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.cloud.Friendship
import com.alideniz.adtmusic.data.cloud.LiveState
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
fun UserAvatar(name: String, avatar: String?, size: Dp = 40.dp, modifier: Modifier = Modifier, online: Boolean = false) {
    if (online) {
        Box(modifier) {
            UserAvatar(name, avatar, size)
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
    } else Avatar(name.ifBlank { "?" }, modifier, size)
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
private fun NeedAccount(title: String, message: String) {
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
                null, Load.Loading -> item { LoadingBlock() }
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
            Spacer(Modifier.height(16.dp))
        }
        when (val s = state) {
            Load.Loading -> item { LoadingBlock() }
            is Load.Err -> item { MessageBlock("Yüklenemedi", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ }) }
            is Load.Ok -> {
                val incoming = s.data.filter { !it.f.accepted && it.f.from != myUid }
                val sent = s.data.filter { !it.f.accepted && it.f.from == myUid }
                val friends = s.data.filter { it.f.accepted }
                if (incoming.isNotEmpty()) {
                    item { SectionTitle("İstekler"); Spacer(Modifier.height(6.dp)); Line(color = c.ink) }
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
                item { SectionTitle("Arkadaşların"); Spacer(Modifier.height(6.dp)); Line(color = c.ink) }
                if (friends.isEmpty()) item {
                    Txt("Henüz arkadaşın yok. Yukarıdaki arama çubuğuna arkadaşının kullanıcı adını yaz ya da kendininkini paylaş.", AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp))
                }
                items(friends, key = { "f" + it.f.id }) { r ->
                    PersonRow(r.p, listOfNotNull("@${r.p?.username ?: "…"}", r.p?.presence?.ifBlank { null }).joinToString(" · "), onClick = { ui.navigate(Routes.friend(r.f.other(myUid))) }) {
                        IconBtn(AdtIcons.Comment, "Mesaj", { ui.navigate(Routes.chat(r.f.other(myUid))) }, tint = c.accent, size = 40.dp, iconSize = 20.dp)
                    }
                }
                if (sent.isNotEmpty()) {
                    item { Spacer(Modifier.height(18.dp)); SectionTitle("Gönderdiğin istekler"); Spacer(Modifier.height(6.dp)); Line() }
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
private fun PersonRow(p: Profile?, subtitle: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    val c = AdtTheme.colors
    Column {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.press(label = p?.display ?: "Arkadaş", onClick = onClick) else Modifier)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(p?.display ?: "?", p?.avatar, 46.dp, online = p?.online == true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(p?.display ?: "Bilinmeyen", AdtTheme.type.title, maxLines = 1)
                Txt(subtitle, AdtTheme.type.caption, color = c.muted, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { trailing() }
        }
        Line()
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
    val player by app.player.state.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var live by remember { mutableStateOf<LiveState?>(null) }
    var invite by remember { mutableStateOf<Social.Invite?>(null) }
    var dismissedInvite by remember { mutableStateOf(0L) }
    var mixBusy by remember { mutableStateOf(false) }
    var inviteBusy by remember { mutableStateOf(false) }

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
            delay(4000)
        }
    }

    when (val s = state) {
        Load.Loading -> Column(Modifier.fillMaxSize()) { ScreenHeader("Arkadaş", null, onBack = { ui.back() }); LoadingBlock() }
        is Load.Err -> Column(Modifier.fillMaxSize()) {
            ScreenHeader("Arkadaş", null, onBack = { ui.back() })
            MessageBlock("Açılamadı", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
        }
        is Load.Ok -> {
            val d = s.data
            val name = d.p?.display ?: "Arkadaşın"
            val inSession = session?.pair == pair
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    ScreenHeader(name, d.p?.let { listOfNotNull("@${it.username}", it.presence.ifBlank { null }).joinToString(" · ") }, onBack = { ui.back() }) {
                        IconBtn(AdtIcons.Comment, "Mesaj", { ui.navigate(Routes.chat(friendUid)) })
                        IconBtn(AdtIcons.Refresh, "Yenile", { reload++ })
                    }
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(name, d.p?.avatar, 84.dp, online = d.p?.online == true)
                        UserAvatar(me?.display ?: "Sen", me?.avatar, 56.dp, Modifier.offset(x = (-14).dp).border(3.dp, c.paper, CircleShape))
                    }
                    Spacer(Modifier.height(18.dp))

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
                                else -> "Davet gönderildi · bekleniyor" to "${name.yonelme()} bildirim gider (uygulaması açıksa ~1 dk, kapalıysa en geç ~15 dk). \"Katıl\" deyince burada \"katıldı\" yazar."
                            }
                            ListenStatusCard(title, sub, ses.guest == "joined", primary = "Bitir" to { app.listen.stop() })
                        }
                        inSession && ses != null -> ListenStatusCard(
                            "$name ile birlikte dinliyorsunuz",
                            (l?.song?.let { "Şu an: ${it.title} · ${it.artist}. " } ?: "") + "Şarkıyı $name yönetir; sen durdurursan ya da sararsan birkaç saniyede tekrar ona uyar.",
                            true, primary = "Ayrıl" to { app.listen.stop() },
                        )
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

                    // İşlemler
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Btn(if (inSession) (if (session?.hosting == true) "Bitir" else "Ayrıl") else "Birlikte dinle", {
                                if (inSession) { app.listen.stop(); return@Btn }
                                if (player.current == null) { app.toast("Önce bir şarkı çal, $name de onu dinlesin"); return@Btn }
                                if (inviteBusy) return@Btn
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
                            }, Modifier.weight(1f), icon = AdtIcons.Radio, style = BtnStyle.ACCENT)
                            Btn(if (mixBusy) "…" else "Mixtape", {
                                if (mixBusy) return@Btn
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
                            }, Modifier.weight(1f), icon = AdtIcons.Cassette, style = BtnStyle.OUTLINE)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Btn("Şarkı öner", {
                                val song = player.current
                                if (song == null) app.toast("Çalan şarkı yok. Herhangi bir şarkının ⋯ menüsünden \"Arkadaşına öner\"i de kullanabilirsin.")
                                else ui.show(SheetSpec.Input("${name.yonelme()} not (isteğe bağlı)", "", "Öner", placeholder = "Neden sevdin? (boş bırakabilirsin)") { note ->
                                    app.appScope.launch {
                                        runCatching { app.social.recommend(d.f, song, note) }
                                            .onSuccess { app.toast("\"${song.title}\" önerildi"); reload++ }
                                            .onFailure { app.toast(cloudMessage(it)) }
                                    }
                                })
                            }, Modifier.weight(1f), icon = AdtIcons.Share, style = BtnStyle.OUTLINE)
                            Btn("Anı paylaş", {
                                val song = player.current
                                if (song == null) { app.toast("Anı için bir şarkı çalıyor olmalı"); return@Btn }
                                val pos = app.player.positionMs()
                                ui.show(SheetSpec.Input("${mmss(pos)} anı: ne hissettirdi?", "", "Paylaş", placeholder = "Bu an sana ne hatırlatıyor?") { note ->
                                    app.appScope.launch {
                                        runCatching { app.social.shareMoment(d.f, song, pos, note) }
                                            .onSuccess { app.toast("Anı paylaşıldı"); reload++ }
                                            .onFailure { app.toast(cloudMessage(it)) }
                                    }
                                })
                            }, Modifier.weight(1f), icon = AdtIcons.Moment, style = BtnStyle.OUTLINE)
                        }
                    }
                    if (!inSession) Txt(
                        "Birlikte dinle: sen şarkı seçersin, ${name.tamlayan()} telefonunda da aynısı neredeyse aynı anda (1 sn içinde) çalar; hız ve ton da aynı olur. Ona bildirim gider (uygulaması kapalıysa en geç ~15 dk sürebilir); katılınca burada \"katıldı\" yazar.",
                        AdtTheme.type.caption, color = c.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    SectionTitle("Öneriler")
                    Spacer(Modifier.height(6.dp))
                    Line(color = c.ink)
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
                    Line(color = c.ink)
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
) {
    val c = AdtTheme.colors
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val dot by pulse.animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "dot")
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.ink).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (live) c.accent.copy(alpha = dot) else c.paper.copy(alpha = 0.5f * dot)))
            Spacer(Modifier.width(8.dp))
            Txt(if (live) "CANLI" else "BİRLİKTE DİNLE", AdtTheme.type.label, color = if (live) c.accent else c.paper.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(8.dp))
        Txt(title, AdtTheme.type.title, color = c.paper)
        Txt(subtitle, AdtTheme.type.caption, color = c.paper.copy(alpha = 0.75f))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.clip(AdtTheme.shape).background(c.accent).press(label = primary.first, onClick = primary.second).padding(horizontal = 18.dp, vertical = 10.dp)) {
                Txt(primary.first.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.onAccent)
            }
            secondary?.let { (label, act) ->
                Box(Modifier.clip(AdtTheme.shape).border(1.dp, c.paper.copy(alpha = 0.5f), AdtTheme.shape).press(label = label, onClick = act).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Txt(label.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = c.paper)
                }
            }
        }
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
        Line()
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

/** Birlikte dinlerken mini oynatıcının üstünde duran ince şerit. */
@Composable
fun ListenBanner(modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val s by app.listen.session.collectAsState()
    val session = s ?: return
    Row(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.accent)
            .press(label = "Arkadaş sayfası") { ui.navigate(Routes.friend(session.friendUid)) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdtIcon(AdtIcons.Radio, null, tint = c.onAccent, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Txt(
            when {
                !session.hosting -> "${session.friendName} ile birlikte dinliyorsunuz · o seçiyor"
                session.guest == "joined" -> "${session.friendName} katıldı · birlikte dinliyorsunuz"
                session.guest == "declined" -> "${session.friendName} davetini reddetti"
                session.guest == "left" -> "${session.friendName} ayrıldı"
                else -> "Davet gönderildi · ${session.friendName} bekleniyor…"
            },
            AdtTheme.type.caption, color = c.onAccent, maxLines = 1, modifier = Modifier.weight(1f),
        )
        val endLabel = if (session.hosting) "BİTİR" else "AYRIL"
        Txt(endLabel, AdtTheme.type.label, color = c.onAccent, modifier = Modifier.press(label = endLabel) { app.listen.stop() }.padding(start = 10.dp))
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

// ================================================================== sohbet

/** Arkadaşla kısa mesajlaşma. Açıkken 3 sn'de bir yenilenir; şarkı kartı da gönderilebilir. */
@Composable
fun ChatScreen(friendUid: String) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val player by app.player.state.collectAsState()
    if (user == null) { NeedAccount("Sohbet", "Mesajlaşmak için giriş yap."); return }
    val myUid = user!!.uid
    val pair = Social.pairId(myUid, friendUid)
    var text by rememberSaveable { mutableStateOf("") }
    var msgs by remember { mutableStateOf<List<com.alideniz.adtmusic.data.cloud.ChatMessage>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var poke by remember { mutableIntStateOf(0) }
    // Arkadaşın profili ve çevrimiçi durumu (20 sn'de bir tazelenir)
    val friend by produceState<Profile?>(null, friendUid) {
        while (true) {
            runCatching { app.social.profile(friendUid, fresh = true) }.getOrNull()?.let { value = it }
            delay(20_000)
        }
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    androidx.compose.runtime.DisposableEffect(pair) {
        app.social.openChat = pair
        onDispose { if (app.social.openChat == pair) app.social.openChat = null }
    }
    // Okuma tasarrufu: ilk açılışta ve 30 sn'de bir son 60 mesaj (ifadeler için), arada yalnızca yeni mesajlar
    LaunchedEffect(pair, poke) {
        var tick = 0
        while (true) {
            val cur = msgs
            if (cur == null || tick % 10 == 0) {
                runCatching { app.social.messages(pair) }
                    .onSuccess { new -> msgs = new; error = null; new.lastOrNull()?.let { app.social.prefsSeen(pair, it.at) } }
                    .onFailure { if (msgs == null) error = cloudMessage(it) }
            } else {
                val lastAt = cur.lastOrNull()?.at ?: 0L
                // 2 dk geriye bakarak sor (saat farkı olan telefondan gelen mesaj kaçmasın), kimlikle tekilleştir
                runCatching { app.social.messagesAfter(pair, lastAt - 120_000) }.onSuccess { new ->
                    val byId = new.associateBy { it.id }
                    val known = cur.map { it.id }.toHashSet()
                    val added = new.filter { it.id !in known }
                    // Son 2 dakikadaki mesajlara gelen ifadeleri de güncelle
                    val merged = cur.map { old -> byId[old.id]?.takeIf { it.reactions != old.reactions } ?: old }
                    if (added.isNotEmpty() || merged.indices.any { merged[it] !== cur[it] }) {
                        msgs = (merged + added).sortedBy { it.at }
                        if (added.isNotEmpty()) app.social.prefsSeen(pair, added.maxOf { it.at })
                    }
                }
            }
            tick++
            delay(3000)
        }
    }
    val count = msgs?.size ?: 0
    // Yeni mesajda en alta in; ama kullanıcı eski mesajları okuyorsa yerinden oynatma
    LaunchedEffect(count) {
        if (count == 0) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (lastVisible < 0 || lastVisible >= count - 4) listState.animateScrollToItem(count - 1)
    }
    var sending by remember { mutableStateOf(false) }

    fun send(song: com.alideniz.adtmusic.data.Song? = null) {
        val t = text.trim()
        if (t.isEmpty() && song == null) return
        if (song != null && sending) return // 🎵'ye iki kez basınca şarkı iki kez gitmesin
        if (song != null) sending = true
        text = ""
        scope.launch {
            runCatching { app.social.sendMessage(pair, t, song) }
                .onSuccess { poke++ }
                .onFailure { text = t; app.toast(cloudMessage(it)) }
            sending = false
        }
    }

    // Yazı alanı alt sekmelerin ve mini oynatıcının üstünde dursun; klavye açılınca klavyenin üstüne çıksın
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val bottomSpace = maxOf(imeBottom, LocalBottomInset.current)
    Column(Modifier.fillMaxSize().padding(bottom = bottomSpace)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(AdtIcons.Back, "Geri", { ui.back() })
            Row(
                Modifier.weight(1f).press(label = "Profil") { ui.navigate(Routes.friend(friendUid)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(friend?.display ?: "?", friend?.avatar, 36.dp, online = friend?.online == true)
                Spacer(Modifier.width(10.dp))
                Column {
                    Txt(friend?.display ?: "…", AdtTheme.type.title, maxLines = 1)
                    friend?.let {
                        Txt(
                            it.presence.ifBlank { "@${it.username}" }, AdtTheme.type.caption,
                            color = if (it.online) androidx.compose.ui.graphics.Color(0xFF18B36B) else c.muted, maxLines = 1,
                        )
                    }
                }
            }
        }
        Line(color = c.ink)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val l = msgs
            when {
                l == null && error != null -> MessageBlock("Açılamadı", error!!, icon = AdtIcons.Offline)
                l == null -> LoadingBlock()
                l.isEmpty() -> MessageBlock("Henüz mesaj yok", "İlk mesajı sen at. Çalan şarkıyı da 🎵 ile gönderebilirsin.", icon = AdtIcons.Comment)
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)) {
                    items(l, key = { it.id }) { m ->
                        ChatBubble(m, mine = m.from == myUid, myUid = myUid) { emoji ->
                            val current = m.reactions[myUid]
                            scope.launch {
                                runCatching { app.social.react(pair, m.id, if (current == emoji) null else emoji) }
                                    .onSuccess { poke++ }
                                    .onFailure { app.toast(cloudMessage(it)) }
                            }
                        }
                    }
                }
            }
        }
        Line()
        Row(Modifier.fillMaxWidth().background(c.paper).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(AdtIcons.Note, "Çalan şarkıyı gönder", {
                val s = player.current
                if (s == null) app.toast("Şu an çalan şarkı yok") else send(s)
            }, tint = if (player.current != null) c.accent else c.faint)
            TextInput(
                text, { text = it.take(500) }, "Mesaj yaz…", Modifier.weight(1f),
                style = AdtTheme.type.body, onSubmit = { send() },
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(c.accent).press(label = "Gönder") { send() },
                contentAlignment = Alignment.Center,
            ) { AdtIcon(AdtIcons.Share, null, tint = c.onAccent, size = 20.dp) }
        }
    }
}


private val REACTIONS = listOf("❤️", "😂", "😮", "😢", "🔥", "👍")

@Composable
private fun ChatBubble(m: com.alideniz.adtmusic.data.cloud.ChatMessage, mine: Boolean, myUid: String, onReact: (String) -> Unit) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    var picker by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    ) {
        // Uzun bas: ifade seç
        androidx.compose.animation.AnimatedVisibility(visible = picker) {
            Row(
                Modifier.padding(bottom = 4.dp).clip(CircleShape).background(c.ink).padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                REACTIONS.forEach { e ->
                    val chosen = m.reactions[myUid] == e
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(if (chosen) c.accent else androidx.compose.ui.graphics.Color.Transparent)
                            .press(label = e) { onReact(e); picker = false },
                        contentAlignment = Alignment.Center,
                    ) { androidx.compose.foundation.text.BasicText(e, style = AdtTheme.type.title) }
                }
            }
        }
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(AdtTheme.shape)
                .press(label = "İfade bırak", onLongClick = { picker = !picker }, onClick = { if (picker) picker = false })
                .background(if (mine) c.accent else c.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val fg = if (mine) c.onAccent else c.ink
            m.song?.let { s ->
                Row(
                    Modifier.press(label = s.title) { app.player.playRadio(s) }.padding(bottom = if (m.text.isNotBlank()) 6.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(s.thumbnail, Modifier.size(44.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Txt(s.title, AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
                        Txt(s.artist, AdtTheme.type.caption, color = fg.copy(alpha = 0.75f), maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    AdtIcon(AdtIcons.Play, "Çal", tint = fg, size = 20.dp)
                }
            }
            if (m.text.isNotBlank()) Txt(m.text, AdtTheme.type.body, color = fg)
            Txt(agoShort(m.at), AdtTheme.type.caption, color = fg.copy(alpha = 0.6f))
        }
        if (m.reactions.isNotEmpty()) {
            Row(
                Modifier.padding(top = 2.dp).clip(CircleShape).background(c.surface).border(1.dp, c.paper, CircleShape)
                    .press(label = "İfadeler") { picker = !picker }.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val grouped = m.reactions.values.groupingBy { it }.eachCount()
                androidx.compose.foundation.text.BasicText(
                    grouped.entries.joinToString(" ") { (e, n) -> if (n > 1) "$e$n" else e },
                    style = AdtTheme.type.caption.copy(color = c.ink),
                )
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
    LaunchedEffect(Unit) { if (app.social.me.value == null) runCatching { app.social.ensureProfile() } }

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
