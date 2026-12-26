import glob, os, re, statistics as st, sys
sat = []
for f in sorted(glob.glob(sys.argv[1] + "/*.log")):
    t = open(f, errors="replace").read()
    n = re.search(r"PERF +(\d+) PENCERE NESNESI", t); h = re.search(r"PERF +(\d+) HAZIR", t)
    d = [int(x) for x in re.findall(r"DONMA (\d+) ms", t)]
    aft = t.split("OLCUM BASLADI")[-1] if "OLCUM BASLADI" in t else ""
    fps = [int(x) for x in re.findall(r"FPS (\d+) \(", aft)]
    cpu = re.search(r"CPU \S+ ([\d.]+)%", t)
    ad = os.path.basename(f)[:-4]
    n, h = int(n.group(1)) if n else -1, int(h.group(1)) if h else -1
    if "acilis" in ad: sat.append((h, max(d, default=0), sum(d)))
    print("OZET %-18s pencere=%5d hazir=%5d ms  donma: en uzun=%4d toplam=%4d adet=%d  %s %s" % (ad, n, h, max(d, default=0), sum(d), len(d),
          "cpu=%s%%" % cpu.group(1) if cpu else "", ("fps=%d" % st.mean(fps)) if fps else ("fps=0" if cpu else "")))
print("OZET ORTANCA hazir=%d en_uzun_donma=%d toplam_donma=%d" % tuple(st.median(x) for x in zip(*sat)))
