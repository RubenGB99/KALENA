#!/usr/bin/env bash
# Measures Kalena's opening animation on an emulator, cold, many times: the version on main
# (baseline) against this branch (candidate). Signs in once to the test Jellyfin (started by the
# workflow), then for each build opens the app from scratch (reinstalled each time, as after an
# update) and reads what IntroTrace logs: how long the moving part took on the wall clock (1700 ms
# when nothing stops it), the longest gap between two frames and how many passed 50 ms.
# Only numbers are written (no library data); everything goes to ./probe-out.
set -uo pipefail

API="${E2E_API:-33}"
IMAGE="system-images;android-${API};default;x86_64"
OUT="$PWD/probe-out"
mkdir -p "$OUT/raw"
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
export PATH="$SDK/platform-tools:$SDK/emulator:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
PKG=com.rubengb.sonora.debug
RUNS="${PROBE_RUNS:-4}"
TRACES="${PROBE_TRACES:-3}"
BACK_TRACES="${PROBE_BACK_TRACES:-0}"
RECORDS="${PROBE_RECORDS:-0}"
PLAYER_RECORDS="${PROBE_PLAYER_RECORDS:-0}"

sudo rm -rf /usr/share/dotnet /opt/ghc /usr/local/.ghcup /usr/local/share/boost "$SDK/ndk" /usr/local/lib/android/sdk/ndk 2>/dev/null || true

# Both builds first (the emulator is started afterwards, so they do not compete for the CPU).
./gradlew -q :app:assembleDebug :app:assembleDebugAndroidTest > "$OUT/build-candidate.log" 2>&1 || { echo "candidate build failed"; exit 1; }
cp app/build/outputs/apk/debug/*.apk "$OUT/candidate.apk"
cp app/build/outputs/apk/androidTest/debug/*.apk "$OUT/test.apk"
git fetch -q --depth=1 origin main && git worktree add -q ../baseline FETCH_HEAD
# The same measuring lines in the baseline (only numbers, test builds only).
B=../baseline/app/src/main/java/com/rubengb/kalena/ui/components
cp app/src/main/java/com/rubengb/kalena/ui/components/IntroTrace.kt "$B/"
if ! grep -q IntroTrace "$B/StartIntro.kt"; then
  sed -i -e 's/^            var readyFrames = 0$/            var readyFrames = 0\n            IntroTrace.begin()/' \
    -e 's/^                val frame = withFrameMillis { it }$/                val frame = withFrameMillis { it }\n                IntroTrace.frame(frame)/' \
    -e 's/^        StartIntroState.finish()$/        IntroTrace.end()\n        StartIntroState.finish()/' "$B/StartIntro.kt"
fi
grep -c IntroTrace "$B/StartIntro.kt" > "$OUT/baseline-trace-lines.txt"
(cd ../baseline && ./gradlew -q :app:assembleDebug > "$OUT/build-baseline.log" 2>&1) || { echo "baseline build failed"; exit 1; }
cp ../baseline/app/build/outputs/apk/debug/*.apk "$OUT/baseline.apk"
./gradlew --stop > /dev/null 2>&1 || true

yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --install "emulator" "platform-tools" "$IMAGE" > "$OUT/sdkmanager.log" 2>&1 || true
echo "no" | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd -n probe -k "$IMAGE" -d pixel_6 --force > /dev/null 2>&1
CFG="$ANDROID_AVD_HOME/probe.avd/config.ini"
sed -i -e '/^hw.ramSize/d' -e '/^hw.cpu.ncore/d' -e '/^disk.dataPartition.size/d' "$CFG"
# A small screen: the emulator draws in software, and at a phone's full size it managed only
# ~9 frames a second (every frame «slow»); small, it keeps up and a real stop stands out.
sed -i -e '/^hw.lcd.width/d' -e '/^hw.lcd.height/d' -e '/^hw.lcd.density/d' "$CFG"
printf 'hw.ramSize=3072\nhw.cpu.ncore=2\ndisk.dataPartition.size=3G\nhw.lcd.width=360\nhw.lcd.height=760\nhw.lcd.density=160\n' >> "$CFG"
emulator -avd probe -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim -camera-back none \
  -camera-front none -accel on -no-metrics > "$OUT/emulator.log" 2>&1 &
for i in $(seq 1 240); do
  [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 5
done
echo "booted after ~$((i * 5)) s" > "$OUT/diag.txt"
adb shell input keyevent 82 || true
sleep 20

# Signed in once, with the candidate (the app's data stays across the reinstalls below).
adb install -r "$OUT/candidate.apk" >> "$OUT/diag.txt" 2>&1
adb install -r "$OUT/test.apk" >> "$OUT/diag.txt" 2>&1
adb shell am instrument -w -e class com.rubengb.kalena.StartupLoginTest \
  -e jellyfinLan http://10.0.2.2:8098 -e jellyfinWan http://10.0.2.2:8096 -e play "$([ "$PLAYER_RECORDS" -gt 0 ] && echo true || echo false)" \
  "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$OUT/login.txt" 2>&1
grep -q "OK (1 test)" "$OUT/login.txt" || { echo "sign-in failed"; adb logcat -d '*:W' > "$OUT/logcat-login.txt"; exit 1; }

measure() {
  local label=$1 run=$2
  adb shell am force-stop $PKG
  sleep 3
  adb logcat -c
  adb shell am start -W -n "$PKG/com.rubengb.kalena.MainActivity" > "$OUT/raw/$label-$run-start.txt" 2>&1
  sleep 12
  { grep -E "TotalTime" "$OUT/raw/$label-$run-start.txt"; adb logcat -d -s KalenaIntro:I | grep -o "moving=.*"; } > "$OUT/raw/$label-$run.txt"
  # Why a launch logged nothing (another screen, an error…): its warnings, kept apart.
  grep -q moving= "$OUT/raw/$label-$run.txt" || adb logcat -d '*:W' | grep -iE "sonora|kalena|AndroidRuntime" | tail -40 > "$OUT/raw/$label-$run-why.txt"
}

# A real server is not next to the phone: its answers take a while (here 120 ms each way), so
# Inicio's fresh read arrives during the animation, as at home.
sudo tc qdisc add dev lo root netem delay 120ms >> "$OUT/diag.txt" 2>&1 || echo "no netem" >> "$OUT/diag.txt"

# Alternated, so warming up (the system compiling the app as it runs) favours neither.
for run in $(seq 1 "$RUNS"); do
  for label in baseline candidate; do
    adb install -r "$OUT/$label.apk" > /dev/null 2>&1
    measure $label $run
  done
done
# The candidate again, now with a system trace (Perfetto) of each cold start: what the app's
# threads do during each long gap between two frames of the animation.
for run in $(seq 1 "$TRACES"); do
  adb install -r "$OUT/candidate.apk" > /dev/null 2>&1
  adb shell am force-stop $PKG
  sleep 3
  adb shell rm -f /data/misc/perfetto-traces/kalena.pftrace
  adb logcat -c
  adb shell perfetto -o /data/misc/perfetto-traces/kalena.pftrace -t 12s -b 64mb \
    sched freq idle gfx view am wm dalvik binder_driver input res ss -a $PKG > "$OUT/raw/perfetto-$run.log" 2>&1 &
  TRACER=$!
  sleep 2
  adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" > /dev/null 2>&1
  wait $TRACER
  adb pull /data/misc/perfetto-traces/kalena.pftrace "$OUT/raw/trace-$run.pftrace" > /dev/null 2>&1
  adb logcat -d -s KalenaIntro:I | grep -o "moving=.*" > "$OUT/raw/trace-$run.txt"
done

# Screen recordings of the candidate's cold start (to look at the animation frame by frame).
for run in $(seq 1 "$RECORDS"); do
  adb install -r "$OUT/candidate.apk" > /dev/null 2>&1
  adb shell am force-stop $PKG
  sleep 3
  adb shell rm -f /sdcard/intro.mp4
  adb shell screenrecord --time-limit 7 /sdcard/intro.mp4 > /dev/null 2>&1 &
  REC=$!
  sleep 1
  adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" > /dev/null 2>&1
  wait $REC
  sleep 2
  adb pull /sdcard/intro.mp4 "$OUT/raw/intro-$run.mp4" > /dev/null 2>&1
done

# The player opened and closed (button, then a swipe down), recorded to look at frame by frame.
for run in $(seq 1 "$PLAYER_RECORDS"); do
  adb shell am force-stop $PKG
  sleep 3
  adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" > /dev/null 2>&1
  sleep 12
  adb shell rm -f /sdcard/player.mp4
  adb shell screenrecord --time-limit 22 /sdcard/player.mp4 > /dev/null 2>&1 &
  REC=$!
  sleep 1
  adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" --ez sonora.open_player true > /dev/null 2>&1
  sleep 3
  adb shell input keyevent 4
  sleep 3
  adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" --ez sonora.open_player true > /dev/null 2>&1
  sleep 3
  adb shell input swipe 180 200 180 700 1500
  wait $REC
  sleep 2
  adb pull /sdcard/player.mp4 "$OUT/raw/player-$run.mp4" > /dev/null 2>&1
done

# Opening an album and going back (Rubén, 22-oct: going back froze for a moment), traced.
if [ "$BACK_TRACES" -gt 0 ]; then
  AUTH='MediaBrowser Client="probe", Device="ci", DeviceId="kalena-probe", Version="1.0"'
  TOKEN=$(curl -s -X POST "http://localhost:8096/Users/AuthenticateByName" -H "Content-Type: application/json" \
    -H "Authorization: $AUTH" -d '{"Username":"tester","Pw":"sonora-e2e"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["AccessToken"])')
  ALBUM=$(curl -s "http://localhost:8096/Items?IncludeItemTypes=MusicAlbum&Recursive=true&Limit=1" -H "X-Emby-Token: $TOKEN" \
    | python3 -c 'import sys,json;print(json.load(sys.stdin)["Items"][0]["Id"])')
  adb install -r "$OUT/candidate.apk" > /dev/null 2>&1
  for run in $(seq 1 "$BACK_TRACES"); do
    adb shell am force-stop $PKG
    sleep 3
    adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" > /dev/null 2>&1
    sleep 12
    adb shell rm -f /data/misc/perfetto-traces/back.pftrace
    adb shell perfetto -o /data/misc/perfetto-traces/back.pftrace -t 9s -b 64mb \
      sched gfx view am wm dalvik input res -a $PKG > "$OUT/raw/perfetto-back-$run.log" 2>&1 &
    TRACER=$!
    sleep 1
    adb shell am start -n "$PKG/com.rubengb.kalena.MainActivity" --es kalena.open_kind album --es kalena.open_id "$ALBUM" > /dev/null 2>&1
    sleep 3
    adb shell input keyevent 4
    wait $TRACER
    adb pull /data/misc/perfetto-traces/back.pftrace "$OUT/raw/back-$run.pftrace" > /dev/null 2>&1
  done
fi

sudo tc qdisc del dev lo root >> "$OUT/diag.txt" 2>&1 || true
adb emu kill > /dev/null 2>&1 || true

for f in "$OUT"/raw/*-[0-9]*.txt; do case "$f" in *-start.txt) ;; *) echo "$(basename "$f" .txt): $(tr '\n' ' ' < "$f")";; esac; done | sort -V > "$OUT/summary.txt"
pip install -q perfetto > "$OUT/pip.log" 2>&1
python3 e2e/startup-trace-report.py "$OUT/raw" > "$OUT/traces.txt" 2>&1
python3 e2e/back-trace-report.py "$OUT/raw" > "$OUT/back.txt" 2>&1
cat "$OUT/summary.txt" "$OUT/traces.txt" "$OUT/back.txt"
