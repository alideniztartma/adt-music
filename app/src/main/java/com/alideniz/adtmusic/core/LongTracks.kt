package com.alideniz.adtmusic.core

/**
 * Uzun kayıtlarda (konser, set, podcast) kalınan yer. Şarkı değişince kaybolmaz: aynı kayıt yeniden
 * açılınca oradan sürer. Saf mantık, testli. Biçim: "id|ms,id|ms", en son dinlenen başta.
 */
object LongTracks {
    /** Bundan kısa şarkılar hep baştan başlar. */
    const val MIN_SEC = 15 * 60L
    /** Başın ve sonun bu kadarı "yarıda kalmış" sayılmaz. */
    private const val EDGE_MS = 60_000L
    private const val MAX = 40

    fun isLong(durationSec: Long): Boolean = durationSec >= MIN_SEC

    fun position(store: String, id: String): Long? = read(store).firstOrNull { it.first == id }?.second

    /** [positionMs] konumunu işler: yarıdaysa saklar, sonuna gelindiyse unutur, başındaysa eskisine dokunmaz. */
    fun remember(store: String, id: String, positionMs: Long, durationSec: Long): String {
        if (!isLong(durationSec) || positionMs < EDGE_MS) return store
        val rest = read(store).filter { it.first != id }
        val next = if (positionMs > durationSec * 1000 - EDGE_MS) rest else listOf(id to positionMs) + rest
        return next.take(MAX).joinToString(",") { "${it.first}|${it.second}" }
    }

    private fun read(store: String): List<Pair<String, Long>> = store.split(',').mapNotNull { e ->
        val cut = e.lastIndexOf('|')
        if (cut <= 0) null else e.substring(cut + 1).toLongOrNull()?.let { e.substring(0, cut) to it }
    }
}
