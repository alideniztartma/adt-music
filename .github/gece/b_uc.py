# Rastgele dokunma: farklı oynatıcı, tema ve ayarlarla çökme ya da donma arar
def _pss(): m = re.search(r"TOTAL(?: PSS)?:?\s+(\d+)", sh(f"dumpsys meminfo {PKG}")); return int(m.group(1)) // 1024 if m else 0
_top = 0
for tur, (stil, mod, tema, hiz) in enumerate([("minimal", "back", "light", 90), ("apple", "cover", "dark", 60), ("vinyl", "off", "light", 90), ("glass", "cover", "love", 60), ("neon", "cover", "dark", 90), ("ipod", "off", "light", 60), ("brutal", "cover", "light", 90), ("cassette", "off", "dark", 60)]):
    ag(tur % 3 != 2)
    ayar_koy("adt_settings", [a.replace(">light<", f">{tema}<") for a in AYAR if "player_style" not in a] + ayarlar(mod, stil) + ['<boolean name="lyrics_translate" value="true" />', '<string name="visualizer_style">off</string>'])
    ac(); time.sleep(4); dokun("Kütüphane", True, 1.5); dokun("İndirilenler", bekle=2); dokun("Gece Vapuru", bekle=2)
    if tur % 2 == 0: sh("input tap 400 2010"); time.sleep(1)
    adb("logcat", "-c")
    # Sistem tuşları ve ses kapalı: yalnız uygulamanın içi
    o = sh(f"monkey -p {PKG} --throttle {hiz} -s {100 + tur} --pct-syskeys 0 --pct-appswitch 3 --pct-anyevent 0 --pct-majornav 3 --pct-nav 0 --pct-trackball 0 --pct-flip 0 --pct-motion 25 --pct-touch 69 --ignore-crashes --ignore-timeouts --ignore-security-exceptions -v 1500 2>&1 | grep -E 'CRASH|NOT RESPONDING|Events injected|Long Msg' | head -8", timeout=330)
    yaz(f"[{stil}/{mod}/{tema}]", o.strip().replace("\n", " | "), "bellek MB", _pss()); cokme(f"rastgele {stil}"); resim(f"r-{tur}-{stil}")
    sh("cmd statusbar collapse; input keyevent 4")
ag(True)
