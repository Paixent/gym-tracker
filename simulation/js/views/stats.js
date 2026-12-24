// Einzelheiten zum Verlauf: Kraft (Graph je Übung, Rekorde) und Muskeln (Sätze je Gruppe, Wochen, Zahlen).
import { S, ui } from '../store.js';
import { actions, openSheet, render, sheets, views, closeSheet } from '../router.js';
import { addDays, addMonths, fmtDay, fmtMonth, fmtMonthShort, monthStart, weekStart } from '../dates.js';
import { muscleSets, records, series, sickDaysBetween, streak, visitsBetween, volume } from '../rules.js';
import { exercise, groupOf, GROUPS } from '../catalog.js';
import { act, back, esc, icon, kg, move, n0, n1, plural, segment } from '../ui.js';
import { calm } from '../theme.js';
import { chart, readout } from '../chart.js';
import { setText } from '../figures.js';

const RANGES = [[1, '1 M'], [3, '3 M'], [6, '6 M'], [0, 'Alles']];
const trained = () => { const n = new Map(); for (const w of S.workouts) for (const e of w.entries) n.set(e.ex, (n.get(e.ex) || 0) + 1); return [...n].sort((a, b) => b[1] - a[1]); };
function metricsOf(ex) {
  if (ex.tracking === 'ZEIT') return [['zeit', 'Zeit', 's', 'längste Zeit']];
  if (ex.tracking === 'STRECKE') return [];
  if (ex.tracking === 'KOERPERGEWICHT_WDH') return [['wdh', 'Wdh', 'Wdh', 'meiste Wiederholungen']];
  return [['max', 'Maximum', 'kg', 'geschätztes Maximum'], ['menge', 'Menge', 'kg', 'bewegt im Training'], ['wdh', 'Wdh', 'Wdh', 'meiste Wiederholungen']];
}
function data() {
  const o = ui.stat || (ui.stat = { ex: null, range: 6, metric: 'max', weeks: 1, bars: 'besuche' });
  if (!o.ex) o.ex = trained().find(([id]) => id === 'barbell-bench-press')?.[0] || trained()[0]?.[0];
  const ex = exercise(o.ex), ms = metricsOf(ex), m = ms.find(x => x[0] === o.metric) || ms[0];
  const all = m ? series(S, o.ex, m[0]) : [], from = o.range ? addMonths(S.day, -o.range + (o.range > 1 ? 1 : 0)) : null;
  const start = o.range === 1 ? addDays(S.day, -30) : from, pts = start ? all.filter(p => p.date >= start) : all;
  return { o, ex, ms, m, pts, all, opts: { pts, sick: S.sick, from: start && start > (all[0]?.date || '') ? start : all[0]?.date, to: S.day, unit: m?.[2], h: 226, id: 'verlauf' } };
}
const num = (v, m) => (m[0] === 'max' ? n1(v) : n0(v));
function barsHtml(o) {
  const n = 12, monday = weekStart(S.day), list = Array.from({ length: n }, (_, i) => { const a = addDays(monday, (i - n + 1) * 7), b = addDays(a, 6); return { a, sick: sickDaysBetween(S, a, b), v: o.bars === 'besuche' ? visitsBetween(S, a, b) : S.workouts.reduce((x, w) => (w.date >= a && w.date <= b ? x + volume(w) : x), 0) }; });
  const max = Math.max(1, ...list.map(x => x.v)), h = 130, bw = 350 / n;
  let g = `<path d="M0 ${h}H350" stroke="var(--steel)" stroke-width="2"/>`;
  if (o.bars === 'besuche') { const y = h - S.goal / Math.max(max, S.goal) * 100; g += `<path d="M0 ${y}H350" stroke="var(--line)" stroke-width="2"/><text x="350" y="${y - 6}" text-anchor="end">Ziel ${S.goal}</text>`; }
  const top = o.bars === 'besuche' ? Math.max(max, S.goal) : max;
  list.forEach((x, i) => { const bh = x.v / top * 100, xx = i * bw + 3; if (x.sick) g += `<rect x="${xx}" y="${h - 100}" width="${bw - 6}" height="100" fill="url(#k-balken)" opacity=".5"/>`; g += `<rect class="b" x="${xx}" y="${h - bh}" width="${bw - 6}" height="${bh}" fill="${i === n - 1 ? 'var(--accent-line)' : 'var(--bar)'}"/>`; if (o.bars === 'besuche' ? x.v : i === n - 1 || x.v === max) g += `<text x="${xx + bw / 2 - 3}" y="${h - bh - 6}" text-anchor="middle" style="fill:var(--text);font-weight:600">${o.bars === 'besuche' ? x.v : n1(x.v / 1000) + ' t'}</text>`; if (!i || x.a.slice(5, 7) !== list[i - 1].a.slice(5, 7)) g += `<text x="${xx}" y="${h + 20}">${fmtMonthShort(x.a)}</text>`; });
  return `<svg class="ch" style="touch-action:auto;cursor:default" viewBox="0 -4 350 ${h + 30}" role="img" aria-label="${o.bars === 'besuche' ? 'Besuche' : 'Trainingsmenge'} pro Woche, letzte zwölf Wochen"><defs><pattern id="k-balken" width="5" height="5" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><path d="M0 0V5" stroke="var(--sick)" stroke-width="2" opacity=".5"/></pattern></defs>${g}</svg>`;
}
function lastRecords() {
  const out = [];
  for (let i = S.workouts.length - 1; i >= 0 && out.length < 4; i--) { const w = S.workouts[i]; for (const r of records({ workouts: S.workouts.slice(0, i) }, w)) if (out.length < 4 && !out.some(x => x.ex === r.ex)) out.push({ ...r, date: w.date }); }
  return out;
}
const none = name => `<div class="scroll">${back(name)}<p class="leerstelle">Nach deinem ersten Training siehst du hier deinen Verlauf.</p></div>`;
views.muskeln = {
  html() {
    if (!S.workouts.length) return none('Muskeln');
    const { o } = data(), monday = weekStart(S.day), from = o.weeks === 1 ? monday : addDays(monday, -21), sets = muscleSets(S, from, S.day, exercise, groupOf);
    const rows = Object.keys(GROUPS).map(g => [GROUPS[g], (sets[g] || 0) / o.weeks]).sort((a, b) => b[1] - a[1]), top = Math.max(1, ...rows.map(r => r[1]));
    const year = S.day.slice(0, 4) + '-01-01', month = monthStart(S.day), line = (l, v) => `<div class="li" style="min-height:52px"><span class="f z">${l}</span><span class="n">${v}</span></div>`;
    return `<div class="scroll">${back('Muskeln')}
<section style="margin-top:12px"><h2 class="ab">Sätze pro Muskelgruppe</h2>${segment([[1, 'Diese Woche'], [4, 'Schnitt 4 Wochen']], o.weeks, 'muskelwochen')}
<div class="mg">${rows.map(([n, v]) => `<span>${n}</span><div><i style="width:${(v / top * 80).toFixed(1)}%"></i><b>${n1(Math.round(v * 10) / 10)}</b></div>`).join('')}</div></section>
<section class="g"><h2 class="ab">Pro Woche</h2>${segment([['besuche', 'Besuche'], ['menge', 'Menge']], o.bars, 'balkenart')}${barsHtml(o)}</section>
<section class="g"><h2 class="ab">Zahlen</h2><div class="liste">${line('Besuche dieser Monat', visitsBetween(S, month, S.day))}${line('Besuche dieses Jahr', visitsBetween(S, year, S.day))}${line('Serie', plural(streak(S), 'Woche', 'Wochen'))}${line('Kranktage dieser Monat', sickDaysBetween(S, month, S.day))}${line('Kranktage dieses Jahr', sickDaysBetween(S, year, S.day))}</div></section></div>`;
  },
  mount: drawIn,
};
views.kraft = {
  html() {
    if (!S.workouts.length) return none('Kraft');
    const { o, ex, ms, m, pts, opts } = data(), last = pts.at(-1), diff = last ? last.v - pts[0].v : 0;
    return `<div class="scroll">${back('Kraft')}
<button class="wahl z" ${act('statuebung')}>${esc(ex.nameDe)}${icon('down', 22)}</button>
${m && last ? `<div class="lead"><b id="wert">${num(last.v, m)}<small>${m[2]}</small></b><span class="s m" id="wertinfo">${m[3]},<br>${pts.length > 1 ? `${num(Math.abs(diff), m)} ${m[2]} ${diff >= 0 ? 'mehr' : 'weniger'} als ${o.range === 1 ? 'vor einem Monat' : 'im ' + fmtMonth(pts[0].date)}` : fmtDay(last.date)}</span></div>
${pts.length > 1 ? chart(opts) : '<p class="leerstelle">Für einen Verlauf braucht es zwei Trainings in diesem Zeitraum.</p>'}` : `<p class="leerstelle">In diesem Zeitraum gibt es dazu nichts.</p>`}
${segment(RANGES, o.range, 'zeitraum')}
${ms.length > 1 ? `<div style="margin-top:8px">${segment(ms.map(x => [x[0], x[1]]), m[0], 'messwert')}</div>` : ''}
<section class="g"><h2 class="ab">Letzte Rekorde</h2><div class="liste">${lastRecords().map(r => `<button class="li" ${act('tag', r.date)}><span class="f"><span class="z" style="display:block">${esc(exercise(r.ex).nameDe)}</span><span class="m s" style="display:block">${r.kind}, ${fmtDay(r.date)}</span></span><span class="n">${r.w ? `${kg(r.w)} kg × ${r.r}` : setText(r, exercise(r.ex))}</span></button>`).join('')}</div></section></div>`;
  },
  after(el) {
    const svg = el.querySelector('#verlauf');
    if (!svg) return;
    const { m, opts } = data(), v = el.querySelector('#wert'), info = el.querySelector('#wertinfo'), a = v.innerHTML, b = info.innerHTML;
    readout(svg, opts, p => { v.innerHTML = p ? `${num(p.v, m)}<small>${m[2]}</small>` : a; info.innerHTML = p ? `${m[3]},<br>${fmtDay(p.date)}` : b; });
  },
  mount: drawIn,
};
/** Die Linie zeichnet sich einmal, die Balken wachsen. */
function drawIn(el) {
  const p = el.querySelector('.linie');
  if (!p || calm()) return;
  const n = p.getTotalLength();
  p.animate([{ strokeDasharray: n, strokeDashoffset: n }, { strokeDasharray: n, strokeDashoffset: 0 }], { duration: 480, easing: 'cubic-bezier(.4,0,.2,1)' });
  el.querySelectorAll('.mg i').forEach((i, k) => move(i, [{ transform: 'scaleX(0)' }, { transform: 'none' }], 300, { delay: k * 25 }));
}
const set = (k, draw) => v => { ui.stat[k] = v; render(); if (draw) drawIn(document.querySelector('.screen:not([hidden])')); };
Object.assign(actions, { zeitraum: set('range', true), messwert: set('metric', true), muskelwochen: set('weeks', true), balkenart: set('bars'), statuebung: () => openSheet('statuebung'), statwahl(id) { ui.stat.ex = id; closeSheet(); render(); drawIn(document.querySelector('.screen:not([hidden])')); } });
sheets.statuebung = { title: () => 'Übung', html: () => `<div class="liste">${trained().map(([id, n]) => `<button class="li" style="min-height:60px" ${act('statwahl', id)}><span class="f"><span class="z" style="display:block">${esc(exercise(id).nameDe)}</span><span class="m s" style="display:block">${plural(n, 'Training', 'Trainings')}</span></span>${ui.stat.ex === id ? `<span class="akz">${icon('check', 26)}</span>` : ''}</button>`).join('')}</div>` };
