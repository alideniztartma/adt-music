package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SongSortTest {
    private data class S(val title: String, val artist: String, val plays: Int = 0, val last: Long? = null)

    private val list = listOf(
        S("Şimal", "Zeki", 4, 900), S("Sarı", "Ceza", 9, 100), S("çiçek", "Ada", 0, null), S("Cadde", "Çelik", 4, 500), S("İz", "Ada", 1, 700), S("Irmak", "Ada", 1, 50),
    )

    private fun by(s: SongSort) = sortSongs(list, s, { it.title }, { it.artist }, { it.plays }, { it.last }).map { it.title }

    @Test fun turkceAlfabe() = assertEquals(listOf("Cadde", "çiçek", "Irmak", "İz", "Sarı", "Şimal"), by(SongSort.TITLE))

    @Test fun sanatciAyniysaAda() = assertEquals(listOf("çiçek", "Irmak", "İz", "Sarı", "Cadde", "Şimal"), by(SongSort.ARTIST))

    @Test fun enCokDinlenen() = assertEquals(listOf("Sarı", "Şimal", "Cadde", "İz", "Irmak", "çiçek"), by(SongSort.MOST))

    @Test fun hicCalinmayanEnUstte() = assertEquals(listOf("çiçek", "Irmak", "Sarı", "Cadde", "İz", "Şimal"), by(SongSort.FORGOTTEN))

    @Test fun eklenmeSirasi() {
        assertEquals(list.map { it.title }, by(SongSort.NEWEST))
        assertEquals(list.map { it.title }.reversed(), by(SongSort.OLDEST))
    }

    @Test fun bilinmeyenAyarIlkHaline() = assertEquals(SongSort.NEWEST, SongSort.of("yok"))
}
