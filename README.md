# SKM4 Minecraft SMP

Modpack files for the SKM4 server: Minecraft 1.21.1 with NeoForge 21.1.268, distributed with [packwiz](https://packwiz.infra.link/).

Players only need the instance zip: **[SKM4.zip](https://groovy101.github.io/SKM4-MinecraftSMP/download/SKM4.zip)**. Import it into Prism Launcher (paid accounts) or Freesm Launcher (offline accounts) and press Play. The launcher syncs the mods from here on every start.

- Pack URL: `https://groovy101.github.io/SKM4-MinecraftSMP/pack.toml`
- One mod must be downloaded by hand, because its author blocks automatic downloads: **MOA DECOR: ELECTRONICS**. The launcher shows a link when it's needed.
- New server: before the first start, download [MOA DECOR: ELECTRONICS file 5891841](https://www.curseforge.com/minecraft/mc-mods/moa-decor-electronics/files/5891841) and save it in the server's `mods/` folder as `MOAdecor ELECTRONICS 1.21.1.A.jar`. The server-kit start scripts check for it and print these steps if it's missing. Updates keep the file.

`mods/GrandTeleport-NeoForge-1.21.1-1.0.1-skm4.jar` is a build of the MIT-licensed [Grand Teleport NeoForge port](https://github.com/f65q4fffs/GrandTeleport-NeoForge), with the bundled GTA V audio removed and two fixes so it loads on a dedicated server. Its license is in `licenses/GrandTeleport-LICENSE.txt`.

## Updating (admins)

```
packwiz modrinth add <mod>      # or: packwiz remove <mod> / packwiz update --all
packwiz refresh
node ../build/packbuild/check-served-hashes.js   # must report 0 problems
git commit -am "..." && git push
```

The check catches files whose committed bytes differ from what packwiz hashed (for example CRLF line endings), which would fail for every player. Then restart the server with server-kit/start.sh or start.bat so it pulls the same list. Players update on their next launch.

## Faster start

SKM4 Quick Start builds the models on all processor cores (source: `source/skm4quick`). Only players need it. On a Ryzen 5 5600 the way to the main menu went from 139 to 95 seconds. If a mod update breaks one of its parts, that part does nothing and the game loads the normal way. `-Dskm4quick.off=all` in the Java arguments switches it off. Give the game 10 GB of memory.

## Tab screen, levels and tickets

Part of SKM4 Core, needed on the server and on every client. Hold Tab for players, ping, money, services, tickets and the introduction. 60 levels and 13 ranks for time really played and for bosses; the numbers are in `config/skm4core/levels.json` on the server. Admins read tickets in `/admin`, page Tickets.

## Shop items, emotes and voice chat

- **Rings and necklaces** (Jewelry) are sold in shops only. No gem ore in new land, and ore in older land turns into stone when it is loaded; no jeweller's house in villages, no recipe, no loot, no trades. The list is `shop` in `config/skm4core/gear_balance.json`; `restricted` next to it holds admin and event items. EMI shows no recipe for anything in either list. Change it on the server and in the pack, so the game of the players says the same.
- **Ring of Odin**: the Dice of Fate gives it in 2 of 100 rolls that could give it (`rareRelics` in the same file). The other relics of Botania are as before.
- **Emotes** (Emotecraft): N opens the wheel. Own emotes for everybody go into `emotes/` on the server.
- **Voice chat**: hold Caps Lock to speak, V opens its menu. Nobody has to go through its setup first.
- **Items on the ground** are cleared every 20 minutes; whatever was dropped in the last 2 minutes stays.
- **Inventory HUD+** starts switched off for new players, because it draws the inventory in the middle of the screen. Page Up switches it on. Players who have its settings file already keep theirs.

## Starter pack, streak money and Pak Suharto

Part of SKM4 Core. An admin hands it out, once per player: `/starter box` (or `/admin`, Server tools) gives the Starter Pack Box, a right-click on a player with it does the rest; `/starter give <player>` gives it again. `atJoin: true` in `config/skm4core/starter.json` on the server brings back the old way at the first join. Players get a wallet, a plain backpack, RM50, wooden tools, food, torches, a bed, a crafting table and a compass. Another player from the same internet address gets the RM50 after 30 minutes of playing (`laterMinutes` in `config/skm4core/starter.json` on the server, 0 = at once). A new player looks the way `/setworldspawn` says. Every third day of a day streak pays RM5 for each day of the streak, at most RM90 (`streakPaySenPerDay` and `streakPayMaxSen` in `config/skm4core/levels.json` on the server). Pak Suharto brings the school rules to a new player on the first day, and comes back only when an admin publishes changed rules or an announcement (`/admin`, Server tools, "Pak Suharto's letters").

## Gerak

`/gerak` drives to the stops of the admins (`/gerak stop add <name>`, RM30) and to the waystones a player has activated, under the name of the waystone. A ride to a waystone costs RM20 alone or RM40 with companions, plus RM1 for each started 100 blocks up to 5,000 blocks and RM0.50 beyond. There are no rides to players, coordinates or a place on the map.

## Skins

Escape menu, "Wardrobe" (or a click on your own figure there), or the shirt on the own card of the Tab screen: a PNG from the computer or the skin of a Minecraft name. The waiting time between two changes is 10 minutes (`config/skm4core/skins.json` on the server). `/skins reset|block|unblock <player>` is for operators. Own pictures go to this server only and are shown to its players.

## Entrances

How somebody arrives is theirs to choose: a **wind** that brings them, a **reveal** that appears on them, a **mark** that stays on the ground for eight seconds. The wind gives the other two their colours. Friends nearby see it, and leaving plays the wind backwards. Only looks, no advantage. Everybody has the petals and the chalk circle.

- **Wardrobe**: your own figure on a stage plays whatever you point at. A locked part says how to get it and how far you are.
- **Earned:** Fireflies (3 days in a row), Exam Papers (5 quests), Wau Bulan (level 20), Dragon Fire (help to beat a dragon), Halo (sit through an assembly), Graduate (level 10), Tanjak (7th rank), Nakal (come out of jail), Teng-Teng (5 Gerak rides), Chop (5 letters), First Bell (the opening day, never again), Ong Mali and Pelita Raya (be online in their season), and one that nobody is told about.
- **Weekend trader**, tab "Entrances": Desert Wind, Teh Tarik, Thunder, Wings, Batik, and Lion Dance around New Year. Four of them at a time, one a fifth cheaper, cash only.
- **Specials:** seven whole scenes, each with an upgrade: Rise and Hell Gate, Parcel and Shipment, Gerak Ride and Red Carpet, Page Turner and Pop-Up Book, Gold Portal and Holiday, Milk and Milk Crown, Free Fall and Hero Landing. A Special replaces wind, reveal and mark; the mix is kept and comes back when it is taken off. The trader has them on the tab "Specials", some can be earned.
- **Custom Animation:** the paper key in the lower left of the Wardrobe, held down, asks the admins for an own entrance. It costs real money, which the player has to tick before sending. The request is a ticket with its own tag in `/admin`.
- Prices, seasons and the opening day: `config/skm4core/entrances.json` on the server, then `/trader reload`. **Put next year's dates for New Year and Raya in there.**
- Operators: `/entrance give|learn|forget <player> <part|all>`, `list <player>`, `wear <player> <wind,reveal,mark>`. `give` hands out a bottle, as a prize.

## Notices and the daily closing

A school board swings in at the top of the screen for news, events, updates and closings: `/admin`, Server tools, "Send a notice...", or `/notice`. The server closes every day at 6.50 pm and opens at 7.55 pm, Malaysian time. Two schedules in the hosting panel do that; `config/skm4core/closing.json` on the server only holds the times that are announced, so change both.

## Main menu and loading screen

SKM4 Menu draws the school of the loading screen, main menu and joining scenes live from the blocks of the pack. Only players need it. JOIN SKM4 connects to the address in `config/skm4menu.txt` (`server = skm4.modpack.gg`); without one the button looks for an entry with SKM4 in its name in the player's server list. `enabled = false` in the same file brings the normal menu of the game back. Source and notes: `source/skm4menu/README.md`.

## Introduction for new players

SKM4 Intro shows a film of two and a half minutes the first time somebody joins (or makes a world of their own). Only that player sees it. It begins with a left click. Hold left click for three seconds to skip it, `/intro` plays it again. Restart the server after the update, so it can remember who has seen it and protect new players while they watch. Whoever has seen it does not get it again after an update; `/intro reset <player>` shows it to them once more. How to make a new film when the school stands: `source/skm4intro/README.md`.

The music is "The Great Sea" and "Goliath" by Scott Buckley (www.scottbuckley.com.au), released under CC BY 4.0. "Cool Vibes" by Kevin MacLeod (incompetech.com), licensed under CC BY 4.0, plays in SKM4 Core. The credits have to stay, here and in the credits of the game.

## Flying machines (Create Aeronautics)

Players build ships, planes and airships from blocks, glue them together and pull the lever of a Physics Assembler. SKM4 Core closes the holes that Create Aeronautics 1.3.3 and Sable 2.0.7 would open on this server (source: `skm4core`, package `dev.skm4.core.craft`):

- Nothing is copied or lost when blocks become a craft or the other way round, and edited schematics or special discs can no longer make items from nothing.
- Shops, coin chests and other owner-protected blocks of Lightman's Currency cannot be lifted.
- Land claims count. Nobody can lift blocks out of a claim, set a craft down in it, glue in it, or open chests on a craft parked there, unless they may build there. Levers and burners stay free, so a pilot can fly over a claim.
- Drills on a craft do not dig on claimed land. Owners who want that on their own land allow fake players in the settings of their team.
- A craft that lands never replaces a block with contents; the blocks that find no room stay on the craft.
- A dragon that breathes at a craft no longer freezes the server.

Sable sends the positions of craft over UDP on the server port and falls back to TCP. Useful commands: `/sable info @n`, `/sable storage find_all_sub_levels`, `/sable paused true`. Test every update of these two mods before it goes live: the game refuses to start, or logs an error, when a fix no longer fits. `-Dskm4.craftfixes=off` turns all of them off.

## Joining and leaving

SKM4 Flow does the way in and out: your character on the field of the title screen, the petals, the camera, and a loading picture that keeps moving. If joining ever makes trouble with another mod, switch off "Moving picture while loading" in Mods > SKM4 Flow > Config. The entrance waits for the click or the password and until the game has caught up with the server. Details: `source/skm4flow/README.md`.

## Freecam (admins)

Operators press F4 to fly a camera through walls while their body stays where it is. F4 again brings them back. For everyone else F4 does nothing. The server log notes every use (`[SKM4 cam]`). Details: `source/skm4cam/README.md`.

## Admins, builders and capes

- **Admins** are the operators. `/admin`, page of a player, "Admin: give..." and "Admin: take..." give and take the rights (operator level 3 or higher). Whoever loses them also loses Creative mode, `/fly`, `/god` and the claim bypass.
- **Builders** may build in the protected area around the spawn and nowhere else that is protected. `/admin`, "Make builder...", or `/role builder <player> <1h|4h|1d|7d|forever>`, `/role remove <player>`, `/role list`. The time runs on while the server is off.
- The Tab screen shows both first and in frames of their own. Both get a cape and an animation when the role begins and when it ends; `/capes show admin|builder [player] [demote]` plays it without changing anything.
- **Own capes** of Minecraft accounts are drawn again, whatever resource packs are on. `/wardrobe` switches between the cape of the role, the own one and none.

## The End is locked

Until an operator types `/end open`. `/end lock` locks it again, `/end` says which it is. Meanwhile portals and teleports refuse everybody, eyes of ender don't go into frames, and no new quest asks for the End. Operators in creative or spectator mode get in. Whoever is there already can always leave.

## Perhimpunan (school assembly)

- **Admins:** `/admin`, page "Server tools", "Perhimpunan...", or `/perhimpunan`. "Turn on, call everybody" rings the bell and asks every player to attend; the students take their seats and Pak Suharto stands at the entrance. "Start the programme" closes the doors after 10 seconds. "End perhimpunan" opens them again.
- **Players:** "Attend" brings them to a seat at the front; the first 20 seats stay free for players. Whoever comes from far away can go back afterwards.
- While the programme runs nobody gets in, and whoever leaves is brought back. At the third attempt they are taped to the chair until the end; a click on the name in the window takes the tape off or lets a player go.
- Gerak, Hahamove and letters leave whoever attends alone; an open call ends free of charge.
- Admins come and go freely unless the window says "sit like everybody else". It ends by itself after 60 minutes, or 5 minutes after the last admin has left. Numbers and lines: `config/skm4core/perhimpunan.json` on the server.
- A new world needs the hall once: `/perhimpunan info` shows what is missing.

## Fair play (admins)

The server checks every player's game for x-ray, from a mod or a resource pack. Admins get a chat message when somebody is flagged and see who and why in `/admin`, page "Fair play" (or `/fairplay`). Nobody is punished automatically. Both sides need the same version, so restart the server right after it goes live. Details and limits: `source/skm4fair/README.md`.

## Guards and the lock-up

- Pak Suharto stands at the gate. Two more guards (Pak Guard) come to a fight between players anywhere in the area `sekolah`: a warning first, then the lock-up. Fighting is free in the arena under the school. Whoever kills a player in the school goes to jail, also without a warning before.
- Hitting one of the students brings a warning. Words only.
- The Wither can only be built in the arena (the areas of `/guard areas fight`). Elsewhere nothing happens and the blocks and skulls stay. Withers break no blocks in the school and the arena. `/summon` works everywhere.
- `/guard areas` shows and changes the areas, `/guard jail set` the cell (from the console: `execute positioned <x> <y> <z> rotated <yaw> 0 run guard jail set`), `/guard jail put|release|list`. Without a cell the guards only warn. Lines and numbers: `config/skm4core/guard.json` on the server.

## Mailbox

- Red mailbox (2 iron, 1 chest, 1 red dye, 1 planks), one for each player. Right-click it, put in up to 2 stacks, choose a player, post it: RM5 from the wallet, 20 minutes on the way, also while the server is off. The sender sees what is on the way.
- A flag, a letter and an envelope over the box show that mail is there.
- Breaking a mailbox never loses mail. A parcel for somebody without a mailbox waits 3 days for a new one, then it goes back to the sender.
- The free post of MrCrayfish's furniture mod is closed: no more recipes, the post box does not open. Its old mailboxes can still be emptied.
- "Change look" in its window: nine shapes (red box, pillar box, school bus, birdhouse, books, school locker, hot-air balloon, steam machine, mushroom), 16 colours, and a plate with the own name or a house number. Free (`lookPriceRM` in `post.json`), and it goes along to the next mailbox. Mailboxes that stand already stay as they are.
- `/post` shows the own mailbox, `/post forget` gives up one that cannot be reached. Numbers: `config/skm4core/post.json` on the server, then `/post reload`.

## SKeMa PC

- A computer of one block with SKeMa OS 4.0. It is built from a SKeMa Board, a SKeMa Screen and Create parts, see EMI. Right-click: sit down. Sneak and click with an empty hand: on or off. Everybody near sees the screen live, and it stays as it was left.
- Mail: the same post as at the mailbox. People: everybody who was ever here, with level, frame and figure, asleep when they are offline. Games: Blocks, Snake, Mines, 2048. Notes, Today, Settings.
- SKeMart: machine parts and resources, paid from the bank account and brought to the mailbox in 5 minutes. Very dear on purpose: a price is days of playtime pay, so it follows `pay.json`. `config/skm4core/skemart.json` on the server (`priceFactor` for all prices at once), then `/skema reload`.

## Quests of the day

- Every day a few people at the school need help, students or Pak Suharto at the gate: a golden "!" over the head and a line in the chat. How many depends on how many different players have been on that day: one with 1 to 3 players, two with 4 to 7, three with 8 or more, with 12 or more sometimes a fourth, and with 26 or more another one.
- They come one after the other: the first 5 to 35 minutes after the server opens, the second after 9 pm, the third after 10 pm, the fourth after 2 pm on the next day for those who can only play in the afternoon.
- Whoever comes first takes the quest and has 24 hours; for everybody else it is gone. Given up on the same day: it is free for others again. What nobody has taken when the server closes is gone for ever. Money into the bank account, XP and an item. `/quest` shows the own one. One a day for each player, and only one for all who play from the same home (see below).
- Who had a quest lately lets the others go first: 42 minutes after somebody new has come if it was yesterday, 24 if it was a week ago, and after two weeks not at all. The "!" is silver for them until then, the one who asks tells them how long it still takes, and a line in the chat says when it is their turn. When nobody is on who may go sooner, they do not have to wait.
- A second account at the same home does not help: players who came over the same internet connection on two different evenings share their turn and their one quest a day. For real brothers and sisters an admin types `/quest own <player>` once for each of them, then they have a turn of their own; typed again, it is off.
- Who has played less than an hour altogether cannot take a quest yet and does not count for the number of quests; standing around is not playing. After that they start at the end of the line. On a new server this begins when the first player has played for an hour, until then everybody can take one.
- Admins say once where students stand, 6 to 8 places: `/quest spot add`, looking the way they should look. `/quest plan` shows how the day goes, `/quest end <player>` takes a quest from somebody who will not do it, `/quest new` is for a test. Quests and numbers: `config/skm4core/quests.json` on the server, then `/quest reload`.

## Weekend trader

- Syeikh Jamal camps in front of the school from Friday 9 pm to Sunday 2 am, Malaysian time. At night in the game he puts up his tent and sells rare things for cash or barter; by day only the wagon, the camel and the sign CLOSED are there. His camp glows at night, also without shaders. Every visit brings sixteen other things. Two are legendary (gold), five mythical (purple), the others rare (blue); four or more are enchanted books for cash only.
- He comes riding on his camel, with the wagon behind, and rides off when his time is over. While he is away a sign stands on his place, with the time until he is back floating over it.
- One home can take three different things of a visit, from Saturday 9 pm on what is left is for everybody. Who has played less than an hour cannot buy yet. `/quest own <player>` gives real brothers and sisters a turn of their own, here too.
- **He needs a place once:** stand where the middle of his tent should be, look the way its front should look, `/trader place`. Flat ground, 11 blocks across and 6 deep, 5 blocks of air above.
- `/trader start` lets him ride in at any time, `/trader open` opens his shop by day, `/trader stop` sends him away, `/trader auto` goes back to the real clock. Times, goods and what he says: `config/skm4core/trader.json` on the server, then `/trader reload`.


## Two sellers in the school

Part of SKM4 Core. Both are closed until an operator opens them. New goods for both every day at 9 pm, Malaysian time, each piece once per player and day.

- **Bang Kelam** sells six modded weapons a day out of his coat (RM900 to RM6,000), in another disguise every day. Weapons from his list hit 5, 10 or 15% harder, depending on their price, wherever a player got them. When a guard comes near he shuts the coat.
- **Cik Delima** sells eight pieces of jewelry a day in her tent (RM120 to RM4,800). A player can wear each piece only once, and all jewelry together adds at most 20% damage.
- `/seller kelam open` and `/seller delima open` open the shops, `close` closes them, `here` puts the seller where you stand, looking the way you look.
- Places: `config/skm4core/sellers.json` on the server, then `/seller reload`. The goods are in the jar, under `data/skm4core/sellers`.

## What villagers may not sell

- No villager and no wandering trader sells Mending, Infinity, Silk Touch, Fortune, Looting, Swift Sneak, Soul Speed, Wind Burst, Vein Mining or Money Mending, neither as a book nor on gear. Other enchanted books go up to level 2. So a caught librarian is no book farm. The strong books come from loot, fishing, the enchanting table (not Mending) and the weekend trader.
- The cashier, a villager of Lightman's Currency who sold books and diamond gear for a few ringgit, sells nothing any more.
- Villagers from before follow the next time somebody talks to them. Villagers without AI and Easy NPCs are left alone, only admins can make those. `config/skm4core/villagers.json` on the server, then `/villagers reload`.

## Clock at the minimap

- A small wooden sign under the minimap shows the time in the game, on square and on round maps. On and off: pause menu, "Clock".

## Fair play for everybody

- `/home`, `/sethome`, `/tpa`, `/back`, `/rtp`, `/spawn`, `/playerspawn` and `/nickname` are only for operators. Players travel with waystones and `/gerak`. More or fewer: `config/skm4core/commands.json` on the server, then `/logins reload`.
- At the first start SKM4 Core sets safer values in settings files of other mods on the server, each one once: land (100 chunks for each player, 300 for a team), chunk loaders (one, only while its owner is online), backups (12 are kept instead of 5), passwords (8 characters) and others. Every change is a line in the log with "SKM4 settings". What an admin changes afterwards stays. `config/skm4core/server_settings_done.txt` lists what is done.
- Nobody can throw a player out of the game by typing the same name. Wrong passwords block only the address they come from. `/logins allow <name>` lets in somebody whose name is too close to another one.
- Jackpot 1.0.9 and Carry On 2.2.8. Only the owner changes a Jackpot machine, and only on own land it is linked to a chest.
- Bounty boards can't be crafted and pay no mending, trident, totem or netherite armour. Off are the duplicator tree, the eggs of the Easter Bunny, tax blocks, wither skulls from blackstone, netherite from nether bricks and hearts of the sea from coral. Called Glimmer Kings and Queens drop less. Gorgons drop no head.
- Weaker: the blood crystal set, the power glove, Big Bertha's paralysis, freezing by ice dragonsteel.
- A server that already ran the pack keeps its own `config/quark-common.toml` and `config/antarchy/antarchy_misc.toml`. SKM4 Core puts the two values the pack needs in there itself: pistons can't push postboxes, and the duplicator tree is off.

## TV

SKM4 TV (`source/skm4tv/README.md`): a small TV and a big one. Channel 1 plays the SKM4 trailer, channel 2 shows a YouTube video and channel 3 a Twitch channel. Players and server need the mod.

YouTube and Twitch play on the TV itself with MCEF (Modrinth, only for players). A player presses PLAY ON THE TV in the remote once; the browser (124 MB) is loaded then, never at the start of the game. Without that, links open in the player's own browser. The browser is Chromium 116 of 2023 and gets no security updates, so the mod lets it open only the two embedded players and nothing else. `config/mcef/mcef.properties` belongs to the pack.

## Building tools, school and cats

Part of SKM4 Core.

- **Effortless Building** (lines, walls, mirrors) works only for operators and for builders (`/role`), after the password and on land where they may build. The server refuses everybody else, and the menu does not open for them.
- **Using things on claimed land:** FTB Chunks refused every click of a player who held a block, also on doors and chests that everybody may use. The block is now taken out of the hand for the time of the click, so everything can be used as with an empty hand; placing is refused as before. The game's own spawn protection leaves the land of the server team at the spawn to its claim.
- **Red beam after a death:** FTB Chunks drew a "death waypoint" up to the sky that nobody could remove without its map. It is gone; the death point on Xaero's maps stays.
- **Key B** is for the backpack. Once per install, anything else on B goes back to the pack's layout.
- **Cats' eyes:** Cat Fighting's cat model does not show the eyes that Fresh Animations keeps apart from the skins, so they are painted back on.

## Speakers, microphones and the PA device

SKM4 Sound (`source/skm4sound/README.md`): speakers, microphone stands, a wireless microphone, a music console and a PA device. Every device belongs to a zone (Arena, Dewan, School), and what is said or played there comes out of that zone's speakers; the PA device talks to all of them, with a chime before and after. Voices go through Simple Voice Chat. Everybody can talk through them; the music console and the settings are for operators and names from `/sound allow`. Staff hand out the wireless microphones. `/sound off` silences all of it. Players and server need the mod.

Every player can turn the music down for themselves in the voice chat settings, under volumes: "SKM4 music". Staff add own mp3 and wav files at the console (button or drag and drop). The red x at the end of a row, pressed twice, takes a song away again. They lie on the server only, never in this pack.

## Cameras and holograms (admins)

SKM4 CCTV: cameras with name and passcode, live pictures on TVs and on the SKeMa PC. `/cctv place|pair|layout|viewer|stats`. SKM4 Holo: a table that shows an area live as a hologram, and a projector for a figure, an item, a clock or a text. `/holo area|table|projector|info`. Players and server need both.

## Opening day

- The grand opening: `/launch` hangs a rolled cloth in the DEWAN, the remote lets it fall with fireworks. `/launch rehearse` shows it to the admin alone, `/launch reset` rolls it up again.

## Away and password

- Whoever does nothing for 20 minutes leaves the server, with a sign one minute before (`config/skm4core/afk.json`, then `/notice reload`). Not for operators and not while sitting in a perhimpunan.
- The password screen waits 20 minutes (`login_timeout_minutes` in `config/mixauth-server.toml` on the server). SKM4 Core repairs MixAuth 1.4.0 there: without it the server crashed when that time ran out.

## Map rules (Xaero)

The full-screen map (M) shows caves only in the Nether, and there the layer one stands on, so players still have to explore. In the overworld it shows no caves. The minimap shows caves while a player is underground. Nobody but operators can pick a depth by hand; SKM4 Core sees to that in the players' games.

- The two rules are in `download/server-config/`. The `.pw.toml` files in `config/xaero/` put them on the server only, so singleplayer isn't affected.
- They are downloaded from the address of the live pack (branch `main`). A test server that takes the pack from another branch or folder needs those two files copied by hand into `config/xaero/<map>/server_profiles/default.cfg`.
- XaeroPlus is not in the pack any more: it showed the whole Nether whatever the server said, and it can look for other people's bases.
- They load when the server starts. To check one, open the map in the Nether as a normal player: it says "Top Y" near your own height, and the cave button is grey.
- Operators can change them live in Xaero's settings (server profile "Default"). Later pack updates keep those changes, unless the `.pw.toml` file changes.
- Don't keep backup `.cfg` files in the server's `config/xaero/*/server_profiles/` folders. A second `default.*.cfg` stops the server from starting.
- Don't add `preserve = true` to these entries in `index.toml`, or the server will never get them.

## Portal arrival scenes

SKM4 Portal (source: `source/skm4portal`), needed on the server and on every client. After a journey through a portal players see their own character come out of it: a long scene the first time in a dimension, a short one after that. Space skips. The server's switches are in `config/skm4portal-common.toml` and under `/portalscene`.

## Flags and banners

SKM4 Flags (source: `source/skm4flags`), needed on the server and on every client. Players hang bunting, letters, lights, flags and banners wherever they like and design them. Limits, blocked words and "text only for admins" are in `config/skm4flags-common.toml` on the server. Admins find and remove pieces with `/flags`. Restart the server right after the update. Details: `source/skm4flags/README.md`.
