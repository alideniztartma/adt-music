# Liste menüsü: basılı tut, ana ekrana ekle, paylaşılan bağlantıyı aç
sh(f"am force-stop {PKG}"); ac(); time.sleep(4); dokun("Kütüphane", True, 2)
_p = bul("Yolda", True)
if _p:
    sh(f"input swipe {_p[0]} {_p[1]} {_p[0]} {_p[1]} 900"); time.sleep(1.5); resim("ek-30-liste-menu")
    if dokun("Ana ekrana ekle", bekle=3): resim("ek-31-ana-ekran-onay"); dokun("Add", bekle=2); sh("input keyevent 3"); time.sleep(2.5); resim("ek-32-ana-ekran")
cokme("ana ekrana ekle")
sh(f"am force-stop {PKG}"); sh(f"am start -W -n {PKG}/.MainActivity --es shortcut playlist:1"); time.sleep(5); resim("ek-33-kisayol")
if dokun("Liste seçenekleri", bekle=1.5): dokun("Paylaş", True, 3); resim("ek-34-paylas"); geri()
sh(f"am force-stop {PKG}")
sh(f"am start -W -a android.intent.action.VIEW -p {PKG} -d 'https://www.youtube.com/watch_videos?video_ids=sample00003,sample00001,sample00005&title=Payla%C5%9F%C4%B1lan+deneme'"); time.sleep(7); resim("ek-35-paylasilan")
def _listeler():
    for e in ("", "-wal", "-shm"):
        try: os.remove("/tmp/q.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/q.db" + e)
    return sqlite3.connect("/tmp/q.db").execute("SELECT p.name, COUNT(s.songId) FROM playlists p LEFT JOIN playlist_songs s ON s.playlistId=p.id GROUP BY p.id").fetchall()
yaz("listeler:", _listeler()); cokme("paylaşılan liste")
if dokun("Liste seçenekleri", bekle=1.5) and dokun("İnternetsiz hazır tut", bekle=3):
    resim("ek-36-hazir-tut"); yaz("ayar:", sh(f"grep offline_lists {DATA}/shared_prefs/adt_settings.xml").strip())
    yaz("indirme sırası:", re.findall(r"[0-9]+ şarkı indiriliyor", sh("dumpsys notification --noredact"))[:2])
    dokun("Liste seçenekleri", bekle=1.5); resim("ek-37-hazir-menu"); dokun("İnternetsiz hazır tutuluyor", bekle=1); cokme("hazır tut")
# Önceki sıraya dönüş (internet kapalı; indirilen iki şarkı çalar, sıra yine kurulur)
ag(False); sh(f"am force-stop {PKG}"); ac(); time.sleep(4); dokun("Kütüphane", True, 2)
if dokun("Yolda", bekle=2.5) and dokun("ÇAL", True, 4):
    geri(); dokun("Beğenilenler", bekle=2); dokun("ÇAL", True, 4); _m = bul("Oynatıcıyı aç") or (400, 2010)
    yaz("mini:", _m)
    if _m: sh(f"input tap 400 {_m[1]}"); time.sleep(3)
    resim("ek-39-oynatici"); yaz("ekrandakiler:", [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")][:40])
    if dokun("Sıra", True, 2):
        resim("ek-40-sira"); dokun("Önceki sırana dön", bekle=4); resim("ek-41-donuldu")
        if dokun("Sıra", True, 2): resim("ek-42-sira-sonra")
ag(True); cokme("önceki sıra")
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
_a = dokun("Ayarlar", True, 2.5); resim("ek-07-ayarlar")
if _a and dokun("Ayarlarda ara", bekle=1.5):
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
# Söz ayarı: elle söz arama ve zaman kaydırma (söz sitesine internet gerekir)
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Kütüphane", True, 2) and dokun("İndirilenler", bekle=2.5) and dokun("Gece Vapuru", bekle=4):
    _m = bul("Oynatıcıyı aç") or (400, 2010)
    if _m: sh(f"input tap 400 {_m[1]}"); time.sleep(2.5)
    dokun("Sözler", True, 4); resim("ek-50-sozler")
    if dokun("Söz ayarı", bekle=2):
        _g = next((n for n in agac().iter("node") if n.get("class", "").endswith("EditText")), None)
        if _g is not None:
            _b = list(map(int, re.findall(r"\d+", _g.get("bounds")))); sh(f"input tap {_b[2] - 20} {(_b[1] + _b[3]) // 2}"); time.sleep(1)
            sh("input keyevent 123"); sh("input keyevent --longpress " + " ".join(["67"] * 40)); sh("input text tarkan%skuzu%skuzu"); sh("input keyevent 66"); time.sleep(5); resim("ek-51-soz-sonuc")
            if dokun("Akan söz", bekle=4):
                resim("ek-52-soz-secildi")
                if dokun("Söz ayarı", bekle=2): resim("ek-53-soz-ayari"); dokun("Söz geç kalıyor", bekle=1); dokun("Söz geç kalıyor", bekle=1.5); resim("ek-54-kaydirildi")
cokme("söz ayarı")
# "Bir daha önerme": menüden seçilir, ayara yazılır, Ayarlar'da görünür
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Kütüphane", True, 2) and dokun("İndirilenler", bekle=2.5):
    _s = [n for n in agac().iter("node") if (n.get("content-desc") or "") == "Seçenekler"]
    if len(_s) > 3: # dördüncü: beğenilmemiş şarkı
        _b = list(map(int, re.findall(r"\d+", _s[3].get("bounds")))); sh(f"input tap {(_b[0] + _b[2]) // 2} {(_b[1] + _b[3]) // 2}"); time.sleep(1.5); resim("ek-60-menu")
        dokun("Bir daha önerme", bekle=1.5); resim("ek-61-onerme"); yaz("istenmeyen:", sh(f"grep not_wanted {DATA}/shared_prefs/adt_settings.xml").strip()[:160])
cokme("önerme")
# Uzun kayıt kaldığı yerden sürer: süresi 20 dakika yazılan şarkının kayıtlı yeri 0:20
sh(f"am force-stop {PKG}"); time.sleep(1)
_id = "sample00000"
for e in ("", "-wal", "-shm"):
    try: os.remove("/tmp/q.db" + e)
    except OSError: pass
    adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/q.db" + e)
_c = sqlite3.connect("/tmp/q.db"); _c.execute("UPDATE songs SET duration=1200 WHERE id=?", (_id,)); _c.commit(); _c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); _c.close()
sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm"); adb("push", "/tmp/q.db", f"{DATA}/databases/adt_music.db")
_own = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {_own}:{_own} {DATA}/databases; restorecon -R {DATA}")
sh(f"sed -i '/long_positions/d; s#</map>#<string name=\"long_positions\">{_id}|20000</string></map>#' {DATA}/shared_prefs/adt_settings.xml")
yaz("uzun kayıt:", _id, sh(f"grep -o long_positions.* {DATA}/shared_prefs/adt_settings.xml").strip()[:80]); ac(); time.sleep(4)
if dokun("Kütüphane", True, 2) and dokun("İndirilenler", bekle=2.5) and dokun("Kırık Plak", bekle=3) and dokun("Gece Vapuru", bekle=1.2):
    resim("ek-65-uzun"); yaz("sürdü:", calma()); sh("input tap 400 2010"); time.sleep(2.5); resim("ek-66-uzun-oynatici")
cokme("uzun kayıt")
# Tam yedek: dosyaya al, kütüphaneyi ve ayarları sil, dosyadan geri yükle, karşılaştır
def _sayim():
    for e in ("", "-wal", "-shm"):
        try: os.remove("/tmp/q.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/q.db" + e)
    q = sqlite3.connect("/tmp/q.db").execute
    return {"beğeni": q("SELECT COUNT(*) FROM songs WHERE likedAt IS NOT NULL").fetchone()[0], "liste": q("SELECT COUNT(*) FROM playlists").fetchone()[0],
            "liste şarkısı": q("SELECT COUNT(*) FROM playlist_songs").fetchone()[0], "dinleme": q("SELECT COUNT(*), SUM(playedAt % 100000), SUM(listenedMs) FROM history").fetchone(),
            "çalma": q("SELECT SUM(playCount) FROM songs").fetchone()[0], "sanatçı": q("SELECT COUNT(*) FROM followed_artists").fetchone()[0]}
def _yedek_sayfasi():
    sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
    return dokun("Ayarlar", True, 2.5) and dokun("Kütüphane ve yedek", bekle=2)
sh("rm -f /sdcard/Download/adt-music-yedek*.json")
if _yedek_sayfasi() and dokun("Kütüphaneyi yedekle", bekle=4):
    resim("ek-70-kaydet"); dokun("SAVE", bekle=3) or dokun("Save", bekle=3); resim("ek-71-kaydedildi")
    sh(f"am force-stop {PKG}"); time.sleep(1)
    _yol = sh("ls /sdcard/Download/*.json").strip().splitlines()[:1]; yaz("yedek dosyası:", _yol)
    if _yol and _yol[0].endswith(".json"):
        import json
        adb("pull", _yol[0], "/tmp/yedek.json"); _j = json.load(open("/tmp/yedek.json")); yaz("içinde:", list(_j), len(_j["history"]["plays"]), "dinleme", len(_j["settings"]), "ayar")
        _once = _sayim(); _tema = sh(f"grep -o 'name=\"theme\">[a-z]*' {DATA}/shared_prefs/adt_settings.xml").strip()
        sh(f"rm -f {DATA}/databases/adt_music.db* {DATA}/shared_prefs/adt_settings.xml")
        ac(); time.sleep(5); resim("ek-72-bos")
        if _yedek_sayfasi() and dokun("Yedekten geri yükle", bekle=4):
            resim("ek-73-sec"); dokun("adt-music-yedek", bekle=5); resim("ek-74-soru")
            _soruldu = dokun("Ayarları getir", True, 3); resim("ek-75-geldi")
            sh(f"am force-stop {PKG}"); time.sleep(1); _sonra = _sayim()
            yaz("YEDEK", "TAMAM" if _once == _sonra else "FARKLI", _once, _sonra); yaz("tema:", _tema, "->", sh(f"grep -o 'name=\"theme\">[a-z]*' {DATA}/shared_prefs/adt_settings.xml").strip(), "soruldu:", bool(_soruldu))
            ac(); time.sleep(4); resim("ek-76-son")
cokme("yedek")
# Yan çevrilmiş ekran: alt çubuk tek satır
sh("settings put system accelerometer_rotation 0"); sh("settings put system user_rotation 1"); time.sleep(4); resim("ek-80-yatay")
dokun("Kütüphane", bekle=2); resim("ek-81-yatay-kutuphane"); sh("settings put system user_rotation 0"); time.sleep(3); cokme("yatay")
# Liste aktarma: liste olmayan bağlantıda anlaşılır uyarı (gerçek sayfa burada denenmez)
sh(f"am start -W -a android.intent.action.SEND -t text/plain -p {PKG} --es android.intent.extra.TEXT 'https://example.com/a'"); time.sleep(4); resim("ek-85-paylas-diger")
if _yedek_sayfasi() and dokun("Spotify / YouTube listesi aktar", bekle=2.5): resim("ek-86-aktar")
cokme("aktar")
