#!/bin/bash
# swap.sh <pack folder> <jar of SKM4 Light> <credits.json without Dynamic Light>
# Takes the old Dynamic Light mod, and what only repaired it, out of a packwiz pack and puts SKM4 Light in. Commits nothing.
set -euo pipefail
PACK=$(cd "$1" && pwd); JAR=$(realpath "$2"); CREDITS=$(realpath "$3")
WIZ="$(cd "$(dirname "$0")/../.." && pwd)/tools/bin/packwiz.exe"; JAVA="C:/Program Files/Java/jdk-21/bin/jar"
cd "$PACK"
test -f mods/dynamic-light.pw.toml
mv mods/dynamic-light.pw.toml "$(mktemp -d)/"
cp "$JAR" mods/
# the two files in our fixes that belong to the old mod only
powershell -NoProfile -Command "\$ErrorActionPreference='Stop'; Add-Type -A System.IO.Compression.FileSystem; \$z=[IO.Compression.ZipFile]::Open((Resolve-Path 'moonlight-global-datapacks/skm4-fixes.zip'),'Update'); foreach (\$n in 'data/diesse/function/dl/place.mcfunction','data/minecraft/tags/item/light.json') { \$e=\$z.GetEntry(\$n); if (-not \$e) { throw \"missing \$n\" }; \$e.Delete() }; \$z.Dispose()"
# the credits are inside the core jar
T=$(mktemp -d); mkdir -p "$T/assets/skm4core"; cp "$CREDITS" "$T/assets/skm4core/credits.json"
"$JAVA" --update --file mods/skm4core-1.21.1-1.0.0.jar -C "$(cygpath -m "$T")" assets/skm4core/credits.json
"$WIZ" refresh
git status --short
