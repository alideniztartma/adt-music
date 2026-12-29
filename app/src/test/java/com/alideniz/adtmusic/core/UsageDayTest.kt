package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Random

class UsageDayTest {
    private val day = UsageDay("2026-12-29", gap = 3, opens = 2, plays = 5, listenedMs = 190_000, features = setOf("lyrics", "game"))

    @Test fun ilkYazmaKisiyiBirKezSayar() {
        val b = day.batch("2.9.0", 34, last = false)!!
        assertEquals(mapOf("people" to 1L, "gap.g3" to 1L, "app.v2_9_0" to 1L, "os.s34" to 1L, "opens" to 2L, "plays" to 5L, "min" to 3L, "feat.lyrics" to 1L, "feat.game" to 1L), b.add)
        assertEquals(mapOf("gapKey" to "g3", "appKey" to "v2_9_0", "osKey" to "s34"), b.set)
        val after = day.minus(b)
        assertNull("kalan 10 saniye gün bitene dek bekler", after.batch("2.9.0", 34, last = false))
        assertNull(after.batch("2.9.0", 34, last = true))
        val more = after.copy(opens = 1, listenedMs = after.listenedMs + 50_000, features = after.features + "eq").batch("2.9.0", 34, last = false)!!
        assertEquals(mapOf("opens" to 1L, "min" to 1L, "feat.eq" to 1L), more.add)
        assertTrue(more.set.isEmpty())
    }

    @Test fun gonderirkenEklenenlerKaybolmaz() {
        val b = day.batch("2.9.0", 34, last = false)!!
        val meanwhile = day.copy(plays = 7, listenedMs = 400_000, features = day.features + "sleep")
        assertEquals(mapOf("plays" to 2L, "min" to 3L, "feat.sleep" to 1L), meanwhile.minus(b).batch("2.9.0", 34, last = false)!!.add)
    }

    @Test fun ozelliklerSekizerSekizerGider() {
        var d = day.copy(features = UsageFeature.KEYS + "uydurma"); val sent = mutableListOf<String>()
        while (true) { val b = d.batch("2.9.0", 34, last = false) ?: break; assertTrue(b.features.size <= 8); sent += b.features; d = d.minus(b) }
        assertEquals(UsageFeature.KEYS, sent.toSet()); assertEquals(UsageFeature.KEYS.size, sent.size)
    }

    @Test fun sinirUstuParcaParcaGider() {
        val b = day.copy(plays = 1200).batch("2.9.0", 34, last = false)!!
        assertEquals(1000L, b.add["plays"])
        assertEquals(200L, day.copy(plays = 1200).minus(b).batch("2.9.0", 34, last = false)!!.add["plays"])
    }

    @Test fun kayitGeriOkunur() = assertEquals(day.copy(counted = true, crashes = 1, sentFeatures = setOf("game")), UsageDay.fromJson(day.copy(counted = true, crashes = 1, sentFeatures = setOf("game")).toJson()))

    @Test fun surumAdiAlanAdinaUyar() {
        assertEquals("v2_10_1", UsageDay.appKey("2.10.1")); assertEquals("v2_9_0", UsageDay.appKey("2.9.0-beta")); assertEquals("v0", UsageDay.appKey(""))
        listOf("2.9.0", "10.20.30-abcdefghijk", "x").forEach { assertTrue(UsageDay.appKey(it).matches(Regex("^v[0-9_]{1,14}$"))) }
    }

    /** Uygulamaya eklenen özellik kurallarda yoksa sunucu yazmanın tamamını reddeder. */
    @Test fun ozelliklerKurallardaVar() {
        val rules = File("../firestore.rules").readText().substringAfter("function feats").substringBefore("function dayOk")
        val list = rules.substringAfter("hasOnly([").substringBefore("])")
        assertEquals(UsageFeature.KEYS, Regex("'([a-z]+)'").findAll(list).map { it.groupValues[1] }.toSet())
        UsageFeature.KEYS.forEach { assertTrue(it, "n.get('$it', 0) - o.get('$it', 0) == 1" in rules) }
    }

    /** Kimlik tutmadan bulunan haftalık ve aylık kişi sayısı, tek tek sayınca çıkanla aynı mı: rastgele 60 kullanıcı, 120 gün. */
    @Test fun ayriKisiSayisiDogru() {
        val rnd = Random(7); val start = LocalDate.of(2026, 1, 1)
        val used = List(60) { val p = rnd.nextDouble() * 0.6 + 0.01; (0 until 120).filter { rnd.nextDouble() < p } }
        val gaps = HashMap<Int, HashMap<Int, Long>>()
        used.forEach { days -> var last: Int? = null; days.forEach { d -> val g = last?.let { minOf(d - it, 31) } ?: 31; gaps.getOrPut(d) { HashMap() }.merge(g, 1L, Long::plus); last = d } }
        val rows = gaps.map { (d, g) -> UsageTotals(start.plusDays(d.toLong()), people = g.values.sum(), gaps = g) }
        for (end in 0 until 120) for (n in listOf(1, 2, 7, 30)) {
            val truth = used.count { days -> days.any { it in (end - n + 1)..end } }.toLong()
            assertEquals("gün $end, son $n", truth, UsageReport(rows, start.plusDays(end.toLong()), 7).people(n))
        }
    }

    @Test fun raporBelgedenOkunur() {
        val t = LocalDate.of(2026, 12, 29)
        val rows = listOf(
            UsageTotals.of("2026-12-29", mapOf("people" to 4L, "min" to 200L, "plays" to 60L, "gap" to mapOf("g1" to 3L, "g31" to 1L), "app" to mapOf("v2_9_0" to 4L), "os" to mapOf("s34" to 1L, "s31" to 1L, "s32" to 2L), "feat" to mapOf("lyrics" to 2L, "bilinmeyen" to 1L)))!!,
            UsageTotals.of("2026-12-28", mapOf("people" to 3L, "min" to 80L, "gap" to mapOf("g31" to 3L), "app" to mapOf("v2_9_0" to 3L), "os" to mapOf("s34" to 3L)))!!,
        )
        val r = UsageReport(rows, t, 7)
        assertEquals(4L, r.people(1)); assertEquals(4L, r.people(7)); assertEquals(280L, r.minutes); assertEquals(40L, r.minutesPerPerson)
        assertEquals(7, r.period.size); assertFalse(r.empty)
        assertEquals(listOf("2.9.0" to 1f), r.apps); assertEquals(listOf("Android 14", "Android 12"), r.systems.map { it.first })
        assertEquals(UsageFeature.LYRICS, r.features.single().first); assertEquals(2f / 7, r.features.single().second, 0.001f)
        assertNull(UsageTotals.of("bozuk", emptyMap()))
        assertTrue(UsageReport(emptyList(), t, 30).empty); assertEquals(0L, UsageReport(emptyList(), t, 30).minutesPerPerson)
    }
}
