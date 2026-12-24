// Orte: in welchem Gym trainiert wird, die Auswahl dazu und die Karte aller besuchten Gyms.
import { S, save, ui } from '../store.js';
import { actions, changed, closeSheet, inputs, openSheet, render, sheets, views } from '../router.js';
import { relDay } from '../dates.js';
import { KNOWN, placeById, visited } from '../places.js';
import { act, back, btn, esc, icon, iconBtn, plural, toast } from '../ui.js';
import { gymView } from '../gymview.js';
import { createMap } from '../map.js';

/** Name des Gyms für das laufende Training, '' wenn keins bekannt ist. */
export const placeLabel = () => (S.run?.place ? placeById(S, S.run.place)?.name || '' : '');
/** Beim Start: Standort mit der Gym-Liste vergleichen. In der Simulation steht der Ort im Simulationsfeld. */
export function recognise() {
  if (!S.locate || !S.run) return;
  const at = S.sim.place;
  if (at === 'neu') { setTimeout(() => { if (S.run && !S.run.place) { ui.ortname = ''; openSheet('ortneu'); } }, 350); return; }
  S.run.place = at; save();
}
Object.assign(actions, {
  ortwahl: () => openSheet('ortwahl'),
  ortnehmen(id) { S.run.place = id; closeSheet(); changed(); },
  ortneu() { ui.ortname = ''; closeSheet(true); openSheet('ortneu'); },
  ortsichern() {
    const name = (ui.ortname || '').trim();
    if (!name) { toast('Gib dem Gym einen Namen'); return; }
    const id = 'ort' + Date.now(), n = S.places.length;
    S.places.push({ id, name, lat: 52.538 + (n % 3) * 0.011, lon: 13.441 - (n % 4) * 0.017 });
    if (S.sim.place === 'neu') S.sim.place = id;
    if (S.run) S.run.place = id;
    closeSheet(); changed(); toast(`${name} gemerkt`);
  },
  ortzeigen(id) { ui.ort = id; render(); map?.focus(id); },
  kartezoom: d => map?.zoom(d),
  kartealle() { ui.ort = null; render(); map?.fitAll(); },
});
inputs.ortname = v => { ui.ortname = v; };
sheets.ortwahl = {
  title: () => 'Wo trainierst du?', sub: () => (S.locate ? 'Von selbst erkannt. Stimmt es nicht, wähl das richtige.' : 'Die Erkennung ist aus, du kannst es selbst eintragen.'),
  html() {
    const seen = visited(S).map(v => v.place), list = [...new Map([...(S.run?.place ? [placeById(S, S.run.place)] : []), ...seen, ...S.places].filter(Boolean).map(p => [p.id, p])).values()];
    return `<div class="liste">${list.map(p => `<button class="li" style="min-height:58px" ${act('ortnehmen', p.id)}><span class="f z">${esc(p.name)}</span>${S.run?.place === p.id ? `<span class="akz">${icon('check', 26)}</span>` : ''}</button>`).join('')}<button class="li" style="min-height:58px" ${act('ortnehmen', null)}><span class="f z">Nicht festhalten</span>${S.run?.place ? '' : `<span class="akz">${icon('check', 26)}</span>`}</button></div>`;
  },
  foot: () => btn(icon('plus', 22) + 'Anderes Gym', 'ortneu', undefined, 'klein'),
};
sheets.ortneu = {
  title: () => 'Neues Gym', sub: () => 'Dieses Gym kennt die App noch nicht. Gib ihm einmal einen Namen, danach erkennt sie es.',
  html: () => `<label class="feld" style="margin-top:4px"><span class="s">Name</span><span class="inp cut"><input data-i="ortname" value="${esc(ui.ortname || '')}" placeholder="zum Beispiel Gym im Urlaub" maxlength="40" data-enter="ortsichern"></span></label>`,
  foot: () => `<div class="btns">${btn('Später', 'schliessen', undefined, 'klein')}${btn('Speichern', 'ortsichern', undefined, 'klein acc')}</div>`,
};

// ---------------------------------------------------------------- Karte
let map = null, face = null;
views.orte = {
  html() {
    const list = visited(S), here = S.workouts.findLast(w => w.place)?.place;
    if (!list.length) return `<div class="scroll">${back('Meine Gyms')}<p class="leerstelle">Sobald du mit „Ich bin im Gym“ trainierst, erscheint hier dein erstes Gym auf der Karte.</p></div>`;
    return `<div class="kartenkopf">${back('Meine Gyms')}</div><div class="karte-feld"><canvas id="karte" data-keep="1" tabindex="0" role="img" aria-label="Karte mit ${plural(list.length, 'Gym', 'Gyms')}"></canvas><div class="kz-tasten">${iconBtn('plus', 'Näher heran', 'kartezoom', 1, 'sq cut', 22)}${iconBtn('minus', 'Weiter weg', 'kartezoom', -1, 'sq cut', 22)}</div><span class="quelle">© OpenStreetMap-Mitwirkende, Overture Maps Foundation</span></div>
<div class="unten ortliste"><div class="zw"><span class="ab">${plural(list.length, 'Gym', 'Gyms')}</span><button class="klar s" ${act('kartealle')}>Alle zeigen</button></div><div class="liste">${list.map(v => `<button class="li ${ui.ort === v.place.id ? 'sel' : ''}" ${act('ortzeigen', v.place.id)}><span class="ortpin">${icon('pin', 24)}</span><span class="f"><span class="z" style="display:block">${esc(v.place.name)}</span><span class="m s" style="display:block">${v.place.id === here ? 'Zuletzt hier, ' : ''}${relDay(v.last, S.day)}</span></span><span class="n">${v.visits}<small>×</small></span></button>`).join('')}</div></div>`;
  },
  mount(el) {
    const canvas = el.querySelector('#karte');
    if (!canvas) return;
    const c = document.createElement('canvas'); c.width = 120; c.height = 170; c.style.cssText = 'position:absolute;left:0;top:0;opacity:0;pointer-events:none;width:60px;height:85px'; el.append(c);
    try { face = gymView.drawFigurePreview(c, S.figure, { exercise: null }); } catch { face = null; }
    map = createMap(canvas, { pins: () => visited(S).map(v => ({ ...v.place, visits: v.visits })), here: () => S.run?.place || S.workouts.findLast(w => w.place)?.place, selected: () => ui.ort, face: c, onTap: id => { ui.ort = id; render(); } });
  },
  hide() { map?.destroy(); map = null; try { face?.destroy(); } catch { /* egal */ } face = null; ui.ort = null; },
  after: () => map?.draw(),
};
