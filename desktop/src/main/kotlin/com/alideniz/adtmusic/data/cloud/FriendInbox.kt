package com.alideniz.adtmusic.data.cloud

import com.alideniz.adtmusic.appContainer
import com.alideniz.adtmusic.platform.Context
import com.alideniz.adtmusic.platform.getSharedPreferences
import com.alideniz.adtmusic.platform.isWindows
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Arkadaş bildirimleri (sunucusuz): Firestore'daki davetlere, önerilere, anılara ve
 * arkadaşlık isteklerine bakar. Masaüstünde uygulama açıkken çalışır; yeni bildirimler
 * hem uygulamanın içinde (bildirim kutusu) hem de sistem bildirimi olarak görünür.
 */
object FriendInbox {

    private val lock = Mutex()
    private var loopStarted = false

    private val _items = MutableSharedFlow<Social.InboxItem>(extraBufferCapacity = 16)
    /** Arayüzün dinlediği yeni bildirimler (tıklanınca ilgili sayfa açılır). */
    val items: SharedFlow<Social.InboxItem> = _items.asSharedFlow()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("adt_social", Context.MODE_PRIVATE)

    suspend fun check(ctx: Context) = lock.withLock {
        val app = appContainer
        if (!app.account.available || !app.account.signedIn) return@withLock
        val p = prefs(ctx)
        val now = CloudClock.now()
        val last = p.getLong("inbox_at", 0L)
        if (last == 0L) { p.edit().putLong("inbox_at", now).apply(); return@withLock } // ilk kez: eskiler için bildirim yağmasın
        // 15 dk geriye bakılır (cihaz saatleri farklı olabilir); aynı bildirim iki kez gösterilmez
        val items = runCatching { app.social.inbox(last - 15 * 60_000) }.getOrNull() ?: return@withLock
        val shown = (p.getString("inbox_keys", "") ?: "").split('|').filter { it.isNotEmpty() }.toMutableList()
        val fresh = items.filter { it.key !in shown }
        fresh.take(8).forEach { notify(it) }
        if (fresh.size > 8) notify(Social.InboxItem("more-$now", "ADT Music", "+${fresh.size - 8} yeni bildirim daha", "friends"))
        shown += fresh.map { it.key }
        p.edit().putLong("inbox_at", now).putString("inbox_keys", shown.takeLast(300).joinToString("|")).apply()
    }

    /** Uygulama açıkken bakma döngüsü (bir kez başlar). Pencere küçültülmüşse daha seyrek bakar. */
    fun startLoop(ctx: Context) {
        if (loopStarted) return
        loopStarted = true
        val app = appContainer
        app.appScope.launch {
            delay(8_000)
            while (true) {
                runCatching { check(ctx) }
                delay(if (app.social.foreground) 120_000 else 300_000)
            }
        }
    }

    private fun notify(item: Social.InboxItem) {
        _items.tryEmit(item)
        systemNotify(item.title, item.text)
    }

    /** İşletim sisteminin bildirimi: Linux'ta notify-send, Windows'ta sistem tepsisi balonu. */
    fun systemNotify(title: String, text: String) {
        runCatching {
            if (isWindows) {
                TrayNotifier.show(title, text)
            } else {
                ProcessBuilder("notify-send", "-a", "ADT Music", "-i", "audio-x-generic", title, text)
                    .redirectErrorStream(true).start()
            }
        }
    }
}

/** Windows bildirimleri için tek bir tepsi simgesi. */
internal object TrayNotifier {
    private var icon: java.awt.TrayIcon? = null

    @Synchronized
    fun show(title: String, text: String) {
        if (!java.awt.SystemTray.isSupported()) return
        val tray = java.awt.SystemTray.getSystemTray()
        val ic = icon ?: run {
            val img = runCatching {
                TrayNotifier::class.java.getResourceAsStream("/icon.png")?.use { javax.imageio.ImageIO.read(it) }
            }.getOrNull() ?: java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            java.awt.TrayIcon(img, "ADT Music").apply { isImageAutoSize = true }.also { tray.add(it); icon = it }
        }
        ic.displayMessage(title, text, java.awt.TrayIcon.MessageType.NONE)
    }
}
