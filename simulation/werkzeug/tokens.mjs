// Schreibt die Farbteile von look-app-2/tokens.json neu, immer passend zu js/theme.js, dazu Prüfwerte für die Kotlin-Fassung.
import fs from 'fs';
import { BONE, COLORS, contrast, DARK, derive, GROUNDS, LIGHT, PRESETS } from '../js/theme.js';
const dir = new URL('../../look-app-2/', import.meta.url), file = new URL('tokens.json', dir);
const t = JSON.parse(fs.readFileSync(file));
const rate = c => ({ textAufBg: contrast(c.text, c.bg), mutedAufBg: contrast(c.muted, c.bg), onAccentAufAccent: contrast(c.onAccent, c.accent), accentLineAufBg: contrast(c.accentLine, c.bg), accentTextAufSurfaceHigh: contrast(c.accentText, c.surfaceHigh) });
const round = o => Object.fromEntries(Object.entries(o).map(([k, v]) => [k, +v.toFixed(1)]));
delete t.texture; delete t.designs; delete t.defaultDesign;
const out = { $info: t.$info, aussehen: {
  standard: { farbe: '#364F29', hintergrund: 'keller' },
  hinweis: 'Gespeichert werden nur Farbe und Hintergrund. Alle Rollen rechnet derive() aus, siehe DESIGN.md. Die Designs hier sind fertig gerechnete Beispiele.',
  farben: COLORS.map(({ name, hex }) => ({ name, hex })), hintergruende: GROUNDS.map(g => ({ id: g.id, name: g.name })),
  ableitung: { knochenFarbton: BONE, dunkel: DARK, hell: LIGHT, werte: '[Helligkeit L, Sättigung C] in OKLCH' },
  designs: Object.fromEntries(PRESETS.map(p => { const c = derive(p.hex, p.ground); return [p.id, { name: p.name, farbe: p.hex, hintergrund: p.ground, colors: c, kontrast: round(rate(c)) }]; })),
}, ...t };
out.plates = { ...t.plates, farben: { leicht: { rand: 'accentLine', scheibe: 'iron', rille: 'ironLo', nabe: 'ironHi' }, mittel: { rand: 'accentLine', scheibe: 'iron', rille: 'ironLo', griffe: 'bg', nabe: 'ironHi' }, schwer: { scheibe: 'accent', rille: 'plateMark', praegung: 'plateMark', nabenring: 'plateMark', nabe: 'hub', nabenlinie: 'ironHi' }, loch: 'bg', abplatzer: 'chip', licht: '#FFFFFF, Deckkraft 0.35, bei schwer 0.40', schatten: '#000000, Deckkraft 0.32' } };
out.wand = { dateien: ['../sim/img/lage-dunkel.webp', '../sim/img/lage-hell.webp', '../sim/img/lage-schimmel.webp'], farben: ['#000000', 'mouldHi', 'mould'], deckkraftHell: [0.3, 0.45, 1], schlicht: 'keine Wand, nur bg', hinweis: 'Drei Masken, nur die Deckkraft zählt. Auf Fenstergröße gezogen, scrollt nicht mit.' };
fs.writeFileSync(file, JSON.stringify(out, null, 1));
const probes = ['#364F29', '#29414F', '#43345A', '#572018', '#74391F', '#6E5A1C', '#C9C6AE', '#000000', '#FFFFFF', '#808080', '#FF0000', '#00FF00', '#0000FF', '#FFFF00', '#00FFFF', '#FF00FF', '#010203', '#FEFDFB', '#7FFF00', '#3A0A2E'];
fs.writeFileSync(new URL('farben-pruefwerte.json', dir), JSON.stringify(probes.flatMap(hex => GROUNDS.map(g => ({ farbe: hex, hintergrund: g.id, ergebnis: derive(hex, g.id) }))), null, 0).replace(/\},\{"farbe/g, '},\n{"farbe'));
console.log('fertig', Object.keys(out.aussehen.designs).map(k => k + ' ' + JSON.stringify(out.aussehen.designs[k].kontrast)).join('\n'));
