#!/usr/bin/env bash
# Boots the Android Automotive OS emulator, loads a small music library into
# Due North, opens the car's media app on Due North and screenshots each
# screen into shots/. Steps after boot are best effort: a missing button
# leaves a note in the log and the next screen is still tried.
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
PKG=app.duenorth.launcher
SERVICE=$PKG/$PKG.data.music.playback.PlaybackService
mkdir -p shots
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"

# ── Emulator ────────────────────────────────────────────────────────────────
LIST=$(sdkmanager --list 2>/dev/null)
echo "$LIST" | grep -i automotive | sort -u
# The documented stable car image with the templated media app; else the newest.
IMAGE=$(echo "$LIST" | grep -oE 'system-images;android-35-ext15;android-automotive;x86_64' | head -1)
[ -n "$IMAGE" ] || IMAGE=$(echo "$LIST" | grep -oE 'system-images;android-3[5-9][^;]*;android-automotive;x86_64' | sort -u | tail -1)
echo "image: $IMAGE"
[ -n "$IMAGE" ] || { sdkmanager --list 2>/dev/null | grep -i automotive; exit 1; }
yes | sdkmanager --licenses >/dev/null
sdkmanager "emulator" "platform-tools" "$IMAGE" >/dev/null
DEVICE=$(avdmanager list device -c | grep -i automotive | grep -i 1408 | head -1)
[ -n "$DEVICE" ] || DEVICE=$(avdmanager list device -c | grep -i automotive | head -1)
echo "device: $DEVICE"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n car -k "$IMAGE" -d "$DEVICE" --force -p "$ANDROID_AVD_HOME/car.avd"
ls -la "$ANDROID_AVD_HOME"; emulator -list-avds
ls -l /dev/kvm; emulator -accel-check
emulator -avd car -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 > shots/emulator.log 2>&1 &
booted=0
for i in $(seq 1 120); do
  [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && booted=1 && break
  sleep 5
done
echo "booted: $booted"; tail -40 shots/emulator.log
[ $booted = 1 ] || exit 1
sleep 30 # let the car UI settle
# Root, so files can be copied into the driver's (user 10's) storage.
adb root; sleep 5; adb wait-for-device
U=$(adb shell am get-current-user | tr -d '\r')
echo "user: $U"

shot() { sleep "${2:-3}"; adb shell screencap -p /data/local/tmp/s.png 2>/dev/null; adb pull /data/local/tmp/s.png "shots/$1.png" >/dev/null; python3 "$HERE/ui.py" dump "shots/$1.xml" > "shots/$1.txt"; echo "shot: $1"; }
tap() { local t="$1"; shift; python3 "$HERE/ui.py" tap "$t" optional=1 "$@"; }
LIST="max_y=520 scrolls=3"   # rows in the browse list (above the mini player)

# ── App and music ───────────────────────────────────────────────────────────
adb install -r -g app/build/outputs/apk/debug/*.apk
adb shell pm grant --user "$U" $PKG android.permission.READ_MEDIA_AUDIO
# The driver's storage is only reachable through its backing folder, as root.
adb shell mkdir -p /data/local/tmp/music
for f in music/*.mp3; do adb push "$f" /data/local/tmp/music/ >/dev/null; done
adb shell "mkdir -p /data/media/$U/Music && cp /data/local/tmp/music/*.mp3 /data/media/$U/Music/ && chown -R media_rw:media_rw /data/media/$U/Music && restorecon -R /data/media/$U/Music; ls -l /data/media/$U/Music"
timeout 60 adb shell content call --user "$U" --uri content://media/ --method scan_volume --arg external_primary || true
for f in music/*.mp3; do adb shell am broadcast --user "$U" -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///storage/emulated/$U/Music/$(basename "$f")" >/dev/null; done
sleep 10
adb shell content query --user "$U" --uri content://media/external/audio/media --projection _id:title | tee shots/songs.txt
id_of() { grep -m1 "title=$1\$" shots/songs.txt | sed -E 's/.*_id=([0-9]+),.*/\1/'; }
uri() { echo "content://media/external/audio/media/$(id_of "$1")"; }

# Music source = "files" (a DataStore protobuf: {"source": "Files"}).
printf '\x0a\x11\x0a\x06source\x12\x07\x2a\x05Files' > music.preferences_pb
now=$(date +%s)
cat > playlists.json <<JSON
[{"id":"p1","name":"sunday drive","songIds":["$(uri 'Road Trip')","$(uri 'Salt Air')","$(uri 'Glass Weather')","$(uri 'Long Way Home')","$(uri 'Neon Diner')"],"createdAtSec":$now},
 {"id":"p2","name":"focus","songIds":["$(uri 'Field Notes')","$(uri 'Static Bloom')","$(uri 'Breakwater')"],"createdAtSec":$now}]
JSON
cat > play-history.json <<JSON
{"$(uri 'Salt Air')":{"count":9,"lastPlayedSec":$((now-600))},"$(uri 'Glass Weather')":{"count":6,"lastPlayedSec":$((now-3600))},"$(uri 'Mile Marker')":{"count":3,"lastPlayedSec":$((now-7200))}}
JSON
cat playlists.json play-history.json
adb shell am force-stop $PKG
for f in music.preferences_pb playlists.json play-history.json; do adb push "$f" /data/local/tmp/ >/dev/null; adb shell chmod 644 /data/local/tmp/$f; done
RUNAS="run-as $PKG --user $U"
adb shell "$RUNAS mkdir -p files/datastore files/music"
adb shell "$RUNAS cp /data/local/tmp/music.preferences_pb files/datastore/"
adb shell "$RUNAS cp /data/local/tmp/playlists.json files/music/"
adb shell "$RUNAS cp /data/local/tmp/play-history.json files/music/"
adb shell "$RUNAS ls -R files"

# ── Car screens ─────────────────────────────────────────────────────────────
adb shell am start --user "$U" -a android.car.intent.action.MEDIA_TEMPLATE --es android.car.intent.extra.MEDIA_COMPONENT "$SERVICE"
shot 01-recent 15
tap "albums" max_y=200;    shot 02-albums
tap "artists" max_y=200;   shot 03-artists
tap "playlists" max_y=200; shot 04-playlists
adb shell input swipe 700 480 700 220 400; shot 04b-playlists-scrolled 2
tap "sunday drive" $LIST;  shot 05-playlist-open
tap "salt air" $LIST;      shot 06-playing-in-list 6
# The mini player sits under the list; tap its left side (the song, not
# its play button) to open now playing.
adb shell input tap 350 610; shot 07-now-playing 4
# Shuffle and repeat are the outer buttons on now playing (no labels to find).
adb shell dumpsys media_session | grep -A 25 -i "duenorth" | head -60
python3 - <<'PY'
import xml.etree.ElementTree as ET
for n in ET.parse("shots/07-now-playing.xml").iter("node"):
    if n.get("clickable") == "true":
        print("  button", n.get("resource-id"), n.get("content-desc"), "enabled=" + n.get("enabled"), n.get("bounds"))
PY
adb shell input tap 240 620; sleep 2; adb shell input tap 1166 620; shot 08-shuffle-and-repeat-on 3
adb shell dumpsys media_session | grep -i -E "shuffle|repeat|custom" | head -20
adb shell input tap 1290 124; shot 09-queue 3
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2
tap "search" max_y=200
sleep 2; adb shell input text harbor; adb shell input keyevent KEYCODE_ENTER
shot 10-search 5
adb logcat -d > shots/logcat.txt
# Artifacts can't be downloaded where these are reviewed, so print each
# screenshot (shrunk to half size) into the log as base64 between markers.
for f in shots/*.txt; do echo "── $f"; head -60 "$f"; done
for f in shots/*.png; do
  python3 - "$f" <<'PY'
import base64, subprocess, sys
path = sys.argv[1]
small = path.replace(".png", ".small.png")
subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", path, "-vf", "scale=iw/2:-1", small], check=False)
try:
    data = open(small, "rb").read()
except FileNotFoundError:
    data = open(path, "rb").read()
print(f"=====BEGIN {path}=====")
print(base64.b64encode(data).decode())
print(f"=====END {path}=====")
PY
done
grep -A 20 "FATAL EXCEPTION" shots/logcat.txt || echo "no crashes"
exit 0
