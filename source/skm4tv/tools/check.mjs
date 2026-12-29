// Tries the film, the sound and the links without the game. Run after a build: node tools/check.mjs
import fs from 'node:fs'; import path from 'node:path'; import os from 'node:os'; import { spawnSync } from 'node:child_process';
const ROOT = path.resolve(path.dirname(process.argv[1]), '..'), CACHE = path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1');
const find = (group, re) => { const all = fs.readdirSync(path.join(CACHE, group), { recursive: true }).filter(f => re.test(path.basename(f))); if (!all.length) throw new Error('not in the Gradle cache: ' + re); return path.join(CACHE, group, all[0]); };
const os1 = process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'macos' : 'linux';
const jars = [...['lwjgl', 'lwjgl-stb'].flatMap(n => [find('org.lwjgl/' + n, new RegExp(`^${n}-3\\.3\\.3\\.jar$`)), find('org.lwjgl/' + n, new RegExp(`^${n}-3\\.3\\.3-natives-${os1}\\.jar$`))]), find('org.jcraft/jorbis', /^jorbis-0\.0\.17\.jar$/),
  find('org.apache.commons/commons-compress', /^commons-compress-1\.26\.0\.jar$/), find('commons-io', /^commons-io-2\.15\.1\.jar$/), find('org.apache.commons/commons-lang3', /^commons-lang3-3\.14\.0\.jar$/), find('commons-codec', /^commons-codec-1\.16\.\d\.jar$/)];
// The real archive of the browser, if it has been loaded into a folder beside the source: then unpacking is tried on it too.
const real = path.join(ROOT, '../mcef/dl/windows_amd64.tar.gz');
const r = spawnSync('java', ['-Xmx256M', '-cp', [path.join(ROOT, 'build/classes/java/main'), ...jars].join(path.delimiter), path.join(ROOT, 'tools/check/Check.java'), path.join(ROOT, 'src/main/resources'), ...(fs.existsSync(real) ? [real] : [])], { stdio: 'inherit' });
// The script of the video page, in a made-up page.
import vm from 'node:vm';
let bad = 0;
const must = (ok, what) => { console.log((ok ? 'ok    ' : 'WRONG ') + what); if (!ok) bad++; };
const code = fs.readFileSync(path.join(ROOT, 'src/main/resources/skm4tv/player.js'), 'utf8');
function page({ video, player, location, text = '', box = null } = {}) {
  const said = [], w = { location }; let now = 1000, run;
  const sandbox = { window: w, console: { log: s => said.push(s) }, setInterval: f => { run = f; }, Date: { now: () => now }, isFinite, Math,
    document: { body: { innerText: text }, querySelector: q => q === 'video' ? video || null : q === '.ytp-error' && box !== null ? { innerText: box } : null, getElementById: () => player || null } };
  vm.createContext(sandbox);
  return { said, call: (...a) => vm.runInContext(code + `(${a.join(',')});`, sandbox), step: (ms = 250) => { now += ms; run(); } };
}
const vid = o => Object.assign({ readyState: 4, duration: 100, currentTime: 0, paused: false, ended: false, volume: 1, muted: false, played: 0, play() { this.played++; return null; } }, o);
{
  const v = vid(), p = page({ video: v }); p.call(0.5, 230, 360); p.step();
  must(v.volume === 0.5 && !v.muted && p.said.at(-1) === 'SKM4TV playing', 'the page takes the volume and says that it plays');
  must(Math.abs(v.currentTime - 30.25) < 0.01, 'a video that is over starts again: 230 s into 100 s is ' + v.currentTime);
  v.currentTime = 31; p.step(); must(v.currentTime === 31, 'less than 2 s off is left alone');
  v.currentTime = 60; p.step(); must(Math.abs(v.currentTime - 30.75) < 0.01, 'more than 2 s off is corrected');
  p.step(3100); must(v.volume === 0 && v.muted, 'the sound stops when the game says nothing for 3 s');
  p.call(0, 40, 360); must(v.muted, 'volume 0 mutes at once');
}
{
  const v = vid({ duration: Infinity, currentTime: 500 }), p = page({ video: v }); p.call(1, 5, 360); p.step(); must(v.currentTime === 500, 'a live stream is not moved');
  const u = vid({ paused: true }), q = page({ video: u }); q.call(1, 0, 360); q.step(); must(u.played === 1, 'a paused player is started again');
}
{
  const v = vid(); const calls = [];
  const yt = { classList: { contains: c => c === 'ad-showing' }, getVideoData: () => ({}), setPlaybackQualityRange: a => calls.push(a), seekTo: () => calls.push('seek'), playVideo() {} };
  const p = page({ video: v, player: yt }); p.call(1, 50, 360); p.step(); must(p.said.at(-1) === 'SKM4TV ad' && calls.length === 0 && v.currentTime === 0, 'an advert is left alone');
  yt.classList.contains = () => false; p.step(); must(calls[0] === 'medium' && calls[1] === 'seek', 'a small TV asks for 360 lines and seeks with the player');
}
const tw = { hostname: 'player.twitch.tv', search: '?channel=bobross&parent=dev.skm4.tv' };
const after = (p, n) => { p.call(1, 0, 360); for (let i = 0; i < n; i++) p.step(); return p.said.at(-1); };
for (const [o, state, what] of [
  [{ box: 'This video is unavailable' }, 'error', 'an unavailable video'],
  [{ box: 'Watch video on YouTube\nError 153\nVideo player configuration error' }, 'error', 'error 153 of the player'],
  [{ location: tw, text: 'BobRoss is offline. Learn more about them' }, 'offline', 'a Twitch channel that is offline'],
  [{ location: tw, text: 'Main channel is offline, watch here' }, 'wait', 'a stream with "is offline" in its title'],
  [{ text: 'Why the server is offline' }, 'wait', 'a YouTube title with "is offline"'],
  [{ text: 'Video unavailable explained' }, 'wait', 'a suggested video called "Video unavailable"'],
  [{}, 'wait', 'an empty page']]) must(after(page(o), 14) === 'SKM4TV ' + state, what + ' is ' + state);
must(after(page({ box: 'This video is unavailable' }), 8) === 'SKM4TV wait', 'an error only counts when it stays for 3 s');

{
  const v = vid(), p = page({ video: v, location: { hostname: 'player.twitch.tv' } }); p.call(1, 300, 360); p.step(); must(v.currentTime === 0, 'Twitch is never moved, whatever length it claims');
}

// What is in the jar.
// The names of the files stand in plain letters in the list at the end of a jar.
const jar = fs.readFileSync(path.join(ROOT, 'build/libs/skm4tv-1.21.1-1.1.0.jar')).toString('latin1');
for (const f of ['skm4tv/trailer.tv', 'assets/skm4tv/sounds/trailer.ogg', 'skm4tv/player.js', 'LICENSE-music.txt', 'dev/skm4/tv/client/Video.class', 'dev/skm4/tv/mixin/McefChecksum.class', 'dev/skm4/tv/mixin/McefPlatform.class', 'dev/skm4/tv/mixin/GameClose.class', 'skm4tv.mixins.json']) must(jar.includes(f), 'in the jar: ' + f);
must(!jar.includes('dev/skm4/cctv/') && !jar.includes('com/cinemamod/'), 'no classes of other mods in the jar');
process.exit((r.status ?? 1) || (bad ? 1 : 0));
