// Synthesises the small UI sounds used by the give-money panel.
//   node tools/ui-sounds.js
// Writes 44.1 kHz mono 16-bit WAVs to a temp folder, converts them with ffmpeg (libvorbis -q:a 5) to
// src/main/resources/assets/skm4core/sounds/ui_detent.ogg and ui_key.ogg. Seeded noise: same output every run.
const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');

const SR = 44100;
const OUT = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'skm4core', 'sounds');
const PEAK = Math.pow(10, -6 / 20); // -6 dBFS

// Small seeded PRNG (mulberry32), so the noise is the same every run.
function rng(seed) {
  return () => {
    seed |= 0; seed = (seed + 0x6D2B79F5) | 0;
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

// RBJ biquad filter, applied in place.
function biquad(buf, type, f0, q) {
  const w = 2 * Math.PI * f0 / SR, cs = Math.cos(w), al = Math.sin(w) / (2 * q);
  let b0, b1, b2;
  if (type === 'hp') { b0 = (1 + cs) / 2; b1 = -(1 + cs); b2 = (1 + cs) / 2; }
  else if (type === 'bp') { b0 = al; b1 = 0; b2 = -al; }
  else { b0 = (1 - cs) / 2; b1 = 1 - cs; b2 = (1 - cs) / 2; } // lp
  const a0 = 1 + al, a1 = -2 * cs, a2 = 1 - al;
  let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
  for (let i = 0; i < buf.length; i++) {
    const x = buf[i];
    const y = (b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0;
    x2 = x1; x1 = x; y2 = y1; y1 = y; buf[i] = y;
  }
  return buf;
}

function noise(n, seed) {
  const r = rng(seed), b = new Float64Array(n);
  for (let i = 0; i < n; i++) b[i] = r() * 2 - 1;
  return b;
}

/** Exponential decay with time constant tau (s), a short linear attack, and a linear fade over the last fadeMs. */
function env(i, n, tau, attackMs, fadeMs) {
  const t = i / SR;
  let e = Math.exp(-t / tau);
  const att = attackMs / 1000 * SR;
  if (att > 0 && i < att) e *= i / att;
  const fade = fadeMs / 1000 * SR;
  if (i > n - fade) e *= Math.max(0, (n - i) / fade);
  return e;
}

function normalise(buf) {
  let m = 0;
  for (const v of buf) m = Math.max(m, Math.abs(v));
  const k = m > 0 ? PEAK / m : 0;
  for (let i = 0; i < buf.length; i++) buf[i] *= k;
  return buf;
}

// ui_detent: a scroll-wheel notch. 25 ms.
//  transient: white noise, high-pass 2 kHz (Q 0.7) then band-pass 5 kHz (Q 0.9), decay tau 1.0 ms (gone by ~4 ms), gain 1.0
//  body: sine 3.0 kHz + sine 4.6 kHz at 0.3, decay tau 3.5 ms (about -37 dB at 15 ms), gain 0.55, attack 0.15 ms
function detent() {
  const n = Math.round(0.025 * SR);
  const nz = biquad(biquad(noise(n, 1234), 'hp', 2000, 0.7), 'bp', 5000, 0.9);
  const out = new Float64Array(n);
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    const click = nz[i] * env(i, n, 0.0010, 0.05, 2);
    const body = (Math.sin(2 * Math.PI * 3000 * t) + 0.3 * Math.sin(2 * Math.PI * 4600 * t)) * env(i, n, 0.0035, 0.15, 2);
    out[i] = click * 1.0 + body * 0.55;
  }
  return normalise(out);
}

// ui_key: a soft key tap. 45 ms.
//  thock: sine gliding 820 -> 640 Hz (exp glide, tau 10 ms) + its octave at 0.18, decay tau 7 ms (about -31 dB at 25 ms),
//         attack 0.8 ms, then low-pass 2.5 kHz (Q 0.7), gain 1.0
//  click: white noise, high-pass 3 kHz (Q 0.7), decay tau 0.6 ms, gain 0.45
function key() {
  const n = Math.round(0.045 * SR);
  const nz = biquad(noise(n, 5678), 'hp', 3000, 0.7);
  const thock = new Float64Array(n);
  let ph = 0;
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    const f = 640 + (820 - 640) * Math.exp(-t / 0.010);
    ph += 2 * Math.PI * f / SR;
    thock[i] = (Math.sin(ph) + 0.18 * Math.sin(2 * ph)) * env(i, n, 0.007, 0.8, 3);
  }
  biquad(thock, 'lp', 2500, 0.7);
  const out = new Float64Array(n);
  for (let i = 0; i < n; i++) out[i] = thock[i] * 1.0 + nz[i] * env(i, n, 0.0006, 0.05, 3) * 0.45;
  return normalise(out);
}

function wav(buf) {
  const data = Buffer.alloc(buf.length * 2);
  for (let i = 0; i < buf.length; i++) data.writeInt16LE(Math.max(-32768, Math.min(32767, Math.round(buf[i] * 32767))), i * 2);
  const h = Buffer.alloc(44);
  h.write('RIFF', 0); h.writeUInt32LE(36 + data.length, 4); h.write('WAVE', 8);
  h.write('fmt ', 12); h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(1, 22);
  h.writeUInt32LE(SR, 24); h.writeUInt32LE(SR * 2, 28); h.writeUInt16LE(2, 32); h.writeUInt16LE(16, 34);
  h.write('data', 36); h.writeUInt32LE(data.length, 40);
  return Buffer.concat([h, data]);
}

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'skm4-ui-'));
fs.mkdirSync(OUT, { recursive: true });
for (const [name, fn] of [['ui_detent', detent], ['ui_key', key]]) {
  const w = path.join(tmp, name + '.wav');
  fs.writeFileSync(w, wav(fn()));
  const o = path.join(OUT, name + '.ogg');
  execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '5', o]);
  console.log('wrote', o, fs.statSync(o).size, 'bytes');
}
fs.rmSync(tmp, { recursive: true, force: true });
