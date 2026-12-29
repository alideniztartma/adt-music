# Hareketli kapak: görünüyor mu, ne kadar veri iniyor, işlemciyi ne kadar yoruyor, ne zaman duruyor?
import http.server, threading, functools
KOK = "/tmp/klip"; os.makedirs(KOK, exist_ok=True)
def ff(*a): r = subprocess.run(["ffmpeg", "-y", "-loglevel", "error", *a], capture_output=True, text=True); yaz("ffmpeg", r.returncode, r.stderr[-300:])
PARCA = ["-c:v", "libx264", "-preset", "veryfast", "-profile:v", "main", "-pix_fmt", "yuv420p", "-b:v", "450k", "-maxrate", "600k", "-bufsize", "900k", "-g", "125", "-movflags", "+frag_keyframe+empty_moov+default_base_moof+global_sidx"]
# Siyah bantlı, hareketli, YouTube'unki gibi parçalı mp4 (640x360, 213 sn)
if BOLUM not in ("uyan", "uc", "ikb", "oyun", "gz"): ff("-f", "lavfi", "-i", "gradients=s=640x272:r=25:speed=0.02:nb_colors=5:duration=213", "-t", "213", "-vf", "hue=H=t/3:s=1.4,pad=640:360:0:44:black", *PARCA, f"{KOK}/klipnormal1.mp4")
if BOLUM not in ("uyan", "uc", "ikb", "oyun", "gz"): ff("-f", "lavfi", "-i", "color=c=#335577:s=640x360:r=25", "-t", "213", "-vf", "drawbox=100:80:200:160:white:fill", *PARCA, f"{KOK}/klipsabit11.mp4")
SAYAC = {}; ARALIK = []
class S(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self):
        ad = self.path.split("?")[0].lstrip("/"); p = f"{KOK}/{ad}"
        if not os.path.exists(p): self.send_error(404); return
        n = os.path.getsize(p); m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or ""); a = int(m.group(1)) if m else 0; b = min(int(m.group(2)) if m and m.group(2) else n - 1, n - 1)
        self.send_response(206 if m else 200); self.send_header("Content-Length", str(b - a + 1)); self.send_header("Content-Type", "video/mp4")
        if m: self.send_header("Content-Range", f"bytes {a}-{b}/{n}")
        self.end_headers(); ARALIK.append((round(time.time() % 1000, 1), a // 1024, b // 1024)); SAYAC.setdefault(ad, [0, 0]); SAYAC[ad][0] += 1
        with open(p, "rb") as f:
            f.seek(a); kalan = b - a + 1
            while kalan > 0:
                d = f.read(min(65536, kalan))
                try: self.wfile.write(d)
                except Exception: return
                SAYAC[ad][1] += len(d); kalan -= len(d)
threading.Thread(target=http.server.ThreadingHTTPServer(("0.0.0.0", 8099), S).serve_forever, daemon=True).start()
yaz("klip boyları", {f: os.path.getsize(f"{KOK}/{f}") for f in os.listdir(KOK)})
ff("-f", "lavfi", "-i", "sine=frequency=330:duration=213", "-c:a", "aac", "-b:a", "128k", "-movflags", "+frag_keyframe+empty_moov+default_base_moof+global_sidx", "-frag_duration", "5000000", f"{KOK}/klipses1.m4a")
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

exec(open(os.path.join(os.path.dirname(__file__), "b_" + BOLUM + ".py")).read())
