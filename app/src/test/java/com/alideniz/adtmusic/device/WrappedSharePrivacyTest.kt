package com.alideniz.adtmusic.device

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.ui.screens.redactWrappedShare
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A personal row is never carried into the default share bitmap. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WrappedSharePrivacyTest {
    @Test fun privatePixelsAreCompletelyReplacedInCopy() {
        val original = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        original.eraseColor(Color.BLUE)
        for (y in 60 until 120) for (x in 20 until 300) original.setPixel(x, y, Color.MAGENTA)
        val exported = redactWrappedShare(original, Rect(20f, 60f, 300f, 120f), Color.BLACK, Color.BLACK, 4f)!!
        for (y in 60 until 120) for (x in 20 until 300) assertEquals(Color.BLACK, exported.getPixel(x, y))
        assertEquals(Color.BLUE, exported.getPixel(0, 0))
        assertEquals(Color.MAGENTA, original.getPixel(40, 80))
    }

    @Test fun invalidOrOffscreenRegionFailsClosed() {
        val original = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        assertNull(redactWrappedShare(original, Rect(0f, 0f, 0f, 0f), Color.BLACK, Color.WHITE, 0f))
        assertNull(redactWrappedShare(original, Rect(110f, 110f, 120f, 120f), Color.BLACK, Color.WHITE, 0f))
    }
}
