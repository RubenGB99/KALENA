#!/usr/bin/env bash
# Boots an Android emulator, runs the instrumented end-to-end test and collects logs and
# screenshots into ./e2e-out. Everything is written to files so CI can publish it.
set -uo pipefail

API="${E2E_API:-33}"
IMAGE="system-images;android-${API};default;x86_64"
OUT="$PWD/e2e-out"
mkdir -p "$OUT/shots"
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
SDKMANAGER="$SDK/cmdline-tools/latest/bin/sdkmanager"
AVDMANAGER="$SDK/cmdline-tools/latest/bin/avdmanager"
export PATH="$SDK/platform-tools:$SDK/emulator:$PATH"
# avdmanager and the emulator must look for AVDs in the same place.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"

# GitHub runners are short of disk: remove toolchains the test does not need.
sudo rm -rf /usr/share/dotnet /opt/ghc /usr/local/.ghcup /usr/local/share/boost "$SDK/ndk" /usr/local/lib/android/sdk/ndk 2>/dev/null || true

{
  echo "== diagnostics"
  ls -l /dev/kvm || echo "no /dev/kvm"
  nproc; free -m; df -h . | tail -1
} > "$OUT/diag.txt" 2>&1

echo "Installing $IMAGE" | tee -a "$OUT/diag.txt"
yes | "$SDKMANAGER" --install "emulator" "platform-tools" "$IMAGE" > "$OUT/sdkmanager.log" 2>&1 || true
echo "no" | "$AVDMANAGER" create avd -n e2e -k "$IMAGE" -d pixel_6 --force >> "$OUT/diag.txt" 2>&1
CFG="$ANDROID_AVD_HOME/e2e.avd/config.ini"
sed -i -e '/^hw.ramSize/d' -e '/^hw.cpu.ncore/d' -e '/^disk.dataPartition.size/d' -e '/^hw.keyboard/d' "$CFG"
printf 'hw.ramSize=3072\nhw.cpu.ncore=2\ndisk.dataPartition.size=3G\nhw.keyboard=yes\n' >> "$CFG"

emulator -avd e2e -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim -camera-back none \
  -camera-front none -accel on -no-metrics > "$OUT/emulator.log" 2>&1 &
EMU_PID=$!

echo "Waiting for boot…" | tee -a "$OUT/diag.txt"
BOOTED=0
for i in $(seq 1 240); do
  if ! kill -0 $EMU_PID 2>/dev/null; then echo "emulator process exited" | tee -a "$OUT/diag.txt"; break; fi
  if [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then BOOTED=1; break; fi
  sleep 5
done
df -h . | tail -1 >> "$OUT/diag.txt"
echo "booted=$BOOTED after ~$((i * 5)) s" | tee -a "$OUT/diag.txt"
if [ "$BOOTED" != 1 ]; then
  # Without a device «adb logcat» waits for one forever (it held a job for 71 min).
  timeout 20 adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  echo "== emulator.log (end)"; tail -40 "$OUT/emulator.log" || true
  exit 1
fi
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82 || true

# E2E_MINIFIED=true tests the R8-shrunk build (like the published APK); E2E_CLASS runs one class.
TASK=:app:connectedDebugAndroidTest
EXTRA=()
if [ "${E2E_MINIFIED:-false}" = "true" ]; then TASK=:app:connectedMinifiedAndroidTest; EXTRA+=(-Pe2eMinified); fi
if [ -n "${E2E_CLASS:-}" ]; then EXTRA+=("-Pandroid.testInstrumentationRunnerArguments.class=$E2E_CLASS"); fi
./gradlew "$TASK" "${EXTRA[@]}" \
  -Pandroid.testInstrumentationRunnerArguments.jellyfinLan=http://10.0.2.2:8098 \
  -Pandroid.testInstrumentationRunnerArguments.jellyfinWan=http://10.0.2.2:8096 > "$OUT/e2e.log" 2>&1
STATUS=$?

for f in $(adb shell ls /data/local/tmp 2>/dev/null | tr -d '\r' | grep '^sonora_'); do
  adb pull "/data/local/tmp/$f" "$OUT/shots/" > /dev/null 2>&1 || true
done
adb logcat -d '*:W' > "$OUT/logcat.txt" 2>&1 || true
adb logcat -d '*:I' > "$OUT/logcat-info.txt" 2>&1 || true
adb logcat -d -s SonoraE2E > "$OUT/e2e-steps.txt" 2>&1 || true
cp -r app/build/outputs/androidTest-results "$OUT/" 2>/dev/null || true
adb emu kill > /dev/null 2>&1 || true
exit $STATUS
