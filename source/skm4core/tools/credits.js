/* Builds everything the credits screen needs, from credits-authors.json (made by credits-authors.js) and credits-skin.png.
   node tools/credits.js
   Writes assets/skm4core/credits.json, the classroom picture, the skin and the cat (each with a blinking copy). */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const OUT = path.join(__dirname, '../src/main/resources/assets/skm4core'), COMPILER = 'Groovy101';

/* ---------- the list ---------- */
const clean = s => s.replace(/\p{Extended_Pictographic}/gu, '').replace(/\s+/g, ' ').trim();
const FIRST = /owner|lead|original|author/i, SKIP = /^(Moderator|Server Admin)$/;
const people = e => { const names = [...e.members.filter(m => FIRST.test(m[1])), ...e.members.filter(m => !FIRST.test(m[1]))].filter(m => !SKIP.test(m[1])).map(m => m[0]);
  return e.orgName ? clean(e.orgName) + (names.length ? ' (' + names.join(', ') + ')' : '') : names.join(', '); };
// ports and forks whose project page leaves out who made the original
const BASED = { 'botania-revived': 'Botania by Vazkii', 'iceandfire-ce': 'Ice and Fire by Alexthe666' };
const all = JSON.parse(fs.readFileSync(path.join(__dirname, 'credits-authors.json')));
const now = ['mods', 'resourcepacks', 'shaderpacks'].flatMap(d => fs.readdirSync(path.join(__dirname, '../../pack', d))).filter(f => f.endsWith('.pw.toml')), known = all.map(e => e.file);
const stale = [...now.filter(f => !known.includes(f)), ...known.filter(f => !now.includes(f))]; if (stale.length) throw new Error('the pack changed, run credits-authors.js first: ' + stale.join(', '));
const of = kind => all.filter(e => e.kind === kind).map(e => ({ name: clean(e.name), by: people(e) + (BASED[e.file.replace('.pw.toml', '')] ? '. Based on ' + BASED[e.file.replace('.pw.toml', '')] : '') }))
  .concat(kind === 'mod' ? [{ name: 'Grand Teleport', by: 'hookuru_, NeoForge port by cfrsh. Adjusted for SKM4' }] : [])
  .sort((a, b) => a.name.replace(/^[^a-z0-9]+/i, '').localeCompare(b.name.replace(/^[^a-z0-9]+/i, ''), 'en', { sensitivity: 'base' }));
const sections = [{ title: 'Made for this pack', entries: [{ name: 'SKM4 Core', by: COMPILER }] }, { title: 'Mods', entries: of('mod') }, { title: 'Resource packs', entries: of('resourcepack') }, { title: 'Shaders', entries: of('shader') },
  { title: 'Built on', entries: [{ name: 'Minecraft', by: 'Mojang Studios' }, { name: 'NeoForge', by: 'The NeoForged team' }, { name: 'packwiz', by: 'comp500' }] }];
const missing = sections.flatMap(s => s.entries).filter(e => !e.by); if (missing.length) throw new Error('no author: ' + missing.map(e => e.name));
fs.writeFileSync(path.join(OUT, 'credits.json'), JSON.stringify({ compiler: COMPILER, sections }, null, 1) + '\n');

/* ---------- small PNG reader and writer ---------- */
const CRC = Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = CRC[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(b.length + 8); o.writeUInt32BE(d.length, 0); b.copy(o, 4); o.writeUInt32BE(crc(b), b.length + 4); return o; };
let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
class Img { constructor(w, h) { this.w = w; this.h = h; this.d = Buffer.alloc(w * h * 4); }
  set(x, y, c, a = 255) { if (x < 0 || y < 0 || x >= this.w || y >= this.h) return; const n = parseInt(c.slice(1), 16), i = (y * this.w + x) * 4; this.d.set([n >> 16, n >> 8 & 255, n & 255, a], i); }
  rect(x, y, w, h, c, grain = 0) { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) { this.set(i, j, c); if (grain) this.shade(i, j, 1 + (rnd() - .5) * grain); } return this; }
  shade(x, y, f) { if (x < 0 || y < 0 || x >= this.w || y >= this.h) return; const i = (y * this.w + x) * 4; for (let k = 0; k < 3; k++) this.d[i + k] = Math.max(0, Math.min(255, Math.round(this.d[i + k] * f))); }
  dim(x, y, w, h, f) { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) this.shade(i, j, f); return this; }
  save(n) { const raw = Buffer.alloc((this.w * 4 + 1) * this.h); for (let y = 0; y < this.h; y++) this.d.copy(raw, y * (this.w * 4 + 1) + 1, y * this.w * 4, (y + 1) * this.w * 4); const H = Buffer.alloc(13); H.writeUInt32BE(this.w, 0); H.writeUInt32BE(this.h, 4); H.set([8, 6, 0, 0, 0], 8);
    const f = path.join(OUT, n + '.png'); fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'), chunk('IHDR', H), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))])); return this; } }

/* ---------- the skin, and the same skin with closed eyes ---------- */
const skin = new Img(64, 64); skin.d = require('child_process').execFileSync('ffmpeg', ['-v', 'error', '-i', path.join(__dirname, 'credits-skin.png'), '-f', 'rawvideo', '-pix_fmt', 'rgba', '-']);
skin.save('textures/entity/credits_player');
for (const x of [9, 10, 13, 14]) { skin.set(x, 11, '#f3dcb7'); skin.set(x, 12, '#b98f5c'); }
skin.save('textures/entity/credits_player_blink');

/* ---------- the cat: tuxedo coat, red collar, gold bell. Same box layout as the game's cat ---------- */
const cat = new Img(64, 32), FUR = '#232229', WHITE = '#f1ede4', RED = '#d3231f';
const box = (u, v, w, h, d) => ({ top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h] });
const fur = b => Object.values(b).forEach(r => cat.rect(...r, FUR, .22)), on = (r, x, y, w, h, c, g = .06) => cat.rect(r[0] + x, r[1] + y, w, h, c, g);
const head = box(0, 0, 5, 4, 5), nose = box(0, 24, 3, 2, 2), ears = [box(0, 10, 1, 1, 2), box(6, 10, 1, 1, 2)], body = box(20, 0, 4, 16, 6), tail = [box(0, 15, 1, 8, 1), box(4, 15, 1, 8, 1)], hind = box(8, 13, 2, 6, 2), fore = box(40, 0, 2, 10, 2);
[head, nose, ...ears, body, ...tail, hind, fore].forEach(fur);
on(head.front, 1, 3, 3, 1, WHITE); on(head.bottom, 1, 0, 3, 5, WHITE); on(head.front, 2, 0, 1, 1, WHITE);
Object.values(nose).forEach(r => cat.rect(...r, WHITE, .05)); on(nose.front, 1, 0, 1, 1, '#e58a93', 0); on(nose.top, 1, 0, 1, 1, '#e58a93', 0);
ears.forEach(e => on(e.front, 0, 0, 1, 1, '#b5767c', 0));
// the body lies on its back in the box layout: "front" is the belly, "top" the neck end
on(body.front, 0, 0, 4, 12, WHITE); on(body.top, 0, 0, 4, 6, WHITE);
for (const s of ['front', 'left', 'right', 'back']) on(body[s], 0, 0, body[s][2], 1, RED, .1);
for (const s of ['front', 'left', 'right', 'back']) { on(fore[s], 0, 7, 2, 3, WHITE); on(hind[s], 0, 4, 2, 2, WHITE); on(tail[1][s], 0, 6, 1, 2, WHITE); }
on(fore.bottom, 0, 0, 2, 2, WHITE); on(hind.bottom, 0, 0, 2, 2, WHITE); on(tail[1].bottom, 0, 0, 1, 1, WHITE);
for (const [x, c] of [[0, '#f5c33b'], [1, '#0b0b0d'], [3, '#0b0b0d'], [4, '#f5c33b']]) on(head.front, x, 1, 1, 1, c, 0);
// the bell is its own little box in an empty corner of the sheet
cat.rect(56, 24, 8, 4, '#f2b01e').rect(58, 24, 2, 2, '#ffec8c').rect(58, 27, 2, 1, '#8a5210');
cat.save('textures/entity/credits_cat');
for (const x of [0, 1, 3, 4]) on(head.front, x, 1, 1, 1, '#4a4853', 0);
cat.save('textures/entity/credits_cat_blink');

/* ---------- the classroom, on the 480 x 270 grid of the menu ---------- */
const R = new Img(480, 270), CREAM = '#f3e2a0', TEAL = '#2f8791', WOOD = '#8a5a2e', FLOOR = 212;
R.rect(0, 0, 480, 140, CREAM, .05).rect(0, 140, 480, FLOOR - 140, TEAL, .07).rect(0, 137, 480, 3, '#e6b94a').rect(0, 140, 480, 1, '#1f6069');
R.rect(0, FLOOR - 7, 480, 7, '#8f201b', .06).rect(0, FLOOR - 7, 480, 1, '#b8352d');
for (let y = FLOOR, n = 0; y < 270; y += 10 + n, n += 2) { R.rect(0, y, 480, 10 + n, n % 4 ? '#b98349' : '#c18c50', .07).rect(0, y, 480, 1, '#8d5f31'); for (let x = (n * 37) % 70; x < 480; x += 84 + n * 4) R.rect(x, y, 1, 10 + n, '#8d5f31'); }
R.dim(0, FLOOR, 480, 4, .8);
// window with the school field outside
R.rect(20, 30, 116, 82, '#143f7a').rect(23, 33, 110, 76, '#2f68c6').rect(26, 36, 104, 70, '#8fd0f2').rect(26, 84, 104, 22, '#63a83f', .1).rect(26, 82, 104, 2, '#3f7d2c');
for (const [x, y, w] of [[34, 46, 26], [40, 43, 14], [94, 54, 24], [100, 51, 12]]) R.rect(x, y, w, 5, '#ffffff');
R.rect(98, 66, 4, 20, '#6b4423').rect(88, 54, 24, 16, '#3f7d2c', .16).rect(92, 49, 16, 6, '#4c9436', .16);
R.rect(76, 36, 4, 70, '#2f68c6').rect(26, 69, 104, 3, '#2f68c6').rect(16, 112, 124, 5, '#efe0b4').rect(16, 116, 124, 2, '#b49d66');
// paper flags along the ceiling
R.rect(0, 10, 480, 1, '#6b4423'); ['#d3231f', '#f2b01e', '#2f68c6', '#418a38'].forEach((c, k) => { for (let x = 4 + k * 16; x < 480; x += 64) for (let j = 0; j < 8; j++) R.rect(x + (j >> 1), 11 + j, 10 - (j >> 1) * 2, 1, c); });
// blackboard with a chalk ledge
R.dim(161, 29, 308, 184, .82).rect(158, 26, 308, 180, WOOD, .08).rect(158, 26, 308, 2, '#b47c45').rect(158, 203, 308, 3, '#5f3b1b').rect(163, 31, 298, 170, '#101f1a').rect(164, 32, 296, 168, '#17352c', .05);
R.rect(154, 206, 316, 5, '#a06c39').rect(154, 210, 316, 2, '#5f3b1b').rect(180, 204, 14, 2, '#fffbe6').rect(198, 204, 9, 2, '#f7d774').rect(414, 202, 20, 4, '#4a6fae').rect(414, 200, 20, 2, '#cfd6da');
// soft shadows under the two of them
const shadow = (cx, cy, rx, ry) => { for (let j = -ry; j <= ry; j++) for (let i = -rx; i <= rx; i++) if ((i / rx) ** 2 + (j / ry) ** 2 <= 1) R.shade(cx + i, cy + j, .74); };
shadow(62, 246, 30, 6); shadow(129, 249, 21, 5);
R.save('textures/gui/credits_room');
console.log(sections.map(s => `${s.title}: ${s.entries.length}`).join(', '));
