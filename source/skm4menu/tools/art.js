// node tools/art.js: pictures of the mod. skins.png = both skins, the badge and a white spot on one 256 x 256 sheet; title.png = the logo.
const { execFileSync } = require('child_process'), path = require('path'), R = path.join(__dirname, '..'), O = path.join(R, 'skm4menu/src/main/resources/assets/skm4menu/textures'), A = f => path.join(R, 'assets', f);
const ff = a => execFileSync('ffmpeg', ['-y', '-v', 'error', ...a]);
ff(['-f', 'lavfi', '-i', 'color=black@0:s=256x256,format=rgba', '-i', A('mona_mcskin.png'), '-i', A('melly_mcskin.png'), '-i', A('badge.webp'), '-f', 'lavfi', '-i', 'color=white:s=16x16,format=rgba', '-filter_complex',
  '[1]format=rgba[a];[2]format=rgba[b];[3]format=rgba,scale=128:128:flags=area[c];[0][a]overlay=0:0:format=rgb[x];[x][b]overlay=64:0:format=rgb[y];[y][c]overlay=0:64:format=rgb[z];[z][4]overlay=240:240:format=rgb', '-frames:v', '1', path.join(O, 'skins.png')]);
ff(['-i', A('title.webp'), '-vf', 'format=rgba,scale=1024:-1:flags=lanczos', '-frames:v', '1', path.join(O, 'title.png')]);
// four pupils in white and dark blue, drawn here: no skin of a real player
const S = 256, px = execFileSync('ffmpeg', ['-v', 'error', '-i', path.join(O, 'skins.png'), '-f', 'rawvideo', '-pix_fmt', 'rgba', '-'], { maxBuffer: 1 << 24 });
const rect = (x, y, w, h, c) => { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) { const n = ((i * 7919 ^ j * 104729) >>> 3) % 5 - 2, o = (j * S + i) * 4; for (let q = 0; q < 3; q++) px[o + q] = Math.max(0, Math.min(255, (c >> 16 - 8 * q & 255) + n * 3)); px[o + 3] = 255; } };
/** Paints the sides of a box of the skin picture. rows: [from, to, colour] measured from the top. */
const box = (X, Y, u, v, w, h, d, top, rows) => { rect(X + u + d, Y + v, 2 * w, d, top); for (const [a, b, c] of rows) rect(X + u, Y + v + d + a, 2 * (w + d), b - a, c); };
const WHITE = 0xf1efe8, NAVY = 0x27407e, SHOE = 0x2b2523;
[[0x8d5b3c, 0x1e1512, 0], [0xc98f66, 0x2a1a12, 0], [0xb57a50, 0xf1efe8, 1], [0xe0ab80, 0x3a2215, 2]].forEach(([skin, hair, kind], k) => {
  const X = 128 + k % 2 * 64, Y = (k >> 1) * 64, girl = kind > 0;
  box(X, Y, 0, 0, 8, 8, 8, hair, [[0, 8, hair]]); rect(X + 8, Y + 8 + (kind === 1 ? 2 : 3), 8, kind === 1 ? 5 : 5, skin); if (kind === 1) { rect(X + 8, Y + 10, 1, 6, hair); rect(X + 15, Y + 10, 1, 6, hair); }
  if (kind === 0) for (const u of [4, 16]) rect(X + u, Y + 11, 4, 5, skin); if (kind === 2) rect(X + 8, Y + 11, 2, 1, hair), rect(X + 13, Y + 11, 3, 1, hair);
  for (const u of [9, 13]) { rect(X + u, Y + 12, 2, 1, 0xffffff); rect(X + u + (u === 9 ? 1 : 0), Y + 12, 1, 1, 0x20140f); } rect(X + 10, Y + 14, 4, 1, 0x7d2f2a); rect(X + 11, Y + 14, 2, 1, 0xffffff);
  box(X, Y, 16, 16, 8, 12, 4, WHITE, girl ? [[0, 12, NAVY]] : [[0, 10, WHITE], [10, 12, NAVY]]); if (girl) { rect(X + 23, Y + 20, 2, 3, WHITE); rect(X + 20, Y + 20, 1, 2, WHITE); rect(X + 27, Y + 20, 1, 2, WHITE); } else { rect(X + 23, Y + 20, 2, 6, NAVY); } rect(X + 25, Y + 23, 2, 2, 0xf2b01e);
  for (const [u, v] of [[40, 16], [32, 48]]) box(X, Y, u, v, 3, 12, 4, WHITE, kind === 1 ? [[0, 10, WHITE], [10, 12, skin]] : [[0, 5, WHITE], [5, 12, skin]]);
  for (const [u, v] of [[0, 16], [16, 48]]) box(X, Y, u, v, 4, 12, 4, NAVY, girl ? [[0, 6, NAVY], [6, 9, skin], [9, 11, WHITE], [11, 12, SHOE]] : [[0, 9, NAVY], [9, 11, WHITE], [11, 12, SHOE]]);
});
execFileSync('ffmpeg', ['-y', '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgba', '-s', '256x256', '-i', '-', '-frames:v', '1', path.join(O, 'skins.png')], { input: px });
