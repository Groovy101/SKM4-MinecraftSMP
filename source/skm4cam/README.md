# SKM4 Freecam

Free camera for admins (operator level 2 and up, same as `/admin`). Your body stays where it is and can still be seen and hurt.

| | |
|---|---|
| F4, or `/freecam` | start and stop. The key can be changed under Miscellaneous |
| movement keys, jump, sneak | fly the camera, also through walls |
| sprint | three times as fast |

- The key only sends `/freecam`. The camera starts when the server answers, so for everyone else F4 does nothing.
- You can look, but not hit, use, drop or pick anything.
- It does not start on modded rides (cars, dragons, bikes): their keys would drive the ride along with the camera. Boats and horses are fine.
- It ends by itself when your body is hurt, dies or changes dimension, or when you lose operator.
- It reaches as far as the chunks around your body. To look further away, teleport first.
- The server log notes who used it and where.
- Optional on both sides: a player without this mod can still join.

## Build

`gradle build` in this folder, with Java 21. The jar is `build/libs/skm4cam-1.21.1-1.0.0.jar`. To ship a new build, copy it to `mods/`
and run `packwiz refresh`.
