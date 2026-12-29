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
# Bluetooth yolu: tuş doğrudan medya oturumuna gider (cmd media_session dispatch), ekran açık ve kapalı
def tus(ad, k, bekle=2.6): sh(k); time.sleep(bekle); yaz(f"{ad}:", calma(), baslik())
def dizi(ad):
    yaz(f"--- {ad}", calma(), baslik())
    for a, k in (("duraklat (durmalı)", "pause"), ("çal (çalmalı)", "play"), ("aç/kapa (durmalı)", "play-pause"), ("aç/kapa (çalmalı)", "play-pause"), ("kulaklık (durmalı)", "headsethook"), ("kulaklık (çalmalı)", "headsethook"), ("sonraki", "next"), ("önceki", "previous")): tus(a, f"cmd media_session dispatch {k}")
    tus("iki dokunuş (sonraki)", "cmd media_session dispatch headsethook & cmd media_session dispatch headsethook; wait")
oynat("Kırık Plak", ayarlar("off")); dizi("ekranda"); sh("input keyevent 3"); sh("input keyevent 223"); time.sleep(4); dizi("ekran kapalı")
sh("dumpsys battery unplug; dumpsys deviceidle force-idle"); time.sleep(2); dizi("uyku modunda"); sh("dumpsys deviceidle unforce; dumpsys battery reset"); cokme("tuşlar")
