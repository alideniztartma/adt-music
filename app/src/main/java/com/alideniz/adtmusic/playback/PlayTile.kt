package com.alideniz.adtmusic.playback

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Hızlı ayarlardaki çal/duraklat düğmesi. Uygulama kapalıyken de son sırayı kaldığı yerden sürdürür. */
class PlayTile : TileService() {
    private var watch: Job? = null

    override fun onStartListening() {
        watch?.cancel()
        val app = container
        watch = app.appScope.launch(Dispatchers.Main) {
            app.player.state.map { it.isPlaying to it.current?.title }.distinctUntilChanged().collect { (playing, title) ->
                show(playing, title ?: lastTitle())
            }
        }
    }

    override fun onStopListening() { watch?.cancel(); watch = null }

    override fun onDestroy() { watch?.cancel(); super.onDestroy() }

    override fun onClick() {
        val app = container
        if (app.player.state.value.current == null && lastTitle() == null) {
            android.widget.Toast.makeText(this, "Önce uygulamada bir şarkı çal", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        app.appScope.launch(Dispatchers.Main) {
            app.player.togglePlay()
            withTimeoutOrNull(6_000) { app.player.state.first { it.connected } }
            delay(600)
        }
    }

    private fun lastTitle(): String? = container.settings.let { s ->
        songsFromJson(s.lastQueue.value).let { it.getOrNull(s.lastIndex.value) ?: it.firstOrNull() }?.title
    }

    private fun show(playing: Boolean, title: String?) {
        val tile = qsTile ?: return
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(this, if (playing) R.drawable.ic_w_pause else R.drawable.ic_notification)
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = title ?: "Henüz şarkı yok"
        tile.updateTile()
    }

    companion object {
        /** Düğmeyi eklemek için sistemin kendi onayını açar (Android 13 ve üstü). */
        fun offer(context: Context) {
            if (Build.VERSION.SDK_INT < 33) return
            val app = context.container
            val bar = context.getSystemService(StatusBarManager::class.java) ?: return
            runCatching {
                bar.requestAddTileService(
                    ComponentName(context, PlayTile::class.java), context.getString(R.string.app_name),
                    Icon.createWithResource(context, R.drawable.ic_notification), context.mainExecutor,
                ) { if (it == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) app.toast("Düğme zaten hızlı ayarlarda") }
            }
        }

        /** Widget'ı ana ekrana koymak için sistemin onayını açar; ana ekran bunu desteklemiyorsa yolunu söyler. */
        fun offerWidget(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ok = m != null && m.isRequestPinAppWidgetSupported &&
                runCatching { m.requestPinAppWidget(ComponentName(context, NowPlayingWidget::class.java), null, null) }.getOrDefault(false)
            if (!ok) context.container.toast("Ana ekranda boş yere basılı tut, Widget'lar'dan ADT Music'i seç")
        }
    }
}
