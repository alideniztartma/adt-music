package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SheetMathTest {
    @Test fun hizliHareketKonumuGecer() {
        assertEquals(true, SheetMath.settlesOpen(0.05f, 2f, wasOpen = false))
        assertEquals(false, SheetMath.settlesOpen(0.97f, -2f, wasOpen = true))
    }

    @Test fun yavasHareketteGeldigiYeriKorur() {
        // Biraz itip bırakınca açılmaz, biraz çekip bırakınca kapanmaz
        assertEquals(false, SheetMath.settlesOpen(0.10f, 0f, wasOpen = false))
        assertEquals(true, SheetMath.settlesOpen(0.90f, 0f, wasOpen = true))
        // Belirgin bir hareket kabul edilir
        assertEquals(true, SheetMath.settlesOpen(0.30f, 0f, wasOpen = false))
        assertEquals(false, SheetMath.settlesOpen(0.70f, 0f, wasOpen = true))
    }

    @Test fun panelAsagiCekilinceKapanir() {
        assertEquals(true, SheetMath.dismisses(400f, 1000f, 0f))
        assertEquals(false, SheetMath.dismisses(100f, 1000f, 0f))
        assertEquals(true, SheetMath.dismisses(60f, 1000f, 2_000f))
        assertEquals(false, SheetMath.dismisses(600f, 1000f, -1_500f))
        assertEquals(false, SheetMath.dismisses(10f, 0f, 5_000f))
    }

    @Test
    fun `kaydirma esikten sonra agirlasir ve sola gitmez`() {
        assertEquals(50f, SheetMath.rubber(40f, 10f, 100f), 0.001f)
        assertEquals(122.5f, SheetMath.rubber(120f, 10f, 100f), 0.001f)
        assertEquals(110f, SheetMath.rubber(120f, -10f, 100f), 0.001f)
        assertEquals(0f, SheetMath.rubber(5f, -30f, 100f), 0.001f)
    }
}
