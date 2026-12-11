#!/usr/bin/env bash
# TEMP: boots a phone emulator with a few songs, turns on music only and
# screenshots the music hub, the quick access menu and a song's menu.
set -uxo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
PKG=app.duenorth.launcher
mkdir -p shots
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
LIST=$(sdkmanager --list 2>/dev/null)
IMAGE=$(echo "$LIST" | grep -oE 'system-images;android-3[7-9][^ ;]*;google_apis(_playstore)?;x86_64' | sort -u | tail -1)
[ -n "$IMAGE" ] || IMAGE=$(echo "$LIST" | grep -oE 'system-images;android-36;google_apis;x86_64' | head -1)
echo "image: $IMAGE"
yes | sdkmanager --licenses >/dev/null
for try in 1 2 3; do
  timeout 600 sdkmanager "emulator" "platform-tools" "$IMAGE" < /dev/null 2>&1 | tail -5
  [ -d "$ANDROID_HOME/system-images/$(echo "$IMAGE" | cut -d';' -f2)/$(echo "$IMAGE" | cut -d';' -f3)/x86_64" ] && break
  rm -rf "$ANDROID_HOME/.temp"; sleep 10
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
[ $booted = 1 ] || { tail -60 shots/emulator.log; exit 1; }
sleep 20
adb shell wm size; adb shell wm density; adb shell getprop ro.build.version.sdk
timeout 120 adb install -r -g app/build/outputs/apk/debug/*.apk
adb shell cmd package set-home-activity $PKG/.MainActivity || adb shell cmd role add-role-holder android.app.role.HOME $PKG
adb shell settings put global animator_duration_scale 0

# A few tagged songs, so the hub has something to show.
mkdir -p songs
for a in 1 2 3; do for t in 1 2 3 4; do
  ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=$((200*t)):duration=3" -metadata title="song $a$t" \
    -metadata artist="artist $a" -metadata album="album $a" -metadata track=$t "songs/s$a$t.mp3"
done; done
adb shell mkdir -p /sdcard/Music
for f in songs/*.mp3; do adb push "$f" /sdcard/Music/ >/dev/null; done
adb shell content call --uri content://media/ --method scan_volume --arg external_primary || true
for f in songs/*.mp3; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/$(basename $f) >/dev/null; done
adb shell content query --uri content://media/external/audio/media --projection title:album | head
sleep 5

python3 "$HERE/prefs.py" music.preferences_pb "source=s:Files"
setup() { # hand
  adb shell am force-stop $PKG
  python3 "$HERE/prefs.py" settings.preferences_pb "music_only=b:true" "hand=s:$1"
  for f in settings music; do
    adb push $f.preferences_pb /data/local/tmp/ >/dev/null; adb shell chmod 644 /data/local/tmp/$f.preferences_pb
    adb shell "run-as $PKG mkdir -p files/datastore && run-as $PKG cp /data/local/tmp/$f.preferences_pb files/datastore/"
  done
  adb shell input keyevent KEYCODE_HOME; sleep 2
  timeout 30 adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n $PKG/.MainActivity; sleep 5
}
shot() { timeout 30 adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png "shots/$1.png" >/dev/null; }
dump() { timeout 30 adb shell uiautomator dump /data/local/tmp/ui.xml >/dev/null; adb pull /data/local/tmp/ui.xml "shots/$1.xml" >/dev/null; }

for hand in Right Both; do
  setup $hand
  shot "$hand-1-hub"; dump "$hand-hub"
  ARROW=$(python3 "$HERE/find.py" "shots/$hand-hub.xml" "all apps")
  echo "arrow at $ARROW"
  if [ -n "$ARROW" ]; then
    adb shell input swipe $ARROW $ARROW 1500; sleep 1; shot "$hand-2-quick"; dump "$hand-quick"
    adb shell input keyevent KEYCODE_BACK; sleep 1
  fi
  # Albums page, hold the first album.
  T=$(python3 "$HERE/find.py" "shots/$hand-hub.xml" "albums"); [ -n "$T" ] && adb shell input tap $T; sleep 2
  dump "$hand-albums"; shot "$hand-3-albums"
  A=$(python3 "$HERE/find.py" "shots/$hand-albums.xml" "album 1")
  if [ -n "$A" ]; then adb shell input swipe $A $A 1200; sleep 1; shot "$hand-4-album-menu"; adb shell input keyevent KEYCODE_BACK; fi
done

python3 - <<'PY'
import base64, glob, subprocess
for f in sorted(glob.glob("shots/*.png")):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f, "-vf", "scale=360:-1", f + ".small.png"])
    print("BEGIN", f); print(base64.b64encode(open(f + ".small.png", "rb").read()).decode()); print("END", f)
PY
for x in shots/*.xml; do echo "== $x"; grep -o 'text="[^"]*"\|content-desc="[^"]*"\|bounds="[^"]*"' "$x" | paste - - - | head -60; done
timeout 30 adb logcat -d | grep -i -E "duenorth|AndroidRuntime" | tail -60
