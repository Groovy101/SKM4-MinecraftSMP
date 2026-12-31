#!/bin/bash
# Plays whole logins, minute by minute and without the game, against the classes that decide when the card opens, when the entrance begins and how it goes on.
# Needs a JDK 21 and SKM4 Flow's source next to this folder. A second or two. Exit code 1 if anything is wrong.
cd "$(dirname "$0")/.." || exit 1
J="${JAVA_HOME:-/c/Program Files/Java/jdk-21}/bin"; OUT=build/timelines; mkdir -p "$OUT"
"$J/javac" --release 21 -d "$OUT" ../skm4flow/src/main/java/dev/skm4/flow/{Calm,Comer,Flight,Sight}.java src/main/java/dev/skm4/intro/Shelter.java src/main/java/dev/skm4/intro/client/{Latch,Secret,Threshold}.java src/timelines/Timelines.java || exit 1
"$J/java" -cp "$OUT" Timelines "$@"
