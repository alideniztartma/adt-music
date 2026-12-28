sh("dumpsys battery set level 80; dumpsys battery set ac 1")
sh("svc data disable"); time.sleep(2)
for mod in ("off", "cover", "back"):
    oynat("Gece Vapuru", ayarlar(mod)); time.sleep(5); resim(f"k-{mod}-1"); once = json_sayac = {k: list(v) for k, v in SAYAC.items()}
    yaz(f"[{mod}] işlemci % (uygulama, çözücü):", cpu(), "kare/6 sn:", kare_say(), "çalma", calma(), "inen", SAYAC)
    time.sleep(12); resim(f"k-{mod}-2"); yaz(f"[{mod}] iki döngü sonra inen", SAYAC)
    if mod != "off":
        sh("input keyevent 127"); time.sleep(1.5); yaz(f"[{mod}] duraklatınca kare/4 sn:", kare_say(4), "işlemci", cpu(6)); sh("input keyevent 126"); time.sleep(1.5)
        dokun("Sözler", True, 2.5); resim(f"k-{mod}-soz"); yaz(f"[{mod}] sözlerde klip:", "live-cover" in ET.tostring(agac(), encoding="unicode")); dokun("Sözler", True, 2); time.sleep(3); resim(f"k-{mod}-soz-sonra")
        sh("input keyevent 3"); time.sleep(3); yaz(f"[{mod}] arka planda işlemci:", cpu(8)); ac(); time.sleep(4); resim(f"k-{mod}-donus")
    cokme(f"klip {mod}")
sh("screenrecord --time-limit 8 --bit-rate 6000000 /sdcard/k.mp4", timeout=40); adb("pull", "/sdcard/k.mp4", f"{CIKTI}/k-arka.mp4")
yaz("günlük:", [l for l in adb("logcat", "-d", "-s", "ADTKLIP").splitlines()][-8:])
# Sonraki şarkı: sabit resimli klip kapağa dönmeli
sh("input keyevent 87"); time.sleep(9); resim("k-sabit"); yaz("sabit klip kaydı:", sh(f"cat {DATA}/shared_prefs/adt_clips.xml")[-300:]); sh("input keyevent 88"); sh("input keyevent 88"); time.sleep(6)
for stil in ("apple", "glass", "neon", "brutal", "vinyl"):
    oynat("Gece Vapuru", ayarlar("back" if stil == "apple" else "cover", stil)); time.sleep(5); resim(f"k-stil-{stil}")
oynat("Gece Vapuru", ayarlar("cover", "apple")); time.sleep(5); resim("k-stil-apple-kapakta")
if dokun("Seçenekler", bekle=2):
    sh("input swipe 540 1900 540 900 200"); time.sleep(1); resim("k-menu"); dokun("Bu şarkıda hareketli kapağı kapat", bekle=2.5); resim("k-kapatildi")
cokme("stiller")
sh(f"rm -f {DATA}/shared_prefs/adt_clips.xml")
# Pil tasarrufu ve düşük pil
sh("dumpsys battery unplug; dumpsys battery set level 9"); SAYAC.clear(); oynat("Gece Vapuru", ayarlar("cover")); time.sleep(6); resim("k-dusuk-pil"); yaz("düşük pilde istek", SAYAC); sh("dumpsys battery reset")
# Koyu tema
ayar_koy("adt_settings", [a.replace(">light<", ">dark<") for a in AYAR] + ayarlar("back")); ac(); time.sleep(4); dokun("Kütüphane", True, 2); dokun("İndirilenler", bekle=2.5); dokun("Gece Vapuru", bekle=3); sh("input tap 400 2010"); time.sleep(7); resim("k-koyu")
cokme("koyu")
# Gerçek yol: YouTube Music araması + YouTube akışı (ses telefondaki deneme melodisi)
sh(f"am force-stop {PKG}"); time.sleep(1)
for e in ("", "-wal", "-shm"):
    try: os.remove("/tmp/g.db" + e)
    except OSError: pass
    adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/g.db" + e)
_c = sqlite3.connect("/tmp/g.db"); _c.execute("UPDATE songs SET title='Nalan', artist='Emir Can İğrek', duration=200 WHERE id='sample00000'"); _c.commit(); _c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); _c.close()
sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm"); adb("push", "/tmp/g.db", f"{DATA}/databases/adt_music.db"); _o = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {_o}:{_o} {DATA}/databases; restorecon -R {DATA}")
adb("logcat", "-c"); oynat("Nalan", ayarlar("back")); time.sleep(12); resim("k-gercek"); yaz("GERÇEK:", "\n".join(adb("logcat", "-d", "-s", "ADTKLIP").splitlines()[-12:])); yaz(sh(f"cat {DATA}/shared_prefs/adt_clips.xml")[-300:]); cokme("gerçek klip")
