@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.alideniz.adtmusic.core.CallRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Telefon ya da WhatsApp/Discord gibi bir görüşme açıkken de müzik çalsın.
 *
 * Görüşme boyunca ses odağı istenmez: odak görüşmededir, Android müziğe vermez ve oynatıcı hiç başlayamaz.
 * Zil çalarken müzik eskisi gibi susar, telefon açılınca sürer. Görüşme bitince her şey eski hâline döner.
 */
class CallAudio(
    context: Context,
    private val player: ExoPlayer,
    private val scope: CoroutineScope,
    private val music: AudioAttributes,
) : Player.Listener {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val executor = ContextCompat.getMainExecutor(context)
    private var talking = false
    private var lostAt = 0L
    private var job: Job? = null
    private var modeListener: Any? = null

    /**
     * Android, telefon görüşmesi başlarken "müzik" ve "oyun" diye işaretli sesleri kısar. Türü belirtilmemiş ses
     * aynı yerden, aynı ses düzeyiyle çalar ama kısılmaz.
     */
    private val duringCall = AudioAttributes.Builder().setUsage(C.USAGE_UNKNOWN).setContentType(music.contentType).build()

    fun start() {
        player.addListener(this)
        if (Build.VERSION.SDK_INT >= 31) listen() else scope.launch { while (true) { update(audio.mode); delay(1_000) } }
        update(audio.mode)
    }

    fun release() {
        player.removeListener(this)
        job?.cancel()
        if (Build.VERSION.SDK_INT >= 31) unlisten()
    }

    @RequiresApi(31)
    private fun listen() {
        val l = AudioManager.OnModeChangedListener(::update)
        modeListener = l
        audio.addOnModeChangedListener(executor, l)
    }

    @RequiresApi(31)
    private fun unlisten() {
        (modeListener as? AudioManager.OnModeChangedListener)?.let(audio::removeOnModeChangedListener)
        modeListener = null
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        val lost = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
        lostAt = if (lost) SystemClock.elapsedRealtime() else 0
        if (lost) update(audio.mode)
    }

    private fun update(mode: Int) {
        val now = CallRule.talking(mode)
        if (now == talking) return
        talking = now
        job?.cancel()
        if (now) {
            val resume = CallRule.cutByCall(lostAt, SystemClock.elapsedRealtime())
            player.setAudioAttributes(duringCall, false)
            if (resume) player.play()
        } else job = scope.launch { backToNormal() }
    }

    /** Görüşme biter bitmez odak hâlâ onda olabilir: verilmezse müzik durmasın, biraz sonra yeniden istensin. */
    private suspend fun backToNormal() {
        repeat(5) {
            delay(1_500)
            val playing = player.playWhenReady
            player.setAudioAttributes(duringCall, true)
            if (!playing || player.playWhenReady) {
                player.setAudioAttributes(music, true)
                return
            }
            player.setAudioAttributes(duringCall, false)
            player.play()
        }
        player.setAudioAttributes(music, true)
    }
}
