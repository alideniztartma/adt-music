sh("dumpsys battery set level 80; dumpsys battery set ac 1")
sh("svc data disable"); time.sleep(2)
oynat("Gece Vapuru", ayarlar("cover")); time.sleep(6); resim("k-ilk")
yaz("ağ:", [l.strip()[:260] for l in sh("dumpsys connectivity").splitlines() if "NetworkAgentInfo" in l and "WIFI" in l][:2]); yaz("istek:", SAYAC); yaz("günlük:", [l[:220] for l in adb("logcat", "-d", "-s", "ADTKLIP").splitlines()][:14])
# Sonraki şarkı: sabit resimli klip kapağa dönmeli
sh("input keyevent 87"); time.sleep(9); resim("k-sabit"); yaz("sabit klip kaydı:", sh(f"cat {DATA}/shared_prefs/adt_clips.xml")[-300:]); sh("input keyevent 88"); sh("input keyevent 88"); time.sleep(6)
for stil in ("apple", "glass", "neon", "brutal", "vinyl"):
    oynat("Gece Vapuru", ayarlar("back" if stil == "apple" else "cover", stil)); time.sleep(5); resim(f"k-stil-{stil}")
oynat("Gece Vapuru", ayarlar("cover", "apple")); time.sleep(5); resim("k-stil-apple-kapakta")
if dokun("Seçenekler", bekle=2, son=True):
    sh("input swipe 540 1900 540 900 200"); time.sleep(1); resim("k-menu"); dokun("Bu şarkıda hareketli kapağı kapat", bekle=2.5); resim("k-kapatildi")
cokme("stiller")
sh(f"rm -f {DATA}/shared_prefs/adt_clips.xml")
# Pil tasarrufu ve düşük pil
sh("dumpsys battery unplug; dumpsys battery set level 9"); time.sleep(3)
if bul("No, thanks"): dokun("No, thanks", bekle=1.5)
SAYAC.clear(); oynat("Gece Vapuru", ayarlar("cover")); time.sleep(6); resim("k-dusuk-pil"); yaz("düşük pilde istek", SAYAC); sh("dumpsys battery reset")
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
adb("logcat", "-c"); oynat("Nalan", ayarlar("back")); time.sleep(12); resim("k-gercek"); yaz("GERÇEK:", "\n".join([l[:200] for l in adb("logcat", "-d", "-s", "ADTKLIP").splitlines() if "	at " not in l][:12])); yaz(sh(f"cat {DATA}/shared_prefs/adt_clips.xml")[-300:]); cokme("gerçek klip")
