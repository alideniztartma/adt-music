import glob, os, re, statistics as st, sys
for f in sorted(glob.glob(sys.argv[1] + "/*.log")):
    t = open(f, errors="replace").read()
    w = re.search(r"PERF +(\d+) PENCERE", t)
    d = [int(x) for x in re.findall(r"DONMA (\d+) ms", t)]
    aft = t.split("OLCUM BASLADI")[-1] if "OLCUM BASLADI" in t else ""
    fps = [int(x) for x in re.findall(r"FPS (\d+) \(", aft)]
    cpu = re.search(r"CPU \S+ ([\d.]+)%", t)
    print("OZET %-22s pencere=%5s ms  donma: en uzun=%4d toplam=%4d adet=%d  %s %s" % (os.path.basename(f)[:-4], w and w.group(1), max(d, default=0), sum(d), len(d),
          "cpu=%s%%" % cpu.group(1) if cpu else "", "fps=%d (%d sn)" % (st.mean(fps), len(fps)) if fps else ("fps=0" if cpu else "")))
