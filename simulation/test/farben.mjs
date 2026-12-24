// node test/farben.mjs: prüft derive() mit vielen Farben auf allen Hintergründen
import { derive, contrast, toHex, COLORS, GROUNDS, PRESETS } from '../js/theme.js';

const seeds = new Set(['#FFFFFF', '#000000', '#FFFF00', '#FF0000', '#00FF00', '#0000FF', '#00FFFF', '#FF00FF', '#808080', '#777777', '#767676', '#010101', '#FEFEFE', '#0A0D09', '#B7B9A6', ...COLORS.map(c => c.hex)]);
for (let h = 0; h < 360; h += 15) for (const l of [0.12, 0.3, 0.45, 0.6, 0.75, 0.93]) for (const c of [0.02, 0.09, 0.3]) seeds.add(toHex(l, c, h));
const rules = [
  ['onAccent', 'accent', 4.5], ['accentText', 'bg', 4.5], ['accentText', 'surface', 4.5], ['accentText', 'surfaceHigh', 4.5],
  ['accentLine', 'bg', 3], ['accentLine', 'surface', 3], ['accentLine', 'surfaceHigh', 3], ['accent', 'bg', 1.5],
  ['text', 'bg', 7], ['text', 'surfaceHigh', 7], ['muted', 'bg', 4.5], ['muted', 'surface', 4.5], ['muted', 'surfaceHigh', 4.5],
  ['danger', 'bg', 4.5], ['danger', 'surface', 4.5], ['danger', 'surfaceHigh', 4.5], ['steel', 'bg', 3], ['accentText', 'accentDim', 3], ['level3', 'bg', 3],
];
const worst = {}; let bad = 0;
const t0 = performance.now();
for (const s of seeds) for (const g of GROUNDS) {
  const c = derive(s, g.id);
  for (const [k, v] of Object.entries(c)) if (!/^#[0-9A-F]{6}$/.test(v)) { bad++; console.log('kaputt', s, g.id, k, v); }
  if (!(contrast(c.level1, c.bg) < contrast(c.level2, c.bg) && contrast(c.level2, c.bg) < contrast(c.level3, c.bg))) { bad++; if (bad < 20) console.log('Stufen nicht geordnet', s, g.id, c.level1, c.level2, c.level3); }
  for (const [a, b, min] of rules) {
    const r = contrast(c[a], c[b]), key = `${a} auf ${b}`;
    if (!(worst[key]?.r <= r)) worst[key] = { r: +r.toFixed(2), min, s, g: g.id };
    if (r < min) { bad++; if (bad < 20) console.log('zu schwach', key, r.toFixed(2), s, g.id, c[a], c[b]); }
  }
}
const ms = (performance.now() - t0) / (seeds.size * 3);
console.log(`${seeds.size} Farben x ${GROUNDS.length} Hintergründe, ${bad} Fehler, ${ms.toFixed(2)} ms pro Ableitung`);
for (const [k, w] of Object.entries(worst)) console.log(' ', k.padEnd(28), w.r, '(mindestens', w.min + ')', w.s, w.g);
if (process.argv[2]) for (const p of PRESETS) console.log(p.name, derive(p.hex, p.ground));
process.exit(bad ? 1 : 0);
