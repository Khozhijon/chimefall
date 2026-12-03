#!/bin/zsh
# Double-click (or `open`) to start the PICO emulator from macOS Terminal,
# outside any IDE/agent process tree.
# Optional: export PICO_ENV=/path/to/env.sh (sets ANDROID_HOME, PATH to pico-cli and adb)
ROOT="${0:A:h:h}"
# Opened from Finder/`open`, no env is inherited: fall back to the toolchain next to this repo.
: ${PICO_ENV:=$ROOT/../../SpaceProgram/env.sh}
[[ -f "$PICO_ENV" ]] && source "$PICO_ENV"
pico-cli emulator stop >/dev/null 2>&1
sleep 3
pico-cli emulator start --avd ${AVD:-SpaceProgram_Loci} --yes 2>&1 | tail -5
echo "Emulator started from Terminal.app. You can close this window."
