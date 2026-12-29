package com.alideniz.adtmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShelfTest {
    private var now = 1_000L
    private val shelf = Shelf<Int>(max = 3, ttlMs = 100) { now }

    @Test fun eskiyenVerilmez() {
        shelf["a"] = 1
        now += 99; assertEquals(1, shelf["a"])
        now += 1; assertNull(shelf["a"])
    }

    @Test fun enUzunSuredirBakilmayanCikar() {
        shelf["a"] = 1; shelf["b"] = 2; shelf["c"] = 3
        shelf["a"] // yeniden bakıldı
        shelf["d"] = 4
        assertNull(shelf["b"]); assertEquals(1, shelf["a"]); assertEquals(3, shelf["c"]); assertEquals(4, shelf["d"])
    }

    @Test fun saatGeriAlinirsaTakilmaz() { shelf["a"] = 1; now -= 500; assertNull(shelf["a"]) }
}
