// Supplements: heute abhaken, eintragen, ändern und Monatsübersicht.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, inputs, openSheet, render, sheets, views } from '../router.js';
import { addDays, addMonths, dayNo, fmtDay, fmtMonth, monthStart, weekday, WEEKDAYS } from '../dates.js';
import { intakeKey, intakeStatus } from '../rules.js';
import { act, back, btn, check, chips, esc, icon, iconBtn, plural, segment, toast, toggle } from '../ui.js';

export const capsule = (kind, s = 1) => `<svg width="${20 * s}" height="${34 * s}" viewBox="0 0 20 34" aria-hidden="true">${kind === 'v' ? '<rect x="2" y="2" width="16" height="30" rx="8" fill="none" stroke="var(--text)" stroke-width="2" stroke-dasharray="4 3.200"/>' : kind === 'o' ? '<rect x="2" y="2" width="16" height="30" rx="8" fill="none" stroke="var(--steel)" stroke-width="2"/>' : '<path d="M1 17V10a9 9 0 0 1 18 0v7z" fill="var(--accent-line)"/><path d="M1 18.200V24a9 9 0 0 0 18 0v-5.800z" fill="var(--hub)"/><path d="M4.500 13.500V10a5.500 5.500 0 0 1 2.500-4.600" fill="none" stroke="#fff" stroke-opacity=".5" stroke-width="1.500"/>'}</svg>`;
const KNOWN = ['Kreatin', 'Magnesium', 'Vitamin D', 'Omega 3', 'Zink', 'Eiweiß', 'Koffein'];
const daysText = d => (d === 'taeglich' ? 'jeden Tag' : d === 'training' ? 'an Trainingstagen' : d.map(i => WEEKDAYS[i]).join(', '));
const statuses = (s, d) => s.times.map(t => intakeStatus(S, s, d, t)).filter(Boolean);
/** Zustand eines Tages: alles genommen 'g', etwas vergessen 'v', noch offen 'o', nichts fällig null. */
const dayState = (s, d) => { const l = statuses(s, d); return !l.length ? null : l.every(x => x === 'GENOMMEN') ? 'g' : l.includes('VERGESSEN') ? 'v' : 'o'; };

views.supplements = {
  html() {
    if (!S.supps.length) return `<div class="scroll">${back('Supplements')}<p class="leerstelle">Trag ein, was du nimmst. Die App erinnert dich und zeigt, was du vergessen hast.</p></div><div class="foot">${btn(icon('plus', 24) + 'Hinzufügen', 'suppneu', undefined, 'acc')}</div>`;
    const u = (ui.supp ||= { id: S.supps[0].id, month: monthStart(S.day) });
    const s = S.supps.find(x => x.id === u.id) || S.supps[0], end = addDays(addMonths(u.month, 1), -1);
    let taken = 0, missed = 0, cells = '<i></i>'.repeat(weekday(u.month));
    for (let d = u.month; d <= end; d = addDays(d, 1)) { const st = dayState(s, d); if (st === 'g') taken++; if (st === 'v') missed++; cells += st ? `<button ${act('supptag', { id: s.id, d })} aria-label="${fmtDay(d)}: ${{ g: 'genommen', v: 'vergessen', o: 'noch offen' }[st]}">${capsule(st)}</button>` : '<i></i>'; }
    return `<div class="scroll">${back('Supplements')}
<h2 class="ab" style="margin:12px 0 8px">Heute</h2><div class="liste">${S.supps.map(x => { const ts = x.times.filter(t => intakeStatus(S, x, S.day, t)); return (ts.length ? ts : [null]).map(t => { const st = t && intakeStatus(S, x, S.day, t); return `<div class="li" style="min-height:76px"><button class="f" ${act('suppaendern', x.id)} aria-label="${esc(x.name)} ändern"><span class="z" style="display:block">${esc(x.name)}</span><span class="m s" style="display:block">${esc(x.amount)}, ${!t ? `heute nicht, ${daysText(x.days)}` : st === 'GENOMMEN' ? `genommen um ${S.intake[intakeKey(x, S.day, t)]}` : `${x.reminder ? 'Erinnerung' : 'geplant'} um ${t}`}</span></button><button class="ib m" ${act('suppaendern', x.id)} aria-label="${esc(x.name)} bearbeiten">${icon('pen', 22)}</button>${t ? check(st === 'GENOMMEN', `${x.name} genommen`, 'nehmen', { id: x.id, day: S.day, t }) : ''}</div>`; }).join(''); }).join('')}</div>
<div class="g">${S.supps.length > 1 ? chips(S.supps.map(x => [x.id, esc(x.name)]), s.id, 'suppwahl') : ''}<div class="kopf" style="margin-top:8px"><h2 class="ab">${esc(s.name)} im ${fmtMonth(u.month)}</h2><button class="ib rechts" ${act('suppmonat', -1)} aria-label="Voriger Monat" ${u.month <= monthStart(s.start) ? 'disabled' : ''}>${icon('left', 24)}</button><button class="ib" ${act('suppmonat', 1)} aria-label="Nächster Monat" ${u.month >= monthStart(S.day) ? 'disabled' : ''}>${icon('right', 24)}</button></div>
<p class="s m">${taken} von ${plural(taken + missed, 'Tag', 'Tagen')} genommen, ${missed} vergessen</p><div class="sc">${WEEKDAYS.map(d => `<b>${d}</b>`).join('')}${cells}</div><div class="lg s m"><span>${capsule('g', 0.7)}Genommen</span><span>${capsule('v', 0.7)}Vergessen</span></div></div></div>
<div class="foot">${btn(icon('plus', 24) + 'Hinzufügen', 'suppneu')}</div>`;
  },
};
const E = () => ui.edit;
function open(s) { ui.edit = structuredClone(s); openSheet('supp'); }
Object.assign(actions, {
  suppwahl(id) { const s = S.supps.find(x => x.id === id); ui.supp.id = id; if (ui.supp.month < monthStart(s.start)) ui.supp.month = monthStart(s.start); render(); },
  suppmonat(d) { ui.supp.month = addMonths(ui.supp.month, d); render(); },
  supptag({ id, d }) { const s = S.supps.find(x => x.id === id), all = dayState(s, d) === 'g'; for (const t of s.times) { const k = intakeKey(s, d, t); if (all) delete S.intake[k]; else S.intake[k] ||= t; } changed(); toast(`${dayNo(d)}. ${fmtMonth(d)}: ${all ? d < S.day ? 'vergessen' : 'offen' : 'genommen'}`); },
  suppneu: () => open({ id: null, name: '', amount: '', times: ['8:00'], days: 'taeglich', reminder: true }),
  suppaendern: id => open(S.supps.find(s => s.id === id)),
  suppname(n) { E().name = n; render(); },
  supptage(v) { E().days = v === 'wochentage' ? [0, 2, 4] : v; render(); },
  suppwochentag(i) { const l = E().days, on = l.includes(i); if (on && l.length === 1) return; E().days = on ? l.filter(x => x !== i) : [...l, i].sort(); render(); },
  suppzeit({ i, d }) { const [h, m] = E().times[i].split(':').map(Number), t = (h * 60 + m + d * 15 + 1440) % 1440; E().times[i] = `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`; render(); },
  suppzeitneu() { E().times.push('20:00'); render(); },
  suppzeitweg(i) { E().times.splice(i, 1); render(); },
  supperinnern() { E().reminder = !E().reminder; render(); },
  suppsichern() {
    const e = E(); e.name = e.name.trim(); e.amount = e.amount.trim() || '1 Portion';
    if (!e.name) { toast('Wähl eins aus der Liste oder tipp einen Namen'); return; }
    e.times = [...new Set(e.times)].sort((a, b) => a.length - b.length || (a < b ? -1 : 1));
    if (e.id) Object.assign(S.supps.find(s => s.id === e.id), e); else { e.id = Math.max(0, ...S.supps.map(s => s.id)) + 1; e.start = S.day; e.end = null; S.supps.push(e); }
    if (ui.supp) { ui.supp.id = e.id; if (e.start > ui.supp.month) ui.supp.month = monthStart(S.day); }
    closeSheet(); changed(); toast(`${e.name} gespeichert`);
  },
  supploeschen(id) { S.supps = S.supps.filter(s => s.id !== id); closeSheet(); changed(); toast('Gelöscht'); },
});
Object.assign(inputs, { suppnamefeld: v => { E().name = v; }, suppmenge: v => { E().amount = v; } });
sheets.supp = {
  title: () => (E().id ? 'Ändern' : 'Neu'),
  html() {
    const e = E(), kind = Array.isArray(e.days) ? 'wochentage' : e.days;
    return `<label class="feld" style="margin-top:0"><span class="s">Name</span><span class="inp cut"><input data-i="suppnamefeld" value="${esc(e.name)}" placeholder="Eigener Name" maxlength="40"></span></label>${e.id ? '' : `<div style="margin-top:8px">${chips(KNOWN.map(k => [k, k]), e.name, 'suppname')}</div>`}
<label class="feld"><span class="s">Menge, die bestimmst du selbst</span><span class="inp cut"><input data-i="suppmenge" value="${esc(e.amount)}" placeholder="zum Beispiel 5 g oder 1 Tablette" maxlength="30"></span></label>
<p class="m s" style="margin:16px 0 6px">Tage</p>${segment([['taeglich', 'Täglich'], ['wochentage', 'Tage'], ['training', 'Training']], kind, 'supptage')}${kind === 'wochentage' ? `<div class="tage" style="margin-top:8px">${WEEKDAYS.map((d, i) => `<button ${act('suppwochentag', i)} aria-pressed="${e.days.includes(i)}"><span class="cut ${e.days.includes(i) ? 'acc' : ''}">${d}</span></button>`).join('')}</div>` : ''}
<div class="liste" style="margin-top:16px">${e.times.map((t, i) => `<div class="li"><span class="f z">Uhrzeit</span>${e.times.length > 1 ? iconBtn('trash', 'Uhrzeit löschen', 'suppzeitweg', i, 'ib', 22) : ''}<button class="sq cut" data-hold="1" ${act('suppzeit', { i, d: -1 })} aria-label="Früher">${icon('minus', 26)}</button><b class="n" style="min-width:66px;text-align:center">${t}</b><button class="sq cut" data-hold="1" ${act('suppzeit', { i, d: 1 })} aria-label="Später">${icon('plus', 26)}</button></div>`).join('')}<div class="li"><span class="f z">Erinnern</span>${toggle(e.reminder, 'Erinnern', 'supperinnern')}</div></div>${e.times.length < 4 ? btn('Weitere Uhrzeit', 'suppzeitneu', undefined, 'klein', 'style="margin-top:12px"') : ''}`;
  },
  foot: () => `<div class="btns">${E().id ? btn('Löschen', 'supploeschen', E().id, 'klein') : ''}${btn('Speichern', 'suppsichern', undefined, 'klein acc')}</div>`,
};
