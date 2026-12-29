package com.alideniz.adtmusic.data.cloud

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.container
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * Arkadaş bildirimleri (sunucusuz): Firestore'daki davetlere, önerilere, anılara ve
 * arkadaşlık isteklerine bakar, yenileri telefona bildirim olarak düşer.
 * Anlık: arkadaş bir şey gönderince Push (ntfy.sh) sinyali gelir, hemen bakılır (kapalıyken [Fcm] uyandırır).
 * Yedek olarak uygulama açıkken 2 dk'da bir, kapalıyken WorkManager ile ~15 dk'da bir.
 */
object FriendInbox {

    const val CHANNEL = "adt_friends"
    private const val WORK = "adt_friend_inbox"
    private val lock = Mutex()
    private var loopStarted = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("adt_social", Context.MODE_PRIVATE)

    /** [only]: yalnızca bu arkadaştan gelenlere bak (bildirim onun için geldi; bütün arkadaşları okumak kota yer). */
    suspend fun check(ctx: Context, only: String? = null) = lock.withLock {
        val app = ctx.applicationContext.container
        if (!app.account.available || !app.account.signedIn) return@withLock
        // Bildirim izni yoksa hiçbir şeyi "gösterildi" sayma; izin verilince kaybolmasın
        val p = prefs(ctx)
        // Bildirim izni yoksa zamanı yine ilerlet: izin verilince günlerce biriken bildirim yağmasın
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) { if (only == null) p.edit().putLong("inbox_at", CloudClock.now()).apply(); return@withLock }
        val now = CloudClock.now()
        val last = p.getLong("inbox_at", 0L)
        if (last == 0L && only == null) { p.edit().putLong("inbox_at", now).apply(); return@withLock } // ilk kez: eskiler için bildirim yağmasın
        // 15 dk geriye bakılır (telefon saatleri farklı olabilir); aynı bildirim iki kez gösterilmez
        val since = (if (last == 0L) now else last) - 15 * 60_000
        val items = runCatching { if (only != null) app.social.inboxFrom(only, since) else app.social.inbox(since) }.getOrNull() ?: return@withLock
        val shown = (p.getString("inbox_keys", "") ?: "").split('|').filter { it.isNotEmpty() }.toMutableList()
        val fresh = items.filter { it.key !in shown }
        fresh.take(8).forEach { notify(ctx, it) }
        if (fresh.size > 8) notify(ctx, Social.InboxItem("more-$now", "ADT Music", "+${fresh.size - 8} yeni bildirim daha", "friends"))
        shown += fresh.map { it.key }
        // Tek arkadaşa bakıldıysa ötekilerin zamanı ilerlemez
        p.edit().apply { if (only == null) putLong("inbox_at", now) }.putString("inbox_keys", shown.takeLast(300).joinToString("|")).apply()
    }

    /** Uygulama açıkken ön planda bakma döngüsü (bir kez başlar). */
    fun startLoop(ctx: Context) {
        if (loopStarted) return
        loopStarted = true
        val app = ctx.applicationContext.container
        app.appScope.launch {
            while (true) {
                // Uygulama arka plandayken bu döngü durur; WorkManager ~15 dk'da bir bakar (pil)
                if (app.social.foreground) runCatching { check(ctx.applicationContext) }
                delay(120_000)
            }
        }
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<InboxWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun notify(ctx: Context, item: Social.InboxItem) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Arkadaşlar", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Birlikte dinleme davetleri, şarkı önerileri ve arkadaşlık istekleri"
                }
            )
        }
        val id = item.key.hashCode()
        val intent = Intent(ctx, MainActivity::class.java)
            .putExtra("shortcut", item.shortcut)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(item.title)
            .setContentText(item.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(0xFFFF5A1F.toInt())
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }
}

class InboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { FriendInbox.check(applicationContext) }
        // Sistem süreci kapattıysa (bellek, üretici kısıtı) anında bildirimi geri getir; izin yoksa sessizce geçer
        runCatching { InstantService.sync(applicationContext) }
        return Result.success()
    }
}
