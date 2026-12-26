package com.alideniz.adtmusic.shots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.playback.NowPlayingWidget
import com.alideniz.adtmusic.playback.WidgetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.URI

/** Ana ekran widget'ının üç düzenini örnek şarkıyla çizer (app/build/shots). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class WidgetScreenshotTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun draw(name: String, layout: Int, w: Int, h: Int, state: WidgetState, night: Boolean = false, tiny: Boolean = false): View {
        val ctx = if (!night) context else context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        )
        val cover = state.song?.thumbnail?.let { t -> runCatching { BitmapFactory.decodeFile(File(URI(t)).path) }.getOrNull() }?.let { NowPlayingWidget.rounded(it) }
        val v = NowPlayingWidget.view(ctx, layout, state, cover, 0xFFFF7A3D.toInt(), tiny).apply(ctx, FrameLayout(ctx))
        val d = context.resources.displayMetrics.density
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, pw, ph)
        val out = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(out))
        File("build/shots").mkdirs()
        File("build/shots/$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return v
    }

    private val song = WidgetState(Samples.songs[0], playing = true, liked = true)

    @Test fun genis() {
        val v = draw("w1-genis", R.layout.widget_wide, 340, 150, song)
        assertEquals(View.VISIBLE, v.findViewById<View>(R.id.w_like).visibility)
        draw("w1-genis-koyu", R.layout.widget_wide, 340, 150, song.copy(playing = false, liked = false), night = true)
    }

    @Test fun satirVeKare() {
        draw("w2-satir", R.layout.widget_row, 340, 68, song)
        draw("w3-kare", R.layout.widget_square, 160, 160, song)
        draw("w4-dar", R.layout.widget_square, 160, 68, song, tiny = true)
    }

    @Test fun bosken() {
        val v = draw("w5-bos", R.layout.widget_row, 340, 68, WidgetState())
        assertEquals(View.GONE, v.findViewById<View>(R.id.w_next).visibility)
        assertNotNull(NowPlayingWidget.build(context, WidgetState(), null, 0))
    }
}
