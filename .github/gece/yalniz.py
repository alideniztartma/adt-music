# Hareketli kapak: görünüyor mu, ne kadar veri iniyor, işlemciyi ne kadar yoruyor, ne zaman duruyor?
import http.server, threading, functools
KOK = "/tmp/klip"; os.makedirs(KOK, exist_ok=True)
def ff(*a): r = subprocess.run(["ffmpeg", "-y", "-loglevel", "error", *a], capture_output=True, text=True); yaz("ffmpeg", r.returncode, r.stderr[-300:])
PARCA = ["-c:v", "libx264", "-profile:v", "main", "-pix_fmt", "yuv420p", "-b:v", "450k", "-maxrate", "600k", "-bufsize", "900k", "-g", "125", "-movflags", "+frag_keyframe+empty_moov+default_base_moof+global_sidx"]
# Siyah bantlı, hareketli, YouTube'unki gibi parçalı mp4 (640x360, 213 sn)
ff("-f", "lavfi", "-i", "mandelbrot=s=640x272:r=25:end_scale=0.02", "-t", "213", "-vf", "hue=H=t/3:s=1.4,pad=640:360:0:44:black", *PARCA, f"{KOK}/klipnormal1.mp4")
ff("-f", "lavfi", "-i", "color=c=#335577:s=640x360:r=25", "-t", "213", "-vf", "drawbox=100:80:200:160:white:fill", *PARCA, f"{KOK}/klipsabit11.mp4")
SAYAC = {}
class S(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self):
        ad = self.path.split("?")[0].lstrip("/"); p = f"{KOK}/{ad}"
        if not os.path.exists(p): self.send_error(404); return
        n = os.path.getsize(p); m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or ""); a = int(m.group(1)) if m else 0; b = min(int(m.group(2)) if m and m.group(2) else n - 1, n - 1)
        self.send_response(206 if m else 200); self.send_header("Content-Length", str(b - a + 1)); self.send_header("Content-Type", "video/mp4")
        if m: self.send_header("Content-Range", f"bytes {a}-{b}/{n}")
        self.end_headers(); SAYAC.setdefault(ad, [0, 0]); SAYAC[ad][0] += 1
        with open(p, "rb") as f:
            f.seek(a); kalan = b - a + 1
            while kalan > 0:
                d = f.read(min(65536, kalan))
                try: self.wfile.write(d)
                except Exception: return
                SAYAC[ad][1] += len(d); kalan -= len(d)
threading.Thread(target=http.server.ThreadingHTTPServer(("0.0.0.0", 8099), S).serve_forever, daemon=True).start()
yaz("klip boyları", {f: os.path.getsize(f"{KOK}/{f}") for f in os.listdir(KOK)})
def pid(): return sh(f"pidof {PKG}").strip().split()[0]
def cpu(sn=12):
    """Uygulamanın ve görüntü çözücünün işlemci süresi (tek çekirdeğin yüzdesi)."""
    def t(p):
        s = sh(f"cat /proc/{p}/stat"); s = s.rsplit(")", 1)[-1].split(); return int(s[11]) + int(s[12]) if len(s) > 12 else 0
    P = pid(); C = [x for x in sh("pidof media.swcodec android.hardware.media.c2@1.0-service media.codec").split() if x.isdigit()]
    a, b = t(P), sum(t(x) for x in C); time.sleep(sn); return round((t(P) - a) / sn, 1), round((sum(t(x) for x in C) - b) / sn, 1)
def kare_say(sn=6):
    sh(f"dumpsys gfxinfo {PKG} reset"); time.sleep(sn); m = re.search(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {PKG}")); return int(m.group(1)) if m else -1
def oynat(sarki, ek):
    ayar_koy("adt_settings", [a for a in AYAR if "player_style" not in a] + ek); ac(); time.sleep(4); dokun("Kütüphane", True, 2); dokun("İndirilenler", bekle=2.5); dokun(sarki, bekle=3); sh("input tap 400 2010"); time.sleep(2)
def ayarlar(mod, stil="minimal", wifi="true"): return [f'<string name="live_cover">{mod}</string>', f'<boolean name="live_cover_wifi" value="{wifi}" />', f'<string name="player_style">{stil}</string>', '<string name="cover_animation">off</string>', '<string name="title_marquee">off</string>'][:4]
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
