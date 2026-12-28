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
