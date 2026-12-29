#!/usr/bin/env python3
"""Öykünücüde: eski sürümü kur, veri koy, güncelle, verinin durduğunu ve ekranların açıldığını gör, hız ölç."""
import math, os, re, struct, wave, sqlite3, subprocess, sys, time, traceback, xml.etree.ElementTree as ET
from PIL import Image, ImageDraw

ESKI, YENI, CIKTI = sys.argv[1:4]
PKG = "com.alideniz.adtmusic"
DATA = f"/data/data/{PKG}"
os.makedirs(CIKTI, exist_ok=True)
rapor = open(f"{CIKTI}/rapor.txt", "w")

def yaz(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); rapor.write(s + "\n"); rapor.flush()

def adb(*a, bin=False, timeout=90):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
        return r.stdout if bin else (r.stdout + r.stderr).decode(errors="replace")
    except subprocess.TimeoutExpired:
        return b"" if bin else "ZAMANASIMI"

def sh(c, **k): return adb("shell", c, **k)

def resim(ad):
    d = adb("exec-out", "screencap", "-p", bin=True)
    p = f"{CIKTI}/{ad}.png"; open(p, "wb").write(d)
    try:
        im = Image.open(p).convert("RGB"); im = im.resize((480, int(im.height * 480 / im.width)))
        im.save(f"{CIKTI}/{ad}.jpg", quality=86)
    except Exception as e: yaz("resim bozuk", ad, e)
    os.remove(p)

def agac():
    for _ in range(3):
        sh("rm -f /sdcard/u.xml"); sh("uiautomator dump /sdcard/u.xml", timeout=40)
        x = adb("exec-out", "cat", "/sdcard/u.xml", bin=True)
        try: return ET.fromstring(x)
        except Exception: time.sleep(1)
    return None

def bul(metin, kesin=False, _tekrar=True, son=False):
    t = agac()
    # Öykünücünün kendi ana ekranı donarsa çıkan kutuyu kapat
    kutu = next((n for n in t.iter("node") if (n.get("text") or "") == "Close app"), None) if t is not None else None
    if kutu is not None and _tekrar:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", kutu.get("bounds"))); sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}"); time.sleep(2)
        return bul(metin, kesin, False)
    if t is None: return None
    bulunan = None
    for n in t.iter("node"):
        for k in ("content-desc", "text"):
            v = n.get(k) or ""
            if (v == metin) if kesin else (metin.lower() in v.lower()):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                if x2 > x1 and y2 > y1:
                    if not son: return (x1 + x2) // 2, (y1 + y2) // 2
                    bulunan = (x1 + x2) // 2, (y1 + y2) // 2
    return bulunan

def dokun(metin, kesin=False, bekle=1.6, son=False):
    p = bul(metin, kesin, son=son)
    if not p: yaz("  BULUNAMADI:", metin); return False
    sh(f"input tap {p[0]} {p[1]}"); time.sleep(bekle); return True

def geri(): sh("input keyevent 4"); time.sleep(1.2)

def ac(extra=""):
    return sh(f"am start -W -n {PKG}/.MainActivity {extra}")

def soguk(ad, n=6):
    t = []
    for _ in range(n):
        sh(f"am force-stop {PKG}"); time.sleep(1.5)
        m = re.search(r"TotalTime: (\d+)", ac())
        if m: t.append(int(m.group(1)))
        time.sleep(2.5)
    t2 = sorted(t); yaz(f"HIZ {ad} soğuk açılış ms:", t, "ortanca", t2[len(t2)//2] if t2 else "-")

def kare(ad, is_):
    sh(f"dumpsys gfxinfo {PKG} reset"); is_(); time.sleep(.5)
    o = sh(f"dumpsys gfxinfo {PKG}")
    g = lambda k: (re.search(k + r": ([^\n]*)", o) or [None, "?"])[1].strip()
    yaz(f"HIZ {ad}: kare {g('Total frames rendered')} takılan {g('Janky frames')} p50 {g('50th percentile')} p90 {g('90th percentile')} p99 {g('99th percentile')}")

def kaydir(n=6):
    for i in range(n): sh(f"input swipe 540 {1700 if i < n//2 + n%2 else 700} 540 {600 if i < n//2 + n%2 else 1800} 180"); time.sleep(.5)

def cokme(ad):
    l = adb("logcat", "-d", "-v", "brief", "*:E")
    f = [x for x in l.splitlines() if "AndroidRuntime" in x or "ANR in " + PKG in x]
    # Deneme aracının (uiautomator) kendi çökmesi uygulamanın değildir
    if any(("FATAL" in x or "ANR" in x) for x in f) and any(PKG in x for x in f):
        yaz("!!! ÇÖKME", ad); [yaz("   ", x) for x in f[:40]]
    else: yaz("çökme yok:", ad)
    adb("logcat", "-c")

def kapak(i):
    pal = [("#FF7A3D", "#6B1E5F"), ("#2F6BFF", "#0B1B3F"), ("#18B36B", "#0E3B2E"), ("#FFC145", "#D7263D"), ("#9D4DFF", "#1B1040"), ("#E9E4DA", "#7A7469"), ("#FF4D8D", "#3A0F2B"), ("#00A6A6", "#06373A")]
    a, b = [tuple(int(h[j:j+2], 16) for j in (1, 3, 5)) for h in pal[i % 8]]
    im = Image.linear_gradient("L").resize((540, 540)).rotate(35, expand=False, fillcolor=128)
    im = Image.composite(Image.new("RGB", (540, 540), b), Image.new("RGB", (540, 540), a), im)
    d = ImageDraw.Draw(im, "RGBA")
    if i % 3 == 0: d.ellipse((200, 90, 470, 360), fill=(255, 255, 255, 80))
    elif i % 3 == 1: [d.rectangle((40 + k * 80, 270 - k * 30, 80 + k * 80, 290 + k * 30), fill=(255, 255, 255, 80)) for k in range(6)]
    else: [d.line((0, k * 80, 540, k * 80 + 130), fill=(255, 255, 255, 80), width=14) for k in range(7)]
    p = f"/tmp/k{i}.png"; im.save(p); return p

SARKI = [("Gece Vapuru", "Lale Sokağı"), ("Kırık Plak", "Mavi Pazartesi"), ("Yarım Kalan Mektup ve Eski Bir Fotoğraf", "Ada Rüzgârı"), ("Işıklar Sönünce", "Şehir Uykusu"),
         ("Portakal Bahçesi", "Asi Kıyısı"), ("Rüzgâr Gülü", "Kuzey Işığı"), ("Dolunay", "Lale Sokağı"), ("Sahilde Bir Gün", "Tuz ve Limon"), ("Sessiz Film", "Mavi Pazartesi"),
         ("Uzak Yıldız", "Yörünge"), ("Son Tren", "Peron Dokuz"), ("Çınaraltı", "Ada Rüzgârı")] + [(f"Deneme Şarkısı {i}", f"Sanatçı {i % 9}") for i in range(60)]

def veri_koy():
    sh(f"am force-stop {PKG}")
    sh(f"mkdir -p {DATA}/files/k")
    for i in range(8): adb("push", kapak(i), f"{DATA}/files/k/{i}.png")
    adb("pull", f"{DATA}/databases/adt_music.db", "/tmp/a.db")
    for e in ("-wal", "-shm"):
        try: os.remove("/tmp/a.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/a.db" + e)
    c = sqlite3.connect("/tmp/a.db"); now = int(time.time() * 1000)
    cols = lambda t: [r[1] for r in c.execute(f"PRAGMA table_info({t})")]
    yaz("şema", c.execute("PRAGMA user_version").fetchone(), cols("songs"))
    for i, (t, a) in enumerate(SARKI):
        c.execute("INSERT OR REPLACE INTO songs(id,title,artist,thumbnail,duration,artistUrl,likedAt,playCount,lastPlayedAt,totalPlayMs,addedAt) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                  (f"sample{i:05d}", t, a, f"file://{DATA}/files/k/{i % 8}.png", 150 + i * 7 % 120, None, now - i * 1000 if i % 2 == 0 else None, max(1, 12 - i), now - i * 3600_000, 900_000, now))
        for k in range(max(1, 10 - i)):
            c.execute("INSERT INTO history(songId,playedAt,listenedMs) VALUES(?,?,?)", (f"sample{i:05d}", now - (i * 5 + k * 26) * 3600_000, 180_000))
    for j, n in enumerate(["Yolda", "Ders çalışırken", "Gece", "Spor", "Eski favoriler"]):
        c.execute("INSERT INTO playlists(id,name,createdAt,sourceUrl,description,coverPath) VALUES(?,?,?,?,?,?)", (j + 1, n, now - j, None, "Uzun yol için" if j == 0 else "", None))
        for p in range(8): c.execute("INSERT INTO playlist_songs(playlistId,songId,position,addedAt) VALUES(?,?,?,?)", (j + 1, f"sample{(p + j * 3) % 40:05d}", p, now))
    c.execute("INSERT INTO moments(songId,positionMs,mood,note,createdAt,revealAt,revealed) VALUES('sample00000',60000,'happy','Sahilde',?,NULL,0)", (now,))
    c.execute("INSERT INTO followed_artists(name,thumbnail,followedAt) VALUES('Lale Sokağı',NULL,?)", (now,))
    c.execute("INSERT INTO search_history(query,at) VALUES('lale sokağı',?)", (now,))
    lrc = "\n".join(f"[{m // 60:02d}:{m % 60:02d}.00]{s}" for m, s in zip(range(2, 200, 5), ["Bir vapur geçti gözlerimden", "Işıkları suya düştü", "Sen dönüp baktın mı bilmem", "Şehir usulca küçüldü", "Gece, bana adını söyle", "Sabaha kalmadan önce"] * 7))
    c.execute("INSERT OR REPLACE INTO lyrics(songId,synced,plain,fetchedAt) VALUES('sample00000',?,NULL,?)", (lrc, now))
    c.commit(); c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); c.close()
    sh(f"rm -f {DATA}/databases/adt_music.db-wal {DATA}/databases/adt_music.db-shm")
    adb("push", "/tmp/a.db", f"{DATA}/databases/adt_music.db")
    own = sh(f"stat -c %u {DATA}").strip()
    sh(f"chown -R {own}:{own} {DATA}/databases {DATA}/files; restorecon -R {DATA}")

def ayar_koy(dosya, satirlar):
    x = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + "\n".join(satirlar) + "\n</map>\n"
    open("/tmp/p.xml", "w").write(x); sh(f"am force-stop {PKG}")
    sh(f"mkdir -p {DATA}/shared_prefs"); adb("push", "/tmp/p.xml", f"{DATA}/shared_prefs/{dosya}.xml")
    own = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {own}:{own} {DATA}/shared_prefs; restorecon -R {DATA}/shared_prefs")

def ses(i):
    """Kısa, uydurma bir melodi (WAV): gerçek çalma ve indirme denemesi için."""
    p = f"/tmp/s{i}.wav"; hz = 8000; n = hz * 170
    w = wave.open(p, "wb"); w.setnchannels(2); w.setsampwidth(2); w.setframerate(hz)
    nota = [262, 330, 392, 523, 392, 330] if i == 0 else [220, 277, 330, 440, 330, 277]
    m = lambda t: int(9000 * math.sin(2 * math.pi * nota[(t // 4000) % 6] * t / hz) * (1 - (t % 4000) / 5000))
    w.writeframes(b"".join(struct.pack("<hh", m(t), m(t) + int(3000 * math.sin(2 * math.pi * 165 * t / hz))) for t in range(n)))
    w.close(); return p

def indirme_koy(adet=2):
    """İndirilmiş şarkıları ExoPlayer'ın kendi biçiminde yazar: güncelleme bunları tanımalı ve çalabilmeli."""
    sh(f"am force-stop {PKG}"); time.sleep(1)
    for e in ("", "-wal", "-shm", "-journal"):
        try: os.remove("/tmp/x.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/exoplayer_internal.db{e}", "/tmp/x.db" + e)
    uid = sh(f"ls {DATA}/files/downloads").split(".uid")[0].split()[-1]
    c = sqlite3.connect("/tmp/x.db"); tab = [r[0] for r in c.execute("SELECT name FROM sqlite_master WHERE type='table'")]
    yaz("exo tabloları", tab, "uid", uid)
    idx = next(t for t in tab if t.lower() == "exoplayercacheindex" + uid.lower()); meta = next(t for t in tab if t.lower() == "exoplayercachefilemetadata" + uid.lower())
    now = int(time.time() * 1000); sh(f"mkdir -p {DATA}/files/downloads/0")
    for i in range(adet):
        f = ses(i); n = os.path.getsize(f); sid = f"sample{i:05d}"; ad = f"{i + 1}.0.{now}.v3.exo"
        blob = struct.pack(">i", 1) + struct.pack(">H", 7) + b"exo_len" + struct.pack(">i", 8) + struct.pack(">q", n)
        c.execute(f"INSERT OR REPLACE INTO {idx} VALUES(?,?,?)", (i + 1, sid, blob))
        c.execute(f"INSERT OR REPLACE INTO {meta} VALUES(?,?,?)", (ad, n, now))
        cols = [r[1] for r in c.execute("PRAGMA table_info(ExoPlayerDownloads)")]
        v = dict(id=sid, mime_type=None, uri=f"adt://{sid}", stream_keys="", custom_cache_key=sid, data=b"", state=3, start_time_ms=now, update_time_ms=now, content_length=n, stop_reason=0, failure_reason=0, percent_downloaded=100.0, bytes_downloaded=n, key_set_id=b"")
        c.execute(f"INSERT OR REPLACE INTO ExoPlayerDownloads({','.join(cols)}) VALUES({','.join('?' * len(cols))})", [v.get(k) for k in cols])
        adb("push", f, f"{DATA}/files/downloads/0/{ad}")
    c.commit(); c.execute("PRAGMA wal_checkpoint(TRUNCATE)"); c.close()
    sh(f"rm -f {DATA}/databases/exoplayer_internal.db-wal {DATA}/databases/exoplayer_internal.db-shm {DATA}/databases/exoplayer_internal.db-journal")
    adb("push", "/tmp/x.db", f"{DATA}/databases/exoplayer_internal.db")
    own = sh(f"stat -c %u {DATA}").strip(); sh(f"chown -R {own}:{own} {DATA}/databases {DATA}/files; restorecon -R {DATA}")

def ag(acik):
    k = "enable" if acik else "disable"; sh(f"svc wifi {k}; svc data {k}"); time.sleep(3 if acik else 2)

def calma():
    m = re.search(r"state=PlaybackState \{state=(\w+\(?\d*\)?), position=(\d+)", sh("dumpsys media_session"))
    return m.groups() if m else ("yok", "0")

def cevrimdisi(on):
    """İndirilen şarkı internetsiz çalıyor mu, konum ilerliyor mu, sıradakine geçiyor mu."""
    ag(False); sh(f"am force-stop {PKG}"); ac(); time.sleep(4); resim(f"{on}-30-cevrimdisi")
    dokun("Kütüphane", True, 2)
    if not dokun("İndirilenler", bekle=2.5): return
    resim(f"{on}-31-indirilenler")
    if not dokun("Gece Vapuru", bekle=4): return
    a = calma(); time.sleep(4); b = calma(); yaz(f"{on} indirilen çalıyor:", a, "->", b)
    resim(f"{on}-32-caliyor"); sh("input keyevent 87"); time.sleep(3); yaz(f"{on} sonraki:", calma(), "başlık:", (re.search(r"description=([^\n]*)", sh("dumpsys media_session")) or [0, "?"])[1])
    sh("input tap 400 2010"); time.sleep(2.5); resim(f"{on}-33-oynatici")
    sh("input motionevent DOWN 540 700"); [sh(f"input motionevent MOVE 540 {y}") for y in range(760, 1400, 80)]; resim(f"{on}-34-cekerken"); sh("input motionevent MOVE 540 2000; input motionevent UP 540 2000"); time.sleep(1.5); resim(f"{on}-35-kapandi")

def widget_dene(on):
    """Uygulama kapalıyken widget'ın çal düğmesi: son sıra sürmeli."""
    sh("input keyevent 127"); time.sleep(1); sh("input keyevent 3"); time.sleep(2); sh(f"am kill {PKG}"); time.sleep(2)
    yaz(on, "widget öncesi süreç:", sh(f"pidof {PKG}").strip() or "yok", calma())
    yaz(sh(f"am broadcast -f 32 -n {PKG}/.playback.NowPlayingWidget -a {PKG}.widget.TOGGLE").strip()[-80:]); time.sleep(7)
    yaz(on, "widget çal sonrası:", calma())
    sh(f"am broadcast -f 32 -n {PKG}/.playback.NowPlayingWidget -a {PKG}.widget.NEXT"); time.sleep(4); yaz(on, "widget sonraki:", calma())
    sh("input keyevent 127"); time.sleep(1)

HESAP = ['<boolean name="onboarded" value="true" />', '<string name="uid">deneme-uid</string>', '<string name="id_token">x</string>', '<string name="refresh_token">y</string>', '<long name="expires_at" value="4102444800000" />', '<string name="email">deneme@ornek.test</string>', '<string name="name">Deneme</string>']

def durum():
    sh(f"am force-stop {PKG}"); time.sleep(1)
    for e in ("", "-wal", "-shm"):
        try: os.remove("/tmp/b.db" + e)
        except OSError: pass
        adb("pull", f"{DATA}/databases/adt_music.db{e}", "/tmp/b.db" + e)
    c = sqlite3.connect("/tmp/b.db")
    d = {t: c.execute(f"SELECT COUNT(*) FROM {t}").fetchone()[0] for t in ("songs", "playlists", "playlist_songs", "history", "moments", "followed_artists", "lyrics", "search_history")}
    d["liked"] = c.execute("SELECT COUNT(*) FROM songs WHERE likedAt IS NOT NULL").fetchone()[0]
    d["plays"] = c.execute("SELECT SUM(playCount) FROM songs").fetchone()[0]
    p = sh(f"cat {DATA}/shared_prefs/adt_settings.xml")
    d["ayar"] = {k: (re.search(rf'name="{k}"[^>]*?(?:value="([^"]*)"|>([^<]*)<)', p) or re.match(r'()()', '')).groups() for k in ("theme", "corner_style", "font_scale", "player_style", "accent_color", "crossfade_sec")}
    d["hesap"] = "deneme-uid" in sh(f"cat {DATA}/shared_prefs/adt_account.xml")
    d["indirme"] = int(sh(f"find {DATA}/files/downloads -name '*.exo' | wc -l").strip() or 0)
    return d

def gez(on):
    ac(); time.sleep(5); resim(f"{on}-01-ana"); kare(f"{on} ana kaydırma", kaydir); resim(f"{on}-02-ana-sonra")
    dokun("Ara", True, 2.5); geri_klavye(); resim(f"{on}-03-ara")
    dokun("Kütüphane", True, 2.5); resim(f"{on}-04-kutuphane"); kare(f"{on} kütüphane kaydırma", kaydir)
    sh("input swipe 540 700 540 1900 200"); sh("input swipe 540 700 540 1900 200"); time.sleep(1)
    if dokun("Beğenilenler", bekle=2): resim(f"{on}-05-begeni"); kare(f"{on} liste kaydırma", kaydir); geri()
    if dokun("Yolda", bekle=2): resim(f"{on}-06-liste"); geri()

def geri_klavye():
    if "mInputShown=true" in sh("dumpsys input_method"): sh("input keyevent 111"); time.sleep(1)

def oynatici(on):
    """Yerel örnek şarkı: ses gelmez (kimlik uydurma) ama oynatıcı ekranı açılır."""
    dokun("Ana sayfa", True, 2)
    if not dokun("Gece Vapuru", bekle=3): return
    resim(f"{on}-10-mini")
    kare(f"{on} oynatıcı aç/kapat", lambda: [(sh("input tap 400 2090"), time.sleep(1.2), sh("input keyevent 4"), time.sleep(1)) for _ in range(3)])
    if not dokun("Oynatıcıyı aç", bekle=2): sh("input tap 400 2090"); time.sleep(2)
    resim(f"{on}-11-oynatici")
    if dokun("Sözler", True, 2.5): resim(f"{on}-12-sozler"); dokun("Sözler", True, 1)
    if dokun("Sıra", True, 2): resim(f"{on}-13-sira"); geri()
    geri()

def gercek(on, kisa=False):
    """İnternetten gerçek bir şarkı (NCS: telifsiz kullanım izinli) çalabiliyor mu; bağlantı kopunca toparlıyor mu."""
    dokun("Ara", True, 2.5); geri_klavye()
    ac("-a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT https://youtu.be/bM7SZ5SBzyY"); time.sleep(14)
    o = sh("dumpsys media_session")
    m = re.search(r"state=PlaybackState \{state=(\w+\(?\d*\)?), position=(\d+)", o)
    yaz(on, "gerçek çalma:", m.groups() if m else "yok"); resim(f"{on}-20-gercek")
    if kisa: return
    if not m or "PLAYING" not in m.group(1) and not m.group(1).startswith("3"): return
    sh("svc wifi disable; svc data disable"); time.sleep(45); resim(f"{on}-21-kopuk")
    sh("svc wifi enable; svc data enable"); time.sleep(25)
    m = re.search(r"state=PlaybackState \{state=(\w+\(?\d*\)?), position=(\d+)", sh("dumpsys media_session"))
    yaz("bağlantı dönünce:", m.groups() if m else "yok"); resim(f"{on}-22-dondu")

AYAR = ['<string name="theme">light</string>', '<string name="corner_style">soft</string>', '<float name="font_scale" value="1.0" />', '<string name="player_style">minimal</string>',
        '<int name="accent_color" value="-42465" />', '<int name="crossfade_sec" value="3" />', '<boolean name="auto_update_check" value="false" />']

try:
    adb("root"); time.sleep(3); adb("wait-for-device")
    sh("settings put system screen_off_timeout 1800000"); sh("wm dismiss-keyguard"); sh("settings put global hide_error_dialogs 1"); time.sleep(45); sh("settings put secure show_ime_with_hard_keyboard 0")
    BOLUM = os.environ.get("BOLUM", "")
    HIZLI = BOLUM in ("ek", "eski25", "iki", "uc", "uyan", "ekb", "ikb", "ekc", "ikc", "oyun", "gz", "sayi", "karta", "kartb") or os.path.exists(os.path.join(os.path.dirname(__file__), "hizli"))
    if HIZLI:
        if BOLUM in ("karta", "kartb"): ag(False)
        yaz(adb("install", "-r", ESKI if BOLUM in ("eski25", "karta", "kartb") else YENI, timeout=240).strip()); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
        ac(); time.sleep(6); ayar_koy("adt_settings", AYAR); ayar_koy("adt_account", ['<boolean name="onboarded" value="true" />']); veri_koy(); indirme_koy(12 if BOLUM == "oyun" else 2)
    else:
        yaz(adb("install", "-r", ESKI, timeout=240).strip()); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
        ac(); time.sleep(6); resim("eski-00-ilk"); cokme("eski ilk açılış")
        ayar_koy("adt_settings", AYAR); ayar_koy("adt_account", ['<boolean name="onboarded" value="true" />'])
        veri_koy()
        gez("eski"); oynatici("eski"); cokme("eski gezinti"); soguk("eski"); ac(); time.sleep(3); gercek("eski", kisa=True)
        # Bundan sonrası internetsiz: uydurma oturum sunucuya hiç gitmesin
        indirme_koy(); cevrimdisi("eski"); ayar_koy("adt_account", HESAP)
        ac(); time.sleep(5); once = durum(); yaz("ÖNCE ", once)
        yaz(adb("install", "-r", YENI, timeout=240).strip())
        ac(); time.sleep(6); cokme("yeni ilk açılış (güncelleme)"); resim("yeni-00-guncelleme"); yaz("güncellemeden sonra kart:", bul("Kullanım isimsiz sayılıyor")); dokun("TAMAM", True); yaz("kart kapandı:", bul("Kullanım isimsiz sayılıyor") is None)
        son = durum(); yaz("SONRA", son)
        kayip = {k: (once[k], son[k]) for k in once if once[k] != son[k] and not (type(once[k]) is int and son[k] >= once[k])}
        yaz("VERİ KORUNDU" if not kayip else f"!!! VERİ FARKI {kayip}")
        ayar_koy("adt_account", HESAP[:1]); cevrimdisi("yeni"); widget_dene("yeni"); cokme("yeni çevrimdışı ve widget"); ag(True)
        gez("yeni"); oynatici("yeni"); cokme("yeni gezinti"); soguk("yeni")
        ac(); time.sleep(3); gercek("yeni"); cokme("yeni gerçek çalma")
        for t in ("dark",):
            ayar_koy("adt_settings", [a.replace(">light<", f">{t}<") for a in AYAR]); gez("koyu"); oynatici("koyu"); cokme("koyu")
    if BOLUM in ("karta", "kartb"): exec(open(os.path.join(os.path.dirname(__file__), "b_kart.py")).read())
    if BOLUM == "sayi": exec(open(os.path.join(os.path.dirname(__file__), "b_sayi.py")).read())
    _ek = next((x + ".py" for x in ("buyuk", "dayanik", "yalniz") if os.path.exists(os.path.join(os.path.dirname(__file__), x))), "ek.py")
    if BOLUM in ("", "ek", "eski25", "iki", "uc", "uyan", "ekb", "ikb", "ekc", "ikc", "oyun", "gz"): exec(open(os.path.join(os.path.dirname(__file__), _ek)).read()) if os.path.exists(os.path.join(os.path.dirname(__file__), "ek.py")) else None
except Exception:
    yaz("BETİK HATASI", traceback.format_exc())
rapor.close()
