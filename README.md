# SKM4 Minecraft SMP

Modpack files for the SKM4 server: Minecraft 1.21.1 with NeoForge 21.1.268, distributed with [packwiz](https://packwiz.infra.link/).

Players only need the instance zip: **[SKM4.zip](https://groovy101.github.io/SKM4-MinecraftSMP/download/SKM4.zip)**. Import it into Prism Launcher (paid accounts) or Freesm Launcher (offline accounts) and press Play. The launcher syncs the mods from here on every start.

- Pack URL: `https://groovy101.github.io/SKM4-MinecraftSMP/pack.toml`
- One mod must be downloaded by hand, because its author blocks automatic downloads: **MOA DECOR: ELECTRONICS**. The launcher shows a link when it's needed.
- New server: before the first start, download [MOA DECOR: ELECTRONICS file 5891841](https://www.curseforge.com/minecraft/mc-mods/moa-decor-electronics/files/5891841) and save it in the server's `mods/` folder as `MOAdecor ELECTRONICS 1.21.1.A.jar`. The server-kit start scripts check for it and print these steps if it's missing. Updates keep the file.

`mods/GrandTeleport-NeoForge-1.21.1-1.0.1-skm4.jar` is a build of the MIT-licensed [Grand Teleport NeoForge port](https://github.com/f65q4fffs/GrandTeleport-NeoForge), with the bundled GTA V audio removed and two fixes so it loads on a dedicated server. Its license is in `licenses/GrandTeleport-LICENSE.txt`.

## Updating (admins)

```
packwiz modrinth add <mod>      # or: packwiz remove <mod> / packwiz update --all
packwiz refresh
node ../build/packbuild/check-served-hashes.js   # must report 0 problems
git commit -am "..." && git push
```

The check catches files whose committed bytes differ from what packwiz hashed (for example CRLF line endings), which would fail for every player. Then restart the server with server-kit/start.sh or start.bat so it pulls the same list. Players update on their next launch.
