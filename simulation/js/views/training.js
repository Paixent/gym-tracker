// Training im Vollbild: Übungsleiste, Satztabelle, unten Gewicht, Wiederholungen und ein großer Knopf.
import { S, save, ui } from '../store.js';
import { actions, changed, closeAll, closeSheet, go, inputs, here, openSheet, pop, push, render, replace, sheets, views } from '../router.js';
import { timeNow } from '../dates.js';
import { balance, best, doneSets, e1rm, isVisit, lastEntry, records, reward, RULES, SET_KINDS, SET_MARK, streak, volume, weekVisits } from '../rules.js';
import { active, advance, nextTraining } from '../plans.js';
import { collect, LIST } from '../achievements.js';
import { exercise, thumb } from '../catalog.js';
import { act, btn, clock, esc, icon, iconBtn, kg, move, n0, plural, row, slam, stepper, toast } from '../ui.js';
import { colsOf, EMPTY, setText } from '../figures.js';
import { goalBar, when } from './heute.js';
import { levelOf } from './tag.js';
import { recognise, placeLabel } from './orte.js';
import { plateSmall } from '../plates.js';

const DEFAULT = { sets: 3, repsMin: 8, repsMax: 12, rest: 90 };
function newEntry(p) {
  const ex = exercise(p.ex), last = lastEntry(S, p.ex), base = EMPTY[ex.tracking] || EMPTY.GEWICHT_WDH;
  const lastSets = (last?.sets || []).filter(s => s.k !== 'AUFWAERMEN');
  return { ex: p.ex, note: p.note || '', rest: p.rest, goal: p.repsMin ? [p.repsMin, p.repsMax] : null, last: lastSets, sets: Array.from({ length: p.sets }, (_, i) => ({ k: 'NORMAL', ...base, ...(ex.tracking.endsWith('WDH') ? { r: p.repsMax } : {}), ...(lastSets[i] || lastSets.at(-1) || {}), done: false })) };
}
/** Startet ein Training. day = Tag aus dem Plan oder null für ein freies Training. */
export function startRun(day) {
  S.run = { id: 'w' + Date.now(), date: S.day, start: timeNow(), at: Date.now(), title: day?.name || 'Freies Training', dayId: day?.id || null, place: null, i: 0, sel: null, entries: (day?.exercises || []).map(newEntry), rest: null };
  changed();
  recognise();
}
const entry = () => S.run.entries[S.run.i];
/** Der Satz, der unten eingestellt wird: angetippt oder der erste offene. */
const current = e => (S.run.sel !== null && e.sets[S.run.sel] ? S.run.sel : e.sets.findIndex(s => !s.done));
export const addToRun = ex => { S.run.entries.push(newEntry({ ex, ...DEFAULT, repsMin: 0 })); S.run.i = S.run.entries.length - 1; S.run.sel = null; };

// ---------------------------------------------------------------- Anzeige
const em = t => [...t].reduce((n, c) => n + (c === ',' ? 0.23 : c === '-' ? 0.36 : c === '+' ? 0.5 : 0.545), 0).toFixed(2);
const show = (s, c) => kg(s[c.f] || 0);
const minutesText = () => `${Math.max(0, Math.floor((Date.now() - +S.run.id.slice(1)) / 60000))} Min`;
const allSets = run => run.entries.reduce((n, e) => n + e.sets.length, 0);
function setRow(e, ex, i, cols, now) {
  const s = e.sets[i], last = e.last[i], mark = SET_MARK[s.k];
  return `<div class="tb ${s.done ? 'fertig' : 'offen'} ${i === now ? 'jetzt' : ''} ${cols.length === 1 ? 'eins' : ''}" data-key="s${i}"><button class="c ${mark ? 'akz' : ''}" ${act('satzart', i)} aria-label="Satz ${i + 1}, ${SET_KINDS[s.k]}, ändern">${mark || i + 1}</button>${s.rec ? '<span class="l akz">Rekord</span>' : `<span class="l">${last ? setText(last, ex) : '–'}</span>`}${cols.map(c => `<button class="n" ${act('waehlen', i)} aria-label="Satz ${i + 1}, ${c.name} ${show(s, c)}, ändern">${show(s, c)}</button>`).join('')}<button class="chk cut ${s.done ? 'acc' : 'leer'}" role="checkbox" aria-checked="${s.done}" aria-label="Satz ${i + 1} geschafft" ${act('abhaken', i)}>${icon('check', 28)}</button></div>`;
}
const setter = (s, i, cols) => `<div class="stell ${cols.length === 1 ? 'eins' : ''}">${cols.map((c, k) => `<div><span class="m s">${c.label}</span><div class="st"><button class="p cut" data-hold="1" ${act('wert', { k, d: -1 })} aria-label="${c.name} verringern">${icon('minus', 24)}</button><button class="w" ${act('tippen', { i, k })} aria-label="${c.name}: ${show(s, c)}, direkt eingeben" style="--em:${em(show(s, c))}">${show(s, c)}</button><button class="p cut" data-hold="1" ${act('wert', { k, d: 1 })} aria-label="${c.name} erhöhen">${icon('plus', 24)}</button></div></div>`).join('')}</div>`;
function restHtml() {
  const r = S.run.rest;
  if (!r || r.until <= Date.now()) return '';
  return `<div class="rest" data-key="pause"><div class="r"><span class="m s">Pause</span><b id="uhr">${clock((r.until - Date.now()) / 1000)}</b><button class="klar" ${act('pause', -15)} aria-label="15 Sekunden kürzer">−15</button><button class="klar" ${act('pause', 15)} aria-label="15 Sekunden länger">+15</button><button class="klar" ${act('pauseweg')}>Weiter</button></div><div class="bar"><i id="balken" data-keep="1"></i></div></div>`;
}
const strip = run => `<div class="leiste">${run.entries.map((e, i) => { const ex = exercise(e.ex), d = e.sets.filter(s => s.done).length, full = d === e.sets.length; return `<button data-key="l${i}${e.ex}" class="${i === run.i ? 'jetzt' : ''} ${full ? 'voll' : ''}" ${act('uebung', i)} aria-label="${esc(ex.nameDe)}, ${d} von ${e.sets.length} Sätzen" ${i === run.i ? 'aria-current="true"' : ''}><span class="ek">${thumb(ex) || icon('training', 26)}${full ? `<u>${icon('check', 14)}</u>` : ''}</span><i><s style="transform:scaleX(${d / e.sets.length})"></s></i></button>`; }).join('')}<button class="neu" ${act('uebungwahl', 'neu')} aria-label="Übung hinzufügen"><span class="ek">${icon('plus', 24)}</span></button></div>`;
views.training = {
  html() {
    const run = S.run;
    if (!run) return '<div class="scroll"></div>';
    const e = entry(), top = `<div class="tkopf">${iconBtn('down', 'Training kleiner machen', 'back', undefined, 'ib', 26)}<button class="f" ${act('ortwahl')}><span class="ab">${esc(run.title)}</span><span class="m s"><span id="dauer">${minutesText()}</span>${placeLabel() ? `, ${esc(placeLabel())}` : ''}</span></button><button class="klar ab" ${act('beenden')}>Beenden</button></div>`;
    if (!e) return `${top}<div class="scroll"><h1 class="t">Bereit</h1><p class="m" style="margin:6px 0 18px">Wähl deine erste Übung.</p>${btn(icon('plus', 24) + 'Übung hinzufügen', 'uebungwahl', 'neu', 'acc')}</div>`;
    const ex = exercise(e.ex), cols = colsOf(ex), now = current(e), s = e.sets[now], next = run.entries.findIndex((x, i) => i !== run.i && x.sets.some(y => !y.done));
    const main = s ? (s.done ? btn('Fertig geändert', 'waehlen', now, 'pri acc') : btn(`Satz ${now + 1} abhaken`, 'abhaken', now, 'pri acc')) : next >= 0 ? btn(`Weiter: ${esc(exercise(run.entries[next].ex).nameDe)}`, 'uebung', next, 'pri acc') : btn('Training beenden', 'beenden', undefined, 'pri acc');
    return `${top}${strip(run)}<div class="scroll"><div class="uname"><h1 class="t">${esc(ex.nameDe)}</h1>${iconBtn('more', 'Mehr zu dieser Übung', 'uebungmehr', undefined, 'ib', 24)}</div>
<p class="m s">${e.goal ? `Ziel ${e.goal[0] === e.goal[1] ? e.goal[0] : `${e.goal[0]} bis ${e.goal[1]}`} Wdh, ` : ''}Pause ${clock(e.rest)}</p>${e.note ? `<p class="s notiz">${esc(e.note)}</p>` : ''}
<div class="satz" data-key="u${run.i}:${e.ex}"><div class="tb hd ${cols.length === 1 ? 'eins' : ''}"><span>Satz</span><span>Zuletzt</span>${cols.map(c => `<span>${c.label}</span>`).join('')}<span></span></div>
${e.sets.map((_, i) => setRow(e, ex, i, cols, now)).join('')}</div>
<button class="satzneu" ${act('satzdazu')}>${icon('plus', 20)}Satz</button></div>
<div class="foot">${restHtml()}${s ? setter(s, now, cols) : ''}${main}</div>`;
  },
  after(el) {
    runBar(); tick();
    const on = el.querySelector('.leiste .jetzt'), box = on?.parentElement;
    if (box && box.dataset.i !== String(S.run.i)) { box.dataset.i = S.run.i; box.scrollLeft = on.offsetLeft - box.clientWidth / 2 + on.offsetWidth / 2; }
  },
};
/** Leiste über den Bereichen, solange das Training im Hintergrund läuft. */
export function miniBar() {
  const run = S.run;
  if (!run) return '';
  const e = entry(), rest = run.rest && run.rest.until > Date.now();
  return `<button class="lauf" data-key="lauf" ${act('ichbinimgym')}><span class="f"><b>${esc(run.title)}</b><span class="m s">${e ? esc(exercise(e.ex).nameDe) : 'Noch keine Übung'}</span></span><span class="uhr ${rest ? 'akz' : ''}" id="minizeit">${rest ? clock((run.rest.until - Date.now()) / 1000) : `${doneSets(run)} von ${allSets(run)}`}</span>${icon('up', 22)}</button>`;
}

// ---------------------------------------------------------------- Pausenuhr
let barAnim = null, barFor = null;
function runBar() {
  const el = document.getElementById('balken'), r = S.run?.rest;
  if (!el) { barFor = null; return; }
  const key = r ? `${r.until}:${r.total}` : 'aus';
  if (barFor === key && barAnim?.effect?.target === el) return;
  barAnim?.cancel(); barFor = key;
  const left = r ? Math.max(0, r.until - Date.now()) : 0;
  el.style.transform = 'scaleX(0)';
  if (left) barAnim = el.animate([{ transform: `scaleX(${Math.min(1, left / r.total)})` }, { transform: 'scaleX(0)' }], { duration: left, easing: 'linear' });
}
const put = (id, text) => { const el = document.getElementById(id); if (el && el.textContent !== text) el.textContent = text; };
function tick() {
  if (!S?.run) return;
  put('dauer', minutesText());
  const r = S.run.rest;
  if (!r) return;
  const left = (r.until - Date.now()) / 1000;
  if (left > 0) { put('uhr', clock(left)); put('minizeit', clock(left)); return; }
  S.run.rest = null; changed();
  if (left > -3) { try { navigator.vibrate?.([80, 60, 80]); } catch { /* egal */ } toast('Pause vorbei, nächster Satz'); }
}
setInterval(tick, 200);

// ---------------------------------------------------------------- Aktionen
const touch = () => { S.run.at = Date.now(); };
Object.assign(actions, {
  abhaken(i, el) {
    const e = entry(), s = e.sets[i], ex = exercise(e.ex);
    touch();
    s.done = !s.done; s.rec = false; S.run.sel = null;
    if (s.done) {
      s.at = Date.now();
      const old = best(S, e.ex), m = e1rm(s) || 0, before = Math.max(old.max, ...e.sets.filter(x => x !== s && x.done).map(x => e1rm(x) || 0));
      s.rec = old.count > 0 && s.k !== 'AUFWAERMEN' && (m > before + 0.01 || (!m && !old.weight && s.r > Math.max(old.reps, ...e.sets.filter(x => x !== s && x.done).map(x => x.r || 0))));
      const more = S.run.entries.some(x => x.sets.some(y => !y.done));
      S.run.rest = more ? { until: Date.now() + e.rest * 1000, total: e.rest * 1000 } : null;
    }
    changed();
    if (!s.done) return;
    const rowEl = document.querySelector(`.v-training [data-key="s${i}"]`);
    if (!rowEl) return;
    slam(rowEl.querySelector('.chk'));
    const flash = document.createElement('i'); flash.className = 'blitz'; rowEl.append(flash);
    const a = move(flash, [{ opacity: 0.75 }, { opacity: 0 }], 380, { easing: 'ease-out', fill: 'both' });
    if (a) a.finished.then(() => flash.remove(), () => flash.remove()); else flash.remove();
    move(rowEl.parentElement, [{ transform: 'translateY(4px)' }, { transform: 'translateY(-1px)', offset: 0.5 }, { transform: 'none' }], 170);
    if (s.rec) toast(`Neuer Rekord: ${setText(s, ex)}`);
  },
  wert({ k, d }, el) {
    const e = entry(), i = current(e), c = colsOf(exercise(e.ex))[k], s = e.sets[i];
    if (!s) return;
    touch(); setValue(e, i, c, Math.round(((s[c.f] || 0) + d * c.step) * 100) / 100); changed();
    move(el.parentElement.querySelector('.w'), [{ transform: `translateY(${d * -7}px)` }, { transform: 'none' }], 110);
  },
  waehlen(i) { S.run.sel = S.run.sel === i ? null : i; changed(); },
  uebungmehr: () => openSheet('uebungmehr'),
  mehr(what) { closeSheet(true); if (what === 'detail') openSheet('detail', entry().ex); if (what === 'tausch') actions.uebungwahl('tausch'); if (what === 'notiz') actions.notiz(); if (what === 'liste') openSheet('uebersicht'); if (what === 'weg') actions.uebungweg(S.run.i); },
  tippen(v) { ui.tipp = ''; openSheet('zahl', v); },
  ziffer(z) { let t = ui.tipp || ''; if (z === 'weg') t = t.slice(0, -1); else if (z === 'komma') { if (!t.includes(',')) t = (t || '0') + ','; } else if (z === 'minus') t = t.startsWith('-') ? t.slice(1) : '-' + t; else if (t.replace('-', '').length < 6) t += z; ui.tipp = t; render(); },
  zahlfertig({ i, k }) { const e = entry(), v = parseFloat((ui.tipp || '').replace(',', '.')); closeSheet(); if (!Number.isNaN(v)) { touch(); setValue(e, i, colsOf(exercise(e.ex))[k], v); } changed(); },
  satzdazu() { const e = entry(), s = e.sets.at(-1); touch(); e.sets.push({ ...(s || { k: 'NORMAL', ...EMPTY[exercise(e.ex).tracking] }), k: 'NORMAL', done: false, rec: false }); S.run.sel = null; changed(); },
  satzart: i => openSheet('satzart', i),
  artsetzen({ i, k }) { entry().sets[i].k = k; closeSheet(); changed(); },
  satzweg(i) { entry().sets.splice(i, 1); S.run.sel = null; closeSheet(); changed(); },
  uebung(i) { if (!S.run.entries[i]) return; const d = i > S.run.i ? 1 : -1; S.run.i = i; S.run.sel = null; closeSheet(); changed(); document.querySelector('.v-training .scroll').scrollTop = 0; move(document.querySelector('.v-training .satz'), [{ transform: `translateX(${d * 28}px)`, opacity: 0 }, { transform: 'none', opacity: 1 }], 180); },
  uebersicht: () => openSheet('uebersicht'),
  uebunghoch(i) { const l = S.run.entries, me = entry(); [l[i - 1], l[i]] = [l[i], l[i - 1]]; S.run.i = l.indexOf(me); changed(); },
  uebungweg(i) { const l = S.run.entries, me = entry(); l.splice(i, 1); S.run.i = Math.max(0, l.indexOf(me)); S.run.sel = null; changed(); },
  notiz() { ui.notiz = entry().note; openSheet('notiz'); },
  notizsichern() { entry().note = ui.notiz.trim(); closeSheet(); changed(); },
  pause(d) { const r = S.run.rest; if (r) { r.until = Math.max(Date.now() + 1000, r.until + d * 1000); r.total = Math.max(r.total, r.until - Date.now()); changed(); } },
  pauseweg() { S.run.rest = null; changed(); },
  pauseplan(d) { const e = entry(); e.rest = Math.max(15, Math.min(600, e.rest + d * 15)); changed(); },
  beenden() { const open = S.run.entries.reduce((n, e) => n + e.sets.filter(s => !s.done).length, 0), done = doneSets(S.run); if (open || done < RULES.minSetsForVisit) openSheet('beenden'); else finish(); },
  wirklichbeenden: () => finish(),
  verwerfen() { closeAll(true); S.run = null; if (here() === 'training') pop(); changed(); toast('Training verworfen'); },
  fertig: () => go('heute'),
  zumgym: () => go('gym'),
});
inputs.notiz = v => { ui.notiz = v; };
function setValue(e, i, c, v) {
  const s = e.sets[i], old = s[c.f];
  s[c.f] = Math.max(c.min, Math.min(c.max, v));
  if (c.f === 'w') for (let j = i + 1; j < e.sets.length; j++) if (!e.sets[j].done && e.sets[j].w === old) e.sets[j].w = s.w;
}

/** Beendet das Training, bucht die Coins und zeigt die Zusammenfassung. auto = die App hat selbst beendet. */
export function finish(auto) {
  const run = S.run;
  closeAll(true); // Blätter lesen das laufende Training, also erst schließen
  const w = { id: run.id, date: run.date, start: run.start, min: Math.max(1, Math.round((Date.now() - +run.id.slice(1)) / 60000)), title: run.title, dayId: run.dayId, place: run.place, entries: run.entries.map(({ ex, note, sets }) => ({ ex, note, sets: sets.filter(s => s.done).map(({ done, rec, at, ...s }) => s) })).filter(e => e.sets.length) };
  S.run = null;
  if (!w.entries.length) { if (here() === 'training') pop(); changed(); if (!auto) { toast('Nichts abgehakt, nichts gespeichert'); } return null; }
  w.rec = records(S, w).length;
  S.workouts.push(w);
  const coins = reward(S, w); // zählt das neue Training schon mit
  S.coins.push(...coins);
  collect(S);
  if (run.dayId) advance(active(S), run.dayId, run.date);
  if (auto) return w;
  save();
  replace('fertig', w.id);
  return w;
}
views.fertig = {
  html(id) {
    const w = S.workouts.find(x => x.id === id), coins = S.coins.filter(c => c.date === w.date && c.amount > 0 && c.reason !== 'VERKAUF' && c.reason !== 'START');
    const fresh = LIST.filter(a => S.earned[a.id] === w.date), next = nextTraining(active(S), S.day, S.day);
    const rec = records(S, w), sum = coins.reduce((n, c) => n + c.amount, 0), week = weekVisits(S, S.day), ok = isVisit(w);
    const grouped = Object.values(coins.reduce((m, c) => { (m[c.reason === 'ERFOLG' ? c.key : c.reason] ||= { ...c, amount: 0, n: 0 }).amount += c.amount; m[c.reason === 'ERFOLG' ? c.key : c.reason].n++; return m; }, {}));
    return `<div class="scroll"><p class="m s">${esc(w.title)}</p><h1 class="t">Geschafft</h1>
<div class="fk">${plateSmall(levelOf(w), 3)}</div>
<div class="drei gross"><p><b>${doneSets(w)}</b>Sätze</p><p><b data-zahl="${Math.round(volume(w))}">${n0(volume(w))}</b>kg bewegt</p><p><b>${w.min}</b>${w.min === 1 ? 'Minute' : 'Minuten'}</p></div>
${rec.length ? `<div class="g"><h2 class="ab">Neue Rekorde</h2><div class="liste">${rec.map(r => { const ex = exercise(r.ex); return `<div class="li"><span class="f"><span class="z" style="display:block">${esc(ex.nameDe)}</span><span class="m s" style="display:block">${r.kind}</span></span><span class="n">${r.kind.startsWith('Bestes') ? kg(Math.round(r.max * 10) / 10) + ' kg' : setText({ w: r.w, r: r.r }, ex).replace(' ×', ' kg ×')}</span></div>`; }).join('')}</div></div>` : ''}
${fresh.length ? `<div class="g"><h2 class="ab">Neue Erfolge</h2><div class="liste">${fresh.map(a => `<button class="li" ${act('erfolg', a.id)}><span class="orden an">${icon('medal', 26)}</span><span class="f"><span class="z" style="display:block">${a.name}</span><span class="m s" style="display:block">${a.text}</span></span></button>`).join('')}</div></div>` : ''}
<div class="g"><h2 class="ab">Coins</h2>${ok ? `<div class="liste">${grouped.map(c => `<div class="li" style="min-height:52px"><span class="f z">${c.text}${c.n > 1 ? ` × ${c.n}` : ''}</span><span class="n">+${c.amount}</span></div>`).join('')}</div>${sum ? '' : '<p class="m">Heute gab es schon Coins oder die Woche ist voll.</p>'}<p class="zw" style="margin-top:10px"><span class="m">Dein Stand</span><span class="n akz" data-zahl="${balance(S)}" data-von="${balance(S) - sum}">${n0(balance(S))}</span></p>` : `<p class="m">Ab ${RULES.minSetsForVisit} Sätzen zählt ein Training als Besuch und bringt Coins. Deine Sätze sind trotzdem gespeichert.</p>`}</div>
<div class="g"><div class="zw"><span class="m">Ziel diese Woche</span><span class="n">${week} von ${S.goal}</span></div>${goalBar(week)}<p class="m s" style="margin-top:8px">${plural(streak(S), 'Woche', 'Wochen')} in Folge geschafft</p></div>${next ? `<p class="dann" style="margin-top:20px">${when(next.date)}: ${esc(next.day.name)}</p>` : ''}</div>
<div class="foot"><div class="btns">${btn('Mein Gym', 'zumgym')}${btn('Fertig', 'fertig', undefined, 'acc')}</div></div>`;
  },
  mount(el) {
    move(el.querySelector('.fk svg'), [{ transform: 'translateY(-90px) rotate(-120deg) scale(1.3)', opacity: 0 }, { transform: 'none', opacity: 1, offset: 0.62 }, { transform: 'translateY(-10px) rotate(8deg)', offset: 0.8 }, { transform: 'none' }], 620, { easing: 'ease-in' });
    el.querySelectorAll('[data-zahl]').forEach(b => countUp(b, +(b.dataset.von || 0), +b.dataset.zahl));
  },
};
export function countUp(el, from, to) {
  if (matchMedia('(prefers-reduced-motion: reduce)').matches || from === to) return;
  const t0 = performance.now(), ms = 700;
  const f = t => { const x = Math.min(1, (t - t0) / ms), k = 1 - (1 - x) ** 3; el.textContent = n0(Math.round(from + (to - from) * k)); if (x < 1 && el.isConnected) requestAnimationFrame(f); };
  requestAnimationFrame(f);
}

// ---------------------------------------------------------------- Blätter
sheets.zahl = {
  title: ({ k }) => colsOf(exercise(entry().ex))[k].name,
  html({ i, k }) {
    const c = colsOf(exercise(entry().ex))[k], old = kg(entry().sets[i]?.[c.f] || 0), t = ui.tipp || '';
    const key = (z, l, label) => `<button class="cut" ${act('ziffer', z)} ${label ? `aria-label="${label}"` : ''}>${l}</button>`;
    return `<div class="anzeige ${t ? '' : 'm'}" aria-live="polite">${t || old}</div><div class="tasten">${[1, 2, 3, 4, 5, 6, 7, 8, 9].map(z => key(z, z)).join('')}${c.f === 'w' || c.f === 'km' ? key('komma', ',', 'Komma') : '<i></i>'}${key(0, 0)}${key('weg', icon('left', 28), 'Letzte Ziffer löschen')}</div>${c.min < 0 ? btn('Plus oder minus', 'ziffer', 'minus', 'klein', 'style="margin-top:8px"') : ''}`;
  },
  foot: v => btn('Übernehmen', 'zahlfertig', v, 'acc'),
  mount(el) {
    el.addEventListener('keydown', e => { const z = /^\d$/.test(e.key) ? +e.key : { ',': 'komma', '.': 'komma', Backspace: 'weg' }[e.key]; if (z !== undefined) { e.preventDefault(); actions.ziffer(z); } if (e.key === 'Enter' && !e.target.closest('button')) { e.preventDefault(); el.querySelector('.foot button').click(); } });
  },
};
sheets.satzart = {
  title: i => `Satz ${i + 1}`,
  html: i => `<div class="liste">${Object.entries(SET_KINDS).map(([k, l]) => `<button class="li" ${act('artsetzen', { i, k })} aria-pressed="${entry().sets[i]?.k === k}"><span class="mark n ${SET_MARK[k] ? 'akz' : ''}">${SET_MARK[k] || i + 1}</span><span class="f z">${l}</span>${entry().sets[i]?.k === k ? `<span class="akz">${icon('check', 26)}</span>` : ''}</button>`).join('')}</div>${btn('Satz löschen', 'satzweg', i, 'klein', 'style="margin-top:16px"')}`,
};
sheets.uebungmehr = {
  title: () => esc(exercise(entry().ex).nameDe),
  html: () => `<div class="liste">${row('Anleitung und Verlauf', '', '', 'mehr', 'detail')}<div class="li"><span class="f z">Pause nach dem Satz</span>${stepper(clock(entry().rest), 'pauseplan', 'Pause', 'mittel')}</div>${row(entry().note ? 'Notiz ändern' : 'Notiz schreiben', '', '', 'mehr', 'notiz')}${row('Gegen eine andere tauschen', '', '', 'mehr', 'tausch')}${row('Reihenfolge ändern', '', '', 'mehr', 'liste')}${entry().sets.some(s => s.done) ? '' : row('Aus dem Training nehmen', '', '', 'mehr', 'weg')}</div>`,
};
sheets.notiz = {
  title: () => 'Notiz', sub: () => esc(exercise(entry().ex).nameDe),
  html: () => `<label class="inp cut"><textarea data-i="notiz" aria-label="Notiz" placeholder="zum Beispiel Griff enger, Sitz auf Stufe 4" maxlength="240">${esc(ui.notiz)}</textarea></label>`,
  foot: () => btn('Speichern', 'notizsichern', undefined, 'klein acc'),
};
sheets.uebersicht = {
  title: () => 'Übungen heute',
  html: () => `<div class="liste">${S.run.entries.map((e, i) => { const d = e.sets.filter(s => s.done).length; return `<div class="li" data-key="${e.ex}${i}"><button class="f" ${act('uebung', i)}><span class="z ${i === S.run.i ? 'akz' : ''}" style="display:block">${esc(exercise(e.ex).nameDe)}</span><span class="m s" style="display:block">${d} von ${e.sets.length} Sätzen</span></button>${i ? iconBtn('up', 'Nach oben schieben', 'uebunghoch', i) : ''}${d ? '' : iconBtn('trash', 'Aus diesem Training nehmen', 'uebungweg', i, 'ib', 24)}</div>`; }).join('')}</div>`,
  foot: () => btn(icon('plus', 22) + 'Übung hinzufügen', 'uebungwahl', 'neu', 'klein'),
};
sheets.beenden = {
  title: () => 'Schon fertig?',
  html() { const open = S.run.entries.reduce((n, e) => n + e.sets.filter(s => !s.done).length, 0), done = doneSets(S.run); return `<p>${plural(done, 'Satz ist', 'Sätze sind')} abgehakt, ${plural(open, 'Satz ist', 'Sätze sind')} noch offen.</p>${done < RULES.minSetsForVisit ? `<p class="m" style="margin-top:8px">Erst ab ${RULES.minSetsForVisit} Sätzen zählt das Training als Besuch und bringt Coins.</p>` : ''}`; },
  foot: () => `<div class="btns">${doneSets(S.run) ? btn('Beenden', 'wirklichbeenden', undefined, 'klein') : btn('Verwerfen', 'verwerfen', undefined, 'klein')}${btn('Weiter', 'schliessen', undefined, 'klein acc')}</div>`,
};
