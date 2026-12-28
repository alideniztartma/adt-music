# Klibi izle, söz çevirisi, şarkı kartı, ana sayfa
def ekran(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def ust(): return (re.search(r"topResumedActivity[^\n]*", sh("dumpsys activity activities")) or ["yok"])[0][-90:]
def menude(metin, bekle=2.5):
    if not dokun("Seçenekler", bekle=2): return False
    if bul(metin) is None: sh("input swipe 540 1900 540 1000 250"); time.sleep(1.2)
    return dokun(metin, bekle=bekle)
oynat("Gece Vapuru", ayarlar("off")); resim("m-00-oynatici")
a = calma(); yaz("klipten önce", a)
if menude("Klibi izle", 6):
    resim("m-01-klip"); yaz("klip ekranı:", ust(), "müzik:", calma(), "inen", SAYAC)
    time.sleep(4); resim("m-02-klip-duz"); sh("input tap 540 1100"); time.sleep(.8); resim("m-03-dugmeler"); yaz(ekran()[:20])
    if dokun("Yan çevir", bekle=3.5): resim("m-04-yan"); sh("input tap 1100 300"); time.sleep(.8); resim("m-05-yan-dugme")
    p = bul("Dik çevir")
    if p is None: sh("input tap 1100 300"); time.sleep(.6)
    dokun("Dik çevir", bekle=3); cokme("klip dönme")
    sh("input keyevent 3"); time.sleep(3); resim("m-06-kucuk-pencere"); yaz("küçük pencere:", "pinned" in sh("dumpsys activity activities"), ust()); cokme("küçük pencere")
    ac(); time.sleep(3); resim("m-07-geri-donus"); yaz("geri dönünce", ust())
    sh(f"am start -n {PKG}/.ClipActivity"); time.sleep(1); cokme("klip ekranı boş açılış")
sh(f"am force-stop {PKG}")
oynat("Gece Vapuru", ayarlar("off")); time.sleep(3); a = calma()
if menude("Klibi izle", 9):
    b = calma(); sh("input keyevent 4"); time.sleep(3); c = calma(); yaz("klip öncesi/sırası/sonrası müzik:", a, b, c); resim("m-08-klipten-sonra")
    yaz("ekranda", ust())
cokme("klip kapatma")
# İnternetsiz: anlaşılır mesaj
ag(False)
if menude("Klibi izle", 2.5): resim("m-09-internetsiz")
ag(True); cokme("internetsiz klip")
# Şarkı kartı
if menude("Paylaş", 4):
    resim("m-10-kart"); dokun("Koyu", True, 1.5); resim("m-11-kart-koyu"); dokun("Açık", True, 1.5); resim("m-12-kart-acik")
    if dokun("Görsel olarak paylaş", bekle=5):
        resim("m-13-paylas"); f = sh(f"ls -t {DATA}/cache/shared").split(); yaz("görsel:", f[:3])
        if f: adb("pull", f"{DATA}/cache/shared/{f[0]}", "/tmp/kart.png"); im = Image.open("/tmp/kart.png"); yaz("ölçü", im.size); im.convert("RGB").save(f"{CIKTI}/m-kart.jpg", quality=88)
        geri(); geri()
cokme("şarkı kartı")
# Söz çevirisi (gerçek çeviri ucu)
sh(f"am force-stop {PKG}"); time.sleep(1)
for e in ("", "-wal", "-shm"):
    try: os.remove("/tmp/g.db" + e)
    except OSError: pass
    adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/g.db" + e)
_en = ["The night boat is leaving the harbour", "Lights are falling on the water", "Tell me your name before the morning", "I will be waiting by the sea", "The city gets smaller behind us", "And nobody knows where we go"]
_l = "\n".join(f"[{m // 60:02d}:{m % 60:02d}.00]{s}" for m, s in zip(range(2, 200, 5), _en * 7))
_c = sqlite3.connect("/tmp/g.db"); _c.execute("INSERT OR REPLACE INTO lyrics(songId,synced,plain,fetchedAt) VALUES('sample00000',?,NULL,?)", (_l, int(time.time() * 1000))); _c.commit(); _c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); _c.close()
sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm"); adb("push", "/tmp/g.db", f"{DATA}/databases/adt_music.db"); _o = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {_o}:{_o} {DATA}/databases; restorecon -R {DATA}")
for an in ("letters", "word"):
    oynat("Gece Vapuru", ayarlar("off") + ['<boolean name="lyrics_translate" value="true" />', f'<string name="lyrics_animation">{an}</string>']); dokun("Sözler", True, 5); resim(f"m-20-ceviri-{an}")
yaz("çeviri dosyası:", sh(f"cat {DATA}/cache/lyrics_tr/*")[:400]); dokun("Söz ayarı", bekle=2.5); sh("input swipe 540 1900 540 900 250"); time.sleep(1); resim("m-21-soz-ayari")
dokun("Türkçesini göster", bekle=2); geri(); resim("m-22-kapali"); cokme("çeviri")
# Türkçe sözde çeviri çıkmamalı
veri_koy(); oynat("Gece Vapuru", ayarlar("off") + ['<boolean name="lyrics_translate" value="true" />']); dokun("Sözler", True, 6); resim("m-23-turkce-soz"); cokme("türkçe söz")
# Ana sayfa ve raflar
ayar_koy("adt_settings", AYAR); ac(); time.sleep(5); resim("m-30-ana"); sh("input swipe 540 1700 540 700 300"); time.sleep(1.2); resim("m-31-ana-2"); sh("input swipe 540 1700 540 700 300"); time.sleep(1.2); resim("m-32-ana-3")
dokun("Kütüphane", True, 2); sh("input swipe 540 1700 540 500 300"); time.sleep(1); sh("input swipe 540 1700 540 500 300"); time.sleep(1); resim("m-33-akilli")
ayar_koy("adt_settings", [a.replace(">light<", ">dark<") for a in AYAR]); ac(); time.sleep(4); sh("input swipe 540 1700 540 700 300"); time.sleep(1.2); resim("m-34-ana-koyu"); cokme("ana sayfa")
