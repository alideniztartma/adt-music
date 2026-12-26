package com.alideniz.adtmusic.ui.desktop

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.platform.LocalContext
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.screens.UserAvatar
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Üst çubuk: geri, arama, hesap ve eşitleme durumu. */
@Composable
fun TopBar(canGoBack: Boolean, onBack: () -> Unit, onSearch: (String) -> Unit, onNavigate: (String) -> Unit) {
    val app = LocalContext.current.container
    val desk = LocalDeskUi.current
    val c = AdtTheme.colors
    Row(
        Modifier.fillMaxWidth().height(64.dp).background(c.paper).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(AdtIcons.Back, "Geri (Esc)", tint = c.ink, enabled = canGoBack, onClick = onBack)
        Spacer(Modifier.width(10.dp))

        // ---- arama
        var query by remember { mutableStateOf("") }
        var focused by remember { mutableStateOf(false) }
        Row(
            Modifier
                .widthIn(max = 460.dp)
                .weight(1f, fill = false)
                .height(42.dp)
                .clip(CircleShape)
                .background(c.surface)
                .border(1.dp, if (focused) c.ink else c.surface, CircleShape)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdtIcon(AdtIcons.Search, null, tint = if (focused) c.ink else c.muted, size = 18.dp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Txt("Şarkı, sanatçı, albüm ya da YouTube linki", AdtTheme.type.body, color = c.faint, maxLines = 1)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = AdtTheme.type.body.copy(color = c.ink),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch(query) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(desk.searchFocus)
                        .onFocusChanged { focused = it.isFocused }
                        .onPreviewKeyEvent { e ->
                            if (e.key == Key.Enter || e.key == Key.NumPadEnter) {
                                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && query.isNotBlank()) onSearch(query)
                                true
                            } else false
                        },
                )
            }
            if (query.isNotEmpty()) {
                AdtIcon(AdtIcons.Close, "Temizle", Modifier.press(label = "Temizle") { query = "" }, tint = c.muted, size = 16.dp)
            } else if (!focused) {
                Txt("CTRL K", AdtTheme.type.label.copy(fontSize = AdtTheme.type.label.fontSize * 0.8f), color = c.faint)
            }
        }

        Spacer(Modifier.weight(1f))
        AccountArea(onNavigate)
    }
}

@Composable
private fun AccountArea(onNavigate: (String) -> Unit) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    if (!app.account.available) {
        BarIcon(AdtIcons.Settings, "Ayarlar", tint = c.muted) { onNavigate(Routes.SETTINGS) }
        return
    }
    val user by app.account.user.collectAsState()
    val syncing by app.account.syncing.collectAsState()
    val lastSync by app.account.lastSync.collectAsState()
    val me by app.social.me.collectAsState()
    val u = user
    if (u == null) {
        Txt("Misafir · cihazda", AdtTheme.type.caption, color = c.faint)
        Spacer(Modifier.width(14.dp))
        Btn("Giriş yap", { onNavigate(Routes.account("login")) }, style = BtnStyle.OUTLINE, height = 38.dp)
        Spacer(Modifier.width(8.dp))
        Btn("Hesap aç", { onNavigate(Routes.account("signup")) }, style = BtnStyle.ACCENT, height = 38.dp)
        return
    }
    // Eşitleme durumu: tıklayınca hemen eşitler
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val label = when {
        syncing -> "Eşitleniyor…"
        lastSync <= 0 -> "Eşitlenmedi"
        now - lastSync < 60_000 -> "Eşitlendi · az önce"
        now - lastSync < 3_600_000 -> "Eşitlendi · ${(now - lastSync) / 60_000} dk önce"
        else -> "Eşitlendi · ${(now - lastSync) / 3_600_000} sa önce"
    }
    Row(
        Modifier
            .clip(CircleShape)
            .hoverSurface()
            .press(label = "Şimdi eşitle") { app.appScope.launch { runCatching { app.account.sync(force = true) }.onFailure { app.toast(com.alideniz.adtmusic.data.cloud.cloudMessage(it)) } } }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Dönüş saati yalnız eşitlenirken çalışır (önceden boşta da her kare çiziliyordu)
        val spin = if (syncing) com.alideniz.adtmusic.ui.components.rememberSpinAngle() else null
        AdtIcon(AdtIcons.Refresh, null, Modifier.graphicsLayer { rotationZ = spin?.value ?: 0f }, tint = if (syncing) c.accent else c.muted, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        Txt(label, AdtTheme.type.caption, color = c.muted, maxLines = 1)
    }
    Spacer(Modifier.width(6.dp))
    Row(
        Modifier
            .clip(CircleShape)
            .hoverSurface()
            .press(label = "Hesap") { onNavigate(Routes.account("login")) }
            .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val name = me?.name?.ifBlank { null } ?: u.name.ifBlank { u.email.substringBefore("@") }
        UserAvatar(name, me?.avatar, size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Txt(name, AdtTheme.type.bodyStrong, maxLines = 1)
    }
}
