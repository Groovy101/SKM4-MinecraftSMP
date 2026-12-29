# SKM4 Flow

Smooth ways in and out of the server. Needed by every player; on the server it is only used to tell players who is an admin (golden entrance).

- **Title screen:** your own character stands on the school field and waves. On Join it vanishes in a swirl of petals.
- **Loading:** the loading picture keeps moving while the game is busy, and the first join is shorter, because code is read in advance while the title screen is open.
- **Joining:** the camera glides down, petals bring you in, and the players who are online appear one by one. Space skips it. Players who have to type a MixAuth password get their entrance right after that. On a slow connection or computer the camera stays up in the sky, or SKM4 Intro's card stays in front, until the game has caught up: the land around the player is drawn, the pictures flow, and the server's clock comes evenly. After 30 seconds it begins anyway. A hiccup in the middle makes the entrance longer, it never skips a part.
- **Leaving:** petals carry you off, and you land on the school field again. A click skips it. Recently hurt, the game is left at once.
- **Others** see you come and go. Not players who are disguised (SKM4 Props) or invisible.

Settings: Mods > SKM4 Flow > Config. If joining ever makes trouble with another mod, switch off "Moving picture while loading" first.

## Where to change what

| | |
|---|---|
| `Guest.java` | the character in the title screen |
| `Pulse.java` | drawing the loading picture in between pieces of loading work. The pause points are the mixins in `mixin/load`, `mixin/sodium` and `mixin/iris` |
| `Arrival.java`, `Departure.java`, `Rig.java` | the camera when joining and leaving |
| `Calm.java`, `Flight.java`, `Sight.java` | when the entrance may begin, its course in steps, and what can be seen from above. Without anything of Minecraft in them, so that `../skm4intro/tools/timelines.sh` can play whole logins against them. Run it after every change there |
| `Bodies.java`, `Petals.java`, `Glow.java` | what others see, the petals, the light |
| `Disguise.java` | asks SKM4 Props who is disguised (`dev.skm4.props.Props.of(Player)`), so keep that method there |
| `assets/skm4flow/ahead.txt.gz` | names of the code that is read in advance, made from a real join of pack 1.5.1. Names that no longer exist are skipped |

## Build

`gradle build` in this folder, with Java 21 and Gradle 8.8 or newer. The jar is `build/libs/skm4flow-1.21.1-1.5.3.jar`.
