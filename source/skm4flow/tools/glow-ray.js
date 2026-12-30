// Streaks of light, 16 by 64 pixels that repeat on all sides, for the walls and shafts of light in the special entrances: node tools/glow-ray.js
const fs = require('fs'), path = require('path'), zlib = require('zlib'), W = 16, H = 64;
const chunk = (type, data) => { const td = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(data.length + 12); out.writeUInt32BE(data.length); td.copy(out, 4); out.writeUInt32BE(zlib.crc32(td) >>> 0, data.length + 8); return out; };
let seed = 11; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const v = Array.from({ length: H }, () => new Float32Array(W));
for (let x = 0; x < W; x++) { const base = 0.5 + 0.22 * rnd(); for (let y = 0; y < H; y++) v[y][x] = base; }
// Streaks of one or two pixels, long ones that are a little brighter and short ones that are much brighter.
for (let i = 0; i < 46; i++) { const x = rnd() * W | 0, y = rnd() * H | 0, short = i % 3 === 0, l = short ? 3 + rnd() * 6 : 12 + rnd() * 26, add = short ? 0.32 : 0.16 * (rnd() < 0.35 ? -1 : 1), w = rnd() < 0.3 ? 2 : 1; for (let j = 0; j < l; j++) for (let k = 0; k < w; k++) v[(y + j) % H][(x + k) % W] += add; }
const raw = Buffer.alloc((W * 4 + 1) * H);
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const g = Math.round(Math.max(0.35, Math.min(1, v[y][x])) * 7) / 7 * 255 | 0, at = y * (W * 4 + 1) + 1 + x * 4; raw[at] = raw[at + 1] = raw[at + 2] = g; raw[at + 3] = 255; }
const head = Buffer.alloc(13); head.writeUInt32BE(W, 0); head.writeUInt32BE(H, 4); head[8] = 8; head[9] = 6;
fs.writeFileSync(path.join(__dirname, '../src/main/resources/assets/skm4flow/textures/fx/glow_ray.png'), Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]));
