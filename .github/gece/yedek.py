# Tam yedek: dosyaya al, kütüphaneyi ve ayarları sil, dosyadan geri yükle, karşılaştır
def _sayim():
    for e in ("", "-wal", "-shm"):
        try: os.remove("/tmp/q.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/q.db" + e)
    q = sqlite3.connect("/tmp/q.db").execute
    return {"beğeni": q("SELECT COUNT(*) FROM songs WHERE likedAt IS NOT NULL").fetchone()[0], "liste": q("SELECT COUNT(*) FROM playlists").fetchone()[0],
            "liste şarkısı": q("SELECT COUNT(*) FROM playlist_songs").fetchone()[0], "dinleme": q("SELECT COUNT(*), SUM(playedAt % 100000), SUM(listenedMs) FROM history").fetchone(),
            "çalma": q("SELECT SUM(playCount) FROM songs").fetchone()[0], "sanatçı": q("SELECT COUNT(*) FROM followed_artists").fetchone()[0]}
def _yedek_sayfasi():
    sh(f"am force-stop {PKG}"); ac(); time.sleep(4)
    return dokun("Ayarlar", True, 2.5) and dokun("Kütüphane ve yedek", bekle=2)
sh("rm -f /sdcard/Download/adt-music-yedek*.json")
if _yedek_sayfasi() and dokun("Kütüphaneyi yedekle", bekle=4):
    resim("ek-70-kaydet"); dokun("SAVE", bekle=3) or dokun("Save", bekle=3); resim("ek-71-kaydedildi")
    sh(f"am force-stop {PKG}"); time.sleep(1)
    _yol = sh("ls /sdcard/Download/*.json").strip().splitlines()[:1]; yaz("yedek dosyası:", _yol)
    if _yol and _yol[0].endswith(".json"):
        import json
        adb("pull", _yol[0], "/tmp/yedek.json"); _j = json.load(open("/tmp/yedek.json")); yaz("içinde:", list(_j), len(_j["history"]["plays"]), "dinleme", len(_j["settings"]), "ayar")
        _once = _sayim(); _tema = sh(f"grep -o 'name=\"theme\">[a-z]*' {DATA}/shared_prefs/adt_settings.xml").strip()
        sh(f"rm -f {DATA}/databases/adt_music.db* {DATA}/shared_prefs/adt_settings.xml")
        ac(); time.sleep(5); resim("ek-72-bos")
        if _yedek_sayfasi() and dokun("Yedekten geri yükle", bekle=4):
            resim("ek-73-sec"); sh("input tap 294 860"); time.sleep(5); resim("ek-74-soru")
            _soruldu = dokun("Ayarları getir", True, 3); resim("ek-75-geldi")
            sh(f"am force-stop {PKG}"); time.sleep(1); _sonra = _sayim()
            yaz("YEDEK", "TAMAM" if _once == _sonra else "FARKLI", _once, _sonra); yaz("tema:", _tema, "->", sh(f"grep -o 'name=\"theme\">[a-z]*' {DATA}/shared_prefs/adt_settings.xml").strip(), "soruldu:", bool(_soruldu))
            ac(); time.sleep(4); resim("ek-76-son")
cokme("yedek")
# Yan çevrilmiş ekran: alt çubuk tek satır
sh("settings put system accelerometer_rotation 0"); sh("settings put system user_rotation 1"); time.sleep(4); resim("ek-80-yatay")
dokun("Kütüphane", bekle=2); resim("ek-81-yatay-kutuphane"); sh("settings put system user_rotation 0"); time.sleep(3); cokme("yatay")
# Liste aktarma: liste olmayan bağlantıda anlaşılır uyarı (gerçek sayfa burada denenmez)
sh(f"am start -W -a android.intent.action.SEND -t text/plain -p {PKG} --es android.intent.extra.TEXT 'https://example.com/a'"); time.sleep(4); resim("ek-85-paylas-diger")
if _yedek_sayfasi() and dokun("Spotify / YouTube listesi aktar", bekle=2.5): resim("ek-86-aktar")
cokme("aktar")
