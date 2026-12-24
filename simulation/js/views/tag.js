// Ein Tag im Kalender: Training, Krankheit, Supplements. Dazu das Blatt zum Eintragen von Kranktagen.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, inputs, openSheet, render, sheets, swapSheet } from '../router.js';
import { addDays, daysBetween, fmtDay, fmtLong, relDay } from '../dates.js';
import { doneSets, intakeStatus, isVisit, level, records, volume } from '../rules.js';
import { active, dueOn } from '../plans.js';
import { exercise } from '../catalog.js';
import { placeById } from '../places.js';
import { act, btn, check, esc, icon, n0, plural, row, toast } from '../ui.js';
import { plate } from '../plates.js';
import { setText } from '../figures.js';

export const LEVEL = { 1: 'leicht', 2: 'mittel', 3: 'schwer' };
const levels = new Map();
export function levelOf(w) { const k = w.id + ':' + doneSets(w); if (!levels.has(k)) levels.set(k, level(S, w)); return levels.get(k); }
export const workoutOn = d => S.workouts.filter(w => w.date === d);

Object.assign(actions, {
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
    const ws = workoutOn(d), sick = S.sick.find(p => d >= p.from && d <= p.to), x = d >= S.day ? dueOn(active(S), d, S.day) : null;
    const supps = d > S.day ? [] : S.supps.flatMap(s => s.times.map(t => ({ s, t, st: intakeStatus(S, s, d, t) }))).filter(y => y.st);
    let h = '';
    for (const w of ws) {
      const l = levelOf(w), rec = records({ workouts: S.workouts.filter(y => y.date <= d) }, w), at = placeById(S, w.place);
      h += `<div class="tagkopf">${plate(l)}<div><p class="ab">${esc(w.title)}</p><p class="m s">${{ 1: 'Leichtes', 2: 'Mittleres', 3: 'Schweres' }[l]} Training${at ? `, ${esc(at.name)}` : ''}${isVisit(w) ? '' : ', zählt nicht als Besuch'}</p></div></div>
<div class="drei"><p><b>${w.min}</b>Minuten</p><p><b>${doneSets(w)}</b>Sätze</p><p><b>${n0(volume(w))}</b>kg bewegt</p></div>
${rec.length ? `<p class="s akz" style="margin:0 0 10px">Rekord bei ${rec.map(r => esc(exercise(r.ex).nameDe)).join(', ')}</p>` : ''}${workoutList(w)}`;
    }
    if (sick) h += row('Krank', sick.from === sick.to ? esc(sick.note) || 'Ein Tag' : `${fmtDay(sick.from)} bis ${fmtDay(sick.to)}${sick.note ? ', ' + esc(sick.note) : ''}`, '', 'krankoeffnen', sick.id);
    if (!ws.length && !sick && d > S.day) h += `<p class="z">${x?.day ? esc(x.day.name) : 'Pause'}</p><p class="m" style="margin:2px 0 8px">${x?.day ? `${plural(x.day.exercises.length, 'Übung', 'Übungen')}, so steht es im Plan` : x ? 'So steht es im Plan' : 'Dafür steht nichts im Plan'}</p>${x?.day ? x.day.exercises.map(e => `<div class="uz"><p>${esc(exercise(e.ex).nameDe)}</p></div>`).join('') : ''}`;
    if (!ws.length && !sick && d <= S.day) h += `<p class="m" style="margin:6px 0 16px">${d === S.day ? 'Heute hast du noch nicht trainiert.' : 'Kein Training an diesem Tag.'}</p>${btn('Krank eintragen', 'kranktag', d, 'klein')}`;
    if (supps.length) h += `<div class="g"><h3 class="ab">Supplements</h3><div class="liste">${supps.map(y => `<div class="li"><span class="f"><span class="z" style="display:block">${esc(y.s.name)}</span><span class="m s" style="display:block">${esc(y.s.amount)} um ${y.t}${y.st === 'VERGESSEN' ? ', vergessen' : ''}</span></span>${check(y.st === 'GENOMMEN', `${y.s.name} genommen`, 'nehmen', { id: y.s.id, day: d, t: y.t })}</div>`).join('')}</div></div>`;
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
