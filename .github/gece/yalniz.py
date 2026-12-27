# Pil: hiçbir şeye dokunulmazken kaç kare çiziliyor, işlemci ne kadar çalışıyor
def _cpu():
    p = sh(f"pidof {PKG}").strip().split()
    if not p: return 0
    a = sh(f"cat /proc/{p[0]}/stat").rsplit(")", 1)[-1].split(); return int(a[11]) + int(a[12])
def _bosta(ad, sn=10):
    time.sleep(3); sh(f"dumpsys gfxinfo {PKG} reset"); c0 = _cpu(); t0 = time.time(); time.sleep(sn); c1 = _cpu(); t = time.time() - t0
    o = sh(f"dumpsys gfxinfo {PKG}"); k = (re.search(r"Total frames rendered: (\d+)", o) or [0, "0"])[1]
    yaz(f"PİL {ad}: saniyede {int(k) / t:.1f} kare, işlemci %{(c1 - c0) / t:.1f}"); resim("pil-" + re.sub(r"[^a-z]+", "-", ad.lower()))
ag(False); sh(f"am force-stop {PKG}"); ac(); time.sleep(5); _bosta("ana sayfa, durgun")
dokun("Kütüphane", True, 2); _bosta("kütüphane, durgun")
dokun("İndirilenler", bekle=2.5); dokun("Gece Vapuru", bekle=4); _bosta("liste, çalarken"); yaz(calma())
# Örnek şarkı 40 saniye: ölçüm bölünmesin diye tek şarkı yinelensin
sh("input tap 400 2010"); time.sleep(2.5); dokun("Yinele", bekle=.8) or dokun("Tekrar", bekle=.8)
_bosta("oynatici, çalarken"); yaz(calma()); resim("pil-oynatici")
dokun("Sözler", True, 2.5); _bosta("sözler, çalarken"); yaz(calma()); dokun("Sözler", True, 2)
sh("input keyevent 127"); _bosta("oynatici, duraklatılmış"); yaz(calma())
geri(); sh("input keyevent 126"); time.sleep(1); sh("input keyevent 3"); _bosta("arka plan, çalarken"); yaz(calma())
sh("input keyevent 223"); _bosta("ekran kapalı, çalarken"); sh("input keyevent 224"); sh("wm dismiss-keyguard")
ag(True); cokme("pil")
exec(open(os.path.join(os.path.dirname(__file__), "yedek.py")).read())
