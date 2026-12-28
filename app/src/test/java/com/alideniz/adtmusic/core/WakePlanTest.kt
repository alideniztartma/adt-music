package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WakePlanTest {
    private val tr = ZoneId.of("Europe/Istanbul")
    /** 28 Aralık 2026 Pazartesi */
    private fun at(day: Int, h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, s, 0, tr)
    private fun plan(h: Int, m: Int, vararg days: Int) = WakePlan(true, h, m, days.toSet(), "x", "Şarkı", "Sanatçı")

    @Test fun onceTodayOrTomorrow() {
        assertEquals(at(28, 7, 0), plan(7, 0).next(at(28, 6, 59, 30)))
        assertEquals(at(29, 7, 0), plan(7, 0).next(at(28, 7, 0)))
        assertEquals(at(29, 7, 0), plan(7, 0).next(at(28, 23, 30)))
        // Gece yarısından sonra kurulan alarm aynı gün çalar
        assertEquals(at(29, 7, 0), plan(7, 0).next(at(29, 0, 5)))
    }

    @Test fun onlyChosenDays() {
        assertEquals(at(30, 7, 0), plan(7, 0, 3).next(at(28, 8, 0)))
        // Yalnız Pazartesi ve saat geçmiş: haftaya
        assertEquals(ZonedDateTime.of(2027, 1, 4, 7, 0, 0, 0, tr), plan(7, 0, 1).next(at(28, 7, 0)))
        assertEquals(at(28, 7, 0), plan(7, 0, 1).next(at(28, 6, 0)))
        // Hafta içi alarmı Cuma çaldıktan sonra Pazartesi'ye geçer
        assertEquals(ZonedDateTime.of(2027, 1, 4, 7, 0, 0, 0, tr), plan(7, 0, 1, 2, 3, 4, 5).next(ZonedDateTime.of(2027, 1, 1, 7, 0, 5, 0, tr)))
    }

    @Test fun clockChangeNight() {
        // Berlin'de 28 Mart 2027 02:30 yoktur; alarm yine de çalar
        val z = ZoneId.of("Europe/Berlin")
        val n = plan(2, 30).next(ZonedDateTime.of(2027, 3, 27, 23, 0, 0, 0, z))
        assertEquals(3, n.hour); assertEquals(28, n.dayOfMonth)
    }

    @Test fun words() {
        assertEquals("Yarın 07:00, 8 saat 20 dakika sonra", WakePlan.until(at(28, 22, 40), at(29, 7, 0)))
        assertEquals("Bugün 07:00, 1 dakika sonra", WakePlan.until(at(28, 6, 59, 20), at(28, 7, 0)))
        assertEquals("Bugün 08:00, 1 saat sonra", WakePlan.until(at(28, 7, 0), at(28, 8, 0)))
        assertEquals("Perşembe 07:00, 2 gün 23 saat sonra", WakePlan.until(at(28, 8, 0), at(31, 7, 0)))
        assertEquals("Hafta içi", WakePlan.daysText(setOf(1, 2, 3, 4, 5)))
        assertEquals("Pzt, Çar", WakePlan.daysText(setOf(3, 1)))
        assertEquals("Bir kez", WakePlan.daysText(emptySet()))
    }
}
