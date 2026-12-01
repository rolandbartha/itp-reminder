#!/usr/bin/env bash
# Device tests of the phone app on slim emulators, split over several emulators that run at the same time.
#
#   ./scripts/device-tests.sh setup            once: creates the test emulator ITP_Test (see below)
#   ./scripts/device-tests.sh run [N] [class]  builds, starts N copies (default 2), runs the tests split over
#                                              them, prints one summary and stops the copies again
#
# ITP_Test is made from the system image of an existing emulator (BASE_AVD, default the first one). Audio,
# cameras, GPS, sensors and the phone line are off, the apps that the tests never use are disabled, the
# animations are off, Play Protect does not scan test installs, and no "isn't responding" dialog takes the
# focus. `run` starts read-only copies of it, so the copies boot from the saved state and change nothing.
#
# Only emulators: every adb call names an emulator serial, and `run` stops if a real phone is connected
# (the tests change and clear the app's settings).
# Needs: ANDROID_HOME (or ANDROID_SDK_ROOT) and the emulator package of the Android SDK.
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$SDK" ] || { echo "Set ANDROID_HOME to the Android SDK folder."; exit 1; }
EXE=""; WINDOWS=false
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) EXE=".exe"; WINDOWS=true; export MSYS_NO_PATHCONV=1 ;; esac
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
SHARD_TIMEOUT="${SHARD_TIMEOUT:-1800}"       # seconds for one shard or one retry (when `timeout` exists)
# Hardware the tests do not use, off in the emulator and on its command line
FLAGS=(-no-window -no-audio -no-boot-anim -camera-back none -camera-front none -gpu auto -netfast)
# Apps the tests never open; the SMS app and the dialer stay for manual checks
UNUSED_APPS=(com.android.vending com.google.android.youtube com.google.android.apps.youtube.music
  com.android.chrome com.google.android.apps.maps com.google.android.gm com.google.android.apps.photos
  com.google.android.apps.docs com.google.android.calendar com.google.android.apps.wellbeing
  com.google.android.apps.tachyon com.google.android.videos
  com.google.android.apps.subscriptions.red com.google.android.apps.restore com.google.android.projection.gearhead)

# The emulators this run started; stopped on every exit (success, failure, Ctrl-C)
SERIALS=()
PIDS=()

native_path() { if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else echo "$1"; fi; }
unix_path() { if command -v cygpath >/dev/null 2>&1; then cygpath -u "$1"; else echo "$1"; fi; }

limit() { # seconds, command...: with a time limit when `timeout` exists (stock macOS has none). --foreground
  # keeps the command in this process group, so Ctrl-C reaches it and the trap runs at once.
  local secs="$1"; shift
  if command -v timeout >/dev/null 2>&1; then timeout --foreground "$secs" "$@"; else "$@"; fi
}

stop_process() { # pid: on Windows emulator.exe only starts qemu, so stop the whole process tree
  local pid="$1"
  if $WINDOWS && [ -r "/proc/$pid/winpid" ]; then
    taskkill /T /F /PID "$(cat "/proc/$pid/winpid")" >/dev/null 2>&1 || true
  else
    kill "$pid" 2>/dev/null || true
  fi
}

cleanup() {
  local s p
  # A frozen emulator never answers on its console: a time limit, then the process is stopped
  for s in ${SERIALS[@]+"${SERIALS[@]}"}; do limit 10 "$ADB" -s "$s" emu kill >/dev/null 2>&1 || true; done
  for p in ${PIDS[@]+"${PIDS[@]}"}; do
    # Usually the emulator ends after "emu kill". Only one that does not is stopped as a process tree
    # (the tree can include netsimd, which other emulators on this computer may use).
    for _ in $(seq 1 15); do kill -0 "$p" 2>/dev/null || break; sleep 1; done
    kill -0 "$p" 2>/dev/null && stop_process "$p"
  done
  SERIALS=(); PIDS=()
}
trap cleanup EXIT
trap 'cleanup; exit 130' INT
trap 'cleanup; exit 143' TERM

port_free() { # port: no emulator on it and nothing listening there
  ! "$ADB" devices | grep -q "^emulator-$1[[:space:]]" && ! (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}

free_port() { # first free even port from $1 (an emulator uses the port and the next one)
  local port="$1"
  while ! port_free "$port" || ! port_free $((port + 1)); do port=$((port + 2)); done
  echo "$port"
}

start_emulator() { # port, log, extra emulator arguments...; records the serial and the process id
  local port="$1" log="$2"; shift 2
  "$EMULATOR" -avd "$TEST_AVD" -port "$port" "$@" "${FLAGS[@]}" > "$log" 2>&1 &
  PIDS+=("$!")
  SERIALS+=("emulator-$port")
}

wait_for_boot() { # serial, process id, log: at most 5 minutes; stops early if the emulator exits
  local serial="$1" pid="$2" log="$3" booted
  for _ in $(seq 1 150); do
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "$serial stopped before it booted:"; tail -5 "$log" || true; return 1
    fi
    booted=$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '[:space:]' || true)
    [ "$booted" = "1" ] && return 0
    sleep 2
  done
  echo "$serial did not boot in 5 minutes:"; tail -5 "$log" || true; return 1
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

in_background() { # command...: runs it in the background and waits, so a TERM to this script runs the trap
  # at once (bash runs a trap only after a foreground command ends; `wait` returns on a signal)
  "$@" &
  wait "$!"
}

with_timeout() { # runs the command with SHARD_TIMEOUT when `timeout` exists (stock macOS has none)
  limit "$SHARD_TIMEOUT" "$@"
}

run_shard() { # index, serial, args...: the shard's output goes to shard-<index>.txt
  local i="$1" serial="$2"; shift 2
  with_timeout "$ADB" -s "$serial" shell am instrument -w "$@" -e shardIndex "$i" "$RUNNER" > "$LOGS/shard-$i.txt" 2>&1
}

only_emulators() { # a real phone must never get the test app
  local real
  real=$("$ADB" devices | awk '{sub(/\r$/, "")} NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1}')
  [ -z "$real" ] || { echo "A real device is connected ($real). Disconnect it first: the tests clear the app's settings."; exit 1; }
}

running_test_avd() { # prints the serial of a running ITP_Test copy, if any
  local s
  for s in $("$ADB" devices | awk '{sub(/\r$/, "")} NR>1 && $1 ~ /^emulator-/ {print $1}'); do
    [ "$("$ADB" -s "$s" emu avd name 2>/dev/null | head -1 | tr -d '\r')" = "$TEST_AVD" ] && { echo "$s"; return; }
  done
  return 0
}

tools_present() {
  [ -x "$EMULATOR" ] || { echo "No emulator at $EMULATOR: install the Android Emulator in the SDK Manager."; exit 1; }
  [ -x "$ADB" ] || { echo "No adb at $ADB: install the Android SDK Platform-Tools."; exit 1; }
}

setup() {
  # Check everything before the old ITP_Test is removed
  tools_present
  local base="${BASE_AVD:-}"
  if [ -z "$base" ]; then
    base=$(ls "$AVD_HOME" 2>/dev/null | sed -n 's/\.ini$//p' | grep -vx "$TEST_AVD" | head -1 || true)
  fi
  [ -n "$base" ] && [ -f "$AVD_HOME/$base.ini" ] || { echo "No emulator '$base' in $AVD_HOME to copy the system image from (BASE_AVD). Create one in Android Studio first."; exit 1; }
  local base_dir; base_dir=$(sed -n 's/^path=//p' "$AVD_HOME/$base.ini" | tr -d '\r' || true)
  local base_config="$(unix_path "$base_dir")/config.ini"
  [ -f "$base_config" ] || base_config="$AVD_HOME/$(basename "${base_dir//\\//}")/config.ini"
  [ -f "$base_config" ] || { echo "Cannot find the config.ini of $base ($base_dir)."; exit 1; }
  local busy; busy=$(running_test_avd)
  [ -z "$busy" ] || { echo "$TEST_AVD is running ($busy). Stop it first: $ADB -s $busy emu kill"; exit 1; }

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

  local port log; port=$(free_port "$FIRST_PORT"); log="$(mktemp)"
  start_emulator "$port" "$log" -wipe-data
  local serial="${SERIALS[0]}" pid="${PIDS[0]}"
  wait_for_boot "$serial" "$pid" "$log"
  ready "$serial"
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
  limit 10 "$ADB" -s "$serial" emu kill >/dev/null || true
  local ended=false # gone before the next run starts, and the saved state complete
  for _ in $(seq 1 60); do kill -0 "$pid" 2>/dev/null || { ended=true; break; }; sleep 1; done
  cleanup
  $ended || { echo "The emulator did not end by itself after saving its state. Run setup again."; exit 1; }
  touch "$dir/itp-ready" # run uses ITP_Test only when setup ended here
  echo "$TEST_AVD is ready. Run: ./scripts/device-tests.sh run"
}

run() {
  local shards="${1:-2}" class="${2:-}"
  [[ "$shards" =~ ^[1-9][0-9]*$ ]] || { echo "The number of emulators must be 1 or more."; exit 1; }
  tools_present
  [ -f "$AVD_HOME/$TEST_AVD.ini" ] && [ -f "$AVD_HOME/$TEST_AVD.avd/itp-ready" ] || { echo "Run './scripts/device-tests.sh setup' first (it did not finish, or it is the first run)."; exit 1; }
  only_emulators
  (cd "$ROOT" && ./gradlew -q :app:assembleInstrumented :app:assembleInstrumentedAndroidTest)
  mkdir -p "$LOGS"; rm -f "$LOGS"/shard-*.txt "$LOGS"/emulator-*.log "$LOGS"/crash-*.txt "$LOGS"/retry.txt
  local i port=$FIRST_PORT
  for ((i = 0; i < shards; i++)); do
    port=$(free_port "$port")
    start_emulator "$port" "$LOGS/emulator-$port.log" -read-only
    port=$((port + 2))
  done
  for ((i = 0; i < shards; i++)); do
    wait_for_boot "${SERIALS[$i]}" "${PIDS[$i]}" "$LOGS/emulator-${SERIALS[$i]#emulator-}.log"
    ready "${SERIALS[$i]}"
  done
  only_emulators
  for s in "${SERIALS[@]}"; do
    in_background "$ADB" -s "$s" install -r -t "$(native_path "$APK")" >/dev/null
    in_background "$ADB" -s "$s" install -r -t "$(native_path "$TEST_APK")" >/dev/null
  done
  local args=(-e numShards "$shards")
  [ -n "$class" ] && args+=(-e class "'$class'")
  local runs=() r
  for ((i = 0; i < shards; i++)); do
    run_shard "$i" "${SERIALS[$i]}" "${args[@]}" &
    runs+=($!)
  done
  for r in "${runs[@]}"; do wait "$r" || true; done
  for ((i = 0; i < shards; i++)); do
    # A shard whose process crashed before its first test: keep the crash log and try it once more
    if grep -q 'Process crashed' "$LOGS/shard-$i.txt" && ! grep -qE '^(OK|Tests run)' "$LOGS/shard-$i.txt"; then
      "$ADB" -s "${SERIALS[$i]}" logcat -d -b crash > "$LOGS/crash-$i.txt" 2>&1 || true
      echo "shard $i crashed before its first test (crash-$i.txt); trying it once more"
      sleep 5
      in_background run_shard "$i" "${SERIALS[$i]}" "${args[@]}" || true
    fi
  done

  local failed=0 total=0 n run_count fail_count names
  local retry=()  # "Class#method" of every failed test
  for ((i = 0; i < shards; i++)); do
    local log="$LOGS/shard-$i.txt"
    if n=$(grep -oE '^OK \(([0-9]+) tests?\)' "$log" | grep -oE '[0-9]+'); then
      echo "shard $i (${SERIALS[$i]}): $n passed"; total=$((total + n))
    elif run_count=$(grep -oE '^Tests run: [0-9]+' "$log" | grep -oE '[0-9]+'); then
      fail_count=$(grep -oE 'Failures: [0-9]+' "$log" | grep -oE '[0-9]+' | tail -1 || true)
      fail_count="${fail_count:-0}"
      echo "shard $i (${SERIALS[$i]}): $((run_count - fail_count)) passed, $fail_count failed"
      total=$((total + run_count - fail_count))
      names=$(sed -nE 's/^[0-9]+\) ([A-Za-z0-9_]+)\(([A-Za-z0-9_.$]+)\)\r?$/\2#\1/p' "$log")
      while read -r name; do [ -n "$name" ] && retry+=("$name"); done <<< "$names"
      # A failure the retry cannot name (a class-level failure, a parameterized test) stays a failure
      if [ "$(grep -cE '^[0-9]+\) ' "$log" || true)" -ne "$(grep -c . <<< "$names" || true)" ] \
          || [ "$(grep -c . <<< "$names" || true)" -lt "$fail_count" ]; then
        echo "  failures the retry cannot name:"; grep -E '^[0-9]+\) ' "$log" | head -10 || true
        failed=1
      fi
    else
      failed=1
      echo "shard $i (${SERIALS[$i]}): FAILED"
      grep -E '^(INSTRUMENTATION_RESULT|Process crashed|error)' "$log" | head -5 || true
    fi
  done
  # A failed test runs once more, alone on one emulator: a test that passes then depends on the order
  # or the load of a split run (flaky), not on the app. Both counts are in the summary.
  local flaky=0 t
  for t in ${retry[@]+"${retry[@]}"}; do
    # In quotes for the emulator's shell, which would expand the $ of a nested class
    if in_background with_timeout "$ADB" -s "${SERIALS[0]}" shell am instrument -w -e class "'$t'" "$RUNNER" > "$LOGS/retry.txt" 2>&1 \
        && grep -qE '^OK \(1 test\)' "$LOGS/retry.txt"; then
      echo "  flaky, passed alone: $t"; flaky=$((flaky + 1)); total=$((total + 1))
    else
      echo "  FAILED again alone: $t"; failed=1
    fi
  done
  echo "Logs: $LOGS"
  if [ "$failed" = 0 ] && [ "$total" -gt 0 ]; then
    echo "All $total device tests passed on $shards emulators$([ "$flaky" -gt 0 ] && echo " ($flaky only when run alone)")."
  else
    echo "Some device tests failed (or none ran)."; exit 1
  fi
}

case "${1:-}" in
  setup) setup ;;
  run) shift; run "$@" ;;
  *) sed -n '2,15p' "$0"; exit 1 ;;
esac
