package com.alideniz.adtmusic.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme

/** "Bir daha önerme" denen şarkılar: çarpıya basınca yeniden önerilebilir olur. */
@Composable
fun NotWantedContent(ui: AppUi) {
    val app = LocalContext.current.container
    val c = AdtTheme.colors
    val songs by app.notWanted.songs.collectAsState()
    Txt("Önerilmeyen şarkılar", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    Txt(
        if (songs.isEmpty()) "Radyoda ya da önerilerde sevmediğin bir şarkı çıkarsa ⋯ menüsünden “Bir daha önerme” de. Buradan geri alabilirsin."
        else "Radyoda, karışımlarda ve ana sayfa önerilerinde çıkmazlar. Aramada bulup yine çalabilirsin.",
        AdtTheme.type.caption, Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp), color = c.muted,
    )
    LazyColumn(Modifier.heightIn(max = 420.dp)) {
        items(songs, key = { it.id }) { s ->
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(s.thumbnail, Modifier.size(44.dp), shape = AdtTheme.smallShape)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(s.title, AdtTheme.type.bodyStrong, maxLines = 1)
                    Txt(s.artist, AdtTheme.type.caption, color = c.muted, maxLines = 1)
                }
                IconBtn(AdtIcons.Close, "Yeniden önerilebilsin: ${s.title}", { app.notWanted.remove(s.id) }, tint = c.muted, size = 44.dp, iconSize = 18.dp)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Btn("Tamam", { ui.dismiss() }, Modifier.fillMaxWidth().padding(horizontal = 24.dp), style = BtnStyle.INK)
    Spacer(Modifier.height(8.dp))
}
