// Writes the language file, item models, recipes, sounds, tags and the icon of the kit. Run: node tools/resources.mjs
import fs from 'node:fs'; import path from 'node:path'; import zlib from 'node:zlib';
const R = path.join(path.dirname(process.argv[1]), '../src/main/resources');
const put = (f, x) => { f = path.join(R, f); fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, typeof x === 'string' || Buffer.isBuffer(x) ? x : JSON.stringify(x, null, 2) + '\n'); };

// ---- items: name, recipe (rows, keys, count), what unlocks it ----
const S = { item: 'minecraft:string' }, P = { item: 'minecraft:paper' }, W = { tag: 'minecraft:wool' }, T = { tag: 'c:rods/wooden' };
const items = {
  bunting: ['Bunting', ['SSS', 'PPP'], { S, P }, 2],
  letter_bunting: ['Letter Bunting', ['SSS', 'PIP'], { S, P, I: { item: 'minecraft:ink_sac' } }, 2],
  fairy_lights: ['Fairy Lights', ['SSS', 'GNG'], { S, G: { item: 'minecraft:glowstone_dust' }, N: { item: 'minecraft:gold_nugget' } }, 2],
  lantern_line: ['Paper Lantern Line', ['SSS', 'PTP', 'P P'], { S, P, T: { item: 'minecraft:torch' } }, 2],
  paper_chain: ['Paper Chain', ['PPP', 'PSP'], { S, P }, 2],
  cord: ['Decoration Cord', ['  S', ' S ', 'S  '], { S }, 4],
  wide_banner: ['Wide Banner', ['S S', 'WWW'], { S, W }, 1],
  flagpole: ['Flagpole', ['TWW', 'TWW', 'T  '], { T, W }, 1],
  wall_flag: ['Wall Flag', ['TWW', 'T  '], { T, W }, 1],
  hanging_banner: ['Hanging Banner', ['TTT', 'WWW', ' W '], { T, W }, 1],
  small_flag: ['Small Flag', ['TP', 'T '], { T, P }, 2],
  streamer: ['Ceiling Streamers', ['S', 'P', 'P'], { S, P }, 2],
};
const lang = { 'itemGroup.skm4flags': 'SKM4 Flags & Banners', 'entity.skm4flags.hung': 'Decoration', 'item.skm4flags.decorators_kit': "Decorator's Kit" };
const has = i => ({ conditions: { items: [{ items: i.tag ? '#' + i.tag : i.item }] }, trigger: 'minecraft:inventory_changed' });
const unlock = (id, from) => put(`data/skm4flags/advancement/recipes/decorations/${id}.json`, { parent: 'minecraft:recipes/root', criteria: { has: has(from), known: { conditions: { recipe: 'skm4flags:' + id }, trigger: 'minecraft:recipe_unlocked' } }, requirements: [['known', 'has']], rewards: { recipes: ['skm4flags:' + id] } });
const display = {
  thirdperson_righthand: { rotation: [0, 0, 0], translation: [0, 3, 1], scale: [0.75, 0.75, 0.75] },
  firstperson_righthand: { rotation: [0, 0, 0], translation: [0, 2, 0], scale: [0.75, 0.75, 0.75] },
  ground: { translation: [0, 2, 0], scale: [0.6, 0.6, 0.6] },
  head: { translation: [0, 14, 0] },
  fixed: { rotation: [0, 180, 0], scale: [0.95, 0.95, 0.95] },
};
for (const [id, [name, pattern, key, count]] of Object.entries(items)) {
  lang['item.skm4flags.' + id] = name;
  put(`assets/skm4flags/models/item/${id}.json`, { parent: 'builtin/entity', gui_light: 'front', display });
  put(`data/skm4flags/recipe/${id}.json`, { type: 'minecraft:crafting_shaped', category: 'misc', group: 'skm4flags', pattern, key, result: { id: 'skm4flags:' + id, count } });
  unlock(id, key.W ?? key.P ?? key.S);
}
put('assets/skm4flags/models/item/decorators_kit.json', { parent: 'item/handheld', textures: { layer0: 'skm4flags:item/decorators_kit' } });
put('data/skm4flags/recipe/decorators_kit.json', { type: 'minecraft:crafting_shapeless', category: 'equipment', ingredients: [T, S, P, { tag: 'c:dyes/red' }, { tag: 'c:dyes/yellow' }], result: { id: 'skm4flags:decorators_kit', count: 1 } });
unlock('decorators_kit', S);

// ---- a brush with a small pennant line round it, 16 x 16 ----
const pic = ['................','.............oo.','............owwo','...........owwo.','..........oggo..','.........obbo...','........obbo....','.oooooooobboooo.','.rr.yy.obbb.gg..','.rr.yyobbo..gg..','..r..obbo...g...','....obbo........','...obbo.........','..obbo..........','..obo...........','...o............'];
const col = { '.': [0, 0, 0, 0], o: [0x2a, 0x1a, 0x16, 255], w: [0xf4, 0xea, 0xd0, 255], g: [0xf2, 0xb0, 0x1e, 255], b: [0x8a, 0x5a, 0x33, 255], r: [0xc9, 0x37, 0x2d, 255], y: [0x2f, 0x68, 0xc6, 255] };
const crc = b => { let c = ~0; for (const x of b) { c ^= x; for (let i = 0; i < 8; i++) c = c >>> 1 ^ (c & 1 ? 0xedb88320 : 0); } return ~c >>> 0; };
const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), o = Buffer.alloc(b.length + 8); o.writeUInt32BE(d.length); b.copy(o, 4); o.writeUInt32BE(crc(b), b.length + 4); return o; };
const head = Buffer.alloc(13); head.writeUInt32BE(16, 0); head.writeUInt32BE(16, 4); head[8] = 8; head[9] = 6;
put('assets/skm4flags/textures/item/decorators_kit.png', Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', head), chunk('IDAT', zlib.deflateSync(Buffer.from(pic.flatMap(r => [0, ...[...r].flatMap(c => col[c])])))), chunk('IEND', Buffer.alloc(0))]));

// ---- sounds, all from the game itself ----
const three = (n, volume, pitch, k = 3) => Array.from({ length: k }, (_, i) => ({ name: 'minecraft:' + n + (i + 1), volume, pitch }));
put('assets/skm4flags/sounds.json', {
  place: { subtitle: 'subtitles.skm4flags.place', sounds: three('entity/leashknot/place', 0.8, 1.1) },
  take: { subtitle: 'subtitles.skm4flags.take', sounds: three('entity/leashknot/break', 0.8, 1) },
  rustle: { subtitle: 'subtitles.skm4flags.rustle', sounds: three('dig/cloth', 0.6, 1.3, 4) },
});
Object.assign(lang, { 'subtitles.skm4flags.place': 'Decoration hung up', 'subtitles.skm4flags.take': 'Decoration taken down', 'subtitles.skm4flags.rustle': 'Cloth rustles' });

// ---- airships and other craft (Sable) take our pieces along ----
for (const t of ['retain_in_sub_level', 'destroy_with_sub_level']) put(`data/sable/tags/entity_type/${t}.json`, { replace: false, values: ['skm4flags:hung'] });

// ---- words ----
const add = (p, o) => { for (const k in o) lang[`${p}.skm4flags.${k}`] = o[k]; };
add('tip', {
  line: 'Right-click one block, then another: it hangs between them.', corner: 'Sneak and right-click for a corner. Sneak and scroll: how deep it hangs.',
  piece: 'Right-click any side of a block. It faces you.', middle: 'Sneak: straight and in the middle of the block.',
  air: 'Right-click the air: design it.', take: 'Hit it twice to take it down. The design stays.',
  edit: 'Right-click a piece that hangs: change its look.', copy: 'Sneak and right-click: copy its look.', paste: 'Left-click: paste the copied look.',
});
add('msg', {
  no_build: 'You cannot build here.', protected: 'You cannot hang anything here.', claimed: 'This land belongs to %s.', not_yours: 'This belongs to %s.', no_text: 'Only admins may write text here.',
  go_back: 'Too far away. A line reaches %s blocks',
  blocked_word: 'This text is not allowed.', too_many: 'You have reached your limit of flags and banners (%s). Take some down first.', chunk_full: 'No more flags and banners fit into this area (limit %s).',
  not_here: 'It cannot hold on to that.', needs_wall: 'This hangs from a wall or a ceiling.', needs_floor: 'This stands on the ground or on a wall.',
  other_craft: 'Both ends must be on the same craft.', too_near: 'Too close to the last point.', too_long: 'Too far: %s blocks at most between two points.', too_long_all: 'Too long: %s blocks at most for the whole line.',
  point_gone: 'A block that the line was tied to is gone.', hit_again: 'Hit it again to take it down.', not_there: 'It is not there any more.', too_big: 'This design is too large.',
  kit: '%s\nRight-click: change. Left-click: paste\nSneak + right-click: copy', measure: '%s blocks, slack %s%%\nClick: done. Sneak + click: corner\nSneak + scroll: slack. Left-click: back', measure_long: '%s blocks: too far',
  next_point: 'Click the next point\nLeft-click: one point back', nothing_copied: 'Nothing copied yet. Sneak and right-click a piece first.', copied: 'Look copied.',
});
add('gui', {
  'tab.sets': 'Sets', 'tab.cloth': 'Design', 'tab.piece': 'Size', undo: 'Undo', 'undo.tip': 'Ctrl + Z', redo: 'Redo', 'redo.tip': 'Ctrl + Y',
  copy: 'Copy', 'copy.tip': 'Copies the design as a code. You can send it to a friend.', paste: 'Paste', 'paste.tip': 'Takes a design code that you have copied.', cancel: 'Cancel', 'cancel.tip': 'Close and forget the changes.', done: 'Done', 'done.tip': 'Keep the changes. Closing with Esc keeps them too.',
  copied: 'Copied', no_code: 'There is no design code to paste', full: 'No room for more layers', too_big: 'This design is too large: use fewer layers or less text',
  ready: 'Ready-made', saved: 'My designs', none_saved: 'Nothing saved yet', name: 'Name', save: 'Save', 'save.tip': 'Keeps this design on your PC, for every world.', 'delete.tip': 'Delete', 'delete.sure': 'Click again to delete it',
  cloth: 'Cloth', color: 'Colour', color_n: 'Colour %s', 'color.more': 'One more colour', 'color.less': 'One colour less', 'color.back': '< Back', 'color.none': 'None', 'color.school': 'School colours', 'color.dyes': 'Dyes', 'color.recent': 'Used last', hex: 'Colour code',
  layers: 'Layers, top one first', hide: 'Show or hide', up: 'Move up', down: 'Move down', double: 'Double', remove: 'Remove', add: '+ Add something', 'add.close': '- Close',
  'layer.stripes': 'Stripes', 'layer.stripes.tip': 'Any number, width and direction', 'layer.checks': 'Checks', 'layer.checks.tip': 'Like a chess board', 'layer.gradient': 'Fade', 'layer.gradient.tip': 'One colour runs into the next',
  'layer.border': 'Border', 'layer.border.tip': 'Follows the edge of the cloth', 'layer.shape': 'Shape', 'layer.shape.tip': 'Star, heart, circle and more', 'layer.pattern': 'Banner', 'layer.pattern.tip': 'The banner patterns of Minecraft',
  'layer.mark': 'SKM4', 'layer.mark.tip': 'The logos of the school', 'layer.item': 'Item', 'layer.item.tip': 'A picture of any item', 'layer.text': 'Text', 'layer.text.tip': 'Your own words, up to 5 lines',
  'text.hint': 'Your text', search: 'Search', outline_color: 'Outline', 'stretch.on': 'Fills the whole cloth', 'stretch.off': 'Free size and place', 'stretch.tip': 'Click to change',
  dial: '%s: %s', word: 'Word', measures: 'Size and more', design_n: 'Flag %s', 'design.more': 'One more flag after this one', 'design.less': 'Remove this flag',
  'order.turn': 'In turn', 'order.pairs': 'In pairs', 'order.mirror': 'There and back', 'order.tip': 'How the flags follow each other',
});
const some = (p, o) => add('gui', Object.fromEntries(Object.entries(o).map(([k, v]) => [p + '.' + k, v])));
some('shape', { circle: 'Circle', ring: 'Ring', square: 'Square', diamond: 'Diamond', triangle: 'Triangle', star: 'Star', crescent: 'Crescent', heart: 'Heart', sun: 'Sun', plus: 'Plus', cross: 'Cross', chevron: 'Chevron', hexagon: 'Hexagon', drop: 'Drop' });
some('mark', { word: 'SKM4', peak: 'Star over the mountain', crest: 'School crest' });
some('outline', { square: 'Square', triangle: 'Triangle', swallowtail: 'Swallowtail', round: 'Rounded', half: 'Half circle', pennant: 'Stepped pennant', point: 'Pointed', notch: 'Notched', zigzag: 'Zigzag', scallop: 'Scalloped', fringe: 'Fringe', feather: 'Feather' });
some('dial', {
  width: 'Width', height: 'Height', gap: 'Space between', slack: 'Slack', cord: 'Cord colour', cord_size: 'Cord', 'cord_size.0': 'thread', 'cord_size.1': 'thin', 'cord_size.2': 'normal', 'cord_size.3': 'thick', 'cord_size.4': 'rope',
  pole: 'Pole length', pole_color: 'Pole colour', knob: 'Gold knob', 'knob.0': 'no', 'knob.1': 'yes', angle: 'Angle', hoist: 'Hoisted to', wind: 'Moves in the wind', glow: 'Glows in the dark', 'glow.0': 'no', 'glow.1': 'yes',
  blink: 'Lights', 'blink.0': 'steady', 'blink.1': 'slowly in turn', 'blink.2': 'soft twinkle', fill: 'Line', 'fill.0': 'word, then plain flags', 'fill.1': 'only the word', 'fill.2': 'word again and again', ink: 'Letter colour', outline: 'Letter outline',
  count: 'Number', size: 'Size', thick: 'Thickness', x: 'Left to right', y: 'Top to bottom', turn: 'Turned', aspect: 'Stretched', inset: 'From the edge',
});
put('assets/skm4flags/lang/en_us.json', lang);
console.log(Object.keys(lang).length + ' words, ' + Object.keys(items).length + ' items');
