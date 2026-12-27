# Donma: kullanıcının ayarlarıyla (1,25x, +4 ton, yıldızlar, harf harf) ekrandaki saniye gerçek konumu izliyor mu
import random
def _ses():
    o = sh("dumpsys media_session"); m = re.search(r"state=PlaybackState \{state=(\w+)\(?\d*\)?, position=(\d+), buffered position=\d+, speed=([\d.]+), updated=(\d+)", o)
    if not m: return ("yok", 0)
    up = float(sh("cat /proc/uptime").split()[0]) * 1000; p = int(m.group(2)) + (up - int(m.group(4))) * float(m.group(3)) if m.group(1) == "PLAYING" else int(m.group(2))
    return m.group(1), p / 1000
def _ekran_sn():
    t = agac()
    if t is None: return None
    for n in t.iter("node"):
        v = n.get("text") or ""
        if re.fullmatch(r"\d:\d\d", v): return int(v[0]) * 60 + int(v[2:])
_sorun = 0
def _bak(ad):
    global _sorun
    r = []
    for _ in range(3): r.append((_ses(), _ekran_sn(), _ses())); time.sleep(.4)
    fark = [round((a[1] + b[1]) / 2 - e, 1) if e is not None else None for a, e, b in r]
    kotu = r[-1][0][0] == "PLAYING" and all(f is None or abs(f) > 3.5 for f in fark)
    _sorun += kotu; yaz(("!!! EKRAN GERİDE " if kotu else "tamam ") + ad, r[-1][0][0], "fark sn", fark)
    if kotu: resim("d-sorun-" + ad.replace(" ", "-"))
ag(False)
ayar_koy("adt_settings", [a.replace(">light<", ">dark<") for a in AYAR] + ['<string name="lyrics_animation">letters</string>', '<string name="lyrics_align">center</string>', '<float name="playback_speed" value="1.25" />', '<float name="pitch_semitones" value="4.0" />', '<string name="particle_effect">stars</string>', '<string name="background_motion">normal</string>'])
ac(); time.sleep(4); dokun("Kütüphane", True, 2); dokun("İndirilenler", bekle=2.5); dokun("Gece Vapuru", bekle=3); sh("input tap 400 2010"); time.sleep(2.5); dokun("Sözler", True, 2)
resim("d-00"); _bak("başlangıç")
sh(f"screenrecord --time-limit 8 --bit-rate 8000000 /sdcard/d.mp4", timeout=40); adb("pull", "/sdcard/d.mp4", f"{CIKTI}/d-akis.mp4")
def _dugme(): p = bul("Duraklat") or bul("Çal", True); sh(f"input tap {p[0]} {p[1]}") if p else None; return p
_p = bul("Duraklat") or (540, 1940)
OL = {
  "hızlı duraklat çal": lambda: [sh(f"input tap {_p[0]} {_p[1]}") for _ in range(4)],
  "medya tuşu": lambda: (sh("input keyevent 127"), sh("input keyevent 126")),
  "ana ekran ve dönüş": lambda: (sh("input keyevent 3"), time.sleep(2), ac(), time.sleep(1.5)),
  "simgeden açma": lambda: (sh("input keyevent 3"), time.sleep(.5), sh(f"am start -n {PKG}/.LauncherOrange -a android.intent.action.MAIN -c android.intent.category.LAUNCHER"), time.sleep(1.5)),
  "bildirimden açma": lambda: (sh("input keyevent 3"), time.sleep(.3), sh(f"am start -n {PKG}/.MainActivity --ez open_player true"), time.sleep(1.5)),
  "ekranı kapat aç": lambda: (sh("input keyevent 223"), time.sleep(3), sh("input keyevent 224"), sh("wm dismiss-keyguard"), time.sleep(1.5)),
  "sarma": lambda: (sh("input tap 500 1717"), time.sleep(.6)),
  "geri sarma": lambda: (sh("input tap 200 1717"), time.sleep(.6)),
  "başka uygulama": lambda: (sh("am start -a android.settings.SETTINGS"), time.sleep(2), sh("input keyevent 4"), time.sleep(1), ac(), time.sleep(1.5)),
  "karanlık değişimi": lambda: (sh("cmd uimode night yes"), time.sleep(1), sh("cmd uimode night no"), time.sleep(1.5)),
}
random.seed(7)
for tur in range(3):
    for ad in random.sample(list(OL), len(OL)):
        OL[ad]()
        if _ses()[0] != "PLAYING": sh("input keyevent 126"); time.sleep(1)
        time.sleep(1); _bak(ad)
yaz("SORUN SAYISI", _sorun); cokme("donma turu")
# Telefon çok yavaşlayınca (işlemci meşgul) söz geri gidiyor mu: kaydı sonra kare kare bakılır
[subprocess.Popen(["adb", "shell", "timeout 14 sh -c 'while :; do :; done'"]) for _ in range(4)]
sh("screenrecord --time-limit 10 --bit-rate 8000000 /sdcard/y.mp4", timeout=60); time.sleep(4); adb("pull", "/sdcard/y.mp4", f"{CIKTI}/d-yavas.mp4"); _bak("yavaşlıktan sonra"); cokme("yavaş")
ag(True)
