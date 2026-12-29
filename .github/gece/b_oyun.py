# Şarkıyı tahmin et: gerçek seslerle baştan sona, arka plana geçme, geri tuşu, internetsiz
def satirlar(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def odak(): return re.findall(r"state:(\w+)\(\d\)[^\n]*position=(\d+)", sh("dumpsys media_session"))[:1]
def calanlar(): return len(re.findall(r"state:started", sh("dumpsys audio")))
def oyuna_git():
    dokun("Kütüphane", True, 2)
    for _ in range(4):
        if bul("Şarkıyı tahmin et"): break
        sh("input swipe 540 1700 540 900 300"); time.sleep(1)
    return dokun("Şarkıyı tahmin et", bekle=3)
oynat("Gece Vapuru", ayarlar("off")); yaz("önce müzik:", odak(), "çalan", calanlar())
sh("input keyevent 4"); time.sleep(1.5); sh("input keyevent 4"); time.sleep(1.5)
if oyuna_git():
    resim("g-01-basla"); yaz("kaynaklar", satirlar())
    dokun("İndirdiklerim", bekle=.8); adb("logcat", "-c"); t0 = time.time(); dokun("BAŞLA", True, 1.5); resim("g-02-dinle"); yaz("müzik durdu mu:", odak(), "çalan", calanlar())
    dogru = 0
    for tur in range(10):
        s = satirlar(); yaz(f"soru {tur + 1}", [x for x in s if x][:14])
        if any("doğru" in (x or "") and "/" in (x or "") for x in s): break
        if tur == 3:  # ana ekrana çık, dön
            sh("input keyevent 3"); time.sleep(5); yaz("arkadayken çalan", calanlar()); ac(); time.sleep(1.5); resim("g-03-donus")
        sh(f"input tap 540 {[1500, 1690, 1880, 2070][tur % 4]}"); time.sleep(.7); resim(f"g-1{tur}-yanit"); time.sleep(3.4)
    time.sleep(4); resim("g-20-sonuc"); yaz("sonuç", satirlar()[:16]); cokme("oyun")
    # Süre dolması
    dokun("YENİDEN OYNA", True, 2); time.sleep(11); resim("g-21-sure"); yaz("süre", satirlar()[:12])
    sh("input keyevent 4"); time.sleep(2); resim("g-22-erken"); sh("input keyevent 4"); time.sleep(1.5); resim("g-23-rekor"); sh("input keyevent 4"); time.sleep(2.5)
    yaz("çıkınca müzik:", odak(), "çalan", calanlar()); resim("g-24-cikis"); cokme("oyundan çıkış")
    ag(False); time.sleep(2); ac(); time.sleep(3); oyuna_git(); resim("g-30-internetsiz"); yaz("internetsiz", satirlar()[:14]); dokun("BAŞLA", True, 3); resim("g-31-internetsiz-oyun"); yaz(satirlar()[:10]); ag(True)
    # Ekran dönünce oyun sürer
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); resim("g-32-yan"); yaz("yan", satirlar()[:10]); sh("settings put system user_rotation 0"); time.sleep(2)
    cokme("oyun internetsiz ve yan")
