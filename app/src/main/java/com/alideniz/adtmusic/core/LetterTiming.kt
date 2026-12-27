package com.alideniz.adtmusic.core

/**
 * "Harf harf" söz animasyonunun zamanlaması: satırdaki her harfin ne zaman parlamaya başlayacağı ve
 * bunun ne kadar süreceği. Android'den bağımsız.
 *
 * Kelime zamanı olan sözlerde harfler kendi kelimesinin süresine dağılır; yalnızca satır zamanı
 * varsa söylenme süresi ([Lrc.singMs]) harflere eşit bölünür.
 */
object LetterTiming {

    /** Harfler (emoji ve üstüne işaret almış harf tek sayılır) metindeki yerleriyle; süreler satır başından ms. */
    class Plan internal constructor(
        val from: IntArray,
        val to: IntArray,
        val start: FloatArray,
        val length: FloatArray,
        /** Boşluk: çizilecek bir şey yok. */
        val blank: BooleanArray,
        /** Bitişik yazıların harfi: yerinden oynarsa yanındakinden kopar, yalnızca parlar. */
        val joined: BooleanArray,
        /** Son harfin de bittiği an. */
        val endMs: Float,
    ) {
        val size: Int get() = from.size

        /** [i] numaralı harfin [ms] anında ne kadarı söylendi (0..1). */
        fun progress(i: Int, ms: Float): Float = ((ms - start[i]) / length[i]).coerceIn(0f, 1f)
    }

    /**
     * [text]: ekranda görünen metin. [untilNextMs]: sonraki satıra kadar olan süre.
     * [words]: kelime zamanları, satır başına göre ([Lrc.Word.timeMs] satır başından sayılır).
     */
    fun plan(text: String, untilNextMs: Long, words: List<Lrc.Word> = emptyList()): Plan {
        val from = letters(text)
        val n = from.size
        val to = IntArray(n) { if (it + 1 < n) from[it + 1] else text.length }
        val blank = BooleanArray(n) { i -> (from[i] until to[i]).all { text[it].isWhitespace() } }
        val joined = BooleanArray(n) { isJoined(text.codePointAt(from[it])) }
        val start = FloatArray(n)
        val length = FloatArray(n) { MIN_POP_MS }

        val sing = Lrc.singMs(text, untilNextMs).toFloat()
        if (words.isEmpty()) {
            // Son harf de satır bitmeden yerine otursun
            val slot = (sing - minOf(MIN_POP_MS, sing * 0.2f)) / n.coerceAtLeast(1)
            for (i in 0 until n) { start[i] = i * slot; length[i] = pop(slot) }
        } else {
            // Kelime parçaları: [baş, son) metin aralığı ve süresi
            val lead = if (words.first().at > 0) listOf(Lrc.Word(0, 0)) else emptyList()
            val marks = lead + words
            marks.forEachIndexed { k, w ->
                val end = marks.getOrNull(k + 1)?.at ?: text.length
                val inside = (0 until n).filter { from[it] >= w.at && from[it] < end }
                val sung = inside.count { !blank[it] }
                if (sung == 0) return@forEachIndexed
                val part = text.substring(w.at, end)
                val until = marks.getOrNull(k + 1)?.timeMs ?: untilNextMs
                val room = (until - w.timeMs).coerceAtLeast(1)
                // Kelimeden sonraki sessizlik kelimeye eklenmesin
                val span = if (k + 1 < marks.size) minOf(room, 600L + sung * 450L) else Lrc.singMs(part, room)
                val slot = span.toFloat() / sung
                var at = 0
                inside.forEach { i ->
                    start[i] = w.timeMs + at * slot
                    length[i] = pop(slot)
                    if (!blank[i]) at++
                }
            }
        }
        var last = 0f
        for (i in 0 until n) if (!blank[i]) last = maxOf(last, start[i] + length[i])
        return Plan(from, to, start, length, blank, joined, last)
    }

    /** Bir harfin parlaması yanındakilere taşar: dalga gibi akar, tek tek yanıp sönmez. */
    private fun pop(slot: Float) = (slot * 3f).coerceIn(MIN_POP_MS, 900f)
    private const val MIN_POP_MS = 260f

    /** Kelime yerlerini büyük harfe çevrilmiş metne taşır (ß → SS gibi uzayan harfler için). */
    fun upperWords(text: String, words: List<Lrc.Word>, upper: (String) -> String): List<Lrc.Word> =
        words.map { Lrc.Word(upper(text.substring(0, it.at)).length, it.timeMs) }

    /** Harflerin başladığı yerler: birleşik emoji, bayrak ve üstüne işaret almış harf bölünmez. */
    internal fun letters(text: String): IntArray {
        val out = IntArray(text.length)
        var count = 0
        var i = 0
        var prev = 0
        var flags = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val flag = cp in 0x1F1E6..0x1F1FF
            val glue = i > 0 && (extends(cp) || prev == ZWJ || (flag && flags % 2 == 1))
            if (!glue) out[count++] = i
            flags = if (flag) flags + 1 else 0
            prev = cp
            i += Character.charCount(cp)
        }
        return out.copyOf(count)
    }

    private const val ZWJ = 0x200D

    private fun extends(cp: Int): Boolean = cp == ZWJ || cp == 0x200C ||
        cp in 0xFE00..0xFE0F || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F ||
        when (Character.getType(cp)) {
            Character.NON_SPACING_MARK.toInt(), Character.ENCLOSING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt() -> true
            else -> false
        }

    private val JOINED = setOf(
        Character.UnicodeScript.ARABIC, Character.UnicodeScript.SYRIAC, Character.UnicodeScript.MONGOLIAN,
        Character.UnicodeScript.DEVANAGARI, Character.UnicodeScript.BENGALI, Character.UnicodeScript.GURMUKHI,
        Character.UnicodeScript.GUJARATI, Character.UnicodeScript.TAMIL, Character.UnicodeScript.TELUGU,
        Character.UnicodeScript.KANNADA, Character.UnicodeScript.MALAYALAM, Character.UnicodeScript.SINHALA,
    )

    private fun isJoined(cp: Int) = cp > 0x5FF && Character.UnicodeScript.of(cp) in JOINED
}
