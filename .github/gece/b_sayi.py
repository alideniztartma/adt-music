# Kullanım sayıları: kart, sayma, kapatma, internetsiz, gün değişimi, çökme, okuma izni. Sunucu: gerçek kural motorlu öykünücü.
import json, base64, urllib.request, urllib.error
KOK = "http://127.0.0.1:8080/v1/projects/demo-adt/databases/(default)/documents"
hatalar = []
def istek(yol, yontem="GET", govde=None, jeton="owner"):
    r = urllib.request.Request(f"{KOK}/{yol}", method=yontem, data=json.dumps(govde).encode() if govde is not None else None, headers={"Authorization": f"Bearer {jeton}"} if jeton else {})
    try: return 200, json.loads(urllib.request.urlopen(r, timeout=10).read() or b"{}")
    except urllib.error.HTTPError as e: return e.code, {}
def duz(f): return {k: (int(v["integerValue"]) if "integerValue" in v else v.get("stringValue") if "stringValue" in v else duz(v.get("mapValue", {}).get("fields", {}))) for k, v in f.items()}
def sunucu(): return {d["name"].split("/")[-1]: duz(d["fields"]) for d in istek("stats")[1].get("documents", [])}
def bak(ad, tamam, *ek):
    yaz("  TAMAM" if tamam else "!!! HATA", ad, *ek)
    if not tamam: hatalar.append(ad)
def tercih(): return sh(f"cat {DATA}/shared_prefs/adt_usage.xml")
def ayar(): return sh(f"cat {DATA}/shared_prefs/adt_settings.xml")
def dur(): sh("input keyevent 3"); time.sleep(3)
def oldur(): sh(f"am force-stop {PKG}"); time.sleep(1)
def bekletme():
    """İki saatlik aralığı beklememek için son gönderim zamanını siler (uygulama kapalıyken)."""
    oldur(); sh(f"sed -i '/last_sent/d;/next_try/d' {DATA}/shared_prefs/adt_usage.xml")
def gonder(): bekletme(); ac(); time.sleep(8); dur()
def cal(sn):
    dokun("Kütüphane", True, 1.5); dokun("İndirilenler", bekle=2); dokun("Gece Vapuru", bekle=sn)
def bugun(): return sh("date +%Y-%m-%d").strip()
kart = lambda: bul("Kullanım isimsiz sayılıyor") is not None

istek("", "DELETE") if False else None
urllib.request.urlopen(urllib.request.Request("http://127.0.0.1:8080/emulator/v1/projects/demo-adt/databases/(default)/documents", method="DELETE"))
oldur(); sh(f"rm -f {DATA}/shared_prefs/adt_usage.xml"); G = bugun(); yaz("gün", G)

# 1) ilk açılış: kart çıkar, kart görünmeden sunucuya bir şey gitmez
ac(); time.sleep(2); bak("kart görünmeden veri yok", sunucu() == {}, sunucu()); time.sleep(6)
bak("kart ilk açılışta çıktı", kart()); resim("s-01-kart"); bak("uygulamayı engellemiyor", dokun("Ara", True, 2)); geri_klavye(); bak("kart sekme değişince de duruyor", kart()); resim("s-02-kart-ara")
dokun("Ana sayfa", True, 1.5); dur(); s = sunucu(); d = s.get(G, {})
bak("kart görününce 1 kişi yazıldı", d.get("people") == 1 and d.get("gap") == {"g31": 1} and d.get("opens", 0) >= 1, d)
bak("kimlik alanı yok", set(d) <= {"people", "fresh", "opens", "plays", "min", "crash", "err", "limit", "gap", "app", "os", "feat", "gapKey", "appKey", "osKey"}, sorted(d)); bak("başka belge yok", set(s) == {G})
ac(); time.sleep(4); dokun("TAMAM", True, 1.5); bak("Tamam kartı kapattı", not kart()); oldur(); ac(); time.sleep(7); bak("kart bir daha çıkmadı", not kart()); bak("ayar açık", 'usage_stats" value="false"' not in ayar())

# 2) dinleme ve özellikler
cal(66); sh("input tap 400 2010"); time.sleep(2); dokun("Sözler", True, 3); resim("s-03-sozler"); sh("input keyevent 127"); time.sleep(2)
for k in ("guess", "weekly", "friends", "desk"): sh(f"am force-stop {PKG}") if k == "guess" else None; ac(f"--es shortcut {k}"); time.sleep(4); sh("input keyevent 4"); time.sleep(1)
gonder(); d = sunucu().get(G, {})
bak("dinleme yazıldı", d.get("plays", 0) >= 1 and d.get("min", 0) >= 1, {k: d.get(k) for k in ("plays", "min", "opens")})
bak("özellikler yazıldı", all(d.get("feat", {}).get(k) == 1 for k in ("lyrics", "game", "stats", "friends", "desk", "search")), d.get("feat")); bak("hâlâ 1 kişi", d.get("people") == 1); cokme("sayma")

# 3) çökme sayılır, uygulama yeniden açılır
adb("logcat", "-c"); ac("--es shortcut cok"); time.sleep(4); yaz("çökme oldu:", "deneme çökmesi" in adb("logcat", "-d", "*:E")); adb("logcat", "-c"); gonder(); d = sunucu().get(G, {}); bak("çökme sayıldı", d.get("crash") == 1, d.get("crash"))

# 4) internetsiz: beklet, sonra gönder
once = sunucu(); bekletme(); ag(False); ac(); time.sleep(4); cal(64); sh("input keyevent 127"); time.sleep(1); dur(); bak("internetsizken sunucu değişmedi", sunucu() == once); bak("telefonda bekliyor", "&quot;plays&quot;:" in tercih() or '"plays":' in tercih()); oldur(); ag(True); time.sleep(4); gonder(); d = sunucu().get(G, {})
bak("internet gelince eklendi", d.get("plays", 0) > once[G].get("plays", 0) and d.get("min", 0) > once[G].get("min", 0), once[G].get("plays"), "->", d.get("plays"), once[G].get("min"), "->", d.get("min")); bak("hâlâ 1 kişi", d.get("people") == 1)

# 5) ertesi gün: yeni belge, ara 1 gün
sh("settings put global auto_time 0"); oldur(); sh(f"date $(date -d @$(($(date +%s)+86400)) +%m%d%H%M%Y.%S)"); Y = bugun(); ac(); time.sleep(8); dur(); d = sunucu().get(Y, {}); bak("ertesi gün ayrı belge, 1 gün ara", d.get("people") == 1 and d.get("gap") == {"g1": 1}, Y, d)
oldur(); sh(f"date $(date -d @$(($(date +%s)-86400)) +%m%d%H%M%Y.%S)"); sh("settings put global auto_time 1"); time.sleep(3)

# 6) ayardan kapatma: durur, bekleyen silinir, açılınca da kapalı
ac(); time.sleep(3); cal(8); dur(); once = sunucu(); oldur(); ac("--es shortcut settings:gizlilik"); time.sleep(5); resim("s-04-ayar-acik"); dokun("Kullanım sayılarını gönder", True, 2); resim("s-05-ayar-kapali")
p = tercih(); bak("ayar kapalı", 'usage_stats" value="false"' in ayar()); bak("bekleyen silindi", 'name="days"' not in p and 'name="last_day"' not in p, p[-400:])
cal(10); dur(); oldur(); ac(); time.sleep(8); cal(6); dur(); ac("--es shortcut cok"); time.sleep(3); oldur(); ac(); time.sleep(8); dur(); adb("logcat", "-c")
bak("kapalıyken hiçbir şey gitmedi", sunucu() == once); bak("kapalıyken telefonda da birikmedi", 'name="days"' not in tercih()); bak("kapalıyken kart yok", not kart())

# 7) karttan ayara gidip hemen kapatma: hiç veri gitmez
oldur(); sh(f"rm -f {DATA}/shared_prefs/adt_usage.xml"); ayar_koy("adt_settings", AYAR); once = sunucu(); ac(); time.sleep(7); dokun("AYARI AÇ", True, bekle=3); resim("s-06-karttan-ayara"); dokun("Kullanım sayılarını gönder", True, 1.5); dur(); oldur(); ac(); time.sleep(8); dur()
bak("karttan kapatan hiç sayılmadı", sunucu() == once and 'usage_stats" value="false"' in ayar()); bak("kapatınca kart da gitti", not kart())

# 8) toplamlar sayfası: sıradan hesap göremez, tanımlı hesap görür
b64 = lambda o: base64.urlsafe_b64encode(json.dumps(o).encode()).decode().rstrip("=")
JETON = b64({"alg": "none", "typ": "JWT"}) + "." + b64({"sub": "deneme-uid", "user_id": "deneme-uid", "iss": "https://securetoken.google.com/demo-adt", "aud": "demo-adt", "iat": 1, "exp": 4102444800, "auth_time": 1, "firebase": {"sign_in_provider": "password", "identities": {}}}) + "."
bak("sıradan hesap sunucudan okuyamıyor", istek("stats/" + G, jeton=JETON)[0] == 403 and istek("stats/" + G, jeton=None)[0] == 403)
ayar_koy("adt_account", [h.replace(">x<", f">{JETON}<") for h in HESAP]); ac("--es shortcut settings:hakkinda"); time.sleep(5)
for _ in range(5): dokun("Sürüm", True, .3)
sh("input swipe 540 1700 540 1100 300"); time.sleep(1); dokun("Uygulamanın kullanımı", bekle=5); resim("s-07-izin-yok"); bak("sıradan hesaba sayfa kapalı", bul("Bu sayfa geliştiriciye özel") is not None and bul("ayrı kişi") is None)
istek("admins/deneme-uid", "PATCH", {"fields": {}}); dokun("YENİDEN DENE", True, bekle=5); resim("s-08-rapor"); bak("tanımlı hesap görüyor", bul("ayrı kişi") is not None)
sh("input swipe 540 1700 540 500 300"); time.sleep(2); resim("s-09-rapor-alt"); sh("input swipe 540 1700 540 300 300"); time.sleep(2); resim("s-10-rapor-son"); cokme("sayfa")
yaz("SON SUNUCU", json.dumps(sunucu(), ensure_ascii=False)); yaz("SONUÇ:", "HEPSİ TAMAM" if not hatalar else f"{len(hatalar)} HATA: {hatalar}")
