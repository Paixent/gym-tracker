// Heute: Woche auf einen Blick, das heutige Training, Supplements und Wochenziel.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, openSheet, push, sheets, views } from '../router.js';
import { addDays, daysBetween, fmtDay, fmtWeekday, timeNow, weekStart, WEEKDAYS } from '../dates.js';
import { doneSets, intakeKey, intakeStatus, isSick, streak, volume, weekVisits } from '../rules.js';
import { active, dueOn, nextTraining, planDay, shiftTo, short } from '../plans.js';
import { exercise, thumb } from '../catalog.js';
import { act, btn, check, esc, icon, iconBtn, n0, plural, slam } from '../ui.js';
import { plate, plateSmall } from '../plates.js';
import { levelOf, workoutOn } from './tag.js';
import { startRun } from './training.js';
import { celebrate } from './erfolge.js';

const reps = x => (x.repsMin === x.repsMax ? x.repsMin : `${x.repsMin} bis ${x.repsMax}`);
export const setCount = d => d.exercises.reduce((n, x) => n + x.sets, 0);
/** Geschätzte Dauer: Sätze zu je 40 Sekunden plus die Pausen, auf 5 Minuten gerundet. */
const minutes = d => Math.max(5, Math.round(d.exercises.reduce((n, x) => n + x.sets * (40 + x.rest), 0) / 300) * 5);
export const exLine = x => `<div class="ue"><span class="ek klein">${thumb(exercise(x.ex)) || icon('training', 24)}</span><span class="f">${esc(exercise(x.ex).nameDe)}</span><span class="m s">${x.sets} × ${reps(x)}</span></div>`;
export const goalBar = n => `<div class="seg" style="grid-template-columns:repeat(${Math.max(S.goal, 1)},1fr)" aria-hidden="true">${Array.from({ length: S.goal }, (_, i) => `<i class="${i < n ? 'f' : ''}"></i>`).join('')}</div>`;

function weekStrip(plan) {
  const from = weekStart(S.day);
  return `<div class="woche">${WEEKDAYS.map((n, i) => {
    const d = addDays(from, i), ws = workoutOn(d), today = d === S.day, x = d >= S.day ? dueOn(plan, d, S.day) : null;
    let pic, what;
    if (ws.length) { const l = Math.max(...ws.map(levelOf)); pic = plate(l); what = 'Training'; } else if (isSick(S, d)) { pic = plate('k'); what = 'krank'; } else if (d < S.day || !x) { pic = plate('r'); what = 'kein Training'; } else { pic = x.day ? `<b>${esc(short(x.day.name))}</b>` : '<b class="p">Pause</b>'; what = x.day ? x.day.name : 'Pause'; }
    return `<button ${act('tag', d)} class="${today ? 'jetzt' : ''}" aria-label="${fmtDay(d)}, ${esc(what)}"><small>${n}</small><span>${pic}</span></button>`;
  }).join('')}</div>`;
}
export const when = d => (daysBetween(S.day, d) === 1 ? 'Morgen' : fmtWeekday(d));
function card(plan) {
  const done = workoutOn(S.day).at(-1), next = nextTraining(plan, S.day, S.day), after = next ? `${when(next.date)}: ${esc(next.day.name)}` : '';
  if (S.run) {
    const e = S.run.entries, d = doneSets(S.run), all = e.reduce((n, x) => n + x.sets.length, 0);
    return `<section class="karte"><p class="m s">Läuft gerade</p><h2 class="gross">${esc(S.run.title)}</h2><p class="m">${d} von ${plural(all, 'Satz', 'Sätzen')} geschafft</p>${btn('Zum Training', 'ichbinimgym', undefined, 'pri acc')}</section>`;
  }
  if (done) return `<section class="karte"><div class="kz"><div class="f"><p class="m s">Heute geschafft</p><h2 class="gross">${esc(done.title)}</h2><p class="m">${done.min} Minuten, ${plural(doneSets(done), 'Satz', 'Sätze')}, ${n0(volume(done))} kg</p></div>${plateSmall(levelOf(done), 1.5)}</div>${after ? `<p class="dann">${after}</p>` : ''}${btn('Ansehen', 'tag', S.day)}</section>`;
  if (!plan) return `<section class="karte"><h2 class="gross">Noch kein Plan</h2><p class="m">Such dir einen Split aus oder bau deinen eigenen. Dann steht hier jeden Tag, was dran ist.</p>${btn('Plan anlegen', 'planneuanlegen', undefined, 'pri acc')}${btn('Ohne Plan trainieren', 'frei')}</section>`;
  if (isSick(S, S.day)) return `<section class="karte"><h2 class="gross">Gute Besserung</h2><p class="m">Du bist krank eingetragen. Deine Serie pausiert, der Plan wartet auf dich.</p>${btn('Ich bin wieder fit', 'fit')}</section>`;
  const x = dueOn(plan, S.day, S.day);
  if (!x?.day) return `<section class="karte"><p class="m s">${esc(plan.name)}</p><h2 class="gross">Heute ist Pause</h2>${after ? `<p class="m">${after}</p>` : ''}${btn('Trotzdem trainieren', 'anderes')}</section>`;
  const d = x.day;
  return `<section class="karte"><div class="kz"><div class="f"><p class="m s">${esc(plan.name)}</p><h2 class="gross">${esc(d.name)}</h2><p class="m">${d.exercises.length ? `${plural(d.exercises.length, 'Übung', 'Übungen')}, ${plural(setCount(d), 'Satz', 'Sätze')}, etwa ${minutes(d)} Minuten` : 'Noch keine Übungen eingetragen'}</p></div>${iconBtn('pen', `${d.name} bearbeiten`, 'plantag', d.id, 'ib m', 22)}</div>
${d.exercises.length ? `<div class="ul">${d.exercises.map(exLine).join('')}</div>` : ''}
${d.exercises.length ? btn('Ich bin im Gym', 'ichbinimgym', undefined, 'pri acc') : btn('Übungen eintragen', 'plantag', d.id, 'pri acc') + btn('Ich bin im Gym', 'ichbinimgym')}
<div class="zwei"><button ${act('anderes')}>${icon('swap', 20)}Anderer Tag</button><button ${act('krankheute')}>${icon('plus', 20)}Krank</button></div></section>`;
}
views.heute = {
  html() {
    const plan = active(S), week = weekVisits(S, S.day), row = streak(S), taken = ui.taken || (ui.taken = {});
    const due = S.supps.flatMap(s => s.times.map(t => ({ s, t, st: intakeStatus(S, s, S.day, t), k: intakeKey(s, S.day, t) }))).filter(x => x.st);
    const open = due.filter(x => x.st === 'OFFEN' || taken[x.k]);
    return `<div class="scroll"><div class="kopf"><div class="f"><h1 class="t">${fmtWeekday(S.day)}</h1></div>${iconBtn('gear', 'Einstellungen', 'einstellungen', undefined, 'ib rechts', 26)}</div>
${weekStrip(plan)}
${card(plan)}
<section class="g"><button class="kopfzeile" ${act('supplements')}><h2 class="ab">Supplements</h2><span class="m s">${due.length ? (open.some(x => x.st === 'OFFEN') ? `${due.filter(x => x.st === 'GENOMMEN').length} von ${due.length} genommen` : 'Alles genommen') : S.supps.length ? 'Heute nichts' : 'Eintragen'}${icon('right', 20)}</span></button>
${open.length ? `<div class="liste">${open.map(x => `<div class="li" data-key="i${x.k}"><button class="f" ${act('supplements')}><span class="z" style="display:block">${esc(x.s.name)}</span><span class="m s" style="display:block">${x.st === 'OFFEN' ? `${esc(x.s.amount)} um ${x.t}` : `${esc(x.s.amount)}, genommen um ${S.intake[x.k]}`}</span></button>${check(x.st === 'GENOMMEN', `${x.s.name} genommen`, 'nehmen', { id: x.s.id, day: S.day, t: x.t })}</div>`).join('')}</div>` : ''}</section>
<section class="g"><div class="zw"><h2 class="ab">Diese Woche</h2><span class="m s">${week} von ${plural(S.goal, 'Besuch', 'Besuchen')}</span></div>${goalBar(week)}${row ? `<p class="m s" style="margin-top:8px">${plural(row, 'Woche', 'Wochen')} in Folge geschafft</p>` : ''}</section></div>`;
  },
};
export function toggleIntake({ id, day, t }) {
  const s = S.supps.find(x => x.id === id), k = intakeKey(s, day, t);
  if (S.intake[k]) delete S.intake[k]; else { S.intake[k] = day === S.day ? timeNow() : t; (ui.taken ||= {})[k] = 1; }
  return !!S.intake[k];
}
/** Der Tag, der beim Start dran ist: heutiger Plantag, an Pausentagen keiner. */
const todayDay = () => dueOn(active(S), S.day, S.day)?.day || null;
const begin = day => { startRun(day); push('training', undefined, 'hoch'); };
Object.assign(actions, {
  einstellungen: () => push('einstellungen'),
  supplements: () => push('supplements'),
  ichbinimgym() { if (S.run) push('training', undefined, 'hoch'); else begin(todayDay()); },
  frei: () => begin(null),
  nehmen(v, el) { const on = toggleIntake(v); changed(); if (on) { slam(el); celebrate(); } },
  anderes: () => openSheet('anderes'),
  mitdiesem(id) { closeSheet(true); begin(planDay(active(S), id)); },
  heutepause() { const p = active(S), i = p.cycle.indexOf(null); if (i >= 0) shiftTo(p, i, S.day); closeSheet(); changed(); },
  krankheute: () => openSheet('krank', { from: S.day, to: S.day, note: '', id: null }),
  fit() { // Krankheit endet gestern, oder sie verschwindet, wenn sie erst heute anfing
    const y = addDays(S.day, -1);
    S.sick = S.sick.flatMap(p => (S.day < p.from || S.day > p.to ? [p] : p.from > y ? [] : [{ ...p, to: y }]));
    changed();
  },
});
sheets.anderes = {
  title: () => 'Was trainierst du?', sub: () => (active(S)?.mode === 'WECHSEL' ? 'Der Plan macht danach mit dem nächsten Tag weiter.' : 'Die festen Tage bleiben, wie sie sind.'),
  html() {
    const p = active(S), now = todayDay()?.id;
    return `<div class="liste">${p.days.map(d => `<button class="li" ${act('mitdiesem', d.id)}><span class="f"><span class="z" style="display:block">${esc(d.name)}</span><span class="m s" style="display:block">${d.id === now ? 'Heute dran, ' : ''}${plural(d.exercises.length, 'Übung', 'Übungen')}</span></span><span class="pf">${icon('right', 24)}</span></button>`).join('')}<button class="li" ${act('frei')}><span class="f"><span class="z" style="display:block">Freies Training</span><span class="m s" style="display:block">Ohne Plan, Übungen unterwegs wählen</span></span><span class="pf">${icon('right', 24)}</span></button>${now && p.mode === 'WECHSEL' && p.cycle.includes(null) ? `<button class="li" ${act('heutepause')}><span class="f"><span class="z" style="display:block">Heute lieber Pause</span><span class="m s" style="display:block">Der Plan rückt um einen Tag weiter</span></span><span class="pf">${icon('right', 24)}</span></button>` : ''}</div>`;
  },
};
