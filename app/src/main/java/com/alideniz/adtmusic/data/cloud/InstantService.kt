package com.alideniz.adtmusic.data.cloud

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container

/**
 * "Bildirimler her zaman anında" (isteğe bağlı, Ayarlar > Bildirimler).
 *
 * Müzik çalmıyorken ve uygulama kapalıyken de Push (ntfy.sh) bağlantısının açık kalması için
 * uygulama sürecini ayakta tutan küçük bir ön plan servisi. Kendisi hiçbir iş yapmaz; Push'un
 * dinleme döngüsü süreç yaşadıkça çalışır. Android bunun için bildirim çubuğunda sessiz,
 * küçük bir "açık" bildirimi göstermeyi şart koşar. Bedeli: pil kullanımı biraz artar
 * (bağlantı ~45 sn'de bir kısa bir "hâlâ buradayım" alır).
 *
 * Telefon yeniden başlayınca ya da uygulama güncellenince [BootReceiver] servisi geri açar.
 */
class InstantService : Service() {

    companion object {
        private const val CHANNEL = "adt_instant"
        private const val ID = 4417

        /** Ayar açıksa ve hesap varsa servisi başlatır (ön plandayken ya da açılışta çağrılmalı). */
        fun sync(ctx: Context) {
            val app = ctx.applicationContext.container
            val want = app.settings.instantAlways.value && app.account.available && app.account.signedIn
            val intent = Intent(ctx, InstantService::class.java)
            if (want) runCatching { ContextCompat.startForegroundService(ctx, intent) }
            else runCatching { ctx.stopService(intent) }
        }

        /** Pil kısıtlaması kalkmış mı (yoksa telefon uyurken bağlantı kesilebilir). */
        fun batteryFree(ctx: Context): Boolean =
            ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

        /** Sistemin "pil kısıtlamasını kaldır" sorusunu açar (kullanıcı onaylar). */
        @SuppressLint("BatteryLife")
        fun askBattery(ctx: Context) {
            val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(direct) }.onFailure {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext.container
        if (!app.settings.instantAlways.value || !app.account.signedIn) {
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        val ok = runCatching { ServiceCompat.startForeground(this, ID, notification(), type) }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        app.push.start()
        app.push.reconnect()
        return START_STICKY
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Anlık bildirim bağlantısı", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Arkadaş davetlerinin uygulama kapalıyken de anında gelmesi için açık duran bağlantı. Sessizdir."
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            this, ID, Intent(this, MainActivity::class.java).putExtra("shortcut", "settings:bildirimler")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Anlık bildirimler açık")
            .setContentText("Arkadaş davetleri uygulama kapalıyken de hemen gelir. Ayarlar > Bildirimler'den kapatabilirsin.")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}

/** Telefon açılınca ya da uygulama güncellenince, ayar açıksa anlık bildirim servisini geri başlatır. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                // Telefon kapanınca ya da uygulama güncellenince alarmlar silinir: geri kur
                runCatching { context.container.wake.afterBoot() }
                InstantService.sync(context)
            }
        }
    }
}
