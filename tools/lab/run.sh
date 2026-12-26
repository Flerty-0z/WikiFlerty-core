#!/bin/bash
APK=$1; ARGS=$2; OUT=$3
PKG=com.flerty.wikiflerty.studio
FILE=/sdcard/Android/data/$PKG/files/lab/lab.txt
mkdir -p "$OUT"
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put secure immersive_mode_confirmations confirmed
adb install -r -g "$APK"
adb shell am start -W -n $PKG/com.flerty.wikiflerty.ui.MainActivity
sleep 12
adb logcat -G 8M
adb logcat -c
FROM=$(echo "$ARGS" | grep -oE -- '--ei from [0-9]+' | awk '{print $3}'); FROM=${FROM:-0}
TO=$(echo "$ARGS" | grep -oE -- '--ei to [0-9]+' | awk '{print $3}'); TO=${TO:-1}
BASE=$(echo "$ARGS" | sed -E 's/--ei from [0-9]+//')
CRASHES=0
begin() { adb shell am start -n $PKG/com.flerty.wikiflerty.studio.LabActivity $BASE --ei from $1; }
begin $FROM
LAST=""; SAME=0; SEEN=0
adb root > /dev/null; sleep 3; adb wait-for-device
while true; do
  sleep 6
  adb shell "cat $FILE" > "$OUT/lab.txt" 2>/dev/null
  tail -n 1 "$OUT/lab.txt" | grep -q LABDONE && break
  ST=$(grep -c stuck "$OUT/lab.txt")
  if [ "$ST" -gt "$SEEN" ] && [ "$SEEN" -lt 4 ]; then
    SEEN=$ST
    { echo "=== $ST"; adb shell "top -b -H -n 1 -m 18"; for w in $(adb shell "pgrep -f webview.*sandboxed" | tr -d '\r'); do timeout 40 adb shell "debuggerd -b $w"; done; } >> "$OUT/stuck.txt" 2>&1
  fi
  NOW=$(wc -l < "$OUT/lab.txt")
  if [ "$NOW" = "$LAST" ]; then SAME=$((SAME+1)); else SAME=0; LAST=$NOW; fi
  if ! timeout 20 adb shell true 2>/dev/null; then
    echo "LABEMU offline" | tee -a "$OUT/crash.txt"
    pgrep -fa qemu | head -2 >> "$OUT/crash.txt"; free -m >> "$OUT/crash.txt"; sudo dmesg | tail -20 >> "$OUT/crash.txt"
    ls -la ~/.android/avd /tmp/android-* 2>/dev/null | tail -20 >> "$OUT/crash.txt"
    break
  fi
  PID=$(adb shell pidof $PKG | tr -d '\r')
  if [ -z "$PID" ] || [ $SAME -gt 80 ]; then
    CRASHES=$((CRASHES+1))
    AT=$(grep BEGIN "$OUT/lab.txt" | tail -1 | awk '{print $2}'); AT=${AT:-$FROM}
    WHY=$([ -z "$PID" ] && echo died || echo hung)
    echo "LABCRASH $WHY at $AT" | tee -a "$OUT/crash.txt"
    [ "$WHY" = hung ] && adb shell "kill -3 $PID" && sleep 3 && adb shell "dumpsys activity processes | grep -i anr" >> "$OUT/crash.txt"
    adb logcat -d | grep -E "FATAL|AndroidRuntime|am_crash|lowmemorykiller|ANR in|libc *:|DEBUG *:" | tail -60 >> "$OUT/crash.txt"
    adb logcat -c
    adb shell am force-stop $PKG
    [ $CRASHES -gt 12 ] && break
    if echo "$ARGS" | grep -q "mode stress"; then break; fi
    NEXT=$((AT+1)); [ $NEXT -ge $TO ] && break
    sleep 2
    begin $NEXT
    SAME=0
  fi
done
timeout 60 adb logcat -d > "$OUT/logcat.txt"
if echo "$ARGS" | grep -q "dump true"; then
  adb root; sleep 4; adb wait-for-device
  PID=$(adb shell pidof $PKG | tr -d '\r')
  adb shell "ls -l /proc/$PID/fd" > "$OUT/fds.txt"
  adb shell "dumpsys meminfo $PKG" > "$OUT/meminfo.txt"
  adb shell "am dumpheap -g $PKG /data/local/tmp/h.hprof"; sleep 25
  adb pull /data/local/tmp/h.hprof "$OUT/h.hprof"; gzip "$OUT/h.hprof"
fi
timeout 30 adb exec-out screencap -p > "$OUT/last.png"
grep -cE "FATAL EXCEPTION|ANR in" "$OUT/logcat.txt" | sed 's/^/LABFATAL /'
grep -E "BAD|LABSUM|STRESS|LABFAIL|LABTIME" "$OUT/lab.txt" | cut -c1-420 | tail -60
echo "LABCRASHES $CRASHES"
exit 0
