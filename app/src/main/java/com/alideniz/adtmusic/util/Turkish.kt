package com.alideniz.adtmusic.util

/**
 * Özel adlara kesme işaretiyle doğru Türkçe eki getirir (ünlü uyumu ve kaynaştırma harfi).
 * "Ali".yonelme() → "Ali'ye", "Deniz".yonelme() → "Deniz'e", "Ayşe".tamlayan() → "Ayşe'nin".
 */
private const val VOWELS = "aeıioöuüAEIİOÖUÜâîû"

private fun lastVowel(s: String): Char? = s.lowercase(java.util.Locale("tr")).lastOrNull { it in VOWELS }

private fun endsWithVowel(s: String): Boolean = s.lastOrNull()?.let { it in VOWELS } ?: false

private fun isBack(v: Char?): Boolean = v == null || v in "aıouâû"

/** Yönelme: 'e / 'a / 'ye / 'ya */
fun String.yonelme(): String {
    val v = lastVowel(this)
    val e = if (isBack(v)) "a" else "e"
    return this + "'" + (if (endsWithVowel(this)) "y" else "") + e
}

/** Tamlayan: 'in / 'ın / 'un / 'ün (ünlüyle bitiyorsa 'nin …) */
fun String.tamlayan(): String {
    val v = lastVowel(this)
    val i = when (v) {
        'a', 'ı', 'â' -> "ı"
        'o', 'u', 'û' -> "u"
        'ö', 'ü' -> "ü"
        else -> "i"
    }
    return this + "'" + (if (endsWithVowel(this)) "n" else "") + i + "n"
}

/** Belirtme: 'i / 'ı / 'u / 'ü (ünlüyle bitiyorsa 'yi …) */
fun String.belirtme(): String {
    val v = lastVowel(this)
    val i = when (v) {
        'a', 'ı', 'â' -> "ı"
        'o', 'u', 'û' -> "u"
        'ö', 'ü' -> "ü"
        else -> "i"
    }
    return this + "'" + (if (endsWithVowel(this)) "y" else "") + i
}
