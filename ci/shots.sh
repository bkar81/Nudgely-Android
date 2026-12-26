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
