#!/usr/bin/env bash
# TEMP: boots a phone emulator with four songs and screenshots now playing.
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
# Make the adb key before the emulator starts: it only trusts a key that exists at boot.
mkdir -p ~/.android; [ -f ~/.android/adbkey ] || adb keygen ~/.android/adbkey; adb kill-server; adb start-server; ls -l ~/.android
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

mkdir -p songs
mk() { ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=300:duration=240" -i "$HERE/c$1.jpg" -map 0 -map 1 -c:v copy -id3v2_version 3 -metadata:s:v title="Album cover" -metadata:s:v comment="Cover (front)" -disposition:v attached_pic -metadata title="$2" -metadata artist="$3" -metadata album="$4" -metadata track=$1 songs/s$1.mp3; }
mk 1 "northern lights" "harbor & pine" "from the road"
mk 2 "paper lanterns" "mira vale" "festival of small things"
mk 3 "the lighthouse keeper's daughter" "june atlas" "coastal radio"
mk 4 "slow harbor" "the low fjords" "evening tides"
adb shell mkdir -p /sdcard/Music
for f in songs/*.mp3; do adb push "$f" /sdcard/Music/ >/dev/null; done
for f in songs/*.mp3; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/$(basename $f) >/dev/null; done
adb shell content call --uri content://media/ --method scan_volume --arg external_primary || true
sleep 6; adb shell content query --uri content://media/external/audio/media --projection title:album | head

python3 "$HERE/prefs.py" music.preferences_pb "source=s:Files"
setup() { # hand
  adb shell am force-stop $PKG
  python3 "$HERE/prefs.py" settings.preferences_pb "music_only=b:true" "active_mode=s:music" "default_mode=s:music" "$@"
  for f in settings music; do
    adb push $f.preferences_pb /data/local/tmp/ >/dev/null; adb shell chmod 644 /data/local/tmp/$f.preferences_pb
    adb shell "run-as $PKG mkdir -p files/datastore && run-as $PKG cp /data/local/tmp/$f.preferences_pb files/datastore/"
  done
  adb shell input keyevent KEYCODE_HOME; sleep 2
  timeout 30 adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n $PKG/.MainActivity; sleep 9
}
shot() { timeout 30 adb shell screencap -p /data/local/tmp/s.png; adb pull /data/local/tmp/s.png "shots/$1.png" >/dev/null; }
dump() { timeout 30 adb shell uiautomator dump /data/local/tmp/ui.xml >/dev/null; adb pull /data/local/tmp/ui.xml "shots/$1.xml" >/dev/null; }

tap() { dump cur; T=$(python3 "$HERE/find.py" shots/cur.xml "$1"); echo "$1 at $T"; [ -n "$T" ] && adb shell input tap $T; sleep ${2:-2}; }
setup "hand=s:Both"; shot 00-hub; dump hub
tap songs 3; shot 01-songs
tap "northern lights" 3; shot 02-mini
at() { adb shell input tap $1 $2; sleep ${3:-2}; }
sleep 3; at 1140 2700 1; adb shell settings put system screen_off_timeout 1800000
steps() { adb shell "input motionevent DOWN $1 $3; input motionevent MOVE $(( ($1*3+$2)/4 )) $3; input motionevent MOVE $(( ($1+$2)/2 )) $3; input motionevent MOVE $2 $3; input motionevent UP $2 $3"; sleep 2; }
half() { adb shell "input motionevent DOWN $1 $3; input motionevent MOVE $(( ($1*3+$2)/4 )) $3; input motionevent MOVE $2 $3"; sleep 1; shot $4; adb shell input motionevent CANCEL $2 $3; sleep 2; }
at 469 2711 4; shot 03-light
setup "hand=s:Both" "theme_mode=s:Dark"
adb shell settings put global animator_duration_scale 6
(timeout 20 adb shell screenrecord --time-limit 7 --size 640x1428 /data/local/tmp/open.mp4) & sleep 2; adb shell input tap 469 2711; wait $!
adb pull /data/local/tmp/open.mp4 shots/open.mp4; ffmpeg -loglevel error -y -i shots/open.mp4 -vf "fps=4,scale=200:-1,tile=9x3" -frames:v 1 shots/04-open.png
adb shell settings put global animator_duration_scale 1; sleep 3
shot 05-player; half 1000 500 700 06-pull-next; half 300 800 700 07-pull-prev
steps 300 900 700; shot 08-back; steps 300 900 700; shot 09-back; steps 1000 400 700; shot 10-next
steps 60 900 1282; shot 11-seek
at 740 1506 3; shot 12-up-next; adb shell input swipe 1000 2200 200 2200 400; sleep 3; shot 13-lyrics
adb shell input swipe 300 2200 1100 2200 400; sleep 2
at 1140 1506 3; shot 14-back-in-hub
setup "hand=s:Right" "theme_mode=s:Dark"; at 811 2393 4; shot 15-right; steps 300 900 700; shot 16-right-next
setup "hand=s:Left" "theme_mode=s:Light"; at 811 2393 4; shot 17-left
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 18-left-hub
python3 - <<'PY'
import base64, glob, subprocess
for f in sorted(glob.glob("shots/*.png")):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f, "-vf", "scale='min(iw,if(gt(iw,1500),1800,420))':-1", "-q:v", "5", f + ".small.jpg"])
    print("BEGIN", f); print(base64.b64encode(open(f + ".small.jpg", "rb").read()).decode()); print("END", f)
PY
for x in shots/*.xml; do echo "== $x"; grep -o 'text="[^"]*"\|content-desc="[^"]*"\|bounds="[^"]*"' "$x" | paste - - - | head -60; done 2>/dev/null | head -5
timeout 30 adb logcat -d | grep -i -E "duenorth|AndroidRuntime" | tail -60

