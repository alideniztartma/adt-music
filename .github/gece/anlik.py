#!/usr/bin/env python3
"""Anında bildirim: 2.11 -> yeni sürüm. Varsayılan açık, kapatan kapalı, misafir, uygulama kapalı, uyku, yeniden başlatma."""
import http.server as HS, os, threading, queue, shutil
_y = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "yeni.py")).read()
exec(_y[:_y.index('\ntry:\n    adb("root")')])
API = os.environ.get("API", "34")

# ---- ntfy taklidi
KANAL = {}; OLAY = []; MOD = {"429": False}; KILIT = threading.Lock(); T0 = time.time()
class N(HS.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def yolla(self, o):
        b = (json.dumps(o) + "\n").encode(); self.wfile.write(hex(len(b))[2:].encode() + b"\r\n" + b + b"\r\n"); self.wfile.flush()
    def do_POST(self):
        k = self.path.strip("/"); m = self.rfile.read(int(self.headers.get("Content-Length") or 0)).decode()
        with KILIT:
            OLAY.append((time.time(), "POST", k, m)); q = list(KANAL.get(k, []))
        o = {"id": f"m{len(OLAY)}", "time": int(time.time()), "event": "message", "topic": k, "message": m}
        for x in q: x.put(o)
        b = json.dumps(o).encode(); self.send_response(200); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        k = self.path.strip("/").split("/")[0]
        OLAY.append((time.time(), "GET", k, "429" if MOD["429"] else ""))
        if MOD["429"]: self.send_response(429); self.send_header("Content-Length", "0"); self.end_headers(); return
        q = queue.Queue()
        with KILIT: KANAL.setdefault(k, []).append(q)
        try:
            self.send_response(200); self.send_header("Transfer-Encoding", "chunked"); self.end_headers()
            self.yolla({"id": "o", "time": int(time.time()), "event": "open", "topic": k})
            while True:
                try: o = q.get(timeout=45)
                except queue.Empty: o = {"id": "k", "time": int(time.time()), "event": "keepalive", "topic": k}
                if o is None: break
                self.yolla(o)
        except Exception: pass
        finally:
            with KILIT: KANAL[k].remove(q)
            self.close_connection = True
threading.Thread(target=HS.ThreadingHTTPServer(("0.0.0.0", 8088), N).serve_forever, daemon=True).start()
def bagli(k=None): return sum(len(v) for a, v in KANAL.items() if k in (None, a))
def kes():
    with KILIT:
        for v in KANAL.values():
            for q in v: q.put(None)

# ---- Firestore isteklerini sayan geçit
SAY = []
class G(HS.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def gec(self):
        SAY.append((time.time(), self.command, self.path)); n = int(self.headers.get("Content-Length") or 0); b = self.rfile.read(n) if n else None
        h = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "content-length", "accept-encoding", "connection")}
        try:
            with urllib.request.urlopen(urllib.request.Request("http://127.0.0.1:8080" + self.path, data=b, method=self.command, headers=h), timeout=30) as r: c, g, t = r.status, r.read(), r.headers.get("Content-Type")
        except urllib.error.HTTPError as e: c, g, t = e.code, e.read(), e.headers.get("Content-Type")
        except Exception: c, g, t = 502, b"", None
        self.send_response(c); self.send_header("Content-Type", t or "application/json"); self.send_header("Content-Length", str(len(g))); self.end_headers(); self.wfile.write(g)
    do_GET = do_POST = do_PATCH = do_DELETE = gec
threading.Thread(target=HS.ThreadingHTTPServer(("0.0.0.0", 8081), G).serve_forever, daemon=True).start()
def istek(sn): n = len(SAY); time.sleep(sn); return len(SAY) - n, [x[2].split("documents")[-1][:60] for x in SAY[n:n + 6]]

SRV = f"{PKG}/.data.cloud.InstantService"
def servis(): return "isForeground=true" in sh(f"dumpsys activity services {SRV}")
def duran(): # duran bildirimin kaydı
    o = sh("dumpsys notification --noredact"); i = o.find("Anlık bildirimler açık"); return i >= 0
def kanal():
    o = sh(f"dumpsys notification --noredact"); m = re.search(r"NotificationChannel\{mId='adt_instant'[^\n]*?mImportance=(-?\d+)", o); return m.group(1) if m else "yok"
def gorunur(m): return m in sh("dumpsys notification --noredact")
def pid(): return sh(f"pidof {PKG}").strip().split(" ")[0]
def ayar(k): m = re.search(rf'name="{k}" value="(\w+)"', sh(f"cat {DATA}/shared_prefs/adt_settings.xml")); return m.group(1) if m else "kayıt yok"

# ---- Google'ın yerine: Worker'ın yolladığı bildirimi telefona, gerçeğinin geldiği alıcıya bırakır
FCM = []; AYARDOSYA = {"url": "", "app": "", "sender": ""}; DOLU = {"url": "http://10.0.2.2:8787", "app": "1:123456:android:0a1b2c3d", "sender": "123456"}
class F(HS.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def ver(self, c, o): b = json.dumps(o).encode(); self.send_response(c); self.send_header("Content-Type", "application/json"); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self): self.ver(200, AYARDOSYA)
    def do_POST(self):
        g = self.rfile.read(int(self.headers.get("Content-Length") or 0)).decode()
        if "token" in self.path: return self.ver(200, {"access_token": "e", "expires_in": 3600})
        m = json.loads(g)["message"]; FCM.append((time.time(), m)); self.ver(200, {"name": "x"})
        if m["token"].startswith("sahte-"):
            sh(f"cmd deviceidle tempwhitelist -d 20000 {PKG}") # Google Play hizmetleri de yüksek öncelikte bunu yapar
            sh(f"am broadcast -f 0x10000000 -n {PKG}/com.google.firebase.iid.FirebaseInstanceIdReceiver -a com.google.android.c2dm.intent.RECEIVE --es google.message_id m{len(FCM)} --es from 123456 " + " ".join(f"--es {k} {v}" for k, v in m["data"].items()))
threading.Thread(target=HS.ThreadingHTTPServer(("0.0.0.0", 8788), F).serve_forever, daemon=True).start()
WR = [None]
def isci(ac_):
    if not ac_: subprocess.run("pkill -f '[w]rangler'; pkill -f '[w]orkerd'; true", shell=True); return
    subprocess.Popen("npx wrangler dev --port 8787 > /tmp/wr.log 2>&1", shell=True, cwd="/tmp/isci", stdin=subprocess.DEVNULL, start_new_session=True)
def aracı(to, jeton): return http("POST", "http://127.0.0.1:8787/", {"to": to}, jeton)[0]
sayac = [0]
def yazdir(ne="mesaj"):
    sayac[0] += 1; i = sayac[0]; met = f"Selam{i}x"
    if ne == "davet": yazb(C + "/live/invite", {"from": AU, "name": f"Ada{i}x", "at": simdi()}, T); met = f"Ada{i}x seninle"
    elif ne == "oneri": http("POST", P + C + "/recs", {"fields": {k: enc(v) for k, v in {**sarki(3), "from": AU, "note": met, "at": simdi()}.items()}}, T)
    else: yazb(MS + f"m{i}", {"from": AU, "text": met, "at": simdi()}, T)
    return met
def gonder(ad, ne="mesaj", sinir=20, ist=True):
    """Ada'nın telefonunun yaptığı: yaz, aracıya haber ver. Bildirimin kaç saniyede düştüğünü ölçer."""
    met = yazdir(ne); p0 = pid(); t = time.time(); k = aracı(DU, T); ok = False
    while time.time() - t < (sinir if ist else 8):
        if gorunur(met): ok = True; break
        time.sleep(.3)
    s = round(time.time() - t, 1); bekle(f"{ad}: {ne}", ok, ist); yaz("     aracı", k, "| süre", s if ok else "gelmedi", "| önce süreç", p0 or "kapalı"); return ok
def kapat(): # ana ekrana dön, son uygulamalardan at
    sh("input keyevent 3"); time.sleep(2); sh(f"am kill {PKG}"); time.sleep(1)
    t = re.search(r"taskId=(\d+)[^\n]*" + PKG, sh("am stack list"))
    if t: sh(f"am stack remove {t.group(1)}"); time.sleep(2)
def golge(ad): sh("cmd statusbar expand-notifications"); time.sleep(2.5); resim(ad); sh("cmd statusbar collapse"); time.sleep(1); resim(ad + "-cubuk")
def kur(yol): r = adb("install", "-r", yol, timeout=300).strip(); yaz("kurulum", r[-60:]); return "Success" in r
def ntf(): sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS") if int(API) >= 33 else None
def hazir(): adb("root"); time.sleep(3); adb("wait-for-device"); sh("settings put system screen_off_timeout 1800000"); sh("wm dismiss-keyguard"); sh("settings put global hide_error_dialogs 1"); sh("settings put secure show_ime_with_hard_keyboard 0")
def ilk():
    ac(); time.sleep(6); ayar_koy("adt_settings", [a for a in AYAR]); ayar_koy("adt_account", ['<boolean name="onboarded" value="true" />'])
def islem(sn):
    def t():
        s = sh(f"cat /proc/{pid()}/stat").rsplit(")", 1)[-1].split(); return int(s[11]) + int(s[12]) if len(s) > 12 else 0
    def b(): return sum(int(x) for l in sh(f"cat /proc/{pid()}/net/dev").splitlines() if ":" in l and "lo:" not in l for x in (l.split(":")[1].split()[0], l.split(":")[1].split()[8]))
    a, c = t(), b(); time.sleep(sn); return (t() - a) * 10, b() - c

def ayar_getir(): # 3 saat geçmiş gibi: uygulama ayar dosyasına yeniden bakar
    sh(f"am force-stop {PKG}"); sh(f"sed -i '/config_at/d' {DATA}/shared_prefs/adt_fcm.xml"); ac(); time.sleep(6)
def cihaz(): return oku(C + f"/live/fcm_{DU}")[1].get("t") or {}
def giris(yeni=False):
    git_("profile")
    if yeni: dokun("HESAP AÇ", True, 2); gir("deniz@ornek.test", "Deniz")
    else: dokun("GİRİŞ YAP", True, 2); gir("deniz@ornek.test")
def oldur():
    sh("input keyevent 3"); time.sleep(2); sh(f"am kill {PKG}"); time.sleep(1.5)
    if pid(): sh(f"kill -9 {pid()}"); time.sleep(1)
def eski_ac(): # eski sürümdeki tek anahtar; pil sorusu çıkarsa geri
    git_("settings:bildirimler", 5); dokun("Davetler her zaman", bekle=4)
    for _ in range(2):
        if PKG not in sh("dumpsys window | grep mCurrentFocus"): sh("input keyevent 4"); time.sleep(1.5)

try:
    hazir(); [sh(f"settings put global {k} 0") for k in ("animator_duration_scale", "transition_animation_scale", "window_animation_scale")]
    shutil.copytree(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../push"), "/tmp/isci", dirs_exist_ok=True)
    pem = subprocess.run("openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 2>/dev/null", shell=True, capture_output=True, text=True).stdout
    open("/tmp/isci/.dev.vars", "w").write("FCM_KEY='" + json.dumps({"project_id": "demo-adt", "client_email": "a@demo", "private_key": pem}) + "'\nFIRESTORE_URL=http://127.0.0.1:8080/v1\nFCM_URL=http://127.0.0.1:8788/fcm\nTOKEN_URL=http://127.0.0.1:8788/token\n"); isci(True)
    yaz("API", API, "öykünücüler", olana(lambda: http("GET", "http://127.0.0.1:8080/")[0] == 200 and http("GET", "http://127.0.0.1:9099/")[0] == 200, 5), "aracı", olana(lambda: http("GET", "http://127.0.0.1:8787/")[1].get("anahtar"), 60)); time.sleep(15)
    kayit = lambda e, n: http("POST", A + "signUp?key=demo", {"email": e, "password": "sifre123", "returnSecureToken": True, "displayName": n})[1]
    ada = kayit("ada@ornek.test", "Ada"); T, AU = ada["idToken"], ada["localId"]; CAN = kayit("can@ornek.test", "Can")["idToken"]
    yazb(f"profiles/{AU}", {"name": "Ada", "username": "ada.k", "avatar": "", "lastSeen": 0, "active": False, "top": ["Yörünge"]}, T); http("POST", P + "usernames?documentId=ada.k", {"fields": {"uid": enc(AU)}}, T)
    simdi = lambda: int(time.time() * 1000); sarki = lambda i: {"songId": f"sample{i:05d}", "title": SARKI[i][0], "artist": SARKI[i][1], "thumb": "", "duration": 170}
    PR = os.environ.get("PARCA", "b"); BOS = {"url": "", "app": "", "sender": ""}
    if PR == "g":
        AYARDOSYA.update(DOLU); kur(YENI); ntf(); ilk(); giris(True)
        D = [d for d in http("GET", P + "usernames", t="owner")[1].get("documents", []) if not d["name"].endswith("ada.k")]; DU = dec(D[0]["fields"]["uid"])
        x, y = sorted((AU, DU)); C = f"friends/{x}_{y}"; http("PATCH", P + C, {"fields": {k: enc(v) for k, v in {"members": [x, y], "from": AU, "status": "accepted", "createdAt": simdi()}.items()}}, "owner")
        ayar_getir(); git_("friends", 25)
        yaz("\n".join(l for l in sh("logcat -d").splitlines() if re.search(r"FirebaseDeneme|FirebaseMess|Installations", l))[-6000:]); bekle("uydurma anahtarla jeton yok, eski yol sürer", len(oku(C + f"/live/fcm_{DU}")[1].get("t") or {}), 0); git_("settings:bildirimler", 5); resim("g-ayar"); cokme("gerçek kitaplık")
        raise SystemExit
    if PR == "m":
        yaz("== misafir"); AYARDOSYA.update(DOLU); kur(ESKI); ntf(); ilk(); ac(); time.sleep(4); sh("input keyevent 3"); kur(YENI); time.sleep(5); ac(); time.sleep(7); bekle("misafir servis yok", servis(), False); bekle("misafir bağlantı açmaz", bagli(), 0); bekle("jeton alınmaz", "done_" in sh(f"cat {DATA}/shared_prefs/adt_fcm.xml"), False); git_("settings:bildirimler", 5); resim("01-ayar-misafir"); cokme("misafir")
        raise SystemExit
    kur(ESKI); ntf(); ilk(); veri_koy(); indirme_koy(); giris(True)
    D = [d for d in http("GET", P + "usernames", t="owner")[1].get("documents", []) if not d["name"].endswith("ada.k")]; DU = dec(D[0]["fields"]["uid"]) if D else "yok"; yaz("Deniz", DU[:6])
    x, y = sorted((AU, DU)); C = f"friends/{x}_{y}"; MS = C + "/msgs/"
    http("PATCH", P + C, {"fields": {k: enc(v) for k, v in {"members": [x, y], "from": AU, "status": "accepted", "createdAt": simdi()}.items()}}, "owner")
    AK = "adtm" + "A" * 24; yazb(C + f"/live/push_{AU}", {"topic": AK, "at": 1}, T)
    git_("friends", 6); bekle("eski sürüm hazır", olana(lambda: bool(oku(C + f"/live/push_{DU}")[1].get("topic")), 280)); bekle("dokunmayanda kayıt yok", ayar("instant_always"), "kayıt yok"); once = durum(); yaz("ÖNCE", once)

    if PR == "a":
        yaz("== eskiden elle açmış kişi"); eski_ac(); resim("02-eski-acti"); bekle("eski sürümde servis", servis()); bekle("eski kayıt", ayar("instant_always"), "true")
        git_(f"friend:{AU}", 8); sh("input keyevent 3"); time.sleep(5); yaz("  eski sürüm, arkadaş sayfası arka planda 60 sn, Firestore isteği:", istek(60))
        kur(YENI); bekle("güncelleyince bugünkü gibi sürer (aracı kurulmadan)", olana(servis, 40)); time.sleep(12); bekle("duran bildirim", duran()); golge("03-duran")
        ac(); time.sleep(6); git_("settings:bildirimler", 5); resim("04-ayar-aracisiz")
        AYARDOSYA.update(DOLU); ayar_getir(); bekle("aracı kurulunca cihaz yazılır", olana(lambda: len(cihaz()) == 1, 40)); bekle("servis kalkar", olana(lambda: not servis(), 15)); bekle("duran bildirim kalkar", olana(lambda: not duran(), 10)); golge("05-durmuyor"); oldur(); bekle("süreç kapalı", pid(), ""); gonder("kapalı uygulama"); cokme("elle açan")
    elif PR == "k":
        yaz("== eskiden elle kapatmış kişi"); eski_ac(); bekle("açıldı", ayar("instant_always"), "true"); git_("settings:bildirimler", 5); dokun("Davetler her zaman", bekle=3); bekle("kapatınca kayıt", ayar("instant_always"), "false"); sh("input keyevent 3")
        AYARDOSYA.update(DOLU); kur(YENI); time.sleep(5); ac(); time.sleep(8); git_("friends", 8); bekle("kayıt değişmedi", ayar("instant_always"), "false"); bekle("servis yok", servis(), False); bekle("cihaz yazılmadı", len(cihaz()), 0); git_("settings:bildirimler", 5); resim("06-kapatan-ayar"); oldur(); gonder("kapatan kişiye anında gelmez", ist=False); cokme("kapatan")
    else:
        yaz("== güncelleme, aracı daha kurulmamış"); ac(); time.sleep(3); sh("input keyevent 3"); kur(YENI); time.sleep(6); ac(); time.sleep(8); resim("10-ana"); bekle("servis yok", servis(), False); bekle("duran bildirim yok", duran(), False); bekle("cihaz yazılmadı", len(cihaz()), 0)
        son = durum(); yaz("SONRA", son); kayip = {k: (once[k], son[k]) for k in once if once[k] != son[k] and not (type(once[k]) is int and son[k] >= once[k])}; bekle("veri korundu", kayip, {}); bekle("hesap durdu", DU in sh(f"cat {DATA}/shared_prefs/adt_account.xml"))
        ac(); time.sleep(5); git_("settings:bildirimler", 5); resim("11-ayar-aracisiz"); cokme("güncelleme")
        kt = oku(C + f"/live/push_{DU}")[1].get("topic"); sh("input keyevent 3"); time.sleep(1); met = yazdir(); urllib.request.urlopen(urllib.request.Request(f"http://127.0.0.1:8088/{kt}", data=b"i", method="POST"), timeout=10).read(); bekle("eski yol sürüyor (uygulama arka planda)", olana(lambda: gorunur(met), 15))
        yaz("== aracı kurulur, uygulama güncellenmeden öğrenir"); AYARDOSYA.update(DOLU); ayar_getir(); bekle("cihaz arkadaşa yazılır", olana(lambda: len(cihaz()) == 1, 60)); yaz("  ", {k: v["k"][:9] for k, v in cihaz().items()}); bekle("servis yok", servis(), False); git_("settings:bildirimler", 5); resim("12-ayar-fcm")
        bekle("arkadaş olmayan tetikleyemez", (aracı(DU, CAN), len(FCM)), (403, 0)); bekle("sahte jeton tetikleyemez", aracı(DU, "a.b.c"), 401)
        yaz("== uygulama kapalı"); oldur(); bekle("süreç kapalı", pid(), ""); gonder("kapalı uygulama"); golge("13-golge"); yaz("  içerik", FCM[-1][1]); bekle("içerikte mesaj ve ad yok", set(FCM[-1][1]["data"]) == {"k", "f"} and "notification" not in FCM[-1][1])
        oldur(); gonder("kapalı uygulama", "davet"); oldur(); gonder("kapalı uygulama", "oneri"); gonder("hemen arkasından"); bekle("duran bildirim yok", duran(), False); cokme("kapalı")
        yaz("== uyku"); oldur(); sh("input keyevent 223"); sh("dumpsys battery unplug"); time.sleep(2); yaz("  ", sh("dumpsys deviceidle force-idle deep").strip()[-60:]); time.sleep(15); gonder("derin uykuda", sinir=30); sh("dumpsys deviceidle unforce"); sh("dumpsys battery reset"); sh("input keyevent 224"); sh("wm dismiss-keyguard"); cokme("uyku")
        yaz("== arka planda açık kalan sayfa"); git_(f"friend:{AU}", 8); sh("input keyevent 3"); time.sleep(12); n = istek(45); yaz("  Firestore isteği 45 sn:", n); bekle("arka planda sorgulamaz", n[0] <= 2)
        git_(f"chat:{AU}", 8); sh("input keyevent 3"); time.sleep(3); gonder("sohbet açık kalmış, arka planda")
        yaz("== gönderen taraf"); yazb(C + f"/live/fcm_{AU}", {"t": {"d1": {"k": "ada-telefonu", "at": simdi()}}, "at": simdi()}, T); adaya = lambda: [m for _, m in FCM if m["token"] == "ada-telefonu"]; nada = lambda: len([o for o in OLAY if o[1] == "POST" and o[2] == AK])
        sh(f"am force-stop {PKG}"); git_(f"chat:{AU}", 9); resim("14-sohbet")
        def yolla(m):
            kt = next((k for k in agac().iter("node") if k.get("class", "").endswith("EditText")), None)
            if kt is None: yaz("  yazı kutusu yok"); return
            b = list(map(int, re.findall(r"\d+", kt.get("bounds")))); sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}"); time.sleep(.6); sh(f"input text {m}"); time.sleep(.4)
            if not dokun("Gönder", True, .3): sh("input keyevent 66")
        n0 = nada(); yolla("bir"); bekle("mesajda arkadaşa bildirim gider", olana(lambda: len(adaya()) >= 1, 10)); yaz("   gönderen doğru:", adaya()[-1]["data"].get("f") == DU if adaya() else None); yolla("iki"); yolla("uc"); time.sleep(8); yaz("  3 mesaj,", len(adaya()), "bildirim"); bekle("sonrakiler de haber verilir", 2 <= len(adaya()) <= 3); bekle("eski yola gerek kalmadı", nada() - n0, 0)
        isci(False); time.sleep(6); n0 = nada(); yolla("dort"); bekle("aracı çökükse eski yoldan gider", olana(lambda: nada() > n0, 30)); isci(True); olana(lambda: http("GET", "http://127.0.0.1:8787/")[0] == 200, 40); geri_klavye(); cokme("gönderen")
        yaz("== ayarı kapatıp açma"); git_("settings:bildirimler", 5); dokun("Bildirimler anında gelsin", bekle=4); bekle("kayıt", ayar("instant_always"), "false"); resim("15-ayar-kapali"); oldur(); gonder("ayar kapalı", ist=False)
        git_("settings:bildirimler", 5); dokun("Bildirimler anında gelsin", bekle=6); oldur(); gonder("ayar yeniden açık")
        if int(API) >= 34:
            yaz("== yeniden başlatma"); adb("reboot"); time.sleep(25); adb("wait-for-device", timeout=180); bekle("açıldı", olana(lambda: sh("getprop sys.boot_completed").strip() == "1", 240)); hazir(); time.sleep(20); gonder("yeniden başladı, uygulama açılmadı", sinir=40)
        yaz("== çıkış"); git_("profile"); (kaydir_bul("Hesap", 7), dokun("Hesap", True, 3)); kaydir_bul("ÇIKIŞ YAP"); dokun("ÇIKIŞ YAP", True, 2); dokun("ÇIKIŞ YAP", True, 6, son=True); bekle("bağlantı kapanır", olana(lambda: bagli() == 0, 140)); oldur(); gonder("çıkış yapana gelmez", ist=False); cokme("çıkış")
except SystemExit: pass
except Exception: yaz("BETİK HATASI", traceback.format_exc()); hata += 1
yaz("SONUÇ", "TEMİZ" if not hata else f"{hata} HATA")
yaz("ntfy olayları", [(round(o[0] - T0), o[1], o[2][:6], o[3]) for o in OLAY][-60:])
subprocess.run(f"tail -40 /tmp/wr.log > {CIKTI}/wr.log", shell=True); rapor.close()
subprocess.run('pkill -f "[w]rangler"; pkill -f "[w]orkerd"; pkill -f "[e]mulators:start"; pkill -f "[c]loud-firestore"; true', shell=True)
os._exit(0)
