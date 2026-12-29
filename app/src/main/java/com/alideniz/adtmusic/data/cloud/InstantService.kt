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
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.alideniz.adtmusic.AppContainer
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.InstantRule

/**
 * "Kapalıyken de anında" (Ayarlar > Bildirimler, isteğe bağlı): Google bildirim servisi ([Fcm]) kullanılamayan
 * telefonlar için. Fcm çalışmaya başlayınca bu servis ve duran bildirimi kendiliğinden kalkar.
 *
 * Müzik çalmıyorken ve uygulama kapalıyken de Push (ntfy.sh) bağlantısının açık kalması için
 * uygulama sürecini ayakta tutan küçük bir ön plan servisi. Kendisi hiçbir iş yapmaz; Push'un
 * dinleme döngüsü süreç yaşadıkça çalışır. Android bunun için bildirim çubuğunda sessiz,
 * küçük bir "açık" bildirimi göstermeyi şart koşar. Bedeli: pil kullanımı biraz artar
 * (bağlantı ~45 sn'de bir kısa bir "hâlâ buradayım" alır). Kime çalışacağını [InstantRule] söyler:
 * girişi, arkadaşı ya da bildirim izni olmayan birinde hiç açılmaz.
 *
 * Telefon yeniden başlayınca ya da uygulama güncellenince [BootReceiver] servisi geri açar.
 */
class InstantService : Service() {

    companion object {
        private const val CHANNEL = "adt_instant"
        private const val ID = 4417

        /** Servis ayakta mı. */
        @Volatile private var up = false
        /** Başlatma istendi, servis henüz gelmedi. */
        @Volatile private var asked = false

        private fun wanted(app: AppContainer): Boolean = InstantRule.wanted(
            setting = app.settings.instantAlways.value && app.settings.instantService.value,
            fcm = app.fcm.active.value,
            signedIn = app.account.available && app.account.signedIn,
            hasFriends = app.push.hasFriends(),
            canNotify = canNotify(app.context),
        )

        /** Bildirimler (ve "Arkadaşlar" kanalı) telefonda açık mı. */
        fun canNotify(ctx: Context): Boolean {
            if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
            val ch = ctx.getSystemService(NotificationManager::class.java)?.getNotificationChannel(FriendInbox.CHANNEL)
            return ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE
        }

        /**
         * Servisi duruma göre başlatır ya da durdurur; durum aynıysa hiçbir şey yapmaz (kaydırılıp atılan
         * bildirim her açılışta geri gelmesin). Android 12+ arka planda başlatmaya çoğu zaman izin vermez:
         * o zaman sessizce geçer, uygulama açılınca başlar.
         */
        fun sync(ctx: Context) {
            val app = ctx.applicationContext.container
            val intent = Intent(app.context, InstantService::class.java)
            if (wanted(app)) {
                if (up || asked) return
                asked = true
                if (runCatching { ContextCompat.startForegroundService(app.context, intent) }.isFailure) asked = false
            } else if (up) {
                // Yeni istenmiş ama daha gelmemiş servis burada durdurulmaz (Android bunu çökme sayar);
                // gelince durumu kendisi görüp kapanır
                runCatching { app.context.stopService(intent) }
            }
        }

        /** Duran bildirimin telefon ayarını açar: kullanıcı isterse yalnızca onu gizleyebilir. */
        fun openNoticeSettings(ctx: Context) {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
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
        // Önce ön plana geç, sonra karar ver: startForegroundService'ten sonra bunu yapmadan duran servis çökme sayılır
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        val ok = runCatching { ServiceCompat.startForeground(this, ID, notification(), type) }.isSuccess
        asked = false
        if (!ok || !wanted(app)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        up = true
        app.push.start()
        return START_STICKY
    }

    override fun onDestroy() {
        up = false
        asked = false
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Anlık bildirim bağlantısı", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Arkadaşlarından gelenlerin uygulama kapalıyken de hemen düşmesi için açık duran bağlantı. Bunu kapatırsan yalnızca bu bildirim gizlenir."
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
            .setContentText("Kapatmak için dokun")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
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
