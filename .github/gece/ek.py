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
    sh("input tap 500 1100"); time.sleep(.5); sh("input tap 500 1250"); time.sleep(.8); resim("ek-09-secim")
    if dokun("Listeye", True, 1.5):
        resim("ek-10-listeye"); dokun("Yolda", bekle=2); resim("ek-11-eklendi")
    yaz("eklenince:", _sira())
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Kütüphane", True, 2) and dokun("Yolda", bekle=2.5):
    sh("input swipe 540 1700 540 700 400"); time.sleep(1.5)
    if dokun("Seçenekler", bekle=1.5) and dokun("Birden çok seç", bekle=1.5):
        dokun("Tümünü seç", True, 1); resim("ek-12-tumu"); sh("input keyevent 4"); time.sleep(1); resim("ek-13-geri")
        dokun("Seçenekler", bekle=1.5); dokun("Birden çok seç", bekle=1.5)
        if dokun("Çıkar", True, .8): resim("ek-14-cikarildi"); sh("input tap 930 2092"); time.sleep(2); resim("ek-15-geri-alindi")
    yaz("çıkarıp geri alınca:", _sira())
cokme("seçim")
# Soğuk açılışta zaman nereye gidiyor: örnekleme izi
import glob as _g
sh(f"am force-stop {PKG}"); time.sleep(2)
sh("rm -f /data/local/tmp/t.trace"); sh(f"am start -W -S --sampling 500 --start-profiler /data/local/tmp/t.trace -n {PKG}/.MainActivity"); time.sleep(4)
sh(f"am profile stop {PKG}"); time.sleep(4)
adb("pull", "/data/local/tmp/t.trace", "/tmp/t.trace")
_d = (_g.glob("/usr/local/lib/android/sdk/platform-tools/dmtracedump") + _g.glob("/usr/local/lib/android/sdk/*/dmtracedump") + ["dmtracedump"])[0]
try:
    _r = subprocess.run([_d, "-o", "/tmp/t.trace"], capture_output=True, timeout=60)
    yaz("iz", _d, len(_r.stdout), _r.stderr[:200])
    import collections as _c
    _s = open("/tmp/t.trace", "rb").read(); yaz("iz boyu", len(_s))
    open(f"{CIKTI}/iz.txt", "wb").write(_r.stdout[:3_000_000])
except Exception as e: yaz("iz okunamadı", e)
import shutil as _sh
_sh.copy("/tmp/t.trace", f"{CIKTI}/t.trace") if os.path.getsize("/tmp/t.trace") < 20_000_000 else None
