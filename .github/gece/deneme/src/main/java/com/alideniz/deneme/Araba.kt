package com.alideniz.deneme

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.os.Bundle
import android.util.Log

/** Android Auto'nun yaptığını yapar: servise bağlanır, listeyi ister, şarkı seçer ya da söz söyler. */
class Araba : Activity() {
    private lateinit var b: MediaBrowser
    private fun log(s: String) { Log.i("DENEME", s) }
    override fun onCreate(s: Bundle?) { super.onCreate(s); is_(intent) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); is_(i) }
    private fun is_(i: Intent) {
        val soz = i.getStringExtra("soz"); val liste = i.getStringExtra("liste"); val sira = i.getIntExtra("sira", 0)
        b = MediaBrowser(this, ComponentName("com.alideniz.adtmusic", "com.alideniz.adtmusic.playback.PlaybackService"), object : MediaBrowser.ConnectionCallback() {
            override fun onConnectionFailed() = log("bağlanamadı")
            override fun onConnected() {
                val c = MediaController(this@Araba, b.sessionToken)
                log("bağlandı kök=" + b.root)
                if (soz != null) { log("söz: $soz"); c.transportControls.playFromSearch(soz, null) }
                if (liste != null) b.subscribe(liste, object : MediaBrowser.SubscriptionCallback() {
                    private var bir = false
                    override fun onError(p: String) = log("liste hatası $p")
                    override fun onChildrenLoaded(p: String, l: MutableList<MediaBrowser.MediaItem>) {
                        if (bir) return; bir = true
                        log("liste $p: ${l.size} öğe: " + l.take(6).joinToString { it.description.title.toString() })
                        l.getOrNull(sira)?.takeIf { it.isPlayable }?.let { log("seçilen: " + it.description.title); c.transportControls.playFromMediaId(it.mediaId!!, null) }
                    }
                })
                window.decorView.postDelayed({
                    log("çalan: ${c.metadata?.description?.title} sıra=${c.queue?.size} durum=${c.playbackState?.state} hata=${c.playbackState?.errorMessage}")
                }, 6000)
            }
        }, null)
        b.connect()
    }
}
