package com.alideniz.adtmusic

import com.alideniz.adtmusic.ui.screens.SETTINGS_INDEX
import com.alideniz.adtmusic.ui.components.queryWords
import com.alideniz.adtmusic.ui.screens.searchSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** "Ayarlarda ara" her ayarı bulabilmeli: ekrana eklenen yeni bir satır dizinde unutulursa bu sınama düşer. */
class SettingsIndexTest {
    // Yalnızca belli bir oynatıcıda ya da durumda görünenler: aranınca açılan sayfada olmayabilirler
    private val muaf = setOf(
        "Plak hızı", "Plak çalar zemini", "Kaset rengi", "Arka plan bulanıklığı",
        "Neon rengi", "Kasa rengi", "Zemin rengi", "Yoğunluk",
        "Pil kısıtlamasını kaldır", "Duran bildirimi gizle", "Kapalıyken de anında", "İlerleme çubuğu", "Sıradaki şarkıyı göster",
        // Dizinde daha açık bir adla duranlar
        "Kapak", "Animasyon",
        // Yöneticiye özel satırlar; arama yaparken de üstte hep görünür.
        "Uygulamanın kullanımı", "Profil rozetleri",
    )

    @Test fun herAyarAranabilir() {
        val kaynak = File("src/main/java/com/alideniz/adtmusic/ui/screens/SettingsScreens.kt").readText()
        val satirlar = Regex("(?:SwitchRow|NavRow|Choice|SliderRow)\\(\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(kaynak).map { it.groupValues[1] }.toSet()
        assertTrue(satirlar.size > 60)
        val dizin = SETTINGS_INDEX.map { it.second }.toSet()
        val eksik = satirlar.filter { it !in dizin && it !in muaf }
        assertTrue("Dizinde olmayan ayarlar: $eksik", eksik.isEmpty())
    }

    @Test fun aramaOnceBasligaBakar() {
        assertEquals(listOf("Wi-Fi'da ses kalitesi", "Mobil veride ses kalitesi"), searchSettings(queryWords("kalite")).map { it.second })
        assertTrue(searchSettings(queryWords("KÖŞE")).any { it.second == "Köşeler" })
        assertTrue(searchSettings(queryWords("zzzz")).isEmpty())
        assertTrue(searchSettings(emptyList()).isEmpty())
    }
}
