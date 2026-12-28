#!/usr/bin/env bash
# The same taps without the screen reader of the tests: is a frozen screen the app or the test tool?
P=com.wajahatali.saqiekausar; mkdir -p shots; N=0
sleep 45; adb shell settings put global hide_error_dialogs 1; adb install -r new.apk > /dev/null; adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2> /dev/null
adb shell am start -W -n $P/com.wajahatali.dailyquotes.MainActivity > /dev/null; sleep 15
s() { N=$((N + 1)); sleep 3; adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
t() { adb shell input tap $1 $2; s "$3"; }
s start; t 1037 1847 second; t 720 1847 random; t 403 1847 first; t 720 1847 random2; t 457 2800 events; t 720 2800 sitary; t 984 2800 quotes; t 500 900 person; t 1246 2800 more; t 194 2800 today; t 1037 1847 second2; t 457 2800 events2
for i in 1 2 3 4; do adb shell uiautomator dump /sdcard/u.xml; done
s afterdump; t 194 2800 today3; t 1037 1847 second3; t 720 1847 random3; t 1246 2800 more3
for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml; t 194 2800 "a$i"; adb shell uiautomator dump /sdcard/u.xml; t 1246 2800 "b$i"; done
pip -q install --break-system-packages pillow > /dev/null 2>&1
python3 - <<'P'
import glob, io, base64
from PIL import Image
f = sorted(glob.glob('shots/*.png')); w = Image.new('RGB', (204 * 12, 445 * 2))
for i, x in enumerate(f[:24]):
    try: w.paste(Image.open(x).convert('RGB').resize((200, 433)), (204 * (i % 12), 445 * (i // 12)))
    except Exception as e: print(x, e)
b = io.BytesIO(); w.save(b, 'JPEG', quality=60); print('PICTURE ' + base64.b64encode(b.getvalue()).decode())
P
