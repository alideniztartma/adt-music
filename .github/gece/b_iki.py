# Klibi izle, söz çevirisi, şarkı kartı, ana sayfa
def ekran(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def ust(): return (re.search(r"topResumedActivity[^\n]*", sh("dumpsys activity activities")) or ["yok"])[0][-90:]
def menude(metin, bekle=2.5):
    if not dokun("Seçenekler", bekle=2, son=True): return False
    if bul(metin) is None: resim("m-menu"); sh("input swipe 540 1900 540 1000 250"); time.sleep(1.2)
    return dokun(metin, bekle=bekle)
oynat("Gece Vapuru", ayarlar("off")); resim("m-00-oynatici")
a = calma(); yaz("klipten önce", a)
if menude("Klibi izle", 6):
    resim("m-01-klip"); yaz([l[:230] for l in adb("logcat", "-d", "-s", "ADTMusic").splitlines()][-8:]); yaz("klip ekranı:", ust(), "müzik:", calma(), "inen", SAYAC)
    time.sleep(4); resim("m-02-klip-duz"); sh("input tap 540 1100"); time.sleep(.8); resim("m-03-dugmeler"); yaz(ekran()[:20])
    if dokun("Yan çevir", bekle=3.5): resim("m-04-yan"); sh("input tap 1100 300"); time.sleep(.8); resim("m-05-yan-dugme")
    p = bul("Dik çevir")
    if p is None: sh("input tap 1100 300"); time.sleep(.6)
    dokun("Dik çevir", bekle=3); cokme("klip dönme")
    sh("input keyevent 3"); time.sleep(3); resim("m-06-kucuk-pencere"); yaz("küçük pencere:", "pinned" in sh("dumpsys activity activities"), ust()); cokme("küçük pencere")
    ac(); time.sleep(3); resim("m-07-geri-donus"); yaz("geri dönünce", ust())
    sh(f"am start -n {PKG}/.ClipActivity"); time.sleep(1); cokme("klip ekranı boş açılış")
sh(f"am force-stop {PKG}")
oynat("Gece Vapuru", ayarlar("off")); time.sleep(3); a = calma()
if menude("Klibi izle", 9):
    b = calma(); sh("input keyevent 4"); time.sleep(3); c = calma(); yaz("klip öncesi/sırası/sonrası müzik:", a, b, c); resim("m-08-klipten-sonra")
    yaz("ekranda", ust())
cokme("klip kapatma")
# İnternetsiz: anlaşılır mesaj
ag(False)
if menude("Klibi izle", 2.5): resim("m-09-internetsiz")
ag(True); cokme("internetsiz klip")
# Şarkı kartı
if menude("Paylaş", 4):
    resim("m-10-kart"); dokun("Koyu", True, 1.5); resim("m-11-kart-koyu"); dokun("Açık", True, 1.5); resim("m-12-kart-acik")
    if dokun("Görsel olarak paylaş", bekle=5):
        resim("m-13-paylas"); f = sh(f"ls -t {DATA}/cache/shared").split(); yaz("görsel:", f[:3])
        if f: adb("pull", f"{DATA}/cache/shared/{f[0]}", "/tmp/kart.png"); im = Image.open("/tmp/kart.png"); yaz("ölçü", im.size); im.convert("RGB").save(f"{CIKTI}/m-kart.jpg", quality=88)
        geri(); geri()
cokme("şarkı kartı")
