@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.alideniz.adtmusic.core.Leveler
import com.alideniz.adtmusic.core.VocalCut
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Çalan sesin vokalini kısar (hesap: [VocalCut]). Kapalıyken ses olduğu gibi geçer; yalnızca stereo seste çalışır. */
class Karaoke : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    private var cut: VocalCut? = null
    @Volatile private var trackChanged = false

    fun newTrack() { trackChanged = true }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) return AudioProcessor.AudioFormat.NOT_SET
        cut = VocalCut(inputAudioFormat.sampleRate.coerceAtLeast(8_000))
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val cut = cut
        val on = enabled
        if (cut == null || (!on && cut.idle)) {
            out.put(input)
            out.flip()
            return
        }
        if (trackChanged) { trackChanged = false; cut.newTrack() }
        while (input.remaining() >= 4) {
            cut.process(input.getShort() / 32768f, input.getShort() / 32768f, on)
            out.putShort((Leveler.softClip(cut.left) * 32767f).toInt().toShort())
            out.putShort((Leveler.softClip(cut.right) * 32767f).toInt().toShort())
        }
        input.position(input.limit())
        out.flip()
    }

    override fun onReset() { cut = null }
}
