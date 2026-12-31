// The PA chime, computed: four struck bars (fundamental, 4th and 10th partial like a vibraphone), up to open and down to close. 48 kHz mono wav.
import fs from "node:fs"; const SR = 48000;
const make = (file, notes, gap, ring) => { const n = Math.round(SR * (gap * (notes.length - 1) + ring)), a = new Float64Array(n);
  notes.forEach((f, i) => { for (let k = Math.round(i * gap * SR), t = 0; k < n; k++, t += 1 / SR) { const on = Math.min(1, t / .004);
    a[k] += on * (Math.sin(2 * Math.PI * f * t) * Math.exp(-t * 2.4) + .22 * Math.sin(2 * Math.PI * f * 4 * t) * Math.exp(-t * 7) + .07 * Math.sin(2 * Math.PI * f * 9.9 * t) * Math.exp(-t * 18)); } });
  let max = 0; for (let i = 0; i < n; i++) { a[i] *= Math.min(1, (n - i) / (SR * .15)); max = Math.max(max, Math.abs(a[i])); }
  const b = Buffer.alloc(44 + n * 2); b.write("RIFF", 0); b.writeUInt32LE(36 + n * 2, 4); b.write("WAVEfmt ", 8); b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22); b.writeUInt32LE(SR, 24); b.writeUInt32LE(SR * 2, 28); b.writeUInt16LE(2, 32); b.writeUInt16LE(16, 34); b.write("data", 36); b.writeUInt32LE(n * 2, 40);
  for (let i = 0; i < n; i++) b.writeInt16LE(Math.round(a[i] / max * .7 * 32767), 44 + i * 2); fs.writeFileSync(file, b); console.log(file, (n / SR).toFixed(2) + " s"); };
const C5 = 523.25, E5 = 659.26, G5 = 783.99, C6 = 1046.5;
make("chime/pa_open.wav", [C5, E5, G5, C6], .32, 1.1); make("chime/pa_close.wav", [C6, G5, E5, C5], .32, 1.4);
