package com.alideniz.adtmusic.core

/**
 * googlevideo akış adresinden biçim (itag), toplam boyut (clen) ve son kullanma (expire) bilgisi.
 * Aynı şarkının iki farklı kalitesi aynı önbellek kaydında karışmasın diye kullanılır.
 */
object StreamUrl {

    fun param(url: String, name: String): String? {
        val query = url.substringAfter('?', "")
        query.split('&').forEach { part ->
            if (part.substringBefore('=') == name) return part.substringAfter('=', "").takeIf { it.isNotEmpty() }
        }
        // Bazı adreslerde değerler yolun içinde gelir: /videoplayback/itag/251/clen/123/
        val path = url.substringBefore('?').split('/')
        val i = path.indexOf(name)
        return if (i >= 0) path.getOrNull(i + 1)?.takeIf { it.isNotEmpty() } else null
    }

    fun itag(url: String): Int = param(url, "itag")?.toIntOrNull() ?: 0

    fun length(url: String): Long = param(url, "clen")?.toLongOrNull() ?: 0L

    /** Aynı imzalı adres mi? (Kodlama farkı ve sona eklenen parametreler önemsenmez.) */
    fun sameAddress(a: String, b: String): Boolean {
        if (a == b) return true
        val session = param(a, "ei") ?: return false
        return session == param(b, "ei") && itag(a) == itag(b) && param(a, "id") == param(b, "id")
    }

    fun expiresAtMs(url: String): Long? = param(url, "expire")?.toLongOrNull()?.times(1000)
}

/** Bir şarkının önbellekteki verisinin hangi akıştan geldiği. 0 = bilinmiyor. */
data class StreamFormat(val itag: Int, val length: Long) {
    val known: Boolean get() = itag > 0 || length > 0

    /** İki akışın baytları birbirinin devamı olabilir mi? Bilinmeyen alanlar engel sayılmaz. */
    fun compatibleWith(other: StreamFormat): Boolean {
        if (itag > 0 && other.itag > 0 && itag != other.itag) return false
        if (length > 0 && other.length > 0 && length != other.length) return false
        return true
    }

    companion object {
        val UNKNOWN = StreamFormat(0, 0L)
        fun of(url: String) = StreamFormat(StreamUrl.itag(url), StreamUrl.length(url))
    }
}
