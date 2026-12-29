package com.alideniz.adtmusic.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import coil.imageLoader
import coil.request.ImageRequest
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.theme.CoverPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Widget'ta görünenler. [song] null: henüz hiçbir şey çalınmamış. */
data class WidgetState(val song: Song? = null, val playing: Boolean = false, val liked: Boolean = false)

/**
 * Ana ekran widget'ı: çalan şarkı, çal/duraklat, önceki, sonraki ve beğen. Boyutuna göre üç düzeni var.
 * Uygulama kapalıyken de çalışır: çal'a basınca son sıra kaldığı yerden sürer.
 */
class NowPlayingWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = work(context) { push(context, stored(context)) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        work(context) { push(context, stored(context)) }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ACTIONS) return super.onReceive(context, intent)
        work(context) {
            val app = context.container
            app.usage.feature(com.alideniz.adtmusic.core.UsageFeature.WIDGET)
            when (action) {
                TOGGLE -> app.player.togglePlay()
                NEXT -> app.player.next()
                PREV -> app.player.previous()
                LIKE -> app.player.state.value.current.let { it ?: stored(context).song }?.let { song ->
                    val liked = song.id in app.likedIds.value
                    app.dao.ensureSong(song)
                    app.dao.setLiked(song.id, if (liked) null else System.currentTimeMillis())
                    if (app.player.state.value.current == null) push(context, stored(context).copy(liked = !liked))
                }
            }
            // Servis bağlanıp çalmaya başlayana kadar süreç ayakta kalsın
            if (action != LIKE) withTimeoutOrNull(6_000) { app.player.state.first { it.connected } }
            delay(600)
        }
    }

    /** Alıcının kısa ömründe arka plan işi: bitince sisteme haber verilir. */
    private fun work(context: Context, block: suspend () -> Unit) {
        val pending = goAsync()
        context.container.appScope.launch(Dispatchers.Main) {
            try { withTimeoutOrNull(8_500) { block() } } catch (_: Throwable) { } finally { pending?.finish() }
        }
    }

    companion object {
        private const val TOGGLE = "com.alideniz.adtmusic.widget.TOGGLE"
        private const val NEXT = "com.alideniz.adtmusic.widget.NEXT"
        private const val PREV = "com.alideniz.adtmusic.widget.PREV"
        private const val LIKE = "com.alideniz.adtmusic.widget.LIKE"
        private val ACTIONS = setOf(TOGGLE, NEXT, PREV, LIKE)

        private fun ids(context: Context): IntArray = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
        }.getOrNull() ?: IntArray(0)

        /** Çalan şarkı; hiçbir şey çalmıyorsa son sıradaki şarkı. */
        private fun stored(context: Context): WidgetState {
            val app = context.container
            val live = app.player.state.value
            val s = app.settings
            val song = live.current ?: songsFromJson(s.lastQueue.value).let { it.getOrNull(s.lastIndex.value) ?: it.firstOrNull() }
            return WidgetState(song, live.isPlaying, song != null && song.id in app.likedIds.value)
        }

        /** Widget'ları [state] ile yeniler. Ana ekranda widget yoksa hiçbir şey yapmaz. */
        suspend fun push(context: Context, state: WidgetState) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val cover = state.song?.thumbnail?.let { loadCover(context, it) }
            val accent = state.song?.thumbnail?.let { runCatching { CoverPalette.accentFor(context, it) }.getOrNull() }?.toArgb() ?: ACCENT
            runCatching { AppWidgetManager.getInstance(context).updateAppWidget(ids, build(context, state, cover, accent)) }
        }

        fun build(context: Context, state: WidgetState, cover: Bitmap?, accent: Int): RemoteViews {
            if (Build.VERSION.SDK_INT < 31) return view(context, R.layout.widget_row, state, cover, accent)
            return RemoteViews(
                mapOf(
                    SizeF(110f, 40f) to view(context, R.layout.widget_square, state, cover, accent, tiny = true),
                    SizeF(110f, 110f) to view(context, R.layout.widget_square, state, cover, accent),
                    SizeF(230f, 40f) to view(context, R.layout.widget_row, state, cover, accent),
                    SizeF(230f, 110f) to view(context, R.layout.widget_wide, state, cover, accent),
                )
            )
        }

        internal fun view(context: Context, layout: Int, state: WidgetState, cover: Bitmap?, accent: Int, tiny: Boolean = false): RemoteViews {
            val v = RemoteViews(context.packageName, if (tiny) R.layout.widget_row else layout)
            val hasSong = state.song != null
            v.setTextViewText(R.id.w_title, state.song?.title ?: context.getString(R.string.app_name))
            v.setTextViewText(R.id.w_artist, state.song?.artist ?: context.getString(R.string.widget_empty))
            if (cover != null) v.setImageViewBitmap(R.id.w_cover, cover) else v.setImageViewResource(R.id.w_cover, R.drawable.widget_cover)
            // En dar hâlde yer az: kapak yerine şarkının adı görünür (zemin zaten kapağın renginde)
            if (tiny) v.setViewVisibility(R.id.w_cover, View.GONE)
            v.setImageViewResource(R.id.w_play, if (state.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)

            // Zemin: kapağın rengi kâğıt rengine karışır. Gece/gündüz değişince sistem kendisi öbür rengi seçer.
            val day = Look(accent, dark = false)
            val night = Look(accent, dark = true)
            tint(context, v, R.id.w_bg, day.bg, night.bg)
            tint(context, v, R.id.w_play_bg, day.ink, night.ink)
            tint(context, v, R.id.w_play, day.bg, night.bg)
            text(context, v, R.id.w_title, day.ink, night.ink)
            text(context, v, R.id.w_artist, day.soft, night.soft)
            if (layout != R.layout.widget_square || tiny) {
                tint(context, v, R.id.w_prev, day.ink, night.ink)
                tint(context, v, R.id.w_next, day.ink, night.ink)
                val side = if (hasSong && !tiny) View.VISIBLE else View.GONE
                v.setViewVisibility(R.id.w_prev, side)
                v.setViewVisibility(R.id.w_next, side)
                v.setOnClickPendingIntent(R.id.w_prev, broadcast(context, PREV))
                v.setOnClickPendingIntent(R.id.w_next, broadcast(context, NEXT))
            }
            if (layout == R.layout.widget_wide && !tiny) {
                v.setImageViewResource(R.id.w_like, if (state.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
                tint(context, v, R.id.w_like, if (state.liked) accent else day.ink, if (state.liked) accent else night.ink)
                v.setViewVisibility(R.id.w_like, if (hasSong) View.VISIBLE else View.GONE)
                v.setOnClickPendingIntent(R.id.w_like, broadcast(context, LIKE))
            }
            val open = PendingIntent.getActivity(
                context, 71,
                Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, hasSong),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(android.R.id.background, open)
            v.setOnClickPendingIntent(R.id.w_play_box, if (hasSong) broadcast(context, TOGGLE) else open)
            return v
        }

        private fun broadcast(context: Context, action: String) = PendingIntent.getBroadcast(
            context, action.hashCode(), Intent(context, NowPlayingWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun isNight(context: Context) =
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

        private fun tint(context: Context, v: RemoteViews, id: Int, day: Int, night: Int) {
            if (Build.VERSION.SDK_INT >= 31) v.setColorInt(id, "setColorFilter", day, night)
            else v.setInt(id, "setColorFilter", if (isNight(context)) night else day)
        }

        private fun text(context: Context, v: RemoteViews, id: Int, day: Int, night: Int) {
            if (Build.VERSION.SDK_INT >= 31) v.setColorInt(id, "setTextColor", day, night)
            else v.setTextColor(id, if (isNight(context)) night else day)
        }

        private class Look(accent: Int, dark: Boolean) {
            val bg = ColorUtils.blendARGB(if (dark) 0xFF121212.toInt() else 0xFFF4F2EE.toInt(), accent, if (dark) 0.26f else 0.24f)
            val ink = if (dark) 0xFFF6F4F0.toInt() else 0xFF111111.toInt()
            val soft = ColorUtils.blendARGB(ink, bg, 0.28f)
        }

        private const val ACCENT = 0xFFFF5A1F.toInt()
        private const val COVER_PX = 320

        private suspend fun loadCover(context: Context, url: String): Bitmap? = withTimeoutOrNull(5_000) {
            runCatching {
                val r = ImageRequest.Builder(context).data(url).size(COVER_PX).allowHardware(false).build()
                val src = (context.imageLoader.execute(r).drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                withContext(Dispatchers.Default) { rounded(src) }
            }.getOrNull()
        }

        /** Kare kırpılmış, köşeleri yuvarlatılmış kapak: her Android sürümünde aynı görünür. */
        internal fun rounded(src: Bitmap): Bitmap {
            val side = minOf(src.width, src.height)
            val out = Bitmap.createBitmap(COVER_PX, COVER_PX, Bitmap.Config.ARGB_8888)
            val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val k = COVER_PX.toFloat() / side
            shader.setLocalMatrix(android.graphics.Matrix().apply {
                setTranslate(-(src.width - side) / 2f, -(src.height - side) / 2f); postScale(k, k)
            })
            val r = COVER_PX * 0.16f
            Canvas(out).drawRoundRect(0f, 0f, COVER_PX.toFloat(), COVER_PX.toFloat(), r, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
            return out
        }
    }
}
