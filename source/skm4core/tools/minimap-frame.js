/* Draws the SKM4 frame for Xaero's minimap: the wooden notice board from the school hallway, with gold corners and red pins.
   Output goes to src/main/resources/assets/skm4core/textures/gui/minimap_frame.png (used by MinimapFrameMixin).
   node minimap-frame.js <stock minimap_frame.png> <output png> [preview png]
   Needs ffmpeg. Only the textured frame ("Default" in Xaero's settings) is changed. The two coloured frames stay as they are. */
const fs = require('fs'), path = require('path'), zlib = require('zlib'), { execFileSync } = require('child_process');
const [, , SRC, OUT, PREVIEW] = process.argv;

const CRC = Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = CRC[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(b.length + 8); o.writeUInt32BE(d.length, 0); b.copy(o, 4); o.writeUInt32BE(crc(b), b.length + 4); return o; };
class Img {
  constructor(w, h, d) { this.w = w; this.h = h; this.d = d || Buffer.alloc(w * h * 4); }
  static read(f, w, h) { return new Img(w, h, execFileSync('ffmpeg', ['-v', 'error', '-i', f, '-f', 'rawvideo', '-pix_fmt', 'rgba', '-'])); }
  set(x, y, c, a = 255) { if (x < 0 || y < 0 || x >= this.w || y >= this.h) return; const n = parseInt(c.slice(1), 16); this.d.set([n >> 16, n >> 8 & 255, n & 255, a], (y * this.w + x) * 4); }
  clear(x, y, w, h) { for (let j = y; j < y + h; j++) this.d.fill(0, (j * this.w + x) * 4, (j * this.w + x + w) * 4); }
  blit(src, sx, sy, w, h, dx, dy) { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) { const s = ((sy + j) * src.w + sx + i) * 4, t = ((dy + j) * this.w + dx + i) * 4, a = src.d[s + 3] / 255; if (!a) continue; for (let k = 0; k < 3; k++) this.d[t + k] = Math.round(src.d[s + k] * a + this.d[t + k] * (1 - a)); this.d[t + 3] = Math.max(this.d[t + 3], src.d[s + 3]); } }
  png() { const raw = Buffer.alloc((this.w * 4 + 1) * this.h); for (let y = 0; y < this.h; y++) this.d.copy(raw, y * (this.w * 4 + 1) + 1, y * this.w * 4, (y + 1) * this.w * 4); const H = Buffer.alloc(13); H.writeUInt32BE(this.w, 0); H.writeUInt32BE(this.h, 4); H.set([8, 6, 0, 0, 0], 8); return Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'), chunk('IHDR', H), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]); }
}

/* Colours of the school menu: the notice board's wood, and the gold of the buttons. */
const EDGE = '#3d0d10', WOOD = { hi: '#b98250', mid: '#8a5a34', lo: '#6b4224', inner: '#4a2c17' }, BRASS = { hi: '#ffec8c', mid: '#f2b01e', lo: '#c2660f' };
const T = 6;                    // frame depth in pixels: 4 outside the map (as the stock frame), 2 over its rim
const BOARD = '#2b5fb4';        // the blue of the notice board, one line inside the wood
const PIN = { hi: '#f4614f', mid: '#d22b26', lo: '#8f1d18' };
const SHADOW = [70, 30];        // soft shadow the frame throws on the map

/* One pixel of the wooden strip. d = distance from the outside, s = position along the strip, under = the side that faces down. */
const grain = (s, d) => { const k = (s + d * 17) % 31; return k < 6 ? 1 : k > 12 && k < 20 ? -1 : 0; };   // short streaks, shifted per row
function wood(d, s, under) {
  if (d === 0 || d === T - 1) return d ? [WOOD.inner, 255] : [EDGE, 255];
  if (d === T) return [BOARD, 255];
  if (d > T) return d - T - 1 < SHADOW.length ? ['#140608', SHADOW[d - T - 1]] : null;
  const seam = s % 38 === 37, g = grain(s, d), [up, down] = under ? [WOOD.lo, WOOD.hi] : [WOOD.hi, WOOD.lo];
  if (seam) return [WOOD.inner, 255];
  if (d === 1) return [up, 255];
  if (d === T - 2) return [down, 255];
  return [g > 0 ? '#9a6840' : g < 0 ? '#7a4e2b' : WOOD.mid, 255];
}

/* Corner, 16 x 16, for the top left; the others are mirrored, but always lit from above. */
function corner(flipX, flipY) {
  const c = new Img(16, 16);
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const d = Math.min(x, y), p = wood(d, Math.max(x, y) + 1, x < y ? flipX : flipY);
    if (p) c.set(flipX ? 15 - x : x, flipY ? 15 - y : y, ...p);
  }
  const L = 11, W = 6;          // the brass plate: an L of 11 px, 6 px wide
  const inside = (x, y) => x >= 0 && y >= 0 && x < L && y < L && (x < W || y < W) && !(x + y === 0);
  for (let y = 0; y < L; y++) for (let x = 0; x < L; x++) {
    if (!inside(x, y)) continue;
    const rim = !inside(x - 1, y) || !inside(x + 1, y) || !inside(x, y - 1) || !inside(x, y + 1) || (x === W - 1 && y === W - 1 ? false : !inside(x + 1, y + 1) && x >= W - 1 && y >= W - 1);
    const px = flipX ? 15 - x : x, py = flipY ? 15 - y : y;
    const lit = flipY ? !inside(x, y + 2) : !inside(x, y - 2), dark = flipY ? !inside(x, y - 2) : !inside(x, y + 2);
    c.set(px, py, rim ? EDGE : lit ? BRASS.hi : dark ? BRASS.lo : BRASS.mid);
  }
  const ox = flipX ? 11 : 2, oy = flipY ? 11 : 2;   // one red push pin, as on the notice board
  [['hi', 'mid', null], ['mid', 'mid', 'lo'], [null, 'lo', null]].forEach((r, y) => r.forEach((k, x) => k && c.set(ox + x, oy + y, PIN[k])));
  return c;
}

const f = Img.read(SRC, 256, 256);
/* Long strips. Xaero's reads them 16 px deep: top at y 0, bottom at y 16, left at x 0 / 32, right at x 16 / 48. */
f.clear(0, 0, 226, 32);
for (let s = 0; s < 226; s++) for (let d = 0; d < 16; d++) { const p = wood(d, s), q = wood(d, s + 13, true); if (!p) continue; f.set(s, d, ...p); f.set(s, 31 - d, ...q); }
f.clear(0, 97, 64, 113);
for (let s = 0; s < 113; s++) for (let d = 0; d < 16; d++) { const p = wood(d, s), q = wood(d, s + 13, true); if (!p) continue; for (const u of [0, 32]) { f.set(u + d, 97 + s, ...p); f.set(u + 31 - d, 97 + s, ...q); } }
f.clear(192, 97, 16, 64);
[[0, 0], [1, 0], [0, 1], [1, 1]].forEach(([x, y], i) => { const c = corner(x, y); for (let j = 0; j < 16; j++) c.d.copy(f.d, ((97 + i * 16 + j) * 256 + 192) * 4, j * 64, j * 64 + 64); });
/* Round map: a 4 px ring. Two pieces next to each other in the picture, with a 1 px gap. */
f.clear(0, 210, 137, 4); f.clear(138, 210, 105, 4);
const ring = [EDGE, WOOD.hi, WOOD.mid, WOOD.inner];
for (const [x0, w] of [[0, 137], [138, 105]]) for (let s = 0; s < w; s++) {
  const brass = s % 34 < 5;
  ring.forEach((c, d) => f.set(x0 + s, 210 + d, d === 0 || d === 3 ? c : brass ? (s % 34 === 0 || s % 34 === 4 ? EDGE : d === 1 ? BRASS.hi : BRASS.lo) : grain(s, d) < 0 ? WOOD.lo : c));
}
fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, f.png());

if (PREVIEW) {                  // the square frame put together the way the game does it, on a plain green map
  const size = 110, box = size + 8, p = new Img(box, box), end = box - 16;
  for (let y = 4; y < box - 4; y++) for (let x = 4; x < box - 4; x++) p.set(x, y, (x >> 3) + (y >> 3) & 1 ? '#5d8a3c' : '#6b9a46');
  p.blit(f, 0, 0, end - 16, 16, 16, 0); p.blit(f, 0, 16, end - 16, 16, 16, end); p.blit(f, 0, 97, 16, end - 16, 0, 16); p.blit(f, 16, 97, 16, end - 16, end, 16);
  [[0, 0], [end, 0], [0, end], [end, end]].forEach(([x, y], i) => p.blit(f, 192, 97 + i * 16, 16, 16, x, y));
  fs.writeFileSync(PREVIEW, p.png());
}
