#!/usr/bin/env bash
# dbus-run-session içinde çalışır: uygulamayı açar, masaüstünün yaptığı gibi D-Bus'tan yönetir.
APP="$1"; LOG="$2"; P="playerctl -p adtmusic"
export JAVA_TOOL_OPTIONS="-Dskiko.renderApi=SOFTWARE_FAST -Dperf.watchMs=2000 -Dperf.play=0"
"$APP" > "$LOG" 2>&1 & p=$!
for i in $(seq 40); do $P status >/dev/null 2>&1 && break; sleep 0.25; done
F='{{status}} | {{title}} | {{artist}} | {{duration(position)}}/{{duration(mpris:length)}} | {{mpris:artUrl}} | karisik={{shuffle}} tekrar={{loop}} ses={{volume}}'
echo "MEDYA oturum: $DBUS_SESSION_BUS_ADDRESS"
say() { echo "MEDYA $1: $($P metadata --format "$F" 2>&1)"; }
echo "MEDYA oynaticilar: $(playerctl -l 2>&1 | tr '\n' ' ')"
sleep 1; say acilis; $P play-pause; sleep 2; say cal; $P next; sleep 2; say sonraki; $P previous; sleep 1.5; say onceki
$P position 100; sleep 1; say sar100; $P pause; sleep 1; say dur; $P play; sleep 1; say devam
$P volume 0.4; $P shuffle On; $P loop Track; sleep 0.7; say ayarlar; $P loop None; $P shuffle Off; $P volume 1; sleep 0.7; say ayarlar-geri
timeout 5 dbus-monitor "type='signal',path='/org/mpris/MediaPlayer2'" 2>/dev/null | grep -c member= | sed 's/^/MEDYA 5 sn calarken gelen sinyal: /'
gdbus call --session --dest org.mpris.MediaPlayer2.adtmusic --object-path /org/mpris/MediaPlayer2 --method org.mpris.MediaPlayer2.Raise > /dev/null; sleep 0.3
gdbus call --session --dest org.mpris.MediaPlayer2.adtmusic --object-path /org/mpris/MediaPlayer2 --method org.mpris.MediaPlayer2.Quit > /dev/null
for i in $(seq 20); do kill -0 $p 2>/dev/null || break; sleep 0.25; done
if kill -0 $p 2>/dev/null; then echo "MEDYA KAPANMADI"; kill -9 $p; else wait $p; echo "MEDYA kapanis kodu $?"; fi
