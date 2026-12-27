package com.alideniz.adtmusic.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListIdeasTest {
    private fun s(id: String, artist: String = "S$id", title: String = "Ş$id") = Song(id, title, artist, null, 100)

    @Test fun ortakCikanOneGecer() {
        val r = ListIdeas.blend(listOf(listOf(s("a"), s("b"), s("x")), listOf(s("c"), s("x"))), emptyList())
        assertEquals(listOf("x", "a", "c", "b"), r.map { it.id })
    }

    @Test fun listedekiVeBaskaKaydiGirmez() {
        val have = listOf(s("a", "Biri", "Yol"))
        val r = ListIdeas.blend(listOf(listOf(s("a"), s("b", "Biri", "Yol (Official Video)"), s("c", "Biri", "Dağ"))), have)
        assertEquals(listOf("c"), r.map { it.id })
    }

    @Test fun birSanatcidanEnCokIki() {
        val r = ListIdeas.blend(listOf((1..5).map { s("$it", "Biri") } + s("z")), emptyList())
        assertEquals(listOf("1", "2", "z"), r.map { it.id })
    }

    @Test fun tohumlarYayilirVeDegisir() {
        val l = (0 until 30).map { s("$it") }
        assertEquals(listOf("0", "10", "20"), ListIdeas.seeds(l, 0).map { it.id })
        assertEquals(listOf("1", "11", "21"), ListIdeas.seeds(l, 1).map { it.id })
        assertEquals(2, ListIdeas.seeds(l.take(2), 5).size)
    }

    @Test fun birRadyoDusunceDigerleriKalir() = runBlocking {
        val ideas = ListIdeas({ if (it == "0") error("ağ yok") else listOf(s("r$it")) }, { l -> l.filter { it.id != "r1" } })
        val r = ideas.load(listOf(s("0"), s("1"), s("2")), 0)
        assertEquals(listOf("r2"), r.map { it.id })
        assertTrue(ideas.load(emptyList(), 0).isEmpty())
    }
}
