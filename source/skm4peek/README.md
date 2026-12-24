# SKM4 Peek

Shows what other players are doing. Needed on the server and on every client. Replaces Watut, and does not start next to it.

- a live hologram of the screen somebody has open, with the real items, their hands and mouse, and items flying between chest and bag
- what they write in the chat, in a box over their head
- typing dots, "Zzz" for people who are away, icons in the player list, "X is typing"

| | |
|---|---|
| `/peek share nothing`, `activity`, `everything` | what others see of me |
| `/peek on`, `/peek off` | other people's holograms |
| `/peek boxes on`, `/peek boxes off` | words over heads |
| `/peek names` | tells the name of every screen I open, for the "Private screens" setting; again to stop |

Settings: Mods > SKM4 Peek > Config. The server's rules for everybody (distance, items shown or not, hidden menus, chat boxes) are in
`config/skm4peek-common.toml` on the server.

## Where to change what

| | |
|---|---|
| `PeekRules.java` | menus that only ever show "Busy": money, safes, presents, card games and the like |
| `src/main/resources/skm4peek_screens.json` | which activity a screen counts as |
| `client/Peers.hidden(AbstractClientPlayer)` | when nothing may be shown over a player. SKM4 Props hooks into this method by name, so keep its name and its parameter |

## Build

`gradle build` in this folder, with Java 21 and Gradle 8.8 or newer. The jar is `build/libs/skm4peek-1.21.1-1.0.0.jar`. The first build
downloads the two mods it hooks into to `libs/`; they are only compiled against, not shipped.

To ship a new build, copy the jar to `mods/` and run `packwiz refresh`.
