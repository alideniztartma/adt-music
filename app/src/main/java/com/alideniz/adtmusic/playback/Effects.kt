@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.alideniz.adtmusic.core.Fades
import com.alideniz.adtmusic.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EqBand(val index: Int, val centerHz: Int, val minMb: Int, val maxMb: Int)

/**
 * Yerleşik ekolayzer, bas güçlendirici ve sanal surround.
 * Ayarlar cihazda saklanır; çalma oturumuna bağlanınca uygulanır.
 */
class AudioEffects(private val settings: Settings) {

    private var equalizer: Equalizer? = null
    private var bass: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null

    private val _bands = MutableStateFlow<List<EqBand>>(emptyList())
    val bands: StateFlow<List<EqBand>> = _bands.asStateFlow()

    private val _levels = MutableStateFlow<List<Int>>(emptyList())
    val levels: StateFlow<List<Int>> = _levels.asStateFlow()

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    /** Ekran görüntüleri için: gerçek ses oturumu olmadan bantları gösterir. */
    @androidx.annotation.VisibleForTesting
    fun showForTest(hz: List<Int>, levels: List<Int>) {
        _bands.value = hz.mapIndexed { i, h -> EqBand(i, h, -1500, 1500) }
        _levels.value = levels
        _available.value = true
    }

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId <= 0) return
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            val range = eq.bandLevelRange
            _bands.value = (0 until eq.numberOfBands.toInt()).map { i ->
                EqBand(i, eq.getCenterFreq(i.toShort()) / 1000, range[0].toInt(), range[1].toInt())
            }
            _available.value = true
        }
        runCatching { bass = BassBoost(0, audioSessionId) }
        runCatching { virtualizer = Virtualizer(0, audioSessionId) }
        runCatching { loudness = LoudnessEnhancer(audioSessionId) }
        val saved = settings.eqBands.value.split(",").mapNotNull { it.trim().toIntOrNull() }
        _levels.value = if (saved.size == _bands.value.size) saved else List(_bands.value.size) { 0 }
        apply()
        pendingPreset?.let { pendingPreset = null; applyPreset(it) }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bass?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null; bass = null; virtualizer = null; loudness = null
        _available.value = false // servis kapandı: ekolayzer ekranı "hazır" görünmesin
    }

    /** Ekolayzer henüz bağlanmadan seçilen ön ayar; bağlanınca uygulanır. */
    private var pendingPreset: String? = null

    private fun apply() {
        val enabled = settings.eqEnabled.value
        equalizer?.let { eq ->
            runCatching {
                eq.setEnabled(enabled)
                _levels.value.forEachIndexed { i, level ->
                    if (i < eq.numberOfBands) eq.setBandLevel(i.toShort(), level.toShort())
                }
            }
        }
        bass?.let { b ->
            runCatching {
                b.setEnabled(enabled && settings.bassBoost.value > 0)
                if (b.strengthSupported) b.setStrength(settings.bassBoost.value.toShort())
            }
        }
        loudness?.let { l ->
            runCatching {
                val boost = settings.volumeBoost.value
                l.setTargetGain(boost)
                l.setEnabled(boost > 0)
            }
        }
        virtualizer?.let { v ->
            runCatching {
                v.setEnabled(enabled && settings.virtualizer.value > 0)
                if (v.strengthSupported) v.setStrength(settings.virtualizer.value.toShort())
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        settings.eqEnabled.set(enabled)
        apply()
    }

    fun setBand(index: Int, levelMb: Int) {
        val list = _levels.value.toMutableList()
        if (index !in list.indices) return
        list[index] = levelMb
        _levels.value = list
        settings.eqBands.set(list.joinToString(","))
        settings.eqPreset.set("Özel")
        apply()
    }

    fun setBass(strength: Int) {
        settings.bassBoost.set(strength.coerceIn(0, 1000))
        apply()
    }

    /** Ses yükseltme (EQ kapalı olsa da çalışır), milibel 0..1000. */
    fun setVolumeBoost(mb: Int) {
        settings.volumeBoost.set(mb.coerceIn(0, 1000))
        apply()
    }

    fun setVirtualizer(strength: Int) {
        settings.virtualizer.set(strength.coerceIn(0, 1000))
        apply()
    }

    fun applyPreset(name: String) {
        val shape = PRESETS[name] ?: return
        val bands = _bands.value
        if (bands.isEmpty()) {
            settings.eqPreset.set(name)
            pendingPreset = name
            return
        }
        // Ön ayar 5 noktadan oluşur; cihazdaki bant sayısına göre ara değer bulunur.
        val levels = bands.mapIndexed { i, band ->
            val pos = if (bands.size == 1) 0f else i.toFloat() / (bands.size - 1) * (shape.size - 1)
            val lo = pos.toInt().coerceIn(0, shape.size - 1)
            val hi = (lo + 1).coerceAtMost(shape.size - 1)
            val t = pos - lo
            val v = shape[lo] * (1 - t) + shape[hi] * t
            (v * band.maxMb).toInt().coerceIn(band.minMb, band.maxMb)
        }
        _levels.value = levels
        settings.eqBands.set(levels.joinToString(","))
        settings.eqPreset.set(name)
        apply()
    }

    companion object {
        /** -1..1 arası, düşükten yükseğe 5 nokta. */
        val PRESETS: Map<String, FloatArray> = linkedMapOf(
            "Düz" to floatArrayOf(0f, 0f, 0f, 0f, 0f),
            "Bas+" to floatArrayOf(0.7f, 0.45f, 0.05f, 0f, 0f),
            "Tiz+" to floatArrayOf(0f, 0f, 0.05f, 0.4f, 0.65f),
            "Vokal" to floatArrayOf(-0.2f, 0.1f, 0.5f, 0.35f, 0f),
            "Pop" to floatArrayOf(-0.1f, 0.25f, 0.45f, 0.2f, -0.1f),
            "Rock" to floatArrayOf(0.5f, 0.25f, -0.15f, 0.25f, 0.5f),
            "Elektronik" to floatArrayOf(0.55f, 0.3f, 0f, 0.3f, 0.5f),
            "Akustik" to floatArrayOf(0.3f, 0.15f, 0.1f, 0.25f, 0.2f),
            "Rap" to floatArrayOf(0.6f, 0.4f, 0f, 0.15f, 0.3f),
            "Gece" to floatArrayOf(0.2f, 0.1f, 0f, -0.25f, -0.45f),
        )
    }
}

/**
 * Uyku zamanlayıcısı: belirli bir süre sonra ya da çalan şarkı bitince durdurur.
 * Son kısımda ses yavaşça kısılır; kazanç [gain] ile verilir, sesi oynatıcı servisi uygular.
 */
class SleepTimer(private val scope: CoroutineScope) {

    /** Kalan süre (ms). null = kapalı, -1 = şarkı bitince. */
    private val _remaining = MutableStateFlow<Long?>(null)
    val remaining: StateFlow<Long?> = _remaining.asStateFlow()

    private val _gain = MutableStateFlow(1f)
    /** Sesin çarpılacağı değer (1 = kısılma yok). */
    val gain: StateFlow<Float> = _gain.asStateFlow()

    val endingWithSong: Boolean get() = _remaining.value == END_OF_SONG

    private var job: Job? = null
    private var player: ExoPlayer? = null
    private var endAt = 0L
    private var fadeMs = 0L

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Şarkı bitti ve oynatıcı tam sonunda durdu
            if (endingWithSong && !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) cancel()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // Sıranın son şarkısı bitti
            if (endingWithSong && playbackState == Player.STATE_ENDED) cancel()
        }
    }

    fun attach(p: ExoPlayer) {
        player?.removeListener(listener)
        player = p
        p.addListener(listener)
    }

    fun detach() {
        player?.removeListener(listener)
        cancel()
        player = null
    }

    fun start(minutes: Int) {
        cancel()
        val total = minutes * 60_000L
        // Saat değişse de (yaz saati, elle ayar) süre bozulmasın
        endAt = SystemClock.elapsedRealtime() + total
        fadeMs = Fades.sleepFadeMs(total)
        _remaining.value = total
        job = scope.launch {
            while (true) {
                val left = endAt - SystemClock.elapsedRealtime()
                if (left <= 0) break
                _remaining.value = left
                _gain.value = Fades.sleep(left, fadeMs)
                delay(if (left <= fadeMs + 1_000) 100L else 1_000L)
            }
            player?.pause()
            _remaining.value = null
            _gain.value = 1f
        }
    }

    /** Süreyi uzatır (kısılmaya başladıysa ses geri gelir). */
    fun extend(minutes: Int) {
        val left = _remaining.value ?: return
        if (left == END_OF_SONG) return
        endAt += minutes * 60_000L
        _remaining.value = endAt - SystemClock.elapsedRealtime()
        _gain.value = 1f
    }

    fun endOfSong() {
        cancel()
        _remaining.value = END_OF_SONG
        // Sonraki şarkıdan bir an bile duyulmadan, tam şarkının bittiği yerde durur
        player?.pauseAtEndOfMediaItems = true
        job = scope.launch {
            while (true) {
                val p = player ?: break
                val left = if (p.duration > 0) ((p.duration - p.currentPosition) / p.playbackParameters.speed).toLong() else Long.MAX_VALUE
                _gain.value = if (p.isPlaying) Fades.sleep(left, END_FADE_MS) else 1f
                delay(if (left <= END_FADE_MS + 1_000) 100L else 1_000L)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        player?.pauseAtEndOfMediaItems = false
        _remaining.value = null
        _gain.value = 1f
    }

    companion object {
        const val END_OF_SONG = -1L
        private const val END_FADE_MS = 8_000L
    }
}
