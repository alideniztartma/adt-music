package com.alideniz.adtmusic.core

import java.time.Duration
import java.time.ZonedDateTime

/** "Şarkıyla uyan" alarmı. [days]: 1 Pazartesi … 7 Pazar; boşsa bir kez çalar. */
data class WakePlan(
    val on: Boolean,
    val hour: Int,
    val minute: Int,
    val days: Set<Int> = emptySet(),
    val songId: String,
    val title: String,
    val artist: String,
    val cover: String? = null,
    val durationSec: Long = 0,
    /** Ses kısıktan başlayıp yavaş yavaş açılsın. */
    val gentle: Boolean = true,
) {
    val clock: String get() = "%02d:%02d".format(java.util.Locale.ROOT, hour, minute)

    /** [now]'dan sonraki ilk çalma anı. Saat ileri alındığı gece olmayan bir saate denk gelirse Java onu ileri kaydırır. */
    fun next(now: ZonedDateTime): ZonedDateTime {
        for (add in 0L..7L) {
            val day = now.toLocalDate().plusDays(add)
            if (days.isNotEmpty() && day.dayOfWeek.value !in days) continue
            val at = day.atTime(hour, minute).atZone(now.zone)
            if (at.isAfter(now)) return at
        }
        return now.toLocalDate().plusDays(1).atTime(hour, minute).atZone(now.zone)
    }

    companion object {
        private val DAYS = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

        /** "Yarın 07:00, 8 saat 20 dakika sonra" */
        fun until(now: ZonedDateTime, at: ZonedDateTime): String {
            val apart = at.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()
            val day = when (apart) { 0L -> "Bugün"; 1L -> "Yarın"; else -> DAYS[at.dayOfWeek.value - 1] }
            val clock = "%02d:%02d".format(java.util.Locale.ROOT, at.hour, at.minute)
            // Yarım dakikayı yukarı say: 07:00'ye 59 sn varken "0 dakika" yazmasın
            val total = (Duration.between(now, at).seconds + 59) / 60
            val d = total / 1440; val h = total % 1440 / 60; val m = total % 60
            val left = listOfNotNull(
                "$d gün".takeIf { d > 0 }, "$h saat".takeIf { h > 0 }, "$m dakika".takeIf { m > 0 && d == 0L },
            ).joinToString(" ").ifEmpty { "1 dakika" }
            return "$day $clock, $left sonra"
        }

        /** "Her gün", "Hafta içi", "Pzt, Çar" ya da "Bir kez" */
        fun daysText(days: Set<Int>): String = when {
            days.isEmpty() -> "Bir kez"
            days.size == 7 -> "Her gün"
            days == setOf(1, 2, 3, 4, 5) -> "Hafta içi"
            days == setOf(6, 7) -> "Hafta sonu"
            else -> days.sorted().joinToString(", ") { SHORT[it - 1] }
        }

        val SHORT = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
    }
}
