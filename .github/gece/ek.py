# Araba ve ses: başka bir uygulama gibi servise bağlan (internet kapalı; indirilen şarkılar çalabilir)
yaz(adb("install", "-r", "-g", "deneme/deneme-debug.apk").strip())
def araba(ad, *e):
    sh(f"am force-stop com.alideniz.deneme"); sh("logcat -c"); sh("am start -W -n com.alideniz.deneme/.Araba " + " ".join(e)); time.sleep(10)
    yaz(f"[{ad}]"); [yaz("   ", l.split("DENEME", 1)[1][:200]) for l in sh("logcat -d -s DENEME").splitlines() if "DENEME" in l and "beginning" not in l]
ag(False); sh(f"am force-stop {PKG}")
araba("indirilenlerden seç", "--es liste downloads --ei sira 0")
araba("beğenilenlerden 3.", "--es liste liked --ei sira 2")
araba("liste", "--es liste playlists")
araba("karışımlar", "--es liste mixes")
araba("söz: şarkı", "--es soz \"'Gece Vapuru çal'\"")
araba("söz: liste", "--es soz \"'yolda listesini çal'\"")
araba("söz: indirilenler", "--es soz \"'indirilenleri çal'\"")
araba("söz: boş", "--es soz \"''\"")
araba("söz: olmayan", "--es soz \"'Xyzq Bilinmeyen'\"")
cokme("araba")
sh(f"am force-stop {PKG}"); yaz(sh(f"am start -W -a android.media.action.MEDIA_PLAY_FROM_SEARCH -p {PKG} --es query \"'Gece Vapuru çal'\"").strip()[-200:]); time.sleep(6); yaz("asistan:", calma()); resim("ek-20-asistan")
ag(True); cokme("asistan")
sh(f"am force-stop {PKG}"); ac(); time.sleep(4); dokun("Ara", True, 2); resim("ek-21-ara")
ag(False); sh("input tap 500 480"); time.sleep(1); sh("input text gece"); time.sleep(1); sh("input keyevent 66"); time.sleep(6); resim("ek-22-ara-internetsiz"); ag(True); cokme("ara")
# Liste sıralama ve sağa kaydırıp sıraya ekleme gerçekten çalışıyor mu
def _sira():
    sh(f"am force-stop {PKG}"); time.sleep(1)
    for e in ("", "-wal", "-shm"):
        try: os.remove("/tmp/q.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/q.db" + e)
    return [r[0] for r in sqlite3.connect("/tmp/q.db").execute("SELECT s.title FROM playlist_songs p JOIN songs s ON s.id=p.songId WHERE p.playlistId=1 ORDER BY p.position")]
def _bul_y(metin):
    p = bul(metin); return p[1] if p else None
yaz("sıra önce:", _sira()); ac(); time.sleep(4); dokun("Kütüphane", True, 2)
if dokun("Yolda", bekle=2.5):
    y = _bul_y("Kırık Plak")
    if y: sh(f"input swipe 300 {y} 800 {y} 350"); time.sleep(.6); resim("ek-01-siraya")
    if dokun("Sırala", True, 2):
        resim("ek-02-sirala")
        a, b = _bul_y("Kırık Plak"), None
        ps = [n for n in agac().iter("node") if (n.get("content-desc") or "") == "Sürükleyerek sırala"]
        ys = [sum(map(int, re.findall(r"\d+", n.get("bounds"))[1::2])) // 2 for n in ps]; yaz("tutma kolları", ys)
        if len(ys) > 3:
            sh(f"input motionevent DOWN 60 {ys[0]}"); [sh(f"input motionevent MOVE 60 {ys[0] + (ys[3] - ys[0]) * k // 6}") for k in range(1, 7)]; resim("ek-03-tasirken"); sh(f"input motionevent UP 60 {ys[3]}"); time.sleep(1)
        resim("ek-04-tasindi"); dokun("Kaydet", bekle=2)
    yaz("sıra sonra:", _sira())
cokme("sıralama")
# Mini oynatıcı aşağı kaydırılınca durur, "Geri al" kaldığı yerden sürdürür
ag(False); sh(f"am force-stop {PKG}"); ac(); time.sleep(4); dokun("Kütüphane", True, 2)
if dokun("İndirilenler", bekle=2.5) and dokun("Gece Vapuru", bekle=4):
    yaz("kapatmadan önce:", calma()); _m = bul("Oynatıcıyı aç") or (400, 2010)
    sh(f"input swipe 400 {_m[1]} 400 {_m[1] + 260} 200"); time.sleep(.9); resim("ek-05-durduruldu"); yaz("kapatınca:", calma())
    sh("input tap 930 2092"); time.sleep(2.5); yaz("geri alınca:", calma()); resim("ek-06-geri-alindi"); time.sleep(3); yaz("biraz sonra:", calma())
ag(True); cokme("geri al")
# Ayarlarda arama
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Ayarlar", True, 2) and dokun("Ayarlarda ara", bekle=1.5):
    sh("input text kalite"); time.sleep(1.5); resim("ek-07-ayar-ara"); geri_klavye(); dokun("Mobil veride ses kalitesi", bekle=2); resim("ek-08-ayar-sonuc")
cokme("ayar arama")
# Birden çok seçme: beğenilenlerden iki şarkı listeye, sonra listeden iki şarkı çıkar ve geri al
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Kütüphane", True, 2) and dokun("Beğenilenler", bekle=2.5) and dokun("Seçenekler", bekle=1.5) and dokun("Birden çok seç", bekle=1.5):
    sh("input tap 500 1430"); time.sleep(.5); sh("input tap 500 1612"); time.sleep(.8); resim("ek-09-secim")
    if dokun("Listeye", True, 1.5):
        resim("ek-10-listeye"); dokun("Yolda", bekle=2); resim("ek-11-eklendi")
    yaz("eklenince:", _sira())
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Kütüphane", True, 2) and dokun("Yolda", bekle=2.5):
    sh("input swipe 540 1700 540 700 400"); time.sleep(1.5)
    if dokun("Seçenekler", bekle=1.5) and dokun("Birden çok seç", bekle=1.5):
        dokun("TÜMÜ", True, 1); resim("ek-12-tumu"); sh("input keyevent 4"); time.sleep(1); resim("ek-13-geri")
        dokun("Seçenekler", bekle=1.5); dokun("Birden çok seç", bekle=1.5)
        if dokun("Çıkar", True, .8): resim("ek-14-cikarildi"); sh("input tap 930 1902"); time.sleep(2); resim("ek-15-geri-alindi")
    yaz("çıkarıp geri alınca:", _sira())
cokme("seçim")
