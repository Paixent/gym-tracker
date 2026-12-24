// Übungen: Suche, Filter, Anleitung mit Bildern, in den Plan legen. Dieselbe Liste dient auch zum Auswählen.
import { S, ui } from '../store.js';
import { actions, changed, closeAll, closeSheet, inputs, openSheet, render, sheets, views } from '../router.js';
import { addExercise, EQUIPMENT, exercise, groupOf, GROUPS, muscleName, picture, search, subtitle, thumb } from '../catalog.js';
import { best, lastEntry, series } from '../rules.js';
import { active, planDay } from '../plans.js';
import { fmtDay } from '../dates.js';
import { act, back, btn, chips, esc, icon, iconBtn, morph, n1, plural, toast } from '../ui.js';
import { setTextLong } from '../figures.js';
import { chart } from '../chart.js';
import { addToRun } from './training.js';

const PAGE = 40;
const q = () => (ui.suche ||= { text: '', group: null, gear: null, shown: PAGE });
/** Wie oft jede Übung im Verlauf vorkommt, neu gezählt nur nach einem weiteren Training. */
let counted = null, countedFor = null;
function often() {
  const key = `${S.workouts.length}:${S.workouts.at(-1)?.id}`;
  if (countedFor !== key) { countedFor = key; counted = new Map(); for (const w of S.workouts) for (const e of w.entries) counted.set(e.ex, (counted.get(e.ex) || 0) + 1); }
  return id => counted.get(id) || 0;
}
const days = () => active(S)?.days || [];
const inPlan = id => days().some(d => d.exercises.some(x => x.ex === id));
const pic = ex => `<span class="ek">${thumb(ex) || `<span class="m">${icon('training', 40)}</span>`}</span>`;

function results(pick) {
  const f = q(), hits = search(f.text, f.group, f.gear, often());
  if (!hits.length) return `<div class="leerstelle"><p class="z" style="color:var(--text)">Nichts gefunden</p><p style="margin:4px 0 16px">Prüf die Schreibweise oder leg die Übung selbst an.</p>${btn('Eigene Übung anlegen', 'eigene', undefined, 'klein')}</div>`;
  return `<div class="ukopfzeile"><span class="m s">${plural(hits.length, 'Übung', 'Übungen')}</span><button ${act('geraete')} class="s">${f.gear ? EQUIPMENT[f.gear] : 'Alle Geräte'}${icon('down', 20)}</button></div>${hits.slice(0, f.shown).map(ex => `<div class="ex" data-key="${esc(ex.id)}"><button class="f" ${pick ? act('uebunggewaehlt', ex.id) : act('detail', ex.id)}>${pic(ex)}<span><span class="z" style="display:block">${esc(ex.nameDe)}</span><span class="m s" style="display:block">${subtitle(ex)}</span></span></button>${pick ? '' : inPlan(ex.id) ? `<button class="imp" ${act('inplan', ex.id)} aria-label="${esc(ex.nameDe)}: im Plan, ändern">${icon('check', 24)}Im Plan</button>` : iconBtn('plus', `${ex.nameDe} in den Plan`, 'inplan', ex.id, 'sq cut', 26)}</div>`).join('')}${hits.length > f.shown ? '<div data-mehr style="height:300px"></div>' : ''}`;
}
const field = () => `<div class="inp cut such"><span class="m">${icon('search', 24)}</span><input data-i="suche" value="${esc(q().text)}" placeholder="Name, Muskel oder Gerät" aria-label="Übung suchen" autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="search"><button class="ib" style="margin-right:-12px" ${act('sucheleeren')} aria-label="Suche leeren" ${q().text ? '' : 'hidden'}>${icon('x', 22)}</button></div><div style="margin-top:8px">${chips([[null, 'Alle'], ...Object.entries(GROUPS)], q().group, 'gruppe')}</div>`;
let seen;
function watch(el) { // lädt weitere Zeilen nach, bevor man unten ankommt
  seen?.disconnect();
  const end = el.querySelector('[data-mehr]');
  if (!end) return;
  seen = new IntersectionObserver(es => { if (es.some(e => e.isIntersecting)) { q().shown += PAGE; render(); } }, { root: end.closest('.scroll, .in'), rootMargin: '500px' });
  seen.observe(end);
}
views.uebungen = {
  html: () => `<div class="scroll">${back('Übungen')}${field()}<div id="treffer">${results()}</div></div>`,
  after: watch,
  hide: () => seen?.disconnect(),
};
sheets.uebungwahl = {
  title: mode => (mode === 'tausch' ? 'Übung tauschen' : 'Übung wählen'),
  html: () => field() + `<div id="treffer2">${results(true)}</div>`,
  after: watch,
  closed() { ui.suche = ui.sucheAlt; },
};
Object.assign(inputs, {
  suche(v, el) {
    q().text = v; q().shown = PAGE;
    const pick = !!el.closest('.sheet'), box = document.getElementById(pick ? 'treffer2' : 'treffer');
    morph(box, results(pick));
    el.parentElement.querySelector('button').hidden = !v;
    watch(el.closest('.scroll, .in'));
  },
  eigenename: v => { ui.eigene.name = v; },
});
Object.assign(actions, {
  sucheleeren() { q().text = ''; const i = [...document.querySelectorAll('[data-i=suche]')].at(-1); i.value = ''; render(); i.focus(); },
  gruppe(g) { q().group = g === 'null' ? null : g; q().shown = PAGE; render(); },
  geraete: () => openSheet('geraete'),
  geraet(g) { q().gear = g === 'alle' ? null : g; q().shown = PAGE; closeSheet(); render(); },
  detail: id => openSheet('detail', id),
  inplan: id => openSheet('inplan', id),
  planlegen({ ex, day }) {
    const d = planDay(active(S), day), i = d.exercises.findIndex(x => x.ex === ex);
    if (i >= 0) d.exercises.splice(i, 1); else d.exercises.push({ ex, sets: 3, repsMin: 8, repsMax: 12, rest: 90, note: '' });
    changed();
  },
  jetztmachen(ex) { closeAll(); addToRun(ex); changed(); toast('Zum Training hinzugefügt'); },
  uebungwahl(mode) { // eigener Filter, die Suche im Bereich Übungen bleibt, wie sie war
    ui.wahl = mode; ui.sucheAlt = ui.suche; ui.suche = null;
    if (mode === 'tausch') { const g = exercise(S.run.entries[S.run.i].ex).primary[0]; q().group = groupOf(g) || null; }
    openSheet('uebungwahl', mode);
  },
  uebunggewaehlt(id) {
    const m = ui.wahl; closeAll();
    if (m === 'neu') addToRun(id);
    else if (m === 'tausch') { const at = S.run.i, old = S.run.entries[at]; addToRun(id); const n = S.run.entries.pop(); S.run.i = at; if (old.sets.some(s => s.done)) { old.sets = old.sets.filter(s => s.done); S.run.entries.splice(at + 1, 0, n); S.run.i = at + 1; } else S.run.entries[at] = n; } else if (m?.day) planDay(active(S), m.day).exercises.push({ ex: id, sets: 3, repsMin: 8, repsMax: 12, rest: 90, note: '' });
    else if (m === 'statistik') { ui.stat.ex = id; }
    changed();
  },
  eigene() { ui.eigene = { name: q().text, group: q().group || 'BRUST', gear: 'SONSTIGES' }; openSheet('eigene'); },
  eigenegruppe(g) { ui.eigene.group = g; render(); },
  eigenegeraet(g) { ui.eigene.gear = g; render(); },
  eigenesichern() {
    const o = ui.eigene, name = o.name.trim();
    if (!name) { toast('Gib der Übung einen Namen'); return; }
    const first = { BRUST: 'BRUST', RUECKEN: 'RUECKEN_LAT', BEINE: 'BEINE_VORNE', SCHULTERN: 'SCHULTER_SEITE', ARME: 'BIZEPS', RUMPF: 'BAUCH' }[o.group];
    const ex = { id: 'eigen-' + Date.now(), nameDe: name, nameEn: '', aliases: [], equipment: o.gear, tracking: o.gear === 'KOERPERGEWICHT' ? 'KOERPERGEWICHT_WDH' : o.gear === 'CARDIO' ? 'STRECKE' : 'GEWICHT_WDH', primary: [first], secondary: [], unilateral: false, stepsDe: [], popularity: 0 };
    S.custom.push(ex); addExercise(ex); Object.assign(q(), { text: name, group: null, gear: null }); closeSheet(); changed(); toast('Übung angelegt');
  },
});
sheets.geraete = { title: () => 'Gerät', html: () => `<div class="liste">${[['alle', 'Alle Geräte'], ...Object.entries(EQUIPMENT)].map(([k, l]) => `<button class="li" style="min-height:56px" ${act('geraet', k)}><span class="f z">${l}</span>${(q().gear || 'alle') === k ? `<span class="akz">${icon('check', 26)}</span>` : ''}</button>`).join('')}</div>` };
sheets.eigene = {
  title: () => 'Eigene Übung',
  html() { const o = ui.eigene; return `<label class="feld" style="margin-top:0"><span class="s">Name</span><span class="inp cut"><input data-i="eigenename" value="${esc(o.name)}" maxlength="60"></span></label><p class="m s" style="margin:16px 0 6px">Muskelgruppe</p>${chips(Object.entries(GROUPS), o.group, 'eigenegruppe')}<p class="m s" style="margin:12px 0 6px">Gerät</p>${chips(Object.entries(EQUIPMENT), o.gear, 'eigenegeraet')}`; },
  foot: () => btn('Anlegen', 'eigenesichern', undefined, 'klein acc'),
};
sheets.inplan = {
  title: () => 'In den Plan', sub: id => esc(exercise(id).nameDe),
  html: id => `<div class="liste">${S.run ? `<button class="li" ${act('jetztmachen', id)}><span class="f"><span class="z" style="display:block">Jetzt gleich</span><span class="m s" style="display:block">Zum laufenden Training</span></span><span class="pf">${icon('plus', 24)}</span></button>` : ''}${!days().length ? '<p class="m" style="padding:8px 0 16px">Leg erst einen Plan an, dann kannst du Übungen hineinlegen.</p>' : ''}${days().map(d => { const on = d.exercises.some(x => x.ex === id); return `<button class="li" role="checkbox" aria-checked="${on}" ${act('planlegen', { ex: id, day: d.id })}><span class="f"><span class="z" style="display:block">${esc(d.name)}</span><span class="m s" style="display:block">${plural(d.exercises.length, 'Übung', 'Übungen')}</span></span><span class="chk cut ${on ? 'acc' : 'leer'}">${icon('check', 28)}</span></button>`; }).join('')}</div>`,
  foot: () => btn('Fertig', 'schliessen', undefined, 'klein acc'),
};
sheets.detail = {
  title: id => esc(exercise(id).nameDe),
  sub: id => { const e = exercise(id); return esc([e.nameEn, EQUIPMENT[e.equipment]].filter(Boolean).join(', ')); },
  html(id) {
    const ex = exercise(id), a = picture(ex, 0), b = picture(ex, 1), last = lastEntry(S, id), top = best(S, id);
    const metric = ex.tracking === 'GEWICHT_WDH' ? 'max' : ex.tracking === 'ZEIT' ? 'zeit' : 'wdh', pts = series(S, id, metric);
    return `${a ? `<div class="bild ${b ? 'zwei' : ''}" role="img" aria-label="Zeichnung der Übung, Anfang und Ende">${a}${b}</div>` : ''}
<div class="zw" style="padding:4px 0"><span class="m">Trainiert</span><span class="z" style="text-align:right">${ex.primary.map(muscleName).join(', ')}</span></div>${ex.secondary.length ? `<div class="zw" style="padding:4px 0"><span class="m">Hilft mit</span><span style="text-align:right">${ex.secondary.map(muscleName).join(', ')}</span></div>` : ''}
${last ? `<div class="g"><h3 class="ab">Dein Verlauf</h3><div class="zw"><span class="m">Letztes Mal, ${fmtDay(last.date)}</span><span class="n">${setTextLong(last.sets.reduce((x, s) => ((s.w || 0) > (x.w || 0) ? s : x)), ex)}</span></div>${top.max ? `<div class="zw"><span class="m">Geschätztes Maximum</span><span class="n">${n1(top.max)} kg</span></div>` : ''}${pts.length > 2 ? chart({ pts, sick: S.sick, from: pts[0].date, to: S.day, unit: metric === 'max' ? 'kg' : metric === 'zeit' ? 's' : 'Wdh', h: 170, id: 'mini' }) : ''}</div>` : ''}
${ex.stepsDe?.length ? `<div class="g"><h3 class="ab">So geht es</h3><ol class="schritte">${ex.stepsDe.map(s => `<li><span>${esc(s)}</span></li>`).join('')}</ol></div>` : ''}${ex.source === 'EVERKINETIC' ? '<p class="m s" style="margin-top:14px">Zeichnung: Everkinetic, CC BY-SA</p>' : ''}`;
  },
  foot: id => btn(inPlan(id) ? 'Im Plan ändern' : 'In den Plan', 'inplan', id, 'klein acc'),
};
