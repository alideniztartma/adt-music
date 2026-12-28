@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.animation.ValueAnimator
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource

/** Tahmin oyununun kısa parçaları. Bütün çağrılar ana iş parçacığındadır. */
interface GuessSound {
    /** Parça gerçekten duyulmaya başladı (süre buradan sayılır). */
    var onHeard: (String) -> Unit
    var onFailed: (String) -> Unit
    /** Sıradaki parçayı sessizce hazırlar. */
    fun prepare(id: String, startMs: Long)
    fun play(id: String, startMs: Long)
    fun pause()
    fun resume()
    fun stop()
}

/**
 * Müziğin kendi oynatıcısına dokunmadan, aynı önbellekten çalar: dinlenmiş ve indirilmiş şarkılar
 * internete çıkmaz, buradan inen parça da sonra dinlerken kullanılır. Geçmişe yazılmaz.
 */
class ExoGuessSound(private val context: Context, media: MediaStack) : GuessSound {

    private class Deck(val id: String, val player: ExoPlayer, var heard: Boolean = false)

    override var onHeard: (String) -> Unit = {}
    override var onFailed: (String) -> Unit = {}
    private val sources = ProgressiveMediaSource.Factory(media.playerDataSourceFactory())
    private var now: Deck? = null
    private var next: Deck? = null
    private var fade: ValueAnimator? = null

    private fun deck(id: String, startMs: Long): Deck {
        val p = ExoPlayer.Builder(context)
            .setLoadControl(
                // Yalnız çalınacak kadarı iner: 10 saniyelik parça ve biraz pay
                DefaultLoadControl.Builder().setBufferDurationsMs(12_000, 14_000, 500, 1_000).setPrioritizeTimeOverSizeThresholds(true).build()
            )
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        val d = Deck(id, p)
        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && !d.heard && d === now) { d.heard = true; onHeard(id) }
            }
            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.w("ADTMusic", "Tahmin parçası çalınamadı: $id", error)
                if (d === next) { next = null; d.player.release() }
                onFailed(id)
            }
        })
        p.setMediaSource(
            // Küçük aralıklarla "yeter mi?" diye bakılır: parça için bütün şarkı inmesin
            sources.setContinueLoadingCheckIntervalBytes(64 * 1024)
                .createMediaSource(MediaItem.Builder().setUri(MediaStack.uriFor(id)).setCustomCacheKey(id).build()),
            startMs,
        )
        p.prepare()
        return d
    }

    override fun prepare(id: String, startMs: Long) {
        if (next?.id == id) return
        next?.player?.release()
        next = null
        next = deck(id, startMs)
    }

    override fun play(id: String, startMs: Long) {
        val ready = next?.takeIf { it.id == id }
        if (ready == null) { next?.player?.release() }
        next = null
        val old = now
        now = ready ?: deck(id, startMs)
        old?.player?.release()
        fadeIn(now!!.player)
        now!!.player.play()
    }

    /** Şarkının ortasından başlarken çıt sesi olmasın. */
    private fun fadeIn(p: ExoPlayer) {
        fade?.cancel()
        p.volume = 0f
        fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350
            addUpdateListener { if (now?.player === p) p.volume = it.animatedValue as Float }
            start()
        }
    }

    override fun pause() { now?.player?.pause() }
    override fun resume() { now?.player?.play() }

    override fun stop() {
        fade?.cancel()
        now?.player?.release(); next?.player?.release()
        now = null; next = null
    }
}
