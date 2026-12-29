package com.alideniz.adtmusic.core

import java.text.Collator
import java.util.Locale

/** Beğenilenler ve İndirilenler'in görünme sırası. [id] ayarda saklanır, değiştirme. */
enum class SongSort(val id: String, val label: String) {
    NEWEST("new", "En son eklenen"),
    OLDEST("old", "İlk eklenen"),
    TITLE("title", "Ada göre"),
    ARTIST("artist", "Sanatçıya göre"),
    MOST("most", "En çok dinlenen"),
    FORGOTTEN("forgotten", "Çoktandır çalmayan"),
    ;

    companion object {
        fun of(id: String): SongSort = entries.firstOrNull { it.id == id } ?: NEWEST
    }
}

/**
 * [newestFirst] en son eklenenden başlar; eşit kalanlar bu düzende sürer.
 * [lastPlayed] null: hiç dinlenmemiş, "çoktandır çalmayan"da en üstte.
 */
fun <T> sortSongs(
    newestFirst: List<T>, by: SongSort,
    title: (T) -> String, artist: (T) -> String, plays: (T) -> Int, lastPlayed: (T) -> Long?,
): List<T> {
    // Türkçe sıra: ç, ğ, ı, ö, ş, ü yerli yerinde. Anahtarlar bir kez hesaplanır, büyük listede de çabuk.
    fun keyed(vararg text: (T) -> String): List<T> {
        val collator = Collator.getInstance(Locale("tr"))
        return newestFirst.map { x -> x to text.map { collator.getCollationKey(it(x).trim()) } }
            .sortedWith { a, b ->
                a.second.indices.firstNotNullOfOrNull { i -> a.second[i].compareTo(b.second[i]).takeIf { it != 0 } } ?: 0
            }.map { it.first }
    }
    return when (by) {
        SongSort.NEWEST -> newestFirst
        SongSort.OLDEST -> newestFirst.asReversed().toList()
        SongSort.TITLE -> keyed(title, artist)
        SongSort.ARTIST -> keyed(artist, title)
        SongSort.MOST -> newestFirst.sortedByDescending(plays)
        SongSort.FORGOTTEN -> newestFirst.sortedBy { lastPlayed(it) ?: 0L }
    }
}
