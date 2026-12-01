#!/usr/bin/env bash
# Device tests of the phone app on slim emulators, split over several emulators that run at the same time.
#
#   ./scripts/device-tests.sh setup            once: creates the test emulator ITP_Test (see below)
#   ./scripts/device-tests.sh run [N] [class]  builds, starts N copies (default 2), runs the tests split over
#                                              them, prints one summary and stops the copies again
#
# ITP_Test is made from the system image of an existing emulator (BASE_AVD, default the first one). Audio,
# cameras, GPS, sensors and the phone line are off, the apps that the tests never use are disabled, the
# animations are off and Play Protect does not scan test installs. `run` starts read-only copies of it, so
# the copies boot from the saved state and change nothing.
#
# Only emulators: `run` stops if a real phone is connected (the tests change and clear the app's settings).
# Needs: ANDROID_HOME (or ANDROID_SDK_ROOT) and the emulator package of the Android SDK.
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$SDK" ] || { echo "Set ANDROID_HOME to the Android SDK folder."; exit 1; }
EXE=""; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) EXE=".exe"; export MSYS_NO_PATHCONV=1 ;; esac
if command -v cygpath >/dev/null 2>&1; then # Git Bash on Windows: this script needs /c/..., Gradle needs C:\...
  SDK="$(cygpath -u "$SDK")"
  export ANDROID_HOME; ANDROID_HOME="$(cygpath -w "$SDK")"
fi
EMULATOR="$SDK/emulator/emulator$EXE"
ADB="$SDK/platform-tools/adb$EXE"
AVD_HOME="${ANDROID_AVD_HOME:-$HOME/.android/avd}"
TEST_AVD="ITP_Test"
FIRST_PORT=5580                       # far from 5554, so a running emulator is not touched
APP_ID="net.rolibrt.itp_notifier.test"
RUNNER="$APP_ID.test/androidx.test.runner.AndroidJUnitRunner"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"     # mobile/
APK="$ROOT/app/build/outputs/apk/instrumented/app-instrumented.apk"
TEST_APK="$ROOT/app/build/outputs/apk/androidTest/instrumented/app-instrumented-androidTest.apk"
LOGS="$ROOT/app/build/outputs/device-tests"
# Hardware the tests do not use, off in the emulator and on its command line
FLAGS=(-no-window -no-audio -no-boot-anim -camera-back none -camera-front none -gpu auto -netfast)
# Apps the tests never open; the SMS app and the dialer stay for manual checks
UNUSED_APPS=(com.android.vending com.google.android.youtube com.google.android.apps.youtube.music
  com.android.chrome com.google.android.apps.maps com.google.android.gm com.google.android.apps.photos
  com.google.android.apps.docs com.google.android.calendar com.google.android.apps.wellbeing
  com.google.android.apps.tachyon com.google.android.videos
  com.google.android.apps.subscriptions.red com.google.android.apps.restore com.google.android.projection.gearhead)

native_path() { if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else echo "$1"; fi; }

port_free() { # port: no emulator on it and nothing listening there
  ! "$ADB" devices | grep -q "^emulator-$1[[:space:]]" && ! (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}

start_emulator() { # port, log, extra emulator arguments...; prints the process id
  local port="$1" log="$2"; shift 2
  "$EMULATOR" -avd "$TEST_AVD" -port "$port" "$@" "${FLAGS[@]}" > "$log" 2>&1 &
  echo $!
}

wait_for_boot() { # serial, process id, log: at most 5 minutes; stops early if the emulator exits
  local serial="$1" pid="$2" log="$3" booted
  for _ in $(seq 1 150); do
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "$serial stopped before it booted:"; tail -5 "$log"; return 1
    fi
    booted=$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '[:space:]' || true)
    [ "$booted" = "1" ] && return 0
    sleep 2
  done
  echo "$serial did not boot in 5 minutes:"; tail -5 "$log"; return 1
}

ready() { # serial: "booted" comes before the package manager answers, most of all with several copies at once
  local serial="$1"
  for _ in $(seq 1 60); do
    "$ADB" -s "$serial" shell pm path android >/dev/null 2>&1 && break
    sleep 2
  done
  "$ADB" -s "$serial" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  "$ADB" -s "$serial" shell wm dismiss-keyguard >/dev/null 2>&1 || true
  sleep 3
}

run_shard() { # index, serial, args...: the shard's output goes to shard-<index>.txt
  local i="$1" serial="$2"; shift 2
  "$ADB" -s "$serial" shell am instrument -w "$@" -e shardIndex "$i" "$RUNNER" > "$LOGS/shard-$i.txt" 2>&1
}

only_emulators() { # a real phone must never get the test app
  local real
  real=$("$ADB" devices | awk 'NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1}')
  [ -z "$real" ] || { echo "A real device is connected ($real). Disconnect it first: the tests clear the app's settings."; exit 1; }
}

setup() {
  local base="${BASE_AVD:-$(ls "$AVD_HOME" | sed -n 's/\.ini$//p' | grep -v "^$TEST_AVD$" | head -1)}"
  [ -n "$base" ] || { echo "No emulator to copy the system image from. Create one in Android Studio first."; exit 1; }
  local base_dir; base_dir=$(sed -n 's/^path=//p' "$AVD_HOME/$base.ini" | tr -d '\r')
  [ -n "$base_dir" ] || { echo "Cannot read $AVD_HOME/$base.ini"; exit 1; }
  local base_config; base_config="$(cd "$AVD_HOME" && pwd)/$(basename "${base_dir//\\//}")/config.ini"
  local dir="$AVD_HOME/$TEST_AVD.avd"
  echo "Creating $TEST_AVD from the system image of $base"
  rm -rf "$dir"; mkdir -p "$dir"
  grep -E '^(image\.sysdir\.1|tag\.id|tag\.ids|abi\.type|hw\.cpu\.arch|hw\.lcd\.(width|height|density)|hw\.device\.name|PlayStore\.enabled) *=' "$base_config" > "$dir/config.ini"
  cat >> "$dir/config.ini" <<EOF
AvdId=$TEST_AVD
avd.ini.displayname=ITP test emulator
hw.cpu.ncore=2
hw.ramSize=2048
disk.dataPartition.size=4G
hw.audioInput=no
hw.audioOutput=no
hw.camera.back=none
hw.camera.front=none
hw.gps=no
hw.gsmModem=no
hw.sensors.orientation=no
hw.sensors.proximity=no
hw.accelerometer=no
hw.gyroscope=no
hw.sensors.light=no
hw.sensors.pressure=no
hw.sensors.humidity=no
hw.sensors.magnetic_field=no
hw.keyboard=yes
hw.gpu.enabled=yes
hw.gpu.mode=auto
fastboot.forceFastBoot=yes
EOF
  printf 'avd.ini.encoding=UTF-8\npath=%s\npath.rel=avd/%s.avd\ntarget=%s\n' "$(native_path "$dir")" "$TEST_AVD" \
    "$(sed -n 's/^target=//p' "$AVD_HOME/$base.ini" | tr -d '\r')" > "$AVD_HOME/$TEST_AVD.ini"

  local serial="emulator-$FIRST_PORT" log pid
  log="$(mktemp)"
  pid=$(start_emulator "$FIRST_PORT" "$log" -wipe-data)
  wait_for_boot "$serial" "$pid" "$log"
  for app in "${UNUSED_APPS[@]}"; do
    "$ADB" -s "$serial" shell pm disable-user --user 0 "$app" >/dev/null 2>&1 && echo "  disabled $app" || true
  done
  for key in window_animation_scale transition_animation_scale animator_duration_scale; do
    "$ADB" -s "$serial" shell settings put global "$key" 0
  done
  "$ADB" -s "$serial" shell settings put global package_verifier_enable 0
  "$ADB" -s "$serial" shell settings put global verifier_verify_adb_installs 0
  "$ADB" -s "$serial" shell settings put global stay_on_while_plugged_in 7
  # No "isn't responding" or "keeps stopping" dialog takes the focus from the app under test
  "$ADB" -s "$serial" shell settings put global hide_error_dialogs 1
  "$ADB" -s "$serial" shell settings put secure anr_show_background 0
  "$ADB" -s "$serial" emu avd snapshot save default_boot >/dev/null
  "$ADB" -s "$serial" emu kill >/dev/null || true
  for _ in $(seq 1 60); do kill -0 "$pid" 2>/dev/null || break; sleep 1; done # gone before the next run starts
  echo "$TEST_AVD is ready. Run: ./scripts/device-tests.sh run"
}

run() {
  local shards="${1:-2}" class="${2:-}"
  [ -f "$AVD_HOME/$TEST_AVD.ini" ] || { echo "Run './scripts/device-tests.sh setup' first."; exit 1; }
  only_emulators
  (cd "$ROOT" && ./gradlew -q :app:assembleInstrumented :app:assembleInstrumentedAndroidTest)
  mkdir -p "$LOGS"; rm -f "$LOGS"/shard-*.txt "$LOGS"/emulator-*.log "$LOGS"/crash-*.txt
  local serials=() pids=() i port=$FIRST_PORT
  for ((i = 0; i < shards; i++)); do
    while ! port_free "$port" || ! port_free $((port + 1)); do port=$((port + 2)); done
    pids+=("$(start_emulator "$port" "$LOGS/emulator-$port.log" -read-only)")
    serials+=("emulator-$port")
    port=$((port + 2))
  done
  trap 'for s in "${serials[@]}"; do "$ADB" -s "$s" emu kill >/dev/null 2>&1 || true; done; sleep 2; kill "${pids[@]}" 2>/dev/null || true' EXIT
  for ((i = 0; i < shards; i++)); do
    wait_for_boot "${serials[$i]}" "${pids[$i]}" "$LOGS/emulator-${serials[$i]#emulator-}.log"
    ready "${serials[$i]}"
  done
  only_emulators
  for s in "${serials[@]}"; do
    "$ADB" -s "$s" install -r -t "$(native_path "$APK")" >/dev/null
    "$ADB" -s "$s" install -r -t "$(native_path "$TEST_APK")" >/dev/null
  done
  local args=(-e numShards "$shards")
  [ -n "$class" ] && args+=(-e class "$class")
  local runs=()
  for ((i = 0; i < shards; i++)); do
    run_shard "$i" "${serials[$i]}" "${args[@]}" &
    runs+=($!)
  done
  for r in "${runs[@]}"; do wait "$r" || true; done
  for ((i = 0; i < shards; i++)); do
    # A shard whose process crashed before its first test: keep the crash log and try it once more
    if grep -q 'Process crashed' "$LOGS/shard-$i.txt" && ! grep -qE '^(OK|Tests run)' "$LOGS/shard-$i.txt"; then
      "$ADB" -s "${serials[$i]}" logcat -d -b crash > "$LOGS/crash-$i.txt" 2>&1 || true
      echo "shard $i crashed before its first test (crash-$i.txt); trying it once more"
      sleep 5
      run_shard "$i" "${serials[$i]}" "${args[@]}" || true
    fi
  done
  local failed=0 total=0 n run_count fail_count
  local retry=()  # "Class#method" of every failed test
  for ((i = 0; i < shards; i++)); do
    local log="$LOGS/shard-$i.txt"
    if n=$(grep -oE '^OK \(([0-9]+) tests?\)' "$log" | grep -oE '[0-9]+'); then
      echo "shard $i (${serials[$i]}): $n passed"; total=$((total + n))
    elif run_count=$(grep -oE '^Tests run: [0-9]+' "$log" | grep -oE '[0-9]+'); then
      fail_count=$(grep -oE 'Failures: [0-9]+' "$log" | grep -oE '[0-9]+' | tail -1)
      echo "shard $i (${serials[$i]}): $((run_count - fail_count)) passed, $fail_count failed"
      total=$((total + run_count - fail_count))
      while read -r name; do retry+=("$name"); done < <(sed -nE 's/^[0-9]+\) ([A-Za-z0-9_]+)\(([A-Za-z0-9_.$]+)\)$/\2#\1/p' "$log")
    else
      failed=1
      echo "shard $i (${serials[$i]}): FAILED"; grep -E '^(INSTRUMENTATION_RESULT|Process crashed)' "$log" | head -5
    fi
  done
  # A failed test runs once more, alone on one emulator: a test that passes then depends on the order
  # or the load of a split run (flaky), not on the app. Both counts are in the summary.
  local flaky=0 t
  for t in "${retry[@]}"; do
    if "$ADB" -s "${serials[0]}" shell am instrument -w -e class "$t" "$RUNNER" > "$LOGS/retry.txt" 2>&1 \
        && grep -qE '^OK \(1 test\)' "$LOGS/retry.txt"; then
      echo "  flaky, passed alone: $t"; flaky=$((flaky + 1)); total=$((total + 1))
    else
      echo "  FAILED again alone: $t"; failed=1
    fi
  done
  echo "Logs: $LOGS"
  if [ "$failed" = 0 ]; then
    echo "All $total device tests passed on $shards emulators$([ "$flaky" -gt 0 ] && echo " ($flaky only when run alone)")."
  else
    echo "Some device tests failed."; exit 1
  fi
}

case "${1:-}" in
  setup) setup ;;
  run) shift; run "$@" ;;
  *) sed -n '2,15p' "$0"; exit 1 ;;
esac
