#!/bin/zsh
# Self-check for a coding agent (or a person): drive the running app through the PICO CLI, then read
# back from its log which notes it played and when, and compare them with the tune in the source.
# Needs a booted PICO emulator with the app installed.   Usage: tools/verify-run.sh
cd "${0:A:h:h}"
[[ -n "${PICO_ENV:-}" && -f "$PICO_ENV" ]] && source "$PICO_ENV"
PKG=com.khozhijon.chimefall
tap() {
  local i
  for i in 1 2 3 4 5 6 7 8; do
    pico-cli interact act --package $PKG --text "$1" --action click --compact >/dev/null 2>&1 && return 0
    sleep 1
  done
  echo "FAIL: no control called '$1'"; exit 1
}
adb shell setprop debug.chime.timescale 1
adb shell am force-stop $PKG
adb shell pm clear $PKG >/dev/null
pico-cli app launch $PKG >/dev/null 2>&1
sleep ${BOOT:-30}
failed=0
for pair in "twinkle:Twinkle, Twinkle" "joy:Ode to Joy"; do
  tap "${pair#*:}"
  sleep ${HANG:-12}
  adb logcat -c
  tap "Drop the marble"
  sleep ${RUN:-18}
  adb logcat -d -s Chimefall | python3 tools/check_notes.py ${pair%%:*} || failed=1
done
[[ $failed == 0 ]] && echo "VERIFY PASSED" || { echo "VERIFY FAILED"; exit 1; }
