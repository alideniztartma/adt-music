# Masa saati ve geçmişten çıkarma
def satirlar(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def parlak(): return re.findall(r"screenBrightness=([\d.\-]+)|sbrt=([\d.]+)", sh("dumpsys window windows | grep -i -A12 DeskClock"))[:2]
oynat("Gece Vapuru", ayarlar("off")); yaz("müzik", calma())
sh("settings put secure immersive_mode_confirmations confirmed")
def masa(bekle=3): sh(f"am start -n {PKG}/.MainActivity --es shortcut desk"); time.sleep(bekle)
masa(); sh("input tap 540 700"); time.sleep(.7); a = calma(); sh("input tap 540 2234"); time.sleep(1.5); b = calma(); resim("m-02-durdu")
sh("input tap 540 2234"); time.sleep(1.5); yaz("düğme:", a, b, calma()); resim("m-02b-surdu"); sh("input keyevent 4"); time.sleep(2); cokme("masa düğmeleri")
ac(); time.sleep(2); sh("input keyevent 4"); time.sleep(1.5); ac(); time.sleep(2); dokun("Kütüphane", True, 2); dokun("Geçmiş", True, 2.5); p = bul("Dolunay", True)
sh(f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 900"); time.sleep(1.5); q = bul("Geçmişten çıkar"); sh(f"input tap {q[0]} {q[1]}"); time.sleep(1.2); resim("h-03-cikti"); sh("input tap 940 1895"); time.sleep(1.5); resim("h-04-geri"); yaz("geri alınca", len([x for x in satirlar() if x == "Dolunay"]))
cokme("geri al")
