// Plan bearbeiten: Tage, Übungen, Sätze, Wiederholungen und Pause.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, inputs, openSheet, pop, push, sheets, views } from '../router.js';
import { exercise } from '../catalog.js';
import { act, back, btn, clock, esc, icon, iconBtn, plural, stepper, toast } from '../ui.js';

const day = id => S.plan.days.find(d => d.id === id);
const target = x => `${x.sets} × ${x.repsMin === x.repsMax ? x.repsMin : `${x.repsMin} bis ${x.repsMax}`}, Pause ${clock(x.rest)}`;
views.plan = {
  html: () => `<div class="scroll">${back('Dein Plan')}<label class="feld" style="margin-top:8px"><span class="s">Name</span><span class="inp cut"><input data-i="planname" value="${esc(S.plan.name)}" maxlength="40"></span></label>
<div class="g"><h2 class="ab">Tage</h2><div class="liste">${S.plan.days.map((d, i) => `<div class="li" data-key="${d.id}"><button class="f" ${act('plantag', d.id)}><span class="z" style="display:block">${esc(d.name)}</span><span class="m s" style="display:block">${plural(d.exercises.length, 'Übung', 'Übungen')}, ${plural(d.exercises.reduce((n, x) => n + x.sets, 0), 'Satz', 'Sätze')}</span></button>${i ? iconBtn('up', `${d.name} nach oben`, 'taghoch', i) : ''}<button class="ib m" ${act('plantag', d.id)} aria-label="${esc(d.name)} bearbeiten">${icon('right', 24)}</button></div>`).join('')}</div></div></div>
<div class="foot">${btn(icon('plus', 24) + 'Tag hinzufügen', 'tagneu')}</div>`,
};
views.plantag = {
  html(id) {
    const d = day(id); if (!d) return `<div class="scroll">${back('Tag')}</div>`;
    return `<div class="scroll">${back('Trainingstag')}<label class="feld" style="margin-top:8px"><span class="s">Name</span><span class="inp cut"><input data-i="tagname" data-d="${d.id}" value="${esc(d.name)}" maxlength="40"></span></label>
<div class="g"><h2 class="ab">Übungen</h2>${d.exercises.length ? `<div class="liste">${d.exercises.map((x, i) => `<div class="li" data-key="${x.ex}:${i}"><button class="f" ${act('planuebung', { id, i })}><span class="z" style="display:block">${esc(exercise(x.ex).nameDe)}</span><span class="m s" style="display:block">${target(x)}</span></button>${i ? iconBtn('up', 'Nach oben schieben', 'planhoch', { id, i }) : ''}<button class="ib m" ${act('planuebung', { id, i })} aria-label="${esc(exercise(x.ex).nameDe)} einstellen">${icon('right', 24)}</button></div>`).join('')}</div>` : '<p class="m">Noch leer. Füg deine erste Übung hinzu.</p>'}</div>
${S.plan.days.length > 1 ? `<div style="margin-top:24px">${btn('Tag löschen', 'tagweg', id, 'klein')}</div>` : ''}</div><div class="foot">${btn(icon('plus', 24) + 'Übung hinzufügen', 'planneu', id, 'acc')}</div>`;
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
const edit = f => d => { const x = cur(); if (!x) return; f(x, d); changed(); };
const lim = (v, a, b) => Math.max(a, Math.min(b, v));
Object.assign(actions, {
  planoeffnen: () => push('plan'),
  plantag: id => push('plantag', id),
  taghoch(i) { const l = S.plan.days; [l[i - 1], l[i]] = [l[i], l[i - 1]]; changed(); },
  tagneu() { const id = 'tag' + Date.now(); S.plan.days.push({ id, name: `Tag ${S.plan.days.length + 1}`, exercises: [] }); changed(); push('plantag', id); },
  tagweg(id) { openSheet('tagweg', id); },
  tagwirklichweg(id) { S.plan.days = S.plan.days.filter(x => x.id !== id); if (S.next === id) S.next = S.plan.days[0].id; closeSheet(true); pop(); changed(); toast('Tag gelöscht'); },
  planuebung: v => openSheet('planuebung', v),
  planhoch({ id, i }) { const l = day(id).exercises; [l[i - 1], l[i]] = [l[i], l[i - 1]]; changed(); },
  planneu(id) { actions.uebungwahl({ day: id }); },
  puweg({ id, i }) { closeSheet(); day(id).exercises.splice(i, 1); changed(); },
  pusets: edit((x, d) => { x.sets = lim(x.sets + d, 1, 12); }),
  pumin: edit((x, d) => { x.repsMin = lim(x.repsMin + d, 1, 50); x.repsMax = Math.max(x.repsMax, x.repsMin); }),
  pumax: edit((x, d) => { x.repsMax = lim(x.repsMax + d, 1, 50); x.repsMin = Math.min(x.repsMin, x.repsMax); }),
  purest: edit((x, d) => { x.rest = lim(x.rest + d * 15, 15, 600); }),
});
sheets.tagweg = { title: () => 'Tag löschen?', html: id => `<p>„${esc(day(id)?.name)}“ verschwindet aus dem Plan. Deine alten Trainings bleiben.</p>`, foot: id => `<div class="btns">${btn('Behalten', 'schliessen', undefined, 'klein')}${btn('Löschen', 'tagwirklichweg', id, 'klein acc')}</div>` };
Object.assign(inputs, {
  planname: v => { S.plan.name = v; changed(); },
  tagname: (v, el) => { day(el.dataset.d).name = v; changed(); },
  punote: v => { cur().note = v; changed(); },
});
