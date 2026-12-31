#!/usr/bin/env bash
# Runs on a virtual phone: the update from an older version, every screen, the announcement and the event reminder.
set -u
P=com.wajahatali.saqiekausar; A=$P/com.wajahatali.dailyquotes.MainActivity; X=/data/data/$P/shared_prefs/app.xml; BAD=0
ADB=$(command -v adb); adb() { timeout 100 "$ADB" "$@"; } # a command that hangs must not stop the whole test
adb root > /dev/null; sleep 4; adb wait-for-device
adb shell settings put global hide_error_dialogs 1; sleep 45 # let the virtual phone finish starting
adb shell settings put global window_animation_scale 0; adb shell settings put system accelerometer_rotation 0
# the launcher of a slow virtual phone may show a box over the app: close it
box() { local b; b=$(tr '>' '\n' < seen.xml | grep -F 'text="Wait"' | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   '); [ -n "$b" ] && { set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 3; return 0; }; return 1; }
dump() { adb shell rm -f /sdcard/u.xml; adb shell uiautomator dump /sdcard/u.xml > dump.txt 2>&1; adb shell cat /sdcard/u.xml 2> /dev/null; }
look() { [ -e looked ] && return; touch looked; echo 'LOAD:'; adb shell top -b -n 1 -m 8 | tail -9 | cut -c1-110; adb exec-out screencap -p > l.png; python3 -c "import PIL" 2> /dev/null || pip -q install --break-system-packages pillow > /dev/null 2>&1; python3 -c "
import io,base64
from PIL import Image
a=Image.open('l.png').convert('RGB'); a.thumbnail((400,900)); b=io.BytesIO(); a.save(b,'JPEG',quality=60); print('LOOK '+base64.b64encode(b.getvalue()).decode())"; }
screen() { dump > seen.xml; if box; then dump > seen.xml; fi; cat seen.xml; }
has() { # has "words" what
  for _ in 1 2 3 4 5 6 7 8; do if screen | grep -qF "$1"; then echo "ok    $2"; return 0; fi; sleep 3; done
  echo "WRONG $2 ($1 not on the screen)"; screen | grep -oE '(text|content-desc)="[^"]+"' | head -20; cat dump.txt; look; shot wrong; adb shell dumpsys window | grep mCurrentFocus; BAD=1; return 1; }
hasnot() { if screen | grep -qF "$1"; then echo "WRONG $2"; BAD=1; else echo "ok    $2"; fi; }
at() { screen | tr '>' '\n' | grep -iF "$1" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   '; }
press() { local b; for _ in 1 2 3 4 5; do b=$(at "$1"); [ -n "$b" ] && break; sleep 3; done
  [ -z "$b" ] && { echo "WRONG cannot tap $1"; look; BAD=1; return; }; set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2; }
tap() { press "=\"$1\""; }
part() { press "$1"; }
down() { # scrolls until "words" is in the middle of the screen: the list also names what is still below
  local b; for _ in $(seq 25); do b=$(at "=\"$1\""); if [ -n "$b" ]; then set -- "$1" $b; [ $((($3 + $5) / 2)) -gt 500 ] && [ $((($3 + $5) / 2)) -lt 2500 ] && [ $(($5 - $3)) -gt 60 ] && return 0; fi; adb shell input swipe 700 2000 700 1200 400; sleep 2; done; echo "WRONG cannot scroll to $1"; BAD=1; }
mkdir -p shots; N=0; shot() { N=$((N + 1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
start() { adb get-state > /dev/null 2>&1 || { echo "STOPPED: the virtual phone itself stopped, not the app"; exit 9; }; adb shell am start -W -n $A > /dev/null; sleep "${1:-6}"; }
stop() { adb shell am force-stop $P; sleep 1; }
perm() { adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2> /dev/null; adb shell appops set $P SCHEDULE_EXACT_ALARM allow 2> /dev/null; }
adb shell settings put global auto_time 0; adb shell date 010512002027.00 > /dev/null; adb shell date # a Tuesday: no Friday button
echo "== the version that is on the phones now"
adb install -r old.apk > /dev/null; perm; start 15; has "First quote" "the old version opens"; sleep 4; tap Quotes; has "Search" "its quotes"; sleep 3; part "امام علی علیہ السلام"; sleep 3; part "ہر انسان کی قیمت"; tap Save; stop; adb shell "grep -A2 '\"saved\"' $X"; for i in 1 2 3 4; do echo "start of the old version: $(adb shell am start -W -n $A | grep -E "TotalTime" | tr -d "\r")"; sleep 5; stop; done
adb shell "grep '\"slots\"' $X"; echo "== update to the new version"
adb install -r new.apk; perm; start 8
shot today; has "First quote" "Today opens after the update"; has "Rajab" "Islamic month"; has "14 Sitary" "menu"; for i in 1 2 3 4; do stop; echo "start of the new version: $(adb shell am start -W -n $A | grep -E "TotalTime" | tr -d "\r")"; sleep 5; done; stop; adb shell "grep '\"slots\"' $X"; start
for i in 1 2 3; do stop; start 12; done; shot again; has "First quote" "still opens after checking for announcements, 3 times"
part "Prayer times"; has "Use my location" "the screen for the city"; part "android.widget.EditText"; adb shell input text skardu; sleep 4; shot city; has "Pakistan" "the city is found"; adb shell input keyevent 66; sleep 1; part "Skardu Pakistan"; has "Zuhr / Asr" "prayer times"; screen | grep -qE "Skardu.{0,60} in [0-9]" && echo "ok    for Skardu" || { echo "WRONG not Skardu"; screen | grep -oE '(text|content-desc)="[^"]+"' | head -30; BAD=1; }; shot prayer; stop; start; has "Skardu" "the city is kept"
if [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 31 ]; then # the phone's own location, from a test location in Lahore
  adb shell appops set com.android.shell android:mock_location allow; adb shell cmd location set-location-enabled true; for v in network fused; do adb shell cmd location providers add-test-provider $v; adb shell cmd location providers set-test-provider-enabled $v true; adb shell cmd location providers set-test-provider-location $v --location 31.55,74.34; done
  part "Prayer times"; part "Use my location"; sleep 3; shot ask; part "While using the app"; ( for _ in $(seq 8); do sleep 2; for v in network fused; do adb shell cmd location providers set-test-provider-location $v --location 31.55,74.34; done; done ) > /dev/null 2>&1; has "Lahore" "the location of the phone"; shot located
fi
adb shell input swipe 700 1900 700 1500 900; sleep 1; down "Second quote"; sleep 6; for _ in 1 2 3 4; do sleep 1; Y=$(at '="Second quote"'); [ -n "$Y" ] && break; done; for t in '="Second quote"' "Random quote" '="First quote"'; do part "$t"; for _ in 1 2 3 4; do Z=$(at '="Second quote"'); [ -n "$Z" ] && break; sleep 1; done; [ -n "$Y" ] && [ "$Y" = "$Z" ] && echo "ok    the screen stays in place: $t" || { echo "WRONG the screen moved after $t: $Y to $Z"; BAD=1; }; shot "quotes"; done
tap Events; shot events; has "Shaban 1448" "Events"; tap "14 Sitary"; shot sitary; has "Fourteen stars" "14 Sitary"; tap Quotes; has "quotes" "Quotes"; adb shell input keyevent 4; sleep 1; tap "Saved quotes"; hasnot "No saved quotes" "the quote saved in the old version is still there"; shot saved; adb shell input keyevent 4; sleep 1
tap "14 Sitary"; part "امام علی علیہ السلام"; has "Got it" "the guide opens the first time"; shot life-guide; tap "Got it"; adb shell input keyevent 4; sleep 1; part "امام علی علیہ السلام"; has "حضرت امام علی علیہ السلام" "the name with Hazrat"; hasnot "Got it" "and not a second time"; has "مختصر معلومات" "a biography in Urdu"; hasnot "Larger text" "no bar over the text"; shot life-ur; press "Language and text size"; has "Larger text" "the small settings open from the icon"; shot life-set; tap English; has "Quick facts" "and in English"; tap "Larger text"; adb shell input keyevent 4; sleep 1; hasnot "Larger text" "Back closes only the small settings"; has "Quick facts" "and the biography is still open"; adb shell input swipe 700 1800 700 700 300; sleep 2; shot life-en; adb shell "grep -E 'lang|read' $X" | grep -q '"read" value="2"' && echo "ok    text size is kept" || { echo "WRONG text size not kept"; BAD=1; }; adb shell input keyevent 4; sleep 1; has "Fourteen stars" "Back to the list"
tap More; has "500 pictures" "More"; tap "Jumma Mubarak"; shot more; part "پھر جب نماز ہو چکے"; has "2 of 61" "a Jumma picture"; sleep 2; shot verse; adb shell input keyevent 4; sleep 1
tap Quotes; part "امام علی علیہ السلام"; has "Tap one to read and share" "small pictures"; shot small; part "یہ مت دیکھو کہ کہنے والا کون ہے"; has "2 of" "the full picture"; shot full
tap Save; sleep 1; has '"Saved"' "bookmarked from the full picture"; adb shell "grep -A4 '\"saved\"' $X" | grep -c "<string>" | grep -q 2 && echo "ok    and kept" || { echo "WRONG not kept"; BAD=1; }
tap WhatsApp; sleep 6; adb shell dumpsys window | grep mCurrentFocus | grep -qiE "chooser|resolver" && echo "ok    the picture goes to other apps" || { echo "WRONG no share window for WhatsApp"; adb shell dumpsys window | grep mCurrentFocus; BAD=1; }
adb shell input keyevent 4; sleep 2; has "2 of" "back to the picture"; adb shell input keyevent 4; sleep 1; has "Tap one to read" "Back closes the picture"; tap Back; for _ in $(seq 6); do adb shell input swipe 700 2000 700 700 300; sleep 1; done; shot quotes-end; part "Add a quote and share"; has "Who said it?" "the form to add a quote"; shot add-quote; adb shell input keyevent 4; sleep 1
tap Settings; part "android.widget.EditText"; for c in W a j a h a t %s A l i; do adb shell input text "$c"; done; for _ in 1 2 3 4 5 6; do sleep 2; adb shell "grep fullName $X" | grep -q "Wajahat Ali" && break; done; shot name; adb shell input keyevent 66; sleep 1; adb shell "grep fullName $X" | grep -q "Wajahat Ali" && echo "ok    the name is kept" || { echo "WRONG name not kept"; BAD=1; }; shot settings; has "Appearance" "Settings"; tap Karbala; has "Karbala" "design changed"; down "My portfolio"; has "Read more" "the developer card is short"; hasnot "Assalamu Alaikum" "and its message is closed"; shot bio; adb shell input swipe 700 1200 700 1600 500; sleep 2; echo "card at $(at "From the developer")"; part "From the developer"; echo "card: $(screen | grep -oE "Skardu\. (Read more|Show less)")"; has "Show less" "a tap opens it"; shot bio-open; down Instagram; shot contact; tap Instagram; sleep 5; adb shell dumpsys window | grep mCurrentFocus | grep -q "$P" && { echo "WRONG Instagram did not open"; BAD=1; } || echo "ok    the Instagram button opens another app"; adb shell am start -W -n $A > /dev/null; sleep 4; has "Send feedback" "back in the app"; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1; has "First quote" "Back button"
stop
echo "== a phone without any older version, with an announcement on a test server"
adb uninstall $P > /dev/null; adb install -r test.apk > /dev/null; perm; start 12; shot dua; has "Phone test dua" "announcement on the Today screen"
adb shell dumpsys notification --noredact | grep -q "Phone test dua" && { echo "WRONG a new user gets old announcements as notifications"; BAD=1; } || echo "ok    a new user is not disturbed"
stop; adb shell "sed -i 's/name=\"newsSeen\" value=\"5\"/name=\"newsSeen\" value=\"4\"/; s/name=\"newsAt\" value=\"[0-9]*\"/name=\"newsAt\" value=\"1\"/' $X"
start 12; adb shell dumpsys notification --noredact | grep -q "Phone test dua" && echo "ok    announcement as a notification" || { echo "WRONG no notification of the announcement"; BAD=1; }
has "First quote" "and the screen is still there"
echo "== the morning of an event: 25 Rajab, 3 January 2027"
stop; adb shell "sed -i 's/name=\"installed\" value=\"[0-9]*\"/name=\"installed\" value=\"1\"/' $X"
adb shell settings put global auto_time 0; adb shell setprop persist.sys.timezone Asia/Riyadh; adb shell cmd alarm set-timezone Asia/Riyadh > /dev/null 2>&1; adb shell service call alarm 3 s16 Asia/Riyadh > /dev/null 2>&1
adb shell date 010307592027.30 > /dev/null; adb shell date; start 3; adb shell input keyevent 3
sleep 50; adb shell dumpsys notification --noredact > n.txt; grep -q "شہادتِ امام موسیٰ کاظم" n.txt && echo "ok    event reminder at 8 AM" || { echo "WRONG no event reminder"; BAD=1; grep -c saqiekausar n.txt; adb shell dumpsys alarm | grep -A4 saqiekausar | head -20; }
adb shell cmd statusbar expand-notifications; sleep 2; shot notifications; adb shell cmd statusbar collapse; stop; start 8; shot event-day; has "25 Rajab" "the date changes with the day"; has "Riyadh" "the city found by internet"; has "Today · Shahadat" "the event of today"; stop; D=$(python3 -c "import datetime;print((datetime.date(2027,1,3)-datetime.date(1970,1,1)).days*2)"); adb shell "grep '\"slots\"' $X" > slots.txt; cat slots.txt; grep -qE "$D(&quot;|\"):(&quot;|\")9-" slots.txt && echo "ok    the morning quote is of Imam al-Kazim on his day" || { echo "WRONG morning quote of the event"; BAD=1; }; grep -qE "$((D + 1))(&quot;|\"):(&quot;|\")9-" slots.txt && { echo "WRONG the same Masoom at night"; BAD=1; } || echo "ok    another Masoom at night"
echo "== the Friday button, from Thursday 3 PM"
stop; adb shell date 010714582027.00 > /dev/null; start 8; hasnot 'Open the Friday page' "no Friday button on Thursday 2:58 PM"; stop
adb shell date 010715012027.00 > /dev/null; start 8; has "Open the Friday page" "Friday button on Thursday 3:01 PM"; hasnot '"First quote"' "in place of the two buttons"; adb shell input swipe 700 1900 700 1500 900; sleep 2; shot friday-button; part "Open the Friday page"; shot friday; for _ in 1 2 3; do screen | grep -qF "Why Friday matters" && break; adb shell input swipe 700 2400 700 1400 500; sleep 2; done; shot friday2; has "Why Friday matters" "the Friday page"; stop; adb shell date 010818012027.00 > /dev/null; start 8; hasnot "Open the Friday page" "the Friday button is gone on Friday 6:01 PM"; has "First quote" "and the two buttons are back"
echo "== problems in the log"
adb logcat -d | grep -E "FATAL EXCEPTION|chromium.*(Uncaught|ERROR:CONSOLE)|ClassCast" | tail -20 | tee l.txt
grep -E "saqiekausar|dailyquotes|appassets" l.txt | grep -v "ClassCast" > /dev/null && echo "(from the old version, or see above)"
pip -q install pillow > /dev/null 2>&1 || pip -q install --break-system-packages pillow > /dev/null 2>&1
python3 - <<'P'
import glob, io, base64
from PIL import Image
f = [x for x in sorted(glob.glob('shots/*.png')) if any(k in x for k in ('today', 'prayer', 'quotes', 'city', 'life', 'more', 'verse', 'guide', 'add', 'contact', 'full', 'friday'))]
w = Image.new('RGB', (300 * len(f), 650))
for i, x in enumerate(f): w.paste(Image.open(x).convert('RGB').resize((296, 640)), (300 * i, 0))
b = io.BytesIO(); w.save(b, 'JPEG', quality=62); print('PICTURE ' + base64.b64encode(b.getvalue()).decode())
P
[ $BAD = 0 ] && echo "ALL GOOD" || echo "NOT GOOD"
exit $BAD
