package com.alideniz.adtmusic.core

/** Söz çevirisinin ağsız kısmı: satırları paketler, dönen metni satırlara geri dağıtır. */
object LyricTranslation {

    /** Çevrilecek farklı satırlar: nakarat bir kez gider, boş ve yalnız işaretten oluşan satırlar hiç gitmez. */
    fun distinct(lines: List<String>): List<String> =
        lines.map { it.trim() }.filter { s -> s.any { it.isLetter() } }.distinct()

    /** Uzun sözler birkaç isteğe bölünür; bir satır ortadan ikiye ayrılmaz. */
    fun pack(distinct: List<String>, maxChars: Int = 1_800): List<List<String>> {
        val out = ArrayList<List<String>>()
        var part = ArrayList<String>()
        var size = 0
        for (l in distinct) {
            if (part.isNotEmpty() && size + l.length + 1 > maxChars) { out += part; part = ArrayList(); size = 0 }
            part += l; size += l.length + 1
        }
        if (part.isNotEmpty()) out += part
        return out
    }

    /** Dönen metin satır satır tutmuyorsa null: yanlış satırın altına yanlış çeviri yazılmasın. */
    fun unpack(part: List<String>, translated: String): Map<String, String>? {
        val rows = translated.trim('\n').split('\n').map { it.trim() }
        if (rows.size != part.size) return null
        return part.zip(rows).toMap()
    }

    /** Her satırın çevirisi; çevirisi olmayan ya da aynısı çıkan satırda null. */
    fun spread(lines: List<String>, map: Map<String, String>): List<String?> = lines.map { l ->
        val from = l.trim()
        map[from]?.takeIf { it.isNotBlank() && !same(it, from) }
    }

    private fun same(a: String, b: String): Boolean {
        fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        return key(a) == key(b)
    }
}
