package com.alideniz.deneme

import android.app.Activity
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.util.Log

/** WhatsApp/Discord gibi: görüşme kipine geçer, ses odağını alır, görüşme sesi çalar. */
class Gorusme : Activity() {
    private var odak: AudioFocusRequest? = null
    private var ses: AudioTrack? = null
    override fun onCreate(s: Bundle?) { super.onCreate(s); yap(intent) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); yap(i) }
    private fun yap(i: Intent) {
        val am = getSystemService(AudioManager::class.java)
        val konusma = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        if (i.getBooleanExtra("bitir", false)) {
            ses?.release(); ses = null; am.mode = AudioManager.MODE_NORMAL
            window.decorView.postDelayed({ odak?.let(am::abandonAudioFocusRequest); odak = null; Log.i("DENEME", "görüşme bitti"); finish() }, 800)
            return
        }
        fun odakAl() {
            odak = AudioFocusRequest.Builder(if (i.getBooleanExtra("tam", false)) AudioManager.AUDIOFOCUS_GAIN else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(konusma).setOnAudioFocusChangeListener { Log.i("DENEME", "görüşmenin odağı $it") }.build()
            Log.i("DENEME", "odak sonucu " + am.requestAudioFocus(odak!!))
        }
        fun kip() {
            am.mode = AudioManager.MODE_IN_COMMUNICATION; Log.i("DENEME", "kip " + am.mode)
            val b = ShortArray(16000)
            ses = AudioTrack.Builder().setAudioAttributes(konusma).setAudioFormat(AudioFormat.Builder().setSampleRate(16000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(32000).build().apply { write(b, 0, b.size); setLoopPoints(0, 16000, -1); play() }
        }
        if (i.getBooleanExtra("onceodak", false)) { odakAl(); window.decorView.postDelayed({ kip() }, 1200) } else { kip(); window.decorView.postDelayed({ odakAl() }, 200) }
    }
}
