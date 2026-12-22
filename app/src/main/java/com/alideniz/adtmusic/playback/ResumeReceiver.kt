@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.content.Context
import android.content.Intent
import androidx.media3.session.MediaButtonReceiver
import com.alideniz.adtmusic.container

/**
 * Uygulama kapalıyken kulaklık tuşu ya da sistemin "devam et" kartı: son sırayı kaldığı yerden çalar.
 * Kayıtlı sıra yoksa servis hiç başlatılmaz (Android, ses çalmayan ön plan servisini çökertir).
 */
class ResumeReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean =
        context.container.settings.lastQueue.value.length > 2
}
