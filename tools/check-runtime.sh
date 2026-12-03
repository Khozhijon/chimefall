#!/bin/zsh
# Report whether the PICO spatial runtime is healthy on the running emulator.
# Optional: export PICO_ENV=/path/to/env.sh (sets ANDROID_HOME, PATH to pico-cli and adb)
[[ -n "${PICO_ENV:-}" && -f "$PICO_ENV" ]] && source "$PICO_ENV"
ROOT="${0:A:h:h}"
sleep ${PAUSE:-0}
f=$(ls -t ~/.pico/logs/emulator-* | head -1)
echo "log: $f  mvk-errors: $(grep -c mvk-error $f)"
echo "boot: $(adb shell getprop sys.boot_completed 2>/dev/null)"
adb logcat -c 2>/dev/null; sleep 20
echo "deaths in 20s: $(adb logcat -d | grep -c 'has died')  sock-errors: $(adb logcat -d | grep -c server.sock)"
echo CHECK_DONE
