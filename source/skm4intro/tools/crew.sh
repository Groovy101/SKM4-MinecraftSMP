#!/bin/bash
# Films the intro without a screen or graphics card (Linux, needs xvfb and Mesa).
#   tools/crew.sh commands.txt        the commands are explained in src/dev/java/dev/skm4/introdev/Crew.java
# Starts a client, runs the commands, ends it. Pictures: run/shots/, messages: run/crew.log, everything: run/client.out
# RUN=folder: another game folder, for example one with the mods of the pack in it. HEAP=4G: more memory for it.
# At most two clients run at a time on this computer, further ones wait for their turn.
set -u
here=$(cd "$(dirname "$0")/.." && pwd); cmds=$(realpath "$1"); size=${SIZE:-960x540}; limit=${LIMIT:-420} run=$(realpath -m "${RUN:-$(dirname "$0")/../run}")
exec 8>/tmp/skm4crew.slot1 9>/tmp/skm4crew.slot2
until flock -n 8 || flock -n 9; do sleep 1; done
cd "$here"; mkdir -p "$run"; rm -f "$run/crew.log"
[ -f "$run/options.txt" ] || printf '%s\n' version:3955 renderDistance:10 simulationDistance:5 maxFps:260 enableVsync:false guiScale:2 onboardAccessibility:false tutorialStep:none pauseOnLostFocus:false narrator:0 > "$run/options.txt"
{ cat "$cmds"; echo; echo quit; } > "$run/crew.txt"
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe ALSOFT_DRIVERS=null
timeout "$limit" xvfb-run -a -s "-screen 0 ${size}x24" gradle runClient -PrunDir="$run" -Pheap="${HEAP:-2500M}" --console=plain -q > "$run/client.out" 2>&1
code=$?
cat "$run/crew.log" 2>/dev/null
grep -aE 'SKM4 Intro\]|\[crew\].*failed|error:|FAILED|Exception in|Mixin apply.*failed' "$run/client.out" | tail -25 | cut -c1-300
[ $code = 124 ] && echo "stopped after $limit s"; exit 0
