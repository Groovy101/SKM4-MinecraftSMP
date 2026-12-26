# SKM4 Flags: design

A mod for players of the SKM4 pack (NeoForge 1.21.1, about 240 mods) that turns the bunting, flags and banners of our own menu and cutscenes into things they can hang, design and share.

## What exists already
- **Our scenes.** The menu draws a string of small stepped pennants (red `c9372d`, yellow `f2b01e`, blue `2f68c6`, green `418a38`) on a cream cord (`f4ead0`) with a gentle sag, 0.52 blocks apart, 0.4 high. The school flag there is maroon `9e2430` with a gold edge and pixel letters, 2.75 x 1.2 blocks on a pale pole with a gold knob. The film has a hanging maroon banner on a dark wooden crossbar: cream lines, "SKM4", a small gold star over a mountain, a swallowtail end, and a wave that grows towards the free end.
- **Supplementaries** has a flag on a stick (vanilla patterns only), and bunting that sits on its rope block: one colour per block, only level and along the grid. **Amendments** hangs vanilla banners on ceilings. Neither can go at an angle, sag, carry text or free colours. We keep them and add what they cannot do. Our names do not use "Rope" or "Flag Loom".

## How a piece is stored
Every piece is an **entity** of a class that extends `HangingEntity` (like a painting), not a block.
- It can sit on any spot of any block face, many to a block, without taking the place of a block.
- It saves with its chunk, and the game sends it to players who are near and only them.
- Sable moves hanging entities along with a craft when their block is part of it. WorldEdit copies them with `-e`, structure blocks with "include entities".
- `/kill @e` would hit it. We ignore `kill()`, explosions, arrows and pushes; only our own ways take a piece away. An operator uses `/flags remove`.

There is one entity type for everything. A line has 2 to 16 points: the entity stands at the first, the others are offsets. A single piece has one point, a face and a turn. Points are stored for yaw 0 and turned by the entity's yaw. Structures, WorldEdit and the landing of a craft all set that yaw, so a turned paste stays right.

A line is one entity from end to end. A chunk border in the middle does not matter: only the chunk of the first point has to be loaded.

Everything about the look is one record, the **Spec**, used as item component, entity data, network payload, saved design and share code:
- kind (bunting, letters, bulbs, lanterns, paper chain, cord, wide banner; flagpole, wall flag, hanging banner, small flag, ceiling streamer)
- up to 8 designs and how they follow each other (in turn, in pairs, there and back)
- width, height, spacing, slack, pole length, how high the flag is on it (half-mast), angle, cord colour and thickness, pole colour, wind, glow, blinking, word
- a design = outline, cloth colour, up to 10 layers. Layers: stripes, checks, fade, border, shape, Minecraft pattern, SKM4 mark, item, text. Each has its colours, place, size, turn.

`Spec.clean()` clamps every number, cuts every list and text and runs on everything that comes over the network, in the decoder itself, on both sides. More than 4 KB is refused, and a design that is still too large loses its layers. Without that, one changed game could crash everybody who sees its flag.

## Placing and handling
- Line: click a point, click the next: done. Sneak + click makes a corner and goes on. Sneak + wheel sets the slack while placing. Left click takes back the last point. The line to the crosshair is drawn live, red when it is too long, with "12.4 / 48 blocks" under the crosshair, where the player looks anyway. Beyond 52 blocks a text says that the line does not reach, beyond 64 it is forgotten. Posts, walls and other thin blocks take the cord in their middle.
- The server keeps the started points itself (from its own `useOn`), so a game cannot claim a point it did not click.
- One item is one line or piece, whatever its length. Taking it down gives the item back with its design.
- Take down: hit it twice within a second and a half with an empty hand, shears or one of our items. The first hit only says so. Holding the button counts as one hit, because otherwise breaking the block behind a line tore the line down as well. With a sword or pickaxe in hand the hit goes through, so nobody loses a line while mining or fighting. Lines never stop players, arrows or clicks on blocks behind them.
- Right click in the air with one of our items opens the designer for the item. The **Decorator's Kit**: right click a placed piece to edit it, sneak + right click to copy, left click to paste.
- If a block at a point goes, that point comes loose. With two or more points left the line stays between them; otherwise it drops as an item with its design.

## Rights (all on the server)
- Placing, editing and removing ask FTB Chunks for the block edit right at every point, and for a line in every chunk it passes. FTB Chunks also judges the click itself.
- Taking down: whoever may build at all of it, the one who hung it, operators, and whoever may edit a claim that the piece passes. So nobody can hang a line across somebody else's land and keep it there.
- Changing the look outside claims: only the one who hung it and operators, because a changed text would stand under the name of the first player. The last editor is stored too.
- A single piece also asks for the ground that its cloth reaches, not only for its point.
- Limits in `config/skm4flags-common.toml`: per player, per chunk, length of one stretch and of the whole line, blocked words. Operators are exempt from the counts.
- `/flags near`, `list <player>`, `find <text>`, `remove <id>`, `removenear <blocks>`, `removeall <player>`. Places are shown as players see them, also for pieces on a craft, which are stored about 20 million blocks away. An index (SavedData) knows every piece also in unloaded chunks; a piece on the removal list goes when its chunk loads.

## Drawing
- A design is painted once into a slot of a shared picture (atlas, 2048 x 2048, with smaller copies for distance). 32 pixels per block, shapes on a 16 pixel grid, so it looks like Minecraft. All pieces in view are one draw call per picture. While somebody designs, the changing design goes to two small extra pictures that take turns, so the shared ones do not fill up.
- The back is a second slot in which the outline is mirrored and text and marks are not, so both sides can be read. On letter lines the order of the letters turns around when you see the line from behind.
- Cloth is a small grid of quads moved on the processor. Far away it gets fewer quads. The wind has a direction, a strength from weather and from how much sky the piece sees, and its own rhythm per piece.
- Steep cords: a flag hangs down on a level cord and turns to stand off the cord as it gets steeper, so it never folds to a line. Letters on a nearly vertical cord stand upright under each other.
- Drawn by a normal entity renderer into the normal entity buffers, so shader packs, Entity Culling and ImmediatelyFast treat it like a mob. Shader packs draw a second time for the shadows; that pass gets simple cloths. Distant Horizons does not show entities: beyond the entity distance the pieces are not seen.

## Designer
Three pages on the left: sets, design (outline, colour, layers) and size. On the right the live piece, which moves in the wind; marks and text on it can be dragged. Below it the designs of the line and their order. The sets come first, because most players only want one of them and another word. Colour picker: 16 dyes, school colours, a colour field, hex, last used. Undo and redo for everything. Ready-made sets, saved designs (files on the player's PC), copy and paste as a code that can be sent in Discord.

## Survival
Recipes from string, paper or wool, sticks and dye. Designing costs nothing, because free colours cannot be matched to dyes. Own creative tab with the ready-made sets. Items show their own design in the inventory and in the hand.

## Cost
Measured at 1280 x 720 in a small test game: 0.37 ms per frame without lines, 0.63 ms with 100 lines, 1.99 ms with 400 lines (about 3,600 flags). With Complementary shaders 1.14 ms without, 1.89 ms with 100, 4.02 ms with 200. The server needs nothing measurable for them.
