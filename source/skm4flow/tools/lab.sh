#!/bin/bash
# Pictures of the entrances without the game, see src/lab.   tools/lab.sh SKIN.png FOLDER NAME "wind,reveal,mark;..." "4,9,14" [night]   or: tools/lab.sh SKIN.png FOLDER icons
# build/lab.cp: the class path of the game and its libraries (gradle -I ../../../core/tools/classpath.gradle printClasspath).
set -eu
export MSYS2_ARG_CONV_EXCL='*'
here=$(cd "$(dirname "$0")/.." && pwd -W 2>/dev/null || pwd); cd "$here"
J=${JDK:-/c/Program Files/Java/jdk-21}/bin; libs=$(cat build/lab.cp)
rm -rf build/lab build/labsrc; mkdir -p build/lab build/labsrc
# The game's render types can't be made without the game, and the lab doesn't need them.
node - <<'JS'
const fs = require('fs'), D = 'src/main/java/dev/skm4/flow/';
for (const f of fs.readdirSync(D).filter(n => n.endsWith('.java'))) if (/static final RenderType TYPE/.test(fs.readFileSync(D + f, 'utf8'))) fs.writeFileSync('build/labsrc/' + f, fs.readFileSync(D + f, 'utf8').replace(/(static final RenderType TYPE = )[^;]*;/, '$1null;').replace(' extends RenderStateShard', '').replace('{ super("skm4flow", () -> {}, () -> {}); }', '{}'));
JS
"$J/javac" -nowarn -proc:none -implicit:none -encoding UTF-8 -cp "build/classes/java/main;$libs" -d build/lab src/lab/java/dev/skm4/flow/Lab.java build/labsrc/*.java 2>&1 | grep -v '^Note\|warning' || true
exec "$J/java" -Djava.awt.headless=true -cp "build/lab;build/classes/java/main;$libs" dev.skm4.flow.Lab "$@"
