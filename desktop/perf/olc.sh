#!/usr/bin/env bash
# Kullanım: olc.sh <uygulama klasörü> <çıktı klasörü> <etiket>  (SENARYO=kapat: yalnız kapanış ve kaldığı yer)
set -u
APP="$1/bin/ADT Music"; OUT="$2"; TAG="$3"; HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
export XDG_DATA_HOME="$(mktemp -d)" XDG_CACHE_HOME="$(mktemp -d)"
DATA="$XDG_DATA_HOME/adt-music"
HZ=$(getconf CLK_TCK)
ticks() { awk '{print $14+$15}' "/proc/$1/stat"; }
run() { # ad izleme_ms cal(0/1) bekle_sn olc_sn
  local log="$OUT/$TAG-$1.log"
  export JAVA_TOOL_OPTIONS="-Dskiko.fps.enabled=true -Dskiko.fps.periodSeconds=1.0 -Dskiko.renderApi=${API:-SOFTWARE_FAST} -Dperf.watchMs=$2 -Dperf.play=$3 ${6:-}"
  : > "$log"; "$APP" >> "$log" 2>&1 & local p=$!
  for i in $(seq "$4"); do sleep 1; kill -0 $p 2>/dev/null || { echo "COKTU $TAG $1"; tail -40 "$log"; return 1; }; done
  if [ "$5" -gt 0 ]; then
    local a b; a=$(ticks $p); echo "OLCUM BASLADI" >> "$log"; sleep "$5"; b=$(ticks $p)
    echo "CPU $1 $(awk -v d=$((b-a)) -v hz=$HZ -v s=$5 'BEGIN{printf "%.1f", d/hz/s*100}')%" >> "$log"
    ffmpeg -loglevel error -y -f x11grab -video_size 1920x1200 -i "$DISPLAY" -frames:v 1 "$OUT/$TAG-$1.png" < /dev/null
  fi
  kill $p; for i in 1 2 3 4 5 6; do kill -0 $p 2>/dev/null || break; sleep 0.5; done; kill -9 $p 2>/dev/null; return 0
}
run ilk 6000 0 9 0
python3 "$HERE/tohum.py" "$DATA/adt_music.db" "$DATA/settings.properties" keep
mkdir -p "$DATA/downloads"; ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=330:duration=240" -b:a 96k /tmp/ton.mp3 < /dev/null
for i in $(seq 0 59); do ln -f /tmp/ton.mp3 "$DATA/downloads/perf$(printf %07d $i).mp3" 2>/dev/null || cp /tmp/ton.mp3 "$DATA/downloads/perf$(printf %07d $i).mp3"; done
ffmpeg -loglevel error -y -f lavfi -i "mandelbrot=size=600x600:rate=1" -frames:v 1 /tmp/kapak.png < /dev/null
kapat() {
  export JAVA_TOOL_OPTIONS="-Dskiko.renderApi=$1 -Dperf.watchMs=3000 -Dperf.play=$2 -Dperf.close=4000"
  local t=$(date +%s%N); timeout 40 "$APP" > "$OUT/$TAG-kapat-$1-$2.log" 2>&1; local r=$?
  echo "KAPAT $1 cal=$2 kod=$r toplam=$(( ($(date +%s%N)-t)/1000000 )) ms  $(grep -E 'KAPAT|GIZLENDI' "$OUT/$TAG-kapat-$1-$2.log" | tr '\n' ' ')  $(grep -E '^last_(position|index)' "$DATA/settings.properties" | tr '\n' ' ')"
}
if [ "${SENARYO:-}" = kapat ]; then kapat SOFTWARE_FAST 0; kapat SOFTWARE_FAST 1; kapat OPENGL 1; exit 0; fi
[ "${SENARYO:-}" = medya ] || for i in 1 2 3 4 5; do run "acilis$i" 6000 0 9 0; done
ffmpeg -loglevel error -y -f lavfi -i "mandelbrot=size=600x600:rate=1" -frames:v 1 /tmp/kapak.png < /dev/null
if [ "${SENARYO:-}" = medya ]; then dbus-run-session -- bash "$HERE/medya.sh" "$APP" "$OUT/$TAG-medya.log"; run bosta 6000 0 14 8; run calarken 6000 1 14 8; exit 0; fi
run bosta 6000 0 18 10
run calarken 6000 1 18 10
run oynatici 6000 1 18 10 -Dperf.click=96,822
run oynatici-durgun 6000 0 18 10 -Dperf.click=96,822
