package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GuessGameTest {
    private fun t(i: Int, artist: String = "Sanatçı ${i % 7}", title: String = "Şarkı $i", sec: Long = 200) = GuessGame.Track("id$i", title, artist, sec)
    private val many = (1..40).map { t(it) }

    @Test fun roundsAreFair() {
        repeat(200) { seed ->
            val rounds = GuessGame.rounds(many, Random(seed))
            assertEquals(15, rounds.size)
            assertEquals(15, rounds.map { it.answer.id }.distinct().size)
            rounds.forEach { r ->
                assertEquals(4, r.options.size)
                assertEquals(1, r.options.count { it.id == r.answer.id })
                assertEquals(4, r.options.map { GuessGame.key(it.title) }.distinct().size)
                assertTrue(r.startMs in 30_000..130_000)
            }
        }
    }

    @Test fun answerPositionIsNotPredictable() {
        val at = IntArray(4)
        repeat(300) { s -> GuessGame.rounds(many, Random(s)).forEach { r -> at[r.options.indexOf(r.answer)]++ } }
        at.forEach { assertTrue(at.joinToString(), it in 1000..1250) }
    }

    @Test fun otherRecordingsOfTheSameSongAreOneSong() {
        assertEquals(GuessGame.key("Gece Vapuru"), GuessGame.key("Gece Vapuru (Canlı)"))
        assertEquals(GuessGame.key("IŞIK"), GuessGame.key("Işık [Official Video]"))
        assertEquals(GuessGame.key("Yol"), GuessGame.key("Yol - Akustik"))
        assertEquals(GuessGame.key("Dön Bana"), GuessGame.key("Dön Bana feat. Ece"))
        assertTrue(GuessGame.key("(…)").isNotEmpty())
        assertTrue(GuessGame.key("17") != GuessGame.key("18"))
    }

    @Test fun tooFewSongsMeansNoGame() {
        val same = (1..20).map { t(it, title = "Aynı (kayıt $it)") }
        assertTrue(GuessGame.rounds(same, Random(1)).isEmpty())
        assertEquals(8, GuessGame.rounds(many.take(8), Random(1)).size)
        assertTrue(GuessGame.rounds(many.take(7), Random(1)).isEmpty())
    }

    @Test fun longRecordingsAndJinglesAreNotAsked() {
        val pool = GuessGame.pool(listOf(t(1, sec = 3600), t(2, sec = 12), t(3, sec = -1), t(4, sec = 40)))
        assertEquals(listOf("id3", "id4"), pool.map { it.id })
    }

    @Test fun askedSongsComeLast() {
        val asked = many.take(25).mapTo(HashSet()) { it.id }
        val first = GuessGame.rounds(many, Random(3), asked).take(10)
        assertTrue(first.none { it.answer.id in asked })
    }

    @Test fun oneArtistDoesNotFillTheGame() {
        val list = (1..30).map { t(it, artist = "Aynı") } + (31..42).map { t(it, artist = "Başka $it") }
        assertTrue(GuessGame.rounds(list, Random(5), spare = 0).count { it.answer.artist == "Aynı" } <= 3)
        // Yalnız tek sanatçı varsa oyun yine dolu
        assertEquals(10, GuessGame.rounds(list.take(30), Random(5), spare = 0).size)
    }

    @Test fun startLeavesRoomForTheWholeClip() {
        repeat(500) { s ->
            for (sec in listOf(40L, 60L, 90L, 200L, 900L)) {
                val at = GuessGame.startAt(sec, Random(s))
                assertTrue("$sec: $at", at > 0 && at + GuessGame.LIMIT_MS <= sec * 1000)
            }
        }
    }

    @Test fun pointsRewardSpeedAndStreaks() {
        assertEquals(0, GuessGame.points(false, 100, 5))
        assertEquals(1000, GuessGame.points(true, 0, 1))
        assertEquals(200, GuessGame.points(true, 10_000, 1))
        assertEquals(200, GuessGame.points(true, 99_000, 1))
        assertEquals(600, GuessGame.points(true, 5_000, 1))
        assertEquals(700, GuessGame.points(true, 5_000, 3))
        assertEquals(1200, GuessGame.points(true, 0, 9))
    }

    @Test fun verdicts() {
        assertEquals("Kusursuz!", GuessGame.verdict(10, 10))
        assertEquals("Kulağın çok sağlam.", GuessGame.verdict(8, 10))
        assertEquals("Hiç fena değil.", GuessGame.verdict(5, 10))
        assertEquals("Biraz daha dinlemen lazım.", GuessGame.verdict(0, 10))
    }
}
