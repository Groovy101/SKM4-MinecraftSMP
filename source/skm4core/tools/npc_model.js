// Bakes a Blockbench .bbmodel into the small format NpcModel reads, and writes its texture.
// node tools/npc_model.js <file.bbmodel> <name>
// Coordinates stay in Blockbench's space: pixels, Y up, facing north (-Z), the model's own right side is +X.
const fs = require('fs'), path = require('path');
const [, , file, name] = process.argv;
const bb = JSON.parse(fs.readFileSync(file, 'utf8'));
const elements = Object.fromEntries(bb.elements.map(e => [e.uuid, e]));
const res = path.join(__dirname, '../src/main/resources/assets/skm4core');
const W = bb.resolution.width, H = bb.resolution.height;
const rad = d => d * Math.PI / 180, r5 = n => +n.toFixed(5);

/** Rotates p by r (degrees, applied X then Y then Z). */
function turn([x, y, z], r) {
  const [a, b, c] = r.map(rad);
  [y, z] = [y * Math.cos(a) - z * Math.sin(a), y * Math.sin(a) + z * Math.cos(a)];
  [x, z] = [x * Math.cos(b) + z * Math.sin(b), -x * Math.sin(b) + z * Math.cos(b)];
  [x, y] = [x * Math.cos(c) - y * Math.sin(c), x * Math.sin(c) + y * Math.cos(c)];
  return [x, y, z];
}

const NORMALS = { north: [0, 0, -1], south: [0, 0, 1], east: [1, 0, 0], west: [-1, 0, 0], up: [0, 1, 0], down: [0, -1, 0] };
const SPAN = { north: [0, 1], south: [0, 1], east: [2, 1], west: [2, 1], up: [0, 2], down: [0, 2] };

/** One quad = 23 numbers: normal xyz, then 4 corners of x y z u v. */
function quads(e) {
  const i = e.inflate || 0, m = e.mirror_uv, o = e.origin, rot = e.rotation || [0, 0, 0];
  const [x0, y0, z0] = e.from.map(v => v - i), [x1, y1, z1] = e.to.map(v => v + i);
  const size = e.to.map((v, k) => v - e.from[k]);
  const corners = {
    north: [[x1, y1, z0], [x0, y1, z0], [x0, y0, z0], [x1, y0, z0]], south: [[x0, y1, z1], [x1, y1, z1], [x1, y0, z1], [x0, y0, z1]],
    east: [[x1, y1, z1], [x1, y1, z0], [x1, y0, z0], [x1, y0, z1]], west: [[x0, y1, z0], [x0, y1, z1], [x0, y0, z1], [x0, y0, z0]],
    up: [[x1, y1, z1], [x0, y1, z1], [x0, y1, z0], [x1, y1, z0]], down: [[x1, y0, z1], [x0, y0, z1], [x0, y0, z0], [x1, y0, z0]],
  };
  const out = [];
  for (const f in corners) {
    if (SPAN[f].some(k => Math.abs(size[k]) < 1e-6)) continue;
    // A flat plane is drawn from both sides anyway; two faces in one place would flicker.
    if ((f === 'south' && size[2] === 0) || (f === 'west' && size[0] === 0)) continue;
    const uf = m && f === 'east' ? 'west' : m && f === 'west' ? 'east' : f;
    if (!e.faces[uf] || e.faces[uf].texture === null) continue; // face switched off in Blockbench
    const u = e.faces[uf].uv;
    let l = Math.min(u[0], u[2]), r = Math.max(u[0], u[2]);
    const t = Math.min(u[1], u[3]), b = Math.max(u[1], u[3]);
    if (m) [l, r] = [r, l];
    const uv = [[l, t], [r, t], [r, b], [l, b]];
    const q = [...turn(NORMALS[f], rot)];
    corners[f].forEach((p, k) => {
      const v = turn(p.map((c, a) => c - o[a]), rot).map((c, a) => c + o[a]);
      q.push(...v, uv[k][0] / W, uv[k][1] / H);
    });
    out.push(q.map(r5));
  }
  return out;
}

function group(n) {
  const cubes = n.children.filter(c => typeof c === 'string').map(c => elements[c]);
  return {
    name: n.name, pivot: n.origin, rotation: n.rotation || [0, 0, 0], visible: n.visibility !== false,
    quads: cubes.flatMap(quads), children: n.children.filter(c => typeof c !== 'string').map(group),
  };
}

const model = { parts: bb.outliner.map(group) };
fs.mkdirSync(path.join(res, 'npc'), { recursive: true });
fs.mkdirSync(path.join(res, 'textures/entity'), { recursive: true });
fs.writeFileSync(path.join(res, 'npc', name + '.json'), JSON.stringify(model) + '\n');
fs.writeFileSync(path.join(res, 'textures/entity', name + '.png'), Buffer.from(bb.textures[0].source.split(',')[1], 'base64'));
const count = p => p.quads.length + p.children.reduce((s, c) => s + count(c), 0);
console.log(name, model.parts.reduce((s, p) => s + count(p), 0), 'quads');
