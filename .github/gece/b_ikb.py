# Klibi izle, söz çevirisi, şarkı kartı, ana sayfa
def ekran(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def ust(): return (re.search(r"topResumedActivity[^\n]*", sh("dumpsys activity activities")) or ["yok"])[0][-90:]
def menude(metin, bekle=2.5):
    if not dokun("Seçenekler", bekle=2): return False
    if bul(metin) is None: sh("input swipe 540 1900 540 1000 250"); time.sleep(1.2)
    return dokun(metin, bekle=bekle)
# Söz çevirisi (gerçek çeviri ucu)
def sozkoy(_en):
    sh(f"am force-stop {PKG}"); time.sleep(1)
    for e in ("", "-wal", "-shm"):
        try: os.remove("/tmp/g.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/g.db" + e)
    _l = "\n".join(f"[{m // 60:02d}:{m % 60:02d}.00]{s}" for m, s in zip(range(2, 200, 5), _en * 7))
    _c = sqlite3.connect("/tmp/g.db"); _c.execute("INSERT OR REPLACE INTO lyrics(songId,synced,plain,fetchedAt) VALUES('sample00000',?,NULL,?)", (_l, int(time.time() * 1000))); _c.commit(); _c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); _c.close()
    sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm"); adb("push", "/tmp/g.db", f"{DATA}/databases/adt_music.db"); _o = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {_o}:{_o} {DATA}/databases; restorecon -R {DATA}")
_en = ["The night boat is leaving the harbour", "Lights are falling on the water", "Tell me your name before the morning", "I will be waiting by the sea", "The city gets smaller behind us", "And nobody knows where we go"]
sozkoy(_en)
for an in ("letters", "word"):
    oynat("Gece Vapuru", ayarlar("off") + ['<boolean name="lyrics_translate" value="true" />', f'<string name="lyrics_animation">{an}</string>']); dokun("Sözler", True, 5); resim(f"m-20-ceviri-{an}")
yaz("çeviri dosyası:", sh(f"cat {DATA}/cache/lyrics_tr/*")[:400]); dokun("Söz ayarı", bekle=2.5); sh("input swipe 540 1900 540 900 250"); time.sleep(1); resim("m-21-soz-ayari")
dokun("Türkçesini göster", bekle=2); geri(); resim("m-22-kapali"); cokme("çeviri")
# Türkçe sözde çeviri çıkmamalı
sozkoy(["Bir vapur geçti gözlerimden", "Işıkları suya düştü", "Sen dönüp baktın mı bilmem", "Şehir usulca küçüldü"]); oynat("Gece Vapuru", ayarlar("off") + ['<boolean name="lyrics_translate" value="true" />']); dokun("Sözler", True, 6); resim("m-23-turkce-soz"); cokme("türkçe söz")
# Ana sayfa ve raflar
ayar_koy("adt_settings", AYAR); ac(); time.sleep(5); resim("m-30-ana"); sh("input swipe 540 1700 540 700 300"); time.sleep(1.2); resim("m-31-ana-2"); sh("input swipe 540 1700 540 700 300"); time.sleep(1.2); resim("m-32-ana-3")
dokun("Kütüphane", True, 2); sh("input swipe 540 1700 540 500 300"); time.sleep(1); sh("input swipe 540 1700 540 500 300"); time.sleep(1); resim("m-33-akilli")
ayar_koy("adt_settings", [a.replace(">light<", ">dark<") for a in AYAR]); ac(); time.sleep(4); sh("input swipe 540 1700 540 700 300"); time.sleep(1.2); resim("m-34-ana-koyu"); cokme("ana sayfa")
