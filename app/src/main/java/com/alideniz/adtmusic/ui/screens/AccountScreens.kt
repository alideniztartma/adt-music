package com.alideniz.adtmusic.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.togetherWith
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.cloud.BlendInfo
import com.alideniz.adtmusic.data.cloud.BlendView
import com.alideniz.adtmusic.data.cloud.Blends
import com.alideniz.adtmusic.data.cloud.FirebaseApi
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.LocalBottomInset
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Avatar
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Line
import com.alideniz.adtmusic.ui.components.LoadingBlock
import com.alideniz.adtmusic.ui.components.MessageBlock
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.TextInput
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareText
import kotlinx.coroutines.launch

// ================================================================== karşılama (ilk açılış)

/**
 * İlk açılışta bir kez gösterilir: hesap aç, giriş yap ya da misafir devam et.
 * [onChoice]: "signup", "login" ya da null (misafir).
 */
@Composable
fun WelcomeOverlay(onChoice: (String?) -> Unit) {
    val c = AdtTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(c.paper)
            .press(role = null, onClick = {}) // alttaki ekrana dokunulmasın
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(64.dp).clip(AdtTheme.shape).background(c.accent), contentAlignment = Alignment.Center) {
            AdtIcon(AdtIcons.Cassette, null, tint = c.onAccent, size = 34.dp)
        }
        Spacer(Modifier.height(22.dp))
        Txt("ADT Music'e\nhoş geldin.", AdtTheme.type.hero.copy(fontSize = 46.sp, lineHeight = 48.sp))
        Spacer(Modifier.height(14.dp))
        Txt(
            "Hesap açarsan kütüphanen yedeklenir, başka cihazda geri gelir ve arkadaşınla Mixtape yapabilirsin. " +
                "İstemezsen misafir olarak devam et; her şey bu cihazda kalır.",
            AdtTheme.type.body, color = c.muted,
        )
        Spacer(Modifier.weight(1f))
        Btn("Hesap aç", { onChoice("signup") }, Modifier.fillMaxWidth(), icon = AdtIcons.Account, style = BtnStyle.ACCENT, height = 54.dp)
        Spacer(Modifier.height(10.dp))
        Btn("Giriş yap", { onChoice("login") }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE, height = 54.dp)
        Spacer(Modifier.height(18.dp))
        Spacer(Modifier.height(10.dp))
        Btn("Misafir olarak devam et", { onChoice(null) }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE, height = 54.dp)
        Spacer(Modifier.height(10.dp))
        Txt(
            "Sonra istediğin zaman Ayarlar → Hesap'tan açabilirsin.", AdtTheme.type.caption, color = c.faint,
            align = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ================================================================== hesap ekranı

@Composable
fun AccountScreen(startMode: String) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val user by app.account.user.collectAsState()
    when {
        !app.account.available -> Column(Modifier.fillMaxSize()) {
            ScreenHeader("Hesap", null, onBack = { ui.back() })
            MessageBlock(
                "Hesap bu sürümde kapalı",
                "Bu sürümde hesap özellikleri kapalı. Uygulamayı misafir olarak kullanmaya devam edebilirsin; güncel sürümü indirince açılır.",
                icon = AdtIcons.Info,
            )
        }
        user == null -> AuthForm(startMode)
        else -> ProfileView(user!!)
    }
}

@Composable
private fun AuthForm(startMode: String) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val pendingInvite by app.blends.pendingInvite.collectAsState()
    var signup by rememberSaveable { mutableStateOf(startMode == "signup") }
    var name by rememberSaveable { mutableStateOf(app.settings.profileName.value) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        error = null; info = null
        when {
            signup && name.isBlank() -> { error = "Adını yaz (Mixtape'te arkadaşın bunu görür)."; return }
            !email.contains("@") -> { error = "Geçerli bir e-posta yaz."; return }
            password.length < 6 -> { error = "Şifre en az 6 karakter olmalı."; return }
        }
        busy = true
        scope.launch {
            runCatching {
                if (signup) app.account.signUp(name, email, password) else app.account.signIn(email, password)
            }.onSuccess {
                busy = false
                app.toast("Hoş geldin, ${app.account.user.value?.name?.ifBlank { null } ?: "dinleyici"}")
                ui.back()
            }.onFailure {
                busy = false
                error = cloudMessage(it)
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader(
            if (signup) "Hesap aç" else "Giriş yap",
            if (signup) "Kütüphanen yedeklensin, arkadaşınla Mixtape yap" else "Kütüphanen ve Mixtape'lerin geri gelsin",
            onBack = { ui.back() },
        )
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Giriş yap", !signup, { signup = false; error = null })
                Chip("Hesap aç", signup, { signup = true; error = null })
            }
            if (pendingInvite != null) {
                Spacer(Modifier.height(14.dp))
                Txt("Mixtape davetine katılmak için önce ${if (signup) "hesap aç" else "giriş yap"}.", AdtTheme.type.bodyStrong, color = c.accent)
            }
            Spacer(Modifier.height(18.dp))
            if (signup) {
                TextInput(name, { name = it.take(24) }, "Adın", style = AdtTheme.type.bodyStrong,
                    leading = { AdtIcon(AdtIcons.Artist, null, size = 20.dp) })
                Spacer(Modifier.height(10.dp))
            }
            TextInput(email, { email = it.trim() }, "E-posta", style = AdtTheme.type.bodyStrong,
                keyboardType = KeyboardType.Email, leading = { AdtIcon(AdtIcons.Comment, null, size = 20.dp) })
            Spacer(Modifier.height(10.dp))
            TextInput(password, { password = it }, "Şifre (en az 6 karakter)", style = AdtTheme.type.bodyStrong,
                password = true, onSubmit = { submit() }, leading = { AdtIcon(AdtIcons.Incognito, null, size = 20.dp) })
            Spacer(Modifier.height(16.dp))
            Btn(
                if (busy) "BEKLE…" else if (signup) "Hesap aç" else "Giriş yap",
                { submit() }, Modifier.fillMaxWidth(), style = BtnStyle.ACCENT, height = 52.dp,
            )
            if (!signup) {
                Txt(
                    "ŞİFREMİ UNUTTUM", AdtTheme.type.label,
                    modifier = Modifier.padding(top = 6.dp).press(label = "Şifremi unuttum") {
                        if (!email.contains("@")) { error = "Önce e-postanı yaz."; return@press }
                        error = null
                        scope.launch {
                            runCatching { app.account.resetPassword(email) }
                                .onSuccess { info = "Şifre sıfırlama bağlantısı $email adresine gönderildi." }
                                .onFailure { error = cloudMessage(it) }
                        }
                    }.padding(vertical = 10.dp),
                )
            }
            error?.let { Spacer(Modifier.height(10.dp)); Txt(it, AdtTheme.type.bodyStrong, color = c.accent) }
            info?.let { Spacer(Modifier.height(10.dp)); Txt(it, AdtTheme.type.bodyStrong) }
            Spacer(Modifier.height(24.dp))
            Line()
            Spacer(Modifier.height(12.dp))
            Txt("HESAP ŞART DEĞİL", AdtTheme.type.label, color = c.muted)
            Spacer(Modifier.height(6.dp))
            Txt(
                "• Misafir olarak her şey çalışır; verilerin yalnızca bu cihazda kalır.\n" +
                    "• Hesap açınca şu ana kadarki beğenilerin, listelerin ve anıların kaybolmaz, hesabına taşınır.\n" +
                    "• Bulutta kütüphane yedeğin, profilin (ad, kullanıcı adı, resim, son görülme), arkadaşlıkların, mesajların, yorumların ve Mixtape için en çok dinlediğin şarkıların özeti tutulur. Dinleme geçmişin ve istatistiklerin cihazdan çıkmaz.",
                AdtTheme.type.body, color = c.muted,
            )
        }
        Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
    }
}

private fun ago(ms: Long): String {
    if (ms <= 0) return "henüz eşitlenmedi"
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when {
        m < 1 -> "az önce"
        m < 60 -> "$m dk önce"
        m < 24 * 60 -> "${m / 60} saat önce"
        else -> "${m / (24 * 60)} gün önce"
    }
}

@Composable
private fun ProfileView(user: FirebaseApi.Session) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val syncing by app.account.syncing.collectAsState()
    val lastSync by app.account.lastSync.collectAsState()
    val displayName = user.name.ifBlank { "ADT dinleyicisi" }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Hesabın", null, onBack = { ui.back() })
        Row(
            Modifier.fillMaxWidth().press(label = "Profili düzenle") { ui.navigate(Routes.PROFILE) }.padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val prof by app.social.me.collectAsState()
            UserAvatar(displayName, prof?.avatar, 64.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Txt(displayName, AdtTheme.type.headline, maxLines = 1)
                Txt(user.email, AdtTheme.type.caption, color = c.muted, maxLines = 1)
            }
        }
        Spacer(Modifier.height(14.dp))
        Btn("Profili düzenle", { ui.navigate(Routes.PROFILE) }, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), icon = AdtIcons.Edit, style = BtnStyle.OUTLINE)
        Spacer(Modifier.height(22.dp))
        Line(color = c.ink)

        // Yedek
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("Kütüphane yedeği", AdtTheme.type.bodyStrong)
                Txt(
                    if (syncing) "Eşitleniyor…" else "Beğeniler, listeler, sanatçılar, anılar · ${ago(lastSync)}",
                    AdtTheme.type.caption, color = c.muted,
                )
            }
            IconBtn(AdtIcons.Refresh, "Şimdi eşitle", {
                if (syncing) return@IconBtn
                scope.launch {
                    runCatching { app.account.sync(force = true) }
                        .onSuccess { app.toast("Kütüphanen eşitlendi") }
                        .onFailure { app.toast(cloudMessage(it)) }
                }
            })
        }
        Line()
        Row(
            Modifier.fillMaxWidth().press(label = "Arkadaşlar") { ui.navigate(Routes.FRIENDS) }.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdtIcon(AdtIcons.Following, null, size = 22.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Txt("Arkadaşlar", AdtTheme.type.bodyStrong)
                Txt("Arkadaş ara ve ekle, istekler, sohbet", AdtTheme.type.caption, color = c.muted)
            }
            AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
        }
        Line()
        Row(
            Modifier.fillMaxWidth().press(label = "Mixtape") { ui.navigate(Routes.BLENDS) }.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdtIcon(AdtIcons.Cassette, null, size = 22.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Txt("Mixtape", AdtTheme.type.bodyStrong)
                Txt("Arkadaşınla ortak liste", AdtTheme.type.caption, color = c.muted)
            }
            AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
        }
        Line()
        Spacer(Modifier.height(24.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Btn("Çıkış yap", {
                ui.show(SheetSpec.Confirm(
                    "Çıkış yapılsın mı?",
                    "Kütüphanen bu cihazda kalır, uygulamayı misafir olarak kullanmaya devam edersin. İstediğin zaman yeniden giriş yapabilirsin.",
                    "Çıkış yap",
                ) {
                    app.appScope.launch {
                        val synced = runCatching { app.account.sync() }.isSuccess // son değişiklikler kaybolmasın
                        app.account.signOut()
                        app.toast(if (synced) "Çıkış yapıldı" else "Çıkış yapıldı. Son değişiklikler buluta yazılamadı (internet yok); bu cihazda duruyor.")
                    }
                })
            }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE)
            Txt(
                "HESABI SİL", AdtTheme.type.label, color = c.accent,
                modifier = Modifier.padding(top = 10.dp).press(label = "Hesabı sil") {
                    ui.show(SheetSpec.Confirm(
                        "Hesap silinsin mi?",
                        "Hesabın, buluttaki yedeğin, profilin, arkadaşlıkların, mesajların ve yorumların kalıcı olarak silinir. " +
                            "Mixtape'lerin arkadaşların için de silinir. Bu cihazdaki kütüphanen silinmez. Güvenlik için bir sonraki adımda şifreni soracağız.",
                        "Devam et",
                    ) {
                        ui.show(SheetSpec.Input("Şifreni gir", "", "Kalıcı olarak sil", placeholder = "Şifre", password = true) { pw ->
                            app.appScope.launch {
                                runCatching { app.account.deleteAccount(pw) }
                                    .onSuccess { app.toast("Hesabın silindi") }
                                    .onFailure { app.toast(cloudMessage(it)) }
                            }
                        })
                    })
                }.padding(vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
    }
}

// ================================================================== Blend listesi

@Composable
fun BlendsScreen() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val scope = rememberCoroutineScope()
    val user by app.account.user.collectAsState()
    val pending by app.blends.pendingInvite.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val state by produceState<Load<List<BlendInfo>>>(Load.Loading, user?.uid, reload) {
        value = Load.Loading
        value = if (user == null) Load.Ok(emptyList())
        else runCatching { app.blends.mine() }.fold({ Load.Ok(it) }, { Load.Err(cloudMessage(it)) })
    }

    fun join(raw: String) {
        if (busy) return
        error = null
        busy = true
        scope.launch {
            runCatching { app.blends.join(raw) }
                .onSuccess { code = ""; app.toast("Mixtape'e katıldın"); ui.navigate(Routes.blend(it.code)) }
                .onFailure { error = cloudMessage(it) }
            busy = false
            reload++
        }
    }

    // Davet linkiyle gelindiyse ve giriş yapılmışsa doğrudan katıl
    LaunchedEffect(user?.uid, pending) {
        val p = pending ?: return@LaunchedEffect
        if (user == null) return@LaunchedEffect
        app.blends.pendingInvite.value = null
        join(p)
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenHeader("Mixtape", "İkinizin zevkinden ortak bir liste. Sıralaması her gün değişir.", onBack = { ui.back() }) }
        when {
            !app.account.available -> item {
                MessageBlock("Mixtape bu sürümde kapalı", "Bu sürümde hesap özellikleri kapalı. Güncel sürümü indirince açılır.", icon = AdtIcons.Info)
            }
            user == null -> item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    BlendHero()
                    Spacer(Modifier.height(18.dp))
                    if (pending != null) {
                        Txt("Davetin hazır (kod: $pending). Katılmak için hesap aç ya da giriş yap.", AdtTheme.type.bodyStrong, color = c.accent)
                        Spacer(Modifier.height(12.dp))
                    } else {
                        Txt("Mixtape için hesap gerekiyor, çünkü arkadaşının listesiyle buluşman lazım.", AdtTheme.type.body, color = c.muted)
                        Spacer(Modifier.height(12.dp))
                    }
                    Btn("Hesap aç", { ui.navigate(Routes.account("signup")) }, Modifier.fillMaxWidth(), style = BtnStyle.ACCENT)
                    Spacer(Modifier.height(10.dp))
                    Btn("Giriş yap", { ui.navigate(Routes.account("login")) }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE)
                }
            }
            else -> {
                item {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        // Davet kartı
                        Column(
                            Modifier.fillMaxWidth().clip(AdtTheme.shape).background(c.accent).padding(20.dp),
                        ) {
                            AdtIcon(AdtIcons.Cassette, null, tint = c.onAccent, size = 30.dp)
                            Spacer(Modifier.height(12.dp))
                            Txt("Arkadaşını davet et", AdtTheme.type.headline, color = c.onAccent)
                            Spacer(Modifier.height(4.dp))
                            Txt("Linki gönder. Dokunduğu an Mixtape'iniz hazır.", AdtTheme.type.body, color = c.onAccent.copy(alpha = 0.85f))
                            Spacer(Modifier.height(14.dp))
                            Box(
                                Modifier.fillMaxWidth().height(48.dp).clip(AdtTheme.shape).background(c.onAccent)
                                    .press(label = "Davet linki gönder") {
                                        if (busy) return@press
                                        busy = true; error = null
                                        scope.launch {
                                            // Bekleyen bir davetin varsa onu tekrar gönder; her dokunuşta yeni boş Mixtape açılmasın
                                            val pending = (state as? Load.Ok)?.data?.firstOrNull { !it.full && it.owner == user?.uid }
                                            runCatching { pending ?: app.blends.create() }
                                                .onSuccess {
                                                    shareText(context, "ADT Music Mixtape daveti", Blends.inviteText(it.code, user?.name.orEmpty()))
                                                    reload++
                                                }
                                                .onFailure { error = cloudMessage(it) }
                                            busy = false
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Txt(if (busy) "BEKLE…" else "DAVET LİNKİ GÖNDER", AdtTheme.type.label, color = c.accent)
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        Txt("DAVET KODUN MU VAR?", AdtTheme.type.label, color = c.muted)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextInput(
                                code, { raw ->
                                    // Link ya da davet mesajı yapıştırılırsa içinden kodu çıkar
                                    code = Blends.codeOf(raw) ?: raw.uppercase(java.util.Locale("tr")).filter { ch -> ch.isLetterOrDigit() }.take(6)
                                }, "X7K2P9 ya da linki yapıştır",
                                Modifier.weight(1f), style = AdtTheme.type.title, onSubmit = { join(code) },
                            )
                            Spacer(Modifier.width(10.dp))
                            Btn("Katıl", { join(code) }, height = 56.dp)
                        }
                        error?.let { Spacer(Modifier.height(10.dp)); Txt(it, AdtTheme.type.bodyStrong, color = c.accent) }
                        Spacer(Modifier.height(26.dp))
                    }
                    SectionTitle("Mixtape'lerin")
                    Spacer(Modifier.height(8.dp))
                    Line(color = c.ink)
                }
                when (val s = state) {
                    Load.Loading -> item { com.alideniz.adtmusic.ui.components.SkeletonRows(5, round = true) }
                    is Load.Err -> item { MessageBlock("Yüklenemedi", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ }) }
                    is Load.Ok -> {
                        // Yalnızca arkadaşın katıldığı (iki kişilik) Mixtape'ler; bekleyen davetler listede görünmez
                        val ready = s.data.filter { it.full }
                        if (ready.isEmpty()) item {
                            Txt(
                                if (s.data.isNotEmpty()) "Davetin gönderildi. Arkadaşın linke dokununca Mixtape'iniz burada görünür."
                                else "Henüz Mixtape'in yok. Yukarıdan bir arkadaşını davet et.",
                                AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp),
                            )
                        } else items(ready, key = { it.code }) { b -> BlendRow(b, user?.uid.orEmpty()) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
    }
}

@Composable
private fun BlendHero() {
    val c = AdtTheme.colors
    Column(Modifier.fillMaxWidth().clip(AdtTheme.shape).background(c.surface).padding(20.dp)) {
        AdtIcon(AdtIcons.Cassette, null, tint = c.accent, size = 32.dp)
        Spacer(Modifier.height(10.dp))
        Txt("Nasıl çalışır?", AdtTheme.type.title)
        Spacer(Modifier.height(6.dp))
        Txt(
            "1. Davet linkini arkadaşına gönder.\n2. O linke dokunur, ikiniz eşleşirsiniz.\n3. En çok dinlediklerinizden ortak bir liste ve uyum yüzdeniz çıkar. Her gün yenilenir.",
            AdtTheme.type.body, color = c.muted,
        )
    }
}

@Composable
private fun AvatarPair(me: String, friend: String?, size: Dp = 40.dp, meAvatar: String? = null, friendAvatar: String? = null) {
    val c = AdtTheme.colors
    Box(Modifier.width(size * 1.6f).height(size)) {
        UserAvatar(me, meAvatar, size)
        if (friend != null && friendAvatar != null) {
            UserAvatar(friend, friendAvatar, size, Modifier.offset(x = size * 0.6f).border(2.dp, c.paper, CircleShape))
            return@Box
        }
        Box(
            Modifier.offset(x = size * 0.6f).size(size).clip(CircleShape).background(if (friend != null) c.accent else c.paper)
                .border(2.dp, c.paper, CircleShape)
                .then(if (friend == null) Modifier.border(1.5.dp, c.faint, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Txt(friend?.take(2)?.uppercase(java.util.Locale("tr")) ?: "?", AdtTheme.type.label, color = if (friend != null) c.onAccent else c.faint)
        }
    }
}

@Composable
private fun BlendRow(b: BlendInfo, myUid: String) {
    val context = LocalContext.current
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val friend = b.friendOf(myUid)
    val myName = b.nameOf(myUid)
    Column {
        Row(
            Modifier.fillMaxWidth().press(label = "Mixtape") { ui.navigate(Routes.blend(b.code)) }.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarPair(myName, friend?.let { b.nameOf(it) })
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(if (friend != null) "Sen × ${b.nameOf(friend)}" else "Davet bekleniyor", AdtTheme.type.title, maxLines = 1)
                Txt(
                    if (friend != null) "Ortak liste" else "Kod: ${b.code} · arkadaşın katılınca hazır",
                    AdtTheme.type.caption, color = c.muted, maxLines = 1,
                )
            }
            if (friend == null) {
                IconBtn(AdtIcons.Share, "Davet linkini tekrar gönder", {
                    shareText(context, "ADT Music Mixtape daveti", Blends.inviteText(b.code, myName))
                }, tint = c.muted)
            } else {
                AdtIcon(AdtIcons.ChevronRight, null, tint = c.faint, size = 18.dp)
            }
        }
        Line()
    }
}

// ================================================================== Blend detayı

@Composable
fun BlendScreen(code: String) {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val player by app.player.state.collectAsState()
    val user by app.account.user.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    val state by produceState<Load<BlendView>>(Load.Loading, code, reload, user?.uid) {
        value = Load.Loading
        value = runCatching { app.blends.open(code) }.fold({ Load.Ok(it) }, { Load.Err(cloudMessage(it)) })
    }

    fun confirmLeave(waiting: Boolean) {
        ui.show(SheetSpec.Confirm(
            if (waiting) "Davet iptal edilsin mi?" else "Mixtape'ten ayrılınsın mı?",
            if (waiting) "Bu kod artık çalışmaz." else "Ortak liste ikiniz için de silinir. İstersen sonra yeniden davet edebilirsin.",
            if (waiting) "İptal et" else "Ayrıl",
        ) {
            app.appScope.launch {
                runCatching { app.blends.leave(code) }
                    .onSuccess { app.toast(if (waiting) "Davet iptal edildi" else "Mixtape'ten ayrıldın"); ui.back() }
                    .onFailure { app.toast(cloudMessage(it)) }
            }
        })
    }

    when (val s = state) {
        Load.Loading -> Column(Modifier.fillMaxSize()) {
            ScreenHeader("Mixtape", null, onBack = { ui.back() })
            LoadingBlock()
        }
        is Load.Err -> Column(Modifier.fillMaxSize()) {
            ScreenHeader("Mixtape", null, onBack = { ui.back() })
            MessageBlock("Açılamadı", s.message, icon = AdtIcons.Offline, action = "Tekrar dene", onAction = { reload++ })
        }
        is Load.Ok -> {
            val v = s.data
            val myUid = user?.uid.orEmpty()
            if (!v.info.full) {
                // Arkadaş henüz katılmadı
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    ScreenHeader("Davet bekleniyor", "Arkadaşın linke dokununca liste oluşur", onBack = { ui.back() }) {
                        IconBtn(AdtIcons.Refresh, "Yenile", { reload++ })
                    }
                    Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(12.dp))
                        AvatarPair(v.info.nameOf(myUid), null, size = 72.dp)
                        Spacer(Modifier.height(24.dp))
                        Txt("DAVET KODU", AdtTheme.type.label, color = c.muted)
                        Txt(v.info.code, AdtTheme.type.hero.copy(fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = 6.sp))
                        Spacer(Modifier.height(20.dp))
                        Btn("Daveti gönder", {
                            shareText(context, "ADT Music Mixtape daveti", Blends.inviteText(v.info.code, v.info.nameOf(myUid)))
                        }, Modifier.fillMaxWidth(), icon = AdtIcons.Share, style = BtnStyle.ACCENT)
                        Spacer(Modifier.height(10.dp))
                        Btn("Daveti iptal et", { confirmLeave(waiting = true) }, Modifier.fillMaxWidth(), style = BtnStyle.OUTLINE)
                    }
                    Spacer(Modifier.height(LocalBottomInset.current + 24.dp))
                }
                return
            }
            val songs = remember(v) { v.tracks.map { it.song } }
            val friendUid = v.info.friendOf(myUid)
            val myName = v.info.nameOf(myUid)
            var showMatch by remember { mutableStateOf(false) }
            var sharedReload by remember { mutableIntStateOf(0) }
            val shared by produceState<List<com.alideniz.adtmusic.data.cloud.SharedItem>>(emptyList(), code, sharedReload) {
                value = runCatching { app.social.sharedList(code) }.getOrDefault(emptyList())
            }
            val sharedSongs = remember(shared) { shared.map { it.song } }
            val sharedIds = remember(shared) { shared.map { it.song.id }.toSet() }
            val avatars by produceState<Map<String, String?>>(emptyMap(), v.info.members) {
                value = v.info.members.associateWith { uid -> runCatching { app.social.profile(uid)?.avatar }.getOrNull() }
            }
            fun addShared(song: com.alideniz.adtmusic.data.Song) {
                app.appScope.launch {
                    runCatching { app.social.addToShared(code, song) }
                        .onSuccess { app.toast("Ortak listeye eklendi"); sharedReload++ }
                        .onFailure { app.toast(cloudMessage(it)) }
                }
            }
            Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    ScreenHeader("Sen × ${v.friendName}", "${songs.size} şarkı · sıralama her gün değişir", onBack = { ui.back() }) {
                        IconBtn(AdtIcons.Refresh, "Yenile", { reload++ })
                        IconBtn(AdtIcons.Trash, "Mixtape'ten ayrıl", { confirmLeave(waiting = false) })
                    }
                    v.match?.let { m ->
                        Column(
                            Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.accent)
                                .press(label = "Uyumu tam ekranda gör") { showMatch = true }.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AvatarPair(myName, v.friendName, size = 44.dp, meAvatar = avatars[myUid], friendAvatar = avatars[friendUid])
                            Spacer(Modifier.height(10.dp))
                            Txt("UYUMUNUZ · DOKUN", AdtTheme.type.label, color = c.onAccent)
                            Txt(if (m.percent < 0) "?" else "%${m.percent}", AdtTheme.type.hero.copy(fontSize = 76.sp, lineHeight = 78.sp), color = c.onAccent)
                            Txt(m.label, AdtTheme.type.title, color = c.onAccent, align = TextAlign.Center)
                            if (m.commonArtists.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Txt(
                                    "Ortak: " + m.commonArtists.take(4).joinToString(", "), AdtTheme.type.caption,
                                    color = c.onAccent.copy(alpha = 0.85f), align = TextAlign.Center, maxLines = 2,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    if (songs.isNotEmpty()) {
                        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Btn("Çal", { app.player.play(songs) }, icon = AdtIcons.Play, style = BtnStyle.ACCENT)
                            Btn("Karıştır", { app.player.play(songs, shuffle = true) }, icon = AdtIcons.Shuffle, style = BtnStyle.OUTLINE)
                            Spacer(Modifier.weight(1f))
                            IconBtn(AdtIcons.PlaylistAdd, "Listeye kaydet", { ui.show(SheetSpec.AddToPlaylist(songs)) })
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    Line()
                }
                if (songs.isEmpty()) item {
                    MessageBlock(
                        "Liste henüz boş",
                        "İkinizden biri daha az müzik dinlemiş. Biraz dinleyin, Mixtape kendiliğinden dolar.",
                        icon = AdtIcons.Cassette, action = "Yenile", onAction = { reload++ },
                    )
                }
                itemsIndexed(v.tracks, key = { _, t -> t.song.id }) { i, t ->
                    Row(Modifier.padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        val who = when {
                            t.from.size > 1 -> null
                            t.from.first() == myUid -> myName
                            else -> v.friendName
                        }
                        Box(
                            Modifier.size(24.dp).clip(CircleShape).background(
                                when {
                                    who == null -> c.accent
                                    t.from.first() == friendUid -> c.surface
                                    else -> c.ink
                                }
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Txt(
                                who?.take(1)?.uppercase(java.util.Locale("tr")) ?: "2", AdtTheme.type.caption,
                                color = when {
                                    who == null -> c.onAccent
                                    t.from.first() == friendUid -> c.ink
                                    else -> c.paper
                                },
                            )
                        }
                        SongRow(
                            song = t.song,
                            onClick = { app.player.play(songs, i) },
                            onMore = { ui.show(SheetSpec.SongOptions(t.song)) },
                            modifier = Modifier.weight(1f),
                            isCurrent = player.current?.id == t.song.id,
                            isPlaying = player.isPlaying,
                        )
                        if (t.song.id !in sharedIds) {
                            IconBtn(AdtIcons.Plus, "Ortak listeye ekle", { addShared(t.song) }, tint = c.muted, size = 40.dp, iconSize = 18.dp)
                        } else {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { AdtIcon(AdtIcons.Check, "Ortak listede", tint = c.accent, size = 18.dp) }
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                }
                if (songs.isNotEmpty()) item {
                    Txt(
                        "Daire, şarkının kimin zevkinden geldiğini gösterir. Turuncu \"2\": ikiniz de çok dinliyorsunuz. + ile ortak listenize ekleyin.",
                        AdtTheme.type.caption, color = c.faint, modifier = Modifier.padding(20.dp),
                    )
                }
                // ---- ortak liste: ikiniz de ekleyip çıkarabilirsiniz
                item {
                    Spacer(Modifier.height(8.dp))
                    SectionTitle("Ortak listeniz", action = if (sharedSongs.isNotEmpty()) "Çal" else null, onAction = { app.player.play(sharedSongs) })
                    Txt(
                        "İkiniz de ekleyip çıkarabilirsiniz · ${sharedSongs.size} şarkı", AdtTheme.type.caption, color = c.muted,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn("Çalanı ekle", {
                            val cur = player.current
                            if (cur == null) app.toast("Şu an çalan şarkı yok") else addShared(cur)
                        }, icon = AdtIcons.Plus, style = BtnStyle.OUTLINE, height = 42.dp)
                        if (sharedSongs.isNotEmpty()) {
                            IconBtn(AdtIcons.PlaylistAdd, "Kütüphaneme kaydet", { ui.show(SheetSpec.AddToPlaylist(sharedSongs)) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Line(color = c.ink)
                    if (sharedSongs.isEmpty()) Txt(
                        "Henüz boş. Yukarıdaki şarkılardan + ile ya da \"Çalanı ekle\" ile başlayın.",
                        AdtTheme.type.body, color = c.muted, modifier = Modifier.padding(20.dp),
                    )
                }
                itemsIndexed(shared, key = { _, sh -> "s" + sh.id }) { i, sh ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SongRow(
                            song = sh.song,
                            onClick = { app.player.play(sharedSongs, i) },
                            onMore = { ui.show(SheetSpec.SongOptions(sh.song)) },
                            modifier = Modifier.weight(1f),
                            isCurrent = player.current?.id == sh.song.id,
                            isPlaying = player.isPlaying,
                        )
                        IconBtn(AdtIcons.Close, "Ortak listeden çıkar", {
                            app.appScope.launch { runCatching { app.social.removeFromShared(code, sh.song.id) }.onSuccess { sharedReload++ } }
                        }, tint = c.faint, size = 40.dp, iconSize = 18.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                }
                item { Spacer(Modifier.height(LocalBottomInset.current + 24.dp)) }
            }
            if (showMatch && v.match != null) {
                MatchOverlay(
                    v.match, myName, v.friendName, avatars[myUid], avatars[friendUid], songs,
                    onPlay = { song -> app.player.playRadio(song) },
                    onPlayAll = { list -> app.player.play(list); showMatch = false },
                    onClose = { showMatch = false },
                )
            }
            }
        }
    }
}

// ================================================================== tam ekran uyum (Spotify Blend tarzı hikâye)

private enum class MatchPage { MATCH, SONG, ARTISTS, LIST }

@Composable
private fun MatchOverlay(
    m: com.alideniz.adtmusic.data.Compatibility,
    myName: String,
    friendName: String,
    myAvatar: String?,
    friendAvatar: String?,
    tracks: List<com.alideniz.adtmusic.data.Song>,
    onPlay: (com.alideniz.adtmusic.data.Song) -> Unit,
    onPlayAll: (List<com.alideniz.adtmusic.data.Song>) -> Unit,
    onClose: () -> Unit,
) {
    val c = AdtTheme.colors
    androidx.activity.compose.BackHandler(onBack = onClose)
    // Ortak şarkı yoksa Mixtape'in ilk şarkısı "sizi birleştiren şarkı" olur
    val hero = m.commonSongs.firstOrNull() ?: tracks.firstOrNull()
    val listSongs = if (m.commonSongs.isNotEmpty()) m.commonSongs else tracks.take(10)
    val pages = remember(m) {
        buildList {
            add(MatchPage.MATCH)
            if (hero != null) add(MatchPage.SONG)
            if (m.commonArtists.isNotEmpty()) add(MatchPage.ARTISTS)
            if (listSongs.isNotEmpty()) add(MatchPage.LIST)
        }
    }
    var index by remember { mutableIntStateOf(0) }
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val page = pages[index]
    val last = index == pages.lastIndex

    fun go(d: Int) {
        val n = index + d
        when {
            n < 0 -> index = 0
            n > pages.lastIndex -> onClose()
            else -> index = n
        }
    }
    // Her sayfa 6 sn; son sayfa (liste) kendiliğinden geçmez
    LaunchedEffect(index) {
        progress.snapTo(0f)
        progress.animateTo(1f, androidx.compose.animation.core.tween(if (last) 1 else 6000, easing = androidx.compose.animation.core.LinearEasing))
        if (!last) go(1)
    }
    val bg = when (page) {
        MatchPage.MATCH -> c.accent
        MatchPage.SONG -> androidx.compose.ui.graphics.Color(0xFF2F6BFF)
        MatchPage.ARTISTS -> androidx.compose.ui.graphics.Color(0xFF3B2F8F)
        MatchPage.LIST -> androidx.compose.ui.graphics.Color(0xFF111111)
    }
    val animBg by androidx.compose.animation.animateColorAsState(bg, androidx.compose.animation.core.tween(450), label = "bg")
    val fg = androidx.compose.ui.graphics.Color.White

    Box(
        Modifier
            .fillMaxSize()
            .background(animBg)
            .pointerInput(index) {
                detectTapGestures { o -> if (page != MatchPage.LIST) go(if (o.x < size.width / 3f) -1 else 1) }
            }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
            // ilerleme çubukları
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pages.indices.forEach { i ->
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(fg.copy(alpha = 0.3f))) {
                        val f = when { i < index -> 1f; i == index -> progress.value; else -> 0f }
                        Box(Modifier.fillMaxWidth(f).height(3.dp).background(fg))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AvatarPair(myName, friendName, size = 28.dp, meAvatar = myAvatar, friendAvatar = friendAvatar)
                Spacer(Modifier.width(8.dp))
                Txt("Sen × $friendName · Mixtape", AdtTheme.type.caption, color = fg.copy(alpha = 0.85f), modifier = Modifier.weight(1f), maxLines = 1)
                IconBtn(AdtIcons.Close, "Kapat", onClose, tint = fg)
            }
            androidx.compose.animation.AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(380)) +
                        androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(380), initialScale = 0.94f)) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200))
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "page",
            ) { p ->
                when (p) {
                    MatchPage.MATCH -> {
                        val count = remember { androidx.compose.animation.core.Animatable(0f) }
                        LaunchedEffect(Unit) {
                            if (m.percent > 0) count.animateTo(m.percent.toFloat(), androidx.compose.animation.core.tween(1500, delayMillis = 200, easing = androidx.compose.animation.core.CubicBezierEasing(0.1f, 0.7f, 0.2f, 1f)))
                        }
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Txt("ZEVK UYUMUNUZ", AdtTheme.type.label, color = fg)
                            Spacer(Modifier.height(10.dp))
                            AvatarPair(myName, friendName, size = 96.dp, meAvatar = myAvatar, friendAvatar = friendAvatar)
                            Txt(if (m.percent < 0) "?" else "%${count.value.toInt()}", AdtTheme.type.hero.copy(fontSize = 140.sp, lineHeight = 140.sp), color = fg)
                            Txt(m.label, AdtTheme.type.headline, color = fg, align = TextAlign.Center)
                        }
                    }
                    MatchPage.SONG -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        val h = hero!!
                        Txt(if (m.commonSongs.isNotEmpty()) "SİZİ BİRLEŞTİREN ŞARKI" else "MIXTAPE'İNİZİN AÇILIŞI", AdtTheme.type.label, color = fg)
                        Spacer(Modifier.height(18.dp))
                        com.alideniz.adtmusic.ui.components.Cover(h.thumbnail, Modifier.fillMaxWidth(0.82f).aspectRatio(1f))
                        Spacer(Modifier.height(18.dp))
                        Txt(h.title, AdtTheme.type.display, color = fg, align = TextAlign.Center, maxLines = 2)
                        Txt(h.artist, AdtTheme.type.title, color = fg.copy(alpha = 0.8f), align = TextAlign.Center, maxLines = 1)
                        Spacer(Modifier.height(18.dp))
                        Row(
                            Modifier.clip(CircleShape).background(fg).press(label = "Çal") { onPlay(h) }.padding(horizontal = 22.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AdtIcon(AdtIcons.Play, null, tint = bg, size = 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Txt("ŞİMDİ ÇAL", AdtTheme.type.label, color = bg)
                        }
                        if (m.commonSongs.isEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Txt("Henüz ikinizin de çok dinlediği bir şarkı yok. Birlikte dinledikçe çıkacak.", AdtTheme.type.caption, color = fg.copy(alpha = 0.8f), align = TextAlign.Center)
                        }
                    }
                    MatchPage.ARTISTS -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        Txt("İKİNİZİN DE SEVDİĞİ SANATÇILAR", AdtTheme.type.label, color = fg)
                        Spacer(Modifier.height(16.dp))
                        m.commonArtists.take(6).forEachIndexed { i, a ->
                            val shown = remember { androidx.compose.animation.core.Animatable(0f) }
                            LaunchedEffect(Unit) { kotlinx.coroutines.delay(120L * i); shown.animateTo(1f, androidx.compose.animation.core.tween(350)) }
                            Row(
                                Modifier.padding(vertical = 6.dp).graphicsLayer { alpha = shown.value; translationX = (1f - shown.value) * 60f },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Txt("${i + 1}", AdtTheme.type.headline, color = fg.copy(alpha = 0.6f), modifier = Modifier.width(36.dp))
                                Txt(a, AdtTheme.type.display.copy(fontSize = 30.sp, lineHeight = 34.sp), color = fg, maxLines = 1)
                            }
                        }
                    }
                    MatchPage.LIST -> Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
                        Txt(if (m.commonSongs.isNotEmpty()) "ORTAK ŞARKILARINIZ" else "MIXTAPE'TEN İLK ŞARKILAR", AdtTheme.type.label, color = fg)
                        Txt("${listSongs.size} şarkı", AdtTheme.type.headline, color = fg)
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(Modifier.weight(1f)) {
                            itemsIndexed(listSongs, key = { _, s -> s.id }) { i, s ->
                                Row(
                                    Modifier.fillMaxWidth().press(label = s.title) { onPlay(s) }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Txt("%02d".format(i + 1), AdtTheme.type.caption, color = fg.copy(alpha = 0.6f), modifier = Modifier.width(30.dp))
                                    com.alideniz.adtmusic.ui.components.Cover(s.thumbnail, Modifier.size(52.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Txt(s.title, AdtTheme.type.bodyStrong, color = fg, maxLines = 1)
                                        Txt(s.artist, AdtTheme.type.caption, color = fg.copy(alpha = 0.7f), maxLines = 1)
                                    }
                                    AdtIcon(AdtIcons.Play, "Çal", tint = fg, size = 20.dp)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                Modifier.weight(1f).height(48.dp).clip(AdtTheme.shape).background(c.accent).press(label = "Hepsini çal") { onPlayAll(listSongs) },
                                contentAlignment = Alignment.Center,
                            ) { Txt("HEPSİNİ ÇAL", AdtTheme.type.label, color = c.onAccent) }
                            Box(
                                Modifier.weight(1f).height(48.dp).clip(AdtTheme.shape).border(1.5.dp, fg, AdtTheme.shape).press(label = "Baştan izle") { index = 0 },
                                contentAlignment = Alignment.Center,
                            ) { Txt("BAŞTAN İZLE", AdtTheme.type.label, color = fg) }
                        }
                    }
                }
            }
        }
    }
}
