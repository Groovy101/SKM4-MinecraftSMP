#!/bin/bash
# The offline preview, see src/lab. Needs one "gradle build" before, for the game's classes.
#   tools/lab.sh build              compiles the mod's sources and the lab into build/lab
#   tools/lab.sh frames 40 45 30 640 360 folder
#   tools/lab.sh track 40 45 24 file.tsv       where everybody and their feet are; tools/lab-check.js reads it
#   tools/lab.sh moves folder [NAME,NAME]      every move of the library from the side and the front
# CP: a file with the class path of the game's libraries. JARS: mods whose models are wanted, for the dragon, separated by ;
set -eu
export MSYS2_ARG_CONV_EXCL='*'
here=$(cd "$(dirname "$0")/.." && pwd -W 2>/dev/null || (cd "$(dirname "$0")/.." && pwd)); cd "$here"
J=${JDK:-/c/Program Files/Java/jdk-21}/bin; out=${LAB:-build/lab}
mkdir -p build/empty
src=${SRC:-src/main/java}
libs=$(cat "${CP:-build/lab.cp}")
if [ "$1" = build ]; then
  rm -rf "$out"; mkdir -p "$out/main" "$out/lab"
  find "$src" -name '*.java' -not -path '*/mixin/*' | sed 's/.*/"&"/' > "$out/main.txt"
  "$J/javac" -nowarn -proc:none -implicit:none -sourcepath build/empty -encoding UTF-8 --release 21 -cp "$libs" -d "$out/main" "@$out/main.txt" 2>&1 | grep -v '^Note\|^warning\|^[0-9]* warning' || true
  find src/lab -name '*.java' | sed 's/.*/"&"/' > "$out/lab.txt"
  "$J/javac" -nowarn -proc:none -implicit:none -sourcepath build/empty -encoding UTF-8 -cp "$out/main;$libs" -d "$out/lab" "@$out/lab.txt" 2>&1 | grep -v '^Note\|warning\|Unsafe\|\^' || true
  exit 0
fi
exec "$J/java" -Xmx${HEAP:-2500M} -Djava.awt.headless=true "-Djars=${JARS:-}" ${TRACE:+-Dtrace=1} -cp "$out/lab;$out/main;src/main/resources;$libs" dev.skm4.intro.client.Lab "$@"
