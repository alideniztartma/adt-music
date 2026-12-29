package com.alideniz.adtmusic.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.LocalAppUi
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.Btn
import com.alideniz.adtmusic.ui.components.BtnStyle
import com.alideniz.adtmusic.ui.components.IconBtn
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.components.press
import com.alideniz.adtmusic.ui.icons.AdtIcon
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme

/** Güncellemeden sonra bir kez gösterilen yenilikler. Çoğu bir hareketin arkasında: söylenmezse fark edilmez. */
object WhatsNew {
    /** Yeni maddeler eklenince artırılır; daha önce görenlere kart yeniden çıkar. */
    const val EDITION = 8

    class Item(val icon: ImageVector, val title: String, val text: String)

    val items = listOf(
        Item(AdtIcons.Account, "Profilin yenilendi", "Sağ üstteki resmine dokun. Kapağını seç, listelerini ve sanatçılarını sabitle, bölümleri istediğin gibi sırala."),
        Item(AdtIcons.Radio, "Arkadaşın ne dinliyor", "Sayfasına gir, o an çalanı gör, dokun ve sen de aç. Senin çaldığını ve özetini de yalnızca arkadaşların görür; profilinde Bölümler'den kapatabilirsin."),
        Item(AdtIcons.Guess, "Arkadaşınla yarış", "Arkadaşının sayfasında Tahmin yarışı'na dokun. Aynı parçaları ikiniz de dinlersiniz, puanlar karşılaşır."),
        Item(AdtIcons.Star, "Haftanın şarkısı", "Profilinden seç, arkadaşların 7 gün ana sayfasında görsün. Favori şarkılarına tepki de bırakabilirsin."),
        Item(AdtIcons.Guess, "Şarkıyı tahmin et", "Kütüphane'de. Kendi müziğinden 10 parça çalar, hangisi olduğunu bul."),
        Item(AdtIcons.Clock, "Masa saati", "Oynatıcıda Uyku'ya dokun. Büyük saat, kapak ve sözler; yana kaydırınca görünüm değişir."),
        Item(AdtIcons.History, "Geçmişten çıkar", "Tekrar dinle'deki ya da Geçmiş'teki şarkıya basılı tut."),
        Item(AdtIcons.Moment, "Hareketli kapak", "Resmî klibi olan şarkılarda kapak canlanır. Ayarlar, Oynatıcı bölümünden aç."),
        Item(AdtIcons.Clip, "Klibi izle", "Şarkının ⋯ menüsünde. Ana ekrana çıkınca küçük pencerede sürer."),
        Item(AdtIcons.Alarm, "Şarkıyla uyan", "Bir şarkının ⋯ menüsünden \"Bununla uyan\"a dokun, sabah onunla uyan."),
        Item(AdtIcons.Globe, "Sözlerin Türkçesi", "Yabancı sözlerin altında çevirisi. Sözler açıkken köşedeki ayardan aç."),
        Item(AdtIcons.Share, "Şarkı kartı", "Paylaş'a dokun, hikâyene uygun görsel hazır."),
        Item(AdtIcons.Lyrics, "Harf harf sözler", "Harf animasyonu varsayılan. Söz ayarından 0,25 saniyelik adımlarla zamanı düzelt; gezerken Çalan söze dön'e dokun."),
        Item(AdtIcons.PlayNext, "Sıradaki yap", "Sıradaki şarkıyı çoğaltmadan çalanın hemen arkasına taşı."),
        Item(AdtIcons.Search, "Listelerimde ara", "Kütüphanede kayıtlı listelerini adına ya da açıklamasına göre bul."),
        Item(AdtIcons.Import, "Listeni getir", "Spotify'da listeni paylaş, ADT Music'i seç. Şarkılar kendiliğinden gelir."),
        Item(AdtIcons.Speed, "Karaoke", "Oynatıcıda Hız'a dokun, vokali kıs, kendin söyle."),
        Item(AdtIcons.PlaylistAdd, "Listeye basılı tut", "Paylaş, ana ekrana ekle, başa tuttur ya da internetsiz hazır tut."),
        Item(AdtIcons.Check, "Birden çok seç", "Bir şarkının ⋯ menüsünde. Seçtiklerini topluca çal, listeye ekle, indir."),
        Item(AdtIcons.Queue, "Kaydırarak yönet", "Şarkıyı sağa kaydır, sıraya girsin. Mini oynatıcıyı aşağı at, müzik dursun."),
        Item(AdtIcons.Lyrics, "Sözü düzelt", "Sözler kayıyorsa öne ya da geri al, yanlışsa başkasını seç."),
        Item(AdtIcons.NotWanted, "Bir daha önerme", "Sevmediğin şarkı radyoda ve karışımlarda çıkmasın."),
        Item(AdtIcons.Mic, "Sesle iste", "Google Asistan'a ya da arabada “beğenilenleri çal” de."),
        Item(AdtIcons.Home, "Ana ekran widget'ı", "Uygulamayı açmadan çal, geç, beğen."),
    )

    /** [seen]: en son görülen sayı. [updated]: uygulama yeni kurulmadı, güncellendi. */
    fun shouldShow(seen: Int, updated: Boolean): Boolean = updated && seen < EDITION

    fun wasUpdated(context: Context): Boolean = runCatching {
        val i = context.packageManager.getPackageInfo(context.packageName, 0)
        i.lastUpdateTime > i.firstInstallTime
    }.getOrDefault(false)
}

/** Ana sayfadaki ince kart: bakınca ya da kapatınca bir daha çıkmaz. */
@Composable
fun NewsCard() {
    val context = LocalContext.current
    val app = context.container
    val ui = LocalAppUi.current
    val c = AdtTheme.colors
    val seen by app.settings.seenNews.flow.collectAsState()
    val updated = remember { WhatsNew.wasUpdated(context) }
    AnimatedVisibility(WhatsNew.shouldShow(seen, updated)) {
        Row(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).fillMaxWidth().clip(AdtTheme.shape).background(c.surface)
                .press(label = "Yeniliklere bak") { app.settings.seenNews.set(WhatsNew.EDITION); ui.show(SheetSpec.News) }.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdtIcon(AdtIcons.Moment, null, tint = c.accent, size = 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Txt("Güncellendi: bunları dene", AdtTheme.type.bodyStrong, maxLines = 1)
                Txt("Yeni profil, arkadaşın ne dinliyor…", AdtTheme.type.caption, color = c.muted, maxLines = 1)
            }
            IconBtn(AdtIcons.Close, "Kapat", { app.settings.seenNews.set(WhatsNew.EDITION) }, tint = c.faint, size = 40.dp, iconSize = 18.dp)
        }
    }
}

@Composable
fun NewsContent(ui: AppUi) {
    val c = AdtTheme.colors
    Txt("Bunları dene", AdtTheme.type.headline, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        WhatsNew.items.forEach { n ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(AdtTheme.smallShape).background(c.surface), contentAlignment = Alignment.Center) {
                    AdtIcon(n.icon, null, tint = c.accent, size = 22.dp)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Txt(n.title, AdtTheme.type.bodyStrong)
                    Txt(n.text, AdtTheme.type.caption, color = c.muted)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Btn("Tamam", { ui.dismiss() }, Modifier.fillMaxWidth(), style = BtnStyle.INK)
        Spacer(Modifier.height(8.dp))
    }
}
