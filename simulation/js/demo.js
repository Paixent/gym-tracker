// Erfundene Beispieldaten: ein halbes Jahr Training bis zum 28. Oktober 2026. Heute ist Donnerstag, der 29.
import { addDays, daysBetween, weekday } from './dates.js';
import { byName } from './catalog.js';
import { RULES, itemById, reward, upgradePrice } from './rules.js';

export const TODAY = '2026-10-29';
const FIRST = '2026-05-04';

function random(seed) {
  let a = seed;
  return () => { a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
}
const step = (v, s = 2.5) => Math.round(v / s) * s;

// Kennung der Übung, Sätze im Plan, Wiederholungen von bis, Pause, Gewicht im Mai und im Oktober, Schrittweite
const DAYS = {
  A: ['Brust und Trizeps', [['barbell-bench-press', 4, 6, 8, 150, 70, 77.5, 2.5], ['incline-dumbbell-bench-press', 4, 8, 10, 120, 20, 26, 2], ['cable-crossover', 3, 10, 12, 90, 12.5, 17.5, 2.5], ['cable-triceps-pushdown', 3, 10, 12, 90, 25, 32.5, 2.5], ['chest-dips', 2, 8, 12, 120, 0, 0, 0]]],
  B: ['Rücken und Schultern', [['wide-grip-lat-pulldown', 4, 8, 10, 120, 55, 67.5, 2.5], ['barbell-row', 4, 8, 10, 120, 50, 62.5, 2.5], ['dumbbell-shoulder-press', 3, 8, 10, 120, 16, 22, 2], ['dumbbell-lateral-raise', 3, 12, 15, 60, 8, 12, 2], ['alternating-dumbbell-curl', 2, 8, 12, 90, 12, 16, 2]]],
  C: ['Beine und Rumpf', [['barbell-back-squat', 4, 5, 8, 180, 95, 117.5, 2.5], ['leg-press', 4, 8, 12, 150, 110, 140, 5], ['lying-leg-curl', 4, 10, 12, 90, 22.5, 30, 2.5], ['crunch', 4, 15, 20, 60, 0, 0, 0]]],
};
// Woche für Woche das geschätzte Maximum beim Bankdrücken, ab 7. Mai
const BENCH = [86.3, 86.3, 87.5, 88.7, 87.5, 88.7, 90, 90, 91.2, 90.4, 92, 91.8, 93.3, 92.7, 94.2, 94.2, 95, 94.5, 95.8, 96.7, 96, 97.3, 97.1, 96.2, 95.6];
const OCTOBER = { 1: ['A', 2], 3: ['B', 1], 5: ['C', 3], 7: ['A', 2], 9: ['B', 3], 11: ['C', 1], 12: ['A', 2], 19: ['B', 1], 21: ['C', 2], 23: ['A', 3], 26: ['B', 3], 28: ['C', 2] };
const SICK = [{ id: 1, from: '2026-06-24', to: '2026-06-26', note: 'Magen' }, { id: 2, from: '2026-10-14', to: '2026-10-16', note: 'Erkältung' }];

function benchSet(max) { // Gewicht und Wiederholungen, die dem Maximum am nächsten kommen
  let bestSet = null;
  for (let w = 65; w <= 82.5; w += 2.5) for (let r = 5; r <= 8; r++) { const d = Math.abs(w * (1 + r / 30) - max) + (r < 6 ? 0.4 : 0); if (!bestSet || d < bestSet.d) bestSet = { w, r, d }; }
  return bestSet;
}

export function demoPlan() {
  return { name: 'Dreier-Split', days: Object.entries(DAYS).map(([key, [name, list]]) => ({ id: key, name, exercises: list.map(([n, sets, repsMin, repsMax, rest]) => ({ ex: byName(n), sets, repsMin, repsMax, rest, note: '' })) })) };
}

function workout(date, key, level, rnd) {
  const [title, list] = DAYS[key], t = daysBetween(FIRST, date) / daysBetween(FIRST, TODAY);
  const entries = (level === 1 ? list.slice(0, 3) : list).map(([name, planned, lo, hi, , from, to, inc], i) => {
    const n = level === 1 ? 3 : level === 3 ? planned + (i < 4 ? 1 : 0) + (key === 'C' && i < 2 ? 1 : 0) : planned, sets = [];
    const drift = (rnd() - 0.5) * 0.12;
    for (let k = 0; k < n; k++) {
      if (name === 'barbell-bench-press') {
        const b = benchSet(BENCH[Math.min(BENCH.length - 1, Math.max(0, Math.round(daysBetween('2026-05-07', date) / 7)))]);
        sets.push({ k: 'NORMAL', w: b.w, r: k < 2 ? b.r : Math.max(4, b.r - 1 - (k > 3 ? 1 : 0)) });
      } else sets.push({ k: 'NORMAL', w: inc ? step(from + (to - from) * Math.min(1, Math.max(0, t + drift)), inc) : 0, r: Math.max(lo, hi - Math.floor(k * 0.8 + rnd() * 1.4)) });
    }
    return { ex: byName(name), note: '', sets };
  });
  const n = entries.reduce((a, e) => a + e.sets.length, 0);
  return { id: 'w' + date, date, start: weekday(date) > 4 ? '11:10' : '17:40', min: Math.round(n * 3.5 + rnd() * 6), title, dayId: key, note: '', entries };
}

export function demoState() {
  const rnd = random(20261029), days = new Map();
  const free = d => (d >= '2026-08-10' && d <= '2026-08-23') || SICK.some(p => d >= p.from && d <= p.to);
  let turn = 0;
  for (let monday = FIRST; monday < '2026-09-28'; monday = addDays(monday, 7)) {
    const week = rnd() < 0.16 ? [0, 3] : rnd() < 0.25 ? [0, 2, 4, 5] : rnd() < 0.5 ? [0, 2, 4] : [1, 3, 5];
    for (const o of week) { const d = addDays(monday, o); if (!free(d)) days.set(d, ['ABC'[turn++ % 3], rnd() < 0.25 ? 1 : rnd() < 0.55 ? 2 : 3]); }
  }
  days.set('2026-09-29', ['C', 2]);
  for (const [d, x] of Object.entries(OCTOBER)) days.set(`2026-10-${d.padStart(2, '0')}`, x);

  const state = {
    v: 1, day: TODAY, look: { hex: '#364F29', ground: 'dunkel' }, gymStyle: 'KELLER',
    figure: { body: 'MANN', shirtColor: '#7E8583', trousers: 'LANG', trousersColor: '#15181A' },
    goal: 3, reminders: { supplements: true, rest: true }, fps: false,
    plan: demoPlan(), next: null, workouts: [], sick: SICK, run: null,
    supps: [
      { id: 1, name: 'Kreatin', amount: '5 g', times: ['8:00'], days: 'taeglich', start: '2026-09-01', end: null, reminder: true },
      { id: 2, name: 'Magnesium', amount: '1 Tablette', times: ['21:00'], days: 'taeglich', start: '2026-09-14', end: null, reminder: true },
    ],
    intake: {}, coins: [{ key: 'start', amount: RULES.startCoins, reason: 'START', text: 'Startguthaben', date: FIRST }],
    gym: { items: [], floorLevel: 0, wallId: 'standard', floorId: 'standard', owned: [], goal: 'kabelzug', nextId: 1 },
  };
  for (const date of [...days.keys()].sort()) {
    const w = workout(date, ...days.get(date), rnd);
    if (date === '2026-10-28') { // Zahlen wie im Entwurf: 16 Sätze, 9.640 kg, Rekord 120 kg x 5
      w.min = 58;
      const fix = [[[100, 8], [110, 6], [120, 5], [110, 6]], [[140, 10], [140, 10], [140, 10], [140, 10]], [[30, 11], [30, 11], [30, 11], [30, 11]], [[0, 20], [0, 18], [0, 16], [0, 15]]];
      w.entries.forEach((e, i) => { e.sets = fix[i].map(([a, r]) => ({ k: 'NORMAL', w: a, r })); });
    }
    if (date === '2026-10-23') w.entries[0].sets = [7, 7, 6, 6].map(r => ({ k: 'NORMAL', w: 77.5, r }));
    state.workouts.push(w);
    state.coins.push(...reward(state, w));
  }
  const missed = { 1: ['2026-09-06', '2026-09-20', '2026-10-11', '2026-10-24'], 2: ['2026-09-19', '2026-09-27', '2026-10-04', '2026-10-17', '2026-10-25'] };
  for (const s of state.supps) for (let d = s.start; d < TODAY; d = addDays(d, 1)) if (!missed[s.id].includes(d)) state.intake[`${s.id}|${d}|${s.times[0]}`] = s.times[0];
  state.intake[`1|${TODAY}|8:00`] = '8:04';

  // Gekauftes Gym. Die Plätze sucht der Bildschirm „Mein Gym“ beim ersten Öffnen.
  const buy = (key, amount, date) => state.coins.push({ key, amount: -amount, reason: 'KAUF', text: 'Einkauf', date });
  const shopping = [['kurzhanteln', 3], ['flachbank', 3], ['langhantel', 2], ['matte', 1], ['hantelregal', 1], ['brustpresse', 2], ['power_rack', 3], ['laufband', 1], ['kettlebells', 2], ['latzug', 2], ['wasserspender', 1], ['pflanze', 1], ['beinpresse', 1], ['sprungbox', 1]];
  for (const [item, lvl] of shopping) {
    const it = itemById(item), id = state.gym.nextId++, date = addDays(FIRST, 9 + id * 10);
    state.gym.items.push({ id, item, level: lvl, cell: null, rotation: 0 });
    buy('kauf:' + id, it.price, date);
    for (let l = 2; l <= lvl; l++) buy(`stufe:${id}:${l}`, upgradePrice(it, l), date);
  }
  for (const l of [1, 2, 3]) { state.gym.floorLevel = l; buy('flaeche:' + l, RULES.floorPrices[l - 1], addDays(FIRST, l * 40)); }
  return state;
}
