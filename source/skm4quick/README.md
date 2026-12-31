# SKM4 Quick Start

Makes the game start faster. Client only, the server does not need it and it changes nothing in the world.

The full pack loaded almost everything on one processor core, and a few mods did the same work thousands of times. This mod spreads the slow
parts over all cores and does repeated work once. Models, textures and shapes come out the same as without it.

## What it does

| Part | Package | What was slow |
|---|---|---|
| Building models | `models` | The game builds all 937,000 block and item models on one core. The simple ones (about 208,000 pieces) are now built ahead on all cores, and the game's own loop picks them up. EveryXHotpot built every item model again, one by one. |
| Model lists | `lists` | Which block state uses which model, one core. Paladin's Furniture searched a long list for every model, Kibe built a name for every model. |
| Single mods | `mods` | Lightman's Currency searched a list of about 25,000 entries for every item and block. Enhanced Block Entities, Continuity, Yuushya, Polytone and the file check of Paladin's Furniture. |
| Culling | `culling` | MoreCulling made the shape of all 894,000 block states at the end of loading. Now a shape is made when a chunk first needs it. |
| End of loading | `finish` | Matching states to models, and Entity Model Features asking every pack for every file that does not exist. |

If one of these mods is missing or changes in an update, its part does nothing and the game loads the normal way.

## Checking and switching off

Every part writes one line with `SKM4Quick` in the log when it is really used. After updating one of the mods above, look for its line.

`-Dskm4quick.off=all` in the Java arguments turns everything off, `-Dskm4quick.off=LcVariantsMixin` a single mixin (class name; several with commas between them).
Never switch off `BakeryMixin` alone: `ModelBakerImplMixin` relies on it, and every model would fail.

## Testing

`gradlew build probeJar` also makes `skm4quickprobe`, a test helper that must never go into the pack. It writes one line per model
(`-Dskm4quick.dump=file`), reloads the resources, or takes pictures at given places in a world. Two dumps, one with everything off, must be the same
apart from about 900 models whose result differs between two normal starts too (Macaw's lower roofs, Create's encased pipes).

## Left out on purpose

- Early start of the sound and of Iris' shader text: about 1.5 s, not worth the risk on other graphics and sound hardware.
- Do not combine with ModernFix' `mixin.perf.dynamic_resources`; it is off in this pack.
- Libraries for building go in `libs/` (jars from the pack, see the imports); they are not part of the jar.
