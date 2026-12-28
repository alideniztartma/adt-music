@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.alideniz.adtmusic.core.CrossfadeMachine

/**
 * Şarkılar arası geçişin oynatıcı tarafı: [CrossfadeMachine] kararlarını iki ExoPlayer'a uygular
 * ve sesi (geçiş × uyku zamanlayıcısı) ayarlar. İkinci oynatıcı ancak ilk geçişte oluşturulur.
 */
class Crossfade(
    private val main: ExoPlayer,
    private val seconds: () -> Int,
    /** Sırada, beklemeden çalınabilecek bir şarkı var mı? */
    private val canAdvance: () -> Boolean,
    /** Biten şarkının sonunu çalacak ikinci oynatıcı. */
    private val createTail: () -> ExoPlayer,
    /** Kuyruk değişmeden hemen önce (ör. ses dengeleme durumunu kopyalamak için). */
    private val onTailLoad: () -> Unit = {},
) : CrossfadeMachine.Host {

    private val machine = CrossfadeMachine(this)
    private var tail: ExoPlayer? = null
    private var tailLoaded = false
    private var mainLevel = 1f
    private var tailLevel = 0f
    private var sleepGain = 1f

    override val allowed: Boolean get() = canAdvance()
    override val fadeMs: Long get() = seconds() * 1000L
    override val speed: Float get() = main.playbackParameters.speed
    override val mainPosition: Long get() = main.currentPosition
    override val mainDuration: Long get() = main.duration
    override val mainPlaying: Boolean get() = main.isPlaying
    override val tailReady: Boolean get() = tailLoaded && tail?.playbackState == Player.STATE_READY
    override val tailPosition: Long get() = tail?.currentPosition ?: 0L
    override val tailPlaying: Boolean get() = tailLoaded && tail?.isPlaying == true

    override fun loadTail(positionMs: Long) {
        val item = main.currentMediaItem ?: return
        val t = tail ?: runCatching { createTail() }.getOrNull()?.also { tail = it } ?: return
        onTailLoad()
        t.playWhenReady = false
        t.volume = 0f
        t.playbackParameters = main.playbackParameters
        t.skipSilenceEnabled = main.skipSilenceEnabled
        t.setMediaItem(item, positionMs.coerceAtLeast(0))
        t.prepare()
        tailLoaded = true
    }

    override fun playTail() { tail?.playWhenReady = true }

    override fun seekTail(positionMs: Long) { tail?.seekTo(positionMs) }

    override fun stopTail() {
        if (!tailLoaded) return
        tailLoaded = false
        tail?.apply { playWhenReady = false; stop(); clearMediaItems() }
    }

    override fun advance() { main.seekToNextMediaItem() }

    override fun volumes(main: Float, tail: Float) {
        mainLevel = main
        tailLevel = tail
        apply()
    }

    private fun apply() {
        val m = mainLevel * sleepGain
        if (main.volume != m) main.volume = m
        tail?.let { val v = tailLevel * sleepGain; if (it.volume != v) it.volume = v }
    }

    fun setSleepGain(gain: Float) {
        sleepGain = gain
        apply()
    }

    fun tick() {
        // Asıl oynatıcı ses odağı nedeniyle susuyorsa ikinci oynatıcı tek başına ses çıkarmasın.
        if (main.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            if (machine.phase != CrossfadeMachine.Phase.IDLE) machine.reset()
            machine.pauseClock()
            return
        }
        machine.tick(SystemClock.elapsedRealtime())
    }

    /** Geçiş henüz başlamadı. */
    val waiting: Boolean get() = machine.phase == CrossfadeMachine.Phase.IDLE

    fun onSeek() = machine.onSeek()

    fun onTransition(auto: Boolean) = machine.onTransition(auto)

    /** Kullanıcı duraklattı / sürdürdü: iki oynatıcı birlikte durup birlikte sürer. */
    fun onPlayWhenReady(play: Boolean) {
        if (!play) machine.pauseClock()
        if (!tailLoaded) return
        when (machine.phase) {
            CrossfadeMachine.Phase.LOADED, CrossfadeMachine.Phase.IDLE -> Unit
            else -> tail?.playWhenReady = play
        }
    }

    fun reset() = machine.reset()

    fun release() {
        tailLoaded = false
        tail?.release()
        tail = null
    }
}
