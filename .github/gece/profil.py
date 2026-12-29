#!/usr/bin/env python3
"""İki hesap, tek sanal telefon, gerçek Firestore kuralları: eski sürümde hesap aç, güncelle, profili doldur, arkadaş görsün."""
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
hata = 0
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
    ac(); time.sleep(5); ayar_koy("adt_settings", AYAR); ayar_koy("adt_account", ['<boolean name="onboarded" value="true" />']); veri_koy(); indirme_koy(2)
    git_("friends"); dokun("HESAP AÇ / GİRİŞ YAP", True, 2); gir("deniz@ornek.test", "Deniz"); resim("00-eski-girisli")
    D = [d for d in http("GET", P + "usernames", t="owner")[1].get("documents", []) if not d["name"].endswith("ada.k")]
    DU = dec(D[0]["fields"]["uid"]) if D else "yok"; ad = D[0]["name"].split("/")[-1] if D else "yok"; yaz("Deniz", ad); eski = oku(f"profiles/{DU}")[1]
    x, y = sorted((AU, DU)); C = f"friends/{x}_{y}"
    bekle("Ada istek gönderir", http("POST", P + f"friends?documentId={x}_{y}", {"fields": {k: enc(v) for k, v in {"members": [x, y], "from": AU, "status": "pending", "createdAt": int(time.time() * 1000)}.items()}}, T)[0], 200)
    git_("friends"); dokun("KABUL", True, 3); resim("01-eski-arkadaslar"); bekle("eski sürümde kabul", oku(C)[1].get("status"), "accepted")
    cokme("eski")

    yaz("== güncelleme"); bildirim[0] = 1; yaz(adb("install", "-r", YENI, timeout=240).strip()); ac(); time.sleep(6); resim("02-guncellendi")
    git_("profile"); resim("03-profil-bos")
    bekle("ad ve kullanıcı adı durur", bool(bul("Deniz", True)) and bool(bul("@" + ad, True)))
    yeni = oku(f"profiles/{DU}")[1]; bekle("buluttaki profil aynı", all(yeni.get(k) == eski.get(k) for k in ("name", "username", "avatar")))
    bekle("boş kart yazılmaz", oku(f"profiles/{DU}/songs/_kart")[0], 404)

    yaz("== favori seçme"); dokun("Favori şarkılarını ekle", True, 3); resim("04-sec-bos")
    for s in ("Gece Vapuru", "Kırık Plak", "Işıklar Sönünce"): dokun(s, True, .8)
    resim("05-secildi"); bekle("üç şarkı Ada'ya gider", olana(lambda: favlar(DU, T) == ["Gece Vapuru", "Kırık Plak", "Işıklar Sönünce"]))
    yaz_kutu("Şarkı ya da sanatçı ara", "dolunay"); kapat_klavye(); time.sleep(3); resim("06-arama"); dokun("Dolunay", True, 1); dokun("BİTTİ", True, 2); resim("07-liste")
    a = bul("Işıklar Sönünce", True); b = bul("Gece Vapuru", True)
    if a and b: sh(f"input motionevent DOWN 60 {a[1]}"); [sh(f"input motionevent MOVE 60 {int(a[1] + (b[1] - 40 - a[1]) * k / 8)}") for k in range(1, 9)]; sh(f"input motionevent UP 60 {b[1] - 40}")
    time.sleep(1); resim("08-siralandi"); bekle("sıra Ada'ya gider", olana(lambda: favlar(DU, T) == ["Işıklar Sönünce", "Gece Vapuru", "Kırık Plak", "Dolunay"])); yaz(favlar(DU))
    sh("input keyevent 4"); time.sleep(2); resim("09-profil")

    yaz("== düzenleme"); dokun("Profili düzenle", bekle=3); p = kaydir_bul("Örn. Yağmurda yürürken hep aynı liste"); yaz_kutu("Örn. Yağmurda yürürken hep aynı liste", "Sahilde aksam"); kapat_klavye(); resim("10-duzenle")
    kaydir_bul("KAYDET"); r = bul("KART RENGİ", True)
    if r: sh(f"input tap 540 {r[1] + 110}"); time.sleep(.6)
    resim("11-renk"); dokun("KAYDET", True, 4); resim("12-kaydedildi")
    bekle("söz Ada'ya gider", olana(lambda: oku(f"profiles/{DU}/songs/_kart", T)[1].get("bio") == "Sahilde aksam")); yaz("renk", oku(f"profiles/{DU}/songs/_kart")[1].get("color"))
    bekle("yabancı okuyamaz", oku(f"profiles/{DU}/songs/_kart", can)[0], 403)

    yaz("== gizleme"); git_("profile"); dokun("Profili düzenle", bekle=3); kaydir_bul("Favori şarkıların"); dokun("Favori şarkıların", True, 1); resim("13-gizli"); bekle("gizleyince Ada'nınki boşalır", olana(lambda: favlar(DU, T) == []))
    bekle("liste sahibinde durur", len(oku(f"users/{DU}/data/profile")[1].get("favs", [])), 4); bekle("Ada gizli belgeyi okuyamaz", oku(f"users/{DU}/data/profile", T)[0], 403)
    dokun("Favori şarkıların", True, 1); bekle("açınca geri gelir", olana(lambda: len(favlar(DU, T)) == 4))

    yaz("== internetsiz"); ag(False); sh(f"am force-stop {PKG}"); git_("profile", 6); resim("14-internetsiz"); bekle("internetsiz profil dolu", bool(bul("Deniz", True)) and bool(bul("Sahilde aksam")) and bool(bul("Işıklar Sönünce")))
    dokun("DÜZENLE", True, 2); dokun("Favorilerden çıkar", True, 3); resim("15-internetsiz-cikar"); bekle("henüz gitmedi", len(favlar(DU)), 4)
    ag(True); bekle("bağlanınca kendiliğinden gider", olana(lambda: len(favlar(DU)) == 3, 40)); yaz(favlar(DU)); cokme("profil")

    yaz("== şarkı menüsü"); git_("friends"); dokun("Kütüphane", True, 2); resim("16-kutuphane"); dokun("Beğenilenler", bekle=2); q = bul("Portakal Bahçesi", True)
    if q: sh(f"input swipe {q[0]} {q[1]} {q[0]} {q[1]} 900"); time.sleep(2); kaydir_bul("Profilime ekle"); resim("17-menu"); dokun("Profilime ekle", True, 2); resim("18-eklendi"); bekle("menüden eklenir", olana(lambda: "Portakal Bahçesi" in favlar(DU, T)))
    git_("friends"); git_("profile"); (kaydir_bul("Hesap", 7), dokun("Hesap", True, 3)); resim("19-hesap"); dokun("Şimdi eşitle", True, 4); cokme("hesap")

    yaz("== Ada'nın telefonu"); kaydir_bul("ÇIKIŞ YAP"); dokun("ÇIKIŞ YAP", True, 2); dokun("ÇIKIŞ YAP", True, 6, son=True); resim("20-cikis"); git_("profile"); resim("21-misafir-profil")
    bekle("çıkınca kart görünmez", bul("Sahilde aksam") is None)
    dokun("GİRİŞ YAP", True, 2); gir("ada@ornek.test"); time.sleep(3); git_("profile"); resim("22-ada-profil"); bekle("Ada kendi boş profilini görür", bool(bul("@ada.k", True)) and bul("Sahilde aksam") is None)
    git_("friends"); resim("23-ada-arkadaslar"); git_(f"friend:{DU}", 5); resim("24-ada-deniz"); bekle("Deniz'in sözü görünür", bool(bul("Sahilde aksam"))); kaydir_bul("Favori şarkıları"); resim("25-ada-favoriler")
    f = favlar(DU); yaz("Deniz'in favorileri", f); dokun("ÇAL", True, 4); resim("26-ada-caliyor"); yaz("çalma", calma(), (re.search(r"description=([^\n]*)", sh("dumpsys media_session")) or [0, "?"])[1][:80]); cokme("Ada")

    yaz("== hesap silme"); git_("profile"); (kaydir_bul("Hesap", 7), dokun("Hesap", True, 3)); kaydir_bul("ÇIKIŞ YAP"); dokun("ÇIKIŞ YAP", True, 2); dokun("ÇIKIŞ YAP", True, 6, son=True)
    git_("profile"); dokun("GİRİŞ YAP", True, 2); gir("deniz@ornek.test"); time.sleep(3); git_("profile"); resim("27-deniz-yine"); bekle("yeniden girişte kart geri gelir", bool(bul("Sahilde aksam")))
    (kaydir_bul("Hesap", 7), dokun("Hesap", True, 3)); kaydir_bul("HESABI SİL"); dokun("HESABI SİL", True, 2); dokun("DEVAM ET", True, 2); resim("28-sil"); yaz_kutu("Şifre", "sifre123"); kapat_klavye(); dokun("KALICI OLARAK SİL", True, 10); resim("29-silindi")
    for yol in (f"profiles/{DU}", f"profiles/{DU}/songs/_kart", f"users/{DU}/data/profile", f"users/{DU}/data/library", C): bekle("silindi " + yol.replace(DU, "deniz").replace(AU, "ada"), oku(yol)[0], 404)
    cokme("silme")
except Exception: yaz("BETİK HATASI", traceback.format_exc()); hata += 1
yaz("SONUÇ", "TEMİZ" if not hata else f"{hata} HATA")
subprocess.run("tail -30 /tmp/fb.log > " + CIKTI + "/fb.log; cp " + FB + "/firestore-debug.log " + CIKTI + "/ 2>/dev/null", shell=True)
rapor.close()
subprocess.run('pkill -f "[e]mulators:start"; pkill -f "[c]loud-firestore"; true', shell=True)
