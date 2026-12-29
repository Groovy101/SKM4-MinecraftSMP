#!/bin/bash
# Tries the camera's way down from every place where somebody can stand at the school, on a copy of the real map: old cut against new way.
# WORLD: folder with region files (build/iso/live), KIT: school2/kit/lib.js, which reads them.
set -eu
export MSYS2_ARG_CONV_EXCL='*'
here=$(cd "$(dirname "$0")/.." && pwd -W 2>/dev/null || pwd); cd "$here"; J=${JDK:-/c/Program Files/Java/jdk-21}/bin; F=src/main/java/dev/skm4/flow
mkdir -p build/ways; [ -f build/ways/grid.bin ] || { node tools/ways/grid.cjs && mv tools/ways/grid.bin build/ways/; }
"$J/javac" -d build/ways $F/Way.java $F/Sight.java tools/ways/Ways.java && exec "$J/java" -cp build/ways Ways build/ways/grid.bin
