# Masa saati ve geçmişten çıkarma
def satirlar(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def parlak(): return re.findall(r"screenBrightness=([\d.\-]+)|sbrt=([\d.]+)", sh("dumpsys window windows | grep -i -A12 DeskClock"))[:2]
oynat("Gece Vapuru", ayarlar("off")); yaz("müzik", calma())
sh("settings put secure immersive_mode_confirmations confirmed")
def masa(bekle=3): sh(f"am start -n {PKG}/.MainActivity --es shortcut desk"); time.sleep(bekle)
masa(); resim("m-01-kapak"); yaz("ekran", satirlar())
a = calma(); dokun("Duraklat", bekle=1.5); b = calma(); resim("m-02-durdu"); dokun("Oynat", bekle=1.5); yaz("düğme:", a, b, calma())
time.sleep(5); resim("m-03-dugmesiz")
sh("input swipe 900 1000 150 1000 200"); time.sleep(6); resim("m-04-dev"); sh("input swipe 900 1000 150 1000 200"); time.sleep(7); resim("m-05-soz"); yaz("söz", satirlar()); time.sleep(5); resim("m-06-soz-sonra")
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(4); resim("m-07-yan-soz"); sh("input swipe 300 500 1900 500 200"); time.sleep(6); resim("m-08-yan-dev"); sh("input swipe 300 500 1900 500 200"); time.sleep(6); resim("m-09-yan-kapak")
yaz("işlemci (yan, kapak):", cpu(10), "kare/6 sn:", kare_say())
# Gece: saat dilimini değiştirip 23.xx yap
s = int(sh("date +%H").strip()); dilim = (23 - s) % 24; dilim = dilim - 24 if dilim > 12 else dilim
sh(f"service call alarm 3 s16 'Etc/GMT{'-' if dilim >= 0 else '+'}{abs(dilim)}'"); time.sleep(8); yaz("cihaz saati", sh("date").strip()); resim("m-10-gece"); yaz("gece parlaklık", parlak())
sh("input tap 600 300"); time.sleep(1.5); yaz("dokununca", parlak()); resim("m-11-gece-dokununca")
sh("settings put system user_rotation 0"); time.sleep(3)
sh("input tap 540 700"); time.sleep(.8); dokun("Masa saatini kapat", bekle=2); yaz("kapanınca", (re.search(r"topResumedActivity[^\n]*", sh("dumpsys activity activities")) or ["yok"])[0][-70:]); cokme("masa saati")
# Şarkı değişince ve arka plandayken
masa(); sh("input keyevent 87"); time.sleep(4); resim("m-12-sonraki"); sh("input keyevent 3"); time.sleep(3); yaz("arka planda işlemci", cpu(8)); ac(); time.sleep(3); cokme("masa saati arka plan")
sh("input keyevent 4"); time.sleep(1.5)
# Geçmişten çıkar
ac(); time.sleep(2); dokun("Kütüphane", True, 2); dokun("Geçmiş", True, 2.5); resim("h-01-gecmis"); yaz("geçmiş", satirlar()[:14])
adlar = [x for x in satirlar() if x]; hedef = next((a for a in ["Dolunay", "Gece Vapuru", "Sahilde Bir Gün", "Kırık Plak"] if a in adlar), None); yaz("hedef", hedef)
p = bul(hedef, True) if hedef else None
if p:
    sh(f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 900"); time.sleep(1.5); resim("h-02-menu"); dokun("Geçmişten çıkar", bekle=1.2); yaz("çıkınca kalan", len([x for x in satirlar() if x == hedef])); resim("h-03-cikti")
    dokun("GERİ AL", bekle=2); yaz("geri alınca", len([x for x in satirlar() if x == hedef])); resim("h-04-geri")
# Sıralama
sh("input keyevent 4"); time.sleep(1.5); dokun("Beğenilenler", True, 2.5); yaz("beğenilenler", satirlar()[:16]); dokun("En son eklenen", True, 1.5); resim("s-01-sirala"); dokun("Ada göre", True, 2.5); yaz("ada göre", satirlar()[:18]); resim("s-02-ada")
dokun("Ada göre", True, 1.5); dokun("En çok dinlenen", True, 2.5); yaz("en çok", satirlar()[:18]); resim("s-03-encok"); cokme("sıralama")
sh(f"am force-stop {PKG}"); time.sleep(1); ac(); time.sleep(4); dokun("Kütüphane", True, 2); dokun("Beğenilenler", True, 2.5); yaz("yeniden açınca", [x for x in satirlar() if x in ("En çok dinlenen", "En son eklenen")])
sh("input keyevent 4"); time.sleep(1.5); dokun("İndirilenler", True, 2.5); yaz("indirilenler", satirlar()[:14]); resim("s-04-indirilen")
cokme("geçmiş ve sıralama")
