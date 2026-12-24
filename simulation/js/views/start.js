// Startseite: Kalender aus Hantelscheiben, Wochenziel, „Ich bin im Gym“, offene Supplements, letztes Training.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, go, inputs, openSheet, push, render, sheets, swapSheet, views } from '../router.js';
import { addDays, addMonths, dayNo, daysBetween, fmtDay, fmtLong, fmtMonth, fmtShort, monthStart, relDay, timeNow, weekday, weekStart, WEEKDAYS } from '../dates.js';
import { doneSets, intakeKey, intakeStatus, isSick, isVisit, level, records, sickDaysBetween, streak, visitsBetween, volume, weekVisits } from '../rules.js';
import { exercise } from '../catalog.js';
import { act, btn, check, esc, icon, iconBtn, move, n0, plural, row, slam, toast } from '../ui.js';
import { plate, plateSmall } from '../plates.js';
import { setText } from '../figures.js';
import { startRun } from './training.js';

const LEVEL = { 1: 'leicht', 2: 'mittel', 3: 'schwer' };
const levels = new Map();
export function levelOf(w) { const k = w.id + ':' + doneSets(w); if (!levels.has(k)) levels.set(k, level(S, w)); return levels.get(k); }
const workoutOn = d => S.workouts.filter(w => w.date === d);

function dayCell(d, month) {
  if (d.slice(0, 7) !== month.slice(0, 7)) return '<i></i>';
  const ws = workoutOn(d), sick = isSick(S, d), n = dayNo(d), today = d === S.day;
  let pic = '', what = 'Ruhetag';
  if (ws.length) { const l = Math.max(...ws.map(levelOf)); pic = plate(l); what = `Training, ${LEVEL[l]}`; } else if (sick) { pic = plate('k'); what = 'krank'; } else if (d < S.day) pic = plate('r');
  if (today && !ws.length) { pic = sick ? pic : `<span class="heute cut sel">${n}</span>`; what = 'heute' + (sick ? ', krank' : ''); }
  if (d > S.day) return `<i class="zukunft">${n}</i>`;
  return `<button ${act('tag', d)} aria-label="${fmtDay(d)}, ${what}" class="${today ? 'jetzt' : ''}">${pic}</button>`;
}
function calendar(month) {
  const next = addMonths(month, 1), wd = weekday(S.day), thisMonth = S.day.slice(0, 7) === month.slice(0, 7);
  let h = `<div class="cal"><em></em>${WEEKDAYS.map((d, i) => `<b class="${thisMonth && i === wd ? 'now' : ''}">${d}</b>`).join('')}`;
  for (let w = weekStart(month); w < next; w = addDays(w, 7)) h += `<em>${fmtShort(w)}</em><section>${Array.from({ length: 7 }, (_, c) => dayCell(addDays(w, c), month)).join('')}</section>`;
  return h + '</div>';
}
export const goalBar = n => `<div class="seg" style="grid-template-columns:repeat(${Math.max(S.goal, 1)},1fr)" aria-hidden="true">${Array.from({ length: S.goal }, (_, i) => `<i class="${i < n ? 'f' : ''}"></i>`).join('')}</div>`;

views.start = {
  html() {
    const m = ui.month || (ui.month = monthStart(S.day)), end = addDays(addMonths(m, 1), -1);
    const visits = visitsBetween(S, m, end), sick = sickDaysBetween(S, m, end), week = weekVisits(S, S.day), row7 = streak(S);
    const taken = ui.taken || (ui.taken = {});
    const due = S.supps.flatMap(s => s.times.map(t => ({ s, t, st: intakeStatus(S, s, S.day, t), k: intakeKey(s, S.day, t) }))).filter(x => x.st === 'OFFEN' || (x.st === 'GENOMMEN' && taken[x.k]));
    const last = S.workouts.at(-1), first = S.workouts[0] ? monthStart(S.workouts[0].date) : m;
    const sameYear = m.slice(0, 4) === S.day.slice(0, 4);
    return `<div class="scroll">
<div class="kopf"><h1 class="t">${fmtMonth(m)}${sameYear ? '' : ' ' + m.slice(2, 4)}</h1><button class="ib" ${act('monat', -1)} aria-label="Voriger Monat" ${m <= first ? 'disabled' : ''}>${icon('left')}</button><button class="ib" style="margin-left:-6px" ${act('monat', 1)} aria-label="Nächster Monat" ${m >= monthStart(S.day) ? 'disabled' : ''}>${icon('right')}</button>${iconBtn('gear', 'Einstellungen', 'einstellungen', undefined, 'ib rechts', 26)}</div>
<p class="m s">${plural(visits, 'Besuch', 'Besuche')}${sick ? `, ${plural(sick, 'Tag', 'Tage')} krank` : ''}</p>
${calendar(m)}
<div class="leg"><span>${plateSmall(1, 0.7)}Leicht</span><span>${plateSmall(2, 0.7)}Mittel</span><span>${plateSmall(3, 0.6)}Schwer</span><span>${plateSmall('r')}Ruhetag</span><span>${plateSmall('k', 0.8)}Krank</span></div>
<div class="ziel"><div class="zw"><span class="m">Ziel diese Woche</span><span class="n">${week} von ${S.goal} ${S.goal === 1 ? 'Besuch' : 'Besuchen'}</span></div>${goalBar(week)}</div>
<button class="btn pri cut acc" ${act('ichbinimgym')} style="margin-top:18px"><span>${S.run ? 'Zum Training' : 'Ich bin im Gym'}</span></button>
<p class="m s mitte">${row7 > 0 ? `${plural(row7, 'Woche', 'Wochen')} in Folge dein Ziel geschafft` : 'Schaff dein Wochenziel und starte eine Serie'}</p>
<div class="liste" style="margin-top:14px">
${due.map(x => `<div class="li" data-key="i${x.k}"><button class="f" ${act('supplements')}><span class="z" style="display:block">${esc(x.s.name)}</span><span class="m s" style="display:block">${x.st === 'OFFEN' ? `Heute noch offen, ${esc(x.s.amount)} um ${x.t}` : `${esc(x.s.amount)}, genommen um ${S.intake[x.k]}`}</span></button>${check(x.st === 'GENOMMEN', `${x.s.name} genommen`, 'nehmen', { id: x.s.id, day: S.day, t: x.t })}</div>`).join('')}
${due.length ? '' : row('Supplements', S.supps.length ? 'Für heute alles genommen' : 'Noch keine eingetragen', '', 'supplements')}
${last ? row(esc(last.title), `${relDay(last.date, S.day)}, ${plural(last.min, 'Minute', 'Minuten')}, ${n0(volume(last))} kg bewegt`, '', 'tag', last.date) : ''}
</div></div>`;
  },
  mount(el) { // Scheiben bauen sich beim ersten Öffnen einmal auf
    el.querySelectorAll('.cal button svg').forEach((s, i) => move(s, [{ transform: 'scale(.3)', opacity: 0 }, { transform: 'none', opacity: 1 }], 220, { delay: i * 9 }));
  },
};

export function toggleIntake({ id, day, t }) {
  const s = S.supps.find(x => x.id === id), k = intakeKey(s, day, t);
  if (S.intake[k]) delete S.intake[k]; else { S.intake[k] = day === S.day ? timeNow() : t; (ui.taken ||= {})[k] = 1; }
  return !!S.intake[k];
}
Object.assign(actions, {
  monat(d) { ui.month = addMonths(ui.month, d); render(); const c = document.querySelector('.v-start .cal'); move(c, [{ transform: `translateX(${d * 24}px)`, opacity: 0.2 }, { transform: 'none', opacity: 1 }], 180); },
  einstellungen: () => push('einstellungen'),
  supplements: () => push('supplements'),
  ichbinimgym() { if (!S.run) startRun(); go('training'); },
  nehmen(v, el) { const on = toggleIntake(v); changed(); if (on) slam(el); },
  tag: d => openSheet('tag', d),
  kranktag: d => swapSheet('krank', { from: d, to: d, note: '', id: null }),
  krankoeffnen: id => swapSheet('krank', { ...S.sick.find(p => p.id === id) }),
  krankdatum(v, el) { const o = ui.krank, f = el.dataset.f; const n = addDays(o[f], v); if (n > S.day && f === 'from') return; o[f] = n; if (o.to < o.from) o[f === 'from' ? 'to' : 'from'] = n; render(); },
  kranksichern() {
    const o = ui.krank, id = o.id || Math.max(0, ...S.sick.map(p => p.id)) + 1;
    S.sick = [...S.sick.filter(p => p.id !== id && (p.to < o.from || p.from > o.to)), { ...o, id }].sort((a, b) => (a.from < b.from ? -1 : 1));
    closeSheet(); changed(); toast('Eingetragen. Deine Serie pausiert.');
  },
  krankloeschen(id) { S.sick = S.sick.filter(p => p.id !== id); closeSheet(); changed(); toast('Kranktage gelöscht'); },
});
inputs.kranknotiz = v => { ui.krank.note = v; };

/** Ein Training als Liste, auch für die Zusammenfassung. */
export const workoutList = w => w.entries.filter(e => e.sets.some(s => s.done !== false)).map(e => { const ex = exercise(e.ex); return `<div class="uz"><p class="z">${esc(ex.nameDe)}</p><p class="m s">${e.sets.filter(s => s.done !== false).map(s => setText(s, ex)).join(', ')}</p>${e.note ? `<p class="s">${esc(e.note)}</p>` : ''}</div>`; }).join('');
sheets.tag = {
  title: d => fmtDay(d),
  sub: d => { const ws = workoutOn(d); return d === S.day ? 'Heute' : ws.length ? relDay(d, S.day) === fmtDay(d) ? fmtLong(d).split(',')[0] : relDay(d, S.day) : fmtLong(d).split(',')[0]; },
  html(d) {
    const ws = workoutOn(d), sick = S.sick.find(p => d >= p.from && d <= p.to);
    const supps = S.supps.flatMap(s => s.times.map(t => ({ s, t, st: intakeStatus(S, s, d, t) }))).filter(x => x.st);
    let h = '';
    for (const w of ws) {
      const l = levelOf(w), rec = records({ workouts: S.workouts.filter(x => x.date <= d) }, w);
      h += `<div class="tagkopf">${plate(l)}<div><p class="ab">${esc(w.title)}</p><p class="m s">${{ 1: 'Leichtes', 2: 'Mittleres', 3: 'Schweres' }[l]} Training${isVisit(w) ? '' : ', zählt nicht als Besuch'}</p></div></div>
<div class="drei"><p><b>${w.min}</b>Minuten</p><p><b>${doneSets(w)}</b>Sätze</p><p><b>${n0(volume(w))}</b>kg bewegt</p></div>
${rec.length ? `<p class="s akz" style="margin:0 0 10px">Rekord bei ${rec.map(r => esc(exercise(r.ex).nameDe)).join(', ')}</p>` : ''}${workoutList(w)}`;
    }
    if (sick) h += row('Krank', sick.from === sick.to ? esc(sick.note) || 'Ein Tag' : `${fmtDay(sick.from)} bis ${fmtDay(sick.to)}${sick.note ? ', ' + esc(sick.note) : ''}`, '', 'krankoeffnen', sick.id);
    if (!ws.length && !sick) h += `<p class="m" style="margin:6px 0 16px">${d === S.day ? 'Heute hast du noch nicht trainiert.' : 'Ruhetag, kein Training.'}</p>${btn('Krank eintragen', 'kranktag', d, 'klein')}`;
    if (supps.length) h += `<div class="g"><h3 class="ab">Supplements</h3><div class="liste">${supps.map(x => `<div class="li"><span class="f"><span class="z" style="display:block">${esc(x.s.name)}</span><span class="m s" style="display:block">${esc(x.s.amount)} um ${x.t}${x.st === 'VERGESSEN' ? ', vergessen' : ''}</span></span>${check(x.st === 'GENOMMEN', `${x.s.name} genommen`, 'nehmen', { id: x.s.id, day: d, t: x.t })}</div>`).join('')}</div></div>`;
    return h;
  },
};
const dateRow = (label, f, d) => `<div class="li"><span class="f"><span class="z" style="display:block">${label}</span><span class="m s" style="display:block">${fmtLong(d)}</span></span><button class="sq cut" ${act('krankdatum', -1)} data-f="${f}" data-hold="1" aria-label="${label} einen Tag früher">${icon('minus', 26)}</button><button class="sq cut" ${act('krankdatum', 1)} data-f="${f}" data-hold="1" aria-label="${label} einen Tag später">${icon('plus', 26)}</button></div>`;
sheets.krank = {
  title: () => 'Krank',
  sub: () => 'Deine Serie pausiert, du verlierst nichts.',
  html(arg) { ui.krank ||= { ...arg }; const o = ui.krank; return `<div class="liste">${dateRow('Von', 'from', o.from)}${dateRow('Bis', 'to', o.to)}</div><p class="m s" style="margin-top:10px">${plural(daysBetween(o.from, o.to) + 1, 'Tag', 'Tage')}</p><label class="feld"><span class="s">Notiz, freiwillig</span><span class="inp cut"><input data-i="kranknotiz" value="${esc(o.note)}" placeholder="zum Beispiel Erkältung" maxlength="80"></span></label>`; },
  foot(arg) { return `<div class="btns">${arg.id ? btn('Löschen', 'krankloeschen', arg.id, 'klein') : ''}${btn('Speichern', 'kranksichern', undefined, 'klein acc')}</div>`; },
  closed() { ui.krank = null; },
};
