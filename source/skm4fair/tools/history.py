"""history.py <repo> <out.json>

Writes every version the pack ever shipped of the files that are still in it, so a player with last week's version is known from the
first start. Files that were taken out of the pack are left out on purpose: whoever still has one put it there by hand.
"""
import hashlib, json, re, subprocess, sys

repo, out = sys.argv[1:3]
folders = ('mods/', 'resourcepacks/', 'shaderpacks/')


def git(*args):
    return subprocess.run(['git', '-C', repo, *args], capture_output=True, check=True).stdout


def tree(rev):
    for line in git('ls-tree', '-r', rev, *folders).decode().splitlines():
        meta, path = line.split('\t', 1)
        yield meta.split()[2], path


def entry(blob, path):
    data = git('cat-file', 'blob', blob)
    if not path.endswith('.pw.toml'):
        name = path.split('/')[-1]
        return hashlib.sha256(data).hexdigest()[:32], name, name, ''
    text = data.decode()

    def get(key):
        m = re.search(r'^%s\s*=\s*"([^"]*)"' % key, text, re.M)
        return m[1] if m else ''
    assert get('hash-format') in ('sha1', 'sha256', 'sha512'), path
    return get('hash').lower()[:32], get('name'), get('filename'), get('mod-id')


now = {path for _, path in tree('HEAD')}
blobs = {(b, p) for rev in git('rev-list', 'HEAD').decode().split() for b, p in tree(rev) if p in now}
files = {}
for blob, path in blobs:
    key, name, file, project = entry(blob, path)
    files[key] = [name, file, project, path]
with open(out, 'w', encoding='utf-8') as f:
    json.dump(files, f, ensure_ascii=False, separators=(',', ':'), sort_keys=True)
print(len(files), 'versions of', len(now), 'files')
