#!/bin/zsh
# Build the debug APK, then install + launch + screenshot on the running emulator.
# Optional: export PICO_ENV=/path/to/env.sh (sets ANDROID_HOME, PATH to pico-cli and adb)
[[ -n "${PICO_ENV:-}" && -f "$PICO_ENV" ]] && source "$PICO_ENV"
ROOT="${0:A:h:h}"
cd "$ROOT"
nice -n 19 ./gradlew assembleDebug --console=plain -q --max-workers=3 2>&1 | grep -E "^e:|error:|FAILURE" | head -40
[[ ${pipestatus[1]} -ne 0 ]] && { echo BUILD_FAILED; exit 1; }
./gradlew --stop -q >/dev/null 2>&1
adb shell am force-stop com.khozhijon.chimefall
WAIT=${WAIT:-20} ./tools/deploy.sh ${1:-$ROOT/evidence/latest.png}
