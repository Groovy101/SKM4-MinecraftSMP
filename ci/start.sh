#!/usr/bin/env bash
# SKM4 server start (Linux). Syncs mods from the pack URL, then starts NeoForge.
# Put this file in the server folder, next to packwiz-installer-bootstrap.jar and user_jvm_args.txt.
# To use a different pack URL, set PACK_URL before running this script.
cd "$(dirname "$0")" || exit 1
PACK_URL="${PACK_URL:-https://groovy101.github.io/SKM4-MinecraftSMP/pack.toml}"
JAVA="${JAVA:-java}"

echo "[SKM4] Syncing mods from $PACK_URL"
if ! "$JAVA" -jar packwiz-installer-bootstrap.jar -g -s server "$PACK_URL"; then
  echo "[SKM4] Mod sync FAILED. Not starting, so the server can't run a mod list that differs from the players'."
  exit 1
fi

exec "$JAVA" @user_jvm_args.txt @libraries/net/neoforged/neoforge/21.1.268/unix_args.txt nogui "$@"
