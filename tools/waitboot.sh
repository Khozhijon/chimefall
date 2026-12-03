#!/bin/zsh
# Wait for the emulator to finish booting, then report system crash-loop signs.
# Optional: export PICO_ENV=/path/to/env.sh (sets ANDROID_HOME, PATH to pico-cli and adb)
[[ -n "${PICO_ENV:-}" && -f "$PICO_ENV" ]] && source "$PICO_ENV"
ROOT="${0:A:h:h}"
for i in {1..40}; do
  b=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\015')
  echo "t=$((i*10))s boot=$b"
  [[ "$b" == "1" ]] && break
  sleep 10
done
sleep ${SETTLE:-40}
echo "deaths: $(adb logcat -d | grep -c 'has died')"
adb logcat -d | grep -E "has died|server.sock" | tail -5
echo WAIT_DONE
