package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcTest {
    @Test fun temelSatirlar() {
        val l = Lrc.parse("[ar:Biri]\n[00:12.50]Merhaba\n[00:05]Önce\n[01:02.345] Son \n\nmetin")
        assertEquals(listOf(5_000L, 12_500L, 62_345L), l.map { it.timeMs })
        assertEquals(listOf("Önce", "Merhaba", "Son"), l.map { it.text })
    }

    @Test fun birSatirdaCokZaman() {
        val l = Lrc.parse("[00:10.0][00:40.00]Nakarat")
        assertEquals(listOf(10_000L, 40_000L), l.map { it.timeMs })
        assertEquals("Nakarat", l[1].text)
    }

    @Test fun kaydirmaVeKelimeZamanlari() {
        val l = Lrc.parse("[offset:+500]\n[00:10.00]<00:10.00>Bir <00:10.50>iki\n[00:00.20]baş")
        assertEquals(listOf(0L, 9_500L), l.map { it.timeMs })
        assertEquals("Bir iki", l[1].text)
    }

    @Test fun kelimeZamanlariSaklanir() {
        val l = Lrc.parse("[offset:+500]\n[00:10.00]<00:10.00>Bir <00:10.50>iki  <00:11.20>üç<00:12.00>").single()
        assertEquals("Bir iki üç", l.text)
        assertEquals(listOf(Lrc.Word(0, 9_500), Lrc.Word(4, 10_000), Lrc.Word(8, 10_700), Lrc.Word(10, 11_500)), l.words)
        // Tekrarlanan satırda zamanlar o söylenişe kayar
        val r = Lrc.parse("[00:10.00][00:40.00]<00:10.00>Bir <00:10.50>iki")
        assertEquals(listOf(40_000L, 40_500L), r[1].words.map { it.timeMs })
        // Zamanı geri giden bozuk kelimeler kullanılmaz, satır yine görünür
        val bad = Lrc.parse("[00:10.00]<00:12.00>Bir <00:10.50>iki").single()
        assertEquals("Bir iki", bad.text)
        assertEquals(emptyList<Lrc.Word>(), bad.words)
        assertEquals(emptyList<Lrc.Word>(), Lrc.parse("[00:10.00]Bir iki").single().words)
    }

    @Test fun calgiAralari() {
        val l = Lrc.withBreaks(Lrc.parse("[00:20.00]Bir iki\n[00:24.00]üç dört\n[00:50.00]beş\n[00:58.00]son"))
        assertEquals(listOf("", "Bir iki", "üç dört", "", "beş", "son"), l.map { it.text })
        assertEquals(0L, l[0].timeMs)
        assertEquals(26_970L, l[3].timeMs) // üç dört: 1,97 sn söylenir, 1 sn pay
        assertEquals(l.map { it.timeMs }.sorted(), l.map { it.timeMs })
        // Yazan zaten boş satır koyduysa ya da giriş kısaysa eklenmez
        val own = Lrc.parse("[00:03.00]Bir\n[00:06.00]\n[00:40.00]iki")
        assertEquals(own, Lrc.withBreaks(own))
        // Kelime zamanı varsa ara, son kelimeden sonra başlar
        val w = Lrc.withBreaks(Lrc.parse("[00:01.00]<00:01.00>Uzun <00:09.00>nota<00:12.00>\n[00:30.00]son"))
        assertEquals(12_000L, w[1].timeMs)
        assertEquals(emptyList<Lrc.Line>(), Lrc.withBreaks(emptyList()))
    }

    @Test fun elleKaydirma() {
        val lrc = "[ar:Biri]\n[00:10.00]bir\n[00:20.00]iki"
        val early = Lrc.withOffset(lrc, 1500)
        assertEquals(1500, Lrc.offsetOf(early))
        assertEquals(listOf(8_500L, 18_500L), Lrc.parse(early).map { it.timeMs })
        // Üst üste kaydırınca etiket çoğalmaz, sıfırlayınca ilk hâline döner
        val late = Lrc.withOffset(early, -500)
        assertEquals(1, Regex("offset").findAll(late).count())
        assertEquals(listOf(10_500L, 20_500L), Lrc.parse(late).map { it.timeMs })
        assertEquals(lrc, Lrc.withOffset(late, 0))
        // Dosyanın kendi kaydırması da sayılır
        assertEquals(700, Lrc.offsetOf("[offset: +700]\n[00:01.00]a"))
    }

    @Test fun oAnkiSatir() {
        val t = longArrayOf(1000, 2000, 2000, 5000)
        assertEquals(-1, Lrc.indexAt(t, 999))
        assertEquals(0, Lrc.indexAt(t, 1000))
        assertEquals(2, Lrc.indexAt(t, 2000))
        assertEquals(3, Lrc.indexAt(t, 99_000))
        assertEquals(-1, Lrc.indexAt(longArrayOf(), 5))
    }

    @Test fun satirSuresi() {
        assertEquals(2_000L, Lrc.singMs("Bir satır söz burada", 2_000))
        assertEquals(1_640L, Lrc.singMs("Haydi", 1_640))
        assertEquals(1_750L, Lrc.singMs("Haydi", 20_000)) // araya çalgı girmiş
        assertEquals(1L, Lrc.singMs("", 0))
    }

    @Test fun baslikTemizleme() {
        assertEquals("Dudu", Lrc.cleanTitle("Tarkan - Dudu (Official Video)", "Tarkan"))
        assertEquals("Bohemian Rhapsody", Lrc.cleanTitle("Bohemian Rhapsody - Remastered 2011", "Queen"))
        assertEquals("Hotel California", Lrc.cleanTitle("Hotel California - 2013 Remaster", "Eagles"))
        assertEquals("Kuzu Kuzu", Lrc.cleanTitle("Kuzu Kuzu - Tarkan", "Tarkan"))
        assertEquals("Geceler", Lrc.cleanTitle("Geceler (feat. Murda)", "Ezhel"))
        assertEquals("Aya", Lrc.cleanTitle("Aya ft. Biri", "Murda"))
        // Parantez şarkı adının parçasıysa kalır
        assertEquals("Aşk (Bir Hayal)", Lrc.cleanTitle("Aşk (Bir Hayal)", "X"))
        assertEquals("Editör", Lrc.cleanTitle("Biri - Editör", "Biri"))
        assertEquals("(Live)", Lrc.cleanTitle("(Live)", "X"))
    }

    @Test fun suresiUymayanSenkronSozKullanilmaz() {
        val c = listOf(
            Lrc.Candidate(300.0, hasSynced = true, hasPlain = true),
            Lrc.Candidate(214.0, hasSynced = true, hasPlain = false),
            Lrc.Candidate(210.0, hasSynced = false, hasPlain = true),
        )
        assertEquals(1 to true, Lrc.choose(212, c))
        // Yakın sürüm yoksa düz metin olarak göster
        assertEquals(0 to false, Lrc.choose(212, c.take(1)))
        assertNull(Lrc.choose(212, listOf(Lrc.Candidate(300.0, hasSynced = true, hasPlain = false))))
        assertNull(Lrc.choose(212, emptyList()))
    }
}
