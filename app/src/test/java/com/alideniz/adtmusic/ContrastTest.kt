package com.alideniz.adtmusic

import androidx.compose.ui.graphics.Color
import com.alideniz.adtmusic.ui.theme.contrast
import com.alideniz.adtmusic.ui.theme.readableOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    private val koyu = Color(0xFF1B1B1B)
    private val acik = Color(0xFFF4F2EE)
    private val renkler = listOf(0xFF2255CC, 0xFFFF5A1F, 0xFFE8D21D, 0xFF1DB954, 0xFF7A1DE8, 0xFF8A1020, 0xFF1DE8D8).map { Color(it) }

    @Test fun herKapakRengiOkunur() = renkler.forEach {
        assertTrue("koyuda $it", contrast(it.readableOn(koyu, 4.5f), koyu) >= 4.5f)
        assertTrue("açıkta $it", contrast(it.readableOn(acik, 3.2f), acik) >= 3.2f)
    }

    @Test fun zatenOkunanRengeDokunmaz() = assertEquals(Color(0xFF1DB954), Color(0xFF1DB954).readableOn(koyu, 4.5f))
}
