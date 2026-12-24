// Plan: Split auswählen, Rhythmus einstellen, Tage mit Übungen füllen.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, go, inputs, openSheet, pop, push, render, sheets, views } from '../router.js';
import { addDays, dayNo, fmtWeekday, weekday, weekStart, WEEKDAYS } from '../dates.js';
import { active, cycleAt, dueOn, editCycle, fromTemplate, planDay, removeDay, rhythmText, shiftTo, short, TEMPLATES } from '../plans.js';
import { exercise, thumb } from '../catalog.js';
import { act, back, btn, clock, esc, icon, iconBtn, plural, row, segment, stepper, toast } from '../ui.js';
import { setCount } from './heute.js';

const P = () => active(S);
const day = id => planDay(P(), id);
const nameAt = (plan, id) => esc(planDay(plan, id)?.name || 'Pause');
const target = x => `${x.sets} × ${x.repsMin === x.repsMax ? x.repsMin : `${x.repsMin} bis ${x.repsMax}`}, Pause ${clock(x.rest)}`;
const LONG = ['Montag', 'Dienstag', 'Mittwoch', 'Donnerstag', 'Freitag', 'Samstag', 'Sonntag'];

/** Der Rhythmus als Reihe von Feldern, heute hervorgehoben. */
function rhythm(plan) {
  const week = plan.mode === 'WOCHE', list = week ? plan.week : plan.cycle, now = week ? weekday(S.day) : cycleAt(plan, S.day);
  return `<div class="rh ${week ? 'w' : ''}">${list.map((id, i) => `<span class="${i === now ? 'jetzt' : ''} ${id ? '' : 'p'}">${week ? `<small>${WEEKDAYS[i]}</small>` : ''}${week ? (id ? esc(short(planDay(plan, id)?.name || '')) : '–') : nameAt(plan, id)}</span>`).join(week ? '' : icon('right', 14))}</div>`;
}
const templateList = () => `<div class="liste">${TEMPLATES.map(t => { const p = fromTemplate(t, S.day, 'x'); return row(esc(t.name), t.id === 'eigen' ? 'Leer anfangen und alles selbst bauen' : t.cycle ? `${p.cycle.map(i => (i ? planDay(p, i).name : 'Pause')).join(', ')} im Wechsel` : p.week.map((i, k) => i && `${WEEKDAYS[k]} ${planDay(p, i).name}`).filter(Boolean).join(', '), '', 'vorlagenehmen', t.id); }).join('')}</div>`;

views.plan = {
  html() {
    const p = P();
    if (!p) return `<div class="scroll"><h1 class="t">Plan</h1><p class="m" style="margin:6px 0 16px">Wähl einen Split. Er gibt nur die Tage und den Rhythmus vor, die Übungen trägst du selbst ein. Alles lässt sich später ändern.</p>${templateList()}<div class="g">${row('Alle Übungen', 'Suchen, mit Bildern und Anleitung', '', 'uebungen')}</div></div>`;
    return `<div class="scroll"><div class="kopf"><button class="t titelwahl" ${act('planwahl')} aria-label="${esc(p.name)}, Plan wechseln">${esc(p.name)}${icon('down', 22)}</button>${iconBtn('search', 'Alle Übungen', 'uebungen', undefined, 'ib rechts', 24)}</div>
<button class="karte rk" ${act('rhythmus')} aria-label="Rhythmus ändern"><span class="zw"><span class="ab">Rhythmus</span><span class="m s">${p.mode === 'WOCHE' ? 'Feste Wochentage' : 'Im Wechsel'}${icon('right', 18)}</span></span>${rhythm(p)}</button>
<div class="tagliste">${p.days.map(d => `<button class="karte" data-key="${d.id}" ${act('plantag', d.id)}><span class="zw"><span class="ab">${esc(d.name)}</span><span class="m s">${plural(setCount(d), 'Satz', 'Sätze')}${icon('right', 18)}</span></span><span class="m s namen">${d.exercises.length ? d.exercises.map(x => esc(exercise(x.ex).nameDe)).join(', ') : 'Noch leer. Tipp hier und füg Übungen hinzu.'}</span></button>`).join('')}</div>
${btn(icon('plus', 22) + 'Tag hinzufügen', 'tagneu')}</div>`;
  },
};
views.vorlagen = { html: () => `<div class="scroll">${back('Neuer Plan')}<p class="m" style="margin:4px 0 14px">Ein Split gibt nur die Tage und den Rhythmus vor. Die Übungen trägst du selbst ein.</p>${templateList()}</div>` };

// ---------------------------------------------------------------- Rhythmus
function preview(p) {
  const from = weekStart(S.day);
  return `<div class="vz">${WEEKDAYS.map(d => `<b>${d}</b>`).join('')}${Array.from({ length: 21 }, (_, i) => { const d = addDays(from, i), x = d >= S.day ? dueOn(p, d, S.day) : null; return `<span class="${d === S.day ? 'jetzt' : ''} ${x?.day ? 'an' : ''}"><small>${dayNo(d)}</small>${d < S.day ? '' : x?.day ? esc(short(x.day.name)) : '–'}</span>`; }).join('')}</div>`;
}
views.rhythmus = {
  html() {
    const p = P(); if (!p) return `<div class="scroll">${back('Rhythmus')}</div>`;
    const now = cycleAt(p, S.day), week = p.mode === 'WOCHE';
    const body = week
      ? `<div class="liste">${p.week.map((id, i) => `<button class="li" ${act('wochentag', i)}><span class="f z">${LONG[i]}</span><span class="${id ? 'z' : 'm'}">${nameAt(p, id)}</span><span class="pf">${icon('right', 22)}</span></button>`).join('')}</div>`
      : `<div class="liste">${p.cycle.map((id, i) => `<div class="li" data-key="c${i}"><span class="nr">${i + 1}</span><span class="f ${id ? 'z' : 'm'}">${nameAt(p, id)}</span>${i === now ? '<span class="heut">heute</span>' : `<button class="klar s" ${act('heuteist', i)} aria-label="${nameAt(p, id)} soll heute dran sein">Heute</button>`}${i ? iconBtn('up', 'Nach oben schieben', 'stellehoch', i, 'ib m', 22) : '<span class="ib"></span>'}${iconBtn('x', 'Aus dem Rhythmus nehmen', 'stelleweg', i, 'ib m', 20)}</div>`).join('')}</div>
<div class="dazu">${[...p.days.map(d => [d.id, esc(d.name)]), ['pause', 'Pause']].map(([id, n]) => `<button class="cut" ${act('stelledazu', id)}>${icon('plus', 18)}${n}</button>`).join('')}</div>`;
    return `<div class="scroll">${back('Rhythmus')}<div style="margin-top:8px">${segment([['WECHSEL', 'Im Wechsel'], ['WOCHE', 'Feste Wochentage']], p.mode, 'planart')}</div>
<p class="m s" style="margin:10px 0 12px">${week ? 'Jeder Wochentag hat seinen festen Platz, zum Beispiel montags immer Torso.' : 'Die Reihe läuft immer weiter, egal welcher Wochentag ist. Ist heute etwas anderes dran, tipp dort auf „Heute“.'}</p>
${body}
${week ? '' : `<section class="g"><h2 class="ab">Wenn du ein Training auslässt</h2>${segment([['WARTEN', 'Plan wartet'], ['WEITER', 'Plan läuft weiter']], p.missed, 'planregel')}<p class="m s" style="margin-top:8px">${p.missed === 'WARTEN' ? 'Das Training bleibt dran, bis du es gemacht hast.' : 'Am nächsten Tag kommt das Nächste, das Ausgelassene fällt weg.'}</p></section>`}
<section class="g"><h2 class="ab">So sieht es aus</h2>${preview(p)}</section></div>`;
  },
};
sheets.wochentag = {
  title: i => LONG[i],
  html: i => `<div class="liste">${[...P().days.map(d => [d.id, d.name]), [null, 'Pause']].map(([id, n]) => `<button class="li" style="min-height:58px" ${act('wochentagsetzen', { i, id })}><span class="f z">${esc(n)}</span>${P().week[i] === id ? `<span class="akz">${icon('check', 26)}</span>` : ''}</button>`).join('')}</div>`,
};

// ---------------------------------------------------------------- Pläne wechseln
sheets.planwahl = {
  title: () => 'Deine Pläne',
  html() {
    const p = P();
    return `<div class="liste">${S.plans.map(x => `<button class="li" ${act('plannehmen', x.id)} aria-pressed="${x === p}"><span class="f"><span class="z" style="display:block">${esc(x.name)}</span><span class="m s" style="display:block">${esc(rhythmText(x))}</span></span>${x === p ? `<span class="akz">${icon('check', 26)}</span>` : ''}</button>`).join('')}</div>
<label class="feld"><span class="s">Name von diesem Plan</span><span class="inp cut"><input data-i="planname" value="${esc(p.name)}" maxlength="40"></span></label>`;
  },
  foot: () => `<div class="btns">${btn('Plan löschen', 'planweg', undefined, 'klein')}${btn(icon('plus', 22) + 'Neuer Plan', 'planneuanlegen', undefined, 'klein acc')}</div>`,
};
sheets.planweg = { title: () => 'Plan löschen?', html: () => `<p>„${esc(P().name)}“ verschwindet mit allen Tagen. Deine alten Trainings bleiben.</p>`, foot: () => `<div class="btns">${btn('Behalten', 'schliessen', undefined, 'klein')}${btn('Löschen', 'planwirklichweg', undefined, 'klein acc')}</div>` };

// ---------------------------------------------------------------- Ein Trainingstag
views.plantag = {
  html(id) {
    const d = day(id); if (!d) return `<div class="scroll">${back('Tag')}</div>`;
    return `<div class="scroll">${back('Trainingstag')}<label class="feld" style="margin-top:8px"><span class="s">Name</span><span class="inp cut"><input data-i="tagname" data-d="${d.id}" value="${esc(d.name)}" maxlength="40"></span></label>
<div class="g"><h2 class="ab">Übungen</h2>${d.exercises.length ? `<div class="liste">${d.exercises.map((x, i) => `<div class="li" data-key="${x.ex}:${i}"><button class="f mitbild" ${act('planuebung', { id, i })} aria-label="${esc(exercise(x.ex).nameDe)} einstellen"><span class="ek klein">${thumb(exercise(x.ex)) || icon('training', 24)}</span><span><span class="z" style="display:block">${esc(exercise(x.ex).nameDe)}</span><span class="m s" style="display:block">${target(x)}</span></span></button>${i ? iconBtn('up', 'Nach oben schieben', 'planhoch', { id, i }, 'ib m', 22) : ''}</div>`).join('')}</div>` : '<p class="m">Noch leer. Füg deine erste Übung hinzu.</p>'}</div>
${P().days.length > 1 ? `<div style="margin-top:24px">${btn('Tag löschen', 'tagweg', id, 'klein')}</div>` : ''}</div><div class="foot">${btn(icon('plus', 24) + 'Übung hinzufügen', 'planneu', id, 'acc')}</div>`;
  },
};
const cur = () => day(ui.pu.id)?.exercises[ui.pu.i];
sheets.planuebung = {
  title: ({ id, i }) => esc(exercise(day(id).exercises[i]?.ex).nameDe),
  html({ id, i }) {
    ui.pu = { id, i }; const x = cur(); if (!x) return '';
    const line = (l, v, a, cls) => `<div class="li"><span class="f z">${l}</span>${stepper(v, a, l, cls)}</div>`;
    return `<div class="liste">${line('Sätze', x.sets, 'pusets')}${line('Wdh von', x.repsMin, 'pumin')}${line('Wdh bis', x.repsMax, 'pumax')}${line('Pause', clock(x.rest), 'purest', 'mittel')}</div><label class="feld"><span class="s">Notiz</span><span class="inp cut"><input data-i="punote" value="${esc(x.note)}" placeholder="zum Beispiel Sitz auf Stufe 4" maxlength="80"></span></label>`;
  },
  foot: v => `<div class="btns">${btn('Entfernen', 'puweg', v, 'klein')}${btn('Fertig', 'schliessen', undefined, 'klein acc')}</div>`,
};
sheets.tagweg = { title: () => 'Tag löschen?', html: id => `<p>„${esc(day(id)?.name)}“ verschwindet aus dem Plan und aus dem Rhythmus. Deine alten Trainings bleiben.</p>`, foot: id => `<div class="btns">${btn('Behalten', 'schliessen', undefined, 'klein')}${btn('Löschen', 'tagwirklichweg', id, 'klein acc')}</div>` };

const edit = f => d => { const x = cur(); if (!x) return; f(x, d); changed(); };
const lim = (v, a, b) => Math.max(a, Math.min(b, v));
Object.assign(actions, {
  uebungen: () => push('uebungen'),
  rhythmus: () => push('rhythmus'),
  planneuanlegen: () => push('vorlagen'),
  vorlagenehmen(id) {
    const p = fromTemplate(TEMPLATES.find(t => t.id === id), S.day, 'plan' + Date.now());
    S.plans.push(p); S.planId = p.id; go('plan'); changed(); toast('Plan angelegt. Füll jetzt die Tage mit Übungen.');
  },
  planwahl: () => openSheet('planwahl'),
  plannehmen(id) { S.planId = id; closeSheet(); changed(); },
  planweg: () => openSheet('planweg'),
  planwirklichweg() { S.plans = S.plans.filter(p => p !== P()); S.planId = S.plans[0]?.id || null; closeSheet(true); closeSheet(true); changed(); toast('Plan gelöscht'); },
  planart(m) { const p = P(); p.mode = m; if (m === 'WECHSEL' && !p.cycle.length) p.cycle = [...p.days.map(d => d.id), null]; changed(); },
  planregel(r) { const p = P(), k = cycleAt(p, S.day); p.missed = r; shiftTo(p, k, S.day); changed(); },
  heuteist(i) { shiftTo(P(), i, S.day); changed(); },
  stellehoch(i) { editCycle(P(), S.day, l => { [l[i - 1], l[i]] = [l[i], l[i - 1]]; return l; }); changed(); },
  stelleweg(i) { if (P().cycle.filter(Boolean).length === 1 && P().cycle[i]) { toast('Mindestens ein Training muss bleiben'); return; } editCycle(P(), S.day, l => l.filter((_, k) => k !== i)); changed(); },
  stelledazu(id) { editCycle(P(), S.day, l => [...l, { id: id === 'pause' ? null : id }]); changed(); },
  wochentag: i => openSheet('wochentag', i),
  wochentagsetzen({ i, id }) { P().week[i] = id; closeSheet(); changed(); },
  plantag: id => push('plantag', id),
  tagneu() { const p = P(), id = 'tag' + Date.now(); p.days.push({ id, name: `Tag ${p.days.length + 1}`, exercises: [] }); if (p.mode === 'WECHSEL') editCycle(p, S.day, l => { const at = l.findLastIndex(x => x.id); l.splice(at + 1, 0, { id }); return l; }); changed(); push('plantag', id); },
  tagweg(id) { openSheet('tagweg', id); },
  tagwirklichweg(id) { closeSheet(true); pop(); removeDay(P(), id, S.day); changed(); toast('Tag gelöscht'); },
  planuebung: v => openSheet('planuebung', v),
  planhoch({ id, i }) { const l = day(id).exercises; [l[i - 1], l[i]] = [l[i], l[i - 1]]; changed(); },
  planneu(id) { actions.uebungwahl({ day: id }); },
  puweg({ id, i }) { closeSheet(); day(id).exercises.splice(i, 1); changed(); },
  pusets: edit((x, d) => { x.sets = lim(x.sets + d, 1, 12); }),
  pumin: edit((x, d) => { x.repsMin = lim(x.repsMin + d, 1, 50); x.repsMax = Math.max(x.repsMax, x.repsMin); }),
  pumax: edit((x, d) => { x.repsMax = lim(x.repsMax + d, 1, 50); x.repsMin = Math.min(x.repsMin, x.repsMax); }),
  purest: edit((x, d) => { x.rest = lim(x.rest + d * 15, 15, 600); }),
});
Object.assign(inputs, {
  planname: v => { P().name = v; changed(); },
  tagname: (v, el) => { day(el.dataset.d).name = v; changed(); },
  punote: v => { cur().note = v; changed(); },
});
