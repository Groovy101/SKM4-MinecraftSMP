// Generates the SKM4 Core item textures (original pixel art) as 16x16 PNGs, plus 8x previews.
// Usage: node textures.js <outDir> <previewDir>
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

function crc32(buf) {
  let c, crc = 0xffffffff;
  for (let n = 0; n < buf.length; n++) {
    c = (crc ^ buf[n]) & 0xff;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    crc = (crc >>> 8) ^ c;
  }
  return (crc ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function png(w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
function hex(c) { return [parseInt(c.slice(1, 3), 16), parseInt(c.slice(3, 5), 16), parseInt(c.slice(5, 7), 16), 255]; }

const ART = {
  tempest_edge: {
    pal: { O: '#0E1E38', W: '#FFFFFF', B: '#BFEAFF', b: '#5FB8EC', d: '#2D6FA8', Y: '#FFE36E', y: '#C99A1E', H: '#4B3C78', h: '#2A2046', E: '#FFF7A8' },
    rows: [
      '.............OOO',
      '............OWBO',
      '...........OWBbO',
      '..........OWBbdO',
      '.........OWBbdO.',
      '........OWBbdO..',
      '...E...OWBbdO...',
      '..EYE.OWBbdO....',
      '...OOOWBbdO.....',
      '..OYyOBbdO......',
      '..OyYYbdO.......',
      '...OYYyO........',
      '..OHOOYyO.......',
      '.OHhO.OOE.......',
      'OhHO......E.....',
      'OOO.............',
    ],
  },
  frostfang: {
    pal: { O: '#10304A', W: '#FFFFFF', I: '#D8F6FF', i: '#8FDDF5', d: '#3E9CC4', S: '#C7D3DE', s: '#7C8C9C', H: '#2F4E6E', h: '#1B3047' },
    rows: [
      '............OOOO',
      '...........OWIIO',
      '..........OWIidO',
      '.........OWIidO.',
      '........OWIidOI.',
      '.......OWIidO...',
      '......OWIidO....',
      '....IOWIidO.....',
      '.....WIidO......',
      '.OO.OIidO.......',
      '.OSOOidO........',
      '..OSSdO.........',
      '...OSSO.........',
      '..OHOOSO........',
      '.OhHO.OO........',
      '.OO.............',
    ],
  },
  soulreaper: {
    pal: { O: '#0B1F1A', G: '#7CF7CF', g: '#2FA985', d: '#16634E', W: '#E9FFF7', H: '#4A3426', h: '#2B1C12', S: '#56E0FF', s: '#1D7FA0' },
    rows: [
      '.....OOOOOO.....',
      '...OOWGGGGGOO...',
      '..OWGGgggggGHO..',
      '.OGgOOOOOOOdHO..',
      '.OgO......OHhO..',
      'OgO......OHhO...',
      'OdO.....OHhO....',
      'OO.....OHhO.....',
      '......OHhO......',
      '.....OHhO.......',
      '....OHhO........',
      '...OHhO.........',
      '..OHhO..........',
      '.OSsO...........',
      'OSsO............',
      'OOO.............',
    ],
  },
  emberbrand: {
    pal: { O: '#2A0C04', W: '#FFF1C2', Y: '#FFD15C', R: '#F2622A', r: '#B33612', d: '#6E1C08', K: '#5A5560', k: '#2E2A33', L: '#8E2B2B', l: '#4E1414' },
    rows: [
      '...........OOOOO',
      '..........OWYRRO',
      '.........OWYRrdO',
      '........OWYRrdO.',
      '.......OWYRrdO..',
      '......OWYRrdO...',
      '.....OWYRrdO....',
      '..OO.OYRrdO.....',
      '..OKOORrdO......',
      '...OKKrdO.......',
      '...OkKKO........',
      '..OLOOKkO.......',
      '.OLlO.OOO.......',
      'OLlO............',
      'OOlO............',
      '.OO.............',
    ],
  },
  voidpiercer: {
    pal: { O: '#16082B', W: '#F4E6FF', V: '#C58BFF', v: '#7A3BD1', d: '#3D1478', G: '#E8C66A', g: '#9C7A26', H: '#2E1F3E', h: '#1A1024', P: '#FF9CFF' },
    rows: [
      '..............OO',
      '.............OWO',
      '............OWVO',
      '...........OWVO.',
      '..........OWVO..',
      '.........OWVO...',
      '........OWvO....',
      '.....P.OVvO.....',
      '......OVvO......',
      '..OGGOVdO.......',
      '..OGgVdO........',
      '...OgGO.........',
      '..OHOGgO........',
      '.OHhO.GO.P......',
      'OhHO............',
      'OOO.............',
    ],
  },
  sealed_letter: {
    pal: { O: '#5A3A1A', P: '#F7ECD2', p: '#E2CF9F', R: '#C4302B', r: '#8A1C18', W: '#FFE0C0' },
    rows: [
      '................',
      '................',
      '................',
      'OOOOOOOOOOOOOOOO',
      'OpPPPPPPPPPPPPpO',
      'OPpPPPPPPPPPPpPO',
      'OPPpPPPPPPPPpPPO',
      'OPPPpPPPPPPpPPPO',
      'OPPPPpPRRPpPPPPO',
      'OPPPPPpRWRPPPPPO',
      'OPPPPPPrRrPPPPPO',
      'OPPPPPPPPPPPPPPO',
      'OppppppppppppppO',
      'OOOOOOOOOOOOOOOO',
      '................',
      '................',
    ],
  },
};

const [outDir, previewDir] = process.argv.slice(2);
fs.mkdirSync(outDir, { recursive: true });
if (previewDir) fs.mkdirSync(previewDir, { recursive: true });
for (const [name, art] of Object.entries(ART)) {
  if (art.rows.length !== 16) throw new Error(name + ': ' + art.rows.length + ' rows');
  const px = Buffer.alloc(16 * 16 * 4);
  art.rows.forEach((row, y) => {
    if (row.length !== 16) throw new Error(`${name} row ${y} has ${row.length} chars`);
    [...row].forEach((ch, x) => {
      if (ch === '.') return;
      const c = art.pal[ch];
      if (!c) throw new Error(`${name}: no colour for '${ch}'`);
      hex(c).forEach((v, i) => (px[(y * 16 + x) * 4 + i] = v));
    });
  });
  fs.writeFileSync(path.join(outDir, name + '.png'), png(16, 16, px));
  if (previewDir) {
    const S = 12, big = Buffer.alloc(16 * S * 16 * S * 4);
    for (let y = 0; y < 16 * S; y++) for (let x = 0; x < 16 * S; x++) {
      const si = ((y / S | 0) * 16 + (x / S | 0)) * 4, di = (y * 16 * S + x) * 4;
      const a = px[si + 3];
      const bg = ((x / S | 0) + (y / S | 0)) % 2 ? 200 : 170;
      for (let i = 0; i < 3; i++) big[di + i] = a ? px[si + i] : bg;
      big[di + 3] = 255;
    }
    fs.writeFileSync(path.join(previewDir, name + '.png'), png(16 * S, 16 * S, big));
  }
}
console.log('ok', Object.keys(ART).length, 'textures');
