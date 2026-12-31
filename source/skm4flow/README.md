# SKM4 Flow

Smooth ways in and out of the server. Needed by every player; on the server it tells players who is an admin (golden entrance), and when somebody who joins may be seen.

- **Title screen:** your own character stands on the school field and waves. On Join it vanishes in a swirl of petals.
- **Loading:** the loading picture keeps moving while the game is busy, and the first join is shorter, because code is read in advance while the title screen is open.
- **Joining:** the camera glides down, petals bring you in, and the players who are online appear one by one. Space skips it. Players who have to type a MixAuth password get their entrance right after that. On a slow connection or computer the camera stays up in the sky, or SKM4 Intro's card stays in front, until the game has caught up: the land around the player is drawn, the pictures flow, and the server's clock comes evenly. For the clock alone it waits 12 seconds at most, because on a line that loses packets it never comes evenly. After 30 seconds it begins anyway. A hiccup in the middle makes the entrance longer, it never skips a part.
- **Leaving:** petals carry you off, and you land on the school field again. With a Special you leave the way that belongs to it, about four seconds. A click skips it. Recently hurt, the game is left at once.
- **Others** see you come and go. While your own game is still loading they do not see you and do not read that you joined: both come when your entrance begins on your own screen. If you never get that far, they read neither "joined" nor "left". Not players who are disguised (SKM4 Props) or invisible.

Settings: Mods > SKM4 Flow > Config. If joining ever makes trouble with another mod, switch off "Moving picture while loading" first.

## Where to change what

| | |
|---|---|
| `Guest.java` | the character in the title screen |
| `Pulse.java` | drawing the loading picture in between pieces of loading work. The pause points are the mixins in `mixin/load`, `mixin/sodium` and `mixin/iris` |
| `Arrival.java`, `Departure.java`, `Rig.java` | the camera when joining and leaving |
| `Comer.java`, `Comers.java` | who has joined but is not to be seen yet: the rules, and the messages between the games and the server. The server shows somebody anyway when they act, walk away or are hurt, or after ten minutes (typing the password does not count) |
| `Calm.java`, `Flight.java`, `Sight.java`, `Comer.java` | when the entrance may begin, its course in steps, what can be seen from above, and when the others see it. Without anything of Minecraft in them, so that `../skm4intro/tools/timelines.sh` can play whole logins against them. Run it after every change there |
| `Bodies.java`, `Petals.java`, `Glow.java` | what others see, the petals, the light |
| `Disguise.java` | asks SKM4 Props who is disguised (`dev.skm4.props.Props.of(Player)`), so keep that method there |
| `assets/skm4flow/ahead.txt.gz` | names of the code that is read in advance, made from a real join of pack 1.5.1. Names that no longer exist are skipped |

## Build

`gradle build` in this folder, with Java 21 and Gradle 8.8 or newer. The jar is `build/libs/skm4flow-1.21.1-1.8.1.jar`.

## Entrances (1.6.0)

`Style` is a wind, `Reveal` what appears on somebody, `Mark` what stays on the ground; `Outfit` is one of each, written "wind,reveal,mark". SKM4 Core says who wears what by the public methods of `Style`, which it finds by name, so their names and parameters must stay. Everything is worked out from the time alone (`Winds`, `Petals`), wears one sheet of pictures (`tools/fx-art.js`) and takes its colours from the wind.

`tools/lab.sh` draws pictures and films of all of it without the game, with the same code: `tools/lab.sh SKIN.png FOLDER NAME "codefall,wings,stamp" "6,18,29,41,56"`, `... icons`, `... film "name=codefall,wings,stamp=0=94"`.

## The ways out (1.7.0)

Every special entrance (`Scene`) has a way out, `Scene.exit()`, a `Scene.Exit` in the same file. It is a scene like the others, only the other way round: at t = 0 the figure stands there, at t = `before` it is gone. `Departure` plays it for whoever leaves, `Bodies.leave` for everybody who sees them leave, and the Wardrobe shows it after the entrance (`Showing.played`). In the lab it is called by the id of the entrance with `.exit` behind it: `... film "hero-exit=petals,none,none,hero.exit=0=end"`. `tools/lab.sh check` says when a Special has none.

## The way down (1.6.0)

`Way` looks for a path of the camera from the sky to the face that meets no block: straight, or beside the house and in under the roof. If there is none the player is indoors, and the sky is not shown at all. Before, every roof over the player ended in a cut.
