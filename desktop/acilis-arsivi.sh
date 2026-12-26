#!/usr/bin/env bash
# Açılış arşivi (AppCDS): uygulama bir kez açılır, yüklediği sınıflar hazır hâlde bir dosyaya yazılır ve
# taşınabilir pakete konur. Sonraki açılışlarda Java aynı sınıfları jar'lardan tek tek okuyup denetlemez.
# Arşiv uymazsa (ör. dosya tarihleri değişmişse) Java onu sessizce atlar, uygulama yine açılır.
#
# Kullanım: acilis-arsivi.sh <"ADT Music" klasörü>
set -eu
APP="$1"
TMP="$(mktemp -d)"
case "$(uname -s)" in
  Linux)
    EXE="$APP/bin/ADT Music"; CFG="$APP/lib/app/ADT Music.cfg"; ARSIV="$TMP/app.jsa"
    export XDG_DATA_HOME="$TMP/veri" XDG_CACHE_HOME="$TMP/onbellek"
    EKRAN=(); [ -n "${DISPLAY:-}" ] || EKRAN=(xvfb-run -a -s "-screen 0 1920x1200x24") ;;
  *)
    EXE="$APP/ADT Music.exe"; CFG="$APP/app/ADT Music.cfg"; ARSIV="$(cygpath -m "$TMP")/app.jsa"
    export APPDATA="$(cygpath -w "$TMP")" LOCALAPPDATA="$(cygpath -w "$TMP")"
    EKRAN=() ;;
esac
JAVA_TOOL_OPTIONS="-XX:ArchiveClassesAtExit=$ARSIV -Dadt.arsiv=1 -Dskiko.renderApi=SOFTWARE" \
  timeout 120 "${EKRAN[@]}" "$EXE" || echo "uygulama $? ile kapandı"
[ -s "$TMP/app.jsa" ] || { echo "Arşiv oluşmadı, paket arşivsiz devam ediyor"; exit 0; }
cp "$TMP/app.jsa" "$(dirname "$CFG")/app.jsa"
printf '\n[JavaOptions]\njava-options=-XX:SharedArchiveFile=$APPDIR/app.jsa\njava-options=-Xlog:cds=off\njava-options=-Xlog:cds+dynamic=off\n' > "$TMP/ek"
# [JavaOptions] bölümü zaten var: yalnız satırlar eklenir
if grep -q '^\[JavaOptions\]' "$CFG"; then sed -i "/^\[JavaOptions\]/r /dev/stdin" "$CFG" < <(tail -n 3 "$TMP/ek"); else cat "$TMP/ek" >> "$CFG"; fi
ls -lh "$(dirname "$CFG")/app.jsa"; cat "$CFG" | tail -20
