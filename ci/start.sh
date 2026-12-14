#!/usr/bin/env bash
# SKM4 server start (Linux). Syncs mods from the pack URL, then starts NeoForge.
# Put this file in the server folder, next to packwiz-installer-bootstrap.jar and user_jvm_args.txt.
# To use a different pack URL, set PACK_URL before running this script.
cd "$(dirname "$0")" || exit 1
PACK_URL="${PACK_URL:-https://groovy101.github.io/SKM4-MinecraftSMP/pack.toml}"
JAVA="${JAVA:-java}"

# One mod's author blocks automatic downloads, so a new server needs it placed by hand once.
# If the pack ever changes this mod's version, update the file name and link here too.
MANUAL_JAR="MOAdecor ELECTRONICS 1.21.1.A.jar"
if [ ! -f "mods/$MANUAL_JAR" ]; then
  echo "[SKM4] One mod has to be downloaded by hand (its author blocks automatic downloads): MOA DECOR: ELECTRONICS."
  echo "[SKM4] Download it from https://www.curseforge.com/minecraft/mc-mods/moa-decor-electronics/files/5891841"
  echo "[SKM4] and save it as: $(pwd)/mods/$MANUAL_JAR"
  echo "[SKM4] Then run this script again."
  exit 1
fi

echo "[SKM4] Syncing mods from $PACK_URL"
if ! "$JAVA" -jar packwiz-installer-bootstrap.jar -g -s server "$PACK_URL"; then
  echo "[SKM4] Mod sync FAILED. Not starting, so the server can't run a mod list that differs from the players'."
  exit 1
fi

exec "$JAVA" @user_jvm_args.txt @libraries/net/neoforged/neoforge/21.1.268/unix_args.txt nogui "$@"
