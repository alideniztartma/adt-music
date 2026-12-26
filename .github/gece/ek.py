# Soğuk açılışta zaman nereye gidiyor: örnekleme izi
import glob as _g
sh(f"am force-stop {PKG}"); time.sleep(2)
sh("rm -f /data/local/tmp/t.trace"); sh(f"am start -W -S --sampling 500 --start-profiler /data/local/tmp/t.trace -n {PKG}/.MainActivity"); time.sleep(4)
sh(f"am profile stop {PKG}"); time.sleep(4)
adb("pull", "/data/local/tmp/t.trace", "/tmp/t.trace")
_d = (_g.glob("/usr/local/lib/android/sdk/platform-tools/dmtracedump") + _g.glob("/usr/local/lib/android/sdk/*/dmtracedump") + ["dmtracedump"])[0]
try:
    _r = subprocess.run([_d, "-o", "/tmp/t.trace"], capture_output=True, timeout=60)
    yaz("iz", _d, len(_r.stdout), _r.stderr[:200])
    import collections as _c
    _s = open("/tmp/t.trace", "rb").read(); yaz("iz boyu", len(_s))
    open(f"{CIKTI}/iz.txt", "wb").write(_r.stdout[:3_000_000])
except Exception as e: yaz("iz okunamadı", e)
import shutil as _sh
_sh.copy("/tmp/t.trace", f"{CIKTI}/t.trace") if os.path.getsize("/tmp/t.trace") < 20_000_000 else None
