from PIL import ImageChops
def kareal():
    p = "/tmp/f.png"; open(p, "wb").write(adb("exec-out", "screencap", "-p", bin=True)); return Image.open(p).convert("L")
def akiyor(sn=2.6):
    """Ekranda (durum çubuğu dışında) bir şey değişiyor mu; oynatıcı gerçekten çalarken değişmiyorsa donmuştur."""
    a0 = calma(); a = kareal(); time.sleep(sn); b = kareal(); a1 = calma()
    if a.size != b.size: return "boyut değişti"
    w, h = a.size; k = ImageChops.difference(a.crop((0, 120, w, h - 140)), b.crop((0, 120, w, h - 140))); n = sum(k.histogram()[12:])
    return f"{'AKIYOR' if n > 40 else '!!! DURUYOR'} ({n}) çalma {a0} -> {a1}"
def baslik(): return (re.search(r"description=([^\n]*)", sh("dumpsys media_session")) or [0, "?"])[1][:60]
def bellek():
    m = re.search(r"TOTAL PSS:\s+(\d+)", sh(f"dumpsys meminfo {PKG}")); return int(m.group(1)) // 1024 if m else 0
def anr():
    l = adb("logcat", "-d", "-v", "brief"); s = [int(x) for x in re.findall(r"Skipped (\d+) frames", l)]
    return f"ANR {l.count('ANR in ' + PKG)}, atlanan {s[:12]}"
# Kulaklık tuşu (79), oynat/duraklat tuşu (85), Bluetooth komutları; uygulama önde, arkada, ekran kapalı; sonra sözlerde akış
def tus(ad, k, bekle=2.6): sh(k); time.sleep(bekle); yaz(f"{ad}:", calma(), baslik())
def dizi(ad):
    yaz(f"--- {ad}", calma(), baslik()); tus("1 dokunuş (durmalı)", "input keyevent 79"); tus("1 dokunuş (çalmalı)", "input keyevent 79"); tus("2 dokunuş (sonraki)", "input keyevent 79 79"); tus("3 dokunuş (önceki)", "input keyevent 79 79 79")
    tus("85 (durmalı)", "input keyevent 85"); tus("85 (çalmalı)", "input keyevent 85"); tus("127 (durmalı)", "input keyevent 127"); tus("126 (çalmalı)", "input keyevent 126")
oynat("Kırık Plak", ayarlar("off")); dizi("ekranda"); sh("input keyevent 3"); time.sleep(2); dizi("arkada"); sh("input keyevent 223"); time.sleep(3); dizi("ekran kapalı")
tus("uzun basış 85", "input keyevent --longpress 85", 3); yaz("çalma sürüyor mu", calma())
sh("am broadcast -a android.media.AUDIO_BECOMING_NOISY"); time.sleep(2); yaz("kulaklık çıktı (durmalı):", calma()); tus("85 (çalmalı)", "input keyevent 85")
sh("input keyevent 127"); time.sleep(1); sh(f"am kill {PKG}"); time.sleep(3); yaz("süreç", sh(f"pidof {PKG}").strip() or "yok"); tus("kapalıyken 85 (çalmalı)", "input keyevent 85", 7)
sh("input keyevent 224; wm dismiss-keyguard"); ac(); time.sleep(4); cokme("tuşlar"); yaz(anr())
sh("settings put secure immersive_mode_confirmations confirmed"); oynat("Gece Vapuru", ayarlar("off"))
def kontrol(ad): yaz(f"[{ad}]", akiyor()); resim("e-" + ad)
sh(f"am start -n {PKG}/.MainActivity --es shortcut desk"); time.sleep(4); sh("input tap 1000 180"); time.sleep(1); 
if "DeskClock" in sh("dumpsys activity activities | grep topResumed"): dokun("Masa saatini kapat", True, 2)
kontrol("masa-saatinden"); dokun("Sözler", True, 3); kontrol("sozler"); sh("input keyevent 3"); time.sleep(4); ac(); time.sleep(2); kontrol("sozler-donus")
sh("input keyevent 223"); time.sleep(6); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(3); kontrol("sozler-ekran"); sh("input keyevent 127"); time.sleep(2); sh("input keyevent 126"); time.sleep(2); kontrol("sozler-devam"); cokme("sözler"); yaz(anr())
# Bildirimdeki düğmeler (Android 12 ve öncesinde tuş olayı olarak gelir)
sh("input keyevent 3"); time.sleep(2); sh("cmd statusbar expand-notifications"); time.sleep(3); resim("e-bildirim")
def ilk(*ad):
    for a in ad:
        p = bul(a, True)
        if p: sh(f"input tap {p[0]} {p[1]}"); return a
    return "BULUNAMADI"
yaz("bildirim önce:", calma(), baslik())
yaz("bildirimde", ilk("Pause", "Duraklat")); time.sleep(1.5); yaz(" (durmalı)", calma())
yaz("bildirimde", ilk("Play", "Oynat", "Çal")); time.sleep(1.5); yaz(" (çalmalı)", calma())
yaz("bildirimde", ilk("Seek to previous item", "Previous track", "Önceki", "Önceki öğeye git")); time.sleep(2); yaz(" (önceki/başa)", calma(), baslik())
yaz("düğmeler:", [n.get("content-desc") for n in (agac() or ET.fromstring("<a/>")).iter("node") if n.get("clickable") == "true" and n.get("content-desc")][:20]); cokme("bildirim")
