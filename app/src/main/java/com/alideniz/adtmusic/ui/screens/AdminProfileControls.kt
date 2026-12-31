package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.cloud.Profile
import com.alideniz.adtmusic.data.cloud.ProfileIdentity
import com.alideniz.adtmusic.data.cloud.cloudMessage
import com.alideniz.adtmusic.ui.components.*
import com.alideniz.adtmusic.ui.theme.AdtTheme
import kotlinx.coroutines.launch

@Composable
internal fun AdminProfileControls(profile: Profile, onSaved: () -> Unit) {
    val app = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var open by remember(profile.uid) { mutableStateOf(false) }
    var title by remember(profile.uid, profile.identity) { mutableStateOf(profile.identity.title) }
    var verified by remember(profile.uid, profile.identity) { mutableStateOf(profile.identity.verified) }
    var busy by remember(profile.uid) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(if (open) "Kapat" else "Rozet ve unvanı yönet", { open = !open }, style = BtnStyle.OUTLINE)
        if (open) {
            IdentityName(profile.display, ProfileIdentity(profile.identity.role, verified, title), AdtTheme.type.title)
            IdentityLabels(ProfileIdentity(profile.identity.role, verified, title))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt("Mavi tik", AdtTheme.type.bodyStrong, Modifier.weight(1f))
                Btn(if (verified) "Açık" else "Kapalı", { verified = !verified }, style = BtnStyle.OUTLINE)
            }
            TextInput(title, { title = ProfileIdentity.cleanTitle(it) }, "Özel unvan (isteğe bağlı)", style = AdtTheme.type.body)
            Txt("Unvanı herkes görebilir. Mavi tik yönetici yetkisi vermez.", AdtTheme.type.caption, color = AdtTheme.colors.muted)
            Btn(if (busy) "Kaydediliyor…" else "Kaydet", {
                if (!busy) {
                    busy = true
                    scope.launch {
                        runCatching { app.social.setProfileBadge(profile.uid, verified, title) }
                            .onSuccess { app.toast("Profil rozeti güncellendi"); open = false; onSaved() }
                            .onFailure { app.toast(cloudMessage(it)) }
                        busy = false
                    }
                }
            }, style = BtnStyle.ACCENT)
        }
    }
}
