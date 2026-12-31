# SKM4 TV

Two TVs for the school and for players' homes. Our own film plays on the TV itself. With the mod MCEF, YouTube and Twitch play there too; without it (or before the player has asked for it) the TV shows a still picture and everything opens in the player's own browser.

| Channel | What happens |
|---|---|
| 1 Trailer | The SKM4 film plays on the screen with sound (2:22, again and again). Everybody sees the same moment. |
| 2 YouTube | One video, on the TV (MCEF) or as preview picture and title. Everybody sees the same place; at the end it starts again. |
| 3 Twitch | One channel, live on the TV (MCEF) or as picture with LIVE or "Not live right now". |
| 4 CCTV | The cameras paired with this TV (mod `skm4cctv`). Without the right to view: NO SIGNAL. |

| Block | What it is |
|---|---|
| TV (`skm4tv:tv`) | A small wooden tube TV, 1 block. 6 planks, 1 iron, 1 glass, 1 redstone |
| Big TV (`skm4tv:big_tv`) | A flat screen, 3 wide and 2 high. Click a wall: it hangs. Click the floor: it stands. 3 iron, 3 glass, 2 planks, 1 redstone |

## Video on the TV (MCEF 2.1.6-1.21.1, Chromium 116)
- Needed in a player's game: this jar and `mcef-neoforge-2.1.6-1.21.1.jar` in `mods`, and `config/mcef/mcef.properties` from `pack-config` (keeps MCEF from loading its browser at the start of the game). The server needs only this jar.
- A player presses **PLAY ON THE TV** in the remote once. The browser (124 MB, 270 MB unpacked, `mods/mcef-libraries`) is loaded and checked by SHA-256. The same key switches video off and on again (`videoPlayer` in `config/skm4tv-client.toml`). It needs about 450 MB free. It is unpacked beside its place and marked (`skm4tv-complete`) only when every file is there; a line that goes quiet for 30 s is given up and tried twice more.
- At most 2 browsers, the nearest videos win. A browser starts only for a video that has been in view for 1.5 s without a break, and only one every 3 s (redstone clocks and fast switching start none). A TV that is switched off or over keeps its browser, silent, for 5 s. Closed 10 s after the last TV left the view or 24 blocks. 640x360 on the small TV, 854x480 on the big one, 30 pictures a second.
- Only the nearest TV is heard, looked at or not, whether it shows the film or a video; a video that does not play yet silences nothing. Volume: distance (nothing from 16 blocks), volume of the TV, sliders Master and Jukebox/Note Blocks. Silent while paused or, if the game pauses on lost focus, while another window is in front.
- **Fence:** the browser may open only the two embedded players, and load only from the list in `client/Fence.java`. No popups, downloads, dialogs or input from the player. Cookies stay in memory. The TV has a CEF client of its own with the fence on it, also when another mod has started MCEF; without the fence there is no browser.
- **Small changes to MCEF** (mixins in this jar, left out without harm if MCEF is another version): it no longer asks its download server for a checksum at every start of the game (no contact with `mcef-download.cinemamod.com` before PLAY ON THE TV), and closing the game ends only the `jcef_helper.exe` processes of this game, not those of every program.
- YouTube and Twitch see the player's internet address and may show adverts; nothing is skipped or clicked for the player. Videos that do not allow embedding, age-limited videos and channels behind a "Start watching" button stay a still picture with WATCH.

## For players
- **Remote:** right-click the TV. It has power, channels, volume, lock and the field for the link.
- **High up:** a Big TV also opens its remote from up to 14 blocks away: look at it and right-click with an empty hand. The server measures distance and line of sight itself and then asks claims, spawn protection and jail as for a normal click.
- **Watch:** channel 2 or 3, then PLAY ON THE TV once, or WATCH for your own browser.
- **Who may what:** everybody within 14 blocks may switch it on, change the channel and the volume. The owner (who placed it) and operators may also lock it and set the link (only operators, if the server says so, see below).
- **Redstone:** power coming on switches it on, power going off switches it off.
- **Sound of the film:** follows the slider "Jukebox/Note Blocks". Only the nearest TV is heard, up to 16 blocks.
- **Cameras:** channel 4, then CAMERAS.
- Breaking any part of the Big TV takes all of it down and gives one item back.

## What counts
- **Links:** only the id of a YouTube video or the name of a Twitch channel is kept. The game puts the address together itself, so no other page can ever be opened. The server checks again.
- **Internet:** the preview pictures are loaded by each player's own game from `i.ytimg.com`, `www.youtube.com/oembed` and `static-cdn.jtvnw.net`, only within 24 blocks of a TV with that channel that is in view. Nothing about the school or the player is sent; as with any website, these sites see the player's internet address. It can be switched off, see below.
- **Claims:** using a TV is a normal right-click on a block, so FTB Chunks decides about it. The server accepts the remote only from somebody who has clicked that TV in the last 5 minutes and is still near.
- Players in jail (SKM4 Core) and spectators cannot use it.

## Settings of each player
`config/skm4tv-client.toml`

| Setting | Normal | Meaning |
|---|---|---|
| `trailerPicturesPerSecond` | 15 | Less is lighter; 0 shows a still card instead of the film |
| `trailerSound` | true | The sound of the film |
| `previewPictures` | true | `false`: nothing is loaded from the internet, the TV shows a plain card |

## Settings of the server
`config/skm4tv-common.toml`; only the server's file counts, and changes are read while the server runs.

| Setting | Normal | Meaning |
|---|---|---|
| `linksForEverybody` | true | `false`: only operators may put a YouTube or Twitch link on a TV. Links that are already there stay, and everything else works as before |

## For operators
`/tv place tv|big_tv <pos> <facing> [wall|stand]`, `/tv info <pos>`, and `/tv set <pos>` with `power on|off`, `channel <1-4>`, `volume <0-100>`, `locked <true|false>`, `youtube <link>`, `twitch <name>`. `<pos>` may be any part of a Big TV. A TV placed by command has no owner, so only operators can set its link. Use `/tv place` and not `/setblock` for a Big TV, or only one of its six parts will be there.

## How it works
- `TvEntity` holds the settings and never ticks. `Shows` lets TVs within 48 blocks show the same moment; the server only stores when the film began. `Clock` gives all games the time of the server.
- `Remote` decides on the server who may do what, `Links` is the only place that reads and makes addresses.
- `Picture` is the way of a channel onto the glass. `Video` holds the browsers (`Slots` picks them, `Mcef` is the only class that touches MCEF, `skm4tv/player.js` steers the page), `Cctv` draws the cameras.
- `Trailer` decodes the film: `skm4tv/trailer.tv` holds 2125 JPEG pictures of 426 x 240 (`Reel` reads it). It is unpacked once into the folder `skm4tv` of the game and checked by size and SHA-256. One thread and one picture on the graphics card serve all TVs, and nothing runs while nobody sees one within 32 blocks.
- `Tape` starts the sound (Ogg Vorbis) at any sample, `Voice` keeps it with the picture and starts it again when it gets away by more than 0.12 s.
- `Web` loads the previews, `Paint` and `Canvas` put the cards together with the font of the game, `TvRenderer` draws one flat picture for each TV with the render type of maps in item frames.
- `node tools/resources.mjs` writes textures, models, recipes and texts, `node tools/trailer.mjs` makes the film out of the recorded intro (needs ffmpeg), `node tools/preview.mjs <folder>` draws the models without the game, `node tools/check.mjs` tries film, sound and links without the game. `gradlew build` makes the jar.
- To compile, `libs` needs the jars of FTB Chunks, FTB Library, FTB Teams, Sable, its companion and MCEF. The TV also runs without them. `src/stub` stands in for the classes of `skm4cctv` and is not in the jar.

## Music of the trailer
"The Great Sea" and "Goliath" by Scott Buckley, released under CC-BY 4.0, www.scottbuckley.com.au. This credit is also in the remote under channel 1 and in `LICENSE-music.txt` in the jar, and has to stay.

Players and server both need the mod.
