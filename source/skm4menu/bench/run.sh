#!/bin/bash
# bench/run.sh [-c] commands...   -c: compile first. Draws the menu without the game (bench/Bench.java).
cd "$(dirname "$0")/.."; L="${APPDATA//\\//}/PrismLauncher/libraries"; J="/c/Program Files/Java/jdk-21/bin"
CP="$L/org/joml/joml/1.10.5/joml-1.10.5.jar"; for m in lwjgl lwjgl-glfw lwjgl-opengl lwjgl-stb; do CP="$CP;$L/org/lwjgl/$m/3.3.3/$m-3.3.3.jar;$L/org/lwjgl/$m-natives-windows/3.3.3/$m-natives-windows-3.3.3.jar"; done
if [ "$1" = -c ]; then shift; rm -rf bench/classes; mkdir -p bench/classes; "$J/javac" -encoding UTF-8 -Xmaxerrs 60 -d bench/classes -cp "$CP" skm4menu/src/main/java/dev/skm4/menu/stage/*.java bench/Bench.java || exit 1; fi
"$J/java" -Xmx1500m -cp "bench/classes;$CP" Bench "$@"
