package com.alideniz.adtmusic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.ui.components.Chip
import com.alideniz.adtmusic.ui.components.SectionTitle
import com.alideniz.adtmusic.ui.components.SongCard
import com.alideniz.adtmusic.ui.components.SongRow
import com.alideniz.adtmusic.ui.components.Txt
import com.alideniz.adtmusic.ui.theme.AdtTheme

/**
 * Açılış ısınması. Java, bir ekranı ilk kez çizerken yüzlerce sınıfı ve yazı tiplerini o anda yükler; bu,
 * pencere açıldıktan sonra arayüzü dondurur. Aynı parçaları pencere açılmadan, ayrı bir iş parçacığında ve
 * görünmeyen küçük bir sahnede bir kez çizdirmek o beklemeyi pencereden önceye alır.
 *
 * Pencere açılmadan önce bitmesi beklenir (bkz. main): Compose iki iş parçacığında aynı anda ısınmasın.
 */
fun startWarmup(): Thread = Thread({
    runCatching { SingletonImageLoader.get(PlatformContext.INSTANCE) }
    runCatching { renderSample() }
}, "adt-isinma").apply { isDaemon = true; start() }

private fun renderSample() {
    val songs = List(4) { Song("isinma$it", "Örnek şarkı", "Sanatçı", null, 180) }
    val scene = ImageComposeScene(width = 640, height = 480) {
        AdtTheme(themeMode = "light", accent = com.alideniz.adtmusic.ui.theme.AdtOrange) {
            Column(Modifier.fillMaxSize()) {
                Txt("ADT", AdtTheme.type.display)
                Row {
                    Txt("Müzik", AdtTheme.type.body)
                    Txt("Müzik", AdtTheme.type.caption, maxLines = 1)
                    BasicTextField("", {})
                }
                LazyRow { items(songs) { Chip(it.title, false, {}) } }
                LazyColumn {
                    item { SectionTitle("Örnek") }
                    item { LazyRow { items(songs) { SongCard(it, {}, {}) } } }
                    items(songs) { SongRow(it, {}, {}, index = 1, liked = true) }
                }
            }
        }
    }
    try {
        scene.render(0)
        scene.render(16_000_000)
    } finally {
        scene.close()
    }
}
