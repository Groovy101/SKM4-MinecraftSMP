# SKM4 Props

Hide and seek for admins (operator level 2 and up, same as `/admin`). Add-on to `skm4core`, needed on the server and on every client.

| | |
|---|---|
| `/prop barrel`, `/prop chest` | put a disguise on |
| `/prop` | barrel if you have none, otherwise off |
| `/prop off` | take it off |
| `/admin`, "Disguise" button in the header | off, barrel, chest, off |
| hold crouch | become the block; hold still and you slide to the middle of it |
| let go | legs, arms and head pop out |

A disguise ends on logout, when the guard arrests you, or when you lose operator.

## Build

`gradle build` in this folder, with Java 21. The jar is `build/libs/skm4props-1.21.1-1.0.1.jar`. The first build downloads the
mods it hooks into to `libs/`; they are only compiled against, not shipped. The core comes from the pack's `mods/` folder.

To ship a new build, copy the jar to `mods/` and run `packwiz refresh`.

## Moving it into the core

Copy `dev/skm4/props`, the two `skm4props*.mixins.json` files and the lang keys into the core. Then delete the `@Mod` class, call
`modBus.addListener(PropNet::register)` from `SKM4Core`, point `SKM4Props.MODID` at `skm4core`, rename the `msg.skm4props.*` keys to
match, and list both mixin files in the core's `neoforge.mods.toml`.
