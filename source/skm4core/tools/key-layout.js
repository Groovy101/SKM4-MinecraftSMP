// The SKM4 key layout, in one place. Run: node skm4core/tools/key-layout.js <pack folder>
// Writes: <pack>/config/defaultoptions/keybindings.txt   the pack's default keys (read by the Default Options mod)
//         assets/skm4core/old_default_keys.txt           the mods' own defaults (for KeyDefaultsFix, existing installs)
//         assets/skm4core/keyguide.json                  groups, names and tips for the keyboard guide
// key-dump.json holds every key mapping with its original default, dumped from the running game (pack of 2026-12-17).
const fs = require('fs'), path = require('path');
const dump = JSON.parse(fs.readFileSync(path.join(__dirname, 'key-dump.json')));
const pack = process.argv[2];
if (!pack) throw new Error('usage: node key-layout.js <pack folder>');
const assets = path.join(__dirname, '../src/main/resources/assets/skm4core');

const groups = {
  move: { name: 'Movement', color: '4C9BE8', categories: ['movement'] },
  fight: { name: 'Combat and gear', color: 'D6372C', categories: ['better combat', 'bettercombat', 'legendary monsters', 'samurai', 'artifacts'] },
  ride: { name: 'Riding and flying', color: 'E8833A', categories: ['simplebikes'] },
  magic: { name: 'Magic', color: '9B5DE5', categories: ['botania'] },
  bags: { name: 'Bags and slots', color: 'B07A45', categories: ['backpack', 'curios', 'accessories', 'cosmetic', 'inventory sorter', 'inventory'] },
  map: { name: 'Map and land', color: '3FA34D', categories: ['xaero', 'ftb chunks'] },
  talk: { name: 'Voice and people', color: '2FB5B0', categories: ['voice chat', 'multiplayer', 'ftb teams', 'emote'] },
  daily: { name: 'Daily life', color: 'F4C542', categories: ['phone', 'antos', 'currency'] },
  build: { name: 'Building', color: 'C9C2A5', categories: ['create', 'effortless', 'bridging', 'treechop', 'ponder', 'creative mode'] },
  screen: { name: 'Screen and camera', color: '7A8CA3', categories: ['iris', 'jade', 'inventory hud', 'fps', 'quark misc', 'itemglint', 'culling', 'cmdcam', 'miscellaneous', 'dungeon', 'modernfix', 'cinematic'] },
  quest: { name: 'In the quest book', color: 'D9A5C7', categories: ['ftb quests'] },
  other: { name: 'Other', color: '9AA59F', categories: [] },
};

// name: [group, key or null (= keep the mod's key) or '' (= no key), label, tip, menuOnly]
const A = {
  'key.skm4core.key_guide': ['screen', 'k', 'Keyboard guide', 'Opens this screen.'],
  'key.skm4core.give_money': ['daily', 'x', 'Give money', 'Look at a player until the prompt shows, then press it. Scroll or type the amount, left click gives.'],
  // movement
  'key.forward': ['move', null, 'Walk forward'], 'key.back': ['move', null, 'Walk back'], 'key.left': ['move', null, 'Walk left'], 'key.right': ['move', null, 'Walk right'],
  'key.jump': ['move', null, 'Jump', 'Also goes up when you fly or ride a happy ghast.'],
  'key.sneak': ['move', null, 'Sneak', 'Hold it with empty hands and right-click to carry chests and animals. Sneaking also turns vein mining off.'],
  'key.sprint': ['move', null, 'Sprint'],
  'key.block_factorys_bosses.dodge_roll': ['move', 'r', 'Dodge roll', 'Rolls out of the way. You have two rolls, then a short wait.'],
  'quark.keybind.autorun': ['move', null, 'Walk by itself', 'Walks forward until you press W.'],
  // combat and gear
  'key.attack': ['fight', null, 'Attack / break'], 'key.use': ['fight', null, 'Use / place', 'Right-click a legendary weapon to use its power.'],
  'key.drop': ['bags', null, 'Drop item'], 'key.swapOffhand': ['fight', null, 'Swap hands', 'Moves the held item to your other hand.'],
  'keybinds.bettercombat.feint': ['fight', null, 'Stop a swing halfway'],
  'keybinds.bettercombat.toggle_mine_with_weapons': ['fight', null, 'Mine with weapons on/off'],
  'key.legendary_monsters.helmet_ability': ['fight', 'ALT 1', 'Helmet power: Annihilator', 'Hold it with the Annihilator helmet on.'],
  'key.butchery.evokermaskpress': ['fight', 'ALT 1', 'Helmet: Evoker sound', 'Only with the Evoker mask on.'],
  'key.butchery.pillagernosepress': ['fight', 'ALT 1', 'Helmet: Pillager sound', 'Only with the Pillager mask on.'],
  'key.butchery.vindicatornosepress': ['fight', '', 'Helmet: Vindicator sound', 'Does not work yet: the mod checks for the wrong mask.'],
  'key.legendary_monsters.mossy_chestplate_ability': ['fight', 'ALT 2', 'Chestplate power: Mossy', 'Hold it with the Mossy Chestplate on. Also the roar of a Skeloraptor you ride.'],
  'key.antarchy.royal_inversion_toggle': ['fight', 'ALT 2', 'Chestplate power: Inversion', 'Only with the Royal Assailant chestplate.'],
  'key.antarchy.royal_boundary': ['fight', 'ALT 2', 'Chestplate power: Boundary', 'Only with the Royal Guardian chestplate.'],
  'key.samurai_dynasty.raijin_cloud': ['fight', 'ALT 2', "Armour power: Raijin's cloud", 'Only with the full Raijin set.'],
  'key.legendary_monsters.fiery_boots_ability': ['fight', 'ALT 4', 'Boots power: Fiery shockwave', 'Hold it with the Fiery Boots on.'],
  'key.legendary_monsters.roar_ability': ['ride', '', 'Skeloraptor roar', 'Not used by the mod. The roar listens to the Mossy chestplate key (Alt + 2).'],
  'key.antarchy.brutalfly_flap': ['fight', null, 'Brutalfly wings: flap', 'Hold and let go while gliding.'],
  'key.antarchy.tigers_eye_camouflage': ['fight', null, "Tiger's Eye camouflage", "Only with the full Tiger's Eye set."],
  'supplementaries.keybind.quiver': ['fight', 'y', 'Quiver: choose arrows', 'Hold it and scroll. You need a quiver.'],
  'key.antarchy.portal_gun_reset': ['fight', 'x', 'Portal gun: reset', 'Hold it and click, with the Portal Gun in hand.'],
  'key.antarchy.portal_gun_zoom': ['fight', 'c', 'Portal gun: zoom', 'With the Portal Gun in hand.'],
  // riding
  'key.dragon_fireAttack': ['ride', 'z', 'Dragon: breath', 'Hold it while you ride your dragon.'],
  'key.dragon_down': ['ride', 'x', 'Dragon: fly down', 'Space flies up.'],
  'key.dragon_strike': ['ride', 'c', 'Dragon: bite', 'Hold it while you ride your dragon.'],
  'key.dragon_change_view': ['ride', null, 'Dragon: camera distance', 'In third person (F5).'],
  'key.antarchy.mount_beam': ['ride', 'z', 'Royal mount: beam'], 'key.antarchy.mount_flight_toggle': ['ride', 'x', 'Mount: flying on/off', 'Royal mounts and the Hercules Beetle.'],
  'key.antarchy.mount_signature': ['ride', 'c', 'Royal mount: special attack'],
  'key.antarchy.mount_special': ['ride', null, 'Mount: charge', 'Hold it on Dorrie, the Hercules Beetle or a royal mount.'],
  'key.ghasts_update.up_ghast': ['ride', null, 'Happy ghast: up'], 'key.ghasts_update.down_ghast': ['ride', null, 'Happy ghast: down'],
  'key.simplebikes.bike_action': ['ride', null, 'Bike: boost', 'Hold to charge, let go to boost.'],
  // magic
  'key.botania_corporea_request': ['magic', null, 'Corporea: ask for this item', 'Point at an item near a Corporea Index. Shift asks for a stack.', true],
  // bags
  'key.inventory': ['bags', null, 'Inventory', 'Buttons in the inventory also open quests, teams, claims and the extra slots.'],
  'key.pickItem': ['build', null, 'Pick block'],
  'quark.keybind.variant_selector': ['build', '', 'Block variants', 'Switched off in this pack.'],
  'key.backpacked.open_backpack': ['bags', null, 'Backpacked backpack', 'Opens your worn backpack. Without one it opens the backpack slots.'],
  'key.backpacked.open_management': ['bags', 'comma', 'Backpacked: slots and looks', 'Put a backpack on or unlock more slots.'],
  'key.curios.open.desc': ['bags', null, 'Curios slots', 'Rings, charms, wallet and belts. Also a button in the inventory.'],
  'accessories.key.open_accessories_screen': ['bags', null, 'Accessory slots', 'Extra gear slots. Also a button in the inventory.'],
  'cos.key.opencosarmorinventory': ['bags', null, 'Cosmetic armour', 'Looks only. Also a button in the inventory.'],
  'quark.keybind.change_hotbar': ['bags', 'j', 'Swap hotbar row', 'Then press 1, 2 or 3 to choose the row.'],
  'key.inventorysorter.sort': ['bags', null, 'Sort a chest', 'Click the wheel inside a chest.'],
  'key.inventorybackups.open': ['bags', 'f8', 'Inventory backups', 'Admins only.'],
  'key.carry.desc': ['bags', null, 'Carry On', 'Without a key it uses Sneak, so leave it empty.'],
  // map and land
  'gui.xaero_open_map': ['map', null, 'World map'], 'gui.xaero_enlarge_map': ['map', 'u', 'Big minimap', 'Hold it.'],
  'gui.xaero_waypoints_key': ['map', 'i', 'Waypoint list'], 'gui.xaero_new_waypoint': ['map', 'period', 'New waypoint', 'Marks the place where you stand.'],
  'gui.xaero_instant_waypoint': ['map', null, 'Quick waypoint', 'A temporary mark where you stand.'],
  'gui.xaero_minimap_settings': ['map', '', 'Minimap settings'], 'gui.xaero_open_settings': ['map', '', 'World map settings', 'Also a button on the world map.'],
  'gui.xaero_quick_confirm': ['map', null, 'Map: confirm the world', 'Only when the map asks.'],
  'key.ftbchunks.claim_manager': ['map', 'apostrophe', 'Claim land', 'Protects chunks so others cannot build or break there.'],
  'key.ftbchunks.map': ['map', '', 'Land map', 'Shows who owns which land. Also a button in the inventory.'],
  'key.ftbchunks.minimap.zoomIn': ['map', '', 'Land minimap: zoom in', 'That minimap is off in this pack.'], 'key.ftbchunks.minimap.zoomOut': ['map', '', 'Land minimap: zoom out', 'That minimap is off in this pack.'],
  // talk
  'key.voice_chat': ['talk', null, 'Voice chat menu', 'Microphone, volume of each player, groups and hiding the icons.'],
  'key.push_to_talk': ['talk', 'caps.lock', 'Talk', 'Hold it to speak, when voice chat is set to push to talk.'],
  'key.mute_microphone': ['talk', 'left.bracket', 'Mute microphone'], 'key.voice_chat_group': ['talk', 'right.bracket', 'Voice groups', 'Talk with friends at any distance.'],
  'key.whisper': ['talk', null, 'Whisper', 'Hold it so only players close by hear you.'],
  'key.disable_voice_chat': ['talk', '', 'Voice chat on/off', 'Also in the voice chat menu.'], 'key.hide_icons': ['talk', '', 'Hide voice icons', 'Also in the voice chat menu.'],
  'key.chat': ['talk', null, 'Chat'], 'key.command': ['talk', null, 'Type a command'], 'key.playerlist': ['talk', null, 'Who is online'],
  'key.socialInteractions': ['talk', 'home', 'Hide or report players'],
  'key.ftbteams.open_gui': ['talk', null, 'Team menu', 'Use the button in the inventory. The key reacts to every key press, so it has none.'],
  // daily life
  'key.ftbquests.quests': ['daily', 'o', 'Quest book', 'Also a button in the inventory.'], 'key.handyphone.expand': ['daily', 'p', 'Phone'],
  'key.handyphone.sound_mode': ['daily', null, 'Phone: sound, vibrate or silent'], 'key.ftbquests.cycle_pinned_tracker': ['daily', null, 'Pinned quests: next view'],
  'key.lightmanscurrency.open_wallet': ['daily', 'semicolon', 'Wallet', 'Put a wallet in your Curios slots first.'],
  'key.lightmanscurrency.portable_atm': ['daily', null, 'Portable ATM', 'Put it in your Curios slots first.'], 'key.lightmanscurrency.portable_terminal': ['daily', null, 'Portable trade terminal', 'Put it in your Curios slots first.'],
  'key.antos.open_antos': ['daily', 'f6', 'AntOS computer', 'Archive and tasks of the Antarchy mod.'],
  'key.antos.archive_lookup': ['daily', 'y', 'Look up in AntOS', 'Hold it over an item, with an Antroid phone on you.'],
  'key.antos.toggle_task_tracker': ['daily', null, 'AntOS task list on/off'],
  'key.afkstation.force': ['daily', 'pause', 'Go AFK now', 'Starts by itself when you stand still for a while.'], 'key.afkstation.ui': ['daily', 'f9', 'AFK settings'],
  'key.afkstation.toggle': ['daily', '', 'AFK camera on/off', 'Also in the AFK settings.'], 'key.afkstation.style': ['daily', '', 'AFK camera style', 'Also in the AFK settings.'],
  'key.cinematic.sit': ['daily', 'enter', 'Sit at the campfire', 'Look at a campfire first.'], 'key.pfm.toiletUse': ['daily', 'enter', 'Use the toilet', 'Sit on it first.'],
  'key.food.animation': ['daily', '', 'Eat', 'Right-click does the same.'],
  // building
  'key.effortlessbuilding.open_radial_menu': ['build', 'grave.accent', 'Building modes', 'Hold it and choose: lines, walls, floors and more.'],
  'key.effortlessbuilding.open_modifiers_screen': ['build', 'insert', 'Mirror and repeat', 'Mirror or repeat what you build.'],
  'key.effortlessbuilding.undo.desc': ['build', 'CONTROL backspace', 'Undo building', 'For blocks placed with a building mode.'], 'key.effortlessbuilding.redo.desc': ['build', 'CONTROL enter', 'Redo building', 'For blocks placed with a building mode.'],
  'quark.keybind.lock_rotation': ['build', 'delete', 'Lock block direction', 'Blocks keep facing the same way. Press again to stop.'],
  'key.bridgingmod.toggle_bridging': ['build', 'end', 'Easy bridging on/off', 'Places blocks in front of you while you bridge.'],
  'create.keyinfo.toolbelt': ['build', null, 'Create: toolbox', 'Near a toolbox.'], 'create.keyinfo.toolmenu': ['build', null, 'Create: schematic tools', 'Hold it with a schematic in hand.'],
  'create.keyinfo.alt_modifier': ['build', '', 'Create: Alt', 'Not used by Create.'], 'create.keyinfo.shift_modifier': ['build', null, 'Create: more details'], 'create.keyinfo.ctrl_modifier': ['build', null, 'Create: scroll and select'],
  'create.keyinfo.rotate_menu': ['build', null, 'Create: wrench wheel', 'Hold it with a wrench in hand.'],
  'key.ponder.ponder': ['build', null, 'Ponder', 'Hold it over an item to see how it works.', true],
  'treechop.key.open_settings_overlay': ['build', '', 'TreeChop settings', 'Sneak to chop one block instead of the tree.'],
  'key.saveToolbarActivator': ['build', null, 'Creative: save hotbar', 'With a number, in the creative menu.', true], 'key.loadToolbarActivator': ['build', null, 'Creative: load hotbar', 'With a number, in the creative menu.', true],
  'key.veinmining.activate.desc': ['build', null, 'Vein mining', 'Works by itself with the enchantment. Sneak to mine one block.'],
  // screen and camera
  'key.togglePerspective': ['screen', null, 'Change camera'], 'key.screenshot': ['screen', null, 'Screenshot'], 'key.fullscreen': ['screen', null, 'Full screen'], 'key.advancements': ['screen', null, 'Advancements'],
  'quark.keybind.camera_mode': ['screen', null, 'Photo mode', '1 to 5 change the look, Enter takes the photo.'], 'quark.keybind.back': ['screen', null, 'Go back in menus', null, true],
  'iris.keybind.toggleShaders': ['screen', 'f10', 'Shaders on/off'], 'iris.keybind.shaderPackSelection': ['screen', '', 'Choose a shader', 'Also in Options > Video Settings.'], 'iris.keybind.reload': ['screen', '', 'Reload shaders'],
  'key.inventoryhud.toggle': ['screen', 'page.up', 'Item list on screen on/off'], 'key.inventoryhud.openconfig': ['screen', 'page.down', 'Item list settings'],
  'key.itemglintrelight.open_config': ['screen', '', 'Item glow settings'], 'fpsreducer.key.openGui': ['screen', '', 'FPS Reducer settings'], 'fpsreducer.key.forceIdle': ['screen', '', 'Lower FPS now', 'Happens by itself when you are away.'],
  'key.dungeonconfig.open': ['screen', '', 'Dungeon settings', 'Admins only.'],
  'key.jade.config': ['screen', null, 'Block info settings'], 'key.jade.show_overlay': ['screen', null, 'Block info on/off'], 'key.jade.toggle_liquid': ['screen', null, 'Block info: liquids'], 'key.jade.narrate': ['screen', null, 'Block info: read aloud'], 'key.jade.show_details': ['screen', null, 'Block info: more'],
  'key.cinematic.look': ['screen', null, 'Look around in a scene', 'Hold it while you sit or work.'], 'key.cinematic_respawn.skip_cinematic': ['screen', null, 'Skip the respawn scene'],
  // CMDCam: every player could use these and leave points and tilts behind. Admins use /cam, or set keys here.
  'key.zoomin': ['screen', '', 'Camera tool: zoom in'], 'key.centerzoom': ['screen', '', 'Camera tool: reset zoom'], 'key.zoomout': ['screen', '', 'Camera tool: zoom out'],
  'key.rollleft': ['screen', '', 'Camera tool: tilt left'], 'key.rollcenter': ['screen', '', 'Camera tool: reset tilt'], 'key.rollright': ['screen', '', 'Camera tool: tilt right'],
  'key.point': ['screen', '', 'Camera tool: add point', 'Or type /cam add.'], 'key.startStop': ['screen', '', 'Camera tool: start or stop', 'Or type /cam start.'], 'key.clearPoint': ['screen', '', 'Camera tool: clear points', 'Or type /cam clear.'],
};
for (let i = 1; i <= 9; i++) A['key.hotbar.' + i] = ['bags', null, 'Hotbar slot ' + i];

// Actions that may share a key: only one can be in use at a time, or they are meant to work together (jump and fly up).
const shared = [
  ['key.jump', 'key.ghasts_update.up_ghast', 'key.cinematic_respawn.skip_cinematic', 'key.simplebikes.bike_action'],
  ['key.sprint', 'key.ghasts_update.down_ghast', 'create.keyinfo.ctrl_modifier', 'key.antarchy.mount_special'],
  ['key.sneak', 'create.keyinfo.shift_modifier', 'key.jade.show_details', 'key.antarchy.brutalfly_flap'],
  ['create.keyinfo.toolmenu', 'create.keyinfo.toolbelt', 'key.cinematic.look'],
  ['key.dragon_fireAttack', 'key.antarchy.mount_beam'],
  ['key.dragon_down', 'key.antarchy.mount_flight_toggle', 'key.antarchy.portal_gun_reset', 'key.skm4core.give_money'],
  ['key.dragon_strike', 'key.antarchy.mount_signature', 'key.antarchy.portal_gun_zoom'],
  ['key.legendary_monsters.helmet_ability', 'key.butchery.evokermaskpress', 'key.butchery.pillagernosepress'],
  ['key.legendary_monsters.mossy_chestplate_ability', 'key.antarchy.royal_inversion_toggle', 'key.antarchy.royal_boundary', 'key.samurai_dynasty.raijin_cloud'],
  ['key.cinematic.sit', 'key.pfm.toiletUse'],
  ['key.saveToolbarActivator', 'key.botania_corporea_request'],
];

const fixed = {
  'key.keyboard.escape': ['Pause menu, and closes every screen.'],
  'key.keyboard.f1': ['Hides everything on the screen. Press again to bring it back.'],
  'key.keyboard.f3': ['Debug screen: coordinates, FPS and more.'],
  'key.keyboard.r': ['In an inventory: shows how to make the item under the mouse.'],
  'key.keyboard.u': ['In an inventory: shows what the item under the mouse is used for.'],
  'key.keyboard.a': ['In an inventory: saves the item under the mouse as a favourite.'],
};

// {action name} becomes the key the player has set
const tips = [
  'Riding something? {key.dragon_fireAttack}, {key.dragon_down} and {key.dragon_strike} are its buttons.',
  'Armour powers are Alt + a number. 1 helmet, 2 chest, 4 boots.',
  'Sneak with empty hands and right-click to carry a chest or an animal.',
  'In an inventory, R shows the recipe of an item and U shows its uses.',
  'Hold {key.push_to_talk} to talk. {key.voice_chat} opens the voice menu.',
  "Claim your land with the {key.ftbchunks.claim_manager} key so nobody breaks your base.",
  'Hold {key.ponder.ponder} over a Create item to see how it works.',
  'Updates never change a key you set yourself.',
  'Sneak to mine one block without vein mining.',
];

const first = ['gui.xaero_open_map', 'key.ftbquests.quests', 'key.handyphone.expand', 'key.push_to_talk', 'key.voice_chat', 'key.backpacked.open_backpack',
  'key.block_factorys_bosses.dodge_roll', 'key.ftbchunks.claim_manager', 'key.curios.open.desc', 'key.lightmanscurrency.open_wallet', 'gui.xaero_new_waypoint', 'key.effortlessbuilding.open_radial_menu'];

// ---- check and write -----------------------------------------------------------------------------------------
const byName = new Map(dump.map(k => [k.name, k]));
byName.set('key.skm4core.key_guide', { name: 'key.skm4core.key_guide', def: 'key.keyboard.k', defMod: 'NONE', ctx: ':IN_GAME' });
byName.set('key.skm4core.give_money', { name: 'key.skm4core.give_money', def: 'key.keyboard.x', defMod: 'NONE', ctx: ':IN_GAME' });
for (const n of [...Object.keys(A), ...shared.flat(), ...first]) if (!byName.has(n)) throw new Error('unknown action ' + n);
const defaults = [], old = [], actions = {}, now = [];
for (const [name, k] of byName) {
  const a = A[name];
  let key = k.def, mod = k.defMod;
  if (a && a[1] !== null && a[1] !== undefined) {
    const p = a[1].split(' ');
    mod = p.length > 1 ? p[0] : 'NONE';
    key = p[0] === '' ? 'key.keyboard.unknown' : 'key.keyboard.' + p[p.length - 1];
  }
  if (key !== k.def || mod !== k.defMod) {
    defaults.push('key_' + name + ':' + key + (mod === 'NONE' ? '' : ':' + mod));
    old.push(name + '=' + k.def + ':' + k.defMod);
  }
  if (a) actions[name] = { group: a[0], name: a[2], ...(a[3] ? { tip: a[3] } : {}), ...(a[4] ? { menu: true } : {}) };
  now.push({ name, key, mod, menu: k.ctx.endsWith(':GUI') || !!(a && a[4]) });
}
let bad = 0;
for (let i = 0; i < now.length; i++) for (let j = i + 1; j < now.length; j++) {
  const x = now[i], y = now[j];
  if (x.key === 'key.keyboard.unknown' || x.key !== y.key || x.mod !== y.mod || x.menu !== y.menu) continue;
  if (shared.some(s => s.includes(x.name) && s.includes(y.name))) continue;
  bad++;
  console.log('CLASH', x.key, x.mod, x.name, '|', y.name);
}
const write = (f, s) => { fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, s); };
write(path.join(pack, 'config/defaultoptions/keybindings.txt'), defaults.join('\n') + '\n');
write(path.join(assets, 'old_default_keys.txt'), '# Written by tools/key-layout.js: the original key of every action the pack moves\n' + old.join('\n') + '\n');
write(path.join(assets, 'keyguide.json'), JSON.stringify({ groups, actions, shared, fixed, tips, first }, null, 1) + '\n');
console.log(now.length + ' actions, ' + defaults.length + ' moved, ' + bad + ' clashes, ' + now.filter(k => k.key === 'key.keyboard.unknown').length + ' without a key');
process.exitCode = bad ? 1 : 0;
