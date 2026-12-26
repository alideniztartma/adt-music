#!/usr/bin/env bash
# Kullanım: olc.sh <uygulama klasörü> <çıktı klasörü> <etiket>
set -u
APP="$1/bin/ADT Music"; OUT="$2"; TAG="$3"; HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
export XDG_DATA_HOME="$(mktemp -d)" XDG_CACHE_HOME="$(mktemp -d)"
API=OPENGL
opts() { export JAVA_TOOL_OPTIONS="-Dskiko.fps.enabled=true -Dskiko.fps.periodSeconds=1.0 -Dskiko.renderApi=$API ${EXTRA_JAVA:-}"; }
opts
HZ=$(getconf CLK_TCK)
ticks() { awk '{print $14+$15}' "/proc/$1/stat"; }
run() { # ad
  local log="$OUT/$TAG-$1.log"
  "$APP" > "$log" 2>&1 & local p=$!
  for i in $(seq 32); do sleep 1; kill -0 $p 2>/dev/null || { echo "COKTU $TAG $1"; grep -A3 "Problematic" "$log"; sed -n "/^Stack:/,/^$/p;/^Java frames/,/^$/p" hs_err_pid$p.log | head -60; return 1; }; done
  local a b; a=$(ticks $p); local l0; l0=$(grep -c . "$log")
  echo "BOSTA BASLADI satir=$l0" >> "$log"
  sleep 12
  b=$(ticks $p)
  echo "BOSTA_CPU $(awk -v d=$((b-a)) -v hz=$HZ 'BEGIN{printf "%.1f", d/hz/12*100}')% (tek cekirdek)" >> "$log"
  ffmpeg -loglevel error -y -f x11grab -video_size 1920x1200 -i "$DISPLAY" -frames:v 1 "$OUT/$TAG-$1.png" < /dev/null
  kill $p; sleep 2; kill -9 $p 2>/dev/null; return 0
}
dene() { for k in 1 2 3; do run "$1" && return 0; done; API=SOFTWARE_FAST; opts; echo "YAZILIMLA CIZIM"; run "$1"; }
dene ilk
python3 "$HERE/tohum.py" "$XDG_DATA_HOME/adt-music/adt_music.db" "$XDG_DATA_HOME/adt-music/settings.properties" keep
for i in 1 2 3; do dene "dolu$i"; done
