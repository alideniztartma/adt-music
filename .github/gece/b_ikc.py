# Klibi izle, söz çevirisi, şarkı kartı, ana sayfa
def ekran(): return [n.get("text") or n.get("content-desc") for n in agac().iter("node") if n.get("text") or n.get("content-desc")]
def ust(): return (re.search(r"topResumedActivity[^\n]*", sh("dumpsys activity activities")) or ["yok"])[0][-90:]
def menude(metin, bekle=2.5):
    if not dokun("Seçenekler", bekle=2, son=True): return False
    if bul(metin) is None: resim("m-menu"); sh("input swipe 540 1900 540 1000 250"); time.sleep(1.2)
    return dokun(metin, bekle=bekle)
oynat("Gece Vapuru", ayarlar("off"))
def boyut(): return re.findall(r"mCurrentRotation=\w+|mRotation=\w+", sh("dumpsys window displays"))[:2]
if menude("Klibi izle", 7):
    sh("input tap 540 1100"); time.sleep(.5); sh("input tap 540 1100"); time.sleep(.6); resim("y-00"); sh("input tap 969 2254"); time.sleep(4); resim("y-01-yan"); yaz("yan:", boyut(), ust())
    sh("input tap 1200 400"); time.sleep(.7); resim("y-02-yan-dugme"); sh("input keyevent 4"); time.sleep(4); resim("y-03-geri"); yaz("geri:", boyut(), ust(), calma())
cokme("yan çevirme")
