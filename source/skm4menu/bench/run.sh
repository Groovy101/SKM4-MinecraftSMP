#!/bin/bash
# bench/run.sh [-c] commands...        Draws the menu without the game (bench/Bench.java).
# bench/run.sh [-c] clip [options]     Looks for places where the figures pass through something (bench/Clip.java).
# -c: compile first. The looks of the blocks (bench/data, made by tools/set-export.js) are never in the repository; SKM4_BENCH says where they are.
cd "$(dirname "$0")/.."; L="${APPDATA//\\//}/PrismLauncher/libraries"; J="/c/Program Files/Java/jdk-21/bin"
D="$SKM4_BENCH"; for p in bench ../../../loading/bench ../../../build/loading/bench; do [ -z "$D" ] && [ -f "$p/data/kinds.bin" ] && D="$p"; done
CP="$L/org/joml/joml/1.10.5/joml-1.10.5.jar"; for m in lwjgl lwjgl-glfw lwjgl-opengl lwjgl-stb; do CP="$CP;$L/org/lwjgl/$m/3.3.3/$m-3.3.3.jar;$L/org/lwjgl/$m-natives-windows/3.3.3/$m-natives-windows-3.3.3.jar"; done
if [ "$1" = -c ]; then shift; rm -rf bench/classes; mkdir -p bench/classes; "$J/javac" -encoding UTF-8 -Xmaxerrs 60 -d bench/classes -cp "$CP" src/main/java/dev/skm4/menu/stage/*.java bench/*.java || exit 1; fi
M=Bench; if [ "$1" = clip ]; then shift; M=dev.skm4.menu.stage.Clip; fi
"$J/java" -Xmx1500m -Dbench.data="$D/data" -cp "bench/classes;$CP" $M "$@"
