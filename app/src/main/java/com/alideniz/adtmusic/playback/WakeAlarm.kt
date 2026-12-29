@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.alideniz.adtmusic.playback

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.alideniz.adtmusic.MainActivity
import com.alideniz.adtmusic.R
import com.alideniz.adtmusic.WakeActivity
import com.alideniz.adtmusic.container
import com.alideniz.adtmusic.core.WakePlan
import com.alideniz.adtmusic.data.Settings
import com.alideniz.adtmusic.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Kurulu "Şarkıyla uyan" alarmı: saklar ve telefonun alarm saatine yazdırır. */
class WakeAlarm(private val context: Context, private val settings: Settings) {

    private val _plan = MutableStateFlow(read(settings.wakeAlarm.value))
    val plan: StateFlow<WakePlan?> = _plan.asStateFlow()

    private val manager get() = context.getSystemService(AlarmManager::class.java)

    /** Android 12'de kullanıcı "alarm" iznini kapatmış olabilir; o zaman birkaç dakika gecikebilir. */
    val exact: Boolean get() = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()

    /** Ertelenmiş, henüz çalmamış alarm var mı? */
    val snoozed: Boolean get() = settings.snoozeAt.value > System.currentTimeMillis()

    fun set(p: WakePlan) {
        cancelSnooze()
        save(p)
        schedule()
    }

    fun turnOff() {
        cancelSnooze()
        _plan.value?.let { save(it.copy(on = false)) }
        schedule()
    }

    private fun save(p: WakePlan) {
        _plan.value = p
        settings.wakeAlarm.set(write(p))
    }

    /** Alarmı telefona (yeniden) yazar. Telefon açılınca, saat ya da saat dilimi değişince de çağrılır. */
    fun schedule(now: ZonedDateTime = ZonedDateTime.now()) {
        val p = _plan.value
        if (p == null || !p.on) {
            manager.cancel(ring(ACTION_RING))
            settings.wakeAt.set(0L)
            return
        }
        arm(p.next(now).toInstant(), ACTION_RING)
    }

    /**
     * Telefon kapalıyken zamanı geçen tek seferlik alarm ertesi güne sarkmasın: kapatılır.
     * Zamanı geçmediyse olduğu gibi yeniden kurulur.
     */
    fun afterBoot() {
        // Telefon yeniden başlayınca kurulu alarmlar silinir: ertelenen de geri kurulur
        if (snoozed) armSnooze(settings.snoozeAt.value) else settings.snoozeAt.set(0L)
        val p = _plan.value ?: return
        if (p.on && p.days.isEmpty() && settings.wakeAt.value in 1..System.currentTimeMillis()) save(p.copy(on = false))
        schedule()
    }

    /** Alarm çaldı: tek seferlikse kapanır, günlüyse sıradaki güne kurulur. */
    fun fired() {
        val p = _plan.value ?: return
        if (p.days.isEmpty()) save(p.copy(on = false))
        schedule()
    }

    fun snooze() = armSnooze(System.currentTimeMillis() + SNOOZE_MIN * 60_000L)

    private fun armSnooze(at: Long) {
        settings.snoozeAt.set(at)
        arm(Instant.ofEpochMilli(at), ACTION_SNOOZED)
        showSnoozed(at)
    }

    /** Ertelemeden vazgeçilir ya da ertelenen alarm çaldı: bildirimi de kalkar. */
    fun cancelSnooze() {
        manager.cancel(ring(ACTION_SNOOZED))
        settings.snoozeAt.set(0L)
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(SNOOZE_ID) }
    }

    /** Erkenden kalkan, ertelediği alarmı buradan susturabilsin. */
    private fun showSnoozed(at: Long) = runCatching {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(SNOOZE_CHANNEL, "Ertelenen alarm", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Ertelediğin alarmın ne zaman çalacağını gösterir."
        })
        val clock = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { "%02d:%02d".format(java.util.Locale.ROOT, it.hour, it.minute) }
        nm.notify(
            SNOOZE_ID,
            NotificationCompat.Builder(context, SNOOZE_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Alarm ertelendi")
                .setContentText("Saat $clock olunca yine çalacak")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .addAction(0, "Vazgeç", ring(ACTION_SNOOZE_OFF))
                .build(),
        )
    }

    private fun arm(at: Instant, action: String) {
        if (action == ACTION_RING) settings.wakeAt.set(at.toEpochMilli())
        val show = PendingIntent.getActivity(
            context, 71,
            Intent(context, MainActivity::class.java).putExtra("shortcut", "wake").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pi = ring(action)
        if (exact) runCatching { manager.setAlarmClock(AlarmManager.AlarmClockInfo(at.toEpochMilli(), show), pi) }
            .onFailure { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi) }
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
    }

    private fun ring(action: String) = PendingIntent.getBroadcast(
        context, 70, Intent(context, WakeReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION_RING = "com.alideniz.adtmusic.WAKE_RING"
        const val ACTION_SNOOZED = "com.alideniz.adtmusic.WAKE_SNOOZED"
        const val ACTION_SNOOZE_OFF = "com.alideniz.adtmusic.WAKE_SNOOZE_OFF"
        const val SNOOZE_MIN = 10
        private const val SNOOZE_ID = 4108
        private const val SNOOZE_CHANNEL = "adt_wake_snooze"

        internal fun write(p: WakePlan): String = JSONObject()
            .put("on", p.on).put("h", p.hour).put("m", p.minute).put("days", JSONArray(p.days.sorted()))
            .put("id", p.songId).put("title", p.title).put("artist", p.artist).put("cover", p.cover ?: "")
            .put("sec", p.durationSec).put("gentle", p.gentle).toString()

        internal fun read(s: String): WakePlan? = runCatching {
            val o = JSONObject(s)
            WakePlan(
                on = o.getBoolean("on"), hour = o.getInt("h").coerceIn(0, 23), minute = o.getInt("m").coerceIn(0, 59),
                days = o.getJSONArray("days").let { a -> (0 until a.length()).map { a.getInt(it) }.filter { it in 1..7 }.toSet() },
                songId = o.getString("id"), title = o.getString("title"), artist = o.getString("artist"),
                cover = o.optString("cover").ifBlank { null }, durationSec = o.optLong("sec"), gentle = o.optBoolean("gentle", true),
            )
        }.getOrNull()
    }
}

fun WakePlan.song() = Song(id = songId, title = title, artist = artist, thumbnail = cover, durationSec = durationSec)

class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarm = context.container.wake
        when (intent.action) {
            WakeAlarm.ACTION_RING -> { alarm.fired(); WakeService.start(context) }
            WakeAlarm.ACTION_SNOOZED -> { alarm.cancelSnooze(); WakeService.start(context) }
            WakeAlarm.ACTION_SNOOZE_OFF -> alarm.cancelSnooze()
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> alarm.schedule()
        }
    }
}

/**
 * Alarmı çalan ön plan servisi. Şarkı alarm sesinden çalar: medya sesi kapalı ya da telefon sessizde olsa da
 * duyulur. Şarkı 12 saniyede başlayamazsa (internet yok, YouTube yanıt vermedi) telefonun alarm sesi devreye girer.
 */
class WakeService : Service() {

    data class Ringing(val plan: WakePlan, val fallback: Boolean = false, val test: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: ExoPlayer? = null
    private var bell: MediaPlayer? = null
    /** Telefonda çalınabilir hiçbir alarm sesi yoksa son çare. */
    private var tone: ToneGenerator? = null
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val plan = container.wake.plan.value
        // Düğmeler: servis zaten ön planda, bildirimi yeniden çıkarma
        when (intent?.action) {
            STOP -> { finish(); return START_NOT_STICKY }
            SNOOZE -> { if (_ringing.value?.test == false) container.wake.snooze(); finish(); return START_NOT_STICKY }
            CONTINUE -> { if (plan != null) carryOn(plan) else finish(); return START_NOT_STICKY }
        }
        val test = intent?.getBooleanExtra(TEST, false) == true
        // Android, ön plan servisinin bildirimini hemen ister; plan yoksa bile önce bildirim, sonra kapanış
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        val ok = runCatching { ServiceCompat.startForeground(this, ID, notification(plan), type) }.isSuccess
        if (plan == null || !ok) { finish(); return START_NOT_STICKY }
        ring(plan, test)
        return START_NOT_STICKY
    }

    private fun ring(plan: WakePlan, test: Boolean) {
        if (_ringing.value != null) return
        _ringing.value = Ringing(plan, test = test)
        lock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adt:wake").apply { setReferenceCounted(false); acquire(LIMIT_MS + 60_000) }
        if (container.player.state.value.active) container.player.pause()
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(container.media.playerDataSourceFactory()))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_ALARM).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player = p
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = fallback()
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Şarkı geç de olsa geldiyse telefonun alarm sesi susar
                if (isPlaying && (bell != null || tone != null)) { quietBell(); _ringing.value = _ringing.value?.copy(fallback = false) }
            }
        })
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.volume = if (plan.gentle) 0.08f else 1f
        p.setMediaItem(plan.song().toMediaItem())
        p.prepare()
        p.play()
        vibrate()
        scope.launch {
            delay(12_000)
            if (player?.isPlaying != true) fallback()
        }
        if (plan.gentle) scope.launch {
            // Kısıktan başlar, 40 saniyede tam sese çıkar; kulağa düzgün gelsin diye karesiyle artar
            var t = 0f
            while (t < 1f) { t += 0.005f; p.volume = (0.08f + 0.92f * t * t).coerceAtMost(1f); delay(200) }
        }
        scope.launch { delay(LIMIT_MS); finish() }
    }

    private fun fallback() {
        if (bell != null || tone != null || _ringing.value == null) return
        _ringing.value = _ringing.value?.copy(fallback = true)
        // Seçili alarm sesi kullanıcının kendi dosyası olabilir ve ona izin çıkmayabilir: sırayla hepsi denenir
        bell = bellSounds().firstNotNullOfOrNull(::open)
        if (bell == null) tone = runCatching {
            ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME).apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) }
        }.getOrNull()
    }

    private fun bellSounds(): List<Uri> = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
        .flatMap { listOf(runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, it) }.getOrNull(), RingtoneManager.getDefaultUri(it)) }
        .plus(runCatching { RingtoneManager.getValidRingtoneUri(this) }.getOrNull())
        .filterNotNull().distinct()

    private fun open(uri: Uri): MediaPlayer? {
        val m = MediaPlayer()
        return runCatching {
            m.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
            m.setDataSource(this, uri)
            m.isLooping = true
            m.prepare()
            m.start()
            m
        }.onFailure { m.release() }.getOrNull()
    }

    private fun quietBell() {
        bell?.let { runCatching { it.stop() }; it.release() }
        bell = null
        tone?.let { runCatching { it.stopTone() }; it.release() }
        tone = null
    }

    private val vibrator get() = getSystemService(Vibrator::class.java)

    private fun vibrate() {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        scope.launch {
            // İlk yarım dakika yalnız müzik; uyanılmadıysa titreşim de katılır
            delay(30_000)
            val how = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build()
            @Suppress("DEPRECATION") // yeni çağrı Android 13 ister; bu her sürümde alarm titreşimi sayılır
            runCatching { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 900), 0), how) }
        }
    }

    /** "Dinlemeye devam et": alarm susar, şarkı uygulamada kaldığı yerden sürer. */
    private fun carryOn(plan: WakePlan) {
        val at = player?.takeIf { it.isPlaying }?.currentPosition ?: 0L
        finish()
        container.player.playAt(plan.song(), at)
    }

    private fun finish() {
        quietBell()
        player?.release()
        player = null
        runCatching { vibrator?.cancel() }
        scope.coroutineContext[kotlinx.coroutines.Job]?.let { j -> j.children.forEach { it.cancel() } }
        runCatching { lock?.release() }
        lock = null
        _ringing.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (_ringing.value != null) finish()
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(plan: WakePlan?): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Şarkıyla uyan", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Kurduğun alarm çalarken görünür."
                // Sesi servis kendisi çalar
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            })
        }
        val open = PendingIntent.getActivity(
            this, 72, Intent(this, WakeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun button(action: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, WakeService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (plan == null) "Alarm" else "Günaydın")
            .setContentText(plan?.let { "${it.title} · ${it.artist}" })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setShowWhen(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "${WakeAlarm.SNOOZE_MIN} dk ertele", button(SNOOZE, 73))
            .addAction(0, "Kapat", button(STOP, 74))
            .build()
    }

    companion object {
        private const val ID = 4107
        private const val CHANNEL = "adt_wake"
        private const val TEST = "test"
        private const val STOP = "stop"
        private const val SNOOZE = "snooze"
        private const val CONTINUE = "continue"
        /** Kimse kapatmazsa bu kadar sonra susar. */
        private const val LIMIT_MS = 10 * 60_000L

        private val _ringing = MutableStateFlow<Ringing?>(null)
        /** Şu an çalan alarm; çalmıyorsa null. */
        val ringing: StateFlow<Ringing?> = _ringing.asStateFlow()

        @androidx.annotation.VisibleForTesting fun showForTest(r: Ringing?) { _ringing.value = r }

        fun start(context: Context, test: Boolean = false) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, WakeService::class.java).putExtra(TEST, test)) }
        }

        fun stop(context: Context) = send(context, STOP)
        fun snooze(context: Context) = send(context, SNOOZE)
        fun carryOn(context: Context) = send(context, CONTINUE)

        private fun send(context: Context, action: String) {
            runCatching { context.startService(Intent(context, WakeService::class.java).setAction(action)) }
        }

        /** Telefonun alarm sesi tamamen kısıksa kullanıcı uyarılır. */
        fun alarmMuted(context: Context): Boolean =
            context.getSystemService(AudioManager::class.java).let { it.getStreamVolume(AudioManager.STREAM_ALARM) <= it.streamMin() }

        private fun AudioManager.streamMin() = if (Build.VERSION.SDK_INT >= 28) getStreamMinVolume(AudioManager.STREAM_ALARM).coerceAtMost(0) else 0
    }
}
