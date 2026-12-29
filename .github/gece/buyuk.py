# Büyük kütüphane: 4000 şarkı, 1500 beğeni, 1500 şarkılık liste, 25 bin dinleme. telefon.py içinden çalışır.
import random
ag(False); sh(f"am force-stop {PKG}"); time.sleep(1)
for e in ("", "-wal", "-shm"):
    try: os.remove("/tmp/b.db" + e)
    except OSError: pass
    adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/b.db" + e)
c = sqlite3.connect("/tmp/b.db"); now = int(time.time() * 1000); R = random.Random(5)
AD = "Gece Yol Deniz Rüzgâr Işık Şehir Vapur Çiçek Gölge Bahar Kış Yıldız Ada Köprü Masal".split()
n = 4000
c.executemany("INSERT OR REPLACE INTO songs(id,title,artist,thumbnail,duration,artistUrl,likedAt,playCount,lastPlayedAt,totalPlayMs,addedAt) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
    [(f"buyuk{i:06d}", f"{R.choice(AD)} {R.choice(AD)} {i}", f"Sanatçı {R.randrange(400)}", f"file://{DATA}/files/k/{i % 8}.png", R.randrange(120, 320), None,
      now - i * 60000 if i < 1500 else None, R.randrange(1, 30), now - R.randrange(400 * 86400) * 1000, 3_000_000, now - i * 60000) for i in range(n)])
c.executemany("INSERT INTO history(songId,playedAt,listenedMs) VALUES(?,?,?)", [(f"buyuk{int(n * R.random() ** 2):06d}", now - R.randrange(400 * 86400) * 1000, R.randrange(10_000, 240_000)) for _ in range(25000)])
c.execute("INSERT INTO playlists(id,name,createdAt,sourceUrl,description,coverPath) VALUES(90,'Kocaman liste',?,NULL,'',NULL)", (now + 1,))
c.executemany("INSERT INTO playlist_songs(playlistId,songId,position,addedAt) VALUES(90,?,?,?)", [(f"buyuk{i:06d}", i, now) for i in range(1500)])
c.commit(); c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); c.close()
sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm"); adb("push", "/tmp/b.db", f"{DATA}/databases/adt_music.db")
own = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {own}:{own} {DATA}/databases; restorecon -R {DATA}")
def adim(ad, is_, bekle=2.2):
    adb("logcat", "-c"); sh(f"dumpsys gfxinfo {PKG} reset"); is_(); time.sleep(bekle); resim("b-" + ad)
    l = adb("logcat", "-d", "-v", "brief"); s = [int(x) for x in re.findall(r"Skipped (\d+) frames", l)]
    m = re.search(r"TOTAL PSS:\s+(\d+)", sh(f"dumpsys meminfo {PKG}")); o = sh(f"dumpsys gfxinfo {PKG}")
    p = (re.search(r"99th percentile: ([^\n]*)", o) or [0, "?"])[1]
    yaz(f"BÜYÜK {ad}: atlanan kare {s} en uzun {max(s or [0]) * 16} ms, p99 {p}, bellek {int(m.group(1)) // 1024 if m else '?'} MB")
    f = [x for x in l.splitlines() if "FATAL" in x or "ANR in" in x or "CursorWindow" in x or "OutOfMemory" in x]
    if f: yaz("!!! ", f[:6])
def tik(metin, kesin=False):
    p = bul(metin, kesin)
    if not p: yaz("  BULUNAMADI:", metin)
    return (lambda: sh(f"input tap {p[0]} {p[1]}")) if p else (lambda: None)
def kay(): [sh("input swipe 540 1700 540 500 120") or time.sleep(.25) for _ in range(6)]
adim("ilk", lambda: ac(), 5); soguk("büyük"); ac(); time.sleep(4)
adim("kutuphane", tik("Kütüphane", True)); adim("begenilenler", tik("Beğenilenler")); adim("begeni-kaydir", kay, .6); geri()
adim("liste", tik("Kocaman liste")); adim("cal", tik("ÇAL", True), 3); yaz("çalıyor:", calma()); adim("liste-kaydir", kay, .6); geri()
def taze(ek=""): sh(f"am force-stop {PKG}"); time.sleep(1); ac(ek); time.sleep(4)
taze(); tik("Kütüphane", True)(); time.sleep(2); adim("gecmis", tik("Geçmiş"), 3); adim("gecmis-kaydir", kay, .6); geri()
for _ in range(4):
    if bul("ADT Wrapped"): break
    sh("input swipe 540 1500 540 900 200"); time.sleep(1)
adim("wrapped", tik("ADT Wrapped"), 5); sh("input tap 980 1300"); time.sleep(.5); sh("input tap 980 1300"); time.sleep(4); resim("b-wrapped2")
sh(f"am force-stop {PKG}"); time.sleep(1); adim("istatistik", lambda: ac("--es shortcut weekly"), 6)
taze("--es shortcut search"); adim("arama", lambda: sh("input text gece"), 3); cokme("büyük")
