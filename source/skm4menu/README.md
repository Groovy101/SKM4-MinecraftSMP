# SKM4 Menu

The loading screen, main menu and joining scenes of SKM4. Only on the player's side.

The school is built live from block models that the player's game has loaded anyway. The mod holds only a list of block names and places
(`assets/skm4menu/set`, 23 KB), a still picture for the time before the blocks are loaded, the two skins and the logo. No files of other mods.

- `stage/` draws the school with plain OpenGL 3.2 and knows nothing of the game, so it also runs in a test bench without Minecraft (`bench/run.sh`).
  `Show` is the choreography and the camera, `Baker` the light, `Rig` the figures (solid limbs, no elbows or knees), `Ui` and `Front` buttons, bar and boards.
- `Menu` puts it on the screens of the game, `Looks` reads the block models, `Boards` holds the places of lists and buttons, `Joining` the reasons for being sent out.
- `tools/school.js` builds the set, `tools/set-export.js` turns it into the files of the mod, `tools/bar.js` makes the bar of Drippy's first window.
- `bench/run.sh -c clip` steps through the loop, every way into the school and the throw-out with the real boxes of the figures and the faces of the blocks,
  and lists everything they pass through. Run it after every change of `Show`, `Route`, `Rig` or the set. It has to say 0 overlaps.
- After a change of the yard: `node tools/school.js`, `node tools/set-export.js`, `bench/run.sh -c plate` (still picture) and `bench/first.sh` (first window).
- `config/skm4menu.txt`: the server address of the Join button, sounds, and a switch for the whole mod.

If the school cannot be drawn on a computer, the log says why and the normal menu of the game appears.

Undo: delete the jar and restore `config/fancymenu` and `config/drippyloadingscreen` from the commit before.
