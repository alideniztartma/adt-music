package com.alideniz.adtmusic.core

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Listeyi hesap gerektirmeden paylaşma: YouTube'un "watch_videos" bağlantısı şarkıları sırayla çalar,
 * ADT Music'te açılırsa aynı liste kütüphaneye eklenir.
 */
object SharedList {
    /** YouTube bağlantı başına bundan fazlasını açmıyor. */
    const val MAX = 50

    data class Parsed(val title: String, val ids: List<String>)

    private val ID = Regex("[A-Za-z0-9_-]{11}")

    fun link(title: String, ids: List<String>): String =
        "https://www.youtube.com/watch_videos?video_ids=" + ids.filter { ID.matches(it) }.take(MAX).joinToString(",") +
            "&title=" + URLEncoder.encode(title, "UTF-8")

    /** Başka bir bağlantıysa null. Metnin içinden de bulur (paylaşılan mesajın tamamı gelebilir). */
    fun parse(text: String): Parsed? {
        val url = Regex("https?://\\S*watch_videos\\?\\S+").find(text)?.value ?: return null
        val params = url.substringAfter('?').substringBefore('#').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun value(k: String) = params[k]?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }.orEmpty()
        val ids = value("video_ids").split(',').filter { ID.matches(it) }.distinct().take(MAX)
        if (ids.isEmpty()) return null
        return Parsed(value("title").trim().take(80), ids)
    }

    /** Mesaj olarak gönderilecek metin: ad, ilk şarkılar, bağlantı. */
    fun message(title: String, songs: List<Triple<String, String, String>>, preview: Int = 12): String = buildString {
        append(title).append(" · ").append(songs.size).append(" şarkı\n\n")
        songs.take(preview).forEachIndexed { i, (_, name, artist) -> append(i + 1).append(". ").append(name).append(" · ").append(artist).append('\n') }
        if (songs.size > preview) append("ve ").append(songs.size - preview).append(" şarkı daha\n")
        append('\n').append(link(title, songs.map { it.first }))
    }
}
