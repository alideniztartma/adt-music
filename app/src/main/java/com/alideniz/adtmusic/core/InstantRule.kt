package com.alideniz.adtmusic.core

/** Sürekli açık bağlantı (duran bildirimle) kime çalışmalı (bkz. InstantService). */
object InstantRule {
    /**
     * Yalnızca elle açanda ve Google bildirim servisi ([fcm]) o telefonda çalışmıyorken. Bildirim
     * gelemeyecek birinde (girişi, arkadaşı ya da bildirim izni yok) pil boşa harcanmaz.
     */
    fun wanted(setting: Boolean, fcm: Boolean, signedIn: Boolean, hasFriends: Boolean, canNotify: Boolean): Boolean =
        setting && !fcm && signedIn && hasFriends && canNotify
}

/**
 * Arkadaşa giden "bak" sinyallerinin sıklığı. İlki hemen gider; arkası tek sinyalde birleşip biraz sonra
 * gider, böylece art arda yazılan mesajların sonuncusu da haber verilir ama ntfy'nin günlük sınırı dolmaz.
 */
class PingGate {
    private var last: Long? = null
    private var queued = false

    /** 0: şimdi yolla. Pozitif: bu kadar bekleyip yolla ([fired]). null: zaten bekleyen bir sinyal var. */
    @Synchronized
    fun ask(now: Long, gapMs: Long): Long? {
        if (queued) return null
        val wait = last?.let { it + gapMs - now } ?: 0L
        if (wait <= 0) { last = now; return 0L }
        queued = true
        return wait
    }

    /** Bekleyen sinyal yola çıkıyor. */
    @Synchronized
    fun fired(now: Long) { queued = false; last = now }
}

/** Son bir saatte kaç sinyal gitti: yoğun bir sohbette aralık açılır (ntfy: bağlantı başına günde 250). */
class PingBudget(private val busyAt: Int = 30) {
    private val sent = ArrayDeque<Long>()

    @Synchronized
    fun sent(now: Long) { trim(now); sent.addLast(now) }

    @Synchronized
    fun gapMs(now: Long): Long { trim(now); return if (sent.size >= busyAt) 60_000L else 4_000L }

    private fun trim(now: Long) { while (sent.isNotEmpty() && now - sent.first() > 3_600_000L) sent.removeFirst() }
}
