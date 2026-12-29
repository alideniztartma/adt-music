package com.alideniz.adtmusic.core

/**
 * Takip edilen sanatçının son yüklemelerinden hangilerinin yeni olduğu.
 * Yalnız en son görülen değil, son birkaç kimlik saklanır: o video silinir ya da gizlenirse eskiler yeniymiş gibi bildirilmez.
 */
object FreshUploads {
    /** [latest]: en yeniden eskiye kimlikler. [seen]: [remember] ile saklanan metin; boşsa ilk kez bakılıyordur. */
    fun pick(latest: List<String>, seen: String, limit: Int = 2): List<String> {
        val known = seen.split(',').filter { it.isNotBlank() }
        if (known.isEmpty()) return emptyList() // ilk bakış: yalnız başlangıç noktası
        val fresh = latest.takeWhile { it !in known }
        // Eski sürümden kalan tek kimlik bulunamadıysa ne kadarının yeni olduğu bilinemez: yalnız en yenisi
        return fresh.take(if (fresh.size == latest.size && known.size == 1) 1 else limit)
    }

    fun remember(latest: List<String>): String = latest.joinToString(",")
}
