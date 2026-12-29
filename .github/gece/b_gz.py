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
# 5000 şarkılık liste ve yavaş telefon
import random
sh(f"am force-stop {PKG}"); time.sleep(1)
for e in ("", "-wal", "-shm"):
    try: os.remove("/tmp/b.db" + e)
    except OSError: pass
    adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/b.db" + e)
c = sqlite3.connect("/tmp/b.db"); now = int(time.time() * 1000); R = random.Random(5); n = 5000
c.executemany("INSERT OR REPLACE INTO songs(id,title,artist,thumbnail,duration,artistUrl,likedAt,playCount,lastPlayedAt,totalPlayMs,addedAt) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
    [(f"buyuk{i:06d}", f"Şarkı adı biraz uzunca {i}", f"Sanatçı {R.randrange(400)}", f"file://{DATA}/files/k/{i % 8}.png", 200, None, None, 0, None, 0, now) for i in range(n)])
c.execute("INSERT INTO playlists(id,name,createdAt,sourceUrl,description,coverPath) VALUES(90,'Kocaman liste',?,NULL,'',NULL)", (now + 1,))
ids = ["sample00000", "sample00001"] + [f"buyuk{i:06d}" for i in range(n - 2)]
c.executemany("INSERT INTO playlist_songs(playlistId,songId,position,addedAt) VALUES(90,?,?,?)", [(s, i, now) for i, s in enumerate(ids)])
c.commit(); c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); c.close()
sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm"); adb("push", "/tmp/b.db", f"{DATA}/databases/adt_music.db")
own = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {own}:{own} {DATA}/databases; restorecon -R {DATA}")
def adim(ad, is_, bekle=3):
    adb("logcat", "-c"); sh(f"dumpsys gfxinfo {PKG} reset"); is_(); time.sleep(bekle)
    o = sh(f"dumpsys gfxinfo {PKG}"); g = lambda k: (re.search(k + r": ([^\n]*)", o) or [0, "?"])[1]
    yaz(f"{ad}: {anr()} | takılan {g('Janky frames')} p90 {g('90th percentile')} p99 {g('99th percentile')} | {calma()} bellek {bellek()}")
def tur(ad):
    ayar_koy("adt_settings", AYAR + ayarlar("off")); ag(False); adim(f"[{ad}] açılış", ac, 6); adim(f"[{ad}] kütüphane", lambda: dokun("Kütüphane", True, 1)); adim(f"[{ad}] liste aç", lambda: dokun("Kocaman liste", bekle=1), 4)
    p = bul("ÇAL", True); adim(f"[{ad}] 5000 şarkıyı çal", lambda: sh(f"input tap {p[0]} {p[1]}") if p else None, 7); resim(f"g-{ad}-liste"); yaz("başlık", baslik())
    adim(f"[{ad}] oynatıcı", lambda: sh("input tap 400 2010"), 4); resim(f"g-{ad}-oynatici"); yaz(akiyor())
    adim(f"[{ad}] sonraki", lambda: sh("input keyevent 87"), 4); adim(f"[{ad}] önceki", lambda: sh("input keyevent 88 88"), 4); adim(f"[{ad}] duraklat/çal", lambda: (sh("input keyevent 127"), time.sleep(1), sh("input keyevent 126")), 3)
    adim(f"[{ad}] karıştır", lambda: dokun("Karıştır", bekle=1), 4); adim(f"[{ad}] sözler", lambda: dokun("Sözler", True, 1), 4); yaz(akiyor()); adim(f"[{ad}] sözler 10 sn", lambda: None, 10); dokun("Sözler", True, 2)
    adim(f"[{ad}] sıra", lambda: dokun("Sıra", bekle=1), 4); resim(f"g-{ad}-sira"); geri()
    adim(f"[{ad}] ana ekran ve dönüş", lambda: (sh("input keyevent 3"), time.sleep(2), ac()), 3); yaz(akiyor()); cokme(ad)
tur("normal")
# Yavaş telefon: bütün çekirdekler meşgul
nc = int(sh("nproc").strip() or 2); yaz("çekirdek", nc)
for _ in range(nc * 3): sh("nohup sh -c 'while :; do :; done' >/dev/null 2>&1 & echo $! >> /data/local/tmp/yuk")
time.sleep(2); tur("yavaş"); sh("kill $(cat /data/local/tmp/yuk); rm /data/local/tmp/yuk")
