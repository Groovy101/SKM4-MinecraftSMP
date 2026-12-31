# SKM4 Sound

Speakers, microphones, a music console and a PA device for the school. Voices travel through Simple Voice Chat, Sound Physics gives every speaker the echo of its room.

## Using it

Every device belongs to a zone: Arena, Dewan or School. Only operators and names from `/sound allow` can use, place or break one.

| Device | What it does |
|---|---|
| Speaker | Hangs on a wall or ceiling, or stands on the floor. Right-click: zone and volume |
| Microphone Stand | Right-click turns it on or off. Whoever stands within two and a half blocks talks with the normal voice key. Sneak and right-click: settings |
| Wireless Microphone | Hold right-click to talk, no other key is needed. The arm goes to the mouth |
| Music Console | Songs, pause, stop, next, back, repeat, volumes of its zone, and a microphone like a stand |
| PA Device | Right-click: chime, then the microphone is open and comes out of every speaker. Right-click again, walking away or three minutes: closing chime |

Pairing: sneak and right-click a device with a speaker, a stand or a microphone in the hand. The item takes over the zone.

A red sign ON AIR shows who is live, with a warning when the own voice chat is muted, off or not connected. Music goes down to a third while somebody talks.

## Songs

- The game's music discs are always there. They cost no internet, each game plays them from its own files.
- Own mp3 or wav files (wav: 16 bit; up to 15 minutes, 60 MB and 100 songs): open the console and press "Add songs", or drop the files into its window. The game turns each song into small pieces (about 2 MB for four minutes) and sends them to the server, where they stay in `config/skm4sound/added`. "delete" at the end of a row, pressed twice, removes a song. Files can also be put into `config/skm4sound/music` on the server, then `/sound reload`. The console shows own songs with a star. Do not put songs into the public pack.
- Links (YouTube and others) are not played: the server would have to download from these sites, which their rules forbid.
- Copyrighted songs can mute a stream or bring it a strike, and some disc songs can be claimed, too. Every player can turn music off for themselves: voice chat settings, volumes, "SKM4 music".

## Commands

`/sound list`, `devices`, `off` (everything silent, voices as without this mod), `on`, `give <device> [zone]`, `allow|deny <player>`, `reload`, `music <zone> play <song>|pause|stop|next|back|repeat`, `zone <zone> add|remove|volume|microphone|range <number>`.

## Building

Copy `voicechat-neoforge-1.21.1-2.6.22.jar` into `libs/`, then `./gradlew build` with Java 21. The models come from `tools/assets.mjs`, the chime from `tools/chime.mjs`.
