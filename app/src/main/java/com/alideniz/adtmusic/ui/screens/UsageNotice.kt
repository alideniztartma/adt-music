package com.alideniz.adtmusic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.delay

/**
 * Kullanım sayılarının toplandığını söyleyen küçük kart. Bir şey sormaz, uygulamayı engellemez; kapatılana kadar
 * açılışlarda durur. Ekranda iki saniye görünmeden hiçbir şey sayılmaz ve gönderilmez.
 */
@Composable
fun UsageNotice(visible: Boolean, modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val pending by app.usage.notice.collectAsState()
    val on by app.settings.usageStats.flow.collectAsState()
    val listening by app.listen.session.collectAsState()
    val shown = visible && pending && on && listening == null
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        // Bildirim izni kutusu üstündeyken ya da ekran kapalıyken görülmüş sayılmaz
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { delay(2_000); app.usage.noticeSeen() }
    }
    AnimatedVisibility(shown, modifier, enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        Column(
            Modifier.padding(horizontal = 12.dp).widthIn(max = 520.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.ink)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 18.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
        ) {
            Txt("Kullanım isimsiz sayılıyor", AdtTheme.type.bodyStrong, color = c.paper)
            Spacer(Modifier.height(4.dp))
            Txt(
                "Kaç kişi açıyor, ne kadar dinleniyor, hangi özellikler kullanılıyor. Adın, hesabın ve dinlediğin şarkılar gitmez. İstersen ayarlardan kapat.",
                AdtTheme.type.caption, color = c.paper.copy(alpha = 0.78f), modifier = Modifier.padding(end = 10.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                Action("Ayarı aç") {
                    app.usage.closeNotice()
                    SettingsSection.next = "gizlilik"
                    ui.navigate(Routes.SETTINGS)
                }
                Action("Tamam") { app.usage.closeNotice() }
            }
        }
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    Txt(
        // Vurgu rengi kapaktan geliyor: koyu zeminde okunmayabilir
        text.uppercase(java.util.Locale("tr")), AdtTheme.type.label, color = AdtTheme.colors.paper,
        modifier = Modifier.press(label = text, onClick = onClick).padding(horizontal = 12.dp, vertical = 16.dp),
    )
}
