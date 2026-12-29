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

# Hızlı oyun: ekran ağacı okunmadan (o yavaş) peş peşe yanıt; iki tur, puan ve sonuç ekranı
ac(); time.sleep(5)
if oyuna_git():
    dokun("İndirdiklerim", bekle=.8); b = bul("BAŞLA", True)
    for tur in range(2):
        sh(f"input tap {b[0]} {b[1]}") if tur == 0 else dokun("YENİDEN OYNA", True, 0)
        time.sleep(2.2)
        for s in range(10):
            sh(f"input tap 540 {[1641, 1831, 2023, 2213][(s + tur) % 4]}"); time.sleep(.5); resim(f"h{tur}-{s:02d}"); time.sleep(4.2)
        time.sleep(2); yaz(f"sonuç {tur + 1}", satirlar()[:16]); resim(f"h{tur}-sonuc")
    dokun("PAYLAŞ", True, 3); resim("h-paylas"); yaz("paylaş", satirlar()[:10]); sh("input keyevent 4"); time.sleep(1.5)
    sh("input keyevent 4"); time.sleep(1.5); yaz("rekor satırı", satirlar()[:8]); cokme("hızlı oyun")
