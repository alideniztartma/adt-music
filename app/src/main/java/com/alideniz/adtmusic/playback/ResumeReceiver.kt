@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.content.Intent
import androidx.media3.session.MediaButtonReceiver
import com.alideniz.adtmusic.AdtApp

/**
 * Uygulama kapalıyken kulaklık tuşu ya da sistemin "devam et" kartı: son sırayı kaldığı yerden çalar.
 * Kayıtlı sıra yoksa servis hiç başlatılmaz (Android, ses çalmayan ön plan servisini çökertir).
 */
class ResumeReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(intent: Intent): Boolean =
        AdtApp.instance.container.settings.lastQueue.value.length > 2
}
