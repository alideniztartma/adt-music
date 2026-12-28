package com.alideniz.adtmusic.core

/** Sayfa sayfa gelen liste. [complete]: sonuna kadar okundu. */
class Gathered<T>(val items: List<T>, val complete: Boolean)

/**
 * İlk sayfadan başlayıp [limit] öğe olana ya da liste bitene kadar okur. Takılan sayfa bir kez daha denenir;
 * yine olmazsa eldekiler "eksik" olarak döner. Art arda iki boş sayfa: YouTube bazen sonsuza kadar "devamı var" der.
 */
inline fun <P : Any, T> gatherPages(first: List<T>, firstNext: P?, limit: Int, load: (P) -> Pair<List<T>, P?>): Gathered<T> {
    val all = first.toMutableList()
    var next = firstNext
    var empty = 0
    while (next != null && all.size < limit) {
        val page = next
        val (items, after) = runCatching { load(page) }.recoverCatching { load(page) }.getOrNull() ?: return Gathered(all, false)
        all += items
        empty = if (items.isEmpty()) empty + 1 else 0
        next = if (empty >= 2) null else after
    }
    return Gathered(all, next == null)
}
