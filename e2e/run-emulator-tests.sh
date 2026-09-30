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

{
  echo "== diagnostics"
  ls -l /dev/kvm || echo "no /dev/kvm"
  nproc; free -m; df -h . | tail -1
} > "$OUT/diag.txt" 2>&1

echo "Installing $IMAGE" | tee -a "$OUT/diag.txt"
yes | "$SDKMANAGER" --install "emulator" "platform-tools" "$IMAGE" > "$OUT/sdkmanager.log" 2>&1 || true
echo "no" | "$AVDMANAGER" create avd -n e2e -k "$IMAGE" -d pixel_6 --force >> "$OUT/diag.txt" 2>&1
printf 'hw.ramSize=4096\nhw.cpu.ncore=4\ndisk.dataPartition.size=6G\nhw.keyboard=yes\n' >> "$ANDROID_AVD_HOME/e2e.avd/config.ini"

emulator -avd e2e -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim -camera-back none \
  -camera-front none -accel on > "$OUT/emulator.log" 2>&1 &
EMU_PID=$!

echo "Waiting for boot…" | tee -a "$OUT/diag.txt"
timeout 900 adb wait-for-device || echo "wait-for-device timed out" | tee -a "$OUT/diag.txt"
BOOTED=0
for i in $(seq 1 180); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then BOOTED=1; break; fi
  if ! kill -0 $EMU_PID 2>/dev/null; then echo "emulator process exited" | tee -a "$OUT/diag.txt"; break; fi
  sleep 5
done
echo "booted=$BOOTED after ~$((i * 5)) s" | tee -a "$OUT/diag.txt"
if [ "$BOOTED" != 1 ]; then
  adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  exit 1
fi
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82 || true

./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.jellyfinLan=http://10.0.2.2:8098 \
  -Pandroid.testInstrumentationRunnerArguments.jellyfinWan=http://10.0.2.2:8096 > "$OUT/e2e.log" 2>&1
STATUS=$?

for f in $(adb shell ls /data/local/tmp 2>/dev/null | tr -d '\r' | grep '^sonora_'); do
  adb pull "/data/local/tmp/$f" "$OUT/shots/" > /dev/null 2>&1 || true
done
adb logcat -d '*:W' > "$OUT/logcat.txt" 2>&1 || true
adb logcat -d -s SonoraE2E > "$OUT/e2e-steps.txt" 2>&1 || true
cp -r app/build/outputs/androidTest-results "$OUT/" 2>/dev/null || true
adb emu kill > /dev/null 2>&1 || true
exit $STATUS
