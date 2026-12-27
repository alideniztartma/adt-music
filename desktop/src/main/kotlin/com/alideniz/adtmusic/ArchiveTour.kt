package com.alideniz.adtmusic

import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.data.db.HistoryEntity
import com.alideniz.adtmusic.ui.AppUi
import com.alideniz.adtmusic.ui.Routes
import com.alideniz.adtmusic.ui.SheetSpec
import com.alideniz.adtmusic.ui.desktop.DeskUi
import com.alideniz.adtmusic.ui.desktop.SidePanel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Açılış arşivi hazırlanırken (acilis-arsivi.sh) sayfaların kendi kendine gezilmesi.
 *
 * Arşive yalnız o çalıştırmada yüklenen sınıflar girer. Eskiden uygulama ana sayfada bekleyip kapanıyordu, bu
 * yüzden diğer her sayfa ilk açılışında yüzlerce sınıfı jar'lardan okuyup denetliyor ve takılıyordu. Turda
 * sayfalar, oynatıcı, yan paneller ve şarkı menüleri birer kez açılır; hepsi arşive girer.
 *
 * Kullanıcının bilgisayarında hiç çalışmaz: "adt.arsiv" yalnız paketlemede, boş bir veri klasörüyle verilir.
 */
object ArchiveTour {
    val active = System.getProperty("adt.arsiv") != null

    /** Tur bitince tamamlanır; uygulama ondan sonra kapanır ve Java arşivi yazar. */
    val finished = CompletableDeferred<Unit>()

    internal val pages = listOf(
        Routes.LIKED, Routes.DOWNLOADS, Routes.HISTORY, Routes.FOLLOWING, Routes.MOMENTS,
        Routes.mix("daily"), Routes.WRAPPED, Routes.STATS, Routes.BADGES, Routes.FRIENDS, Routes.BLENDS,
        Routes.SETTINGS, Routes.EQUALIZER, Routes.IMPORT, Routes.account(), Routes.SEARCH, Routes.LIBRARY,
    )

    suspend fun run(app: AppContainer, ui: AppUi, desk: DeskUi) {
        try {
            delay(3000) // ana sayfa ve açılış işleri otursun
            val songs = samples(app) ?: return
            pages.forEach { step { ui.navigate(it) } }
            step { ui.navigate(Routes.HOME) }

            val song = songs.first()
            step { app.player.play(songs) }
            step { ui.show(SheetSpec.SongOptions(song)) }
            step { ui.show(SheetSpec.AddToPlaylist(listOf(song))) }
            step { ui.show(SheetSpec.SongInfo(song)) }
            step { ui.show(SheetSpec.SleepTimer) }
            step { ui.show(SheetSpec.Speed) }
            step { ui.dismiss() }
            step { desk.panel = SidePanel.LYRICS }
            step { desk.panel = SidePanel.QUEUE }
            step { ui.openPlayer() }
            step { ui.openPlayer(lyrics = true) }
            step { app.player.pause() }
        } finally {
            finished.complete(Unit)
        }
    }

    /** Bir sayfa açılmazsa tur sürer: arşiv biraz eksik kalır, paketleme bozulmaz. */
    private suspend fun step(action: () -> Unit) {
        runCatching(action).onFailure { println("Arşiv turu: $it") }
        delay(700)
    }

    /** Listeler dolu görünsün diye örnek kayıtlar. Veri klasörü boş değilse hiçbir şey yazmaz. */
    private suspend fun samples(app: AppContainer): List<Song>? {
        if (app.dao.lastPlayed() != null) return null
        val cover = File(app.context.cacheDir, "arsiv.png")
        javax.imageio.ImageIO.write(BufferedImage(320, 320, BufferedImage.TYPE_INT_RGB), "png", cover)
        val songs = List(16) { Song("arsiv%06d".format(it), "Örnek şarkı $it", "Sanatçı ${it % 5}", cover.absolutePath, 30) }
        val now = System.currentTimeMillis()
        songs.forEachIndexed { i, s ->
            app.dao.ensureSong(s)
            repeat(3) { app.dao.insertHistory(HistoryEntity(songId = s.id, playedAt = now - (i * 3L + it) * 7 * 3_600_000L, listenedMs = 30_000)) }
            app.dao.markPlayed(s.id, now - i * 3_600_000L)
            if (i % 2 == 0) app.dao.setLiked(s.id, now)
            File(app.media.downloadsDir, "${s.id}.wav").writeBytes(silence(seconds = 30))
        }
        app.dao.createPlaylistWith("Örnek liste", songs, null)
        return songs
    }

    /** Sessiz WAV (8 kHz, tek kanal, 8 bit): oynatma yolu internetsiz denenebilsin. */
    internal fun silence(seconds: Int): ByteArray {
        val rate = 8000
        val size = rate * seconds
        val head = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate); putShort(1); putShort(8)
            put("data".toByteArray()); putInt(size)
        }
        return ByteArrayOutputStream(44 + size).apply { write(head.array()); write(ByteArray(size) { 128.toByte() }) }.toByteArray()
    }
}
