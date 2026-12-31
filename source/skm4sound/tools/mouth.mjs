// Where is the microphone's head when the arm is up? Same steps as the game's ItemInHandLayer. Numbers in pixels of the player model (x left/right, y down, z minus = in front). Mouth: 0, -2, -4.
const M = (a, b) => a.map((r, i) => b[0].map((_, j) => r.reduce((s, v, k) => s + v * b[k][j], 0))), T = (x, y, z) => [[1, 0, 0, x], [0, 1, 0, y], [0, 0, 1, z], [0, 0, 0, 1]], S = s => [[s, 0, 0, 0], [0, s, 0, 0], [0, 0, s, 0], [0, 0, 0, 1]];
const R = (ax, a) => { const c = Math.cos(a), s = Math.sin(a); return ax === "x" ? [[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]] : ax === "y" ? [[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]] : [[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]; };
const D = Math.PI / 180;
export function at(p, { xr, yr, zr = 0, rot = [0, 0, 0], tr = [0, 0, 0], sc = .7 }) {
  let m = [T(-5 / 16, 2 / 16, 0), R("z", zr), R("y", yr), R("x", xr), R("x", -90 * D), R("y", 180 * D), T(1 / 16, .125, -.625), T(...tr.map(v => v / 16)), R("x", rot[0] * D), R("y", rot[1] * D), R("z", rot[2] * D), S(sc), T(-.5, -.5, -.5)].reduce(M);
  return M(m, [[p[0] / 16], [p[1] / 16], [p[2] / 16], [1]]).slice(0, 3).map(r => +(r[0] * 16).toFixed(1));
}
const show = (n, o) => console.log(n.padEnd(26), "grip", at([8, 5, 8], o).join(" "), "| head", at([8, 13, 8], o).join(" "));
show("now", { xr: -1.62, yr: -.72, tr: [0, 2, 0] });
let best = null;
for (let xr = -2.3; xr <= -1.2; xr += .05) for (let yr = -1; yr <= -.3; yr += .05) for (let rx = -60; rx <= 60; rx += 5) for (let rz = -40; rz <= 40; rz += 10) for (const ty of [0, 1, 2, 3]) {
  const o = { xr, yr, rot: [rx, 0, rz], tr: [0, ty, 0] }, h = at([8, 13, 8], o), b = at([8, 5, 8], o);
  // Wish: head just in front of the mouth, handle down and a little forward, and little tilt when the arm hangs.
  const d = Math.hypot(h[0], h[1] + 1.6, h[2] + 6.6) + .25 * Math.max(0, 3 - (b[1] - h[1])) + .02 * (Math.abs(rx) + Math.abs(rz)) / 5 + .1 * Math.abs(xr + 1.7);
  if (!best || d < best.d) best = { d, o };
}
console.log(JSON.stringify(best.o), best.d.toFixed(2)); show("best", best.o); show("best, arm hanging", { ...best.o, xr: 0, yr: 0 });
