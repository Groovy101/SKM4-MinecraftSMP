#!/bin/bash
# Pictures of the scenes without the game, see src/lab.   tools/lab.sh SKIN.png FOLDER [NETHER,END] [pictures a second]
# CP: a file with the class path of the game and its libraries.
set -eu
export MSYS2_ARG_CONV_EXCL='*'
here=$(cd "$(dirname "$0")/.." && pwd -W 2>/dev/null || pwd); cd "$here"
J=${JDK:-/c/Program Files/Java/jdk-21}/bin; libs=$(cat "${CP:-build/lab.cp}"); C=src/main/java/dev/skm4/portal
mkdir -p build/lab
"$J/javac" -nowarn -proc:none -implicit:none -encoding UTF-8 -cp "$libs" -d build/lab $C/Theme.java $C/client/{Pose,Act,Shot}.java src/lab/java/dev/skm4/portal/client/*.java 2>&1 | grep -v '^Note\|warning' || true
exec "$J/java" -Djava.awt.headless=true -cp "build/lab;$libs" dev.skm4.portal.client.Lab "$@"
