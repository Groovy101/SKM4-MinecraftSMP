// The school of the SKM4 menu, block by block. node tools/school.js -> build/set/yard.vox, hall.vox; then node tools/set-export.js
// x east, y up, z towards the viewer. Feet stand at y=0. 1 block = 1 m. Seen from the south (menu camera about 9, 1.75, 19).
const path = require('path'), fs = require('fs'), up = (d, f) => fs.existsSync(path.join(d, f)) ? path.join(d, f) : path.dirname(d) === d ? null : up(path.dirname(d), f), { Vox } = require(up(__dirname, 'playground/kit/lib.js') ?? up(__dirname, 'build/playground/kit/lib.js'));
const rnd = (x, y, z) => { let h = Math.imul(x, 374761393) ^ Math.imul(y, 668265263) ^ Math.imul(z, 2147483647) ^ 0x5bd1e995; h = Math.imul(h ^ (h >>> 13), 1274126177); return ((h ^ (h >>> 16)) >>> 0) / 4294967296; };
const smooth = (x, z, s) => { const a = Math.floor(x / s), b = Math.floor(z / s), u = x / s - a, w = z / s - b, f = t => t * t * (3 - 2 * t), L = (p, q, k) => p + (q - p) * k; return L(L(rnd(a, 7, b), rnd(a + 1, 7, b), f(u)), L(rnd(a, 7, b + 1), rnd(a + 1, 7, b + 1), f(u)), f(w)); };
const WALL = 'smooth_sandstone', TEAL = (x, y, z) => y % 5 === 0 ? 'chipped:cyan_concrete_tiles' : 'cyan_concrete', TRIM = 'cut_sandstone', PILLAR = 'chipped:sandstone_pillar';
const FLOOR = (x, y, z) => (x + z) & 1 ? 'chipped:terracotta_tiles' : 'chipped:red_terracotta_tiles', PAVE = (x, y, z) => rnd(x, 1, z) < .5 ? 'chipped:sandstone_bricks' : 'smooth_sandstone';
const WOOD = 'spruce_planks', DARK = 'dark_oak_planks';
const v = new Vox();

/* ---------- land: school grounds, sand, mesas ---------- */
const X1 = -64, X2 = 60, Z1 = -84, Z2 = 26;
const grounds = (x, z) => x > -34 && x < 40 && z > -22 && z < 40;
const LAYERS = ['terracotta', 'orange_terracotta', 'orange_terracotta', 'terracotta', 'yellow_terracotta', 'brown_terracotta', 'orange_terracotta', 'red_terracotta', 'terracotta', 'white_terracotta', 'orange_terracotta', 'light_gray_terracotta'];
const MESA = [[-46, -44, 17, 24], [-26, -66, 20, 30], [2, -72, 13, 21], [26, -64, 18, 27], [50, -40, 15, 26], [-60, -14, 12, 15], [52, -10, 9, 13]];
for (let z = Z1; z <= Z2; z++) for (let x = X1; x <= X2; x++) {
  const edge = Math.max(0, Math.max(-34 - x, x - 40, -22 - z)); let h = grounds(x, z) ? 0 : Math.min(5, edge * .22) * smooth(x, z, 11) * 1.5 | 0, mesa = 0;
  for (const [mx, mz, r, mh] of MESA) { const d = Math.hypot((x - mx), (z - mz) * 1.15) / r + (smooth(x + 90, z, 6) - .5) * .45; if (d < 1) mesa = Math.max(mesa, d < .52 ? mh : d < .74 ? mh * .62 : d < .9 ? mh * .3 : mh * .12); }
  mesa = Math.round(mesa * (.88 + .24 * smooth(x, z + 50, 5)));
  if (mesa > h) { for (let y = -2; y < mesa; y++) v.set(x, y, z, LAYERS[(y + 40 + (smooth(x, z, 19) * 3 | 0)) % LAYERS.length]); if (mesa > 14 && rnd(x, 3, z) < .02) v.set(x, mesa, z, 'dead_bush'); continue; }
  for (let y = -2; y < h; y++) v.set(x, y, z, y === h - 1 ? 'sand' : 'sandstone');
  if (!grounds(x, z)) { const r = rnd(x, 5, z); if (r < .006) for (let k = 0; k < 2 + (r * 500 | 0) % 2; k++) v.set(x, h + k, z, 'cactus'); else if (r < .02) v.set(x, h, z, 'dead_bush'); }
}
/* the yard: grass, a running track, a paved court along the building */
v.fill(-33, -1, -21, 39, -1, Z2, 'grass_block[snowy=false]');
v.fill(-33, -1, -2, 39, -1, 0, PAVE); v.fill(-33, -1, 1, 39, -1, 1, 'chipped:cut_blank_sandstone');
const TR = { x1: 4.5, x2: 13.5, z: 5.4, r: 2.9 };                                     // the runners' lap: two straights and two half circles
for (let z = -1; z <= 11; z++) for (let x = -2; x <= 21; x++) { const px = x + .5, pz = z + .5, cx = Math.min(TR.x2, Math.max(TR.x1, px)), d = Math.abs(Math.hypot(px - cx, pz - TR.z) - TR.r); if (d < 1.25 && z > 0) v.set(x, -1, z, 'chipped:red_terracotta_tiles'); }
for (let z = 9; z <= Z2; z++) for (const x of [12, 13]) v.set(x, -1, z, PAVE(x, 0, z)); // path to the door
for (let z = 2; z <= 9; z++) for (const x of [12, 13]) if (!/terracotta/.test(v.get(x, -1, z))) v.set(x, -1, z, PAVE(x, 0, z));
for (let z = 1; z <= Z2; z++) for (let x = -33; x <= 39; x++) if (v.get(x, -1, z).includes('grass_block') && !v.get(x, 0, z)) { const near = x > 1 && x < 18 && z < 12 || Math.hypot(x - 9.5, z - 9.5) < 2.5; if (near) continue; const r = rnd(x, 9, z), far = Math.hypot(x - 9, z - 19); if (r < .13) v.set(x, 0, z, 'short_grass'); else if (r < .15 && far > 4) v.set(x, 0, z, ['dandelion', 'poppy', 'cornflower', 'oxeye_daisy'][r * 9999 % 4 | 0]); }

/* ---------- main building: two floors, a veranda in front, rooms behind ---------- */
const L = -33, R = 8, UP = 5;
v.fill(L, -1, -15, R, -1, -1, FLOOR);
for (const y of [0, UP]) {
  v.fill(L, y, -5, R, y + 3, -5, (x, yy) => yy === y ? TEAL(x, 0) : yy === y + 3 ? TRIM : WALL);          // front wall of the rooms
  v.fill(L, y, -15, R, y + 3, -14, (x, yy) => yy === y ? TEAL(x, 0) : WALL);                             // back wall
}
v.fill(L, 4, -15, R, 4, -1, (x, y, z) => z >= -1 ? TRIM : z === -5 ? WALL : 'smooth_sandstone'); v.fill(L, 4, -13, R, 4, -2, FLOOR);
v.fill(L, 9, -15, R, 9, 0, (x, y, z) => z === 0 ? null : z === -1 ? TRIM : 'birch_planks');
const COLS = [-30, -24, -18, -12, -6, 1];
for (const x of COLS) for (const y of [0, UP]) { v.fill(x, y, -1, x, y + 3, -1, PILLAR); if (y === 0) v.set(x, 0, -1, 'cyan_concrete'); for (const [d, f] of [[-1, 'east'], [1, 'west']]) v.set(x + d, y + 3, -1, `smooth_sandstone_stairs[facing=${f},half=top]`); }
for (let x = L; x <= R; x++) if (!v.get(x, UP, -1)) v.set(x, UP, -1, 'warped_fence');
for (let x = L; x <= R; x++) { v.set(x, 4, 0, 'smooth_sandstone_slab[type=top]'); }
/* roof: red tiles in steps, ridge out of sight */
for (let i = 0; i < 5; i++) for (let x = L - 1; x <= R; x++) { v.set(x, 9 + i, 0 - i, 'mcwroofs:red_terracotta_roof[facing=south,half=bottom,shape=straight]'); if (i) v.fill(x, 9 + i, -i - 1, x, 9 + i, -14 + i, i === 4 ? 'red_terracotta' : 'red_terracotta'); }
for (let x = L - 1; x <= R; x++) if (x % 6 === 0) v.set(x, 9, 0, 'mcwroofs:red_terracotta_roof[facing=south,half=bottom,shape=straight]');
/* rooms: walls between them */
for (const x of [-14, -4, 2]) for (const y of [0, UP]) v.fill(x, y, -13, x, y + 3, -6, (a, yy) => yy === y ? TEAL(x, 0) : WALL);
/* doors and louvered windows along the veranda (blind bays left of the classroom) */
const window3 = (x, y, z) => { for (let i = 0; i < 3; i++) for (let k = 1; k < 3; k++) v.set(x + i, y + k, z, 'light_blue_stained_glass_pane[east=true,west=true]'); };
const bluedoor = (x, y, z, open) => { for (const [d, h] of [[0, 'left'], [1, 'right']]) for (const [k, half] of [[0, 'lower'], [1, 'upper']]) v.set(x + d, y + k, z, `chipped:windowed_oak_door[facing=north,half=${half},hinge=${h},open=${!!open}]`); };
for (const y of [0, UP]) { for (const x of [-31, -22]) { bluedoor(x, y, -5); window3(x + 3, y, -5); } window3(-2, y, -5); }
bluedoor(-17, 0, -5); bluedoor(-17, UP, -5); window3(4, UP, -5);
for (const y of [0, UP]) for (let x = -28; x <= 6; x += 6) v.set(x, y + 3, -3, 'lantern[hanging=true]');

/* ---------- classroom (Singleplayer): black board on the north wall, middle x=-9 ---------- */
v.fill(-13, 0, -13, -5, 3, -6, 'air'); v.fill(-11, 1, -5, -7, 3, -5, 'air'); v.fill(-11, 0, -5, -7, 0, -5, 'cyan_concrete');
v.fill(-13, 0, -13, -5, 0, -13, 'spruce_planks'); v.fill(-13, 1, -14, -5, 3, -14, 'green_terracotta'); v.fill(-13, 3, -13, -5, 3, -13, null);
for (const x of [-12, -10, -8, -6]) for (const z of [-10, -8]) { v.set(x, 0, z, 'refurbished_furniture:oak_desk[facing=south,left=false,right=false]'); v.set(x, 0, z + 1, 'refurbished_furniture:oak_chair[facing=south,tucked=true]'); }
v.fill(-9, -1, -13, -9, -1, -6, 'red_terracotta');
v.set(-13, 0, -12, 'refurbished_furniture:spruce_desk[facing=south,left=false,right=false]'); v.set(-13, 1, -12, 'supplementaries:globe[facing=south]'); v.set(-5, 0, -12, 'bookshelf'); v.set(-5, 1, -12, 'potted_cactus'); v.set(-5, 0, -11, 'bookshelf'); v.set(-5, 1, -11, 'moa_science:libros_apilados[facing=west]'); v.set(-13, 0, -11, 'bookshelf');
for (const x of [-11, -7]) for (const z of [-11, -8]) v.set(x, 3, z, 'lantern[hanging=true]');
v.set(-9, 3, -9, 'refurbished_furniture:oak_light_ceiling_fan[facing=down]');

/* ---------- control room (Options), above the classroom ---------- */
v.fill(-13, UP, -13, -5, UP + 3, -6, 'air'); v.fill(-11, UP + 1, -5, -7, UP + 3, -5, 'air');
v.fill(-13, UP, -14, -5, UP + 3, -14, 'create:andesite_casing'); v.fill(-13, UP + 1, -14, -5, UP + 3, -14, 'chipped:bolted_gray_concrete'); v.fill(-13, 4, -13, -5, 4, -6, (x, y, z) => (x + z) & 1 ? 'polished_andesite' : 'andesite');
for (const x of [-14, -4]) v.fill(x, UP, -13, x, UP + 3, -6, (a, y) => y === UP ? 'create:andesite_casing' : 'chipped:bolted_light_gray_concrete');
for (const x of [-13, -5]) { v.set(x, UP, -12, 'create:fluid_tank[bottom=true,top=false,shape=plain]'); v.set(x, UP + 1, -12, 'create:fluid_tank[bottom=false,top=true,shape=window]'); v.set(x, UP, -10, 'create:brass_casing'); v.set(x, UP + 1, -10, 'redstone_lamp[lit=true]'); v.set(x, UP, -8, 'create:andesite_casing'); v.set(x, UP + 1, -8, 'lever[face=floor,facing=north,powered=true]'); }
for (let x = -12; x <= -6; x++) v.set(x, UP, -13, x % 2 ? 'create:brass_casing' : 'create:andesite_casing');
for (const x of [-12, -10, -8, -6]) v.set(x, UP + 1, -13, null);
for (const x of [-11, -7]) for (const z of [-11, -8]) v.set(x, UP + 3, z, 'lantern[hanging=true]');

/* ---------- canteen bay, right of the main building ---------- */
v.fill(2, 0, -5, 8, 3, -2, 'air'); v.fill(2, 0, -6, 8, 3, -6, (x, y) => y === 0 ? TEAL(x, 0) : WALL); v.fill(3, 1, -6, 7, 1, -6, 'barrel[facing=south]'); v.fill(3, 2, -6, 7, 2, -6, (x) => x % 2 ? 'chiseled_bookshelf[facing=south]' : 'barrel[facing=south]');
for (let x = 2; x <= 7; x++) v.set(x, 0, -1, 'refurbished_furniture:oak_kitchen_cabinetry[facing=south,shape=default]');
v.set(2, 0, -1, 'refurbished_furniture:oak_kitchen_drawer[facing=south]'); v.set(5, 0, -1, 'refurbished_furniture:oak_kitchen_drawer[facing=south]');
['cake', 'farmersdelight:apple_pie', 'potted_red_tulip', 'farmersdelight:sweet_berry_cheesecake', 'melon', 'bakery:strawberry_cake'].forEach((b, i) => v.set(2 + i, 1, -1, b));
for (let x = 2; x <= 7; x++) v.set(x, 3, 0, `dustydecorations:${x % 2 ? 'red' : 'white'}_wool_awning[facing=south]`);
v.set(8, 0, -1, WALL); v.fill(8, 0, -1, 8, 3, -1, PILLAR); v.set(3, 3, -3, 'lantern[hanging=true]'); v.set(6, 3, -3, 'lantern[hanging=true]'); v.set(8, 0, -5, 'refurbished_furniture:light_fridge[facing=west,open=false]');

/* ---------- stair tower: x 9..16, door at x 12,13 ---------- */
v.fill(9, 0, -16, 16, 16, -1, (x, y, z) => { const wall = x === 9 || x === 16 || z === -16 || z === -1; if (!wall) return 'air'; const corner = (x === 9 || x === 16) && (z === -1 || z === -16); return corner ? (y % 5 === 4 ? TRIM : PILLAR) : y === 0 ? TEAL(x, 0) : y % 5 === 4 ? TRIM : WALL; });
v.fill(12, 0, -1, 13, 2, -1, 'air'); v.fill(11, 0, -1, 11, 3, -1, 'stripped_warped_stem[axis=y]'); v.fill(14, 0, -1, 14, 3, -1, 'stripped_warped_stem[axis=y]'); v.fill(12, 3, -1, 13, 3, -1, 'stripped_warped_stem[axis=x]');
v.fill(10, -1, -15, 15, -1, -1, FLOOR);
v.fill(10, 9, -15, 15, 9, -2, 'birch_planks'); v.fill(10, 10, -15, 15, 16, -2, 'air');
for (let i = 0; i < 5; i++) { v.fill(11, i, -6 - i, 14, i, -6 - i, 'brick_stairs[facing=north,half=bottom]'); v.fill(11, -1, -6 - i, 14, i - 1, -6 - i, WALL); for (const x of [10, 15]) { v.fill(x, 0, -6 - i, x, i, -6 - i, (a, y) => y === 0 ? 'cyan_concrete' : WALL); v.set(x, i + 1, -6 - i, 'warped_fence'); } }
v.fill(10, 0, -15, 15, 4, -11, (x, y) => y === 4 ? FLOOR(x, 0, 0) : WALL); v.fill(10, 4, -15, 15, 4, -11, FLOOR);
v.fill(9, UP, -14, 9, 8, -6, 'air'); for (let z = -10; z <= -6; z++) v.set(9, UP, z, 'warped_fence');
v.fill(10, UP, -15, 15, 8, -15, 'air'); v.fill(10, UP, -15, 15, UP, -15, TEAL); v.fill(11, UP + 1, -16, 14, UP + 2, -16, 'light_blue_stained_glass_pane[east=true,west=true]');
v.fill(9, UP, -15, 9, 8, -15, WALL); v.set(12, 8, -12, 'lantern[hanging=true]'); v.set(14, 8, -8, 'lantern[hanging=true]'); v.set(11, 8, -7, 'lantern[hanging=true]'); v.set(10, 3, -2, 'lantern[hanging=true]'); v.set(15, 3, -2, 'lantern[hanging=true]');
v.set(10, 0, -2, 'supplementaries:flower_box[face=floor,facing=south]'); v.set(15, 0, -3, 'moa_science:libros_apilados[facing=west]');
/* clock and machinery on the front of the tower, crest below */
v.fill(10, 10, -1, 15, 15, -1, WALL); v.fill(11, 11, -1, 14, 14, -1, 'air'); v.fill(11, 11, -2, 14, 14, -2, 'dark_oak_planks'); v.fill(9, 15, -1, 16, 15, -1, TRIM);
for (const [x, y] of [[10, 10], [15, 10], [10, 15], [15, 15]]) v.set(x, y, -1, 'create:andesite_casing');
for (let x = 8; x <= 17; x++) for (let z = -17; z <= 0; z++) if (x === 8 || x === 17 || z === -17 || z === 0) { const f = z === 0 ? 'south' : z === -17 ? 'north' : x === 8 ? 'west' : 'east', c = (x === 8 || x === 17) && (z === 0 || z === -17); if (z === 0 || x === 8 || x === 17) v.set(x, 17, z, `mcwroofs:red_terracotta_roof[facing=${f},half=bottom,shape=${c ? (z === 0 ? (x === 8 ? 'outer_right' : 'outer_left') : (x === 8 ? 'outer_left' : 'outer_right')) : 'straight'}]`); }
v.fill(9, 17, -16, 16, 17, -1, 'red_terracotta');
for (let i = 1; i < 4; i++) for (let x = 8 + i; x <= 17 - i; x++) for (let z = -17 + i; z <= -i; z++) { const e = x === 8 + i || x === 17 - i || z === -17 + i || z === -i; if (!e) { v.set(x, 17 + i, z, 'red_terracotta'); continue; } const c = (x === 8 + i || x === 17 - i) && (z === -i || z === -17 + i), f = z === -i ? 'south' : x === 8 + i ? 'west' : x === 17 - i ? 'east' : 'north'; v.set(x, 17 + i, z, `mcwroofs:red_terracotta_roof[facing=${f},half=bottom,shape=${c && z === -i ? (x === 8 + i ? 'outer_right' : 'outer_left') : 'straight'}]`); }
/* lamps by the door */
for (const x of [10, 15]) { v.set(x, 2, 0, 'supplementaries:sconce_wall[facing=south,lit=true]'); v.set(x, 0, 0, 'chipped:terracotta_tiles'); v.set(x, 1, 0, x === 10 ? 'flowering_azalea' : 'azalea'); }

/* ---------- workshop (Mods), right of the tower: board in the middle x=26, z=-9 ---------- */
v.fill(18, -1, -9, 34, -1, -1, (x, y, z) => (x * 3 + z) % 5 ? 'chipped:cut_blank_sandstone' : 'polished_andesite');
v.fill(18, 0, -10, 34, 5, -10, (x, y) => y === 0 ? 'cobbled_deepslate' : (x - 18) % 4 === 0 ? 'stripped_spruce_log[axis=y]' : 'chipped:spruce_planks_mosaic|spruce_planks'.split('|')[1]);
v.fill(22, 1, -10, 30, 3, -10, 'chipped:bolted_black_concrete');
for (const x of [18, 34]) { v.fill(x, 0, -1, x, 5, -1, 'stripped_spruce_log[axis=y]'); v.fill(x, 5, -9, x, 5, -1, 'stripped_spruce_log[axis=z]'); }
v.fill(18, 5, -1, 34, 5, -1, 'stripped_spruce_log[axis=x]');
for (let i = 0; i < 6; i++) for (let x = 17; x <= 35; x++) v.set(x, 6 + (i >> 1), 0 - i * 2, (i & 1) ? 'dark_oak_slab[type=bottom]' : 'dark_oak_slab[type=bottom]'), v.set(x, 6 + (i >> 1), -1 - i * 2, i & 1 ? 'dark_oak_planks' : 'dark_oak_slab[type=bottom]');
for (let x = 22; x <= 30; x++) v.set(x, 0, -9, x % 2 ? 'create:andesite_casing' : 'create:brass_casing');
v.set(20, 0, -8, 'create:depot'); v.set(20, 2, -8, 'create:mechanical_press[facing=south]'); v.set(20, 3, -8, 'create:andesite_casing'); v.set(32, 0, -8, 'create:basin'); v.set(32, 2, -8, 'create:mechanical_mixer'); v.set(32, 3, -8, 'create:andesite_casing');
v.set(19, 0, -4, 'create:item_vault[axis=x,large=false]'); v.set(33, 0, -4, 'create:fluid_tank[bottom=true,top=false,shape=plain]'); v.set(33, 1, -4, 'create:fluid_tank[bottom=false,top=true,shape=window]'); v.set(19, 0, -6, 'barrel[facing=up]'); v.set(19, 1, -6, 'create:copper_casing'); v.set(33, 0, -6, 'create:railway_casing');
for (const x of [21, 26, 31]) v.set(x, 4, -5, 'lantern[hanging=true]'), v.set(x, 5, -5, 'stripped_spruce_log[axis=x]');

/* ---------- bus stop (Multiplayer), left on the yard: departure board in the middle x=-19, face at z=7 ---------- */
v.fill(-28, -1, 5, -10, -1, 11, (x, y, z) => (x + z) & 1 ? 'chipped:sandstone_bricks' : 'smooth_sandstone'); v.fill(-33, -1, 14, 2, -1, 20, 'gray_concrete'); for (let x = -33; x <= 2; x++) if (x % 5 < 2) v.set(x, -1, 17, 'yellow_concrete'); v.fill(-33, -1, 13, 2, -1, 13, 'smooth_stone'); v.fill(-33, -1, 21, 2, -1, 21, 'smooth_stone');
v.fill(-25, 1, 6, -13, 3, 6, 'chipped:bolted_black_concrete'); v.fill(-25, 0, 6, -13, 0, 6, 'stripped_spruce_log[axis=x]'); v.fill(-25, 4, 6, -13, 4, 6, 'stripped_spruce_log[axis=x]');
for (const x of [-26, -12]) { v.fill(x, 0, 6, x, 4, 6, 'stripped_spruce_log[axis=y]'); v.fill(x, 0, 11, x, 4, 11, 'stripped_spruce_log[axis=y]'); v.fill(x, 4, 7, x, 4, 10, 'stripped_spruce_log[axis=z]'); }
for (let x = -27; x <= -11; x++) for (let z = 4; z <= 12; z++) v.set(x, 5, z, z === 4 || z === 12 || x === -27 || x === -11 ? 'mcwroofs:red_terracotta_roof[facing=' + (z === 12 ? 'south' : z === 4 ? 'north' : x === -27 ? 'west' : 'east') + ',half=bottom,shape=' + (z === 12 && x === -27 ? 'outer_right' : z === 12 && x === -11 ? 'outer_left' : 'straight') + ']' : 'red_terracotta');
for (const x of [-23, -22, -21, -17, -16, -15]) v.set(x, 0, 7, `unusual_furniture:oak_bench[facing=south,shape=${{ '-23': 'left', '-22': 'middle', '-21': 'right', '-17': 'left', '-16': 'middle', '-15': 'right' }[x]}]`);
for (const x of [-24, -19, -14]) v.set(x, 4, 9, 'lantern[hanging=true]'); v.set(-25, 0, 7, 'flowering_azalea'); v.set(-13, 0, 7, 'azalea'); v.set(-9, 0, 11, 'yuushya:traffic_sign_0');

/* ---------- flag, palms, hedges ---------- */
v.set(-4, -1, 6, 'chiseled_sandstone'); v.fill(-4, 0, 6, -4, 0, 6, 'smooth_sandstone_slab[type=bottom]');
const LEAF = 'biomesoplenty:palm_leaves[persistent=true]', TRUNK = 'biomesoplenty:palm_log[axis=y]';
function palm(x, z, h, lx, lz) { let px = x, pz = z; for (let y = 0; y < h; y++) { px = Math.round(x + lx * (y / h) ** 2); pz = Math.round(z + lz * (y / h) ** 2); v.set(px, y, pz, TRUNK); } const T = h; v.set(px, T, pz, LEAF);
  for (const [a, c] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) { v.set(px + a, T, pz + c, LEAF); v.set(px + a * 2, T, pz + c * 2, LEAF); v.set(px + a * 3, T - 1, pz + c * 3, LEAF); v.set(px + a * 4, T - 2, pz + c * 4, LEAF); }
  for (const [a, c] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) { v.set(px + a, T, pz + c, LEAF); v.set(px + a * 2, T - 1, pz + c * 2, LEAF); v.set(px + a * 3, T - 2, pz + c * 3, LEAF); } v.set(px, T + 1, pz, LEAF); }
palm(-29, 4, 9, 2, 1); palm(19, 3, 8, 2, 1); palm(37, 2, 10, -2, 1); palm(-2, -19, 17, 2, 0); palm(-20, -20, 18, -2, 1); palm(23, -14, 15, 2, 1); palm(-36, -6, 9, -1, 2);
for (let x = -33; x <= 0; x++) if (!COLS.includes(x) && x % 6 !== 3 && x % 6 !== -3 && !(x > -12 && x < -6)) { v.set(x, 0, 1, x % 3 ? 'oak_leaves[persistent=true]' : 'flowering_azalea_leaves[persistent=true]'); }

/* ---------- hall behind the stairs: one piece is 32 long and repeats. Same coordinates as the yard: x -23..8, floor y=4, wall z=-15 ---------- */
const h = new Vox(), A = -23, B = 8;
h.fill(A, 4, -15, B, 4, -5, (x, y, z) => z <= -14 || z === -6 ? 'chipped:cut_blank_sandstone' : z === -13 || z === -10 ? 'orange_terracotta' : z > -13 && z < -10 ? (x & 1 ? 'red_terracotta' : 'chipped:red_terracotta_tiles') : FLOOR(x, 0, z));
h.fill(A, UP, -15, B, 9, -15, (x, y) => y === UP ? TEAL(x, 0) : y === UP + 1 ? TRIM : y === 9 ? TRIM : WALL);
h.fill(A, 10, -15, B, 10, -5, 'birch_planks'); h.fill(A, UP, -4, B, 10, -4, WALL); 
for (let x = A; x <= B; x++) if ((x - A) % 8 === 0) { h.fill(x, UP, -14, x, 9, -14, (a, y) => y === UP ? 'cyan_concrete' : PILLAR); h.fill(x, 9, -13, x, 9, -5, 'stripped_spruce_log[axis=z]'); h.set(x, 8, -13, 'smooth_sandstone_stairs[facing=north,half=top]'); }
const hw = (x, w) => { h.fill(x, UP + 1, -15, x + w - 1, UP + 3, -15, 'air'); h.fill(x, UP + 1, -15, x + w - 1, UP + 1, -15, 'mcwwindows:oak_plank_parapet[facing=north]'); h.fill(x, UP + 1, -15, x + w - 1, UP + 3, -15, 'light_blue_stained_glass_pane[east=true,west=true]'); };
hw(A + 2, 5); hw(A + 18, 5);
/* bay 2: classroom door and notice board */
const X = A + 9; for (const [d, q] of [[0, 'left'], [1, 'right']]) for (const [k, half] of [[0, 'lower'], [1, 'upper']]) h.set(X + d, UP + k, -15, `chipped:windowed_oak_door[facing=north,half=${half},hinge=${q},open=false]`); h.fill(X, UP + 2, -15, X + 1, UP + 2, -15, TRIM);
h.fill(X + 3, UP + 1, -15, X + 6, UP + 2, -15, 'chipped:oak_planks_panel|barrel[facing=south]'.split('|')[1]); h.fill(X + 3, UP, -14, X + 6, UP, -14, 'air'); h.set(X + 3, UP, -14, 'unusual_furniture:oak_bench[facing=south,shape=left]'); h.set(X + 4, UP, -14, 'unusual_furniture:oak_bench[facing=south,shape=middle]'); h.set(X + 5, UP, -14, 'unusual_furniture:oak_bench[facing=south,shape=right]');
/* bay 4: library shelves, a cabinet and plants */
const Y = A + 25; h.fill(Y, UP, -15, Y + 6, UP + 2, -15, (x, y) => (x + y) % 3 ? 'bookshelf' : 'chipped:mixed_oak_bookshelf'); h.set(Y, UP, -14, 'potted_azalea_bush'); h.set(Y + 3, UP, -14, 'lectern[facing=south]'); h.set(Y + 6, UP, -14, 'supplementaries:globe[facing=south]');
h.set(A + 2, UP, -14, 'flowering_azalea'); h.set(A + 6, UP, -14, 'azalea'); h.set(A + 18, UP, -14, 'refurbished_furniture:oak_storage_cabinet[facing=south,hinge=left,open=false]'); h.set(A + 22, UP, -14, 'yuushya:recycle_bin_0[facing=south]'); h.set(A + 20, UP, -14, 'yuushya:vending_machine_blue_v[facing=south,pos=middle]');
for (let x = A + 4; x <= B; x += 8) { h.set(x, 9, -12, 'lantern[hanging=true]'); h.set(x, 9, -8, 'lantern[hanging=true]'); }
const OUT = path.join(__dirname, '../build/set'); fs.mkdirSync(OUT, { recursive: true }); v.save(path.join(OUT, 'yard.vox')); h.save(path.join(OUT, 'hall.vox')); console.log(v.bounds(), h.bounds());
