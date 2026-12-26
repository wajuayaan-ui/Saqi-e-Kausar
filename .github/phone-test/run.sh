#!/usr/bin/env bash
# Runs on a virtual phone: the update from an older version, every screen, the announcement and the event reminder.
set -u
P=com.wajahatali.saqiekausar; A=$P/com.wajahatali.dailyquotes.MainActivity; X=/data/data/$P/shared_prefs/app.xml; BAD=0
adb root > /dev/null; sleep 4; adb wait-for-device
adb shell settings put global window_animation_scale 0; adb shell settings put system accelerometer_rotation 0
screen() { adb shell rm -f /sdcard/u.xml; adb shell uiautomator dump /sdcard/u.xml > dump.txt 2>&1; adb shell cat /sdcard/u.xml 2> /dev/null; }
has() { # has "words" what
  for _ in 1 2 3 4 5 6 7 8; do if screen | grep -qF "$1"; then echo "ok    $2"; return 0; fi; sleep 3; done
  echo "WRONG $2 ($1 not on the screen)"; screen | grep -oE '(text|content-desc)="[^"]+"' | head -20; cat dump.txt; shot wrong; adb shell dumpsys window | grep mCurrentFocus; BAD=1; return 1; }
hasnot() { if screen | grep -qF "$1"; then echo "WRONG $2"; BAD=1; else echo "ok    $2"; fi; }
tap() { local b; b=$(screen | tr '>' '\n' | grep -F "=\"$1\"" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   ')
  [ -z "$b" ] && { echo "WRONG cannot tap $1"; BAD=1; return; }; set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2; }
mkdir -p shots; N=0; shot() { N=$((N + 1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
start() { adb shell am start -W -n $A > /dev/null; sleep "${1:-6}"; }
stop() { adb shell am force-stop $P; sleep 1; }
perm() { adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2> /dev/null; adb shell appops set $P SCHEDULE_EXACT_ALARM allow 2> /dev/null; }
echo "== the broken version, as on the phones now"
adb install -r old.apk > /dev/null; perm; start 25; stop; start 8; shot old; hasnot "Morning" "1.9.0 shows the empty screen, the mistake is the same here"; stop
echo "== update to the new version"
adb install -r new.apk; perm; start 8
shot today; has "Morning" "Today opens after the update"; has "Rajab" "Islamic month"; has "14 Sitary" "menu"
for i in 1 2 3; do stop; start 12; done; shot again; has "Morning" "still opens after checking for announcements, 3 times"
tap Events; shot events; has "Shaban 1448" "Events"; tap "14 Sitary"; shot sitary; has "Fourteen stars" "14 Sitary"; tap Masoomeen; has "quotes" "Masoomeen"; tap Saved; has "No saved quotes" "Saved"
tap Settings; shot settings; has "Appearance" "Settings"; tap Karbala; has "Karbala" "design changed"; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1; has "Morning" "Back button"
stop
echo "== a phone without any older version, with an announcement on a test server"
adb uninstall $P > /dev/null; adb install -r test.apk > /dev/null; perm; start 12; shot dua; has "Phone test dua" "announcement on the Today screen"
adb shell dumpsys notification --noredact | grep -q "Phone test dua" && { echo "WRONG a new user gets old announcements as notifications"; BAD=1; } || echo "ok    a new user is not disturbed"
stop; adb shell "sed -i 's/name=\"newsSeen\" value=\"5\"/name=\"newsSeen\" value=\"4\"/; s/name=\"newsAt\" value=\"[0-9]*\"/name=\"newsAt\" value=\"1\"/' $X"
start 12; adb shell dumpsys notification --noredact | grep -q "Phone test dua" && echo "ok    announcement as a notification" || { echo "WRONG no notification of the announcement"; BAD=1; }
has "Morning" "and the screen is still there"
echo "== the morning of an event: 25 Rajab, 3 January 2027"
stop; adb shell "sed -i 's/name=\"installed\" value=\"[0-9]*\"/name=\"installed\" value=\"1\"/' $X"
adb shell settings put global auto_time 0; adb shell setprop persist.sys.timezone Asia/Riyadh; adb shell cmd alarm set-timezone Asia/Riyadh > /dev/null 2>&1; adb shell service call alarm 3 s16 Asia/Riyadh > /dev/null 2>&1
adb shell date 010307592027.30 > /dev/null; adb shell date; start 3; adb shell input keyevent 3
sleep 50; adb shell dumpsys notification --noredact > n.txt; grep -q "شہادتِ امام موسیٰ کاظم" n.txt && echo "ok    event reminder at 8 AM" || { echo "WRONG no event reminder"; BAD=1; grep -c saqiekausar n.txt; adb shell dumpsys alarm | grep -A4 saqiekausar | head -20; }
adb shell cmd statusbar expand-notifications; sleep 2; shot notifications; adb shell cmd statusbar collapse; stop; start 8; shot event-day; has "25 Rajab" "the date changes with the day"; has "Today · Shahadat" "the event of today"
echo "== problems in the log"
adb logcat -d | grep -E "FATAL EXCEPTION|chromium.*(Uncaught|ERROR:CONSOLE)|ClassCast" | tail -20 | tee l.txt
grep -E "saqiekausar|dailyquotes|appassets" l.txt | grep -v "ClassCast" > /dev/null && echo "(from the old version, or see above)"
[ $BAD = 0 ] && echo "ALL GOOD" || echo "NOT GOOD"
exit $BAD
