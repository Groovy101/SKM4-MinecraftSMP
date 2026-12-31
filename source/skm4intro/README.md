# SKM4 Intro

A film of two and a half minutes for everybody who joins the server, or makes a world of their own, for the first time. It is filmed live in the land around the spawn, with actors that only exist in the viewer's own game. The server and other players see nothing of it.

| Time | Scene |
|---|---|
| 0:00 | Dawn: from the stars down to the land around the spawn, until the sun rises |
| 0:15 | Land: over the hills, with three flyers |
| 0:29 | Life: build, fight, farm, ride, or do none of that. See below |
| 1:27 | Principals: Mona and Melly, the server owners, lead the whole school up a hill, with lanterns |
| 1:40 | Compiler: somebody in the dark and all the mods. Who it is stays unsaid on purpose |
| 1:57 | Vision: the land lets go of its blocks, and above the clouds they become a school, an arena and a town |
| 2:15 | Title, with the whole school |
| 2:26 | You: the viewer, and up into SKM4 Flow's entrance |

The five pictures of "Life" are on land of their own that is worked out while the film begins and lies high above the world, so they look the same everywhere:

- **Build:** the last stone of a bridge over a gorge. Water wheels, cogs, a shaft up to the road and rope pulleys lift it: parts of the Create mod, drawn with that mod's own models.
- **Fight:** three friends and Ashlord, the Infernal Dragon of Block Factory's Bosses in front of a fallen castle. Two of them spar when the dragon comes down on them, the third stops it with an arrow the size of a spear. It ends in the dragon's fire, nobody wins. Without that mod (or GeckoLib) there is a short sword fight instead and the film is twelve seconds shorter.
- **Farm:** a whole valley. The windmills are Create windmills: their shafts drive round fields with harvesters, and a press and a belt that load a cart. Without Create the mills still turn, but the machines are gone.
- **Ride:** twenty-five riders leap over a ravine, and one pig.
- **None of that:** five friends lie down in the real land around the spawn.

People move like in the Actions & Stuff pack: every arm and leg stays one solid block and never bends. `client/Gait.java` walks and runs them so that a foot that is down stays exactly where it is, `client/Moves.java` holds everything else they can do, and `client/Stance.java` the poses of the fight. A pose may still ask for a bent knee or elbow; `client/Joints.java` then slants the block and slides it a little into the body, so that the foot stays where it stands.

The times are seconds of the film. Its clock runs up to seven percent faster or slower in each scene, so that every cut lands on a beat (84 a minute). The music is "The Great Sea" by Scott Buckley, and "Goliath" for the fight. It is one file, `assets/skm4intro/sounds/film.ogg`, cut to the scenes: 147.5 seconds, and some more to fade away. Without the dragon the scenes are others, and "Aria Math" by C418 plays, from the player's own copy of the game.

Another song: make a `film.ogg` that begins with the film and has its loudest moments at 71.4 (the ride), 112.8 (the land lets go of its blocks) and 131.4 seconds (the title). How many beats each scene lasts is in `client/Film.java`. The music of the fight, from 38.6 seconds on, is cut to its scene: the dragon lands ten beats (7.14 seconds) in, breathes in at seventeen and breathes fire at eighteen.

## The card for everybody who comes back

Whoever knows the film gets a black card with the same golden flower and their name on it: "Click to play". A left click, Space or Enter bursts the flower, the card breaks and SKM4 Flow's entrance begins. The land loads behind it. If the game has not caught up with the server yet when the player clicks, the flower goes on turning until it has (30 seconds at most, and 12 if only the clock of the server still comes unevenly), so that nobody misses the entrance. On a slow connection the flower is there before the name: then the server has not said yet whether the player is new. Escape opens the pause menu with its way out, and "Back to game" leads back to the card. Not in a world of your own, and not for spectators.

Players without a Minecraft account of their own have a password (the MixAuth mod on the server). They type it on this card instead of `/login` in the chat, every letter is a petal. The loading picture stays until the server has asked for it (`Threshold.java`), because the game itself would let them into the bare world seconds earlier: at most 120 seconds after joining, then the flower is there without the field for 20 seconds at most, and after that the chat. The right password opens the card at once, without another click. Somebody new chooses a password there, types it twice, and the film's own card comes next. A wrong one is said on the card, with the tries that are left. After twenty minutes MixAuth ends the connection (a setting of the server).

- **Without it:** Mods > SKM4 Intro > Config, "Click to play" and "Type your password on the card". With the second one off everything is as MixAuth does it, with `/login` and `/register`. The commands also still work for players without this mod.
- **If the card can't be drawn** three times in a login, it goes away and a line in the chat says which command to type. A password typed in the chat is not kept in the game's command history (`mixin/ChatComponentMixin.java`).
- **What the server does** (`Doorway.java`): it asks MixAuth who has to type a password, and hands it the one from the card. MixAuth decides, counts wrong ones and blocks. The password goes past the command log on purpose: GriefLogger writes every typed command into its database, `/login` with the password too. This mod never saves or logs it.
- **No harm:** nothing hurts players and no mob hunts them from the login on, while their game loads and "Click to play" is up, and until SKM4 Flow's entrance is over and three seconds more. That ends as soon as they do something. It comes once per login, so nobody can use it in a fight. The rules are in `Shelter.java`.
- **What comes after what** is in `client/Latch.java`. `tools/timelines.sh` plays about 250 logins against it and against SKM4 Flow, slow ones, broken ones and hiccups at every moment, in a second and without the game. Run it after every change there.
- Dying, being needed in the game, or a lost connection takes the card away. Screens of other mods go first, then it is there again.
- Without SKM4 Flow the card ends in a flash of light. Without MixAuth, or with a version that can't be asked, only "Click to play" is left; the log says so.

## For players

- **Begin:** the black card with the turning petals asks for a left click as soon as the land has loaded. The film and its music wait for that.
- **Music too quiet:** when the music and master volume together are below 25 percent, a note at the top of the black card says so. The mouse wheel turns the volume up right there, and it stays that way in the options.
- **Skip:** hold left click for three seconds until the ring in the lower right corner is full, then answer the question. The film waits while the question is open.
- **Watch it again:** `/intro`, or the button on SKM4 Core's Tab screen, which sends that command
- **Never show it, or no film colours:** Mods > SKM4 Intro > Config

## For admins

- When the mod is new on the server, everybody counts as new: old players see the film once too.
- New players can't be hurt and mobs ignore them while they watch, for ten minutes at most (the film, and the time the card waits for the click) and only as long as they stand still. This is not the case for `/intro`, see below.
- `/intro` is for everybody and changes nothing: no reward, no memory, and the body stays where it is. It says no, with the reason in the chat, to somebody who is dead, a spectator, arrested or in jail (SKM4 Core), in a fight (ten seconds after the last blow, given or taken, or while a mob is after them), riding, in bed, burning, under water, gliding or falling, and for fifteen seconds after the last film. While it runs, mobs do not start to hunt that player, but anything that hurts them ends the film at once.
- `/intro reset <player>` (operators): that player sees it again at the next login.
- The server remembers it in the player's own data. In singleplayer it is remembered on the computer, in `config/skm4intro/`.
- The film waits until the player stands still: on a slow connection they first fall through a land that isn't there yet. They don't see that, a black card is in front of it for five seconds at most.
- Whatever gets in the way before the first picture (another screen, a teleport) only delays the film: it starts again a moment later, five times at most. The log says what it was.
- A film that was broken off (lost connection, crash) comes again at the next login, three times at most.
- Both sides should have the mod, but a player without it, or a server without it, still works. Then there is simply no film.

## A new film when the server has been built

1. In game, stand where a camera should be, look where it should look, and press F3 + C. That copies the place and the direction. Collect these with a few words each ("school gate, flying towards the clock").
2. Change or replace the scenes in `client/scene/`. Each is one file, `client/Film.java` is the running order. Everything in a scene follows from the time `t` alone, so every moment can be looked at by itself.
3. Raise `EDITION` in `SKM4Intro.java`. Everybody sees the new film once, also those who know the old one.

`tools/crew.sh commands.txt` films any moment on a computer without a screen, in fresh worlds, on a server or with the mods of the pack. The commands are in `src/dev/java/dev/skm4/introdev/Crew.java`; that part is never in the jar.

## Another film, for example a monthly recap

All films are in `Films.java`. `INTRO` is the first, `RECAP` is an empty place: it is not `ready`, so it has no command and nobody sees it. To fill it:

1. Write its scenes in `client/scene/recap/`, each one a `Scene` like those in `client/scene/`. The people, moves, titles and light of the introduction can all be used.
2. Put the running order into `Film.open` in `client/Film.java`: `new Film(set, null, scenes, beats)`. The first scene begins at 0 and every scene where the one before it ends.
3. Its music: `assets/skm4intro/sounds/recap.ogg`, an entry `recap` in `sounds.json`, and in `Film.open` `Score.song = "recap"; Score.own = true;`. Add its credit here and to the pack's credits screen.
4. Set `ready` to `true` in `Films.java`. Now there is a command `/recap` with the same rules as `/intro`, and SKM4 Core's Tab screen lists it by itself.
5. A new recap every month replaces the scenes of the last one. For films side by side, add a line to `Films` for each. That gives each its command, but the Tab screen has a list of its own (`TabPanel.FILMS` in SKM4 Core, now `intro` and `recap`), so add the film there too.

Only the introduction comes by itself for new players. Every other film is only shown to those who ask for it.

`tools/lab.sh` draws any moment of the introduction in seconds, without starting the game: people, blocks and items, no sky and no light. It needs one `gradle build` before, and a class path file; the top of the script says how.

## Not ours

- Music: "The Great Sea" and "Goliath" by Scott Buckley, both released under CC BY 4.0. www.scottbuckley.com.au. Shortened, put together anew and slightly changed in speed to fit the film; the details are in `assets/skm4intro/sounds/film_license.txt`. The credit has to stay, here and on the pack's credits screen.
- Music without the dragon: "Aria Math" by C418, from the player's own copy of Minecraft.
- The dragon belongs to Block Factory's Bosses, the machines to Create. Both are drawn from the player's installed copy of those mods; nothing of them is in this jar.
- Font: [Outfit](https://github.com/Outfitio/Outfit-Fonts), SIL Open Font License 1.1. The licence is in the jar, `assets/skm4intro/font/outfit_license.txt`.

## Building

```
gradle build
```

Needs Java 21. The jar is `build/libs/skm4intro-1.21.1-<version>.jar`. Copy it to `mods/` and run `packwiz refresh`.
