#!/bin/bash
# Screenshots of the debug build on an emulator (demo data only)
set -x
NAME="$1"; FONT="$2"; NIGHT="$3"
mkdir -p shots
APK=$(ls out/*debug*.apk | head -1)
adb install -r "$APK"
adb shell settings put system font_scale "$FONT"
adb shell cmd uimode night "$NIGHT"
SZ=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SZ%x*}; H=${SZ#*x}; echo "size $W x $H"
PKG=dev.bkar81.nudgely.debug
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "shots/$NAME-$1.png"; }
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --ez demo true --es screen today
shot today 6
for s in upcoming categories category done settings listening edit; do
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen "$s"
  shot "$s"
done
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen alert
shot alert
adb shell input keyevent 4; sleep 1
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen today
sleep 3; adb shell input swipe $((W*9/10)) $((H*3/4)) $((W*9/10)) $((H/6)) 700; sleep 1; adb shell input swipe $((W*9/10)) $((H*3/4)) $((W*9/10)) $((H*2/5)) 700
shot today-notes 3

# 1.0.1 secretary screens
for s in answer agenda brief wrap placeask voices voicechoose sayas signin locask; do
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen "$s"
  shot "$s"
done
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen edit
sleep 3; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/5)) 600; sleep 1; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/4)) 600
shot edit-voice 2
# several alerts per reminder: the list, the Add alert menu and the custom box
tap_text() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; b=$(adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -F "text=\"$1\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/'); [ -n "$b" ] && set -- $b && adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); }
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen alerts
sleep 3; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/3)) 600; sleep 1
shot alerts 2
tap_text "Add alert"; shot alerts-menu 2
tap_text "Custom…"; shot alerts-custom 2
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen settingsalerts; sleep 3
for k in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui.xml | grep -q 'text="Add alert"' && break; adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*4/10)) 500; sleep 1; done
adb shell input swipe $((W/2)) $((H*6/10)) $((W/2)) $((H*4/10)) 500
shot settings-alerts 2
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen places
sleep 3; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/5)) 600; sleep 1; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/3)) 600
shot today-places 3
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen settings
sleep 3; adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/5)) 600; sleep 1
shot settings-2 2
adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/5)) 600; sleep 1
shot settings-3 2
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen follow
shot follow
adb shell input keyevent 4; sleep 1
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen widget
shot widget
adb shell input keyevent 4; sleep 1
adb logcat -d -t 400 '*:E' > "shots/$NAME-errors.txt" || true
ls -la shots

# alarm test: a reminder due in 40 s must ring while the app is in the background
if [ "$NAME" = "normal" ]; then
  adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow || true
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --ez testAlarm true --es screen today
  sleep 3; adb shell input keyevent 3
  sleep 75
  adb shell dumpsys notification --noredact | grep -A6 "pkg=$PKG" | head -40 > "shots/$NAME-alarm-notification.txt" || true
  adb shell dumpsys alarm | grep -B2 -A6 "$PKG" | head -60 > "shots/$NAME-alarm-alarms.txt" || true
  adb shell cmd statusbar expand-notifications; sleep 3
  adb exec-out screencap -p > "shots/$NAME-alarm-shade.png"
  adb shell cmd statusbar collapse
fi

# follow-up and place tests: notifications must say "Did you buy a milk packet?" and "You reached the Market"
if [ "$NAME" = "normal" ]; then
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --ez testFollow true --es screen today
  sleep 3; adb shell input keyevent 3; sleep 70
  adb shell dumpsys notification --noredact | grep -A8 "pkg=$PKG" | head -60 > "shots/$NAME-follow-notification.txt" || true
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --ez testPlace true --es screen today
  sleep 2; adb shell input keyevent 3; sleep 12
  adb shell dumpsys notification --noredact | grep -B2 -A10 "Market" | head -60 > "shots/$NAME-place-notification.txt" || true
  adb shell cmd statusbar expand-notifications; sleep 3
  adb exec-out screencap -p > "shots/$NAME-follow-place-shade.png"
  adb shell cmd statusbar collapse
fi

# real voice test: the app downloads both voice packs itself, then makes speech on the emulator
if [ "$NAME" = "normal" ]; then
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es voiceGet kokoro --es screen voices
  sleep 20; shot voices-downloading 1
  for i in $(seq 1 60); do
    a=$(adb shell run-as $PKG ls files/models/kokoro-int8-multi-lang-v1_0/.ok 2>/dev/null | tr -d '\r')
    echo "wait $i: $a"; if [ -n "$a" ]; then break; fi; sleep 10
  done
  adb shell run-as $PKG du -sh files/models > "shots/$NAME-voice-sizes.txt" 2>&1 || true
  adb shell run-as $PKG ls -R files/models | head -40 >> "shots/$NAME-voice-sizes.txt" 2>&1 || true
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen voices
  shot voices-ready 4
  for v in k:3 k:16 k:21 k:26; do adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es voiceGen "$v"; sleep 40; done
  # sound must reach the speaker: play twice after a stop, like the Play button
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es voicePlay k:3; sleep 30
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es sayAsTest k:3; sleep 40
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen voicechoose; shot voicechoose-ready 4
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es voiceAlarm k:3; sleep 50
  # an alert 2 minutes before a reminder, rung by the real alarm while Nudgely is in the background
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es earlyTest k:3; sleep 30
  adb shell input keyevent KEYCODE_HOME
  adb shell dumpsys alarm | grep -iE "nudgely://|dev.bkar81.nudgely.(EARLY|FIRE)" > "shots/$NAME-alarms.txt" || true
  # a restart: stopping the app removes its alarms; the start-up broadcast must set them again
  adb shell am force-stop $PKG
  echo "after stop: early alarms=$(adb shell dumpsys alarm | grep -c 'nudgely.EARLY')" >> "shots/$NAME-alarms.txt"
  adb root >/dev/null 2>&1; adb wait-for-device; sleep 2
  adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -f 32 -p $PKG >> "shots/$NAME-alarms.txt" 2>&1 || true
  sleep 4
  e=$(adb shell dumpsys alarm | grep -c 'nudgely.EARLY'); echo "after restart broadcast: early alarms=$e" >> "shots/$NAME-alarms.txt"
  if [ "$e" = "0" ]; then adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity; sleep 3; adb shell input keyevent KEYCODE_HOME; echo "restart broadcast not allowed; reopened app" >> "shots/$NAME-alarms.txt"; fi
  sleep 60
  adb shell dumpsys notification --noredact | grep -E "android.title=|android.text=" | grep -iE "school|In 2 min" > "shots/$NAME-early-notif.txt" || true
  adb shell cmd statusbar expand-notifications; sleep 2; adb exec-out screencap -p > "shots/$NAME-early-notif.png"; adb shell cmd statusbar collapse
  sleep 100
  echo "--- at the time ---" >> "shots/$NAME-early-notif.txt"
  adb shell dumpsys notification --noredact | grep -E "android.title=|android.text=" | grep -iE "school|Due" >> "shots/$NAME-early-notif.txt" || true
  adb exec-out run-as $PKG cat files/voicetest.txt > "shots/$NAME-voicetest.txt" || true
  adb exec-out run-as $PKG cat files/models/kokoro-int8-multi-lang-v1_0/lexicon-extra-us.txt > "shots/$NAME-extra-words.txt" || true
  mkdir -p shots/wav
  for f in $(adb shell run-as $PKG ls files/voicecache | tr -d '\r' | grep '^test_'); do adb exec-out run-as $PKG cat files/voicecache/$f > shots/wav/$f; done
  adb logcat -d | grep -iE "sherpa|onnx|FATAL|AndroidRuntime" | tail -80 > "shots/$NAME-voice-log.txt" || true
fi

# smoke test of the shrunk release build (signed here with a throwaway key, only for this test)
if [ "$NAME" = "normal" ]; then
  BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1)
  keytool -genkeypair -keystore /tmp/t.jks -storepass android -keypass android -alias t -keyalg RSA -validity 2 -dname "CN=test" >/dev/null 2>&1
  "$BT/apksigner" sign --ks /tmp/t.jks --ks-pass pass:android --out /tmp/rel.apk out/app-release-unsigned.apk
  adb install -r /tmp/rel.apk
  adb logcat -c
  adb shell am start -W -n dev.bkar81.nudgely/.MainActivity
  sleep 6; adb exec-out screencap -p > "shots/$NAME-release-today.png"
  for s in upcoming categories done settings; do :; done
  adb shell input tap $((W*3/10)) $((H-60)); sleep 3; adb exec-out screencap -p > "shots/$NAME-release-tab.png"
  adb logcat -d | grep -E "FATAL|AndroidRuntime|Exception" | head -60 > "shots/$NAME-release-crash.txt" || true
  adb shell pidof dev.bkar81.nudgely > "shots/$NAME-release-pid.txt" || true
fi
