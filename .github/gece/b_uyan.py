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
# Donma avı: çalarken her türlü geçişten sonra oynatıcı ve sözler akmayı sürdürüyor mu; tuşlar, kulaklık, bildirim
oynat("Gece Vapuru", ayarlar("off") + ['<string name="visualizer_style">off</string>', '<string name="particle_effect">off</string>']); resim("d-01"); yaz("oynatıcı:", akiyor())
def kontrol(ad): yaz(f"[{ad}]", akiyor()); resim("d-" + ad)
sh("input keyevent 3"); time.sleep(3); ac(); time.sleep(2); kontrol("ana-ekran-donus")
sh("input keyevent 223"); time.sleep(8); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(3); kontrol("ekran-kapandi-acildi")
for i in range(6): sh("input keyevent 3"); ac()
time.sleep(2); kontrol("hizli-gidis-gelis")
sh("settings put system accelerometer_rotation 0")
for r in (1, 0, 3, 0): sh(f"settings put system user_rotation {r}"); time.sleep(1.2)
time.sleep(2); kontrol("dondurme")
sh("cmd uimode night yes"); time.sleep(3); kontrol("gece-modu"); sh("cmd uimode night no"); time.sleep(3)
sh(f"am start -n {PKG}/.MainActivity --es shortcut desk"); time.sleep(4); yaz("masa saati", calma()); geri(); time.sleep(2); kontrol("masa-saatinden")
sh("cmd statusbar expand-notifications"); time.sleep(2); resim("d-bildirim"); dokun("Gece Vapuru", bekle=3); kontrol("bildirimden")
dokun("Sözler", True, 3); kontrol("sozler"); sh("input keyevent 3"); time.sleep(4); ac(); time.sleep(2); kontrol("sozler-donus")
sh("input keyevent 223"); time.sleep(6); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(3); kontrol("sozler-ekran")
sh("am start -a android.settings.SETTINGS"); time.sleep(3); sh("input keyevent 187"); time.sleep(2); sh("input keyevent 4"); time.sleep(1); ac(); time.sleep(2); kontrol("baska-uygulamadan")
sh("input keyevent 127"); time.sleep(2); yaz("duraklat:", calma()); sh("input keyevent 126"); time.sleep(3); kontrol("sozler-devam")
sh("settings put global always_finish_activities 1"); sh("input keyevent 3"); time.sleep(3); ac(); time.sleep(4); resim("d-etkinlik-silindi"); sh("input tap 400 2010"); time.sleep(2); kontrol("etkinlik-yeniden"); sh("settings put global always_finish_activities 0")
cokme("geçişler"); yaz(anr())
# Kulaklık ve bildirim tuşları (uygulama arkada)
sh("input keyevent 3"); time.sleep(2)
def tus(ad, k, bekle=2.5): sh(k); time.sleep(bekle); yaz(f"tuş {ad}:", calma(), baslik())
yaz("önce:", calma(), baslik()); tus("kulaklık 1", "input keyevent 79"); tus("kulaklık 1", "input keyevent 79"); tus("kulaklık 2", "input keyevent 79 79"); tus("kulaklık 3", "input keyevent 79 79 79")
tus("uzun basış", "input keyevent --longpress 79", 3); tus("sonraki", "input keyevent 87"); tus("önceki", "input keyevent 88"); tus("önceki", "input keyevent 88"); tus("durdur", "input keyevent 86"); tus("çal", "input keyevent 126")
sh("am broadcast -a android.media.AUDIO_BECOMING_NOISY"); time.sleep(2); yaz("kulaklık çıktı (durmalı):", calma()); tus("yeniden çal", "input keyevent 85")
# Uygulama son uygulamalardan atılınca çalma sürer; duraklatılıp atılınca servis kapanır, tuşla geri gelir
sh("input keyevent 187"); time.sleep(2); sh("input swipe 540 1200 540 200 150"); time.sleep(4); yaz("son uygulamalardan atıldı:", calma(), baslik())
sh("input keyevent 127"); time.sleep(1); sh(f"am kill {PKG}"); time.sleep(3); tus("süreç öldükten sonra çal", "input keyevent 126", 6); ac(); time.sleep(4); sh("input tap 400 2010"); time.sleep(2); kontrol("olumden-sonra")
cokme("tuşlar"); yaz(anr())
