// Erfolge: Bedingungen und Fortschritt. Ohne Anzeige.
import { addDays, daysBetween, weekStart } from './dates.js';
import { BASIC, isVisit, setVolume, sickDaysBetween, visitsBetween } from './rules.js';

const visitDays = s => new Set(s.workouts.filter(w => isVisit(w)).map(w => w.date)).size;
const total = s => s.workouts.reduce((n, w) => n + w.entries.reduce((m, e) => m + e.sets.reduce((k, x) => k + setVolume(x), 0), 0), 0) / 1000;
const recs = s => s.workouts.reduce((n, w) => n + (w.rec || 0), 0);
const heaviest = (s, ex) => Math.max(0, ...s.workouts.flatMap(w => w.entries.filter(e => !ex || e.ex === ex).flatMap(e => e.sets.map(x => (x.r > 0 ? x.w || 0 : 0)))));
/** Tage seit dem letzten Kranktag, sonst seit dem ersten Training. */
function healthy(s) {
  const first = s.workouts[0]?.date;
  if (!first || s.sick.some(p => s.day >= p.from && s.day <= p.to)) return 0;
  const last = s.sick.filter(p => p.to < s.day).map(p => p.to).sort().at(-1);
  return daysBetween(last && last > first ? last : first, s.day);
}
/** Längste Reihe von Wochen mit erreichtem Ziel. Wochen mit Kranktagen pausieren nur. */
function weeks(s) {
  if (!s.workouts.length) return 0;
  let n = 0, best = 0;
  for (let w = weekStart(s.workouts[0].date); w <= s.day; w = addDays(w, 7)) {
    if (visitsBetween(s, w, addDays(w, 6)) >= s.goal) best = Math.max(best, ++n);
    else if (!sickDaysBetween(s, w, addDays(w, 6)) && addDays(w, 6) < s.day) n = 0;
  }
  return best;
}
/** Tage in Folge, an denen alle Supplements genommen wurden, bis gestern oder heute. */
function pills(s) {
  if (!s.supps.length) return 0;
  const start = s.supps.map(x => x.start).sort()[0]; let n = 0;
  for (let d = s.day; d >= start; d = addDays(d, -1)) {
    const all = s.supps.filter(x => x.days === 'taeglich' && d >= x.start).every(x => x.times.every(t => s.intake[`${x.id}|${d}|${t}`]));
    if (all) n++; else if (d < s.day) break;
  }
  return n;
}
const comeback = s => (s.sick.some(p => p.to < s.day && s.workouts.some(w => w.date > p.to && isVisit(w)) && s.workouts.some(w => w.date < p.from)) ? 1 : 0);
const gyms = s => new Set(s.workouts.map(w => w.place).filter(Boolean)).size;

/** id, Bereich, Name, Bedingung, Ziel, Einheit, Coins, Wert */
export const GROUPS = { dran: 'Dranbleiben', gesund: 'Gesund bleiben', kraft: 'Kraft', orte: 'Unterwegs', gym: 'Dein Gym' };
export const LIST = [
  ['erstes', 'dran', 'Der Anfang', 'Mach dein erstes Training', 1, '', 25, visitDays],
  ['besuche10', 'dran', 'Warmgelaufen', 'Geh 10-mal ins Gym', 10, 'Besuche', 50, visitDays],
  ['besuche50', 'dran', 'Stammgast', 'Geh 50-mal ins Gym', 50, 'Besuche', 150, visitDays],
  ['besuche100', 'dran', 'Hundert', 'Geh 100-mal ins Gym', 100, 'Besuche', 300, visitDays],
  ['besuche250', 'dran', 'Gehört zum Inventar', 'Geh 250-mal ins Gym', 250, 'Besuche', 500, visitDays],
  ['wochen4', 'dran', 'Ein Monat am Stück', 'Schaff 4 Wochen in Folge dein Ziel', 4, 'Wochen', 75, weeks],
  ['wochen12', 'dran', 'Drei Monate am Stück', 'Schaff 12 Wochen in Folge dein Ziel', 12, 'Wochen', 200, weeks],
  ['wochen26', 'dran', 'Halbes Jahr am Stück', 'Schaff 26 Wochen in Folge dein Ziel', 26, 'Wochen', 400, weeks],
  ['gesund90', 'gesund', 'Eiserne Gesundheit', 'Sei 3 Monate nicht krank', 90, 'Tage', 150, healthy],
  ['gesund180', 'gesund', 'Unkaputtbar', 'Sei 6 Monate nicht krank', 180, 'Tage', 300, healthy],
  ['zurueck', 'gesund', 'Wieder da', 'Trainiere nach einer Krankheit wieder', 1, '', 25, comeback],
  ['pillen30', 'gesund', 'Nichts vergessen', 'Nimm 30 Tage in Folge alle Supplements', 30, 'Tage', 100, pills],
  ['rekorde10', 'kraft', 'Stärker geworden', 'Stell 10 Rekorde auf', 10, 'Rekorde', 50, recs],
  ['rekorde50', 'kraft', 'Rekordjäger', 'Stell 50 Rekorde auf', 50, 'Rekorde', 200, recs],
  ['hundertkilo', 'kraft', 'Dreistellig', 'Schaff einen Satz mit 100 kg', 100, 'kg', 75, s => heaviest(s)],
  ['bank100', 'kraft', 'Die 100 auf der Bank', 'Drück 100 kg auf der Bank', 100, 'kg', 250, s => heaviest(s, 'barbell-bench-press')],
  ['tonnen150', 'kraft', 'Blauwal', 'Beweg insgesamt 150 Tonnen, so viel wiegt ein Blauwal', 150, 'Tonnen', 75, total],
  ['tonnen1000', 'kraft', 'Tausend Tonnen', 'Beweg insgesamt 1.000 Tonnen', 1000, 'Tonnen', 400, total],
  ['gyms3', 'orte', 'Auf Reisen', 'Trainiere in 3 verschiedenen Gyms', 3, 'Gyms', 150, gyms],
  ['gyms5', 'orte', 'Rumgekommen', 'Trainiere in 5 verschiedenen Gyms', 5, 'Gyms', 250, gyms],
  ['gyms10', 'orte', 'Überall zu Hause', 'Trainiere in 10 verschiedenen Gyms', 10, 'Gyms', 500, gyms],
  ['renoviert', 'gym', 'Frisch renoviert', 'Renovier deinen ganzen Keller', BASIC.length, 'Arbeiten', 200, s => BASIC.filter(r => s.gym.renovated.includes(r.id)).length],
  ['geraete12', 'gym', 'Voll ausgestattet', 'Stell 12 Dinge in dein Gym', 12, 'Dinge', 150, s => s.gym.items.length],
  ['anlage', 'gym', 'Volle Lautstärke', 'Bau die Musikanlage ganz aus', 4, 'Stufen', 100, s => Math.max(0, ...s.gym.items.filter(i => i.item === 'musikanlage').map(i => i.level))],
].map(([id, group, name, text, goal, unit, coins, value]) => ({ id, group, name, text, goal, unit, coins, value }));
export const byId = id => LIST.find(a => a.id === id);

/** Trägt neu Geschafftes ein und zahlt Coins aus. Einmal Geschafftes bleibt. Gibt die neuen Erfolge zurück. */
export function collect(state, date = state.day) {
  const fresh = LIST.filter(a => !state.earned[a.id] && a.value(state) >= a.goal);
  for (const a of fresh) { state.earned[a.id] = date; state.coins.push({ key: 'erfolg:' + a.id, amount: a.coins, reason: 'ERFOLG', text: `Erfolg: ${a.name}`, date }); }
  return fresh;
}
/** Offene Erfolge, der nächste zuerst. */
export const upcoming = state => LIST.filter(a => !state.earned[a.id]).map(a => ({ a, v: a.value(state) })).sort((x, y) => y.v / y.a.goal - x.v / x.a.goal);
