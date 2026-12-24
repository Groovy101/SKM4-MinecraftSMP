# SKM4 Fair Play

Finds players who use x-ray and tells the admins. Add-on to `skm4core`, needed on the server and on every client.
It never kicks, bans or jails anybody. It shows what it found; an admin decides.

| For admins (operator level 2 and up, same as `/admin`) | |
|---|---|
| `/admin`, "Fair play" page | everybody who was flagged, why, and what else their game loaded |
| red and yellow marks on the "Players" page | the same, at a glance |
| chat message | when somebody is flagged, and a summary when you log in |
| `/fairplay`, `/fairplay show <player>` | the page, or as text in the console |
| `/fairplay check <player>` | ask that game again now |
| `/fairplay reload` | read the settings and the pack's list again (level 3) |

Players can type `/fairplay me` to read what is checked. Everything their game sent is in their own `logs/skm4fair-report.json`.
What was found is only shown to admins, or a cheater would try until nothing is found.

## What it looks at

1. **What is loaded.** Mods, resource packs, shaders and Java agents are compared by fingerprint with the pack's own list. File names
   don't matter. Whatever is in the pack, now or in an older version, is fine.
2. **What the game draws.** Whether stone and ores still look and hide each other like they should, and whether rock that nobody can
   see is being drawn. This catches x-ray that nobody has a name for, from a resource pack or from a mod.
3. **How ore is found.** The server counts how much rock a player opens per buried diamond or ancient debris vein. A player's game has
   no say in this.

| Colour | Means |
|---|---|
| red | the game draws x-ray, or has a known x-ray mod or pack in use |
| yellow | worth a look: an unknown or changed mod, a 3D ore pack, no answer, too much luck with ore |
| grey | an extra that looks harmless, such as a mod that Modrinth knows or a pack that changes no ground |

"This is fine" closes one flag for one player. If it was red and comes back after it was gone, it opens again. "Allow for everyone"
approves the file, so nobody is flagged for it again; "Flag again" takes that back.

## The map rules

The pack switches off the cave view on Xaero's full-screen map with a rule on the server. Xaero's library lets anybody with a changed
game overwrite such a rule (seen in XaeroLib 1.7.3), so this add-on only lets admins do that, and only after they have logged in. A
blocked try is a line in the server log. After an update of Xaero's mods, look whether
`ServerPlayerConfigSynchronizer.onCreateConfigProfilePacket` still has that name: if not, the server starts all the same, but without
this protection.

## What it can't do

A player's game answers the questions about itself, so somebody who can write mods can make it lie. Only the ore count is out of
their reach, and that one can be wrong in both directions. The ores themselves are still sent to every client.

## Settings

`config/skm4fair/fairplay.json` on the server; the file explains each setting. The flags are in `<world>/skm4fair/flags.json` and are
forgotten after 90 days. `config/skm4fair/allowed_by_admins.json` holds what admins allowed.

The list of approved files is read from the `packUrl` that players sync from, so a normal pack update needs no work here.

## Build

`gradle build` in this folder, with Java 21. The jar is `build/libs/skm4fair-1.21.1-1.0.0.jar`. The first build downloads Sodium,
Iris and Xaero's Minimap to `libs/`; they are only compiled against, not shipped. The core comes from the pack's `mods/` folder.

To ship a new build, first run `python3 tools/history.py ../.. src/main/resources/skm4fair/pack_history.json`, so players on an
older pack version are recognised too. Build, copy the jar to `mods/` and run `packwiz refresh`.
