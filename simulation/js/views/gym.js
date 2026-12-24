// Mein Gym: Ansicht, Umbauen, Sparziel und der Laden mit Renovieren, Geräten, Musik, Fläche, Wänden und Boden.
import { S, ui } from '../store.js';
import { actions, changed, closeSheet, openSheet, render, sheets, views } from '../router.js';
import { balance, BASIC, itemById, itemName, ITEMS, renovation, RENOVATIONS, resale, RULES, upgradePrice } from '../rules.js';
import { exercise } from '../catalog.js';
import { act, btn, chips, esc, icon, move, n0, plural, toast } from '../ui.js';
import { color } from '../theme.js';
import { celebrate } from './erfolge.js';
import { findPlace, floorSize, growRoom, gymView, isFree, placeAll, whyNot } from '../gymview.js';

let view = null, broken = false, station = null;
const G = () => S.gym;
const owned = id => G().items.find(o => o.id === id);
const st = () => (ui.gym ||= { build: false, sel: null, tab: 'reno' });
const snapshot = () => ({ items: G().items.map(o => ({ ...o, cell: o.cell && { ...o.cell } })), floorLevel: G().floorLevel, wallId: G().wallId, floorId: G().floorId, renovated: [...G().renovated] });
const done = id => G().renovated.includes(id);
const speaker = () => G().items.find(o => o.item === 'musikanlage');
/** Läuft auf dem Handy Musik? Die echte App fragt Android, hier schaltet das Simulationsfeld. */
const playing = () => S.music && S.sim.playing;
/** Beispielgeräte haben anfangs keinen Platz: beim Start alle aufstellen. */
export function settleGym() { if (G().items.length && G().items.every(o => !o.cell)) placeAll(G()); }
/** Übergibt Zustand, Farben und laufende Übung an die Ansicht. */
export function syncGym() {
  if (!view) return;
  safe(() => {
    view.setStyle(S.gymStyle); view.setAccent(color('accentLine')); view.setLook(S.figure); view.setState(snapshot());
    const e = S.run?.entries[S.run.i];
    view.setTraining(S.run ? { exerciseId: e?.ex || null, nameDe: e ? exercise(e.ex).nameDe : null, equipment: e ? exercise(e.ex).equipment : null } : null);
    view.setMusic?.({ playing: playing(), bpm: 118 });
    view.setMode(st().build ? 'build' : 'view'); view.select(st().build ? st().sel : null);
  });
}
function safe(f) { try { return f(); } catch (e) { if (!broken) { broken = true; console.warn('Gym-Ansicht:', e); } return null; } }
const coin = (n, size = 22) => `<span class="preis">${icon('coin', size)}${n0(n)}</span>`;

/** Sparziel: ein Gerät oder eine Renovierung ('reno:licht'). */
const goalOf = id => (id?.startsWith('reno:') ? renovation(id.slice(5)) : id ? itemById(id) : null);
function goalLine() {
  const g = goalOf(G().goal), next = g || RENOVATIONS.find(r => !done(r.id));
  if (!next) return '';
  const have = balance(S), left = next.price - have;
  return `<button class="sparziel" ${act('laden', g && !G().goal.startsWith('reno:') ? 'geraete' : 'reno')}><span class="zw"><span class="z">${g ? '' : 'Als Nächstes: '}${next.nameDe}</span><span class="m s">${left > 0 ? `noch ${n0(left)} Coins, ${plural(Math.ceil(left / RULES.visitCoins), 'Besuch', 'Besuche')}` : `${n0(next.price)} Coins, reicht`}</span></span><span class="bar" style="display:block;margin:6px 0 0"><i style="transform:scaleX(${Math.min(1, have / next.price)})"></i></span></button>`;
}
function buildBar() {
  const o = owned(st().sel);
  const list = `<div class="streifen">${[...G().items].sort((a, b) => !!a.cell - !!b.cell).map(i => `<button class="cut ${o?.id === i.id ? 'sel' : ''}" data-key="g${i.id}" ${act('geraetwaehlen', i.id)} aria-pressed="${o?.id === i.id}">${itemName(i.item, i.level)}<small>${i.cell ? `Stufe ${i.level}` : 'im Lager'}</small></button>`).join('')}</div>`;
  if (!o) return `${list}<p class="m s" style="margin:0 0 10px">Tipp ein Gerät an und zieh es an seinen Platz.</p>${btn('Fertig', 'baufertig', undefined, 'klein acc')}`;
  const it = itemById(o.item), up = it.upgradable && o.level < it.max ? upgradePrice(it, o.level + 1) : 0;
  return `${list}<div class="btns" style="grid-template-columns:1fr 1fr">${o.cell ? btn(icon('turn', 22) + 'Drehen', 'drehen', undefined, 'klein') : btn('Aufstellen', 'aufstellen', o.id, 'klein acc')}${up ? btn(`Stufe ${o.level + 1} ${coin(up)}`, 'ausbauen', o.id, 'klein') : btn(it.upgradable ? 'Voll ausgebaut' : 'Ohne Stufen', 'nichts', undefined, 'klein', 'disabled')}${btn('Verkaufen', 'verkaufen', o.id, 'klein')}${btn('Fertig', 'baufertig', undefined, o.cell ? 'klein acc' : 'klein')}</div>`;
}
views.gym = {
  keep: true,
  html() {
    const u = st(), n = G().items.filter(o => !o.cell).length, fixed = BASIC.filter(r => done(r.id)).length, box = speaker();
    const state = u.build ? 'Umbauen' : S.run ? `<span id="station">${station ? `Trainiert: ${esc(station)}` : 'Dein Männchen trainiert'}</span>` : S.gymStyle === 'CLEAN' ? 'Modern umgebaut' : fixed === BASIC.length ? 'Fertig renoviert' : `${fixed} von ${BASIC.length} Arbeiten renoviert`;
    return `<div class="gymkopf"><div><h1 class="t">Mein Gym</h1><p class="m s">${state}</p></div><button class="coins" ${act('coins')} aria-label="${n0(balance(S))} Coins, Verlauf zeigen">${icon('coin', 26)}<span id="stand">${n0(balance(S))}</span></button></div>
<div class="gymbild"><canvas id="gymcanvas" tabindex="0" role="img" aria-label="Dein Gym mit ${plural(G().items.length, 'Gerät', 'Geräten')}" data-keep="1"></canvas>${playing() && !u.build ? `<button class="musik" ${act('laden', 'musik')}>${icon('note', 18)}${box ? `${itemName('musikanlage', box.level)} ${box.level === 3 ? 'spielen' : 'spielt'} mit` : 'Musik läuft, aber hier steht noch keine Box'}</button>` : ''}</div>
<div class="unten">${u.build ? buildBar() : `${goalLine()}<div class="btns">${btn('Laden', 'laden', undefined, 'acc')}${btn('Umbauen', 'umbauen')}</div>${n ? `<p class="m s" style="margin-top:8px">${plural(n, 'Gerät steht', 'Geräte stehen')} im Lager.</p>` : ''}`}</div>`;
  },
  mount(el) {
    const canvas = el.querySelector('#gymcanvas');
    // Der Raum entsteht erst nach dem ersten Bild des Bereichs: der Tipp auf „Mein Gym“ reagiert sofort, der Raum blendet kurz danach ein.
    requestAnimationFrame(() => setTimeout(() => {
      view = safe(() => gymView.createGymView(canvas, { onEvent })); syncGym();
      if (el.hidden) safe(() => view?.pause());
      requestAnimationFrame(() => canvas.classList.add('da'));
    }));
    new ResizeObserver(() => { if (!el.hidden) safe(() => view?.resize()); }).observe(canvas);
    canvas.addEventListener('keydown', e => { // Umbauen mit den Pfeiltasten
      const d = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key], o = owned(st().sel);
      if (!st().build || !o?.cell) return;
      if (e.key === 'r') return actions.drehen();
      if (!d) return;
      e.preventDefault(); onEvent({ type: 'move', id: o.id, cell: { x: o.cell.x + d[0], y: o.cell.y + d[1] }, rotation: o.rotation });
    });
  },
  show() { safe(() => view?.resume()); },
  hide() { safe(() => view?.pause()); },
  after: syncGym,
};
function onEvent(e) {
  const u = st();
  if (e.type === 'select') { if (u.build && u.sel !== e.id) { u.sel = e.id; render(); } }
  if (e.type === 'move') { const o = owned(e.id); if (!o) return; if (isFree(G(), o.item, e.cell, e.rotation, o.id)) { o.cell = { ...e.cell }; o.rotation = e.rotation; changed(); } else { toast(whyNot(G(), o.item, e.cell, e.rotation, o.id)); syncGym(); } }
  if (e.type === 'tapItem' && !u.build) { const o = owned(e.id); if (o && !S.run) toast(`${itemName(o.item, o.level)}${itemById(o.item).upgradable ? `, Stufe ${o.level}` : ''}`); }
  if (e.type === 'stationChanged') { station = e.nameDe; const t = document.getElementById('station'); if (t) t.textContent = `Trainiert: ${station}`; }
}
const day = () => S.day;
function pay(key, amount, text) { S.coins.push({ key, amount: -amount, reason: 'KAUF', text, date: day() }); setTimeout(celebrate, 900); }
function enough(price) { const miss = price - balance(S); if (miss > 0) { toast(`Dir fehlen noch ${n0(miss)} Coins`); return false; } return true; }
function bump() { move(document.getElementById('stand'), [{ transform: 'scale(1.25)' }, { transform: 'none' }], 260); }
Object.assign(actions, {
  nichts() {},
  umbauen() { st().build = true; st().sel = G().items.find(o => !o.cell)?.id || null; render(); },
  baufertig() { st().build = false; st().sel = null; render(); },
  geraetwaehlen(id) { st().sel = id; render(); },
  drehen() {
    if (owned(st().sel)?.cell && safe(() => view.rotateSelected()) === false) toast('Zum Drehen ist hier kein Platz');
  },
  aufstellen(id) { const o = owned(id), p = findPlace(G(), o.item); if (!p) { toast('Kein Platz mehr. Mehr Fläche gibt es im Laden.'); return; } Object.assign(o, p); changed(); },
  ausbauen(id) { const o = owned(id), it = itemById(o.item), p = upgradePrice(it, o.level + 1); if (!enough(p)) return; o.level++; pay(`stufe:${id}:${o.level}:${S.coins.length}`, p, `${it.nameDe} auf Stufe ${o.level}`); changed(); bump(); toast(it.stages ? `Jetzt steht hier: ${itemName(o.item, o.level)}` : `${it.nameDe} ist jetzt auf Stufe ${o.level}`); },
  verkaufen(id) { openSheet('verkauf', id); },
  verkauft(id) { const o = owned(id), it = itemById(o.item); S.coins.push({ key: `verkauf:${id}`, amount: resale(o), reason: 'VERKAUF', text: `${it.nameDe} verkauft`, date: day() }); G().items = G().items.filter(x => x.id !== id); st().sel = null; closeSheet(); changed(); bump(); },
  laden(tab) { if (tab) st().tab = tab; openSheet('laden'); },
  ladentab(t) { st().tab = t; render(); },
  kaufen(item) {
    const it = itemById(item); if (!enough(it.price)) return;
    const o = { id: G().nextId++, item, level: 1, cell: null, rotation: 0 };
    Object.assign(o, findPlace(G(), item) || {}); G().items.push(o); pay('kauf:' + o.id, it.price, it.nameDe);
    if (G().goal === item) G().goal = null;
    st().build = true; st().sel = o.id; closeSheet(); changed(); bump();
    toast(o.cell ? `${itemName(item, 1)} steht. Zieh es, wohin du willst.` : 'Kein Platz, es steht im Lager');
  },
  sparziel(item) { G().goal = G().goal === item ? null : item; changed(); },
  renovieren(id) {
    const r = renovation(id); if (done(id) || !enough(r.price)) return;
    G().renovated.push(id); if (G().goal === 'reno:' + id) G().goal = null;
    if (id === 'clean') S.gymStyle = 'CLEAN';
    pay('reno:' + id, r.price, r.nameDe); closeSheet(); changed(); bump(); toast(`${r.nameDe}: erledigt`);
  },
  flaechekaufen() { const l = G().floorLevel, p = RULES.floorPrices[l]; if (p === undefined || !enough(p)) return; growRoom(G(), l + 1); pay('flaeche:' + (l + 1), p, 'Mehr Fläche'); closeSheet(); changed(); bump(); toast('Dein Gym ist größer geworden'); },
  dekor({ art, id }) {
    const list = art === 'wand' ? gymView.WALLS : gymView.FLOORINGS, x = list.find(i => i.id === id), key = `${art}:${id}`, prop = art === 'wand' ? 'wallId' : 'floorId';
    if (x.price && !G().owned.includes(key)) { if (!enough(x.price)) return; G().owned.push(key); pay(key, x.price, x.nameDe); }
    G()[prop] = id; changed(); bump();
  },
  coins: () => openSheet('coins'),
});

const buyBtn = (price, a, v, label) => btn(coin(price, 20), a, v, 'klein', `style="width:auto;min-width:104px" aria-label="${esc(label)} für ${price} Coins kaufen"`);
const swatch = x => { const c = (S.gymStyle === 'CLEAN' && x.colorsClean) || x.colors || [x.color, x.color2, x.preview].flat().filter(Boolean); return `<span class="farbe" aria-hidden="true">${(c.length ? c : ['#555']).slice(0, 3).map(h => `<i style="background:${esc(typeof h === 'string' ? h : '#555')}"></i>`).join('')}</span>`; };
const target = (id, name) => { const on = G().goal === id; return `<button class="ib ${on ? 'akz' : 'm'}" ${act('sparziel', id)} aria-pressed="${on}" aria-label="${name} als Sparziel">${icon('target', 24)}</button>`; };
const line = (name, sub, right) => `<div class="li"><span class="f"><span class="z" style="display:block">${name}</span>${sub ? `<span class="m s" style="display:block">${sub}</span>` : ''}</span>${right}</div>`;
const have = `<span class="habe">${icon('check', 20)}Erledigt</span>`;
const job = r => line(r.nameDe, r.text, done(r.id) ? have : buyBtn(r.price, 'renovieren', r.id, r.nameDe));
const TABS = [['reno', 'Renovieren'], ['geraete', 'Geräte'], ['musik', 'Musik'], ['flaeche', 'Fläche'], ['wand', 'Wände'], ['boden', 'Boden']];
const PAGES = {
  reno: () => `<p class="m s" style="margin:4px 0 10px">Dein Gym fängt als räudiger Keller an. Jede Arbeit macht ein Stück davon ordentlich.</p><div class="liste">${[...RENOVATIONS].sort((a, b) => done(a.id) - done(b.id)).map(job).join('')}</div>`,
  geraete: () => `<div class="liste">${ITEMS.filter(i => i.id !== 'musikanlage').map(i => { const n = G().items.filter(o => o.item === i.id).length; return line(i.nameDe, G().goal === i.id ? 'Dein Sparziel' : n ? `${n} vorhanden` : i.upgradable ? 'Ausbaubar bis Stufe 3' : 'Zum Hinstellen', target(i.id, i.nameDe) + buyBtn(i.price, 'kaufen', i.id, i.nameDe)); }).join('')}</div>`,
  musik() {
    const it = itemById('musikanlage'), o = speaker(), l = o?.level || 0;
    return `<p class="m s" style="margin:4px 0 10px">Hörst du beim Training Musik, zum Beispiel über Spotify, spielt die Anlage im Gym sichtbar mit.</p><div class="liste">${it.stages.map((n, i) => line(n, i + 1 === l ? 'Steht in deinem Gym' : '', i < l ? have.replace('Erledigt', i + 1 === l ? 'Aufgebaut' : 'Ersetzt') : i === l ? buyBtn(i ? it.steps[i - 1] : it.price, i ? 'ausbauen' : 'kaufen', i ? o.id : 'musikanlage', n) : `<span class="m s preis">${coin(it.steps[i - 1], 18)}</span>`)).join('')}</div>`;
  },
  flaeche() { const l = G().floorLevel, p = RULES.floorPrices[l], [w, d] = floorSize(l), nx = p !== undefined && floorSize(l + 1); return `<div style="padding:8px 0 4px"><p class="n">${w} × ${d} Felder</p><p class="m">Deine Fläche jetzt, Stufe ${l} von 5</p></div>${nx ? `<div class="liste" style="margin-top:10px">${line(`${nx[0]} × ${nx[1]} Felder`, `Stufe ${l + 1}`, buyBtn(p, 'flaechekaufen', undefined, 'Mehr Fläche'))}</div>` : '<p class="m">Größer geht es nicht.</p>'}`; },
  wand: () => decor('wand'), boden: () => decor('boden'),
};
function decor(art) {
  const cur = art === 'wand' ? G().wallId : G().floorId, need = art === 'wand' ? 'waende' : 'boden';
  if (!done(need)) return `<p class="m s" style="margin:4px 0 10px">${art === 'wand' ? 'Die alten Wände bröckeln noch.' : 'Der alte Boden ist noch voller Löcher.'} Erst renovieren, dann aussuchen.</p><div class="liste">${job(renovation(need))}</div>`;
  return `<div class="liste">${(art === 'wand' ? gymView.WALLS : gymView.FLOORINGS).map(x => { const own = !x.price || G().owned.includes(`${art}:${x.id}`); return `<div class="li">${swatch(x)}<span class="f z">${esc(x.nameDe)}</span>${cur === x.id ? '<span class="s akz">Benutzt</span>' : own ? btn('Nehmen', 'dekor', { art, id: x.id }, 'klein', 'style="width:auto"') : buyBtn(x.price, 'dekor', { art, id: x.id }, x.nameDe)}</div>`; }).join('')}</div>`;
}
sheets.laden = { title: () => 'Laden', sub: () => `Du hast ${n0(balance(S))} Coins`, html: () => `<div class="ladentabs">${chips(TABS, st().tab, 'ladentab')}</div>${PAGES[st().tab]()}` };
sheets.verkauf = { title: () => 'Verkaufen?', html: id => `<p>Du bekommst die vollen ${n0(resale(owned(id)))} Coins für ${itemName(owned(id).item, owned(id).level)} zurück${owned(id).level > 1 ? ', auch für die Ausbaustufen' : ''}.</p>`, foot: id => `<div class="btns">${btn('Behalten', 'schliessen', undefined, 'klein')}${btn('Verkaufen', 'verkauft', id, 'klein acc')}</div>` };
sheets.coins = { title: () => 'Coins', sub: () => `${n0(balance(S))} auf dem Konto`, html: () => `<div class="liste">${S.coins.slice(-40).reverse().map(c => `<div class="li" style="min-height:56px"><span class="f"><span class="z" style="display:block">${esc(c.text)}</span><span class="m s" style="display:block">${+c.date.slice(8)}.${+c.date.slice(5, 7)}.</span></span><span class="n ${c.amount < 0 ? 'm' : ''}">${c.amount > 0 ? '+' : '−'}${n0(Math.abs(c.amount))}</span></div>`).join('')}</div>` };
