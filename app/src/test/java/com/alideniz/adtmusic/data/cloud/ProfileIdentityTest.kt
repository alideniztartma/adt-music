package com.alideniz.adtmusic.data.cloud

import org.junit.Assert.*
import org.junit.Test

class ProfileIdentityTest {
    @Test fun ordinaryUserHasNoRoleOrTick() {
        assertEquals(ProfileIdentity(), ProfileIdentity.fromCloud(null, null))
    }
    @Test fun trustedRoleOnlyFromAdminDocument() {
        assertEquals("Yönetici", ProfileIdentity.fromCloud(emptyMap(), null).role)
        assertEquals("Uygulama sahibi", ProfileIdentity.fromCloud(mapOf("role" to "owner"), null).role)
        assertNull(ProfileIdentity.fromCloud(null, mapOf("role" to "owner", "verified" to true)).role)
    }
    @Test fun customTitleAndTickIndependent() {
        val badge = ProfileIdentity.fromCloud(null, mapOf("verified" to true, "title" to "Ruh eşim"))
        assertTrue(badge.verified)
        assertEquals("Ruh eşim", badge.title)
        assertFalse(ProfileIdentity.fromCloud(null, mapOf("title" to "Müzik dostu")).verified)
    }
    @Test fun titleSanitizesInvisibleControlsAndCapsLength() {
        assertEquals("Merhaba", ProfileIdentity.cleanTitle(" Mer\u202Ehaba\n "))
        assertEquals(32, ProfileIdentity.cleanTitle("a".repeat(200)).length)
    }
}
