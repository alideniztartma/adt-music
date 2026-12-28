package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogIdentityTest {
    @Test fun sanatciKismiEslesmeOlmaz() {
        assertTrue(CatalogIdentity.sameArtist("IŞIK - Topic", "Işık"))
        assertTrue(CatalogIdentity.sameArtist("Şehir UykusuVEVO", "Sehir Uykusu"))
        assertFalse(CatalogIdentity.sameArtist("Can", "Candan"))
        assertFalse(CatalogIdentity.creditedArtist("Candan", "Can"))
        assertFalse(CatalogIdentity.creditedArtist("", "Can"))
        assertTrue(CatalogIdentity.creditedArtist("Biri, Can", "Can"))
        assertTrue(CatalogIdentity.creditedArtist("Biri feat. Can", "Can"))
        assertTrue(CatalogIdentity.sameArtist("Sokak & Gece", "Sokak & Gece"))
        assertFalse(CatalogIdentity.creditedArtist("Sokak & Gece", "Sokak"))
    }

    @Test fun baslikTiresiGercekIsimdeKalir() {
        assertEquals("Kırık - Saat", Lrc.cleanTitle("Kırık - Saat", "Örnek"))
        assertEquals("Kırık - Saat", Lrc.cleanTitle("Kırık - Saat"))
        assertEquals("Kırık Saat", Lrc.cleanTitle("Örnek - Kırık Saat - Remastered 2020", "Örnek"))
        assertEquals("Sokak & Gece", Lrc.cleanArtist("Sokak & Gece - Topic"))
        assertFalse(Lrc.metadataMatches("Gölge", "Can", "Gölge", "Candan"))
        assertFalse(Lrc.metadataMatches("Kırık Saat", "Can", "Tamirci", "Can"))
        assertTrue(Lrc.metadataMatches("Işıklar (Official Video)", "Şehir - Topic", "IŞIKLAR", "Sehir"))
        assertTrue(Lrc.metadataMatches("Gölge", "Can, Biri", "Gölge", "Can"))
    }

    @Test fun ayniSureFarkliKayitAyniSenkronDegil() {
        assertFalse(Lrc.sameRecordingVersion("Geceler (Canlı)", "Geceler"))
        assertFalse(Lrc.sameRecordingVersion("Geceler - Slowed", "Geceler - Sped Up"))
        assertTrue(Lrc.sameRecordingVersion("Geceler (Canlı)", "Geceler - Live"))
        assertTrue(Lrc.sameRecordingVersion("Geceler (Official Video)", "Geceler"))
        assertEquals(0 to false, Lrc.choose(-1, listOf(Lrc.Candidate(200.0, true, true))))
        assertNull(Lrc.choose(200, listOf(Lrc.Candidate(-1.0, true, false))))
    }
}
