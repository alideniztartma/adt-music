package com.alideniz.adtmusic.core

import java.time.LocalDate

/** Sunucudaki bir günün toplamları. */
data class UsageTotals(
    val day: LocalDate,
    val people: Long = 0, val fresh: Long = 0, val opens: Long = 0, val plays: Long = 0, val minutes: Long = 0,
    val crashes: Long = 0, val errors: Long = 0, val limits: Long = 0,
    /** Bir önceki kullanımdan bu yana geçen gün → kişi. */
    val gaps: Map<Int, Long> = emptyMap(),
    val apps: Map<String, Long> = emptyMap(),
    val systems: Map<Int, Long> = emptyMap(),
    val features: Map<String, Long> = emptyMap(),
) {
    companion object {
        /** Firestore belgesinin kimliği ve alanları; kimlik gün değilse null. */
        fun of(id: String, f: Map<String, Any?>): UsageTotals? {
            val day = runCatching { LocalDate.parse(id) }.getOrNull() ?: return null
            fun n(v: Any?) = ((v as? Number)?.toLong() ?: 0L).coerceAtLeast(0)
            fun m(k: String) = (f[k] as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to n(it.value) }
            return UsageTotals(
                day, n(f["people"]), n(f["fresh"]), n(f["opens"]), n(f["plays"]), n(f["min"]), n(f["crash"]), n(f["err"]), n(f["limit"]),
                gaps = m("gap").entries.mapNotNull { (k, v) -> k.drop(1).toIntOrNull()?.let { it to v } }.toMap(),
                apps = m("app").mapKeys { it.key.drop(1).replace('_', '.') },
                systems = m("os").entries.mapNotNull { (k, v) -> k.drop(1).toIntOrNull()?.let { it to v } }.toMap(),
                features = m("feat"),
            )
        }
    }
}

/** Geliştiricinin gördüğü sayfa: günlük toplamlardan hesaplananlar. */
class UsageReport(rows: List<UsageTotals>, private val today: LocalDate, val days: Int) {
    private val byDay = rows.associateBy { it.day }
    private fun at(d: LocalDate) = byDay[d] ?: UsageTotals(d)

    /** Seçilen dönem, eskiden yeniye; boş günler de var. */
    val period: List<UsageTotals> = (days - 1 downTo 0).map { at(today.minusDays(it.toLong())) }

    /**
     * Son [n] günde (en çok 30) uygulamayı kullanan ayrı kişi sayısı. Kimlik tutulmadan bulunur: her telefon o gün
     * "önceki kullanımımdan bu yana g gün geçti" der. Pencerenin içindeki ilk kullanımı olanlar sayılırsa herkes bir kez sayılmış olur.
     */
    fun people(n: Int, end: LocalDate = today): Long {
        require(n in 1..30)
        return (0 until n).sumOf { i -> at(end.minusDays((n - 1 - i).toLong())).gaps.entries.sumOf { (g, c) -> if (g > i) c else 0L } }
    }

    val fresh get() = period.sumOf { it.fresh }
    val opens get() = period.sumOf { it.opens }
    val plays get() = period.sumOf { it.plays }
    val minutes get() = period.sumOf { it.minutes }
    val crashes get() = period.sumOf { it.crashes }
    val errors get() = period.sumOf { it.errors }
    val limits get() = period.sumOf { it.limits }
    /** Kişi × gün: bir kişinin bir günde kullanması 1. Ortalamalar ve yüzdeler buna bölünür. */
    val personDays get() = period.sumOf { it.people }
    val empty get() = personDays == 0L

    /** Kullanan bir kişi, kullandığı günde ortalama kaç dakika dinliyor. */
    val minutesPerPerson: Long get() = if (personDays == 0L) 0 else minutes / personDays

    private fun <K> sum(pick: (UsageTotals) -> Map<K, Long>): List<Pair<K, Long>> {
        val m = HashMap<K, Long>()
        period.forEach { d -> pick(d).forEach { (k, v) -> m[k] = (m[k] ?: 0) + v } }
        return m.toList().filter { it.second > 0 }.sortedByDescending { it.second }
    }

    /** Özellik → kullanılan günlerin kaçta kaçında (0..1), çoktan aza. */
    val features: List<Pair<UsageFeature, Float>> get() = sum { it.features }.mapNotNull { (k, v) ->
        UsageFeature.entries.firstOrNull { it.key == k }?.let { it to (v.toFloat() / personDays.coerceAtLeast(1)).coerceAtMost(1f) }
    }
    val apps: List<Pair<String, Float>> get() = shares(sum { it.apps })
    val systems: List<Pair<String, Float>> get() = shares(sum { it.systems }.map { androidName(it.first) to it.second })

    private fun shares(l: List<Pair<String, Long>>): List<Pair<String, Float>> {
        val all = l.sumOf { it.second }.coerceAtLeast(1)
        return l.groupBy({ it.first }, { it.second }).map { (k, v) -> k to v.sum().toFloat() / all }.sortedByDescending { it.second }
    }

    companion object {
        fun androidName(sdk: Int): String = "Android " + when (sdk) {
            26, 27 -> "8"; 28 -> "9"; 29 -> "10"; 30 -> "11"; 31, 32 -> "12"; 33 -> "13"; 34 -> "14"; 35 -> "15"; 36 -> "16"
            else -> "(API $sdk)"
        }
    }
}
