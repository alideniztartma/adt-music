# Harf harf söz animasyonu: seçim, akış, sarma, duraklatma, kare yükü, video
def _ekran(ad, sn=6):
    sh(f"screenrecord --time-limit {sn} --bit-rate 12000000 /sdcard/{ad}.mp4", timeout=sn + 30); adb("pull", f"/sdcard/{ad}.mp4", f"{CIKTI}/{ad}.mp4")
def _sozac():
    ac(); time.sleep(4)
    if dokun("Kütüphane", True, 2) and dokun("İndirilenler", bekle=2.5) and dokun("Gece Vapuru", bekle=3):
        sh("input tap 400 2010"); time.sleep(2.5); return dokun("Sözler", True, 1.5)
ag(False)
# Eski kullanıcı: seçim yapılmadıysa ayar dosyasında yok, varsayılan kelime kelime
yaz("seçim öncesi ayar:", sh(f"grep -c lyrics_animation {DATA}/shared_prefs/adt_settings.xml").strip()); _sozac(); resim("h-00-varsayilan")
sh(f"dumpsys gfxinfo {PKG} reset"); time.sleep(6); _o = sh(f"dumpsys gfxinfo {PKG}"); yaz("KARE kelime kelime:", re.findall(r"(?:Total frames rendered|Janky frames|50th percentile|90th percentile|99th percentile): [^\n]*", _o)[:5])
sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
if dokun("Ayarlar", True, 2.5) and dokun("Sözler", bekle=2):
    resim("h-01-ayar"); dokun("Harf harf", True, 1.2); resim("h-02-secildi"); _ekran("h-onizleme", 4)
yaz("seçim sonrası:", sh(f"grep lyrics_animation {DATA}/shared_prefs/adt_settings.xml").strip()); cokme("ayar")
for _tema, _oyn in (("dark", "minimal"), ("light", "minimal"), ("dark", "apple")):
    ayar_koy("adt_settings", [a.replace(">light<", f">{_tema}<").replace(">minimal<", f">{_oyn}<") for a in AYAR] + ['<string name="lyrics_animation">letters</string>'])
    _sozac(); resim(f"h-10-{_tema}-{_oyn}"); _ekran(f"h-{_tema}-{_oyn}", 8)
    sh(f"dumpsys gfxinfo {PKG} reset"); time.sleep(6); _o = sh(f"dumpsys gfxinfo {PKG}"); yaz(f"KARE harf harf {_tema} {_oyn}:", re.findall(r"(?:Total frames rendered|Janky frames|50th percentile|90th percentile|99th percentile): [^\n]*", _o)[:5])
    cokme(f"harf harf {_tema} {_oyn}")
def _kare(ad, sn=6):
    sh(f"dumpsys gfxinfo {PKG} reset"); time.sleep(sn); yaz(ad, (re.search(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {PKG}")) or [0, "?"])[1], f"kare / {sn} sn")
ayar_koy("adt_settings", AYAR + ['<string name="lyrics_animation">letters</string>']); _sozac()
sh("input keyevent 127"); time.sleep(3); _kare("duraklatılmış, sözler açık:"); resim("h-20-durdu"); sh("input keyevent 126"); time.sleep(1)
sh("input swipe 540 1400 540 1000 200"); time.sleep(.5); sh("input tap 300 1100"); time.sleep(1); resim("h-21-satira-atla")
dokun("Sözler", True, 2); _kare("çalıyor, sözler kapalı:"); geri(); time.sleep(1); _kare("çalıyor, oynatıcı kapalı:")
sh("input keyevent 3"); time.sleep(2); _kare("çalıyor, uygulama arkada:"); cokme("durdur ve atla")
# Telefonun kendi "animasyonları kaldır" ayarı
sh("settings put global animator_duration_scale 0"); sh(f"am force-stop {PKG}"); _sozac(); resim("h-30-azaltilmis"); _ekran("h-azaltilmis", 5); sh("settings put global animator_duration_scale 1"); cokme("azaltılmış")
ag(True)
