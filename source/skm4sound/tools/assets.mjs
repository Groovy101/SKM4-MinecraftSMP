// Makes the block models, item models, block states, loot tables and texts of skm4sound. All surfaces are the game's own textures, 16 pixels a block.
import fs from "node:fs"; import path from "node:path";
const R = path.join(import.meta.dirname, "../src/main/resources"), A = "assets/skm4sound/", D = "data/";
const put = (f, o) => { const p = path.join(R, f); fs.mkdirSync(path.dirname(p), { recursive: true }); fs.writeFileSync(p, JSON.stringify(o, null, 1) + "\n"); };
const mc = t => "minecraft:block/" + t;
// box: from, to, texture key (or one per side), optional turn { angle, axis, origin }
const box = (from, to, tex, turn) => ({ from, to, ...(turn ? { rotation: turn } : {}), faces: Object.fromEntries(["north", "south", "east", "west", "up", "down"].map(s => [s, { texture: "#" + (typeof tex === "string" ? tex : tex[s] ?? tex.all) }])) });
const model = (name, textures, elements, display) => put(A + `models/block/${name}.json`, { parent: "minecraft:block/block", render_type: "minecraft:cutout", textures: Object.fromEntries(Object.entries(textures).map(([k, v]) => [k, mc(v)])), elements, ...(display ? { display } : {}) });

const T = { body: "black_concrete", edge: "polished_blackstone", metal: "iron_block", grille: "gray_wool", cone: "gray_concrete", cap: "smooth_basalt_side", particle: "black_concrete" };
T.cap = "coal_block";
// The speaker's face looks north; its back (z 16) sits on the wall. On floor and ceiling it stands and hangs on a foot.
const speaker = (y, z, on) => [
  box([3, y, z], [13, y + 14, z + 8], "body"),
  box([3.5, y + .5, z - .5], [12.5, y + 13.5, z], "grille"),
  box([5, y + 1.5, z - 1], [11, y + 7.5, z - .5], "cone"), box([6, y + 2.5, z - 1.25], [10, y + 6.5, z - 1], "edge"), box([7, y + 3.5, z - 1.5], [9, y + 5.5, z - 1.25], "metal"),
  box([6.5, y + 9, z - 1], [9.5, y + 12, z - .5], "cone"), box([7.5, y + 10, z - 1.25], [8.5, y + 11, z - 1], "metal"),
  box([11.25, y + .75, z - .75], [12.25, y + 1.75, z - .5], "led"),
];
for (const on of [false, true]) {
  const t = { ...T, led: on ? "lime_concrete" : "red_terracotta" }, n = on ? "_on" : "";
  model("speaker_wall" + n, t, [...speaker(1, 7), box([6, 6, 15], [10, 10, 16], "metal")]);
  model("speaker_floor" + n, t, [...speaker(1, 4), box([4, 0, 5], [12, 1, 11], "edge")]);
  model("speaker_ceiling" + n, t, [...speaker(0, 4), box([7, 14, 7], [9, 16, 9], "metal"), box([5, 15, 5], [11, 16, 11], "edge")]);
  const head = { angle: -22.5, axis: "x", origin: [8, 15, 8] };
  // The head stands above the block on purpose: mouth height of a player.
  model("mic_stand" + n, t, [box([4, 0, 4], [12, 1, 12], "edge"), box([5, 1, 5], [11, 1.5, 11], "metal"), box([7.5, 1.5, 7.5], [8.5, 17, 8.5], "metal"), box([7, 9, 7], [9, 11, 9], "edge"),
    box([7.25, 16, 6], [8.75, 17.5, 11], "body", { ...head, origin: [8, 17, 8] }), box([6.75, 15.5, 11], [9.25, 18, 14], "grille", { ...head, origin: [8, 17, 8] }), box([7.75, 17.5, 8], [8.25, 17.75, 9], "led", { ...head, origin: [8, 17, 8] })]);
  // Console: a desk with a slanting top, faders, lamps and a small microphone on a neck. The operator stands north of it.
  model("console" + n, { ...t, lamp: on ? "sea_lantern" : "gray_concrete", knob: "white_concrete", gold: "gold_block", wood: "dark_oak_planks" }, [
    box([0, 0, 2], [16, 10, 16], "wood"), box([0, 10, 2], [16, 11, 16], "body"),
    box([.5, 10.5, 3], [15.5, 12, 15], "body", { angle: -22.5, axis: "x", origin: [8, 11, 3] }),
    ...[2, 4, 6, 8, 10].map((x, i) => box([x, 12, 4 + (i * 3) % 5], [x + 1, 12.75, 5.5 + (i * 3) % 5], i % 2 ? "knob" : "gold", { angle: -22.5, axis: "x", origin: [8, 11, 3] })),
    ...[2, 5, 8].map(x => box([x, 12, 11.5], [x + 2, 12.25, 13.5], "lamp", { angle: -22.5, axis: "x", origin: [8, 11, 3] })),
    box([13.25, 11, 8], [13.75, 19, 8.5], "metal"), box([12.75, 18.5, 5.5], [14.25, 20, 9], "grille"), box([13.25, 20, 7], [13.75, 20.25, 7.5], "led")]);
  // PA device: grey box with a big red button, a slotted front and a microphone on a neck.
  model("pa" + n, { ...t, case: "smooth_stone", button: on ? "redstone_block" : "red_concrete", panel: "light_gray_concrete" }, [
    box([1, 0, 4], [15, 5, 14], "case"), box([2, 5, 5], [14, 5.5, 13], "panel"),
    box([2.5, 5.5, 6], [6.5, 6.5 - (on ? .5 : 0), 10], "button"), ...[7.5, 9, 10.5].map(x => box([x, 5.5, 6.5], [x + 1, 5.75, 9.5], "body")),
    ...[1, 2, 3].map(y => box([3, y + .25, 3.75], [13, y + .75, 4], "body")),
    box([12.25, 5, 11], [12.75, 14, 11.5], "metal"), box([11.75, 13, 7.5], [13.25, 14.5, 11.5], "grille"), box([12.25, 14.5, 9], [12.75, 14.75, 9.5], "led")]);
}
// The wireless microphone, 16 x 16 x 16 in the hand: head up, along y.
put(A + "models/item/microphone.json", { gui_light: "front", textures: { body: mc("black_concrete"), grille: mc("gray_wool"), metal: mc("iron_block"), led: mc("lime_concrete"), particle: mc("black_concrete") },
  elements: [box([7, 2, 7], [9, 10, 9], "body"), box([6.75, 1.5, 6.75], [9.25, 2.5, 9.25], "metal"), box([6.5, 10, 6.5], [9.5, 11, 9.5], "metal"), box([6, 11, 6], [10, 15, 10], "grille"), box([7.5, 7.5, 6.75], [8.5, 8.5, 7], "led")],
  display: {
    thirdperson_righthand: { rotation: [60, 0, 10], translation: [0, 2, 0], scale: [.7, .7, .7] }, thirdperson_lefthand: { rotation: [60, 0, 10], translation: [0, 2, 0], scale: [.7, .7, .7] },
    firstperson_righthand: { rotation: [0, 0, 8], translation: [0, 3, 1], scale: [.36, .36, .36] }, firstperson_lefthand: { rotation: [0, 0, 8], translation: [0, 3, 1], scale: [.36, .36, .36] },
    ground: { translation: [0, 2, 0], scale: [.6, .6, .6] }, gui: { rotation: [30, 45, -35], scale: [1.05, 1.05, 1.05] }, fixed: { rotation: [0, 180, -45], scale: [1, 1, 1] } } });

const Y = { north: 0, east: 90, south: 180, west: 270 }, lit = [[false, ""], [true, "_on"]];
const states = (name, f) => put(A + `blockstates/${name}.json`, { variants: Object.fromEntries(f) });
states("speaker", ["wall", "floor", "ceiling"].flatMap(face => Object.entries(Y).flatMap(([d, y]) => lit.map(([l, n]) => [`face=${face},facing=${d},lit=${l}`, { model: `skm4sound:block/speaker_${face}${n}`, y }]))));
for (const b of ["mic_stand", "console", "pa"]) states(b, Object.entries(Y).flatMap(([d, y]) => lit.map(([l, n]) => [`facing=${d},lit=${l}`, { model: `skm4sound:block/${b}${n}`, y }])));
for (const [i, m] of [["speaker", "speaker_floor"], ["mic_stand", "mic_stand"], ["console", "console"], ["pa", "pa"]]) {
  put(A + `models/item/${i}.json`, { parent: "skm4sound:block/" + m });
  put(D + `skm4sound/loot_table/blocks/${i}.json`, { type: "minecraft:block", pools: [{ rolls: 1, entries: [{ type: "minecraft:item", name: "skm4sound:" + i, functions: [{ function: "minecraft:copy_components", source: "block_entity", include: ["skm4sound:zone"] }] }], conditions: [{ condition: "minecraft:survives_explosion" }] }] });
}
const all = ["speaker", "mic_stand", "console", "pa"].map(x => "skm4sound:" + x);
for (const t of ["create/tags/block/non_movable", "c/tags/block/relocation_not_supported"]) put(D + t + ".json", { values: all });
put(D + "minecraft/tags/block/mineable/pickaxe.json", { values: all });
put(A + "sounds.json", { pa_open: { subtitle: "subtitles.skm4sound.chime", sounds: [{ name: "skm4sound:pa_open", attenuation_distance: 64 }] }, pa_close: { subtitle: "subtitles.skm4sound.chime", sounds: [{ name: "skm4sound:pa_close", attenuation_distance: 64 }] } });
console.log("done");
