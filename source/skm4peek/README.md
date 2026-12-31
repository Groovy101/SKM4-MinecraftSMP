# SKM4 Peek

Shows what other players are doing. Needed on the server and on every client. Replaces Watut, and does not start next to it.

- a live hologram of the screen somebody has open, with the real items, their hands and mouse, and items flying between chest and bag
- menus told in words: the settings and which one is being moved, the pause menu, the wardrobe with the skin being tried on, trader, canteen, nurse,
  Gerak and the Tab screen, with the button or item somebody points at in large letters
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
| `src/main/resources/skm4peek_screens.json` | which activity a screen counts as, and what others get to see of it: the screen itself, ` board` (told in words), ` icon only`, `PRIVATE` ("Busy") or `NOTHING` |
| `PeekRules.java` | menus that only ever show "Busy": money, safes, presents, card games and the like |
| `client/WidgetBoard.java`, `client/SodiumBoard.java` | how a screen of the game itself, and the one of Sodium, is told in words |
| `Showing` in SKM4 Core | the same for the windows of SKM4 Core |
| `client/BoardSheet.java` | how such a board looks |
| `client/Peers.hidden(AbstractClientPlayer)` | when nothing may be shown over a player. SKM4 Props hooks into this method by name, so keep its name and its parameter |

## Menus in words

A chest is written down as it is drawn. Every other window is described instead, as a `Board`: a title, up to 24 things, and which one is pointed at. So a new
window tells nothing until somebody describes it on purpose. Another mod's window: give its class an ending ` board` in the screen list and teach `Compat.board`
where to ask.

What never goes out:

- free text. A word on a board is a key of the language file with up to three numbers or other such words in it (`Words`). Anything else is left out on the
  way out, checked again on the server, and the reader's game shows only words it knows. So no address, device, file, waystone or typed name can get through.
- fields to type in, and money. How many keys somebody presses is only told in the chat, in signs and in books, because elsewhere it is the length of a secret.
- that somebody is at the password, at the cameras, holograms, tickets or in an admin window: that is the `NOTHING` list, and not even the server is told.

A skin being tried on goes out as its front, 16 x 32 pixels, never as a file or a name. With `share activity` there is only the icon, with `share nothing` nothing.

A board is sent when something on it changes, and only while somebody looks on. A slider being pulled is about 24 bytes, five times a second. For more than 8
onlookers hands and sliders go out every 4 ticks, above 16 every 8 (`PeekServer.pace`), always the newest and always a last one.

An older version on either side simply does not have the channels: then there is the icon as before.

`CP=<file with the classpath of the game> bash tools/check.sh` checks words, packets and their size without the game; with a folder behind it, it paints boards
into pictures (see `tools/BoardPreview.java` for `GAME`).

## Build

`gradle build` in this folder, with Java 21 and Gradle 8.8 or newer. The jar is `build/libs/skm4peek-1.21.1-1.1.0.jar`. The first build
downloads the two mods it hooks into to `libs/`; they are only compiled against, not shipped.

To ship a new build, copy the jar to `mods/` and run `packwiz refresh`.
