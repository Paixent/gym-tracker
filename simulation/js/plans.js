// Trainingspläne: Splits, Rhythmus und was an welchem Tag dran ist. Ohne Anzeige.
import { addDays, daysBetween, weekday } from './dates.js';

/**
 * Ein Plan hat Tage (Torso, Limbs, …) und einen Rhythmus:
 *   mode WECHSEL: cycle läuft durch, egal welcher Wochentag ist. null = Pause.
 *   mode WOCHE:   week[0..6] = Montag bis Sonntag. null = Pause.
 * missed gilt im Wechsel, wenn man einen Tag auslässt: WARTEN = der Tag bleibt dran, WEITER = der Plan läuft nach Kalender weiter.
 * anchor: am Tag date ist Stelle index im Wechsel dran.
 */
export const active = state => state.plans.find(p => p.id === state.planId) || state.plans[0] || null;
export const planDay = (plan, id) => plan?.days.find(d => d.id === id) || null;
const mod = (a, n) => ((a % n) + n) % n;

/** Stelle im Wechsel, die am Tag date dran ist. */
export function cycleAt(plan, date) {
  const n = plan.cycle.length;
  if (!n) return -1;
  const gap = daysBetween(plan.anchor.date, date);
  if (plan.missed === 'WEITER' || gap <= 0) return mod(plan.anchor.index + gap, n);
  let k = mod(plan.anchor.index, n);
  for (let i = 0; i < Math.min(gap, n + 1); i++) if (plan.cycle[k] === null) k = mod(k + 1, n); // Pausen vergehen, Trainings warten
  return k;
}
/** Was am Tag date dran ist: { day } oder { day: null } für Pause. today = Tag, ab dem die Zukunft geplant wird. */
export function dueOn(plan, date, today) {
  if (!plan || !plan.days.length) return null;
  if (plan.mode === 'WOCHE') return { day: planDay(plan, plan.week[weekday(date)]), index: weekday(date) };
  if (!plan.cycle.length) return null;
  const ahead = Math.max(0, daysBetween(today, date));
  const index = mod(cycleAt(plan, ahead ? today : date) + ahead, plan.cycle.length);
  return { day: planDay(plan, plan.cycle[index]), index };
}
/** Der nächste Trainingstag nach date. */
export function nextTraining(plan, date, today) {
  for (let i = 1; i <= 31; i++) { const d = addDays(date, i), x = dueOn(plan, d, today); if (x?.day) return { date: d, day: x.day }; }
  return null;
}
/** Nach einem Training: Der Wechsel geht nach diesem Tag weiter. */
export function advance(plan, dayId, date) {
  if (!plan || plan.mode !== 'WECHSEL' || plan.missed === 'WEITER') return;
  const n = plan.cycle.length, k = cycleAt(plan, date);
  for (let o = 0; o < n; o++) if (plan.cycle[mod(k + o, n)] === dayId) { plan.anchor = { date: addDays(date, 1), index: mod(k + o + 1, n) }; return; }
}
/** Heute soll Stelle index dran sein, der Rest rückt mit. */
export const shiftTo = (plan, index, today) => { plan.anchor = { date: today, index }; };

/** Stelle entfernen, hinzufügen oder verschieben, ohne dass sich ändert, was heute dran ist. */
export function editCycle(plan, today, f) {
  const k = cycleAt(plan, today), marked = plan.cycle.map((id, i) => ({ id, now: i === k }));
  const next = f(marked), at = next.findIndex(x => x.now);
  plan.cycle = next.map(x => x.id);
  plan.anchor = { date: today, index: at >= 0 ? at : Math.min(Math.max(0, k), Math.max(0, next.length - 1)) };
}
export function removeDay(plan, id, today) {
  editCycle(plan, today, l => l.filter(x => x.id !== id));
  plan.week = plan.week.map(x => (x === id ? null : x));
  plan.days = plan.days.filter(d => d.id !== id);
}

const P = null;
/** Vorlagen geben nur Tage und Rhythmus vor. Die Übungen trägt man selbst ein. */
export const TEMPLATES = [
  { id: 'torso', name: 'Torso / Limbs', days: ['Torso', 'Limbs'], cycle: [0, 1, P] },
  { id: 'upper', name: 'Upper / Lower', days: ['Upper', 'Lower'], week: [0, 1, P, 0, 1, P, P] },
  { id: 'ppl', name: 'Push / Pull / Beine', days: ['Push', 'Pull', 'Beine'], cycle: [0, 1, 2, P] },
  { id: 'pplul', name: 'Push / Pull / Beine + Upper / Lower', days: ['Push', 'Pull', 'Beine', 'Upper', 'Lower'], week: [0, 1, 2, P, 3, 4, P] },
  { id: 'ganz', name: 'Ganzkörper', days: ['Ganzkörper A', 'Ganzkörper B'], week: [0, P, 1, P, 0, P, P] },
  { id: 'einzeln', name: 'Eine Muskelgruppe pro Tag', days: ['Brust', 'Rücken', 'Beine', 'Schultern', 'Arme'], week: [0, 1, 2, 3, 4, P, P] },
  { id: 'eigen', name: 'Eigener Plan', days: ['Tag 1'], cycle: [0, P] },
];
export function fromTemplate(t, today, id) {
  const ids = t.days.map((_, i) => `${id}-${i}`), pick = l => l.map(i => (i === P ? null : ids[i]));
  return {
    id, name: t.id === 'eigen' ? 'Mein Plan' : t.name, mode: t.cycle ? 'WECHSEL' : 'WOCHE', missed: 'WARTEN',
    days: t.days.map((name, i) => ({ id: ids[i], name, exercises: [] })),
    cycle: t.cycle ? pick(t.cycle) : [...ids, null], week: t.week ? pick(t.week) : Array.from({ length: 7 }, (_, i) => (i % 2 || i > 4 ? null : ids[(i / 2) % ids.length])),
    anchor: { date: today, index: 0 },
  };
}
/** Der Rhythmus in einem Satz. */
export const rhythmText = plan => (plan.mode === 'WOCHE'
  ? `${plan.week.filter(Boolean).length} feste Tage pro Woche`
  : plan.cycle.map(id => planDay(plan, id)?.name || 'Pause').join(', ') || 'Noch kein Rhythmus');
/** Kurz genug für eine Zelle im Wochenstreifen: „Oberk.“, „Ganz A“. */
export const short = name => (name.length <= 6 ? name : /\s\S$/.test(name) ? `${name.slice(0, 4).trim()} ${name.at(-1)}` : `${name.slice(0, 5).trim()}.`);
