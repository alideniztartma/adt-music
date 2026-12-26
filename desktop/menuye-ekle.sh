#!/bin/sh
# ADT Music'i uygulama menüsüne ekler (yalnız senin kullanıcın için; yönetici yetkisi istemez).
# Kaldırmak için: ./menuye-ekle.sh kaldir
set -eu
kok="$(cd "$(dirname "$0")" && pwd)"
hedef="${XDG_DATA_HOME:-$HOME/.local/share}/applications/adt-music-ADT_Music.desktop"
if [ "${1:-}" = kaldir ]; then rm -f "$hedef"; echo "Menüden kaldırıldı."; exit 0; fi
mkdir -p "$(dirname "$hedef")"
cat > "$hedef" <<SON
[Desktop Entry]
Type=Application
Name=ADT Music
Comment=Reklam içermeyen YouTube Music istemcisi
Exec="$kok/bin/ADT Music"
Icon=$kok/lib/ADT Music.png
Categories=AudioVideo;Audio;Player;
StartupWMClass=adt-music-ADT_Music
Terminal=false
SON
echo "ADT Music menüye eklendi. Klasörü taşırsan bu dosyayı bir kez daha çalıştır."
