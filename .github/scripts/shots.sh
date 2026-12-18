#!/usr/bin/env bash
# Runs inside the emulator: installs Meter Mate, seeds demo data, and screenshots every tab.
set -x
mkdir -p out
M=com.keepsakeai.metermate.debug
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "out/$1.png"; }
tap() { python3 .github/scripts/tap_text.py "$1"; }
adb shell wm size 1080x2400; adb shell wm density 440
sleep 20; adb shell input keyevent KEYCODE_HOME; sleep 5
adb install -r metermate-debug.apk
adb shell pm grant $M android.permission.POST_NOTIFICATIONS || true
# First run, before any data: the welcome.
adb shell monkey -p $M -c android.intent.category.LAUNCHER 1; shot welcome 10
adb shell am force-stop $M
adb push seed/meter.xml /data/local/tmp/meter.xml && adb shell chmod 644 /data/local/tmp/meter.xml
adb shell "run-as $M sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/meter.xml shared_prefs/meter.xml'"
adb shell monkey -p $M -c android.intent.category.LAUNCHER 1; shot today 10
adb shell input swipe 540 1500 540 600 600; shot today-2
for t in usage appliances bills settings; do
  tap "$t"; shot "$t" 4
  adb shell input swipe 540 1500 540 600 600; shot "$t-2"
done
adb logcat -d > out/logcat.txt
grep -E "FATAL EXCEPTION" -A25 out/logcat.txt > out/crashes.txt || echo "none" > out/crashes.txt
find out -size 0 -delete
