#!/bin/bash
# Installs the APK on the emulator, launches it and checks the game through WebView devtools.
set -euo pipefail
PKG=in.algofunds.colorrush
mkdir -p out
adb install -r ColorRush-*.apk
launch() {
  adb shell am start -W -n $PKG/.MainActivity
  sleep 10
  pid=$(adb shell pidof $PKG | tr -d '\r')
  adb forward --remove-all || true
  adb forward tcp:9222 localabstract:webview_devtools_remote_$pid
  sleep 1
}
launch
adb exec-out screencap -p > out/launch.png
node ci/cdp.mjs check | tee out/check.json
# background first (onPause) and give WebView time to flush localStorage, like a real swipe-away
adb shell input keyevent KEYCODE_HOME
sleep 5
adb shell am force-stop $PKG
launch
node ci/cdp.mjs persist | tee out/persist.json
adb exec-out screencap -p > out/relaunch.png
adb logcat -d -s ColorRush:* > out/console.txt || true
