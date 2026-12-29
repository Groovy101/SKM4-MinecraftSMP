// Draws the sheet with everything in the entrances, eight places of 16 x 16 in a row: textures/fx/parts.png, see Parts.java.   node tools/fx-art.js [big.png]
const fs = require('fs'), path = require('path'), zlib = require('zlib'), OUT = path.join(__dirname, '../src/main/resources/assets/skm4flow/textures/fx');
const chunk = (type, data) => { const td = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(data.length + 12); out.writeUInt32BE(data.length); td.copy(out, 4); out.writeUInt32BE(zlib.crc32(td) >>> 0, data.length + 8); return out; };
const png = (n, d) => { const raw = Buffer.alloc((n * 4 + 1) * n), ih = Buffer.alloc(13); for (let y = 0; y < n; y++) d.copy(raw, y * (n * 4 + 1) + 1, y * n * 4, (y + 1) * n * 4); ih.writeUInt32BE(n, 0); ih.writeUInt32BE(n, 4); ih[8] = 8; ih[9] = 6; return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]); };
// A letter for each pixel: grey value, or a colour. Everything is tinted by the game.
const PAL = { '.': 0, W: 0xffffffff, a: 0xf0f0f0ff, b: 0xdcdcdcff, c: 0xc4c4c4ff, d: 0xa8a8a8ff, l: 0xb4c8e8ff, r: 0xd8323cff, k: 0x5a6478ff, R: 0xd4202aff, Q: 0xa8141eff, P: 0xf04a44ff, G: 0xffcb3dff, g: 0xe09a1cff, y: 0xfff0a0ff, n: 0x4f9a3aff, m: 0x7cc84aff, o: 0xc6e27aff, B: 0x1f4f96ff, t: 0x2fa8a0ff };
const ART = {
  sand: ['W......b', '...c....', '.a....W.', '....b...', 'c......a', '..W..c..', '.....W..', '.b......'],
  firefly: ['........', '........', '...WW...', '..WWWW..', '..WWWW..', '...bb...', '........', '........'],
  // squared paper with three lines of writing and a red A+
  paper: ['WWWWWWWWWWWWWWWb', 'WaaaaaaaaaaaaaWb', 'Wakkkkkkaaaarraa', 'WaaaaaaaaaarWWrb', 'WlllllllllarrrrW', 'WaaaaaaaaaarWWrb', 'WakkkkkkkkarWWrW', 'WaaaaaaaaaaaaaWb', 'WlllllllllllllWb', 'WaaaaaaaaaaaaaWb', 'WakkkkkkkkkkaaWb', 'WaaaaaaaaaaaaaWb', 'WlllllllllllllWb', 'WakkkkkkkaaaaaWb', 'WWWWWWWWWWWWWWWb', 'bbbbbbbbbbbbbbbb'],
  flame: ['...W....', '...Wa...', '..aWa...', '..aWWa..', '.aWWWa..', '.aWWWWa.', '.bWWWWb.', '..bWWb..'],
  cloud: ['................', '.....WWWW.......', '...WWWWWWWW.....', '..WWWWWWWWaa....', '..WWWWWWaaaaWW..', '.WWWWWWaaaaaWWW.', '.WWWWaaaaaaaaWW.', 'WWWWaaaaaaaaaaaW', 'WWaaaaaabbbaaaaa', '.aaaaabbbbbbaaa.', '.aabbbbbbbbbbbb.', '..bbbbccccbbbb..', '...ccccccccccc..', '....cc..cccc....', '................', '................'],
};
Object.assign(ART, {
  bubble: ['.....bbbbbb.....', '...bb......bb...', '..b..WW......b..', '.b..WW........b.', '.b.WW.........b.', 'b..W...........b', 'b..............b', 'b..............b', 'b..............b', 'b..............b', 'b............W.b', '.b..........WW.b', '.b.........WW.b.', '..b..........b..', '...bb......bb...', '.....bbbbbb.....'],
  // the moon kite: wings above, the crescent as its tail
  kite: ['.......GG.......', '......GRRG......', 'GG...GRyyRG...GG', 'GRGGGRRyyRRGGGRG', 'GRPRRPRRRRPRRPRG', '.GRRPRRGGRRPRRG.', '..GGRRRGGRRRGG..', '....GGGttGGG....', '......GttG......', '......GttG......', 'G....GRttRG....G', 'GRG.GRRttRRG.GRG', 'GRRGRPRRRRPRGRRG', '.GRRRRRyyRRRRRG.', '..GGRRPRRPRRGG..', '....GGGGGGGG....'],
  packet: ['..RRRRRRRRRRRR..', '..RPPPPPPPPPPR..', '..RPRRRRRRRRPR..', '..RRPRRRRRRPRR..', '..RRRPRRRRPRRR..', '..RRRRPGGPRRRR..', '..RRRRGyyGRRRR..', '..RRRGyGGyGRRR..', '..RRRGyGGyGRRR..', '..RRRRGyyGRRRR..', '..RRRRRGGRRRRR..', '..RRRRRRRRRRRR..', '..RRRgggggRRRR..', '..RRRRRRRRRRRR..', '..RGGGGGGGGGGR..', '..QQQQQQQQQQQQ..'],
  coin: ['................', '.....GGGGGG.....', '...GGyyyyyyGG...', '..GyyGGGGGGyyG..', '..GyGGGGGGGGgG..', '.GyGGgggggGGGgG.', '.GyGGg...gGGGgG.', '.GyGGg...gGGGgG.', '.GyGGg...gGGGgG.', '.GyGGgggggGGGgG.', '.GyGGGGGGGGGGgG.', '..GyGGGGGGGGgG..', '..GyyGGGGGGggG..', '...GGggggggGG...', '.....GGGGGG.....', '................'],
  ketupat: Array.from({ length: 16 }, (_, y) => Array.from({ length: 16 }, (_, x) => { const u = x >> 2, v = y >> 2, on = (u + v) % 2, e = on ? y % 4 : x % 4; return on ? (e === 0 ? 'o' : e === 3 ? 'n' : 'm') : (e === 0 ? 'G' : e === 3 ? 'g' : 'o'); }).join('')),
  leaf: ['...oo...', '...mo...', '..mmo...', '..mmoo..', '..nmmo..', '..nmm...', '...nm...', '...n....'],
  bit: ['........', '.WWWWWW.', '.WWWWWa.', '.WWWWWa.', '.WWWWWa.', '.WWWWWa.', '.Waaaab.', '........'],
  white: Array(8).fill('WWWWWWWW'),
});
// letters of a machine: strokes on a grid of five by six, made up, the same each time
let seed = 11; const rnd = n => (seed = seed * 1103515245 + 12345 & 0x7fffffff, (seed >> 12) % n);
for (let k = 0; k < 16; k++) {
  const p = Array.from({ length: 16 }, () => Array(16).fill('.')), set = (x, y) => { for (let i = 0; i < 2; i++) for (let j = 0; j < 2; j++) p[2 + y * 2 + j][3 + x * 2 + i] = 'W'; };
  if (k < 4) ['01110100011000110001100010111000', '00100011000010000100001000111000', '01110100010001000100010001111100', '11110000010011000001000011111000'][k].slice(0, 30).split('').forEach((c, i) => c === '1' && set(i % 5, i / 5 | 0));
  else { for (let s = 0; s < 3 + rnd(2); s++) { const h = rnd(2), a = rnd(3), l = 2 + rnd(3), o = h ? rnd(6) : rnd(5); for (let i = 0; i < l + (h ? 0 : 1); i++) h ? a + i < 5 && set(a + i, o) : a + i < 6 && set(o, a + i); } }
  ART['glyph' + k] = p.map(r => r.join(''));
}
const ORDER = ['sand', 'firefly', 'paper', 'flame', 'cloud', 'bubble', 'kite', 'packet', 'coin', 'ketupat', 'leaf', 'bit', 'white', , , , ...Array.from({ length: 16 }, (_, k) => 'glyph' + k)], N = 128, sheet = Buffer.alloc(N * N * 4);
ORDER.forEach((name, i) => { const rows = ART[name], n = rows.length, f = 16 / n; for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const c = rows[y / f | 0]; if (c.length !== n) throw new Error(name + ': ' + c); sheet.writeUInt32BE(PAL[c[x / f | 0]] >>> 0, (((i >> 3) * 16 + y) * N + (i & 7) * 16 + x) * 4); } });
fs.writeFileSync(path.join(OUT, 'parts.png'), png(N, sheet));
if (process.argv[2]) { const F = 8, b = Buffer.alloc(N * F * N * F * 4); for (let y = 0; y < N * F; y++) for (let x = 0; x < N * F; x++) { const c = sheet.readUInt32BE(((y / F | 0) * N + (x / F | 0)) * 4); b.writeUInt32BE((c & 255 ? c : 0x3a4458ff) >>> 0, (y * N * F + x) * 4); } fs.writeFileSync(process.argv[2], png(N * F, b)); }
