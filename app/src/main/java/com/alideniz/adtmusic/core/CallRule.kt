package com.alideniz.adtmusic.core

/** Telefon görüşmesi sırasında müziğin ne yapacağı. Android'den bağımsız; sayılar AudioManager.MODE_* değerleri. */
object CallRule {
    private const val IN_CALL = 2
    private const val IN_COMMUNICATION = 3
    private const val CALL_REDIRECT = 5
    private const val COMMUNICATION_REDIRECT = 6

    /** Görüşme sürüyor mu? Telefon yalnızca çalıyorken (MODE_RINGTONE) hayır: zil sesi duyulsun. */
    fun talking(mode: Int): Boolean =
        mode == IN_CALL || mode == IN_COMMUNICATION || mode == CALL_REDIRECT || mode == COMMUNICATION_REDIRECT

    /** Bazı uygulamalar görüşmeyi bildirmeden hemen önce sesi tümden alır. */
    const val LOSS_WINDOW_MS = 10_000L

    /** Müziği az önce kesen, şimdi başlayan görüşme miydi? [lostAt] 0 ise müziği görüşme kesmedi (ör. elle durduruldu). */
    fun cutByCall(lostAt: Long, now: Long): Boolean = lostAt > 0 && now - lostAt in 0..LOSS_WINDOW_MS
}
