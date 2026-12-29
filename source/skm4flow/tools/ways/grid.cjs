// grid.cjs: the real map round the school as a box of bits (1 = the camera cannot pass), for Ways.java. node grid.cjs
const { World } = require(process.env.KIT ?? "../../../../../../school2/kit/lib.js"), fs = require("fs"), w = new World(process.env.WORLD ?? __dirname + "/../../../../../../iso/live"), C = [-2710, -1464];
const [x0, x1, y0, y1, z0, z1] = [-130, 130, 40, 190, -230, 180], X = x1 - x0 + 1, Y = y1 - y0 + 1, Z = z1 - z0 + 1, b = Buffer.alloc(24 + X * Y * Z);
[x0, y0, z0, X, Y, Z].forEach((v, i) => b.writeInt32LE(v, i * 4));
const free = /air$|^light$|glass|carpet|_banner|sign$|torch|flower|short_|tall_|grass$|fern|bush|sapling|button|lever|rail$|vine|petals|sprouts|clover|water$|lava$|pressure_plate|swing|rope|chain|string|dead_|roots|kelp|coral_fan|poppy|dandelion|tulip|orchid|lily|cornflower|daisy|allium|azure|snow$|cobweb|barley|reed|cattail|sugar_cane|barrier/, memo = {};
let n = 0; for (let x = 0; x < X; x++) for (let z = 0; z < Z; z++) for (let y = 0; y < Y; y++) { const q = w.get(x + x0 + C[0], y + y0, z + z0 + C[1]) ?? "air"; const s = memo[q] ??= free.test(q.replace(/\[.*/, "").replace(/^.*:/, "")) ? 0 : 1; if (s) { b[24 + (x * Z + z) * Y + y] = 1; n++; } }
fs.writeFileSync(__dirname + "/grid.bin", b); console.log("blocks", n, "of", X * Y * Z);
