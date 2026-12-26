# SKM4 Portal

The first time a player goes through a portal into another dimension, a short scene shows their own character (own skin, armour and held item) coming out of it on the other side. Then the view goes back into their eyes. That long scene (about 4 seconds) comes once per player and dimension. Every later journey through a portal gets a short one (about 1.5 seconds): the same way of coming out, done by somebody who knows how. Space skips both; in the short one a step is enough.

| Where | What happens |
|---|---|
| The Nether | Pressed against the portal's skin, spat out, all is well, except that the trousers smoke |
| The End | No portal there, so the figure falls out of a tear in the sky |
| Elythia | Floats out asleep, wakes up, looks down, and only then falls |
| Thoraxis | Walks out upside down and notices late |
| Cavaryn | Stuck like a cork, two pulls, pop |
| The Deep Blue | The copper door rattles, then a current washes the figure out |
| Any other portal | Tries the ground with one foot first |

## What counts
- Only a player's own way through a portal block (`Entity.handlePortal`), and for the Deep Blue the short tag its data pack puts on travellers. Commands, `/tpa`, Grand Teleport, Gerak, ants, respawning and riding are not seen by the mod at all or do not count.
- The overworld only has the short scene, and only where a portal stands. The way home from the End has none.
- What is remembered: a list of dimensions in the player's data on the server (`PlayerPersisted.skm4portal`). It is written when the scene starts. Whoever was in a dimension before this mod came sees its scene once, on their next journey through a portal.
- No room for the camera, riding, or switched off: no scene, and nothing is remembered. It comes on the next journey.

## Server
`config/skm4portal-common.toml`: `enabled`, `shortScenes`, `shortScenesInOverworld`, and `leaveOut` for dimensions without any scene. Only the server's file counts.

`/portalscene` (operators): `play [scene] [player]` (`nether`, `nether_short` and so on), `seen <player>`, `reset <player> [dimension]`, `on`, `off`, `short true|false`, `leaveout <dimension>`, `allow <dimension>`.

## How it works
- `EntityMixin` notices a journey, `Arrivals` keeps the list and protects the player while the scene plays (never longer than the scene, plus a moment), `Site` finds the portal and a safe spot in front of it.
- `Act` holds the choreography: key moments, then springs, worked out once at 120 steps a second. `Pose` is one moment of it. Arms and legs are one block each.
- The real player model is posed (`PlayerModelMixin`, `PlayerRendererMixin`), so skin, armour and items of any mod come along. `Clip` cuts off what is still behind the portal. `Skin` draws the rubber surface and the tear.
- `tools/lab.sh` draws sheets of all scenes without the game, `tools/build.sh` builds the jar.

A player without this mod can join as before and sees nothing.
