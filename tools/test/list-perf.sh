#!/usr/bin/env bash
# Frame and memory measurement of the list Home on the projector (as native-on-projector.sh did for the dock):
# janky frames and frame / GPU times (dumpsys gfxinfo) for one thing at a time.
#   TV_HOST=<projector ip> bash tools/test/list-perf.sh <step>   (needs a DEBUG build installed for open/scenes)
# Steps (each starts from Home with the focus on the first app: `am start` = NativeHome.onNewIntent -> home()):
#   list     Down 8 / Up 8 through the names, twice
#   forecast Up to the weather line, OK (forecast), Back, Back
#   apps     Down to All apps, OK, Down 10, Back          (check with a screenshot that All apps is row 9 first)
#   inputs   Down to Inputs, OK, Down 2, Back
#   settings Down to Inputs, Right, OK, Down 3, Back     (OK inside is never pressed)
#   ctx      hold OK on the first app, Down 2, Up 2, Back
#   open     the opening animation without opening the app (--ez launchDemo true, debug builds)
#   back     back to Home from Android's Settings (am start -W: TotalTime)
#   scenes   memory, then 6 picture changes (--ez nextScene true, 12 s apart), memory again
#   idle     CPU ticks of Home over 20 s, nothing pressed
# `input keyevent` itself loads the CPU (it starts a Java process), so compare janky %, not the median frame.
# Never force-stop the app (the Home button watcher would go off). Results are appended to
# android/build/perf/report.txt.
set -e
REPO="$(cd "$(dirname "$0")/../.." && pwd)"   # this repo
OUT="$REPO/android/build/perf"
mkdir -p "$OUT"
: "${TV_HOST:?set TV_HOST to the projector IP address}"; export TV_HOST MSYS_NO_PATHCONV=1
adb connect "$TV_HOST:5555" > /dev/null
tv() { adb -s "$TV_HOST:5555" shell "$@"; }
R="$OUT/report.txt"
say() { echo "$*" | tee -a "$R"; }
HOME_NOW='am start -n app.valerion.home/.NativeHome > /dev/null; sleep 1.5'
GFX='dumpsys gfxinfo app.valerion.home | grep -E "Total frames|Janky frames:|50th percentile|90th percentile|99th percentile|50th gpu|90th gpu|99th gpu"'
RESET='dumpsys gfxinfo app.valerion.home reset > /dev/null'
k() { local s=""; for x in "$@"; do s="$s input keyevent $x; sleep 0.45;"; done; echo "$s"; }
rep() { local n=$1; shift; local s=""; for i in $(seq "$n"); do s="$s$(k "$@")"; done; echo "$s"; }

step="$1"
say "== $(date '+%Y-%m-%d %H:%M:%S') $step"
case "$step" in
  list)     tv "$HOME_NOW; $RESET; for r in 1 2; do $(rep 8 DPAD_DOWN) $(rep 8 DPAD_UP) done; $GFX" | tee -a "$R" ;;
  forecast) tv "$HOME_NOW; $RESET; $(k DPAD_UP DPAD_CENTER) sleep 1.5; $(k BACK BACK) sleep 1; $GFX" | tee -a "$R" ;;
  apps)     tv "$HOME_NOW; $(rep 8 DPAD_DOWN) $RESET; $(k DPAD_CENTER) sleep 1; $(rep 10 DPAD_DOWN) $(k BACK) sleep 1; $GFX" | tee -a "$R" ;;
  inputs)   tv "$HOME_NOW; $(rep 9 DPAD_DOWN) $RESET; $(k DPAD_CENTER) sleep 1; $(k DPAD_DOWN DPAD_DOWN BACK) sleep 1; $GFX" | tee -a "$R" ;;
  settings) tv "$HOME_NOW; $(rep 9 DPAD_DOWN) $(k DPAD_RIGHT) $RESET; $(k DPAD_CENTER) sleep 1; $(k DPAD_DOWN DPAD_DOWN DPAD_DOWN BACK) sleep 1; $GFX" | tee -a "$R" ;;
  ctx)      tv "$HOME_NOW; $RESET; input keyevent --longpress DPAD_CENTER; sleep 1; $(k DPAD_DOWN DPAD_DOWN DPAD_UP DPAD_UP BACK) sleep 1; $GFX" | tee -a "$R" ;;
  open)     tv "$HOME_NOW; $RESET; am start -n app.valerion.home/.NativeHome --ez launchDemo true > /dev/null; sleep 3; $GFX" | tee -a "$R" ;;
  back)     tv "for i in 1 2 3; do am start -a android.settings.SETTINGS > /dev/null; sleep 3; am start -W -n app.valerion.home/.NativeHome | grep -E 'LaunchState|TotalTime'; sleep 2; done" | tee -a "$R" ;;
  scenes)   tv "dumpsys meminfo app.valerion.home | grep -E 'TOTAL PSS|Native Heap:|Java Heap:'; for i in 1 2 3 4 5 6; do am start -n app.valerion.home/.NativeHome --ez nextScene true > /dev/null; sleep 12; done; dumpsys meminfo app.valerion.home | grep -E 'TOTAL PSS|Native Heap:|Java Heap:'" | tee -a "$R" ;;
  idle)     tv 'p=$(pidof app.valerion.home); a=$(cut -d" " -f14,15 /proc/$p/stat); sleep 20; b=$(cut -d" " -f14,15 /proc/$p/stat); echo "utime stime before $a after $b (ticks of 10 ms)"' | tee -a "$R" ;;
  *) echo "unknown step"; exit 2 ;;
esac
