# SKM4 TV

Two TVs for the school and for players' homes. No browser and no video engine inside the game: one short film of our own plays on the TV itself, everything else opens in the player's own browser.

| Channel | What happens |
|---|---|
| 1 Trailer | The SKM4 film plays on the screen with sound (2:22, again and again). Everybody sees the same moment. |
| 2 YouTube | Preview picture and title of one video. Right-click, WATCH: Minecraft asks "open this link?" and shows the address, then the browser opens. |
| 3 Twitch | The live picture of one channel, new every 5 minutes, with LIVE or "Not live right now". Right-click, WATCH opens the channel in the browser. |

| Block | What it is |
|---|---|
| TV (`skm4tv:tv`) | A small wooden tube TV, 1 block. 6 planks, 1 iron, 1 glass, 1 redstone |
| Big TV (`skm4tv:big_tv`) | A flat screen, 3 wide and 2 high. Click a wall: it hangs. Click the floor: it stands. 3 iron, 3 glass, 2 planks, 1 redstone |

## For players
- **Remote:** right-click the TV. It has power, channels, volume, lock and the field for the link.
- **Watch:** press WATCH in the remote on channel 2 or 3.
- **Who may what:** everybody within 8 blocks may switch it on, change the channel and the volume. The owner (who placed it) and operators may also lock it and set the link.
- **Redstone:** power coming on switches it on, power going off switches it off.
- **Sound:** follows the slider "Jukebox/Note Blocks". Only the nearest TV is heard, up to 16 blocks.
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

## For operators
`/tv place tv|big_tv <pos> <facing> [wall|stand]`, `/tv info <pos>`, and `/tv set <pos>` with `power on|off`, `channel <1-3>`, `volume <0-100>`, `locked <true|false>`, `youtube <link>`, `twitch <name>`. `<pos>` may be any part of a Big TV. A TV placed by command has no owner, so only operators can set its link. Use `/tv place` and not `/setblock` for a Big TV, or only one of its six parts will be there.

## How it works
- `TvEntity` holds the settings and never ticks. `Shows` lets TVs within 48 blocks show the same moment; the server only stores when the film began. `Clock` gives all games the time of the server.
- `Remote` decides on the server who may do what, `Links` is the only place that reads and makes addresses.
- `Picture` is the way of a channel onto the glass. A real video player could be added as one more `Picture`.
- `Trailer` decodes the film: `skm4tv/trailer.tv` holds 2125 JPEG pictures of 426 x 240 (`Reel` reads it). It is unpacked once into the folder `skm4tv` of the game and checked by size and SHA-256. One thread and one picture on the graphics card serve all TVs, and nothing runs while nobody sees one within 32 blocks.
- `Tape` starts the sound (Ogg Vorbis) at any sample, `Voice` keeps it with the picture and starts it again when it gets away by more than 0.12 s.
- `Web` loads the previews, `Paint` and `Canvas` put the cards together with the font of the game, `TvRenderer` draws one flat picture for each TV with the render type of maps in item frames.
- `node tools/resources.mjs` writes textures, models, recipes and texts, `node tools/trailer.mjs` makes the film out of the recorded intro (needs ffmpeg), `node tools/preview.mjs <folder>` draws the models without the game, `node tools/check.mjs` tries film, sound and links without the game. `gradlew build` makes the jar.
- To compile, `libs` needs the jars of FTB Chunks, FTB Library, FTB Teams, Sable and its companion from the pack. The TV also runs without them.

## Music of the trailer
"The Great Sea" and "Goliath" by Scott Buckley, released under CC-BY 4.0, www.scottbuckley.com.au. This credit is also in the remote under channel 1 and in `LICENSE-music.txt` in the jar, and has to stay.

Players and server both need the mod.
