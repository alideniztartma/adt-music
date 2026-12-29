# 2.9.0 -> yeni: kart kalkıyor, veri duruyor, kapatan kapalı kalıyor. 2.9.0 canlı sunucuya bağlı olduğundan hep internetsiz çalıştırılır.
_s = open(os.path.join(os.path.dirname(__file__), "b_sayi.py")).read(); exec(_s[:_s.index("# 1) ilk")])
def eski_kur():
    adb("uninstall", PKG); ag(False); yaz(adb("install", ESKI, timeout=240).strip()); sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    ac(); time.sleep(6); ayar_koy("adt_settings", AYAR); ayar_koy("adt_account", ['<boolean name="onboarded" value="true" />'])
def surum(): return re.search(r"versionName=(\S+)", sh(f"dumpsys package {PKG}")).group(1)
# A) kart ekranda dururken güncelle
eski_kur(); veri_koy(); indirme_koy(); ac(); time.sleep(8); yaz("sürüm", surum()); resim("k-01-eski"); bak("2.9.0'da kart vardı", bul("Kullanım isimsiz sayılıyor") is not None); cal(10); dur()
ac(); time.sleep(4); once = durum(); yaz("ÖNCE ", once); adb("logcat", "-c"); yaz(adb("install", "-r", YENI, timeout=240).strip()); yaz("sürüm", surum()); bekletme(); ag(True); ac(); time.sleep(9); resim("k-02-yeni"); bak("güncelleyince kart yok", bul("Kullanım isimsiz sayılıyor") is None and bul("TAMAM", True) is None)
son = durum(); yaz("SONRA", son); kayip = {k: (once[k], son[k]) for k in once if once[k] != son[k] and not (type(once[k]) is int and son[k] >= once[k])}; bak("veri korundu", not kayip, kayip); cokme("güncelleme")
dur(); bak("sayma sürüyor", sunucu().get(G, {}).get("people") == 1, sunucu())
# B) 2.9.0'da kapatan
eski_kur(); ac("--es shortcut settings:gizlilik"); time.sleep(5); dokun("Kullanım sayılarını gönder", True, 2); bak("eskide kapatıldı", 'usage_stats" value="false"' in ayar()); once = sunucu()
oldur(); yaz(adb("install", "-r", YENI, timeout=240).strip()); ag(True); ac(); time.sleep(9); dur(); oldur(); ac(); time.sleep(8); dur()
bak("kapatan kapalı kaldı", 'usage_stats" value="false"' in ayar()); bak("kapatandan hiçbir şey gitmedi", sunucu() == once and 'name="days"' not in tercih()); ac("--es shortcut settings:gizlilik"); time.sleep(5); resim("k-03-kapali"); cokme("kapalı güncelleme")
yaz("SONUÇ:", "HEPSİ TAMAM" if not hatalar else f"{len(hatalar)} HATA: {hatalar}")
