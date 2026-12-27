// Draws the written models without the game, the way Minecraft reads them, to check shapes, turns and textures. Run: node tools/preview.mjs <folder> [card.rgba 480x270] (needs ffmpeg)
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url'; import { execFileSync } from 'node:child_process';
import { png, textures } from './resources.mjs';
const R = path.join(path.dirname(fileURLToPath(import.meta.url)), '../src/main/resources'), A = path.join(R, 'assets/skm4tv'), OUT = process.argv[2] ?? '.';
const json = f => JSON.parse(fs.readFileSync(path.join(A, f)));
const film = n => { const b = fs.readFileSync(path.join(R, 'skm4tv/trailer.tv')); return { w: 426, h: 240, d: execFileSync('ffmpeg', ['-v', 'error', '-f', 'mjpeg', '-i', '-', '-f', 'rawvideo', '-pix_fmt', 'rgba', '-'], { input: b.subarray(b.readUInt32BE(28 + 4 * n), b.readUInt32BE(32 + 4 * n)), maxBuffer: 1e8 }) }; };
const tex = Object.fromEntries(Object.entries(textures).map(([k, p]) => ['skm4tv:block/' + k, { w: p.w, h: p.w, d: p.d }]));
const plain = f => { const d = new Uint8Array(1024); for (let i = 0; i < 256; i++) { const c = f(i % 16, i >> 4); d.set([c >> 16, c >> 8 & 255, c & 255, 255], i * 4); } return { w: 16, h: 16, d }; };
const wall = plain((x, y) => y % 8 === 7 || (x + (y >> 3) * 8) % 16 === 15 ? 0xb9a98a : 0xd8caa8), floor = plain((x, y) => y % 4 === 3 ? 0x5e4129 : 0x7d5a3a);

// Everything becomes boxes in the world with a way back into the model.
const add = (all, m, [bx, by, bz], turn) => {
  const model = m.elements ? m : json(m.model.replace('skm4tv:', 'models/') + '.json');
  for (const e of model.elements) {
    const r = e.rotation, a = r ? -r.angle * Math.PI / 180 : 0, t = turn * Math.PI / 180, c = Math.round(Math.cos(t)), s = Math.round(Math.sin(t));
    // World to model: back to the block, back by the turn of the block state (clockwise from above), back by the lean of the piece.
    const back = (p, dir) => { let [x, y, z] = dir ? p : [(p[0] - bx) * 16 - 8, (p[1] - by) * 16, (p[2] - bz) * 16 - 8];[x, z] = [x * c + z * s, -x * s + z * c]; if (!dir) { x += 8; z += 8; }
      if (r) { const [ox, oy] = dir ? [0, 0] : r.origin, dx = x - ox, dy = y - oy; x = ox + dx * Math.cos(a) - dy * Math.sin(a); y = oy + dx * Math.sin(a) + dy * Math.cos(a); } return [x, y, z]; };
    all.push({ from: e.from, to: e.to, faces: Object.fromEntries(Object.entries(e.faces).map(([k, f]) => [k, { uv: f.uv, t: tex[model.textures[f.texture.slice(1)]] }])), back });
  }
};
const cube = (all, b, t) => add(all, { elements: [{ from: [0, 0, 0], to: [16, 16, 16], faces: Object.fromEntries(['north', 'south', 'east', 'west', 'up', 'down'].map(f => [f, { uv: [0, 0, 16, 16], texture: '#a' }])) }], textures: { a: t } }, b, 0);
tex[wall] = wall; const state = (name, want) => Object.entries(json(`blockstates/${name}.json`).variants).find(([k]) => k === want)[1];

// The same sums as Glass.java and View.java.
const px = (f, x, d) => f === 'north' ? 1 - x / 16 : f === 'south' ? x / 16 : f === 'east' ? 1 - d / 16 : d / 16, pz = (f, x, d) => f === 'north' ? d / 16 : f === 'south' ? 1 - d / 16 : f === 'east' ? 1 - x / 16 : x / 16;
const GLASS = { small: [2, 3, 13, 11, 2], wall: [-14, 5, 30, 30, 13], stand: [-14, 5, 30, 30, 6.5] };
const picture = (kind, f, b, t) => { const [x0, y0, x1, y1, deep] = GLASS[kind], k = Math.min((x1 - x0) / 16, (y1 - y0) / 9), cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, d = deep - 0.15; return { t, p: [0, 1, 2, 3].map(i => { const x = cx + (i < 2 ? -8 : 8) * k, y = cy + (i === 0 || i === 3 ? 4.5 : -4.5) * k; return [b[0] + px(f, x, d), b[1] + y / 16, b[2] + pz(f, x, d)]; }) }; };
const CCW = { north: [-1, 0], south: [1, 0], east: [0, -1], west: [0, 1] };
const tv = (s, f, b, t) => { const v = state('tv', 'facing=' + f); add(s.boxes, v, b, v.y ?? 0); if (t) s.shots.push(picture('small', f, b, t)); };
const bigTv = (s, f, b, stands, t) => { for (let p = 0; p < 6; p++) { const v = state('big_tv', `facing=${f},part=${p},stands=${stands}`), c = p % 3 - 1; add(s.boxes, v, [b[0] + CCW[f][0] * c, b[1] + Math.floor(p / 3), b[2] + CCW[f][1] * c], v.y ?? 0); } if (t) s.shots.push(picture(stands ? 'stand' : 'wall', f, b, t)); };

const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]], dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2], cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], unit = a => { const l = Math.hypot(...a); return a.map(v => v / l); };
const LIGHT = { up: 1, down: 0.5, north: 0.8, south: 0.8, east: 0.6, west: 0.6 };
const sample = (t, u, v) => { const x = Math.min(t.w - 1, Math.max(0, Math.floor(u * t.w))), y = Math.min(t.h - 1, Math.max(0, Math.floor(v * t.h))), i = (y * t.w + x) * 4; return [t.d[i], t.d[i + 1], t.d[i + 2]]; };
const ray = (s, o, d) => {
  let best = 1e9, col = [150, 180, 215];
  for (const b of s.boxes) {
    const p = b.back(o), q = b.back(d, true); let near = -1e9, far = 1e9, side = 0;
    for (let i = 0; i < 3; i++) { if (Math.abs(q[i]) < 1e-12) { if (p[i] < b.from[i] || p[i] > b.to[i]) { near = 1; far = 0; } continue; } let a = (b.from[i] - p[i]) / q[i], c = (b.to[i] - p[i]) / q[i]; if (a > c) [a, c] = [c, a]; if (a > near) { near = a; side = i; } if (c < far) far = c; }
    // Directions are not scaled into the model, so its distances are 16 times as long.
    const real = near / 16; if (near > far || near <= 0 || real >= best) continue;
    const neg = q[side] > 0, f = side === 0 ? (neg ? 'west' : 'east') : side === 1 ? (neg ? 'down' : 'up') : neg ? 'north' : 'south', face = b.faces[f]; if (!face?.t) continue;
    const h = p.map((v, i) => (v + q[i] * near - b.from[i]) / (b.to[i] - b.from[i])), [u, v] = f === 'north' ? [1 - h[0], 1 - h[1]] : f === 'south' ? [h[0], 1 - h[1]] : f === 'east' ? [1 - h[2], 1 - h[1]] : f === 'west' ? [h[2], 1 - h[1]] : f === 'up' ? [h[0], h[2]] : [h[0], 1 - h[2]];
    best = real; const c = sample(face.t, (face.uv[0] + (face.uv[2] - face.uv[0]) * u) / 16, (face.uv[1] + (face.uv[3] - face.uv[1]) * v) / 16); col = c.map(x => x * LIGHT[f] * 0.95);
  }
  for (const { t, p } of s.shots) {
    const ex = sub(p[3], p[0]), ey = sub(p[1], p[0]), n = cross(ey, ex), k = dot(n, d); if (k >= 0) continue; // the back is not drawn
    const a = dot(sub(p[0], o), n) / k; if (a <= 0 || a >= best) continue; const h = sub(o.map((v, i) => v + d[i] * a), p[0]), u = dot(h, ex) / dot(ex, ex), v = dot(h, ey) / dot(ey, ey); if (u < 0 || u > 1 || v < 0 || v > 1) continue;
    best = a; col = sample(t, u, v);
  }
  return col;
};
const shoot = (s, eye, at, w, h, fov = 60) => { const f = unit(sub(at, eye)), r = unit(cross(f, [0, 1, 0])), u = cross(r, f), k = Math.tan(fov * Math.PI / 360), out = new Uint8Array(w * h * 4); for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const c = [0, 0, 0]; for (const [i, j] of [[0.25, 0.25], [0.75, 0.75], [0.75, 0.25], [0.25, 0.75]]) { const a = ((x + i) / w * 2 - 1) * k * w / h, b = (1 - (y + j) / h * 2) * k, e = ray(s, eye, unit(f.map((v, q) => v + r[q] * a + u[q] * b))); for (let q = 0; q < 3; q++) c[q] += e[q] / 4; } out.set([...c.map(v => Math.min(255, v)), 255], (y * w + x) * 4); } return out; };
const save = (n, w, h, d) => { fs.writeFileSync(path.join(OUT, n), png(w, h, d)); console.log(n); };

const card = process.argv[3] ? { w: 480, h: 270, d: fs.readFileSync(process.argv[3]).subarray(0, 480 * 270 * 4) } : film(700);
// A room: the big TV on the wall, the small one on a table, one big one on its feet that is off.
{
  const s = { boxes: [], shots: [] }; for (let x = -4; x < 6; x++) { for (let z = 0; z < 6; z++) cube(s.boxes, [x, -1, z], floor); for (let y = 0; y < 5; y++) cube(s.boxes, [x, y, -1], wall); } cube(s.boxes, [3, 0, 1], floor);
  bigTv(s, 'south', [0, 1, 0], false, film(2050)); tv(s, 'south', [3, 1, 1], card); bigTv(s, 'east', [-3, 0, 2], true, null);
  save('room.png', 960, 540, shoot(s, [1.4, 2.3, 5.6], [0.5, 1.5, 0], 960, 540, 66));
}
// From every side: all four directions from the front, and the backs.
{
  const w = 320, h = 200, all = new Uint8Array(w * 4 * h * 3 * 4), F = { north: [0, -1], south: [0, 1], east: [1, 0], west: [-1, 0] };
  Object.entries(F).forEach(([f, [dx, dz]], i) => [['big', true, 1], ['big', false, -1], ['small', true, 1]].forEach(([kind, stands, front], j) => {
    const s = { boxes: [], shots: [] }, t = film(2050); kind === 'big' ? bigTv(s, f, [0, 0, 0], stands, t) : tv(s, f, [0, 0, 0], t);
    const k = kind === 'big' ? 3.4 : 1.7, d = shoot(s, [0.5 + dx * k * front - dz * k * 0.35, kind === 'big' ? 1.6 : 1.1, 0.5 + dz * k * front + dx * k * 0.35], [0.5, kind === 'big' ? 1 : 0.5, 0.5], w, h, 55);
    for (let y = 0; y < h; y++) all.set(d.subarray(y * w * 4, (y + 1) * w * 4), ((j * h + y) * w * 4 + i * w) * 4);
  }));
  save('sides.png', w * 4, h * 3, all);
}
