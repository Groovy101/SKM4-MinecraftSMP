// Makes the film of channel 1 out of the recorded intro. Run: node tools/trailer.mjs [film.mp4] [quality 2..12] (needs ffmpeg)
// Writes src/main/resources/skm4tv/trailer.tv (all pictures in one file), trailer.properties and assets/skm4tv/sounds/trailer.ogg.
import fs from 'node:fs'; import path from 'node:path'; import crypto from 'node:crypto'; import os from 'node:os'; import { spawn } from 'node:child_process';
const ROOT = path.join(path.dirname(process.argv[1]), '..'), R = path.join(ROOT, 'src/main/resources');
const FILM = process.argv[2] ?? path.join(ROOT, '../../introvideo/SKM4-intro-live-1080p60.mp4'), Q = process.argv[3] ?? '4';
// The cut: before FROM the film says "Left click to begin your journey", after the end it greets the test player by name.
const FROM = 0.4, FPS = 15, COUNT = 2125, W = 426, H = 240, LONG = COUNT / FPS;

const run = (args, on) => new Promise((ok, no) => {
  const p = spawn('ffmpeg', ['-v', 'error', '-y', '-threads', '6', ...args], { stdio: ['ignore', 'pipe', 'inherit'] });
  try { os.setPriority(p.pid, os.constants.priority.PRIORITY_BELOW_NORMAL); } catch {}
  const all = []; p.stdout.on('data', d => all.push(d)); p.on('close', c => c ? no(new Error('ffmpeg ' + c)) : ok(Buffer.concat(all)));
});
fs.mkdirSync(path.join(R, 'skm4tv'), { recursive: true }); fs.mkdirSync(path.join(R, 'assets/skm4tv/sounds'), { recursive: true });

const cut = ['-ss', String(FROM), '-t', String(LONG + 0.5), '-i', FILM];
const sound = run([...cut, '-vn', '-map_metadata', '-1', '-af', `afade=t=in:d=0.05,afade=t=out:st=${(LONG - 1.4).toFixed(3)}:d=1.35,atrim=end=${LONG.toFixed(6)}`, '-ac', '1', '-ar', '44100', '-c:a', 'libvorbis', '-b:a', '76k',
  '-metadata', 'title=SKM4 trailer', '-metadata', 'artist=Music: "The Great Sea" and "Goliath" by Scott Buckley, CC-BY 4.0, www.scottbuckley.com.au', path.join(R, 'assets/skm4tv/sounds/trailer.ogg')]);
const all = await run([...cut, '-an', '-vf', `fps=${FPS}:round=near,fade=t=out:st=${(LONG - 0.6).toFixed(3)}:d=0.5,scale=${W}:${H}:flags=lanczos:in_color_matrix=bt709:out_color_matrix=bt601:out_range=pc,format=yuvj420p`,
  '-frames:v', String(COUNT), '-c:v', 'mjpeg', '-q:v', Q, '-f', 'image2pipe', '-']);
await sound;

// The pictures follow each other; each one ends with FF D9, which never occurs inside.
const at = [0]; for (let i = all.indexOf(Buffer.from([0xFF, 0xD9])); i >= 0; i = all.indexOf(Buffer.from([0xFF, 0xD9]), i + 2)) at.push(i + 2);
const n = at.length - 1; if (n !== COUNT || at[n] !== all.length) throw new Error(`expected ${COUNT} pictures, got ${n}`);
let most = 0; for (let i = 0; i < n; i++) most = Math.max(most, at[i + 1] - at[i]);

// Head: "SKTV", version, pictures per second, count, width, height, size of the largest picture; then count + 1 places; then the pictures. All numbers have 4 bytes, the highest first.
const head = Buffer.alloc(28 + 4 * (n + 1)); [0x534B5456, 1, FPS, n, W, H, most, ...at.map(a => a + head.length)].forEach((v, i) => head.writeUInt32BE(v, i * 4));
const file = Buffer.concat([head, all]); fs.writeFileSync(path.join(R, 'skm4tv/trailer.tv'), file);
fs.writeFileSync(path.join(R, 'skm4tv/trailer.properties'), `# Written by tools/trailer.mjs\nsize=${file.length}\nsha256=${crypto.createHash('sha256').update(file).digest('hex')}\nfps=${FPS}\ncount=${n}\nwidth=${W}\nheight=${H}\n`);
const ogg = fs.statSync(path.join(R, 'assets/skm4tv/sounds/trailer.ogg')).size;
console.log(`${n} pictures, ${(file.length / 1048576).toFixed(1)} MiB, ${(all.length / n / 1024).toFixed(1)} KiB each, largest ${(most / 1024).toFixed(1)} KiB; sound ${(ogg / 1048576).toFixed(2)} MiB, ${(ogg * 8 / LONG / 1000).toFixed(0)} kbit/s`);
