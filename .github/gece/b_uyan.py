import json
# Şarkıyla uyan: kur, telefonu kapat, saati ileri al, çalsın; ertele, kapat, internetsiz yedek, yeniden kurma
def alarmlar(): return [l.strip()[:150] for l in sh("dumpsys alarm").splitlines() if "WAKE_" in l and "adtmusic" in l][:4]
def servis(): return "WakeService" in sh(f"dumpsys activity services {PKG}")
def ses(): return [l.strip()[:170] for l in sh("dumpsys audio").splitlines() if "USAGE_ALARM" in l and "AudioPlaybackConfiguration" in l][:3]
def tarih(iso): sh(f"date {iso}"); time.sleep(.5)
def ust(): return (re.search(r"topResumedActivity[^\n]*", sh("dumpsys activity activities")) or ["yok"])[0][-90:]
def kayit(): return (re.search(r'wake_alarm">([^<]*)', sh(f"cat {DATA}/shared_prefs/adt_settings.xml")) or ["", "yok"])[1].replace("&quot;", '"')[:260]
sh("settings put global auto_time 0; settings put system screen_off_timeout 600000; locksettings set-disabled false")
tarih("122821302026.00")
oynat("Gece Vapuru", ayarlar("off")); sh("input keyevent 127"); time.sleep(1)
sh(f"am start -n {PKG}/.MainActivity --es shortcut wake"); time.sleep(4); resim("u-01-panel")
yaz("alarm sesi açık mı:", sh("dumpsys audio | grep -A3 'STREAM_ALARM' | head -4"))
dokun("ALARMI KUR", True, bekle=2); resim("u-03-kuruldu"); yaz("KURULDU:", alarmlar(), kayit()); cokme("alarm kurma")
yaz("sonraki alarm:", sh("settings get system next_alarm_formatted").strip(), [l.strip()[:120] for l in sh("dumpsys alarm").splitlines() if "Next alarm clock" in l or "triggerTime" in l][:3])
# Uygulama kapalı, ekran kapalı ve kilitli
sh("input keyevent 3"); time.sleep(1); sh(f"am kill {PKG}"); sh("input keyevent 223"); time.sleep(2); yaz("süreç:", pid(), "ekran:", re.findall(r"mWakefulness=\w+", sh("dumpsys power"))[:1])
tarih("122906592026.52"); time.sleep(14)
yaz("SAAT 07:00:", sh("date").strip(), "servis", servis(), "üstte", ust(), "ses", ses(), "ekran:", re.findall(r"mWakefulness=\w+", sh("dumpsys power"))[:1]); resim("u-04-caliyor"); time.sleep(8); resim("u-05-caliyor-2")
yaz("alarm bir kez miydi:", kayit(), alarmlar()); cokme("alarm çalma")
dokun("10 dk ertele", bekle=3); yaz("ERTELE:", "servis", servis(), alarmlar(), ust()); resim("u-06-ertelendi")
sh("input keyevent 223"); tarih("122907102026.05"); time.sleep(12); yaz("ERTELENEN ÇALDI:", servis(), ust()); resim("u-07-ertelenen")
dokun("Kapat", True, bekle=3); yaz("KAPAT:", "servis", servis(), alarmlar(), "ses", ses()); cokme("ertele ve kapat")
# Telefon kullanılırken: bildirim olarak gelir
sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(1); ac(); time.sleep(3); sh(f"am start -n {PKG}/.MainActivity --es shortcut wake"); time.sleep(3)
for g in ("Pzt", "Sal", "Çar", "Per", "Cum"): dokun(g, True, .4)
resim("u-08-gunler"); dokun("ALARMI KUR", True, bekle=2); yaz("GÜNLÜ:", kayit(), alarmlar())
sh("input keyevent 3"); tarih("123006592026.54"); time.sleep(12); resim("u-09-bildirim"); yaz("KULLANIRKEN:", servis(), ust(), kayit()); sh("cmd statusbar expand-notifications"); time.sleep(2); resim("u-10-bildirim-acik")
dokun("Kapat", bekle=3); yaz("bildirimden kapat:", servis(), "yarına kuruldu mu:", alarmlar()); sh("cmd statusbar collapse"); cokme("bildirimli alarm")
# Dinlemeye devam et
sh("input keyevent 223"); tarih("123106592026.54"); time.sleep(14); dokun("Dinlemeye devam et", bekle=6); resim("u-11-devam"); yaz("DEVAM:", "servis", servis(), "çalma", calma(), ust()); cokme("devam et")
sh("input keyevent 127; input keyevent 3"); time.sleep(1)
# Telefon açılışı: alarmlar silinmişken geri kurulsun
sh(f"am force-stop {PKG}"); time.sleep(1); yaz("durdurunca:", alarmlar()); sh(f"am broadcast -a android.intent.action.BOOT_COMPLETED -f 0x20 -n {PKG}/.data.cloud.BootReceiver"); time.sleep(4); yaz("AÇILIŞTAN SONRA:", alarmlar()); cokme("açılış")
# İnternetsiz ve indirilmemiş şarkı: telefonun alarm sesi
sh(f"am force-stop {PKG}"); p = json.dumps({"on": True, "h": 7, "m": 0, "days": [], "id": "yok00000001", "title": "İnmemiş Şarkı", "artist": "Kimse", "cover": "", "sec": 100, "gentle": True}, ensure_ascii=False).replace('"', "&quot;")
ayar_koy("adt_settings", [a for a in ayarlar("off")] + [f'<string name="wake_alarm">{p}</string>'])
tarih("010106302027.00"); ag(False); ac(); time.sleep(4); yaz("yedek kuruldu:", alarmlar()); sh("input keyevent 3"); sh("input keyevent 223"); tarih("010106592027.54"); time.sleep(24)
resim("u-12-yedek"); yaz("YEDEK SES:", servis(), ses(), ust()); dokun("Kapat", True, bekle=2); yaz("kapandı:", not servis()); ag(True); cokme("yedek ses")
sh("settings put global auto_time 1")
# 2.8.1: ertelemeden vazgeçme, erteliyken uygulama durdurulursa geri kurma, okunamayan alarm sesi
def bild(): return [l.strip()[:140] for l in sh("dumpsys notification --noredact").splitlines() if "yine çalacak" in l or "Alarm ertelendi" in l][:2]
sh("settings put global auto_time 0"); sh(f"am force-stop {PKG}"); sh("input keyevent 224; wm dismiss-keyguard")
tarih("010206302027.00"); ayar_koy("adt_settings", [a for a in ayarlar("off")] + [f'<string name="wake_alarm">{p}</string>'])
yaz("alarm sesi önce:", sh("settings get system alarm_alert").strip()); sh("settings put system alarm_alert content://media/external/audio/media/999999"); ag(False); ac(); time.sleep(4)
sh("input keyevent 3"); sh("input keyevent 223"); tarih("010206592027.54"); time.sleep(26); yaz("OKUNAMAYAN SES, yine çalıyor mu:", servis(), ses()); resim("u-13-okunamayan")
dokun("10 dk ertele", bekle=3); yaz("ERTELENDİ:", servis(), alarmlar(), bild()); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(1); sh("cmd statusbar expand-notifications"); time.sleep(2); resim("u-14-ertelendi-bildirim")
sh("cmd statusbar collapse"); sh(f"am force-stop {PKG}"); time.sleep(1); yaz("durdurunca:", alarmlar()); ac(); time.sleep(4); yaz("AÇINCA GERİ KURULDU:", alarmlar(), bild())
sh("input keyevent 3"); sh("cmd statusbar expand-notifications"); time.sleep(2); dokun("Vazgeç", bekle=2); yaz("VAZGEÇ:", alarmlar(), bild()); sh("cmd statusbar collapse")
sh("input keyevent 223"); tarih("010207102027.10"); time.sleep(10); yaz("ÇALMAMALI:", servis(), ses()); cokme("erteleme")
ag(True); sh("settings put global auto_time 1")
