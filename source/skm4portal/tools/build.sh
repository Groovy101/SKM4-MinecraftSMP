#!/bin/bash
# Builds the jar and shows only what went wrong.
cd "$(dirname "$0")/.."; JAVA_HOME="${JDK:-/c/Program Files/Java/jdk-21}" bash gradlew --offline build -q 2>&1 | grep -A3 "error:\|FAILED\|wrong" | head -${1:-60}; ls -la build/libs
