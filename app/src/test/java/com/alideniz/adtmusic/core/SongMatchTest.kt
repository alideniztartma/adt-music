package com.alideniz.adtmusic.core

import com.alideniz.adtmusic.core.SongMatch.Wanted
import com.alideniz.adtmusic.ui.components.foldForSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongMatchTest {
    private fun pick(want: Wanted, vararg list: Wanted) = SongMatch.best(want, list.toList(), ::foldForSearch) { it }

    @Test fun dogruSurumuSecer() {
        val want = Wanted("Yalnızlık Senfonisi", "Sezen Aksu", 270)
        val asil = Wanted("Yalnızlık Senfonisi", "Sezen Aksu", 271)
        assertEquals(asil, pick(want, Wanted("Yalnızlık Senfonisi (Karaoke)", "Karaoke Evi", 268), Wanted("Yalnızlık Senfonisi (Canlı)", "Sezen Aksu", 340), asil))
    }

    @Test fun aranansaCanliSurumKalir() {
        val canli = Wanted("Dolunay (Canlı)", "Lale Sokağı", 300)
        assertEquals(canli, pick(Wanted("Dolunay - Canlı", "Lale Sokağı", 301), Wanted("Dolunay", "Lale Sokağı", 200), canli))
    }

    @Test fun buyukKucukHarfVeAksan() {
        val c = Wanted("IŞIKLAR SÖNÜNCE", "ŞEHİR UYKUSU", 201)
        assertEquals(c, pick(Wanted("Işıklar Sönünce", "Şehir Uykusu", 200), c))
    }

    @Test fun benzemeyeniEklemez() {
        assertNull(pick(Wanted("Gece Vapuru", "Lale Sokağı", 150), Wanted("Bambaşka Bir Şey", "Lale Sokağı", 150)))
        assertNull(pick(Wanted("Gece", "Lale Sokağı", 150), Wanted("Gece", "Başka Biri", 400)))
        assertNull(pick(Wanted("Gece Vapuru", "Lale Sokağı", 150)))
    }

    @Test fun sureBilinmezseSanatciyaBakar() {
        val dogru = Wanted("Duman", "Peron Dokuz")
        assertEquals(dogru, pick(Wanted("Duman", "Peron Dokuz, Konuk"), Wanted("Duman", "Öteki"), dogru))
    }
}
