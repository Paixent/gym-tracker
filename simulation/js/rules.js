// Alle Regeln und Berechnungen, ohne Anzeige. Werte wie in Settings.kt (GameRules) und Gym.kt.
import { addDays, daysBetween, weekStart } from './dates.js';

export const RULES = {
  minSetsForVisit: 8, startCoins: 300, visitCoins: 100, weeklyGoalCoins: 60, recordCoins: 20, maxRecordsPerWeek: 3,
  comebackCoins: 40, comebackAfterDays: 14, extraVisitsPerWeek: 1, floorPrices: [300, 600, 1000, 1500, 2000],
};

/** id, Name, Preis, ausbaubar, Geräte der Übungen, die man daran macht. Wie GymItem in Gym.kt. */
export const ITEMS = [
  ['matte', 'Matte', 100, false], ['pflanze', 'Pflanze', 100, false], ['kettlebells', 'Kettlebells', 150, true], ['sprungbox', 'Sprungbox', 150, true],
  ['wasserspender', 'Wasserspender', 200, false], ['kurzhanteln', 'Kurzhanteln', 200, true], ['flachbank', 'Flachbank', 250, true], ['langhantel', 'Langhantel', 300, true],
  ['hantelregal', 'Hantelregal', 350, true], ['spinning_rad', 'Spinning-Rad', 400, true], ['laufband', 'Laufband', 450, true], ['rudergeraet', 'Rudergerät', 450, true],
  ['brustpresse', 'Brustpresse', 500, true], ['latzug', 'Latzug', 550, true], ['beinpresse', 'Beinpresse', 650, true], ['power_rack', 'Power Rack', 750, true],
  ['kabelzug', 'Kabelzug', 900, true], ['boxring', 'Boxring', 2500, true],
  ['musikanlage', 'Musikanlage', 150, true, [300, 600, 1200], ['Bluetooth-Box', 'Partybox', 'Standboxen mit Bass', 'Ganze Anlage']],
].map(([id, nameDe, price, upgradable, steps, stages]) => ({ id, nameDe, price, upgradable, steps, stages, max: steps ? steps.length + 1 : upgradable ? 3 : 1 }));
export const itemById = id => ITEMS.find(i => i.id === id);
/** Name eines Geräts in seiner Stufe. Nur die Musikanlage heißt in jeder Stufe anders. */
export const itemName = (id, level) => { const i = itemById(id); return i.stages?.[(level || 1) - 1] || i.nameDe; };
/** Renovieren: Der Raum fängt als räudiger Keller an, jede Arbeit macht ein Stück davon ordentlich. */
export const RENOVATIONS = [
  ['muell', 'Müll raus', 'Kartons, Müllsäcke, der alte Reifen und die Spinnweben kommen weg', 100],
  ['schimmel', 'Schimmel weg', 'Keine Schimmel- und Wasserflecken mehr an Wänden und Boden', 150],
  ['licht', 'Neues Licht', 'Eine helle Lampe statt der flackernden Glühbirne', 250],
  ['rohr', 'Rohr abdichten', 'Kein Tropfen mehr, Eimer und Pfütze sind weg', 300],
  ['fenster', 'Fenster tauschen', 'Die Bretter kommen ab, das Glas ist sauber', 400],
  ['tuer', 'Neue Tür', 'Die verrostete, schiefe Tür kommt raus', 500],
  ['waende', 'Wände verputzen', 'Kein bröckelnder Putz mehr, danach kannst du die Wand aussuchen', 700],
  ['boden', 'Boden neu', 'Keine Löcher und Risse mehr, danach kannst du den Boden aussuchen', 900],
  ['clean', 'Modern umbauen', 'Helles, modernes Gym. Zurück zum Keller geht jederzeit', 1500],
].map(([id, nameDe, text, price]) => ({ id, nameDe, text, price }));
export const renovation = id => RENOVATIONS.find(r => r.id === id);
/** Ohne den modernen Umbau, der ist ein Extra. */
export const BASIC = RENOVATIONS.filter(r => r.id !== 'clean');
export const upgradePrice = (item, toLevel) => item.steps ? item.steps[toLevel - 2] : Math.round(item.price * (toLevel === 2 ? 0.5 : 0.8) / 5) * 5;
/** Verkaufen bringt den vollen Preis zurück, auch den der Ausbaustufen. */
export const resale = owned => { const i = itemById(owned.item); let sum = i.price; for (let l = 2; l <= owned.level; l++) sum += upgradePrice(i, l); return sum; };

export const SET_KINDS = { NORMAL: 'Normaler Satz', AUFWAERMEN: 'Aufwärmsatz', DROPSATZ: 'Dropsatz', BIS_VERSAGEN: 'Bis zum Versagen' };
export const SET_MARK = { NORMAL: '', AUFWAERMEN: 'A', DROPSATZ: 'D', BIS_VERSAGEN: 'V' };

export const e1rm = s => (s.w > 0 && s.r > 0 && s.r <= 10 && s.k !== 'AUFWAERMEN' ? s.w * (1 + s.r / 30) : null);
export const setVolume = s => (s.w > 0 ? s.w * (s.r || 0) : 0);
export const doneSets = w => w.entries.reduce((n, e) => n + e.sets.filter(s => s.done !== false).length, 0);
export const volume = w => w.entries.reduce((n, e) => n + e.sets.reduce((m, s) => m + (s.done === false ? 0 : setVolume(s)), 0), 0);
export const isVisit = w => doneSets(w) >= RULES.minSetsForVisit;

export const isSick = (state, day) => state.sick.some(p => day >= p.from && day <= p.to);
export const visitsBetween = (state, from, to) => new Set(state.workouts.filter(w => w.date >= from && w.date <= to && isVisit(w)).map(w => w.date)).size;
export function sickDaysBetween(state, from, to) {
  let n = 0;
  for (const p of state.sick) { const a = p.from > from ? p.from : from, b = p.to < to ? p.to : to; if (a <= b) n += daysBetween(a, b) + 1; }
  return n;
}
export const weekVisits = (state, day) => visitsBetween(state, weekStart(day), addDays(weekStart(day), 6));

/** Wochen in Folge mit erreichtem Ziel. Wochen mit Kranktagen pausieren, die laufende Woche bricht nichts ab. */
export function streak(state) {
  let start = weekStart(state.day), n = 0;
  const first = state.workouts[0]?.date;
  if (!first) return 0;
  if (weekVisits(state, start) >= state.goal) n++;
  for (start = addDays(start, -7); addDays(start, 6) >= first; start = addDays(start, -7)) {
    if (weekVisits(state, start) >= state.goal) n++;
    else if (sickDaysBetween(state, start, addDays(start, 6)) === 0) break;
  }
  return n;
}

/**
 * Wie hart ein Training war: jeder Satz zählt im Verhältnis zum eigenen Durchschnitt dieser Übung,
 * das Ganze im Verhältnis zum Durchschnitt der letzten vier Wochen. 1 = leicht, 2 = mittel, 3 = schwer.
 */
export function level(state, workout) {
  const from = addDays(workout.date, -28);
  const before = state.workouts.filter(w => w.date >= from && w.date < workout.date);
  const perSet = new Map();
  for (const w of before) for (const e of w.entries) {
    const x = perSet.get(e.ex) || [0, 0];
    for (const s of e.sets) { x[0] += setVolume(s); x[1]++; }
    perSet.set(e.ex, x);
  }
  const score = w => w.entries.reduce((sum, e) => {
    const [v, n] = perSet.get(e.ex) || [0, 0];
    return sum + e.sets.reduce((m, s) => m + (s.done === false ? 0 : v > 0 ? Math.min(1.5, Math.max(0.5, setVolume(s) / (v / n))) : 1), 0);
  }, 0);
  if (before.length < 3) return doneSets(workout) >= 20 ? 3 : doneSets(workout) >= 12 ? 2 : 1;
  const ratio = score(workout) / (before.reduce((n, w) => n + score(w), 0) / before.length);
  return ratio < 0.8 ? 1 : ratio > 1.18 ? 3 : 2;
}

// ---------------------------------------------------------------- Übungen im Verlauf
export const lastEntry = (state, ex) => { for (let i = state.workouts.length - 1; i >= 0; i--) { const e = state.workouts[i].entries.find(x => x.ex === ex); if (e) return { ...e, date: state.workouts[i].date }; } return null; };
export function series(state, ex, metric = 'max') {
  const out = [];
  for (const w of state.workouts) for (const e of w.entries) if (e.ex === ex) {
    const v = metric === 'menge' ? e.sets.reduce((n, s) => n + setVolume(s), 0) : metric === 'wdh' ? Math.max(...e.sets.map(s => s.r || 0)) : metric === 'zeit' ? Math.max(...e.sets.map(s => s.sec || 0)) : Math.max(...e.sets.map(s => e1rm(s) || 0));
    if (v > 0) out.push({ date: w.date, v });
  }
  return out;
}
export function best(state, ex, before = '9999') {
  const b = { max: 0, weight: 0, weightReps: 0, reps: 0, date: null, count: 0 };
  for (const w of state.workouts) if (w.date < before) for (const e of w.entries) if (e.ex === ex) {
    b.count++;
    for (const s of e.sets) if (s.k !== 'AUFWAERMEN') {
      const m = e1rm(s) || 0;
      if (m > b.max) b.max = m;
      if ((s.w || 0) > b.weight || ((s.w || 0) === b.weight && (s.r || 0) > b.weightReps)) { b.weight = s.w || 0; b.weightReps = s.r || 0; b.date = w.date; }
      if ((s.r || 0) > b.reps) b.reps = s.r;
    }
  }
  return b;
}
/** Neue Rekorde eines Trainings gegenüber allem davor. Beim ersten Mal gibt es noch keinen. */
export function records(state, workout) {
  const out = [];
  for (const e of workout.entries) {
    const sets = e.sets.filter(s => s.done !== false && s.k !== 'AUFWAERMEN');
    if (!sets.length || out.some(r => r.ex === e.ex)) continue;
    const old = best({ workouts: state.workouts.filter(w => w !== workout && w.id !== workout.id) }, e.ex);
    if (!old.count) continue;
    const top = sets.reduce((a, s) => ((e1rm(s) || 0) > (e1rm(a) || 0) ? s : a));
    const heavy = sets.reduce((a, s) => ((s.w || 0) > (a.w || 0) ? s : a));
    const reps = Math.max(...sets.map(s => s.r || 0));
    if ((heavy.w || 0) > old.weight && old.weight > 0) out.push({ ex: e.ex, kind: 'Schwerster Satz', w: heavy.w, r: heavy.r });
    else if ((e1rm(top) || 0) > old.max + 0.01 && old.max > 0) out.push({ ex: e.ex, kind: 'Bestes geschätztes Maximum', w: top.w, r: top.r, max: e1rm(top) });
    else if (!old.weight && reps > old.reps) out.push({ ex: e.ex, kind: 'Meiste Wiederholungen', w: 0, r: reps });
  }
  return out;
}

/** Sätze je Muskelgruppe: Hauptmuskel 1, Hilfsmuskel 0,5. */
export function muscleSets(state, from, to, exercise, groupOf) {
  const sum = {};
  for (const w of state.workouts) if (w.date >= from && w.date <= to) for (const e of w.entries) {
    const ex = exercise(e.ex); if (!ex) continue;
    const n = e.sets.filter(s => s.k !== 'AUFWAERMEN' && s.done !== false).length, g = {};
    for (const m of ex.secondary || []) g[groupOf(m)] = 0.5;
    for (const m of ex.primary || []) g[groupOf(m)] = 1;
    for (const [k, f] of Object.entries(g)) sum[k] = (sum[k] || 0) + n * f;
  }
  return sum;
}

// ---------------------------------------------------------------- Coins
export const balance = state => state.coins.reduce((n, c) => n + c.amount, 0);
/** Was ein beendetes Training einbringt. Das Training steht dabei schon in state.workouts. */
export function reward(state, workout) {
  const out = [], has = k => state.coins.some(c => c.key === k);
  const add = (key, amount, reason, text) => { if (!has(key)) out.push({ key, amount, reason, text, date: workout.date }); };
  if (!isVisit(workout)) return out;
  const monday = weekStart(workout.date), sunday = addDays(monday, 6);
  const paid = state.coins.filter(c => c.reason === 'BESUCH' && c.date >= monday && c.date <= sunday).length;
  if (paid < state.goal + RULES.extraVisitsPerWeek) add('besuch:' + workout.date, RULES.visitCoins, 'BESUCH', 'Gym-Besuch');
  const previous = state.workouts.filter(w => w.date < workout.date && isVisit(w)).at(-1);
  if (previous) {
    const sick = state.sick.some(p => p.to >= previous.date && p.to < workout.date);
    const lately = state.coins.some(c => c.reason === 'COMEBACK' && daysBetween(c.date, workout.date) < RULES.comebackAfterDays);
    if (!lately && (sick || daysBetween(previous.date, workout.date) >= RULES.comebackAfterDays)) add('comeback:' + workout.date, RULES.comebackCoins, 'COMEBACK', sick ? 'Zurück nach Krankheit' : 'Zurück nach der Pause');
  }
  if (visitsBetween(state, monday, sunday) >= state.goal) add('ziel:' + monday, RULES.weeklyGoalCoins, 'WOCHENZIEL', 'Wochenziel erreicht');
  let left = RULES.maxRecordsPerWeek - state.coins.filter(c => c.reason === 'REKORD' && c.date >= monday && c.date <= sunday).length;
  for (const r of records(state, workout)) if (left-- > 0) add(`rekord:${workout.date}:${r.ex}`, RULES.recordCoins, 'REKORD', 'Neuer Rekord');
  return out;
}

// ---------------------------------------------------------------- Supplements
export const dueOn = (state, supp, day) => day >= supp.start && (!supp.end || day < supp.end) && (supp.days === 'taeglich' || (supp.days === 'training' ? state.workouts.some(w => w.date === day) || state.run?.date === day : supp.days.includes((new Date(day + 'T00:00Z').getUTCDay() + 6) % 7)));
export const intakeKey = (supp, day, time) => `${supp.id}|${day}|${time}`;
/** GENOMMEN, VERGESSEN, OFFEN oder null, wenn nichts fällig war. */
export function intakeStatus(state, supp, day, time) {
  if (!dueOn(state, supp, day) || day > state.day) return null;
  return state.intake[intakeKey(supp, day, time)] ? 'GENOMMEN' : day < state.day ? 'VERGESSEN' : 'OFFEN';
}
export const openToday = state => state.supps.flatMap(s => s.times.filter(t => intakeStatus(state, s, state.day, t) === 'OFFEN').map(time => ({ supp: s, time })));
