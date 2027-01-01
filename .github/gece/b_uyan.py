# Görüşme açıkken çalma: gerçek arama (öykünücünün modemi) ve WhatsApp benzeri görüşme
def kip(): return (re.search(r"Actual mode = (\S+)|mMode\s*=\s*(\S+)|[Mm]ode\s*[:=]\s*(MODE_\w+|\d+)", sh("dumpsys audio")) or ["?"])[0][-40:]
def sesler():
    d = sh("dumpsys audio"); r = []
    u = sh(f"dumpsys package {PKG} | grep -m1 -E 'userId=|appId='"); uid = re.findall(r"\d+", u)[0] if re.findall(r"\d+", u) else "?"
    for l in d.splitlines():
        if "AudioPlaybackConfiguration" in l and f"u/pid:{uid}/" in l and "started" in l: r.append(re.sub(r".*(piid:\d+).*?(usage=\w+).*", r"\1 \2", l)[:60])
    m = [l.strip()[:80] for l in d.splitlines() if "muted player" in l.lower()]
    i = d.find("muted player"); 
    return r, m, (d[i:i+90].replace("\n", " ") if i >= 0 else "")
def ilerle(ad, sn=4):
    a = calma(); time.sleep(sn); b = calma()
    akti = "3" in b[0] or "PLAYING" in b[0]
    yaz(f"{ad}: {'ÇALIYOR' if akti else 'SUSUYOR'}", a, "->", b, "kip", kip(), "ses", sesler())
def odaklar(): return [l.strip()[:130] for l in sh("dumpsys audio").splitlines() if "-- pack:" in l or "source:" in l and "gain:" in l][:4]
def kulak(k): sh(f"cmd media_session dispatch {k}"); time.sleep(1.5)
def emu(*a): r = adb("emu", *a).strip(); time.sleep(1); return r
def voip(x): sh(f"am start -n com.alideniz.deneme/.Gorusme {x}"); 
def tur(surum):
    yaz("=======", surum, sh(f"dumpsys package {PKG} | grep -m1 versionName").strip(), "android", sh("getprop ro.build.version.release").strip())
    sh("input keyevent 224; wm dismiss-keyguard"); oynat("Gece Vapuru", ayarlar("off")); ilerle("başta")
    sh("input keyevent 3"); time.sleep(1)
    yaz("gelen arama", emu("gsm", "call", "5551234")); time.sleep(4); ilerle("TELEFON ÇALARKEN", 3); resim(f"a-{surum}-zil")
    yaz("aç", emu("gsm", "accept", "5551234")); sh("input keyevent 5"); time.sleep(3); ilerle("TELEFONDA KONUŞURKEN"); yaz(odaklar()); resim(f"a-{surum}-gorusme")
    kulak("pause"); ilerle("görüşmede elle durdur", 2); kulak("play"); time.sleep(1); ilerle("GÖRÜŞMEDE ELLE BAŞLAT")
    kulak("next"); ilerle("görüşmede sonraki", 4)
    yaz("kapat", emu("gsm", "cancel", "5551234")); time.sleep(4); ilerle("görüşme bitince"); yaz(odaklar()); cokme(surum + " telefon")
    # Kullanıcı durdurduysa arama başlatmasın
    kulak("pause"); emu("gsm", "call", "5551235"); time.sleep(3); emu("gsm", "accept", "5551235"); sh("input keyevent 5"); time.sleep(3); ilerle("duruyorken arama geldi (susmalı)", 3); emu("gsm", "cancel", "5551235"); time.sleep(4); ilerle("sonra (susmalı)", 2); kulak("play"); time.sleep(1)
    # Reddedilen arama: zil bitince sürsün
    emu("gsm", "call", "5551236"); time.sleep(3); emu("gsm", "cancel", "5551236"); time.sleep(3); ilerle("açılmayan aramadan sonra", 3)
    for ad, x in (("WhatsApp gibi", ""), ("önce odağı alan", "--ez onceodak true"), ("odağı tümden alan", "--ez tam true"), ("önce tümden odak", "--ez tam true --ez onceodak true")):
        voip(x); time.sleep(5); ilerle(ad + " görüşmede"); yaz(odaklar()); kulak("pause"); kulak("play"); time.sleep(1); ilerle(ad + " durdur-başlat", 3)
        voip("--ez bitir true"); time.sleep(5); ilerle(ad + " bitince", 3)
        if "3" not in calma()[0] and "PLAYING" not in calma()[0]: kulak("play"); time.sleep(1)
    yaz("bitince odak", odaklar()); cokme(surum + " uygulama görüşmesi")
    # Görüşme yokken başka uygulama sesi alınca müzik eskisi gibi sussun
    yaz("ön plan servisi:", [l.strip()[:90] for l in sh(f"dumpsys activity services {PKG}").splitlines() if "isForeground" in l][:3])
yaz(adb("install", "-r", next(os.path.join(k, f) for k, _, fs in os.walk("deneme") for f in fs if f.endswith(".apk"))).strip()[-60:])
sh("settings put system screen_off_timeout 600000")
tur("yeni")
yaz("KULAKLIK (2.8.2):"); kulak("headsethook"); time.sleep(1); ilerle("1 dokunuş", 2); kulak("headsethook"); time.sleep(1); ilerle("1 dokunuş daha", 2)
yaz("ekran kapalı:"); sh("input keyevent 223"); emu("gsm", "call", "5551237"); time.sleep(3); emu("gsm", "accept", "5551237"); sh("input keyevent 5"); time.sleep(4); ilerle("ekran kapalıyken telefonda", 8); emu("gsm", "cancel", "5551237"); time.sleep(4); ilerle("bitince", 3); cokme("ekran kapalı")
yaz(adb("install", "-r", "-d", ESKI, timeout=240).strip()[-90:]); tur("eski")
yaz("günlük", adb("logcat", "-d", "-s", "DENEME:I")[-1500:])
