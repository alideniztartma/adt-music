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
# Arka planda uzun çalma: ekran kapalı, uyku modu, internetsiz; pil (işlemci), bellek, şarkı geçişi, sıra sonu
def baslat(ek=()):
    oynat("Gece Vapuru", ayarlar("off") + list(ek))
ag(False); baslat(); sh("input keyevent 3; input keyevent 223"); time.sleep(5)
yaz("arka plan işlemci %:", cpu(40), "çalma", calma(), "bellek", bellek())
sh("dumpsys battery unplug; dumpsys deviceidle force-idle"); time.sleep(3); a = calma(); time.sleep(45); yaz("uyku modunda:", sh("dumpsys deviceidle get deep").strip(), a, "->", calma(), "işlemci %", cpu(30))
yaz("kilitler:", [l.strip()[:120] for l in sh("dumpsys power").splitlines() if "WAKE_LOCK" in l and "10" in l][:5])
once = baslik(); time.sleep(75); yaz("ekran kapalı şarkı geçişi:", once, "->", baslik(), calma()); sh("dumpsys deviceidle unforce; dumpsys battery reset")
sh("input keyevent 127"); time.sleep(3); yaz("duraklatılmış arka plan işlemci %:", cpu(25), "kilit", [l.strip()[:90] for l in sh("dumpsys power").splitlines() if "WAKE_LOCK" in l and "ExoPlayer" in l]); sh("input keyevent 126")
cokme("arka plan"); yaz(anr())
# Hızlandırıp 3x çal: on şarkı ekran kapalı, geçişler; sonra sıra sonu
baslat(['<float name="playback_speed" value="3.0" />', '<int name="crossfade_sec" value="4" />']); sh("input keyevent 3; input keyevent 223")
for i in range(9): time.sleep(20); yaz(i, baslik(), calma(), "bellek", bellek())
sh("input keyevent 224; wm dismiss-keyguard"); ac(); time.sleep(3); yaz("dönünce:", akiyor()); resim("a-donus"); cokme("üç kat"); yaz(anr())
# Sözler açık 2,5 dakika
baslat(); dokun("Sözler", True, 3)
for i in range(5): yaz("sözler", i, akiyor(), "bellek", bellek()); time.sleep(22)
resim("a-sozler"); cokme("sözler uzun"); yaz(anr())
# İnternetsiz: inmemiş şarkıya dokun, sonra inmişe; internet gelince takılı kalmasın
sh(f"am force-stop {PKG}"); ac(); time.sleep(4); dokun("Kütüphane", True, 2); dokun("Beğenilenler", bekle=2.5); sh("input swipe 540 1700 540 500 300"); time.sleep(1); sh("input swipe 540 1700 540 500 300"); time.sleep(1.5); resim("a-liste")
dokun("Deneme Şarkısı", bekle=5); yaz("inmemiş şarkı:", calma(), baslik()); resim("a-inmemis"); ag(True); time.sleep(25); yaz("internet gelince:", calma(), baslik()); resim("a-internet"); cokme("internetsiz"); yaz(anr())
