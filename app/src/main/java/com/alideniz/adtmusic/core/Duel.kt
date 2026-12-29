package com.alideniz.adtmusic.core

/**
 * Arkadaşla tahmin yarışı: ikisi de aynı parçaları, aynı yerinden ve aynı şıklarla dinler.
 * Davet ve yanıt sohbetteki iki ayrı mesajda durur; herkes yalnızca kendi puanını yazabilir (firestore.rules).
 */
data class Duel(
    val score: Int,
    val correct: Int,
    val total: Int,
    /** Davette: sorulan parçalar. Yanıtta boş. */
    val rounds: List<GuessGame.Round> = emptyList(),
    /** Yanıtta: hangi davete. */
    val of: String? = null,
) {
    val isAnswer: Boolean get() = of != null

    fun toMap(cover: (GuessGame.Track) -> String?): Map<String, Any?> = buildMap {
        put("v", 1L); put("score", score.toLong()); put("correct", correct.toLong()); put("total", total.toLong())
        of?.let { put("of", it) }
        if (rounds.isNotEmpty()) put("rounds", rounds.map { r ->
            r.answer.map() + mapOf("dur" to r.answer.durationSec, "at" to r.startMs, "thumb" to (cover(r.answer) ?: ""), "opts" to r.options.map { it.map() })
        })
    }

    /** Arkadaşın yarışına göre: 1 önde, 0 berabere, -1 geride. */
    fun compare(other: Duel): Int = score.compareTo(other.score)

    companion object {
        /** Bundan kısa oyun yarış sayılmaz. */
        const val MIN_ROUNDS = 5
        private val ID = Regex("[A-Za-z0-9_-]{11}")

        private fun GuessGame.Track.map() = mapOf<String, Any?>("id" to id, "t" to title.take(120), "a" to artist.take(120))

        private fun track(raw: Any?, dur: Long = -1): GuessGame.Track? {
            val m = raw as? Map<*, *> ?: return null
            val id = (m["id"] as? String)?.takeIf { ID.matches(it) } ?: return null
            return GuessGame.Track(id, (m["t"] as? String).orEmpty().take(120), (m["a"] as? String).orEmpty().take(120), dur)
        }

        /** Başka birinin yazdığı belge: bozuk soru atlanır, sayılar makul aralığa çekilir. Yarış değilse null. */
        fun from(raw: Any?): Duel? {
            val m = raw as? Map<*, *> ?: return null
            fun num(k: String, max: Int) = ((m[k] as? Long) ?: 0L).coerceIn(0L, max.toLong()).toInt()
            val rounds = (m["rounds"] as? List<*>).orEmpty().take(GuessGame.ROUNDS).mapNotNull { r ->
                val o = r as? Map<*, *> ?: return@mapNotNull null
                val dur = (o["dur"] as? Long) ?: -1L
                val answer = track(o, dur) ?: return@mapNotNull null
                val opts = (o["opts"] as? List<*>).orEmpty().mapNotNull { track(it) }.distinctBy { it.id }.take(GuessGame.OPTIONS)
                if (opts.size < 2 || opts.none { it.id == answer.id }) return@mapNotNull null
                GuessGame.Round(answer, opts, ((o["at"] as? Long) ?: 0L).coerceIn(0L, 3_600_000L))
            }
            val of = (m["of"] as? String)?.takeIf { it.isNotBlank() }
            if (of == null && rounds.isEmpty()) return null
            val total = num("total", GuessGame.ROUNDS).coerceAtLeast(1)
            return Duel(num("score", MAX_SCORE), num("correct", total), total, rounds, of)
        }

        private const val MAX_SCORE = GuessGame.ROUNDS * 1200

        /** Sorudaki kapaklar: şarkı kimliği → adres. */
        fun covers(raw: Any?): Map<String, String> = ((raw as? Map<*, *>)?.get("rounds") as? List<*>).orEmpty().mapNotNull { r ->
            val o = r as? Map<*, *> ?: return@mapNotNull null
            val id = o["id"] as? String ?: return@mapNotNull null
            (o["thumb"] as? String)?.takeIf { it.isNotBlank() }?.let { id to it }
        }.toMap()
    }
}
