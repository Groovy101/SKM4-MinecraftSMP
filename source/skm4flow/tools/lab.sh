#!/bin/bash
# Pictures of the entrances without the game, see src/lab.   tools/lab.sh SKIN.png FOLDER NAME "wind,reveal,mark;..." "4,9,14" [night]   or: tools/lab.sh SKIN.png FOLDER icons
# build/lab.cp: the class path of the game and its libraries (gradle -I ../../../core/tools/classpath.gradle printClasspath).
set -eu
export MSYS2_ARG_CONV_EXCL='*'
here=$(cd "$(dirname "$0")/.." && pwd -W 2>/dev/null || pwd); cd "$here"
J=${JDK:-/c/Program Files/Java/jdk-21}/bin; libs=$(cat build/lab.cp)
# OUT: a folder of its own for each one who works at the same time.  D: more for java, like -Droom=3,2
L=${OUT:-build/lab}; S=$L-src
rm -rf "$L" "$S"; mkdir -p "$L" "$S"
# The game's render types can't be made without the game, and the lab doesn't need them.
SRC="$S" node - <<'JS'
const fs = require('fs'), D = 'src/main/java/dev/skm4/flow/';
for (const f of fs.readdirSync(D).filter(n => n.endsWith('.java'))) if (/static final RenderType TYPE/.test(fs.readFileSync(D + f, 'utf8'))) fs.writeFileSync(process.env.SRC + '/' + f, fs.readFileSync(D + f, 'utf8').replace(/(static final RenderType (TYPE|PIXEL|RAY|TINT) = )[^;]*;/g, '$1null;').replace(/    private static RenderType type\([^\n]*}\n\n/, '').replace(/    private static RenderType type\([\s\S]*?\n    }\n/, '').replace(' extends RenderStateShard', '').replace('{ super("skm4flow", () -> {}, () -> {}); }', '{}'));
JS
"$J/javac" -nowarn -proc:none -implicit:none -encoding UTF-8 -cp "build/classes/java/main;$libs" -d "$L" $(find src/main/java -name "*.java" | grep -v -F "$(cd "$S" && ls)" ) src/lab/java/dev/skm4/flow/*.java "$S"/*.java 2>&1 | grep -v '^Note\|warning' || true
[ "${1:-}" = cost ] && exec "$J/java" -cp "$L;build/classes/java/main;$libs" dev.skm4.flow.Cost
[ "${1:-}" = check ] && exec "$J/java" -cp "$L;build/classes/java/main;$libs" dev.skm4.flow.Check "$@"
exec "$J/java" -Djava.awt.headless=true ${D:-} -cp "$L;build/classes/java/main;$libs" dev.skm4.flow.Lab "$@"
