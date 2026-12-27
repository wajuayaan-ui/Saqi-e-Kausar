#!/usr/bin/env bash
# The same loop for the old and the new version: which one loses the virtual phone?
P=com.wajahatali.saqiekausar; A=$P/com.wajahatali.dailyquotes.MainActivity
ADB=$(command -v adb); adb() { timeout 60 "$ADB" "$@"; }
adb root > /dev/null; sleep 4; adb shell settings put global hide_error_dialogs 1; sleep 45
adb install -r $APK; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb logcat -c
( "$ADB" logcat > log.txt 2>&1 & )
for i in $(seq 1 14); do
  adb shell am start -W -n $A | grep -E "TotalTime|Error"; sleep 12
  if ! adb get-state > /dev/null 2>&1; then echo "LOST the phone in round $i"; break; fi
  echo "round $i app KB: $(adb shell dumpsys meminfo $P | grep -E 'TOTAL( PSS)?:?' | head -1 | tr -s ' ') | host free MB: $(free -m | awk '/Mem/{print $7}') | emulator MB: $(ps -eo rss,comm | grep -i qemu | awk '{s+=$1} END {print int(s/1024)}')"
  adb shell am force-stop $P; sleep 1
done
adb get-state > /dev/null 2>&1 && echo "PHONE ALIVE after all rounds"
sudo dmesg | tail -200 | grep -iE "oom|killed|segfault|qemu" | tail
grep -E "FATAL|lowmemory|Out of memory|SIGABRT|SIGSEGV" log.txt | tail -5; ls /tmp/android-runner 2>/dev/null
echo "--- last words"; tail -6 log.txt | cut -c1-200
exit 0
