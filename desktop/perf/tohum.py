"""Ölçüm için örnek kütüphane: 300 şarkı, 4000 dinleme, 60 şarkılık yarım kalmış sıra."""
import json, random, sqlite3, sys, time
db, settings = sys.argv[1], sys.argv[2]
random.seed(7)
now = int(time.time() * 1000)
con = sqlite3.connect(db)
songs = [("perf%07d" % i, "Örnek Şarkı %d" % i, "Sanatçı %d" % (i % 40), "file:///tmp/kapak.png", 180 + i % 90, None,
          now - i * 1000 if i % 4 == 0 else None, i % 30, now - i * 60000, 3_000_000, now) for i in range(300)]
con.executemany("INSERT OR REPLACE INTO songs(id,title,artist,thumbnail,duration,artistUrl,likedAt,playCount,lastPlayedAt,totalPlayMs,addedAt) VALUES(?,?,?,?,?,?,?,?,?,?,?)", songs)
con.executemany("INSERT INTO history(songId,playedAt,listenedMs) VALUES(?,?,?)",
                [(random.choice(songs)[0], now - random.randrange(200 * 86400_000), 150_000) for _ in range(4000)])
con.commit(); con.close()
q = json.dumps([{"id": s[0], "t": s[1], "a": s[2], "th": s[3], "d": s[4], "au": ""} for s in songs[:60]])
esc = "".join(c if 32 <= ord(c) < 127 else "\\u%04x" % ord(c) for c in q).replace('\\"', '\\\\"').replace(":", "\\:")
old = [l for l in open(settings, encoding="latin-1").read().splitlines() if not l.startswith("last_")] if len(sys.argv) > 3 else []
open(settings, "w", encoding="latin-1").write("\n".join(old + ["last_queue=" + esc, "last_index=3", "last_position=42000"]) + "\n")
