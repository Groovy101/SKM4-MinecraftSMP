/* Looks up the authors of everything in pack/ and writes credits-authors.json (name, authors, kind, side, source).
   node tools/credits-authors.js [pack dir], then node tools/credits.js <skin.png> [pack dir]  Sends only public project ids to Modrinth and cfwidget.com. */
const fs = require('fs'), path = require('path');
const PACK = path.resolve(process.argv[2] || path.join(__dirname, '../../pack')), UA = { 'User-Agent': 'packwiz-credits-script' };
const get = async (u, n = 0) => { const r = await fetch(u, { headers: UA }); if (r.ok) return r.json(); if (n < 4 && (r.status === 429 || r.status === 202 || r.status >= 500)) { await new Promise(s => setTimeout(s, 4000 * (n + 1))); return get(u, n + 1); } throw new Error(r.status + ' ' + u); };
const list = [];
for (const [dir, kind] of [['mods', 'mod'], ['resourcepacks', 'resourcepack'], ['shaderpacks', 'shader']])
  for (const f of fs.readdirSync(path.join(PACK, dir)).filter(f => f.endsWith('.pw.toml'))) {
    const t = fs.readFileSync(path.join(PACK, dir, f), 'utf8'), v = k => (t.match(new RegExp(`^${k} = "?([^"\\n]*)"?`, 'm')) || [])[1];
    list.push({ file: f, kind, name: v('name'), jar: v('filename'), side: v('side'), mr: v('mod-id'), cf: v('project-id') });
  }
(async () => {
  const mr = list.filter(e => e.mr), chunk = (a, n) => a.length ? [a.slice(0, n), ...chunk(a.slice(n), n)] : [];
  const q = a => encodeURIComponent(JSON.stringify(a));
  for (const part of chunk(mr, 80)) {
    const ps = await get('https://api.modrinth.com/v2/projects?ids=' + q(part.map(e => e.mr)));
    const teams = await get('https://api.modrinth.com/v2/teams?ids=' + q([...new Set(ps.map(p => p.team))]));
    const byTeam = Object.fromEntries(teams.filter(t => t.length).map(t => [t[0].team_id, t]));
    for (const e of part) { const p = ps.find(p => p.id === e.mr || p.slug === e.mr); if (!p) { e.error = 'no project'; continue; }
      e.title = p.title; e.url = 'https://modrinth.com/project/' + p.slug; e.org = p.organization || undefined;
      e.members = (byTeam[p.team] || []).filter(m => m.accepted).sort((a, b) => a.ordering - b.ordering).map(m => [m.user.username, m.role]); }
  }
  const orgs = {}; for (const e of mr.filter(e => e.org)) { try { orgs[e.org] ||= (await get('https://api.modrinth.com/v3/organization/' + e.org)).name; e.orgName = orgs[e.org]; } catch (x) { e.error = x.message; } }
  for (const e of list.filter(e => e.cf && !e.mr)) { try { const p = await get('https://api.cfwidget.com/' + e.cf); e.title = p.title; e.url = p.urls?.curseforge; e.members = (p.members || []).map(m => [m.username, m.title]); } catch (x) { e.error = x.message; } }
  fs.writeFileSync(path.join(__dirname, 'credits-authors.json'), JSON.stringify(list, null, 1));
  console.log(list.length, 'entries; modrinth', mr.length, '; no authors:', list.filter(e => !e.members?.length && !e.orgName).map(e => e.name + ' ' + (e.error || '')).join(' | '));
  console.log(list.map(e => `${e.title} [${e.name}] = ${e.orgName ? '{' + e.orgName + '} ' : ''}${(e.members || []).map(m => m.join(':')).join(', ')}`).join('\n'));
})();
