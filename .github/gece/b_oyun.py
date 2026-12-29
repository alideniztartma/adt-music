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
# 3 kat hızda, 4 sn geçişle, ekran kapalı uzun çalma; sonra sözler açık uzun süre; duraklatınca kilit bırakılıyor mu
def ayakta(): sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(1.5)
def kilit(): return [l.strip()[:90] for l in sh("dumpsys power").splitlines() if "WAKE_LOCK" in l and "ExoPlayer" in l]
def baslat(sarki, ek=()):
    ayakta(); ayar_koy("adt_settings", [a for a in AYAR if "player_style" not in a] + ayarlar("off") + list(ek)); ac(); time.sleep(4); dokun("Kütüphane", True, 2); dokun("İndirilenler", bekle=2.5); dokun(sarki, bekle=3); sh("input tap 400 2010"); time.sleep(2)
ag(False); baslat("Portakal Bahçesi", ['<float name="playback_speed" value="3.0" />']); AY = None
sh("input keyevent 3; input keyevent 223"); time.sleep(2)
for i in range(10): time.sleep(20); yaz(i, baslik(), calma(), "bellek", bellek())
yaz("kilit çalarken", kilit()); sh("input keyevent 127"); time.sleep(5); yaz("ekran kapalı 127 sonrası (durmalı):", calma(), "kilit", kilit(), "işlemci %", cpu(20)); sh("input keyevent 126"); time.sleep(3); yaz("126 (çalmalı):", calma())
ayakta(); ac(); time.sleep(3); yaz("dönünce:", akiyor()); resim("a-donus"); cokme("üç kat"); yaz(anr())
baslat("Yarım Kalan"); 
dokun("Kapak", True, 1); sh(f"am start -n {PKG}/.MainActivity --ez open_player true"); time.sleep(2); dokun("Sözler", True, 3); resim("a-soz0")
for i in range(6): yaz("sözler ekranı", i, akiyor(), "bellek", bellek()); time.sleep(20)
resim("a-sozler"); cokme("sözler uzun"); yaz(anr())
