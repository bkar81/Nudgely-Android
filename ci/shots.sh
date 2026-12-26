#!/bin/bash
# Screenshots of the debug build on an emulator (demo data only)
set -x
NAME="$1"; FONT="$2"; NIGHT="$3"
mkdir -p shots
APK=$(ls out/*debug*.apk | head -1)
adb install -r "$APK"
adb shell settings put system font_scale "$FONT"
adb shell cmd uimode night "$NIGHT"
adb shell wm size
PKG=dev.bkar81.nudgely.debug
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "shots/$NAME-$1.png"; }
adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --ez demo true --es screen today
shot today 6
for s in $SCREENS; do :; done
for s in upcoming categories category done settings listening edit; do
  adb shell am start -W -n $PKG/dev.bkar81.nudgely.MainActivity --es screen "$s"
  shot "$s"
done
adb shell am start -W -n $PKG/dev.bkar81.nudgely.AlertActivity --es demo first || true
shot alert
adb logcat -d -t 400 '*:E' > "shots/$NAME-errors.txt" || true
ls -la shots
