// Tries the film, the sound and the links without the game. Run after a build: node tools/check.mjs
import fs from 'node:fs'; import path from 'node:path'; import os from 'node:os'; import { spawnSync } from 'node:child_process';
const ROOT = path.resolve(path.dirname(process.argv[1]), '..'), CACHE = path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1');
const find = (group, re) => { const all = fs.readdirSync(path.join(CACHE, group), { recursive: true }).filter(f => re.test(path.basename(f))); if (!all.length) throw new Error('not in the Gradle cache: ' + re); return path.join(CACHE, group, all[0]); };
const os1 = process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'macos' : 'linux';
const jars = [...['lwjgl', 'lwjgl-stb'].flatMap(n => [find('org.lwjgl/' + n, new RegExp(`^${n}-3\\.3\\.3\\.jar$`)), find('org.lwjgl/' + n, new RegExp(`^${n}-3\\.3\\.3-natives-${os1}\\.jar$`))]), find('org.jcraft/jorbis', /^jorbis-0\.0\.17\.jar$/)];
const r = spawnSync('java', ['-Xmx256M', '-cp', [path.join(ROOT, 'build/classes/java/main'), ...jars].join(path.delimiter), path.join(ROOT, 'tools/check/Check.java'), path.join(ROOT, 'src/main/resources')], { stdio: 'inherit' });
process.exit(r.status ?? 1);
