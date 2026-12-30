// The soft light of glow.png in 32 by 32 squares and seven steps, for the special entrances: node tools/glow-pixels.js (needs ffmpeg)
const fs = require('fs'), path = require('path'), zlib = require('zlib'), { execFileSync } = require('child_process'), DIR = path.join(__dirname, '../src/main/resources/assets/skm4flow/textures/fx');
const chunk = (type, data) => { const td = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(data.length + 12); out.writeUInt32BE(data.length); td.copy(out, 4); out.writeUInt32BE(zlib.crc32(td) >>> 0, data.length + 8); return out; };
const png = (n, d) => { const raw = Buffer.alloc((n * 4 + 1) * n), ih = Buffer.alloc(13); for (let y = 0; y < n; y++) d.copy(raw, y * (n * 4 + 1) + 1, y * n * 4, (y + 1) * n * 4); ih.writeUInt32BE(n, 0); ih.writeUInt32BE(n, 4); ih[8] = 8; ih[9] = 6; return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]); };
const soft = execFileSync('ffmpeg', ['-v', 'error', '-i', path.join(DIR, 'glow.png'), '-f', 'rawvideo', '-pix_fmt', 'rgba', '-']), N = 32, F = 64 / N, STEPS = 7, out = Buffer.alloc(N * N * 4);
for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
  let sum = 0;
  for (let i = 0; i < F * F; i++) { const at = ((y * F + (i / F | 0)) * 64 + x * F + i % F) * 4; sum += soft[at] * soft[at + 3] / 255; }
  const v = Math.round(sum / F / F / 255 * STEPS) / STEPS * 255 | 0;
  out.writeUInt32BE(((v << 24 | v << 16 | v << 8 | 255) >>> 0), (y * N + x) * 4);
}
fs.writeFileSync(path.join(DIR, 'glow_pixels.png'), png(N, out));
