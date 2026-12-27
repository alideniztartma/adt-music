# Açılış: derleme kipine göre soğuk açılış (telefon, uygulamayı boştayken profile göre derler)
ag(False); sh(f"am force-stop {PKG}"); ac(); time.sleep(8); soguk("kurulur kurulmaz", 8)
yaz(sh(f"am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE {PKG}/androidx.profileinstaller.ProfileInstallReceiver").strip()[-80:])
for _k in ("speed-profile", "speed", "verify"):
    yaz(_k, sh(f"cmd package compile -f -m {_k} {PKG}", timeout=240).strip()); soguk(_k, 10)
yaz(sh(f"dumpsys package dexopt | grep -A6 {PKG}").strip()[:600]); cokme("derleme")
