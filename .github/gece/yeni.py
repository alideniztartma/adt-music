#!/usr/bin/env python3
"""İki hesap, tek sanal telefon, gerçek Firestore kuralları: 2.9 -> 2.10: rozet, haftanın şarkısı, tepki, tahmin yarışı."""
import json, os, subprocess, sys, time, urllib.request, urllib.error
K = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "telefon.py")).read()
exec(K[:K.index('\ntry:\n    adb("root")')])
FB = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fb")
subprocess.Popen("firebase emulators:start --only auth,firestore --project demo-adt > /tmp/fb.log 2>&1", shell=True, cwd=FB, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True)
P = "http://127.0.0.1:8080/v1/projects/demo-adt/databases/(default)/documents/"; A = "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:"
def http(m, u, b=None, t=None):
    r = urllib.request.Request(u, data=json.dumps(b).encode() if b is not None else None, method=m, headers={"Content-Type": "application/json", **({"Authorization": "Bearer " + t} if t else {})})
    try:
        with urllib.request.urlopen(r, timeout=20) as x: return x.status, json.loads(x.read() or b"{}")
    except urllib.error.HTTPError as e: return e.code, {}
    except Exception as e: return 0, {"hata": str(e)}
def enc(v):
    if isinstance(v, bool): return {"booleanValue": v}
    if isinstance(v, int): return {"integerValue": str(v)}
    if isinstance(v, str): return {"stringValue": v}
    if isinstance(v, list): return {"arrayValue": {"values": [enc(x) for x in v]}}
    return {"mapValue": {"fields": {k: enc(x) for k, x in v.items()}}}
def dec(o):
    if "mapValue" in o: return {k: dec(v) for k, v in o["mapValue"].get("fields", {}).items()}
    if "arrayValue" in o: return [dec(v) for v in o["arrayValue"].get("values", [])]
    if "integerValue" in o: return int(o["integerValue"])
    return next(iter(o.values()))
def oku(yol, t="owner"): c, d = http("GET", P + yol, t=t); return c, {k: dec(v) for k, v in d.get("fields", {}).items()}
def yazb(yol, f, t): return http("PATCH", P + yol, {"fields": {k: enc(v) for k, v in f.items()}}, t)[0]
hata = 0; PARCA = os.environ.get("BOLUM", "yeni")
def bekle(ad, al, ist=True):
    global hata; ok = al == ist; hata += not ok; yaz("  ✓" if ok else "  !!! HATA", ad, "" if ok else f"geldi: {al} beklenen: {ist}")
def olana(f, sn=25):
    son = time.time() + sn
    while time.time() < son:
        if f(): return True
        time.sleep(1)
    return False
def yaz_kutu(etiket, metin):
    if dokun(etiket, True, 1): sh(f"input text '{metin.replace(' ', '%s')}'"); time.sleep(.8)
bildirim = [2]
def git_(k, sn=4):
    ac(f"--es shortcut {k}"); time.sleep(sn)
    # Kullanım sayıları kartı ilk açılışta alttaki düğmeleri örter
    if bildirim[0] > 0:
        bildirim[0] -= 1; q = bul("TAMAM", True)
        if q: sh(f"input tap {q[0]} {q[1]}"); time.sleep(1); bildirim[0] = 0
def kapat_klavye(): geri_klavye()
def gir(posta, ad=None):
    if ad: yaz_kutu("Adın", ad)
    yaz_kutu("E-posta", posta); yaz_kutu("Şifre (en az 6 karakter)", "sifre123"); kapat_klavye()
    dokun("HESAP AÇ" if ad else "GİRİŞ YAP", True, 6)
def favlar(uid, t="owner"): return [s["title"] for s in oku(f"profiles/{uid}/songs/_kart", t)[1].get("favs", [])]
def kaydir_bul(m, n=5, kesin=True):
    for _ in range(n):
        p = bul(m, kesin)
        if p and p[1] < 1950: return True
        sh("input swipe 540 1600 540 900 300"); time.sleep(1)
    return False
def kaydir_yukari_bul(m, n=5):
    for _ in range(n):
        if bul(m): return True
        sh("input swipe 540 900 540 1600 300"); time.sleep(1)
    return False
try:
    adb("root"); time.sleep(3); adb("wait-for-device"); sh("settings put system screen_off_timeout 1800000"); sh("wm dismiss-keyguard"); sh("settings put global hide_error_dialogs 1"); [sh(f"settings put global {k} 0") for k in ("animator_duration_scale", "transition_animation_scale", "window_animation_scale")]
    yaz("öykünücüler", olana(lambda: http("GET", "http://127.0.0.1:8080/")[0] == 200 and http("GET", "http://127.0.0.1:9099/")[0] == 200, 90)); time.sleep(15)
    sh("settings put secure show_ime_with_hard_keyboard 0")
    # Ada: öbür telefon yerine doğrudan sunucuya yazar
    ada = http("POST", A + "signUp?key=demo", {"email": "ada@ornek.test", "password": "sifre123", "returnSecureToken": True, "displayName": "Ada"})[1]; T, AU = ada["idToken"], ada["localId"]
    can = http("POST", A + "signUp?key=demo", {"email": "can@ornek.test", "password": "sifre123", "returnSecureToken": True})[1]["idToken"]
    bekle("Ada'nın profili", yazb(f"profiles/{AU}", {"name": "Ada", "username": "ada.k", "avatar": "", "lastSeen": 0, "active": False, "top": ["Yörünge"]}, T), 200)
    bekle("Ada'nın kullanıcı adı", http("POST", P + "usernames?documentId=ada.k", {"fields": {"uid": enc(AU)}}, T)[0], 200)

    yaz("== yayındaki sürüm"); yaz(adb("install", "-r", ESKI, timeout=240).strip()); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    ac(); time.sleep(5); ayar_koy("adt_settings", AYAR); ayar_koy("adt_account", ['<boolean name="onboarded" value="true" />']); veri_koy(); indirme_koy(12 if PARCA == "yaris" else 2)
    git_("profile"); dokun("HESAP AÇ", True, 2); gir("deniz@ornek.test", "Deniz")
    D = [d for d in http("GET", P + "usernames", t="owner")[1].get("documents", []) if not d["name"].endswith("ada.k")]
    DU = dec(D[0]["fields"]["uid"]) if D else "yok"; ad = D[0]["name"].split("/")[-1] if D else "yok"; yaz("Deniz", ad)
    x, y = sorted((AU, DU)); C = f"friends/{x}_{y}"; MS = C + "/msgs/"; K = f"profiles/{DU}/songs/_kart"
    sarki = lambda i: {"songId": f"sample{i:05d}", "title": SARKI[i][0], "artist": SARKI[i][1], "thumb": "", "duration": 170}
    http("PATCH", P + C, {"fields": {k: enc(v) for k, v in {"members": [x, y], "from": AU, "status": "accepted", "createdAt": int(time.time() * 1000)}.items()}}, "owner")
    simdi = lambda: int(time.time() * 1000)
    bekle("Ada'nın kartı", yazb(f"profiles/{AU}/songs/_kart", {"bio": "Sahilde", "color": 3, "favs": [sarki(3), sarki(4)], "badges": ["night", "streak7"], "week": sarki(6), "weekAt": simdi(), "at": 5}, T), 200)
    git_("profile"); dokun("Favori şarkılarını ekle", True, 3); dokun("Gece Vapuru", True, .8); dokun("Kırık Plak", True, .8); dokun("BİTTİ", True, 2)
    bekle("eski sürümde favoriler", olana(lambda: len(favlar(DU, T)) == 2)); resim("00-eski-profil"); cokme("eski")
    def kart(t="owner"): return oku(K, t)[1]
    def mesajlar(): return {d["name"].split("/")[-1]: {k: dec(v) for k, v in d.get("fields", {}).items()} for d in http("GET", P + C + "/msgs?pageSize=100", t="owner")[1].get("documents", [])}

    yaz("== güncelleme"); bildirim[0] = 1; yaz(adb("install", "-r", YENI, timeout=240).strip()); ac(); time.sleep(8); resim("01-ana")
    git_("profile"); resim("02-profil"); bekle("favoriler durur", bool(kaydir_bul("Gece Vapuru", 9) or bul("Gece Vapuru", True)) and len(favlar(DU)) == 2)
    bekle("rozetler kendiliğinden paylaşılmaz", kart().get("badges"), None)

    if PARCA == "yeni":
        yaz("== haftanın şarkısı"); kaydir_yukari_bul("@deniz", 9); kaydir_bul("Haftanın şarkısını seç"); dokun("Haftanın şarkısını seç", True, 3); resim("03-hafta-sec"); dokun("Işıklar Sönünce", True, 2); resim("04-hafta-secildi")
        bekle("haftanın şarkısı Ada'ya gider", olana(lambda: (kart(T).get("week") or {}).get("title") == "Işıklar Sönünce")); bekle("favoriler bozulmadı", len(favlar(DU, T)), 2)
        yaz("== rozet"); r = kaydir_bul("ARKADAŞLARIMA GÖSTER"); resim("05-rozet"); dokun("ARKADAŞLARIMA GÖSTER", True, 2); bekle("rozetler Ada'ya gider", olana(lambda: len(kart(T).get("badges") or []) > 0)); yaz(kart().get("badges")); resim("06-rozet-acik")
        bekle("yabancı kartı okuyamaz", oku(K, can)[0], 403)
        git_("profile"); kaydir_bul("Bölümler", 9); dokun("Bölümler", True, 3); dokun("Rozetlerin görünsün", True, 1); resim("07-rozet-gizli"); bekle("gizleyince Ada'nınki boşalır", olana(lambda: not kart(T).get("badges"))); cokme("profil")

        yaz("== vitrin"); V = f"profiles/{DU}/songs/_vitrin"; git_("profile"); kaydir_bul("Vitrin", 9); dokun("Vitrin", True, 4); resim("06b-vitrin"); r = bul("Lale Sokağı"); dokun("Lale Sokağı", bekle=2); resim("06c-vitrin-secildi")
        bekle("vitrin Ada'ya gider", olana(lambda: any(a["n"] == "Lale Sokağı" for a in (oku(V, T)[1].get("artists") or [])))); bekle("yabancı vitrini okuyamaz", oku(V, can)[0], 403)
        git_("profile"); dokun("Profili düzenle", bekle=3); kaydir_bul("Düz renk"); dokun("Düz renk", True, 2); bekle("kapak seçimi gider", olana(lambda: oku(V, T)[1].get("cover") == "renk")); resim("06d-kapak"); cokme("vitrin")
        bekle("Ada vitrini", yazb(f"profiles/{AU}/songs/_vitrin", {"lists": [{"n": "Sahil", "s": [sarki(1), sarki(2), sarki(5), sarki(7)]}], "artists": [{"n": "Şehir Uykusu", "i": ""}], "cover": "kapaklar", "photo": "", "order": ["listeler", "simdi"]}, T), 200)
        yaz("== canlı profil"); O = f"profiles/{DU}/songs/_ozet"; bekle("özetim Ada'ya gider", olana(lambda: oku(O, T)[0] == 200, 90)); oz = oku(O, T)[1] if oku(O, T)[0] == 200 else {}; yaz({k: v for k, v in oz.items() if k in ("min", "part", "top")}, len(oz.get("ka") or []), len(oz.get("ks") or []))
        bekle("yabancı özeti okuyamaz", oku(O, can)[0], 403); bekle("ilk üç sanatçı herkese açık profilde yok", not (oku(f"profiles/{DU}", can)[1].get("top")))
        ort = {"min": 1240, "part": 3, "top": [{"n": "Şehir Uykusu", "m": 412}, {"n": "Lale Sokağı", "m": 233}, {"n": "Asi Kıyısı", "m": 96}], "ka": (oz.get("ka") or [])[:3] + [f"{i:012x}" for i in range(9)], "ks": (oz.get("ks") or [])[:2] + [f"{i:012x}" for i in range(20)]}
        bekle("Ada özetini yazar", yazb(f"profiles/{AU}/songs/_ozet", ort, T), 200); bekle("Ada çaldığını yazar", yazb(f"profiles/{AU}/songs/_simdi", {**sarki(4), "duration": 600, "from": simdi() - 60000, "until": simdi() + 540000}, T), 200)
        bekle("yabancı çalanı okuyamaz", oku(f"profiles/{AU}/songs/_simdi", can)[0], 403)
        git_(f"friend:{AU}", 7); bekle("arkadaşın çaldığı görünür", bool(bul("DİNLİYOR"))); resim("08b-canli"); sh("input swipe 540 1700 540 900 300"); time.sleep(1.5); resim("08c-canli-alt"); bekle("arkadaşın listesi görünür", bool(kaydir_yukari_bul("4 şarkı"))); dokun("4 şarkı", bekle=3); resim("08d-liste"); bekle("liste açılır", bool(bul("KARIŞTIR"))); sh("input keyevent 4"); time.sleep(1)
        git_("profile"); kaydir_bul("Bölümler", 9); dokun("Bölümler", True, 3); dokun("Müzik özetin görünsün", True, 2); resim("07b-ozet-gizli"); bekle("gizleyince özet silinir", olana(lambda: oku(O, T)[0] == 404)); cokme("canlı")
        yaz("== arkadaş sayfası"); git_(f"friend:{AU}", 6); resim("08-arkadas"); kaydir_bul("Tepki"); resim("09-arkadas-alt"); dokun("Tepki", True, 1.5); resim("10-tepki"); dokun("🔥", True, 2); resim("11-tepki-verildi")
        fid = f"fav_{DU}_sample00003"; bekle("tepki sohbete düşer", olana(lambda: fid in mesajlar())); yaz(mesajlar().get(fid))
        bekle("arkadaşın haftası görünür", bool(kaydir_yukari_bul("Dolunay"))); cokme("tepki")

        yaz("== ana sayfa rafı"); sh(f"am force-stop {PKG}"); ac(); time.sleep(9); bekle("raf görünür", kaydir_bul("Arkadaşların bu hafta", 6)); resim("21-ana-raf")
        yaz("== internetsiz"); ag(False); sh(f"am force-stop {PKG}"); git_("profile", 6); resim("22-internetsiz"); bekle("profil dolu", bool(kaydir_bul("Gece Vapuru", 9) or bul("Gece Vapuru", True))); ag(True); cokme("internetsiz")
        yaz("== çıkış"); git_("profile"); (kaydir_bul("Hesap", 7), dokun("Hesap", True, 3)); kaydir_bul("ÇIKIŞ YAP"); dokun("ÇIKIŞ YAP", True, 2); dokun("ÇIKIŞ YAP", True, 6, son=True)
        sh(f"am force-stop {PKG}"); ac(); time.sleep(8); resim("23-misafir"); bekle("misafirde raf yok", kaydir_bul("Arkadaşların bu hafta", 4), False); git_("profile"); resim("24-misafir-profil"); cokme("misafir")
    else:
        def oyna(n=10):
            for i in range(n):
                t = agac(); s = [k for k in (t.iter("node") if t is not None else []) if k.get("clickable") == "true"]
                ss = sorted({tuple(map(int, re.findall(r"\d+", k.get("bounds")))) for k in s}, key=lambda b: b[1]); ss = [b for b in ss if b[2] - b[0] > 800 and b[1] > 900]
                if len(ss) < 4: yaz("  şık bulunamadı", i, len(ss)); resim(f"oyun-bos-{i}"); break
                b = ss[i % 4]; sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}"); time.sleep(.9)
                if i == 0: resim("oyun-yanit")
                time.sleep(4)
        yaz("== yarış: Deniz çağırır"); git_(f"friend:{AU}", 5); kaydir_bul("Tahmin yarışı"); dokun("Tahmin yarışı", True, 4); resim("12-yaris-kur"); kaydir_bul("İndirdiklerim", 3); dokun("İndirdiklerim", True, 1); dokun("BAŞLA", True, 3); resim("13-yaris-oyun"); oyna(); time.sleep(3); resim("14-yaris-sonuc")
        dokun("YARIŞA ÇAĞIR", True, 3); resim("15-yaris-gitti"); bekle("davet sohbette", olana(lambda: any(k.startswith(f"oyun_{DU}") for k in mesajlar())))
        dv = next(((k, m) for k, m in mesajlar().items() if k.startswith(f"oyun_{DU}")), None)
        if dv:
            g = dv[1]["game"]; yaz(dv[1]["text"], "| soru", len(g["rounds"]), "şık", [len(r["opts"]) for r in g["rounds"]], "| boyut", len(json.dumps(dv[1])))
            bekle("Ada yanıtlar", yazb(MS + dv[0] + "_y", {"from": AU, "at": simdi(), "text": "Ben de oynadım", "game": {"v": 1, "score": 100, "correct": 1, "total": 10, "of": dv[0]}}, T), 200)
            git_(f"chat:{AU}", 7); resim("16-sohbet-sonuc"); bekle("sonuç görünür", bool(bul("kazan")) or bool(bul("Berabere")))
            yaz("== yarış: Ada çağırır"); http("DELETE", P + MS + dv[0], t="owner"); http("DELETE", P + MS + dv[0] + "_y", t="owner")
            bekle("Ada'nın daveti", yazb(MS + f"oyun_{AU}_1", {"from": AU, "at": simdi(), "text": "Yarışalım mı?", "game": {**g, "score": 5000, "correct": 6}}, T), 200)
            git_("home"); git_(f"chat:{AU}", 7); resim("17-davet"); dokun("Oyna", True, 4); resim("18-davet-acildi"); dokun("OYNA", True, 3); oyna(); time.sleep(4); resim("19-yanit-sonuc")
            yk = f"oyun_{AU}_1_y"; bekle("yanıt kendiliğinden gider", olana(lambda: yk in mesajlar())); yaz(mesajlar().get(yk)); git_(f"chat:{AU}", 7); resim("20-sohbet-bitti"); bekle("oynanan davette Oyna kalmaz", bul("Oyna", True), None)
        cokme("yarış")

except Exception: yaz("BETİK HATASI", traceback.format_exc()); hata += 1
yaz("SONUÇ", "TEMİZ" if not hata else f"{hata} HATA")
subprocess.run("tail -30 /tmp/fb.log > " + CIKTI + "/fb.log; cp " + FB + "/firestore-debug.log " + CIKTI + "/ 2>/dev/null", shell=True)
rapor.close()
subprocess.run('pkill -f "[e]mulators:start"; pkill -f "[c]loud-firestore"; true', shell=True)
