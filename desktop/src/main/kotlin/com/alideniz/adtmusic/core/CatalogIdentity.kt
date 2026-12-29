package com.alideniz.adtmusic.core

import java.text.Normalizer
import java.util.Locale

/** Conservative comparisons between provider names; never a substring match. */
object CatalogIdentity {
    private val topic = Regex("\\s*[-–—]\\s*Topic\\s*$", RegexOption.IGNORE_CASE)
    private val vevo = Regex("VEVO\\s*$", RegexOption.IGNORE_CASE)
    // Do not split ampersands: many bands have them as part of their own name.
    private val explicitCredits = Regex("\\s*[,;·]\\s*|\\s+(?:feat(?:uring)?|ft)\\.?\\s+", RegexOption.IGNORE_CASE)

    fun channelName(value: String): String {
        val trimmed = value.trim().replace(topic, "").trim()
        val cleaned = trimmed.replace(vevo, "").trim()
        return cleaned.ifBlank { trimmed }
    }

    /** Punctuation and accents can vary between YouTube and music metadata. */
    fun key(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .lowercase(Locale.ROOT).replace('ı', 'i').filter { it.isLetterOrDigit() }

    fun sameName(a: String, b: String): Boolean {
        val left = key(a)
        return left.isNotEmpty() && left == key(b)
    }

    fun sameArtist(a: String, b: String): Boolean = sameName(channelName(a), channelName(b))

    private fun parts(credit: String): List<String> = channelName(credit)
        .split(explicitCredits).map(String::trim).filter(String::isNotBlank)

    /** A song/album may explicitly credit several artists. */
    fun creditedArtist(credit: String, artist: String): Boolean =
        sameArtist(credit, artist) || parts(credit).any { sameArtist(it, artist) }

    /** Lyrics providers often include only the main contributor or all credits. */
    fun overlappingArtists(a: String, b: String): Boolean =
        sameArtist(a, b) || parts(a).any { left -> parts(b).any { right -> sameArtist(left, right) } }
}
