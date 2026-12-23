package com.alideniz.adtmusic.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.ui.screens.FriendHero
import com.alideniz.adtmusic.ui.screens.HeartBurstLayer
import com.alideniz.adtmusic.ui.screens.OurSongCard
import com.alideniz.adtmusic.ui.theme.AdtOrange
import com.alideniz.adtmusic.ui.theme.AdtTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Arkadaş sayfasının premium parçaları ve kalp patlamasının kareleri (app/build/shots).
 * Sayfanın kendisi buluttan veri ister; burada aynı parçalar örnek veriyle çizilir.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class LoveScreenshotTest {

    @Before fun prepare() { Samples.blockNetwork() }

    private val opts = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.6))

    @Composable
    private fun Page(love: Boolean, loved: Boolean, showBadge: Boolean = true, burst: Float? = null) {
        // Animasyonlar kapalı: sonsuz animasyonlar (ışık, plak, kalp atışı) görüntü almayı bekletmesin
        AdtTheme(themeMode = "light", accent = AdtOrange, love = love, reduceMotion = true) {
            val c = AdtTheme.colors
            val d = LocalDensity.current
            Box(Modifier.fillMaxSize().background(c.paper)) {
                Column(Modifier.statusBarsPadding()) {
                    Spacer(Modifier.height(56.dp))
                    FriendHero("Deniz", "@deniz · Çevrimiçi", null, true, "Sen", null, loved = loved, showBadge = showBadge)
                    Spacer(Modifier.height(18.dp))
                    if (loved) OurSongCard(Samples.songs[0], spinning = true, togetherMs = 3 * 3_600_000L + 12 * 60_000L, onListen = {}, setLabel = "Çalanla değiştir", onSet = {})
                }
                if (burst != null) with(d) {
                    // Başlıktaki kalp (sağ üst) → karttaki yeri (iki avatarın arası)
                    HeartBurstLayer(
                        burst,
                        origin = Offset(305.dp.toPx(), 28.dp.toPx()),
                        target = Offset(187.dp.toPx(), 170.dp.toPx()),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage(File("build/shots/$name.png").path, opts, content)

    @Test fun hero() = shot("50-arkadas-kart") { Page(love = false, loved = false) }
    @Test fun heroLoved() = shot("51-arkadas-kart-kalp") { Page(love = true, loved = true) }

    @Test fun burstFrames() {
        listOf(0.08f, 0.2f, 0.32f, 0.45f, 0.6f, 0.75f, 0.9f, 1f).forEachIndexed { i, p ->
            shot("52-kalp-patlama-${i + 1}") { Page(love = true, loved = true, showBadge = p > 0.86f, burst = if (p < 1f) p else null) }
        }
    }
}
