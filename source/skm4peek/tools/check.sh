#!/bin/bash
# Checks without the game: bash tools/check.sh          Pictures of the boards: bash tools/check.sh FOLDER
# Needs this mod built, and CP: a file with the classpath of the game, Sodium among it (SKM4 Core writes one with tools/classpath.gradle). For the pictures also GAME, see BoardPreview.
set -eu
export MSYS2_ARG_CONV_EXCL='*'
out=${1:+$(mkdir -p "$1" && cd "$1" && (pwd -W 2>/dev/null || pwd))}
cd "$(dirname "$0")/.."; J="/c/Program Files/Java/jdk-21/bin"; C=${CLASSES:-build/classes/java/main}
cp="$C;$(cat "${CP:?a file with the classpath of the game}")"
mkdir -p build/check
run() { "$J/java" -Xmx700m -Djava.awt.headless=true -cp "build/check;src/main/resources;$cp" dev.skm4.peek."$@"; }
"$J/javac" -J-Xmx400m -nowarn -proc:none -encoding UTF-8 -cp "$cp" -d build/check tools/*.java
if [ -n "$out" ]; then run client.BoardPreview "$out" "${GAME:?see BoardPreview}"; else run BoardCheck; run ServerCheck; run client.WindowCheck; fi
rm -rf logs
