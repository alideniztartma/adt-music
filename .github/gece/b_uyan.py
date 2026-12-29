import json
def alarmlar(): return [l.strip()[:150] for l in sh("dumpsys alarm").splitlines() if "WAKE_" in l and "adtmusic" in l][:6]
def bekleyen():
    # Yalnız gerçekten kurulu olanlar: AlarmManager'ın "sonraki alarm saati" ve kayıtlı an
    s = sh(f"cat {DATA}/shared_prefs/adt_settings.xml"); m = re.search(r'snooze_at" value="(\d+)"', s)
    return (sh("settings get system next_alarm_formatted").strip(), time.strftime("%H:%M:%S", time.gmtime(int(m[1]) / 1000)) if m and m[1] != "0" else "erteleme yok")
def servis(): return "WakeService" in sh(f"dumpsys activity services {PKG}")
def ses(): return [l.strip()[60:190] for l in sh("dumpsys audio").splitlines() if "USAGE_ALARM" in l and "AudioPlaybackConfiguration" in l][:3]
def tarih(iso): sh(f"date {iso}"); time.sleep(.5)
def bild(): return [l.strip()[:140] for l in sh("dumpsys notification --noredact").splitlines() if "yine çalacak" in l or "Alarm ertelendi" in l][:2]
def saat(): return sh("date +%H:%M:%S").strip()
sh("settings put global auto_time 0; settings put system screen_off_timeout 600000; locksettings set-disabled false")
p = json.dumps({"on": True, "h": 7, "m": 0, "days": [], "id": "sample00000", "title": "Gece Vapuru", "artist": "Lale Sokağı", "cover": "", "sec": 150, "gentle": False}, ensure_ascii=False).replace('"', "&quot;")
def kur(gun):
    sh(f"am force-stop {PKG}"); tarih(f"01{gun}06302027.00"); ayar_koy("adt_settings", [a for a in ayarlar("off")] + [f'<string name="wake_alarm">{p}</string>'])
    sh("input keyevent 224; wm dismiss-keyguard"); ac(); time.sleep(4); sh("input keyevent 3; input keyevent 223"); tarih(f"01{gun}06592027.55"); time.sleep(12); yaz(saat(), "çaldı:", servis(), ses())
# 1) ertele, süreç ölsün, zamanı gelince gerçekten çalsın
kur("02"); dokun("10 dk ertele", bekle=3); yaz("ertelendi:", servis(), bekleyen(), bild()); resim("e-1-ertelendi")
sh("input keyevent 3"); sh(f"am kill {PKG}"); sh("input keyevent 223"); tarih("010207092027.50"); time.sleep(5); yaz(saat(), "daha erken, çalmamalı:", servis()); tarih("010207112027.00"); time.sleep(12)
yaz(saat(), "ERTELENEN ÇALDI:", servis(), ses(), "bildirim kalktı:", bild(), bekleyen()); resim("e-2-caldi"); dokun("Kapat", True, bekle=3); yaz("kapandı:", not servis(), bekleyen()); cokme("ertelenen")
# 2) ertele, bildirimden vazgeç, zamanı geçince çalmasın
kur("03"); dokun("10 dk ertele", bekle=3); yaz("ertelendi:", bekleyen(), bild()); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(1); sh("input keyevent 3; cmd statusbar expand-notifications"); time.sleep(2); resim("e-3-bildirim")
dokun("Vazgeç", bekle=2); yaz("VAZGEÇ:", bekleyen(), bild()); sh("cmd statusbar collapse; input keyevent 223"); tarih("010307122027.00"); time.sleep(12); yaz(saat(), "ÇALMAMALI:", servis(), ses()); cokme("vazgeç")
# 3) ertele, panelden kapat
kur("04"); dokun("10 dk ertele", bekle=3); sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(1); sh(f"am start -n {PKG}/.MainActivity --es shortcut wake"); time.sleep(4); resim("e-4-panel"); sh("input swipe 540 1700 540 900 200"); time.sleep(1)
dokun("ALARMI KAPAT", True, bekle=2); yaz("PANELDEN KAPAT:", bekleyen(), bild()); tarih("010407122027.00"); time.sleep(12); yaz(saat(), "ÇALMAMALI:", servis(), ses()); cokme("panel")
# 4) telefon açılışı: erteleme geri kurulur, zamanı gelince çalar
kur("05"); dokun("10 dk ertele", bekle=3); sh(f"am force-stop {PKG}"); time.sleep(1); sh(f"am broadcast -a android.intent.action.BOOT_COMPLETED -f 0x20 -n {PKG}/.data.cloud.BootReceiver"); time.sleep(4); yaz("AÇILIŞTAN SONRA:", bekleyen(), bild())
sh("input keyevent 223"); tarih("010507112027.00"); time.sleep(12); yaz(saat(), "AÇILIŞTAN SONRA ÇALDI:", servis(), ses()); dokun("Kapat", True, bekle=2); cokme("açılış")
sh("settings put global auto_time 1")
