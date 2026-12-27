package com.alideniz.adtmusic.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Bir çalma listesine yakışacak şarkılar: listenin farklı yerlerinden birkaç şarkının radyosu harmanlanır. */
class ListIdeas(private val radio: suspend (String) -> List<Song>, private val allowed: (List<Song>) -> List<Song>) {

    suspend fun load(songs: List<Song>, round: Int): List<Song> = coroutineScope {
        val radios = seeds(songs, round).map { s ->
            async { runCatching { radio(s.id) }.getOrDefault(emptyList()) }
        }.awaitAll()
        allowed(blend(radios, songs))
    }

    companion object {
        /** Listeye yayılmış [n] tohum; her turda başkaları seçilir ("yenile" aynı önerileri getirmesin). */
        fun seeds(songs: List<Song>, round: Int, n: Int = 3): List<Song> {
            if (songs.size <= n) return songs
            val step = songs.size / n
            return (0 until n).map { songs[(it * step + round) % songs.size] }.distinct()
        }

        /**
         * Birden çok radyoda çıkan şarkı listeye daha çok benzer: öne geçer. Kalanlar radyolardan sırayla alınır.
         * Listedekiler (başka kaydı da olsa) ve bir sanatçının ikiden çok şarkısı girmez.
         */
        fun blend(radios: List<List<Song>>, have: List<Song>, limit: Int = 30): List<Song> {
            val ids = have.mapTo(HashSet()) { it.id }
            val names = have.mapTo(HashSet()) { key(it) }
            val hits = HashMap<String, Int>()
            radios.forEach { r -> r.distinctBy { it.id }.forEach { hits.merge(it.id, 1, Int::plus) } }
            val turns = (0 until (radios.maxOfOrNull { it.size } ?: 0)).flatMap { i -> radios.mapNotNull { it.getOrNull(i) } }
            val perArtist = HashMap<String, Int>()
            return turns.asSequence()
                .distinctBy { it.id }
                .sortedByDescending { hits[it.id] ?: 0 } // kararlı sıralama: eşitlikte radyo sırası korunur
                .filter { it.id !in ids && names.add(key(it)) }
                .filter { perArtist.merge(it.artist.lowercase(), 1, Int::plus)!! <= 2 }
                .take(limit)
                .toList()
        }

        /** "Şarkı (Official Video)" ile "Şarkı" aynı sayılır. */
        private fun key(s: Song) =
            s.title.replace(Regex("[(\\[].*?[)\\]]"), "").filter { it.isLetterOrDigit() }.lowercase() + "|" + s.artist.filter { it.isLetterOrDigit() }.lowercase()
    }
}
