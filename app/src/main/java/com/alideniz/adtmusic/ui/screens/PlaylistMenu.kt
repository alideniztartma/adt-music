package com.alideniz.adtmusic.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.SharedList
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.components.ActionTile
import com.alideniz.adtmusic.ui.components.Cover
import com.alideniz.adtmusic.ui.components.SheetItem
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.icons.AdtIcons
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.alideniz.adtmusic.util.shareText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Bir çalma listesinin menüsü: kütüphanede basılı tutunca ya da liste sayfasındaki ⋯ ile açılır. */
@Composable
fun PlaylistMenuContent(spec: SheetSpec.PlaylistMenu, ui: AppUi) {
    val context = LocalContext.current
    val app = context.container
    val c = AdtTheme.colors
    val id = spec.id
    val playlist by remember(id) { app.dao.playlist(id) }.collectAsState(initial = null)
    val entities by remember(id) { app.dao.playlistSongs(id) }.collectAsState(initial = null)
    val songs = remember(entities) { entities.orEmpty().map { it.toSong() } }
    val p = playlist ?: return

    Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.coverPath != null) Cover(p.coverPath, Modifier.size(56.dp)) else MosaicCover(songs.map { it.thumbnail }, Modifier.size(56.dp), AdtTheme.smallShape)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(p.name, AdtTheme.type.title, maxLines = 2)
            Txt("${songs.size} şarkı", AdtTheme.type.caption, color = c.muted)
        }
    }
    fun share() {
        shareText(context, p.name, SharedList.message(p.name, songs.map { Triple(it.id, it.title, it.artist) }))
        ui.dismiss()
    }
    if (songs.isNotEmpty() && spec.fromLibrary) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionTile(AdtIcons.Play, "Çal", Modifier.weight(1f)) { app.player.play(songs); ui.dismiss() }
        ActionTile(AdtIcons.Shuffle, "Karıştır", Modifier.weight(1f)) { app.player.play(songs, shuffle = true); ui.dismiss() }
        ActionTile(AdtIcons.Queue, "Sıraya ekle", Modifier.weight(1f)) { app.player.addToQueue(songs); ui.dismiss() }
    }
    Spacer(Modifier.height(4.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        if (songs.isNotEmpty()) SheetItem(AdtIcons.Share, "Paylaş", { share() })
        val pinned = id in app.library.pinned.collectAsState().value.orEmpty()
        SheetItem(AdtIcons.Pin, if (pinned) "Başa tutturmayı bırak" else "Başa tuttur", { app.library.setPinned(id, !pinned); ui.dismiss() }, tint = if (pinned) c.accent else c.ink)
        val keep = id in app.offlineLists.ids.collectAsState(initial = emptySet()).value
        SheetItem(if (keep) AdtIcons.Check else AdtIcons.Download, if (keep) "İnternetsiz hazır tutuluyor · Bırak" else "İnternetsiz hazır tut", {
            app.appScope.launch {
                app.offlineLists.set(id, !keep)
                app.toast(if (keep) "Yeni eklenen şarkılar artık kendiliğinden inmeyecek" else "Şarkılar iniyor. Sonradan eklediklerin de kendiliğinden inecek.")
            }
            ui.dismiss()
        }, tint = if (keep) c.accent else c.ink)
        if (remember { canPin(context) }) SheetItem(AdtIcons.Home, "Ana ekrana ekle", {
            app.appScope.launch { pinPlaylist(context, id, p.name, p.coverPath ?: songs.firstOrNull()?.thumbnail) }
            ui.dismiss()
        })
        SheetItem(AdtIcons.Palette, "Kapağını değiştir", {
            ui.show(SheetSpec.PlaylistCover(id, p.name, songs.size, songs.map { it.thumbnail }.take(12), hasCustom = p.coverPath != null))
        })
        SheetItem(AdtIcons.Edit, "Adını ve açıklamasını düzenle", { ui.show(SheetSpec.EditPlaylist(id, p.name, p.description)) })
        SheetItem(AdtIcons.Trash, "Listeyi sil", {
            ui.show(SheetSpec.Confirm("Liste silinsin mi?", "\"${p.name}\" kalıcı olarak silinecek. Şarkılar beğenilerinde ve indirmelerinde kalır.", "Sil") {
                app.appScope.launch { // ekran kapansa da silme yarıda kalmasın
                    app.offlineLists.set(id, false)
                    app.library.setPinned(id, false)
                    app.dao.deletePlaylist(id)
                    runCatching { shortcuts(context)?.disableShortcuts(listOf("pl:$id"), "Bu liste silindi") }
                }
                spec.onDeleted()
            })
        }, tint = c.accent)
    }
}

private fun shortcuts(context: Context): ShortcutManager? = context.getSystemService(ShortcutManager::class.java)

private fun canPin(context: Context): Boolean = runCatching { shortcuts(context)?.isRequestPinShortcutSupported == true }.getOrDefault(false)

/** Listeyi telefonun ana ekranına, kendi kapağıyla bir simge olarak koyar (telefon onay sorar). */
private suspend fun pinPlaylist(context: Context, id: Long, name: String, cover: String?) {
    val icon = cover?.let { url ->
        withTimeoutOrNull(5_000) {
            runCatching {
                val r = ImageRequest.Builder(context).data(url).size(PIN_PX).allowHardware(false).build()
                (context.imageLoader.execute(r).drawable as? BitmapDrawable)?.bitmap?.let { withContext(Dispatchers.Default) { pinIcon(it) } }
            }.getOrNull()
        }
    }
    val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
        .putExtra("shortcut", "playlist:$id").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val info = ShortcutInfo.Builder(context, "pl:$id").setShortLabel(name.ifBlank { "Liste" }.take(30)).setIntent(intent)
        .setIcon(if (icon != null) Icon.createWithAdaptiveBitmap(icon) else Icon.createWithResource(context, R.drawable.ic_shortcut_mix)).build()
    val asked = runCatching { shortcuts(context)?.requestPinShortcut(info, null) == true }.getOrDefault(false)
    if (!asked) context.container.toast("Telefonun ana ekranı bunu desteklemiyor")
}

private const val PIN_PX = 324

/** Uyarlanabilir simge: telefon kenarları kendi biçiminde kırpar, kapak kareyi tam doldurur. */
internal fun pinIcon(src: Bitmap): Bitmap {
    val side = minOf(src.width, src.height)
    val left = (src.width - side) / 2; val top = (src.height - side) / 2
    val out = Bitmap.createBitmap(PIN_PX, PIN_PX, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(src, Rect(left, top, left + side, top + side), Rect(0, 0, PIN_PX, PIN_PX), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

/** Paylaşılan listeyi kütüphaneye ekler ve açar. Aynı bağlantı ikinci kez gelirse yeni kopya oluşmaz. */
suspend fun openSharedList(app: AppContainer, ui: AppUi, shared: SharedList.Parsed) {
    val key = SharedList.link(shared.title, shared.ids)
    app.dao.playlistsOnce().firstOrNull { it.sourceUrl == key }?.let { ui.navigate(Routes.playlist(it.id)); return }
    app.toast("Liste açılıyor…")
    val gate = Semaphore(6)
    val songs: List<Song> = coroutineScope {
        shared.ids.map { id ->
            async { app.dao.song(id)?.toSong() ?: gate.withPermit { runCatching { app.youtube.song(id) }.getOrNull() } }
        }.awaitAll()
    }.filterNotNull()
    if (songs.isEmpty()) { app.toast("Liste açılamadı. İnternetini denetleyip yeniden dene."); return }
    val id = app.dao.createPlaylistWith(shared.title.ifBlank { "Paylaşılan liste" }, songs, key)
    if (songs.size < shared.ids.size) app.toast("${shared.ids.size - songs.size} şarkı bulunamadı, kalanlar eklendi") else app.toast("Liste kütüphanene eklendi")
    ui.navigate(Routes.playlist(id))
}
