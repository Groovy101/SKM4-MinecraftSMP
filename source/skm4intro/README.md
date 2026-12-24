# SKM4 Intro

A film of almost two minutes for everybody who joins the server, or makes a world of their own, for the first time. It is filmed live in the land around the spawn, with actors that only exist in the viewer's own game. The server and other players see nothing of it.

| Time | Scene |
|---|---|
| 0:00 | Dawn: from the stars down to an empty land, until the sun rises |
| 0:15 | Land: over the hills, with three flyers |
| 0:29 | Life: build, fight, farm, ride, or do none of that |
| 0:51 | Principals: Mona and Melly, the server owners, lead an expedition |
| 1:05 | Compiler: somebody in the dark and all the mods. Who it is stays unsaid on purpose |
| 1:21 | Vision: a school, an arena and a town that nobody has built yet |
| 1:39 | Title |
| 1:50 | You: the viewer, and up into SKM4 Flow's entrance |

The cuts lie on the bars of the music, "Creator" by Lena Raine. It is played from the player's own copy of the game, so the pack doesn't contain any music.

## For players

- **Skip:** hold left click for ten seconds until the ring is full, then answer the question. The film waits while the question is open.
- **Watch it again:** `/intro`
- **Never show it, or no film colours:** Mods > SKM4 Intro > Config

## For admins

- When the mod is new on the server, everybody counts as new: old players see the film once too.
- New players can't be hurt and mobs ignore them while they watch, for four minutes at most and only as long as they stand still. This is not the case for `/intro`: whoever gets hurt then is back in the game at once.
- `/intro reset <player>` (operators): that player sees it again at the next login.
- The server remembers it in the player's own data. In singleplayer it is remembered on the computer, in `config/skm4intro/`.
- A film that was broken off (lost connection, crash) comes again at the next login, three times at most.
- Both sides should have the mod, but a player without it, or a server without it, still works. Then there is simply no film.

## A new film when the server has been built

1. In game, stand where a camera should be, look where it should look, and press F3 + C. That copies the place and the direction. Collect these with a few words each ("school gate, flying towards the clock").
2. Change or replace the scenes in `client/scene/`. Each is one file, `client/Film.java` is the running order. Everything in a scene follows from the time `t` alone, so every moment can be looked at by itself.
3. Raise `EDITION` in `SKM4Intro.java`. Everybody sees the new film once, also those who know the old one.

`tools/crew.sh commands.txt` films any moment on a computer without a screen, in fresh worlds, on a server or with the mods of the pack. The commands are in `src/dev/java/dev/skm4/introdev/Crew.java`; that part is never in the jar.

## Not ours

- Music: "Creator" by Lena Raine, from the player's own copy of Minecraft.
- Font: [Outfit](https://github.com/Outfitio/Outfit-Fonts), SIL Open Font License 1.1. The licence is in the jar, `assets/skm4intro/font/outfit_license.txt`.

## Building

```
gradle build
```

Needs Java 21. The jar is `build/libs/skm4intro-1.21.1-<version>.jar`. Copy it to `mods/` and run `packwiz refresh`.
