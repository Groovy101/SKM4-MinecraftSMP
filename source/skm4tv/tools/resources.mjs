// Writes the textures, models, block states, recipes, loot tables, tags, sounds and texts. Run: node tools/resources.mjs
import fs from 'node:fs'; import path from 'node:path'; import zlib from 'node:zlib'; import { fileURLToPath } from 'node:url';
const R = path.join(path.dirname(fileURLToPath(import.meta.url)), '../src/main/resources');
const put = (f, x) => { f = path.join(R, f); fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, typeof x === 'string' || Buffer.isBuffer(x) ? x : JSON.stringify(x, null, 2) + '\n'); };

// ---- pictures ----
const crc = b => { let c = ~0; for (const x of b) { c ^= x; for (let i = 0; i < 8; i++) c = c >>> 1 ^ (c & 1 ? 0xedb88320 : 0); } return ~c >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(b.length + 8); o.writeUInt32BE(d.length); b.copy(o, 4); o.writeUInt32BE(crc(b), b.length + 4); return o; };
export const png = (w, h, rgba) => { const head = Buffer.alloc(13); head.writeUInt32BE(w, 0); head.writeUInt32BE(h, 4); head[8] = 8; head[9] = 6; const raw = Buffer.alloc((w * 4 + 1) * h); for (let y = 0; y < h; y++) Buffer.from(rgba.buffer, rgba.byteOffset + y * w * 4, w * 4).copy(raw, y * (w * 4 + 1) + 1); return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]); };
let seed = 7; const rnd = () => (seed = seed * 1103515245 + 12345 >>> 0) / 2 ** 32;
class Pic {
  constructor(side) { this.w = side; this.d = new Uint8Array(side * side * 4); }
  dot(x, y, c, a = 255) { if (x < 0 || y < 0 || x >= this.w || y >= this.w) return; this.d.set([c >> 16 & 255, c >> 8 & 255, c & 255, a], (y * this.w + x) * 4); }
  get(x, y) { const i = (y * this.w + x) * 4; return this.d[i] << 16 | this.d[i + 1] << 8 | this.d[i + 2]; }
  fill(x, y, w, h, c) { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) this.dot(i, j, typeof c === 'function' ? c(i, j) : c); return this; }
}
const shade = (c, k) => { const f = v => Math.max(0, Math.min(255, Math.round(v * k))); return f(c >> 16 & 255) << 16 | f(c >> 8 & 255) << 8 | f(c & 255); };
const WOOD = 0x8a5a33, CREAM = 0xf4ead0, DARK = 0x2a1a16, GOLD = 0xf2b01e;
// Boards that lie on their sides, with a seam now and then and a little grain.
const wood = (x, y) => shade(WOOD, (y % 8 === 7 ? 0.68 : y % 8 === 0 ? 1.1 : 0.94 + 0.05 * Math.sin(y * 2.3 + Math.floor(x / 5))) * (rnd() < 0.12 ? 0.88 : 1) * (x % 16 === (y % 16 < 8 ? 11 : 4) && y % 8 !== 7 ? 0.8 : 1));
const cream = (x, y) => shade(CREAM, rnd() < 0.08 ? 0.96 : 1);
// Dark glass with a faint reflection of a window. w, h: its size; the light comes from the left above.
const glass = (x0, y0, w, h) => (x, y) => {
  const u = (x - x0) / w, v = (y - y0) / h, s = u * 1.6 + v * 0.9, band = s > 0.42 && s < 0.6 ? 1 : s > 0.68 && s < 0.74 ? 0.7 : 0, edge = Math.min(x - x0, y - y0, x0 + w - 1 - x, y0 + h - 1 - y) === 0;
  const k = 1 + band * 0.45 * (1 - v) + (edge ? -0.25 : 0);
  return shade(0x1c222b, k);
};
const T = {};
T.tv_wood = new Pic(16).fill(0, 0, 16, 16, wood);
T.tv_cream = new Pic(16).fill(0, 0, 16, 16, cream);
T.tv_dark = new Pic(16).fill(0, 0, 16, 16, () => shade(0x3a2a24, 0.94 + rnd() * 0.12));
T.tv_gold = new Pic(16).fill(0, 0, 16, 16, () => shade(GOLD, 0.94 + rnd() * 0.1));
T.tv_metal = new Pic(16).fill(0, 0, 16, 16, () => shade(0xb9b4ac, 0.92 + rnd() * 0.12));
T.tv_back = new Pic(16).fill(0, 0, 16, 16, (x, y) => x > 3 && x < 12 && y > 4 && y < 12 && y % 2 ? 0x1c120f : shade(0x4a3228, 0.95 + rnd() * 0.1));
// The front as seen by whoever stands before it, 16 x 16: wooden edge, cream frame, glass, a strip with the slits of the loudspeaker.
{
  const p = T.tv_front = new Pic(16).fill(0, 0, 16, 16, wood);
  p.fill(1, 4, 14, 10, cream);
  for (let x = 1; x < 15; x++) { p.dot(x, 4, 0xfff8e6); p.dot(x, 13, 0xd8c79f); }
  p.fill(2, 5, 11, 8, glass(2, 5, 11, 8));
  for (const y of [10, 12]) p.fill(13, y, 2, 1, 0xa8926a);
}
// The big one, 46 x 28 at 1, 1 of a sheet of 64 x 64: thin wooden frame, glass, cream strip below with a gold light and slits.
{
  const p = T.big_tv_front = new Pic(64).fill(0, 0, 64, 64, DARK);
  p.fill(1, 1, 46, 28, (x, y) => shade(wood(x, y), 0.92));
  p.fill(1, 27, 46, 2, cream); p.fill(1, 28, 46, 1, 0xd8c79f);
  p.fill(2, 2, 44, 25, glass(2, 2, 44, 25));
  p.fill(23, 27, 2, 1, GOLD);
  for (let x = 4; x < 15; x += 2) { p.dot(x, 27, 0xa8926a); p.dot(47 - x, 27, 0xa8926a); }
}
export const textures = T;

// ---- shapes, in sixteenths, as somebody sees them who stands before the TV: x from the left edge of the main block, y up, z from the front to the back ----
// The place of the glass is also in Glass.java, and the outlines are in TvBlock.java and BigTvBlock.java.
const box = (from, to, all, own = {}, extra = {}) => ({ from, to, faces: Object.fromEntries(['front', 'back', 'left', 'right', 'top', 'bottom'].map(f => [f, own[f] === undefined ? all : own[f]]).filter(([, t]) => t)), ...extra });
export const small = [
  box([0, 1, 2], [16, 13, 12], 'tv_wood', { front: 'tv_front' }),
  box([3, 3, 12], [13, 11, 14], 'tv_dark', { front: null, back: 'tv_back' }),
  box([1, 11, 1], [15, 12, 2], 'tv_cream', { front: 'tv_front', back: null }),
  box([1, 2, 1], [15, 3, 2], 'tv_cream', { front: 'tv_front', back: null }),
  box([1, 3, 1], [2, 11, 2], 'tv_cream', { front: 'tv_front', back: null, top: null, bottom: null }),
  box([13, 3, 1], [15, 11, 2], 'tv_cream', { front: 'tv_front', back: null, top: null, bottom: null }),
  box([13.5, 9, 0.5], [14.5, 10, 1], 'tv_gold', { back: null }),
  box([13.5, 7, 0.5], [14.5, 8, 1], 'tv_dark', { back: null }),
  ...[[2, 3], [12, 3], [2, 9], [12, 9]].map(([x, z]) => box([x, 0, z], [x + 2, 1, z + 2], 'tv_dark', { top: null })),
  box([6.5, 13, 6], [9.5, 13.5, 8], 'tv_dark', { bottom: null }),
  box([7.75, 13.5, 6.75], [8.25, 17, 7.25], 'tv_metal', {}, { lean: 45, about: [8, 13.5, 7] }),
  box([7.75, 13.5, 6.75], [8.25, 17, 7.25], 'tv_metal', {}, { lean: -45, about: [8, 13.5, 7] }),
];
const flat = (d, stands) => [
  box([-15, 3, d], [31, 31, d + 3], 'tv_wood', { front: 'big_tv_front', back: 'tv_dark' }),
  box([-15, 30, d - 0.5], [31, 31, d], 'tv_wood', { front: 'big_tv_front', back: null }),
  box([-15, 3, d - 0.5], [31, 5, d], 'tv_cream', { front: 'big_tv_front', back: null }),
  box([-15, 5, d - 0.5], [-14, 30, d], 'tv_wood', { front: 'big_tv_front', back: null, top: null, bottom: null }),
  box([30, 5, d - 0.5], [31, 30, d], 'tv_wood', { front: 'big_tv_front', back: null, top: null, bottom: null }),
  ...(stands ? [-9, 20].flatMap(x => [box([x, 0, 4], [x + 5, 1, 12], 'tv_wood'), box([x + 1.5, 1, 7], [x + 3.5, 3, 9], 'tv_dark', { top: null, bottom: null })]) : []),
];
export const big = { wall: flat(13, false), stand: flat(6.5, true) };

// A model faces north, where x runs from the right to the left of the viewer.
const NAMES = { front: 'north', back: 'south', left: 'east', right: 'west', top: 'up', bottom: 'down' };
const num = v => Math.round(v * 1000) / 1000;
/** uv in sixteenths of the texture. The fronts are one drawing for the whole TV, everything else repeats in every block. ox, oy: the part of the big TV. */
export const uv = (face, tex, [x0, y0, z0], [x1, y1, z1], ox = 0, oy = 0) => {
  if (tex === 'big_tv_front') return [(x0 + ox + 16) / 4, (32 - y1 - oy) / 4, (x1 + ox + 16) / 4, (32 - y0 - oy) / 4];
  const r = face === 'front' ? [x0, 16 - y1, x1, 16 - y0] : face === 'back' ? [16 - x1, 16 - y1, 16 - x0, 16 - y0] : face === 'left' ? [16 - z1, 16 - y1, 16 - z0, 16 - y0] : face === 'right' ? [z0, 16 - y1, z1, 16 - y0] : face === 'top' ? [16 - x1, z0, 16 - x0, z1] : [16 - x1, 16 - z1, 16 - x0, 16 - z0];
  // Pieces that stick out of their block, in the picture of the item: from the start of the texture again.
  for (const i of [0, 1]) { const span = Math.min(16, r[i + 2] - r[i]), a = ((r[i] % 16) + 16) % 16, s = a + span > 16 ? 0 : a; r[i] = s; r[i + 2] = s + span; }
  return r;
};
const element = (b, ox = 0, oy = 0) => {
  const [x0, y0, z0] = b.from, [x1, y1, z1] = b.to, e = { from: [16 - x1, y0, z0].map(num), to: [16 - x0, y1, z1].map(num) };
  if (b.lean) e.rotation = { angle: b.lean, axis: 'z', origin: [16 - b.about[0], b.about[1], b.about[2]] };
  e.faces = {};
  for (const [f, t] of Object.entries(b.faces)) { e.faces[NAMES[f]] = { uv: uv(f, t, b.from, b.to, ox, oy).map(num), texture: '#' + t }; if (f === 'back' && z1 === 16) e.faces.south.cullface = 'south'; }
  return e;
};
const model = (list, ox, oy, more = {}) => { const used = [...new Set(list.flatMap(b => Object.values(b.faces)))]; return { parent: 'block/block', textures: { particle: 'skm4tv:block/tv_wood', ...Object.fromEntries(used.map(t => [t, 'skm4tv:block/' + t])) }, ...more, elements: list.map(b => element(b, ox, oy)) }; };
/** What of the big TV lies in one part; no faces where it was cut. */
export const cut = (list, part) => {
  const ox = (part % 3 - 1) * 16, oy = Math.floor(part / 3) * 16, all = [];
  for (const b of list) {
    const from = [Math.max(0, b.from[0] - ox), Math.max(0, b.from[1] - oy), b.from[2]], to = [Math.min(16, b.to[0] - ox), Math.min(16, b.to[1] - oy), b.to[2]];
    if (from[0] >= to[0] || from[1] >= to[1]) continue;
    const faces = { ...b.faces };
    if (b.from[0] - ox < 0) delete faces.left; if (b.to[0] - ox > 16) delete faces.right; if (b.from[1] - oy < 0) delete faces.bottom; if (b.to[1] - oy > 16) delete faces.top;
    all.push({ ...b, from, to, faces });
  }
  return [all, ox, oy];
};
export const displays = {
  tv: { gui: { rotation: [24, 206, 0], translation: [0, 0.6, 0], scale: [0.68, 0.68, 0.68] } },
  big_tv: {
    gui: { rotation: [14, 206, 0], translation: [0, -2.6, 0], scale: [0.34, 0.34, 0.34] }, ground: { translation: [0, 1, 0], scale: [0.16, 0.16, 0.16] }, fixed: { rotation: [0, 180, 0], translation: [0, -2.6, -3], scale: [0.33, 0.33, 0.33] }, head: { translation: [0, 6, 0], scale: [0.4, 0.4, 0.4] },
    thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 1.5, 0], scale: [0.2, 0.2, 0.2] }, firstperson_righthand: { rotation: [0, 200, 0], translation: [0, 0, 0], scale: [0.22, 0.22, 0.22] }, firstperson_lefthand: { rotation: [0, 200, 0], translation: [0, 0, 0], scale: [0.22, 0.22, 0.22] },
  },
};

export const write = () => {
  fs.rmSync(path.join(R, 'data'), { recursive: true, force: true });
  for (const d of ['blockstates', 'models', 'textures', 'lang']) fs.rmSync(path.join(R, 'assets/skm4tv', d), { recursive: true, force: true });
  for (const [n, p] of Object.entries(T)) put(`assets/skm4tv/textures/block/${n}.png`, png(p.w, p.w, p.d));
  const TURN = { north: 0, east: 90, south: 180, west: 270 }, turned = (m, f) => TURN[f] ? { model: m, y: TURN[f] } : { model: m };
  put('assets/skm4tv/models/block/tv.json', model(small));
  put('assets/skm4tv/models/item/tv.json', { parent: 'skm4tv:block/tv', display: displays.tv });
  put('assets/skm4tv/blockstates/tv.json', { variants: Object.fromEntries(Object.keys(TURN).map(f => ['facing=' + f, turned('skm4tv:block/tv', f)])) });
  const states = {};
  for (const kind of ['wall', 'stand']) for (let p = 0; p < 6; p++) {
    put(`assets/skm4tv/models/block/big_tv_${kind}_${p}.json`, model(...cut(big[kind], p)));
    for (const f of Object.keys(TURN)) states[`facing=${f},part=${p},stands=${kind === 'stand'}`] = turned(`skm4tv:block/big_tv_${kind}_${p}`, f);
  }
  put('assets/skm4tv/blockstates/big_tv.json', { variants: states });
  put('assets/skm4tv/models/item/big_tv.json', model(big.stand, 0, 0, { display: displays.big_tv }));

  // ---- crafting, drops, tags ----
  const I = { tag: 'c:ingots/iron' }, G = { tag: 'c:glass_blocks/colorless' }, D = { item: 'minecraft:redstone' }, P = { tag: 'minecraft:planks' };
  const recipes = { tv: [['PIP', 'PGP', 'PDP'], { P, I, G, D }], big_tv: [['III', 'GGG', 'PDP'], { I, G, P, D }] };
  for (const [id, [pattern, key]] of Object.entries(recipes)) {
    put(`data/skm4tv/recipe/${id}.json`, { type: 'minecraft:crafting_shaped', category: 'misc', pattern, key, result: { id: 'skm4tv:' + id, count: 1 } });
    put(`data/skm4tv/advancement/recipes/decorations/${id}.json`, { parent: 'minecraft:recipes/root', criteria: { has: { conditions: { items: [{ items: 'minecraft:redstone' }] }, trigger: 'minecraft:inventory_changed' }, known: { conditions: { recipe: 'skm4tv:' + id }, trigger: 'minecraft:recipe_unlocked' } }, requirements: [['known', 'has']], rewards: { recipes: ['skm4tv:' + id] } });
    // The big TV drops one item, from its main part. No chance of losing it in an explosion.
    put(`data/skm4tv/loot_table/blocks/${id}.json`, { type: 'minecraft:block', pools: [{ rolls: 1, entries: [{ type: 'minecraft:item', name: 'skm4tv:' + id }], ...(id === 'big_tv' ? { conditions: [{ condition: 'minecraft:block_state_property', block: 'skm4tv:big_tv', properties: { part: '1' } }] } : {}) }], random_sequence: 'skm4tv:blocks/' + id });
  }
  put('data/minecraft/tags/block/mineable/axe.json', { replace: false, values: ['skm4tv:tv', 'skm4tv:big_tv'] });
  // Moving machines would take single parts of it along.
  for (const t of ['create/tags/block/non_movable', 'c/tags/block/relocation_not_supported']) put(`data/${t}.json`, { replace: false, values: ['skm4tv:big_tv'] });

  // ---- sound and words ----
  put('assets/skm4tv/sounds.json', { trailer: { subtitle: 'subtitles.skm4tv.trailer', sounds: [{ name: 'skm4tv:trailer', stream: true, attenuation_distance: 16 }] } });
  const lang = { 'block.skm4tv.tv': 'TV', 'block.skm4tv.big_tv': 'Big TV', 'subtitles.skm4tv.trailer': 'TV plays the SKM4 trailer' };
  const add = (p, o) => { for (const k in o) lang[`${p}.skm4tv.${k}`] = o[k]; };
  add('msg', { no_room: 'The Big TV needs free space 3 blocks wide and 2 high, where you may build.', jailed: "You can't use the TV while you are arrested or in jail.", locked: 'The owner has locked this TV.', not_yours: 'Only the owner of this TV can do that.', bad_link: 'This is not a YouTube video or a Twitch channel.', links_off: 'Only operators can set links on this server.', no_cameras: 'You are not allowed to see the cameras.' });
  add('gui', {
    title: 'TV remote', owner: 'Owner: %s', no_owner: 'Server TV', 'power.on': 'Power: ON', 'power.off': 'Power: OFF', locked: 'Locked', open: 'Unlocked', 'locked.tip': 'Only the owner and admins can use this remote. Click to unlock.', 'open.tip': 'Everybody nearby can use this remote. Click to lock.',
    'channel.1': '1 Trailer', 'channel.2': '2 YouTube', 'channel.3': '3 Twitch', 'channel.4': '4 CCTV', 'watch.short': "IN BROWSER", 'cameras': "CAMERAS", 'cctv': "This TV shows the cameras paired with it. Everybody nearby sees the picture.", 'cctv.none': "The cameras are not on this server.", 'play.press': "PLAY ON THE TV", 'play.loading': "LOADING %s%%", 'play.wait': "LOADING...", 'play.on': "TV VIDEO: ON", 'play.off': "TV VIDEO: OFF", 'play.failed': "NO VIDEO (SEE LOG)", 'play.retry': "TRY AGAIN", 'play.tip': "Video on the TV itself, only in your game. The first time, a browser of about 124 MB is loaded. YouTube and Twitch then see your internet address, as when you watch in your browser.", volume: 'Volume: %s%%', music: 'Music: "The Great Sea" and "Goliath" by Scott Buckley, CC-BY 4.0, www.scottbuckley.com.au',
    'nothing.mine': 'Nothing on this channel yet. Paste a link below.', nothing: 'Nothing on this channel yet. The owner can add a link.', watch: 'WATCH IN YOUR BROWSER', field: 'Paste a YouTube link or a Twitch name', hint: 'YouTube link or Twitch name', set: 'Set',
    empty: 'Paste a link or type a Twitch name first.', bad: 'This does not work. Paste a link to one YouTube video, or a Twitch channel name.', 'done.video': 'Sent: YouTube video %s', 'done.name': 'Sent: Twitch channel %s', is_locked: 'The owner has locked this TV.', only_owner: 'Only the owner can change the link.',
  });
  add('card', {
    'channel.1': 'CH 1', 'channel.2': 'YOUTUBE', 'channel.3': 'TWITCH', 'channel.4': "CCTV", 'no_signal.title': "NO SIGNAL", live: 'LIVE', watch: "Right-click, then press WATCH", no_picture: "No picture. Right-click, then WATCH", offline: "Not live right now",
    'trailer.title': 'SKM4 TRAILER', 'trailer.text': 'Come closer to watch', 'off.title': 'SKM4 TRAILER', 'off.text': 'The film is off in your settings', 'no_trailer.title': 'NO TRAILER', 'no_trailer.text': 'The film is missing',
    'no_video.title': 'YOUTUBE', 'no_video.text': 'No video set yet', 'video.title': 'YOUTUBE', 'video.text': "Right-click to watch", 'no_name.title': 'TWITCH', 'no_name.text': 'No channel set yet', 'name.title': 'TWITCH', 'name.text': "Right-click to watch",
  });
  put('assets/skm4tv/lang/en_us.json', lang);
  console.log(`${Object.keys(T).length} textures, ${Object.keys(lang).length} words`);
};
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) write();
