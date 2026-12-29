package com.alideniz.adtmusic.device

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alideniz.adtmusic.data.Settings
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** 2.12: anında bildirim açık gelir; daha önce elle kapatanda kapalı kalır. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class InstantDefaultTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = context.getSharedPreferences("adt_settings", Context.MODE_PRIVATE)

    @Test fun hicDokunmayandaAcikGelirDuranBildirimsiz() {
        prefs.edit().clear().putString("theme", "dark").commit()
        assertTrue(Settings(context).instantAlways.value)
        assertFalse(Settings(context).instantService.value)
    }

    @Test fun eskidenAcandaSurekliBaglantiSurer() {
        prefs.edit().clear().putBoolean("instant_always", true).commit()
        assertTrue(Settings(context).instantService.value)
        Settings(context).instantService.set(false)
        assertFalse(Settings(context).instantService.value) // sonradan kapatınca geri açılmaz
    }

    @Test fun ayariKapatipAcmakSurekliBaglantiyiAcmaz() {
        prefs.edit().clear().commit()
        Settings(context).instantAlways.run { set(false); set(true) }
        assertFalse(Settings(context).instantService.value)
    }

    @Test fun kapatandaKapaliKalir() {
        prefs.edit().clear().putBoolean("instant_always", false).commit() // eski sürümde aç-kapa yapanın kaydı
        assertFalse(Settings(context).instantAlways.value)
    }

    @Test fun kapatincaKalicidirVeEskiYedekDegistirmez() {
        prefs.edit().clear().commit()
        val s = Settings(context)
        s.instantAlways.set(false)
        assertFalse(Settings(context).instantAlways.value)
        s.instantAlways.set(true)
        s.restore(JSONObject().put("instant_always", false))
        assertTrue(s.instantAlways.value)
    }
}
