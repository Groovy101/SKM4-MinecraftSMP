// node history.mjs <repo> <out.json>
//
// Writes every version the pack ever shipped of the files that are still in it, so a player with last week's version is known from the
// first start. Files that were taken out of the pack are left out on purpose: whoever still has one put it there by hand.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { writeFileSync } from 'node:fs';

const [repo, out] = process.argv.slice(2), folders = ['mods/', 'resourcepacks/', 'shaderpacks/'];
const git = (args, input) => execFileSync('git', ['-C', repo, ...args], { input, maxBuffer: 2 ** 31 - 1 });
const tree = rev => git(['ls-tree', '-r', '-z', rev, ...folders]).toString().split('\0').filter(Boolean).map(l => { const [meta, path] = l.split('\t'); return [meta.split(' ')[2], path]; });

const now = new Set(tree('HEAD').map(e => e[1])), blobs = new Map();
for (const rev of git(['rev-list', 'HEAD']).toString().trim().split('\n')) for (const [b, p] of tree(rev)) if (now.has(p)) blobs.set(b + p, [b, p]);
const files = {};
for (const [blob, path] of blobs.values()) {
    const data = git(['cat-file', 'blob', blob]);
    if (!path.endsWith('.pw.toml')) {
        const name = path.split('/').pop();
        files[createHash('sha256').update(data).digest('hex').slice(0, 32)] = [name, name, '', path];
        continue;
    }
    const text = data.toString(), get = key => (new RegExp(`^${key}\\s*=\\s*"([^"]*)"`, 'm').exec(text) || [])[1] || '';
    if (!['sha1', 'sha256', 'sha512'].includes(get('hash-format'))) throw new Error(path);
    files[get('hash').toLowerCase().slice(0, 32)] = [get('name'), get('filename'), get('mod-id'), path];
}
writeFileSync(out, JSON.stringify(Object.fromEntries(Object.entries(files).sort(([a], [b]) => a < b ? -1 : 1))));
console.log(Object.keys(files).length, 'versions of', now.size, 'files');
