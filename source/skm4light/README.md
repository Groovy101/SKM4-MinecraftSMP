# SKM4 Light

Torches, lanterns, fire and other bright things light up what is around them while they move. Replaces the Dynamic Light datapack mod.

The old mod put real light blocks into the world twenty times a second, for every glowing entity on the server. That cost server time, made every
player's game rebuild chunks, and deleted light blocks that builders had placed. This one never touches the world. Every player's own game works out
the light and the graphics card draws it.

- **What glows:** glowing items in either hand (any block that gives light, also from other mods, plus lava buckets, blaze rods and powder, glow berries
  and magma cream), burning entities, entities with the Glowing effect, lit TNT, creepers about to explode, dropped items and item frames.
- **Lamps of other mods of ours:** `Lights.lamp(id, x, y, z, level)`, said again in every tick. The special entrances of SKM4 Flow light up floor and walls with it.
- **Walls stop it.** So do slabs and stairs on their closed side. A torch goes out under water, a lantern does not.
- **Players who are disguised** (SKM4 Props) or spectating give no light.
- **Range:** lights up to about 110 blocks to the side and 47 up or down from the camera, at most 64 at a time, the nearest first.
- **Mobs still spawn** where only this light shines, because the server does not know about it. In the wild that hardly matters: there, mobs never appear
  within 24 blocks of a player, and this light reaches 14. Monster spawners do go on next to a player who only holds a torch, as in the normal game; the old
  mod stopped them. Put torches down to stop a spawner.
- **Shader packs** of Iris work: the light goes in where the pack reads the light of a block.
- **Known gaps:** the primordial grass tufts of Antarchy stay dark, because that mod draws them with its own shader. The kitchen and furniture stations of
  the Handson mods follow a passing light in steps of up to half a second, because they keep their picture that long.

Settings: Mods > SKM4 Light > Config. F3 shows how many lights there are and what they cost.

Put it on the server too when the old mod is taken out: it removes the markers and light blocks that mod left in saved chunks, each time such a chunk
loads. Only blocks that the old mod marked are touched. Players only need it for the picture.

## Where to change what

| | |
|---|---|
| `Sources.java` | what glows, and how bright |
| `Glow.java` | one light: how it spreads around corners, how fast it fades |
| `Cells.java` | which blocks let light through |
| `Volume.java` | the 3D texture on the graphics card (256 x 128 x 256 blocks, 16 MB), and the same in memory for entities and particles |
| `Lights.java` | the list of lights, how often each is updated, thinning out a crowd |
| `Shading.java` | the shader code, and the places in the shaders of Sodium, Iris and Flywheel where it goes |
| `Leftovers.java` | server: cleaning up after the old mod |

After an update of Sodium, Iris or Create, look for `[SKM4 Light] The shader of` in the log. It means a place in a shader was not found: blocks then get no
moving light, and nothing else happens. Entities and particles still do.

## Build and test

`gradlew build` in this folder, with Java 21. `libs/` needs three jars from the pack, only to compile: `sodium.jar` (the one inside the Sodium jar),
`iris.jar` and `flywheel.jar` (the one inside the Create jar).

`gradlew runProbe` builds a small scene in a new flat world, takes pictures into `run-probe/screenshots` and closes the game. Sodium, Iris and Create go
into `run-probe/mods`. `-Pprobe=cost` measures instead, `-Pdir=...` uses another game folder.

With the whole pack: `node tools/fullpack.js run-full 8g -Dskm4light.probe=both -Dskm4light.calm=700` takes the pictures, then measures. `run-full` is a copy
of a player's game folder (mods, config, defaultconfigs, resourcepacks, moonlight-global-datapacks, options.txt) without the old mod and without SKM4 Intro,
plus the jar of this mod and a jar of the `probe` classes and resources. The pack does not start from Gradle, because Sinytra Connector refuses to.
`tools/leftovers.sh old` and then `tools/leftovers.sh new` test the clean-up on a small server in `run-server`; the old mod belongs into its mods folder only
for the first of the two. `tools/sheet.sh` joins pictures.
