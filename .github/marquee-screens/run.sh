#!/usr/bin/env bash
# Boots a phone emulator, sets Due North as home with some scrolling text and
# screenshots home a few times while the text moves.
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
PKG=app.duenorth.launcher
mkdir -p shots
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
LIST=$(sdkmanager --list 2>/dev/null)
IMAGE=$(echo "$LIST" | grep -oE 'system-images;android-36;google_apis;x86_64' | head -1)
[ -n "$IMAGE" ] || IMAGE=$(echo "$LIST" | grep -oE 'system-images;android-3[5-9];google_apis;x86_64' | sort -u | tail -1)
echo "image: $IMAGE"
yes | sdkmanager --licenses >/dev/null
# The image download sometimes arrives corrupt: retry a few times.
for try in 1 2 3; do
  sdkmanager "emulator" "platform-tools" "$IMAGE" >/dev/null 2>&1
  [ -d "$ANDROID_HOME/system-images/$(echo "$IMAGE" | cut -d';' -f2)/google_apis/x86_64" ] && break
  echo "image download failed, retry $try"; rm -rf "$ANDROID_HOME/.temp"; sleep 10
done
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n phone -k "$IMAGE" -d pixel_9_pro --force -p "$ANDROID_AVD_HOME/phone.avd" \
  || echo no | avdmanager create avd -n phone -k "$IMAGE" -d pixel_7_pro --force -p "$ANDROID_AVD_HOME/phone.avd"
emulator -avd phone -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 > shots/emulator.log 2>&1 &
booted=0
for i in $(seq 1 120); do
  [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && booted=1 && break
  sleep 5
done
echo "booted: $booted"; [ $booted = 1 ] || { tail -60 shots/emulator.log; exit 1; }
sleep 20
adb shell wm size; adb shell wm density
adb install -r -g app/build/outputs/apk/debug/*.apk
adb shell cmd package set-home-activity $PKG/.MainActivity || adb shell cmd role add-role-holder android.app.role.HOME $PKG

shoot() { # name, text
  adb shell am force-stop $PKG
  python3 "$HERE/prefs.py" marquee_text "$2" settings.preferences_pb
  adb push settings.preferences_pb /data/local/tmp/ >/dev/null; adb shell chmod 644 /data/local/tmp/settings.preferences_pb
  adb shell "run-as $PKG mkdir -p files/datastore && run-as $PKG cp /data/local/tmp/settings.preferences_pb files/datastore/"
  adb shell input keyevent KEYCODE_HOME; sleep 2
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n $PKG/.MainActivity; sleep 4
  for n in 1 2 3 4; do adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png "shots/$1-$n.png" >/dev/null; sleep 1.3; done
  echo "shot $1"
}
shoot plain "good morning, dustin · enjoy your day jgypq"
shoot emoji "café ☕ hello Élan jump 🙂 joy"
adb shell settings put global animator_duration_scale 0
shoot still "good morning, dustin · enjoy your day jgypq"
adb exec-out uiautomator dump /dev/tty > shots/ui.xml 2>/dev/null || true
adb logcat -d | grep -i -E "duenorth|AndroidRuntime" | tail -100 > shots/logcat.txt
