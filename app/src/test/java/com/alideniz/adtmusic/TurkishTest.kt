package com.alideniz.adtmusic

import com.alideniz.adtmusic.util.belirtme
import com.alideniz.adtmusic.util.tamlayan
import com.alideniz.adtmusic.util.yonelme
import org.junit.Assert.assertEquals
import org.junit.Test

class TurkishTest {
    @Test fun yonelme() {
        assertEquals("Ali'ye", "Ali".yonelme())
        assertEquals("Deniz'e", "Deniz".yonelme())
        assertEquals("Ahmet'e", "Ahmet".yonelme())
        assertEquals("Oğuz'a", "Oğuz".yonelme())
        assertEquals("Ayşe'ye", "Ayşe".yonelme())
        assertEquals("Burak'a", "Burak".yonelme())
    }

    @Test fun tamlayan() {
        assertEquals("Ali'nin", "Ali".tamlayan())
        assertEquals("Ayşe'nin", "Ayşe".tamlayan())
        assertEquals("Burak'ın", "Burak".tamlayan())
        assertEquals("Oğuz'un", "Oğuz".tamlayan())
        assertEquals("Gül'ün", "Gül".tamlayan())
        assertEquals("Deniz'in", "Deniz".tamlayan())
    }

    @Test fun belirtme() {
        assertEquals("Ali'yi", "Ali".belirtme())
        assertEquals("Burak'ı", "Burak".belirtme())
    }
}
