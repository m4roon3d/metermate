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
# Demo photos of a meter and a bill.
convert -size 900x1200 gradient:'#3a3a3a'-'#111111' -fill '#9be7a0' -pointsize 120 -gravity center -annotate +0-80 '07482.6' -fill white -pointsize 50 -annotate +0+80 'kWh   BESCOM' seed/demo_meter.jpg || true
convert -size 900x1300 xc:white -fill black -pointsize 44 -annotate +60+120 'BESCOM  Electricity Bill' -pointsize 34 -annotate +60+220 'Account ID  7012345678' -annotate +60+290 'Present reading  3998.8' -annotate +60+360 'Units  172' -annotate +60+430 'Net amount  Rs 330' seed/demo_bill.jpg || true
for f in meter.xml meter_2.xml meters.xml demo_meter.jpg demo_bill.jpg; do adb push seed/$f /data/local/tmp/$f; adb shell chmod 644 /data/local/tmp/$f; done
adb shell "run-as $M sh -c 'mkdir -p shared_prefs files/photos && cp /data/local/tmp/meter.xml /data/local/tmp/meter_2.xml /data/local/tmp/meters.xml shared_prefs/ && cp /data/local/tmp/demo_meter.jpg /data/local/tmp/demo_bill.jpg files/photos/ && ls -l shared_prefs files/photos'"
adb shell monkey -p $M -c android.intent.category.LAUNCHER 1; shot today 10
adb shell input swipe 540 1500 540 600 600; shot today-2
# A reading: its photo, the meter it's on, and the photo full screen.
tap "kWh"; shot reading 4
tap "Meter photo"; shot reading-photo 4
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 2
tap "Upstairs"; shot today-upstairs 4
tap "Home"; sleep 2
for t in usage appliances bills settings; do
  tap "$t"; shot "$t" 4
  adb shell input swipe 540 1500 540 600 600; shot "$t-2"
done
adb logcat -d > out/logcat.txt
grep -E "FATAL EXCEPTION" -A25 out/logcat.txt > out/crashes.txt || echo "none" > out/crashes.txt
find out -size 0 -delete
