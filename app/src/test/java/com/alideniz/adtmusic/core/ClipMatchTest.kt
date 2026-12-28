package com.alideniz.adtmusic.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Aşağıdaki arama sonuçları YouTube Music'in gerçek yanıtlarından alındı (28 Aralık 2026). */
class ClipMatchTest {

    private data class Real(val title: String, val artist: String, val sec: Int, val found: List<ClipCandidate>)

    private fun c(id: String, title: String, artist: String, sec: Int, official: Boolean) = ClipCandidate(id, title, artist, sec, official)

    private val real = listOf(
        Real("Antidepresan", "Mert Demir ve Mabel Matiz", 241, listOf(
            c("i6CSvLvSNZ4", "Antidepresan", "Mert Demir ve Mabel Matiz", 241, true),
            c("8vHqe9JA1k0", "Ya Bu İşler Ne", "Mabel Matiz", 236, true),
            c("5nZG45hM1Hc", "A Canım", "Mabel Matiz", 271, true),
            c("aX3sAzDImcQ", "Mabel Matiz feat. Mert Demir - Antidepresan (lyrics)", "Üzgün Olduğunda Gel", 241, false),
            c("OzUTsCDdNi8", "Mert Demir & Mabel Matiz | Antidepresan (Speed Up Version)", "Red Quenn 🔥", 183, false),
            c("yEzycr-Ukmo", "Sarışın", "Mabel Matiz", 306, true),
            c("Drg7slx_xG0", "Mert Demir feat. Mabel Matiz - Antidepresan (sözleri)", "Mustafa Yılmaz", 241, false),
            c("aH0zI8zfAQk", "Mert Demir feat. Mabel Matiz - Antidepresan [Slow+Reverb]", "Hissizkalbimiz", 283, false),
            c("5DNQ2Sga40A", "Mabel Matiz & Mert Demir - Antidepresan (sözleri/lyrics)", "editxlyrics", 241, false),
            c("m3w-3hdzcEc", "Mabel Matiz & Mor Ve Ötesi - Antidepresan vs Bir Derdim Var (Eray Topaloğlu VIP Mix)", "Eray Topaloğlu", 237, false),
        )),
        Real("Gülümse", "Sezen Aksu", 304, listOf(
            c("qgfLk8Uksxo", "Gülümse", "Sezen Aksu", 300, true),
            c("H7mxXm0Avts", "Sezen Aksu - Kaybolan Yıllar (Official Audio)", "Sezen Aksu", 188, true),
            c("ygotTM_4x-g", "Küçüğüm", "Sezen Aksu", 232, true),
            c("wFCuNrSorTg", "MEG - 2 YABANCIYIZ ( BEAT ) ORJİNAL DUYGUSAL FON MÜZİĞİ ( SEZEN AKSU - GÜLÜMSE )", "FikretEray", 248, false),
            c("J89o1ousqZ8", "Sezen Aksu - Sen Ağlama (1995)", "TRT Dinle", 286, false),
            c("MjxRx7KeXP0", "Sezen Aksu - Ben Annemi İsterim (1995)", "TRT Dinle", 124, false),
            c("-FN7DXIoTPA", "Sezen Aksu - Tutsak (Official Audio)", "Sezen Aksu", 389, true),
            c("3jFjGnoJEqE", "sezen aksu - #gülümse #keşfetbeniöneçıkar", "Sinan örs", 112, false),
            c("nQXHwuQdArM", "Sezen Aksu - Sen Ağlama (Official Audio)", "Sezen Aksu", 347, true),
            c("LkBJja_QdWc", "Sezen Aksu - Hoş Geldin (Lyrics | Şarkı Sözleri)", "Sezen Aksu", 291, true),
        )),
        Real("Blinding Lights", "The Weeknd", 202, listOf(
            c("VxikmfreAec", "The Weeknd - Blinding Lights (live at SoFi Stadium, After Hours Til Dawn Tour)", "ATMDaidai", 255, false),
            c("QSBqYANYXyw", "The Weeknd - Blinding Lights - Vintage Dance Choreography", "Avixi", 239, false),
            c("iDVKMdnvgl8", "the weeknd - blinding lights (slowed + reverb)", "PLAYYYPRETEND", 232, false),
            c("ozSQPSnQOSQ", "The Weeknd \"Blinding Lights\" (Music Video)", "Pop Stars Inc.", 204, false),
            c("gA6t10NbDns", "The Weeknd - Blinding Lights (Lyrics)", "The Vibe Guide", 203, false),
            c("ilQgU-0v_-w", "The Weeknd - Blinding Lights Original Extended Mix", "Marcy2200", 394, false),
            c("ythtxVZcoQM", "The Weekend - Blinding Lights - live 2021 Super Bowl LV halftime Show", "MANCHESTER “kk” LIVE CONCERTS", 245, false),
            c("PTwC-iQHnfk", "The Weeknd  - Blinding Lights (Dance Music Video)", "SweetArtist", 204, false),
            c("AWGoEqoZsDY", "The Weeknd - Blinding Lights Extended 20 Minute Loop", "PushaMusik", 1170, false),
            c("JaOgQQKG_Ls", "Blinding Lights by The Weeknd", "ButenkoDV", 205, false),
        )),
        Real("Geceler", "Ezhel", 223, listOf(
            c("Mh7ZJ00Gf9o", "Nerdesin", "Ezhel", 177, true),
            c("XokJGO8ALVs", "Geceler", "Ezhel", 224, true),
            c("hvsZfRfrJNo", "Ezhel - Margiela (Official Music Video)", "Ezhel", 205, true),
            c("tiEt1qkaaGA", "Bi Sonraki Hayatımda Gel", "Murda ve Ezhel", 169, true),
            c("c2rd0EHT-TI", "Küvet", "Ezhel", 301, true),
            c("fYUA2kiNOGE", "Pavyon - Ezhel & DJ Artz (Official Video)", "Yeşil Oda Yapım", 245, false),
            c("AjTwYKWj54o", "Ezhel - Geceler (Official Video) 2018", "FİT MÜZiK", 242, false),
            c("hsAu3TAs5yo", "Allah’ından Bul (Live | ROUNDS | Vevo)", "Ezhel", 189, true),
            c("yJwhSKRxOOE", "Nefret", "Ezhel", 193, true),
            c("6i0I-WWpWdc", "Wir sind Kral", "Ufo361 ve Ezhel", 162, true),
        )),
        Real("Pişman Değilim", "Semicenk, Doğu Swag ve Büken", 143, listOf(
            c("gVfkzZSpmNc", "Pişman Değilim", "Doğu Swag, Büken ve Semicenk", 144, true),
            c("51Vn6pnLgBc", "Unutmak Öyle Kolay Mı Sandın", "Semicenk", 145, true),
            c("Q3cj3lVCxr0", "Yana Yana", "Semicenk ve Reynmen", 166, true),
            c("FExwAGi1Qfg", "​\"Semicenk - Pişman Değilim (Sözleri Değiştirilmiş / Official Audio)\"#semicenk#pişmandeğilim", "Vexa", 147, false),
            c("CKThDnCf2C8", "Geri Dönemedim", "Semicenk", 140, true),
            c("neFfixTy3Hs", "Küle Dönmüşsün", "Eva Records", 143, false),
            c("yv74X1CpUU4", "Semicenk & Doğu Swag - Pişman Değilim (Lyrics)", "Rüzgar Müzik", 144, false),
            c("pRh9lnihoEc", "Sabrettim", "Eva Records", 185, false),
            c("3QTAiA8x0Iw", "Bir Anda Düşüverdim", "Doğu Swag ve Semicenk", 135, true),
            c("MRkra0nVkYk", "Masal Gibi", "Semicenk", 164, true),
        )),
        Real("Hello", "Adele", 296, listOf(
            c("YQHsXMglC9A", "Hello (Official Music Video)", "Adele", 367, true),
            c("6if98PUSZsc", "Adele - Hello (Tradução/Legendado) (Live One Night Only)", "M.T.V Traduções", 307, false),
            c("9REXjlRW21U", "Adele - Hello (Tradução) (Legendado) (Clipe Oficial)", "Max Legendas", 299, false),
            c("5GQnC6UUsZw", "Adele - Hello (Cover by Taka from ONE OK ROCK)", "ONE OK ROCK", 300, true),
            c("tsGPu-APifY", "Adele - Hello (Sub español/Lyrics) Video Extended Compiliation", "adtrain", 356, false),
            c("h7NBamHcX58", "Adele - Hello[영어자막/한글번역]", "워리어스 디스코", 295, false),
            c("KYagnUEoRAI", "Marshmello ft  Adele   Hello Official Music Video", "Tawy ED music", 235, false),
            c("jun4rWJ_L6I", "Adele - Hello JOE Thomas Cover", "THE REAL JOE THOMAS", 293, false),
            c("TofVHNce9Hg", "Alaine - Hello (Adele Reggae Cover)", "Alaine", 291, true),
            c("mHONNcZbwDY", "Hello (Official Music Video)", "Lionel Richie", 327, true),
        )),
        Real("Yellow", "Coldplay", 267, listOf(
            c("3Kg4geYCEjo", "Coldplay - Yellow (Live In São Paulo 2018) [4K Upscale]", "MoonButera", 309, false),
            c("ggETRj2IFLk", "Coldplay - Yellow (Lyrics)", "Sunrise Sounds", 267, false),
            c("jKDQ9ppuBQg", "Yellow", "Chase Eagleson", 331, true),
            c("lGvens7KkJE", "Coldplay Make Their US TV Debut with \"Yellow\" Live on 2/16/2001 | Late Night with Conan O’Brien", "Conan O'Brien", 296, false),
            c("yKNxeF4KMsY", "Yellow", "Coldplay", 273, true),
            c("y4e28uNVdFQ", "Coldplay  - Yellow [Bass cover] (+Tab)", "BassBlur", 272, false),
            c("ZTnAq0rHd6g", "Coldplay - Yellow (acoustic) Live @ BBC '08 [HD]", "GoncaloCMota", 206, false),
            c("Y_P_OujWzas", "COLDPLAY YELLOW (LIVE) PHILIPPINE ARENA", "Rian Nepomuceno", 316, false),
            c("QWm8ua9Ykuo", "Coldplay - Yellow (IMY2 Cover)", "IMY2", 276, true),
            c("Iu4k7b-YgNw", "Yellow", "Boyce Avenue", 265, true),
        )),
        Real("Dum Tek Tek", "Hadise", 182, listOf(
            c("-EECPBPhILQ", "أغنية Hadise ( Düm tek tek ) مترجمة", "Little Fairy", 183, false),
            c("enaJl-ILH6M", "Hadise - Düm Tek Tek (Eurovision)", "House Music", 177, false),
            c("TzKgojZqO5Y", "Hadise - Düm Tek Tek - Türkiye 🇹🇷 - Grand Final - Eurovision 2009", "Eurovision Song Contest", 192, false),
            c("tJURVrHy1C8", "Düm Tek Tek (Akustik)", "Hadise", 182, true),
            c("ahUI0Q8hcoY", "Hadise - Düm Tek Tek (Düm Tek Tek)", "Pasaj Müzik", 184, false),
            c("KXiUKET5jo4", "Hadise Düm Tek Tek - Oryantal Mix New Version", "QuRNaZ35", 183, false),
            c("vGRWbIdA6tg", "Düm tek #2026 #modernromance #müzik", "Cemaali Official", 170, false),
            c("DJtwjkvq69U", "#hadise #dümtektek  Hadise/Düm Tek Tek Türkçe okunuşu", "{ Klip Dükkanı }", 188, false),
            c("kDcupVnZHhU", "Hadise - Düm Tek Tek | Turkish Bass Boosted", "Turkish Bass", 184, false),
            c("HhSW0E0TP84", "KORG PA800 ÖMER TAŞÇI HADİSE DÜM TEK TEK 2027", "Ömer Taşçı", 216, false),
        )),
        Real("Galiba (Orijinal Rap Versiyon)", "Sagopa Kajmer", 301, listOf(
            c("8dzV0B3iCsM", "Galiba (Orijinal Rap Versiyon)", "Sagopa Kajmer", 301, true),
            c("J6l9cbiqCNI", "Ahmak Islatan", "Sagopa Kajmer", 290, true),
            c("oCtYxlu1udg", "Bir Ateşe Attın Beni", "Kâmuran Akkor ve Sagopa Kajmer", 360, true),
            c("nOM35KrQnGE", "Geceler (feat. Mine Koşan)", "Sagopa Kajmer", 277, true),
            c("HKcnPJGK7HQ", "İyi Bilirim", "Kolera ve Sagopa Kajmer", 167, true),
            c("R96hqzLauaM", "Sagopa Kajmer - Baytar", "Mehmet Can Öntürk", 271, false),
            c("mDcSxdTHTb0", "Fondip - Galiba - Sagopa Kajmer Cover  (Official Audio)", "Fondip", 254, true),
            c("uM4bBrMSyJA", "SAGOPA KAJMER GALİBA #sagopakajmer  #sagopa", "Baraka Records", 181, false),
            c("01n1S9b7QUE", "SaGoPa KaJMeR--Baytar", "komikiz33", 273, false),
            c("On3TP54BYnE", "Tahtadan Sal", "Sagopa Kajmer ve Nun Sultan", 255, true),
        )),
        Real("Seni Dert Etmeler", "Madrigal", 189, listOf(
            c("h5oHhGlWKf0", "Seni Dert Etmeler", "Madrigal", 189, true),
            c("b9DqJ21oZNE", "Madrigal - Seni Dert Etmeler - Elektro Gitar Cover (Solo) (TAB AÇIKLAMADA) - Ozzy D Music", "Ozzy D Music", 107, false),
            c("N66JX-Y6ZEY", "Madrigal - Seni dert etmeler(speed up)", "nurwq", 155, false),
            c("QaKVnnwiB8U", "Madrigal - Seni Dert Etmeler (Karaoke)", "fatih thechosenone", 192, false),
            c("bw13kTTwzro", "Seni Dert Etmeler (Madrigal) | Gitar Solo", "Simge Kartal", 56, false),
            c("4GxcJ4E9qzs", "Seni Dert Etmeler - Madrigal (English lyrics/sözleri)", "Şarkı Deposu", 186, false),
            c("GdSZq74abX8", "ACAPELLA - SENİ DERT ETMELER", "Linemgil", 132, false),
            c("VCZ20Dm-Yko", "Madrigal - Seni Dert Etmeler Remix [Syquel]", "Syquel", 188, false),
            c("qtPD0FLPIVg", "madrigal - seni dert etmeler (slowed + reverb)", "Sirius", 257, false),
            c("kDdYjM76HiA", "Madrigal - Seni Dert Etmeler (3D + 8D Ses)", "3D Müzik", 189, false),
        )),
        Real("Uslanmıyor Bu", "Zeynep Bastık", 194, listOf(
            c("WFdLcr7oxEg", "Uslanmıyor Bu", "Zeynep Bastık", 194, true),
            c("dUKuoicdfqE", "Zeynep Bastık - Uslanmıyor Bu (Akustik)", "Umuttan Çocuklar", 176, false),
            c("gUnA_Wr2qDQ", "الاغنية التركية (Uslanmıyor Bu)لا يتأدب مترجمة-ZeynepBastık", "اغاني تركية", 190, false),
            c("p27ZisDo1q0", "Yağmurlar (Harbiye Canlı Performans) - Zeynep Bastık & Beyza Başak", "Zeynep Bastık", 346, true),
            c("kKxWP-Z6icE", "Doktor (Akustik) - Zeynep Bastık, @kenandogulu", "Zeynep Bastık", 217, true),
            c("oe4az_mrNRQ", "زينب باستيك - لا يتأدب Zeynep Bastık - Uslanmıyor bu مترجمة", "TURK._ Sarklar", 213, false),
            c("fqjAO7QYL8Y", "Asiye & Doruk Klip | Uslanmıyor Bu", "Esmaa", 204, false),
            c("KqGDlGoDiWM", "Zeynep Bastık Harbiye Konseri Sonunda Yoğun İstek Üzerine \"Uslanmıyor Bu\" İle Sahneye Geri Döndü", "Konserci ", 169, false),
            c("emba70-55ak", "Zeynep Bastık ~Uslanmıyor Bu~ (lyric edits)", "Cartexe", 25, false),
            c("yVeqoWeoukA", "مسلسل اخوتي اغنية الحلقة 79 مترجمة Kardeşlerim 79.Bölüm- Zeynep Bastık - Uslanmıyor Bu", "Abdallah Soydere", 196, false),
        )),
        Real("Nalan", "Emir Can İğrek", 200, listOf(
            c("NZ926mNdt1w", "Nalan", "Emir Can İğrek", 210, true),
            c("EOPTAfrzC9s", "Emir can iğrek: nalan", "song world", 210, false),
            c("cnW7D6SAZUg", "Tırnağın Kırılmasın", "Emir Can İğrek", 216, true),
            c("S0bV9Ag9UpI", "Tırnağın Kırılmasın", "Emir Can İğrek", 233, true),
            c("bWrvOvEjd-A", "Emir Can İğrek - Ali Cabbar | Harbiye 2023 (Live)", "Emir Can İğrek", 208, true),
            c("rcuTR6K1PQg", "Boylu Boyunca", "Emir Can İğrek", 238, true),
            c("Yl1nwwrYwwY", "Emir Can İğrek - Franco (Official Audio)", "Emir Can İğrek", 253, true),
            c("QLW5XBOWseI", "Emir Can İğrek - Nalan - 8D Müzik (Kulaklıkla Dinleyin)", "8D Müzik", 140, false),
            c("D-kEGod-m2s", "Emir Can İğrek   Nalan", "Bir gezginin penceresi", 207, false),
            c("JdJtEM-3bAw", "Emir Can İğrek - Nalan", "Alvin Music", 211, false),
        )),
        Real("Levitating", "Dua Lipa", 203, listOf(
            c("TUVcZfQe-Kw", "Levitating (feat. DaBaby)", "Dua Lipa", 231, true),
            c("Ay1pNMKjhyw", "Dua Lipa - Levitating (Bass Cover)", "deppwaswho", 202, false),
            c("R3iA0VVTcjA", "Levitating (Hindi Version) Cover - Dua Lipa | हवा में तैरना | Shah Rukh Khan", "WeWake", 202, false),
            c("IYoUGSmpNmA", "Dua Lipa - Levitating (Live from Radical Optimism Tour 2025, Hamburg, Germany)", "The Sedighis Concerts", 243, false),
            c("wXDxilEnTIc", "Dua Lipa - Levitating (Live On The Graham Norton Show)", "Dua Lipa Hungary", 203, false),
            c("oxAED_mM9pU", "Dua Lipa - Levitating 4K 60 CDMX (December 2, 2025 Live at Mexico City Estadio GNP)", "MR. EDGE", 249, false),
            c("mJzFj9wJtDM", "Levitating (Live From Mexico)", "Dua Lipa", 265, true),
            c("2TyZlTWu_PY", "Levitating de la Diosa @dualipa en Español!  #dualipa #levitating #sisster #cover", "Sisster", 62, false),
            c("yXcZcR9-bUo", "Dua Lipa - Levitating - Drum Cover by Kristina Rybalchenko", "Kristina Rybalchenko", 224, false),
            c("NWX68FGAelg", "Dua Lipa - Levitating FULL BODY DANCE WORKOUT", "MadFit", 203, false),
        )),
        Real("Senden Daha Güzel", "Duman", 262, listOf(
            c("S8tL9Zt2S88", "Duman - Senden Daha Güzel", "manasiyokbualemin", 242, false),
            c("He5uXx3o0Ug", "Duman - Senden daha güzel (slowed + lyric)", "lyricspr", 240, false),
            c("OW8cqsTuvLc", "Duman - Senden Daha Güzel | Elektro Gitar Cover #duman #sendendahagüzel", "Barış Uçar", 92, false),
            c("z02_1Ywcs28", "Senden Daha Güzel - Duman Volkswagen Arena 20.01.2023", "Cristina", 252, false),
            c("6YLAXm4fQSI", "Muhteşem bir ekip ve Senden Daha Güzel şarkısı! (Beyaz Show Canlı Performans)", "Beyaz Show", 227, false),
            c("RpXNq7cdUlY", "|DUMAN| senden daha güzel / slowed+reverb", "caitlin", 291, false),
            c("Khc8VzGoTxs", "Duman Senden Daha Güzel (Emre Bozkurt Mashup) #2025", "DJ EMRE BOZKURT(R)", 61, false),
            c("EkCSfyDoirQ", "Duman - Senden Daha Güzel (Akustik Cover)", "yusa95", 103, false),
            c("Gzf2FE4hkNs", "Duman - Senden Daha Güzel (Hermanbey Cover / Yorumu)", "Efsane Türk Müzik", 149, false),
            c("Zer9l5LurYA", "Duman - Senden Daha Güzel (8D SES)", "Türkçe 8D Müzik", 239, false),
        )),
        Real("Kuzu Kuzu", "Tarkan", 233, listOf(
            c("NAHRpEqgcL4", "Kuzu Kuzu Orijinal Versiyon", "Tarkan", 242, true),
            c("_GOZDXq7I-I", "Yolla", "Tarkan", 286, true),
            c("cpp69ghR1IM", "Sımarık", "Tarkan", 192, true),
            c("pQckOWTYhRk", "Tarkan - En İyi Şarkıları #1", "Eren AKER", 1493, false),
            c("6Lyy9WnHShU", "Tarkan - Kuzu Kuzu (Ozinga Mix)", "İSTANBUL PLAK", 524, false),
            c("NoV-_VupGHU", "Beni Çok Sev", "Tarkan", 258, true),
            c("-CxauCeQ_SQ", "Kış Güneşi", "Tarkan", 216, true),
            c("OckgyTIOgfE", "Tarkan - Kuzu Kuzu (Jeffrey Beyo Remix)", "Turkish Remixes Project", 222, false),
            c("cS3MdjWx9u4", "Tarkan in Hulya Avsar show-Kuzu Kuzu", "Tarkan LATurk", 231, false),
            c("7xAliVRRBU4", "Tarkan & Cem Yılmaz - Kuzu Kuzu Live @vwarena Concert ( Konser Canlı ) #tarkan #cemyılmaz", "ClipWolf", 305, false),
        )),
        Real("Bir Kadın Çizeceksin", "maNga", 231, listOf(
            c("M-rZ3602Lm8", "Bir Kadin Çizeceksin", "maNga", 241, true),
            c("QVqGhUXleZo", "Ferman Akgül - Rüzgarı Seveceksin - Film Şarkısı | Aslan Hürkuş Kayıp Elmas", "Aslan", 170, false),
            c("sFLc0N4RthU", "Manga -Bir kadın çizeceksin (Dbz Version)", "evrenfatihi", 238, false),
            c("aSeSrPw73zU", "Manga / Dursun Zaman (Lyrics)", "White Hopes", 250, false),
            c("LBP4tL9PchU", "Yalan", "maNga", 339, true),
            c("C_PO4p23-T0", "Pembe Mezarlık ( Model ) Bir Kadın Çizeceksin (Manga) One (Metallica) İngilizce Türkçe Mashup Cover", "Gorukle Com", 288, false),
            c("azKr-Zh1zFs", "Bir Kadın Çizeceksin - Manga (English Translation, Lyrics.) Turkish Song", "The STRQ", 241, false),
            c("q9xiW57_yeA", "Manga-Bir Kadın Çizeceksin (Meriç S remix)", "Meriç Soydemir", 237, false),
            c("qMCBpoFEN4k", "BİR KADIN ÇİZECEKSİN--(Kolay Nota)--E--:Guitar,Keyboard,Flute,Violin,Melodica,Ukulele,Recorder.", "2 Kas 2022", 0, false),
            c("Jql0ik6iAkM", "maNga - Dursun Zaman [Lyrics-Sözleri]", "camilenn", 246, false),
        )),
        Real("bad guy", "Billie Eilish", 194, listOf(
            c("xpRxgwO00Kg", "Billie Eilish - Bad Guy", "Ladex Online", 195, false),
            c("9Wb-oJ6WVy0", "Billie Eilish - bad guy (PatrickReza Remix)", "CloudKid", 182, false),
            c("KRntP-q_R9s", "bad guy", "Billie Eilish", 193, true),
            c("2pnXjQCegVc", "bad guy", "Billie Eilish", 195, true),
            c("O0OSM9iFEo0", "Bad Guy - Billie Eilish - Drum Cover Ft. Coop3rdrumm3r", "Kristina Schiano", 212, false),
            c("JHVAsBmb2BI", "Billie Eilish, Justin Bieber - bad guy (Lyrics)", "SyrebralVibes", 198, false),
            c("4-TbQnONe_w", "Billie Eilish - bad guy (Lyrics)", "7clouds", 195, false),
            c("-cCXOUSxFPI", "Billie Eilish - Bad Guy - EASY Piano Tutorial", "Sheet Music Boss", 161, false),
            c("Xkwq2rGnJaE", "Billie Eilish - bad guy (Lyrics) #shorts #music", "bemu Pop", 61, false),
            c("4yUlCO_l4pQ", "Billie Eilish - bad guy (CARTOON PARODY)", "PopToons", 183, false),
        )),
        Real("Bohemian Rhapsody", "Queen", 355, listOf(
            c("fJ9rUzIMcZQ", "Bohemian Rhapsody", "Queen", 360, true),
            c("mPbclTnMLlc", "Queen - Bohemian Rhapsody (Freddie Mercury).", "rigel2011", 332, false),
            c("AlmHSUirAOs", "Queen — Bohemian Rhapsody (Sub. Español / Lyrics)", "Richie Lyrics", 358, false),
            c("EUtB6u2VVkE", "Queen - Bohemian Rhapsody Live ( LIVE AID 13.07.1985)", "OLD TAPES", 138, false),
            c("nV4wFBijcwQ", "Bohemian Rhapsody", "Gamazda", 379, true),
            c("JAUZcr3uJDc", "Queen - Bohemian Rhapsody - Live In Earls Court 1977 (Remastered 1080p)", "Queen Enhanced Music Videos", 307, false),
            c("p3K5DAWIDEc", "Bohemian Rhapsody (Queen)", "Rousseau", 383, true),
            c("vbvyNnw8Qjg", "Bohemian Rhapsody (Live)", "Queen", 165, true),
            c("786i989KEvk", "Bohemian Rhapsody - Queen played by 1000 musicians | Rockin'1000", "Rockin'1000", 450, false),
            c("vI_dKmVya-Y", "The braids - Bohemian Rhapsody (queen cover)", "ViGzPk", 246, false),
        )),
        Real("Janti", "Murat Boz", 196, listOf(
            c("QjRYopBRUIc", "Murat Boz - Janti", "netd müzik", 250, false),
            c("iG-NbdfHSGY", "Murat Boz - Janti", "MYA Müzik", 61, false),
            c("A2jjU6hsuRs", "Murat Boz-Janti [Official Video", "Müzik Dünyasında", 250, false),
            c("qtUZbdbdZOg", "MuraT boz - Janti", "MüziK Net", 301, false),
            c("D6340v4kklE", "Murat Boz  - Janti", "FrekansMüzik", 251, false),
            c("PmXuZIEcfFI", "Murat Boz   Janti  (Offical)", "Barış Karataş", 234, false),
            c("_Fy1_vAToiI", "Murat Boz - Buralardan Giderim (Official Video)", "DokuzSekiz Müzik", 216, false),
            c("MoLKKjLT-RE", "Murat Boz - Janti", "WORLD of MUSIC", 238, false),
            c("VAD13UJ_Gjk", "Murat Boz - Gümbür Gümbür (Official Video)", "DokuzSekiz Müzik", 204, false),
            c("9V0DOZixeU0", "MURAT BOZ - JANTİ 2016", "Ali Ustaa", 229, false),
        )),
        Real("Holocaust", "Ceza", 190, listOf(
            c("UiyxPIvB89Q", "Holocaust", "Ceza", 208, true),
            c("xD14ZP4pMdU", "CEZA - YERLİ PLAKA (lyrics/sözleri)", "seven7lyrics", 275, false),
            c("670u_B3-y6Q", "CEZA- Holocaust (lyrics)", "Atalyrics Rap", 208, false),
            c("eld0MMwju0k", "CEZA - -HOLOCAUST SÖZLERİ İLE BİRLİKTE", "İbrahim GÜNEŞ", 212, false),
            c("eKZasgvxyw8", "Ceza \"Rapstar\" Videoklip (Yüksek Kalite)", "HM Rap", 202, false),
            c("BxZq1NJ-Jtw", "Ceza - Holocaust (8D VERSION)  #ceza #rap", "8D Şarkılar", 209, false),
            c("MtoCnChGHnE", "Ceza Holocaust şarkı sözleri", "Rap Şarkılar Dünyası", 169, false),
            c("X55jQYKyDFE", "Fight Kulüp", "Ceza, Killa Hakan, Ben Fero ve Ezhel", 379, true),
            c("FtpsOSS9qIk", "CEZA - holocaust  (English Version)", "Mami emen            &  sefakındır", 111, false),
            c("iaExINbpeoo", "Ceza Holocaust Remix", "matrix1628", 215, false),
        )),
        Real("Believer", "Imagine Dragons", 204, listOf(
            c("bDHX9YviT30", "Imagine Dragons - Believer (Lyrics + Español) Video Official", "BrunoTraductor Official", 217, false),
            c("W0DM5lcj6mw", "Imagine Dragons - Believer (Lyrics)", "Imagine Dragons", 205, true),
            c("bpDHtLrVc3M", "Imagine Dragons - Believer (한국어 자막/해석/가사)", "orange jellybean", 204, false),
            c("H5x6lZHK_hs", "Imagine Dragons - Believer (Traducida al Español)", "Aureal", 211, false),
            c("lh9jfXcrN_g", "Imagine Dragons - Believer - Cat Cover", "Malow Meme", 77, false),
            c("9MJAg0VDgO0", "► Imagine Dragons - Believer (with lyrics)", "Urban Trip", 204, false),
            c("O6gymI3lojw", "[和訳]Believer -Imagine Dragons", "alter", 215, false),
            c("qU1EtgjwciY", "Imagine Dragons - Believer (Lyrics)", "SyrebralVibes", 204, false),
            c("in9bfjrjwyg", "Imagine Dragons - Believer (Music video remix) I Adobe Make The Cut", "LesAsFrenchies", 214, false),
            c("A0yage69T1s", "Sonic Movie - Believer (Imagine Dragons)", "GrANDkyman", 214, false),
        )),
        Real("Chandelier", "Sia", 216, listOf(
            c("KwSWL_0Z1S0", "Sia - Chandelier Live 2014", " Music Cal", 215, false),
            c("3-Q5dVpHBss", "sia - chandelier // sped up", "Sia", 189, true),
            c("wRABnIUkR0Q", "Sia Songs Playlist 2025   The Best Of Sia   Greatest Hits Full Album 2025", "Faster Creativity", 1177, false),
            c("dWInNGhwidQ", "Sia - Chandelier (Charlie Puth Cover)", "Charlie Puth", 153, true),
            c("9bKkogQlWPw", "Sia - Chandelier (Lyrics) \"I'm gonna swing from the chandelier From the chandelier\"", "Unique Sound", 217, false),
            c("RJWKhIWmvtA", "Sia - Chandelier (Live, 2025)", "Sia Hungary", 242, false),
            c("UD3qI5Uao3s", "Sia - Chandelier 🔥 (slowed & reverb)", "Sia", 249, true),
            c("gc8tblfGJc8", "Sia - Chandelier // 𝗡𝗨𝗘𝗩𝗢 𝗩𝗜𝗗𝗘𝗢 𝟰𝗞 𝗘𝗡 𝗗𝗘𝗦𝗖𝗥𝗜𝗣𝗖𝗜𝗢́𝗡", "BrunoTraductor Official", 232, false),
            c("WELpWlC1tFk", "Sia / chandelier (Japanese lyrics)", "LOVE japan2", 235, false),
            c("1Isf4fKkQAA", "Sia - Chandelier / Tradução - Legendado", "Ao Pé Da Letra", 248, false),
        )),
        Real("Without Me", "Eminem", 290, listOf(
            c("BFlzp6XFAHY", "#Eminem #Without-Me #slowed and Reverb", "SloRev", 340, false),
            c("lKAa0Qa88M4", "without me - eminem ( slowed + reverb )", "YAMATO", 320, false),
            c("kgZRcgXjpTw", "Eminem - Without Me (Lyrics)", "Unique Rap", 291, false),
            c("NKlQJXTt60w", "50Cent x Eminem x 2Pac x Snoop Dogg x Dr. Dre x Ice Cube x Eazy-E  -  Without Me (REMIX)", "4lpha 4ssassin", 845, false),
            c("dLfb9s2k84Q", "Eminem - Without Me (Live at Abu Dhabi, Du Arena, 25.10.2019)", "ePro Team: Support for Eminem & Shady Records", 134, false),
            c("jtw9jdG2MaM", "eminem - without me (sped up;pitched", "venus", 243, false),
            c("gsa-b_chuno", "Eminem - Without Me (Sped Up)", "AllAnizz", 242, false),
            c("G9GAirS_xBE", "Eminem - Without Me (Subtitulada en Español)", "La Trilogía - Traducciones", 244, false),
            c("lxOYEO6MNRM", "Eminem - Without Me (dirty) [HQ]", "vodkabricer", 294, false),
            c("i2_kPKLJkBY", "Eminem - Without Me (Instrumental)", "A Mix Of Everything", 289, false),
        )),
        Real("Dönence", "Barış Manço", 270, listOf(
            c("yw_azIKC9UY", "Barış Manço - Dönence", "Anadolu Rock", 409, false),
            c("bo2IJfjZnu8", "DÖNENCE from the future 🧿🛸", "Seren Saraç", 62, false),
            c("bW44Zbaa51A", "Barış Manço - Dönence | Synthwave Version", "Taha Türedi Official", 68, false),
            c("KFPjbrehqVQ", "Barış Manço - Dönence (Enstrumantal Cover)", "Junky Skull", 219, false),
            c("wtOGKdcjm7s", "Barış Manço - Dönence ( Mert Altın Remix )", "Dj Hits Fm", 297, false),
            c("q7rBNh2dAxU", "Barış Manço – Dönence  1981 (Orijinal Plak Kayıt)  #barışmanço #80ler #türkrock #popmüzik #türkçepop", "Cemil Yahşi", 411, false),
            c("azZRHAV2WWs", "Barış Manço - Dönence ( Abdullah Demir Remix ) #afrohouse", "Abdullah Demir", 408, true),
            c("X8HdQLzTi1I", "Barış Manço - Dönence x Tame Impala - Dracula Cover / Mashup 🧛", "Oğuzhan Gülçen", 93, false),
            c("ZYykHELeglc", "Barış Manço - Dönence | Synthwave Cover", "muamma", 61, false),
            c("SO1-1FQchjw", "Dönence (Rock Cover)", "Ruhsuzlar", 246, true),
        )),
        Real("Dinle Beni Bi'", "Yüzyüzeyken Konuşuruz", 232, listOf(
            c("sMAnwI_J8iI", "Dinle Beni Bi'", "Yuzyuzeyken Konusuruz", 145, true),
            c("rivlmDFPbD8", "Yüzyüzeyken Konuşuruz - Dinle Beni Bi' (Lyric Video)", "Recep Özdemir", 152, false),
            c("8FazRyTjQws", "Yüzyüzeyken Konuşuruz - Dinle Beni Bi' (lyrics)", "Lavinya Zengin", 123, false),
            c("DF2YVv384X4", "Yüzyüzeyken Konuşuruz - Dinle Beni Bi' =Lyrics=", "Naperva", 141, false),
            c("UeJr1XJts2A", "Yüzyüzeyken Konuşuruz - Dinle Beni Bi' (Lyric video)", "BH Production", 144, false),
            c("uJCRaTX3Giw", "Yüzyüzeyken Konuşuruz - Dinle Beni Bi' (Lyrics)", "Stüdyo Lyrics", 146, false),
            c("9V8mm96_REw", "Yüzyüzeyken Konuşuruz-Dinle Beni Bi (Lyric)", "Osman Ergül", 146, false),
            c("8_7JXVArV5Y", "Yüzyüzeyken Konuşuruz - Kaş II", "Yuzyuzeyken Konusuruz", 226, true),
            c("HYgwnX-Ht9w", "Yüzyüzeyken konuşuruz-Dinle beni bi' lyrics ", "bulutlyrics99", 137, false),
            c("7LQJh5PO0KI", "Yüzyüzeyken Konuşuruz - Dinle Beni Bi'", "Sokağın Kalbi", 145, false),
        )),
    )

    private fun find(title: String) = real.first { it.title == title }.let { ClipMatch.pick(it.title, it.artist, it.sec, it.found) }

    @Test fun resmiKlipBulunur() {
        val want = mapOf(
            "Antidepresan" to "i6CSvLvSNZ4", "Gülümse" to "qgfLk8Uksxo", "Geceler" to "XokJGO8ALVs", "Pişman Değilim" to "gVfkzZSpmNc",
            "Hello" to "YQHsXMglC9A", "Yellow" to "yKNxeF4KMsY", "Galiba (Orijinal Rap Versiyon)" to "8dzV0B3iCsM",
            "Seni Dert Etmeler" to "h5oHhGlWKf0", "Uslanmıyor Bu" to "WFdLcr7oxEg", "Nalan" to "NZ926mNdt1w", "Levitating" to "TUVcZfQe-Kw",
            "Kuzu Kuzu" to "NAHRpEqgcL4", "bad guy" to "KRntP-q_R9s", "Bohemian Rhapsody" to "fJ9rUzIMcZQ", "Holocaust" to "UiyxPIvB89Q",
            "Dinle Beni Bi'" to "sMAnwI_J8iI",
        )
        want.forEach { (title, id) -> assertEquals(title, id, find(title)?.id) }
    }

    @Test fun plakSirketininKanali() = assertEquals("QjRYopBRUIc", find("Janti")?.id)

    @Test fun yazimFarkiTakmaz() = assertEquals("M-rZ3602Lm8", find("Bir Kadın Çizeceksin")?.id)

    /** Yalnız cover, canlı, sözlü ya da hızlandırılmış videolar varsa kapak olduğu gibi kalır. */
    @Test fun yanlisKlipSecilmez() {
        listOf("Blinding Lights", "Senden Daha Güzel", "Believer", "Chandelier", "Without Me", "Dönence").forEach { assertNull(it, find(it)) }
    }

    @Test fun baskaSanatcininAyniAdliSarkisiSecilmez() {
        assertNull(ClipMatch.pick("Yellow", "Coldplay", 267, listOf(c("x", "Yellow", "Chase Eagleson", 331, true))))
        assertNull(ClipMatch.pick("Geceler", "Ezhel", 223, listOf(c("x", "Geceler (feat. Mine Koşan)", "Sagopa Kajmer", 277, true))))
    }

    @Test fun canliSarkininKlibiDeCanliOlmali() {
        val studio = c("a", "Nalan", "Emir Can İğrek", 210, true)
        val live = c("b", "Nalan (Live)", "Emir Can İğrek", 230, true)
        assertEquals("b", ClipMatch.pick("Nalan (Live)", "Emir Can İğrek", 228, listOf(studio, live))?.id)
        assertEquals("a", ClipMatch.pick("Nalan", "Emir Can İğrek", 200, listOf(live, studio))?.id)
    }

    @Test fun tanitimVeUzunFilmSecilmez() {
        assertNull(ClipMatch.pick("Nalan", "Emir Can İğrek", 200, listOf(c("a", "Nalan", "Emir Can İğrek", 30, true))))
        assertNull(ClipMatch.pick("Nalan", "Emir Can İğrek", 200, listOf(c("a", "Nalan", "Emir Can İğrek", 900, true))))
    }

    @Test fun parcaKlibinIcindeKalir() {
        for (sec in listOf(3, 9, 12, 30, 60, 213, 600)) {
            val w = ClipMatch.window(sec)
            assertTrue("$sec: $w", w.first >= 0 && w.last <= sec * 1000L && w.last > w.first)
        }
        assertEquals(ClipMatch.LOOP_MS, ClipMatch.window(213).let { it.last - it.first })
    }

    private fun frame(w: Int, h: Int, bar: Int, v: Int) = IntArray(w * h) { if (it / w < bar || it / w >= h - bar) 4 else v }

    @Test fun siyahBantOlculur() {
        val f = listOf(frame(32, 18, 2, 120), frame(32, 18, 2, 60))
        assertEquals(2.5f / 18, ClipLook.bars(f, 32, 18), 0.001f)
        assertEquals(0f, ClipLook.bars(listOf(frame(32, 18, 0, 120)), 32, 18), 0f)
        assertEquals("karanlık sahne bant değildir", 0f, ClipLook.bars(listOf(IntArray(32 * 18) { 6 }), 32, 18), 0f)
    }

    @Test fun sabitResimAnlasilir() {
        val a = frame(32, 18, 0, 120)
        assertFalse(ClipLook.moves(listOf(a, a.copyOf(), a.copyOf())))
        assertTrue(ClipLook.moves(listOf(a, IntArray(a.size) { a[it] + if (it % 3 == 0) 30 else 0 })))
        assertTrue("tek kareyle karar verilmez", ClipLook.moves(listOf(a)))
    }
}
