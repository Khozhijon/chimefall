#!/bin/zsh
# Install and launch Chimefall on the running PICO emulator, then take a screenshot.
# Optional: export PICO_ENV=/path/to/env.sh (sets ANDROID_HOME, PATH to pico-cli and adb)
[[ -n "${PICO_ENV:-}" && -f "$PICO_ENV" ]] && source "$PICO_ENV"
ROOT="${0:A:h:h}"
cd "$ROOT"
mkdir -p "$ROOT/evidence"
OUT=${1:-$ROOT/evidence/shot-$(date +%H%M%S).png}
pico-cli emulator status 2>&1 | grep -E "Process|ADB online"
pico-cli app install app/build/outputs/apk/debug/app-debug.apk --replace 2>&1 | tail -3
pico-cli app launch com.khozhijon.chimefall 2>&1 | tail -3
sleep ${WAIT:-12}
pico-cli capture screenshot --spatial --size 1920x1080 --replace --out "$OUT" 2>&1 | tail -3
adb logcat -d -t 400 2>/dev/null | grep -E "Chimefall|AndroidRuntime|FATAL" | tail -20
echo DEPLOY_DONE
