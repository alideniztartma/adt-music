package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FreshUploadsTest {
    private val eski = FreshUploads.remember(listOf("e", "d", "c", "b", "a"))

    @Test fun ilkBakistaBildirimYok() = assertEquals(emptyList<String>(), FreshUploads.pick(listOf("b", "a"), ""))
    @Test fun degisiklikYoksaBildirimYok() = assertEquals(emptyList<String>(), FreshUploads.pick(listOf("e", "d", "c"), eski))
    @Test fun yeniSarkiBildirilir() = assertEquals(listOf("f"), FreshUploads.pick(listOf("f", "e", "d"), eski))
    @Test fun enCokIkiTane() = assertEquals(listOf("i", "h"), FreshUploads.pick(listOf("i", "h", "g", "f", "e"), eski))
    /** Eskiden en son görülen silinince bütün eski şarkılar "yeni" diye bildiriliyordu. */
    @Test fun sonGorulenSilinirseEskilerYeniSayilmaz() = assertEquals(emptyList<String>(), FreshUploads.pick(listOf("d", "c", "b"), eski))
    @Test fun hepsiYeniyseIkisi() = assertEquals(listOf("z", "y"), FreshUploads.pick(listOf("z", "y", "x"), eski))
    @Test fun eskiKayitBiciminde() {
        assertEquals(listOf("f"), FreshUploads.pick(listOf("f", "e"), "e"))
        assertEquals(listOf("z"), FreshUploads.pick(listOf("z", "y", "x"), "e"))
    }
}
