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
def oynuyor(): d = calma()[0]; return "3" in d or "PLAYING" in d
def cikar(): yaz("  kulaklık çıktı:", sh("am broadcast -a android.media.AUDIO_BECOMING_NOISY").strip()[-60:]); time.sleep(1.5)
def dene(ad):
    ac(); time.sleep(3); ilerle(ad, 2); dokun("Duraklat", bekle=1.5); ilerle(ad + " ekrandan durdur (susmalı)", 2); dokun("Çal", True, bekle=2); ilerle(ad + " ekrandan başlat (çalmalı)", 2); resim("c-" + re.sub(r"\W+", "-", ad))
    cikar(); ilerle(ad + " kulaklık çıkınca (susmalı)", 2); dokun("Çal", True, bekle=2); ilerle(ad + " yeniden başlat (çalmalı)", 2)
yaz(adb("install", "-r", next(os.path.join(k, f) for k, _, fs in os.walk("deneme") for f in fs if f.endswith(".apk"))).strip()[-60:])
sh("settings put system screen_off_timeout 600000; input keyevent 224; wm dismiss-keyguard")
oynat("Gece Vapuru", ayarlar("off") + ['<string name="lyrics_placement">preview</string>', '<string name="corner_style">round</string>']); dene("arama yokken")
emu("gsm", "call", "5551234"); time.sleep(4); emu("gsm", "accept", "5551234"); sh("input keyevent 5"); time.sleep(3); dene("telefonda"); emu("gsm", "cancel", "5551234"); time.sleep(4); ilerle("telefon bitince (çalmalı)", 2)
voip("--ez tam true --ez onceodak true"); time.sleep(5); dene("uygulama görüşmesinde"); cikar(); voip("--ez bitir true"); time.sleep(5); ilerle("kulaklık çıkıp görüşme bitince (susmalı)", 3)
emu("gsm", "call", "5551234"); time.sleep(3); emu("gsm", "accept", "5551234"); sh("input keyevent 5"); time.sleep(3); ilerle("kulaklık çıkıp durmuşken arama (susmalı)", 2); emu("gsm", "cancel", "5551234"); time.sleep(3)
cokme("kulaklık ve ekran düğmeleri")
