package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DuelTest {
    private fun t(i: Int) = GuessGame.Track("sample%05d".format(i), "Şarkı $i", "Sanatçı ${i % 5}", 180)
    private val rounds = GuessGame.rounds((1..20).map { t(it) }, Random(1)).take(10)

    @Test fun davetAynenGeriGelir() {
        val d = Duel(5400, 7, 10, rounds)
        val back = Duel.from(d.toMap { "https://i.ytimg.com/vi/${it.id}/a.jpg" })!!
        assertEquals(rounds.map { it.answer to it.startMs }, back.rounds.map { it.answer to it.startMs })
        // Şıklar aynı sırayla: iki taraf aynı ekranı görür
        assertEquals(rounds.map { r -> r.options.map { it.id } }, back.rounds.map { r -> r.options.map { it.id } })
        assertEquals(10, Duel.covers(d.toMap { "x" }).size)
        assertEquals(listOf(5400, 7, 10), listOf(back.score, back.correct, back.total))
    }

    @Test fun yanitYalnizPuanTasir() {
        val a = Duel.from(Duel(6100, 8, 10, of = "oyun_ada_1").toMap { null })!!
        assertTrue(a.isAnswer); assertTrue(a.rounds.isEmpty())
        assertEquals(1, a.compare(Duel(5400, 7, 10))); assertEquals(0, a.compare(a))
    }

    @Test fun bozukBelgeCokertmez() {
        assertNull(Duel.from(null)); assertNull(Duel.from("x")); assertNull(Duel.from(mapOf("score" to 5L)))
        val iyi = Duel(1, 1, 1, rounds.take(1)).toMap { null }
        @Suppress("UNCHECKED_CAST") val r = (iyi["rounds"] as List<Map<String, Any?>>)[0]
        val karisik = iyi + mapOf("score" to 9_999_999L, "correct" to 50L, "rounds" to listOf(r, r - "opts", r + ("id" to "../../kotu"), 7, null))
        val d = Duel.from(karisik)!!
        assertEquals(1, d.rounds.size); assertEquals(1, d.correct); assertTrue(d.score <= 12_000)
    }
}
