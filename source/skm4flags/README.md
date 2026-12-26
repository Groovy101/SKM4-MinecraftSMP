# SKM4 Flags

Bunting, flags and banners that players hang wherever they like, in any design. It makes the decorations of our menu and film real things in the game.

| Item | What it is |
|---|---|
| Bunting, Letter Bunting, Fairy Lights, Paper Lantern Line, Paper Chain, Cord | A line between two points, at any angle and over up to 16 points |
| Wide Banner | One cloth stretched between two points |
| Flagpole, Wall Flag, Hanging Banner, Small Flag, Streamer | One piece on the ground, a wall, a table or under a ceiling |
| Decorator's Kit | Changes, copies and pastes the look of pieces that hang |

## For players
- **Line:** right-click a block, then another one. Sneak + click makes a corner and goes on. Sneak + mouse wheel sets how deep it hangs. Left-click takes the last point back.
- **Design:** right-click the air with the item in the hand. Nine ready-made sets, 12 outlines, stripes, checks, fades, borders, 14 shapes, Minecraft's banner patterns, the SKM4 marks, any item of the game, and text. Free colours, layers, undo, saved designs, and a code that can be sent in Discord.
- **Change a piece that hangs:** right-click it with the Decorator's Kit. Sneak + right-click copies the look, left-click pastes it.
- **Take down:** hit it twice with an empty hand, shears or one of these items. The item comes back with its design. Other tools and weapons go through, so nobody tears a line while mining or fighting.
- Crafted from string, paper, wool and sticks. Designing is free.

## What counts
- A piece that hangs is an entity, like a painting, and not a block. It takes no space, does not burn and does not stop anybody.
- When a block at one point goes, the line stays between the other points. When fewer than two are left, it drops as an item with its design.
- Placing, changing and taking down ask FTB Chunks along the whole line, also in the chunks that it only passes. In a claim, whoever may build there may take down what strangers hung in earlier. Outside claims, whoever may build at all of it may take a piece down, but only the one who hung it and operators may change its look.
- Pieces go along with airships (Sable), with structure blocks ("include entities") and with WorldEdit (`-e`).
- The wind is weak, stronger in rain and thunder, and nearly still under a roof.

## Server
`config/skm4flags-common.toml`; only the server's file counts, and changes are read while the server runs.

| Setting | Normal | Meaning |
|---|---|---|
| `perPlayer` | 200 | Pieces per player in the whole world; a line counts as one |
| `perChunk` | 64 | Pieces that may start in one chunk |
| `stretch` | 48 | Longest distance between two points |
| `length` | 96 | Longest line with all corners |
| `textForEverybody` | true | `false`: only operators may write text and hang letters |
| `blockedWords` | empty | Text with one of these is refused, also with spaces, signs or accents in between |

Operators have no limit on the number of pieces.

`/flags` (operators): `near [blocks]`, `list <player>`, `find <text>`, `remove <id>`, `removenear <blocks>`, `removeall <player>`. The lists show who hung a piece, when, who changed it last, and what is written on it, also for places that are not loaded. `/kill @e` leaves the pieces alone on purpose.

## How it works
- `Spec` is the whole look in one record: item component, entity data, network, saved design and share code. `Spec.clean()` clamps everything and runs on all that comes from a game; more than 4 KB is refused.
- `Hung` is the one entity for all kinds, `Placing` and `Rights` decide on the server, `Index` knows every piece also in unloaded chunks.
- `Painter` paints a design once, `Atlas` keeps the paintings in shared pictures, `Look` lays out the cloths, `Wind` and `Draw` move and draw them. All pieces in view are one draw call per picture.
- `Designer` is the screen, `Hands` the preview and the clicks. `compat` holds FTB Chunks, Sable and Iris; the mod runs without all three.
- `node tools/resources.mjs` writes models, recipes, sounds and texts. `gradlew build` makes the jar. `src/probe` holds the test commands, which are never in the jar.

The reasons behind it are in `DESIGN.md`. Players and server both need the mod.
