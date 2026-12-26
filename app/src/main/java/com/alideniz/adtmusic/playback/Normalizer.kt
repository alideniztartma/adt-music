@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.alideniz.adtmusic.core.Leveler
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Ses dengeleme: şarkılar arasındaki ses seviyesi farkını eşitler (hesap: [Leveler]).
 * Kapalıyken ses olduğu gibi geçer.
 */
class Normalizer : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    private var channels = 2
    private var sampleRate = 48_000
    private val leveler = Leveler()
    private var gain = 1f
    @Volatile private var trackChanged = false

    /** Yeni şarkı başladı: ortalama ses yeniden ölçülür. */
    fun newTrack() {
        trackChanged = true
    }

    /** Geçişte ikinci oynatıcı aynı seviyeden sürsün. */
    fun copyFrom(o: Normalizer) {
        synchronized(leveler) { leveler.copyFrom(o.leveler) }
        gain = o.gain
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioProcessor.AudioFormat.NOT_SET
        channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        if (!enabled) {
            out.put(input)
            out.flip()
            gain = 1f
            return
        }
        val samples = remaining / 2
        val frames = samples / channels
        val start = input.position()

        // 1) Bloğun ortalama gücü ve en yüksek tepesi
        var sum = 0.0
        var peak = 0f
        for (i in 0 until samples) {
            val v = input.getShort(start + i * 2) / 32768f
            sum += v * v
            val a = if (v < 0) -v else v
            if (a > peak) peak = a
        }
        // 2) Hedef kazanç
        val target = synchronized(leveler) {
            if (trackChanged) { trackChanged = false; leveler.newTrack() }
            leveler.update(sum / samples.coerceAtLeast(1), peak, frames.toDouble() / sampleRate)
        }
        // 3) Kazancı blok boyunca kaydırarak uygula + yumuşak sınırlayıcı
        val step = (target - gain) / frames.coerceAtLeast(1)
        var g = gain
        var at = start
        for (f in 0 until frames) {
            g += step
            for (ch in 0 until channels) {
                out.putShort((Leveler.softClip(input.getShort(at) / 32768f * g) * 32767f).toInt().toShort())
                at += 2
            }
        }
        gain = target
        input.position(input.limit())
        out.flip()
    }

    override fun onReset() {
        gain = 1f
        synchronized(leveler) { leveler.reset() }
    }
}
