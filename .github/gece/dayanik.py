# Dayanıklılık: döndürme, tema/yazı boyu değişimi, arka planda öldürülme, etkinlik saklanmaması, internetsiz ilk kurulum
def hal(ad):
    resim("s-" + ad); cokme(ad)
def ui(n=12): return [n_.get("text") or n_.get("content-desc") for n_ in (agac() or ET.fromstring("<a/>")).iter("node") if n_.get("text") or n_.get("content-desc")][:n]
sh("settings put system accelerometer_rotation 0"); ag(False); sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
dokun("Kütüphane", True, 2); dokun("İndirilenler", bekle=2); dokun("Gece Vapuru", bekle=3); sh("input tap 400 2010"); time.sleep(2.5); hal("oynatici")
sh("settings put system user_rotation 1"); time.sleep(4); hal("yatay"); yaz("yatayda:", calma(), ui())
sh("settings put system user_rotation 0"); time.sleep(4); hal("dik"); yaz("dikte:", calma(), ui())
sh("cmd uimode night yes"); time.sleep(3); hal("gece-kipi"); sh("cmd uimode night no"); time.sleep(2)
sh("settings put system font_scale 1.5"); time.sleep(4); hal("buyuk-yazi"); geri(); time.sleep(1); hal("buyuk-yazi-liste"); sh("settings put system font_scale 1.0"); time.sleep(3)
yaz("ayarlardan sonra çalıyor:", calma())
# Çalmıyorken arka planda öldürülme: aynı yerden dönmeli
sh("input keyevent 85"); time.sleep(1.5); sh("input keyevent 3"); time.sleep(3); sh(f"am kill {PKG}"); time.sleep(2); yaz("öldürülünce süreç:", sh(f"pidof {PKG}").strip() or "yok")
ac(); time.sleep(5); hal("geri-dondu"); yaz("dönünce:", ui(20))
# Etkinlikler saklanmıyor (geliştirici seçeneği; az bellekli telefonların davranışı)
sh("settings put global always_finish_activities 1"); dokun("Ara", True, 2); sh("input keyevent 3"); time.sleep(2); ac(); time.sleep(4); hal("saklanmaz"); yaz("saklanmazken:", ui(20)); sh("settings put global always_finish_activities 0")
sh(f"am send-trim-memory {PKG} RUNNING_CRITICAL"); time.sleep(2); hal("az-bellek")
# İlk kurulum, internet yok
adb("uninstall", PKG); yaz(adb("install", "-r", YENI, timeout=240).strip()); ac(); time.sleep(8); hal("ilk-internetsiz"); yaz("ilk açılış:", ui(20))
for m in ("Misafir", "Atla", "Hesapsız", "Şimdi değil", "Devam"):
    if bul(m): dokun(m, bekle=4); break
hal("ilk-ana"); yaz("ana:", ui(25)); dokun("Kütüphane", True, 3); hal("ilk-kutuphane"); dokun("Ara", True, 3); hal("ilk-ara")
ag(True); time.sleep(3); dokun("Ana sayfa", True, 8); hal("ilk-internet-geldi"); yaz("internet gelince:", ui(25))
