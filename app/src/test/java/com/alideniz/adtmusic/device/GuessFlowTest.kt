package com.alideniz.adtmusic.device

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.AdtApp
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.GuessGame
import com.alideniz.adtmusic.data.Song
import com.alideniz.adtmusic.shots.FakeYouTube
import com.alideniz.adtmusic.shots.Samples
import com.alideniz.adtmusic.shots.SilentGuessSound
import com.alideniz.adtmusic.ui.screens.GuessViewModel
import com.alideniz.adtmusic.ui.screens.GuessViewModel.Phase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** Oyunun baştan sona gidişi: sessiz parçalarla, gerçek veritabanı ve saatle. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GuessFlowTest {
    private val app get() = ApplicationProvider.getApplicationContext<AdtApp>().container
    private val sound = SilentGuessSound()
    private val looper get() = shadowOf(Looper.getMainLooper())

    @Before fun hazirla() {
        Samples.blockNetwork()
        app.youtube = FakeYouTube()
        app.guessSound = { sound }
        runBlocking {
            (1..30).forEach { i ->
                val s = Song("oyun%07d".format(i), "Parça $i", "Sanatçı ${i % 6}", null, 200)
                app.dao.ensureSong(s); app.dao.markPlayed(s.id, 1000L * i)
            }
        }
    }

    private fun game(): GuessViewModel {
        val vm = GuessViewModel(app)
        var tries = 0
        while (vm.sources.isNullOrEmpty() && tries++ < 200) { Thread.sleep(20); looper.idle() }
        vm.selected = "heard"
        return vm
    }

    private fun GuessViewModel.pick(right: Boolean) {
        val r = round!!
        answer(if (right) r.answer else r.options.first { it.id != r.answer.id })
    }

    @Test fun onSoruVePuan() {
        val vm = game()
        vm.start()
        assertEquals(10, vm.total)
        repeat(10) { i ->
            assertEquals(Phase.LISTEN, vm.phase)
            looper.idleFor(2, TimeUnit.SECONDS)
            vm.pick(right = i != 4)
            assertEquals(Phase.ANSWERED, vm.phase)
            // Kendiliğinden sıradakine geçer (yanlışta bir saniye geç)
            looper.idleFor(if (i == 4) 3_200 else 2_200, TimeUnit.MILLISECONDS)
        }
        assertEquals(Phase.RESULT, vm.phase)
        assertEquals(9, vm.answers.count { it.correct })
        // 2 saniyede doğru: 840; üst üste ekleri 0,50,100,150 ve yanlıştan sonra yine baştan 0,50,100,150,200
        assertEquals(9 * 840 + 300 + 500, vm.score)
        assertFalse("ilk oyunda rekor sözü edilmez", vm.record)
        assertEquals(vm.score, app.settings.guessBest.value)
        assertEquals("aynı şarkı iki kez sorulmaz", 10, vm.answers.map { it.round.answer.id }.distinct().size)
        // İkinci oyunda sorulmamışlar önce gelir
        val first = vm.answers.map { it.round.answer.id }.toSet()
        vm.start()
        assertFalse(vm.round!!.answer.id in first)
        assertFalse(vm.record)
    }

    @Test fun sureDolarsaYanlisSayilir() {
        val vm = game(); vm.start()
        looper.idleFor(GuessGame.LIMIT_MS + 50, TimeUnit.MILLISECONDS)
        assertEquals(Phase.ANSWERED, vm.phase)
        assertEquals(null, vm.answers.single().picked)
        assertEquals(0, vm.score)
    }

    @Test fun parcaDuyulmadanYanitVeSureYok() {
        sound.manual = true
        val vm = game(); vm.start()
        vm.pick(true)
        assertEquals("duyulmadan basmak sayılmaz", Phase.LISTEN, vm.phase)
        val slow = vm.round!!.answer.id
        looper.idleFor(5, TimeUnit.SECONDS)
        assertEquals(slow, vm.round!!.answer.id)
        // 12 saniyede açılmayan parçanın yerine başkası gelir
        looper.idleFor(8, TimeUnit.SECONDS)
        assertTrue(vm.round!!.answer.id != slow)
        sound.onHeard(vm.round!!.answer.id)
        vm.pick(true)
        assertEquals(1000, vm.score)
    }

    @Test fun acilmayanSarkilarAtlanir() {
        (1..30).filter { it % 10 == 0 }.forEach { sound.broken += "oyun%07d".format(it) }
        val vm = game(); vm.start()
        var guard = 0
        while (vm.phase != Phase.RESULT && guard++ < 40) {
            assertTrue(vm.round!!.answer.id !in sound.broken)
            vm.pick(true); looper.idleFor(3, TimeUnit.SECONDS)
        }
        assertEquals(10, vm.answers.size)
    }

    @Test fun hicbiriAcilmazsaBasaDonerVeSoyler() {
        sound.allBroken = true
        val vm = game(); vm.start()
        assertEquals(Phase.SETUP, vm.phase)
        assertNotNull(vm.message)
        // Bağlantı düzelince oynanır, uyarı kalkar
        sound.allBroken = false
        vm.start()
        assertEquals(Phase.LISTEN, vm.phase)
        assertEquals(null, vm.message)
    }

    @Test fun arkayaGecinceSureDurur() {
        val vm = game(); vm.start()
        looper.idleFor(3, TimeUnit.SECONDS)
        vm.pause()
        looper.idleFor(60, TimeUnit.SECONDS)
        assertEquals("beklerken süre dolmaz", Phase.LISTEN, vm.phase)
        vm.resume()
        looper.idleFor(6, TimeUnit.SECONDS)
        assertEquals(Phase.LISTEN, vm.phase)
        vm.pick(true)
        assertTrue(vm.answers.single().elapsedMs in 8_900..9_100)
    }

    @Test fun geriTusuEldekilerleBitirir() {
        val vm = game(); vm.start()
        vm.pick(true); looper.idleFor(3, TimeUnit.SECONDS)
        assertTrue(vm.back())
        assertEquals(Phase.RESULT, vm.phase)
        assertEquals(1, vm.answers.size)
        assertTrue(vm.back())
        assertEquals(Phase.SETUP, vm.phase)
        assertFalse("artık sayfadan çıkılır", vm.back())
        // Hiç yanıt yokken bitirmek de başa döner
        vm.start(); assertTrue(vm.back()); assertEquals(Phase.SETUP, vm.phase)
    }

    @Test fun fotografOrani() {
        // Küçük fotoğraf olduğu gibi, büyük olan ikinin katlarıyla küçülür
        assertEquals(listOf(1, 1, 2, 4), listOf(400, 1_439, 1_440, 4_000).map { com.alideniz.adtmusic.util.photoSample(it, 720) })
    }

    @Test fun kaynaklarYeterliOlanlardir() {
        runBlocking {
            app.dao.createPlaylistWith("Uzun liste", (1..12).map { Song("oyun%07d".format(it), "Parça $it", "S", null, 200) }, null)
            app.dao.createPlaylistWith("Kısa liste", (1..3).map { Song("oyun%07d".format(it), "Parça $it", "S", null, 200) }, null)
        }
        val vm = game()
        var tries = 0
        while (vm.sources!!.none { it.key == "trend" } && tries++ < 100) { Thread.sleep(20); looper.idle() }
        val labels = vm.sources!!.map { it.label }
        assertTrue(labels.toString(), "Dinlediklerim" in labels && "Uzun liste" in labels && "Trendler" in labels)
        assertFalse("Kısa liste" in labels); assertFalse("Beğendiklerim" in labels)
    }
}
