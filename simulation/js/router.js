// Bildschirme, Blätter und Eingaben. Ein Bildschirm liefert HTML, morph() gleicht nur Unterschiede ab.
import { icon, morph, move } from './ui.js';
import { save } from './store.js';

/** name -> (Wert, Element, Ereignis). Wird über data-a ausgelöst. */
export const actions = {};
/** name -> (Text, Element). Wird über data-i bei jeder Eingabe ausgelöst. */
export const inputs = {};
/** name -> { html(arg), mount?(el, arg), show?(el), hide?(el), after?(el, arg), keep? } */
export const views = {};
/** name -> { title(arg), html(arg), foot?(arg), after?(el, arg), closed?() } */
export const sheets = {};

const TABS = [['heute', 'Heute'], ['plan', 'Plan'], ['verlauf', 'Verlauf'], ['gym', 'Mein Gym']];
const $ = id => document.getElementById(id);
const screens = new Map(); // name -> { name, el, top }
const tops = new Map(); // Scrollstand verlassener Bildschirme
let stack = [{ name: 'heute' }], openSheets = [], active = null;
let runBar = () => '';
/** f liefert die Leiste über den Bereichen, solange ein Training läuft, sonst ''. */
export const watchRun = f => { runBar = f; };

export const here = () => stack.at(-1).name;
export const tab = () => stack[0].name;

// ---------------------------------------------------------------- Bildschirme
export function go(name) { closeAll(true); const same = stack.length === 1 && here() === name; stack = [{ name }]; render(same ? null : 'tab'); if (same) active.el.querySelector('.scroll')?.scrollTo({ top: 0, behavior: 'smooth' }); }
/** how = 'hoch' schiebt den Bildschirm von unten herein, zum Beispiel das Training. */
export function push(name, arg, how = 'push') { closeAll(true); stack.push({ name, arg }); render(how); }
export function pop() { if (openSheets.length) return closeSheet(); if (stack.length > 1) { stack.pop(); render('pop'); } }
export function replace(name, arg) { closeAll(true); stack[stack.length - 1] = { name, arg }; render('push'); }

export function render(how) {
  const { name, arg } = stack.at(-1), view = views[name];
  let s = screens.get(name);
  const created = !s;
  if (!s) {
    s = { el: document.createElement('section'), top: tops.get(name) || 0, name };
    s.el.className = 'screen v-' + name;
    $('stage').append(s.el);
    screens.set(name, s);
  }
  const changed = active !== s || how === 'push' || how === 'hoch';
  if (changed && active && active !== s) leave(active);
  active = s;
  s.el.hidden = false;
  morph(s.el, view.html(arg));
  if (created) view.mount?.(s.el, arg);
  if (changed) {
    const box = s.el.querySelector('.scroll');
    if (box) box.scrollTop = how === 'pop' || how === 'tab' ? s.top : 0;
    view.show?.(s.el, arg);
    if (how === 'push') move(s.el, [{ transform: 'translateX(28px)', opacity: 0 }, { transform: 'none', opacity: 1 }], 200);
    if (how === 'hoch') move(s.el, [{ transform: 'translateY(56px)', opacity: 0 }, { transform: 'none', opacity: 1 }], 240);
    if (how === 'pop') move(s.el, [{ transform: 'translateX(-28px)', opacity: 0 }, { transform: 'none', opacity: 1 }], 180);
    if (how === 'tab') move(s.el, [{ opacity: 0 }, { opacity: 1 }], 120);
  }
  view.after?.(s.el, arg);
  paintNav();
  for (const o of openSheets) paintSheet(o);
}
function leave(s) {
  s.top = s.el.querySelector('.scroll')?.scrollTop || 0;
  views[s.name].hide?.(s.el);
  if (views[s.name].keep) { s.el.hidden = true; return; }
  s.el.remove();
  screens.delete(s.name);
  tops.set(s.name, s.top);
}
/** Nach einer Änderung am Zustand: speichern und neu zeichnen. */
export function changed() { save(); render(); }

function paintNav() {
  const box = $('nav');
  box.hidden = stack.length > 1;
  morph(box, runBar() + TABS.map(([k, l]) => `<button data-a="tab" data-v="${k}" ${k === stack[0].name ? 'aria-current="page"' : ''}>${icon(k)}${l}</button>`).join(''));
}

// ---------------------------------------------------------------- Blätter von unten
let returnFocus = null;
export function openSheet(name, arg) {
  if (!openSheets.length) returnFocus = document.activeElement;
  const o = { name, arg, dim: document.createElement('div'), el: document.createElement('div') };
  o.dim.className = 'dim'; o.dim.dataset.a = 'schliessen';
  o.el.className = 'sheet b-' + name; o.el.tabIndex = -1;
  o.el.setAttribute('role', 'dialog'); o.el.setAttribute('aria-modal', 'true');
  $('sheets').append(o.dim, o.el);
  openSheets.push(o);
  paintSheet(o);
  sheets[name].mount?.(o.el, arg);
  setInert();
  o.el.focus({ preventScroll: true });
  move(o.dim, [{ opacity: 0 }, { opacity: 1 }], 160);
  move(o.el, [{ transform: 'translateY(100%)' }, { transform: 'none' }], 260);
}
function paintSheet(o) {
  const s = sheets[o.name], title = s.title(o.arg);
  o.el.setAttribute('aria-label', title.replace(/<[^>]*>/g, ''));
  morph(o.el, `<div class="kopf"><div class="f"><h2 class="t">${title}</h2>${s.sub ? `<p class="m s">${s.sub(o.arg)}</p>` : ''}</div><button class="ib" data-a="schliessen" aria-label="Schließen">${icon('x', 24, 3)}</button></div><div class="in">${s.html(o.arg)}</div>${s.foot ? `<div class="foot">${s.foot(o.arg)}</div>` : ''}`);
  s.after?.(o.el, o.arg);
}
export function closeSheet(instant) {
  const o = openSheets.pop();
  if (!o) return;
  sheets[o.name].closed?.(o.arg);
  setInert();
  if (instant === true) { o.dim.remove(); o.el.remove(); } else {
    o.el.inert = o.dim.inert = true; // schon beim Zufahren darf man darunter weitertippen
    o.dim.style.pointerEvents = 'none';
    move(o.dim, [{ opacity: 1 }, { opacity: 0 }], 150, { fill: 'both' });
    const a = move(o.el, [{ transform: o.el.style.transform || 'none' }, { transform: 'translateY(100%)' }], 170, { fill: 'both', easing: 'cubic-bezier(.4, 0, 1, 1)' });
    const end = () => { o.dim.remove(); o.el.remove(); };
    if (a) a.finished.then(end, end); else end();
  }
  if (!openSheets.length && returnFocus?.isConnected) returnFocus.focus({ preventScroll: true });
  else openSheets.at(-1)?.el.focus({ preventScroll: true });
}
export const closeAll = instant => { while (openSheets.length) closeSheet(instant); };
/** Ein Blatt gegen ein anderes tauschen. */
export function swapSheet(name, arg) { closeSheet(true); openSheet(name, arg); }
function setInert() {
  const n = openSheets.length;
  $('stage').inert = n > 0; $('nav').inert = n > 0;
  openSheets.forEach((o, i) => { o.el.inert = i < n - 1; });
}

// ---------------------------------------------------------------- Eingaben
const parse = v => { if (v === undefined) return undefined; if (/^-?\d+(\.\d+)?$/.test(v)) return +v; if (/^[[{]/.test(v)) { try { return JSON.parse(v); } catch { return v; } } return v; };
function fire(el, event) {
  const f = actions[el.dataset.a];
  if (f) f(parse(el.dataset.v), el, event);
}
let holdTimer, held = false;
export function listen() {
  Object.assign(actions, { tab: go, back: pop, schliessen: () => closeSheet() });
  document.addEventListener('click', e => {
    const el = e.target.closest?.('[data-a]');
    if (held) { held = false; return; }
    if (el && !el.disabled) fire(el, e);
  });
  document.addEventListener('input', e => { const el = e.target; if (el.dataset?.i) inputs[el.dataset.i]?.(el.value, el); });
  // Plus und Minus laufen weiter, solange man sie hält.
  document.addEventListener('pointerdown', e => {
    held = false;
    const el = e.target.closest?.('[data-hold]');
    if (!el || e.button) return;
    let wait = 380;
    const key = `${el.dataset.a}|${el.dataset.v}`;
    const again = () => { held = true; if (!el.isConnected || `${el.dataset.a}|${el.dataset.v}` !== key) return; fire(el, e); wait = Math.max(60, wait * 0.6); holdTimer = setTimeout(again, wait); };
    holdTimer = setTimeout(again, 420);
  });
  for (const t of ['pointerup', 'pointercancel', 'pointerleave', 'blur', 'contextmenu']) addEventListener(t, e => { clearTimeout(holdTimer); if (t === 'contextmenu' && e.target.closest?.('[data-hold]')) e.preventDefault(); if (t === 'pointerup' && held) setTimeout(() => { held = false; }, 0); });
  // Blatt am Kopf nach unten wegziehen
  let drag = null;
  document.addEventListener('pointerdown', e => { const o = openSheets.at(-1); if (o && e.target.closest?.('.sheet > .kopf') && !e.target.closest('button')) drag = { o, y: e.clientY, t: e.timeStamp, d: 0 }; });
  document.addEventListener('pointermove', e => { if (!drag) return; drag.d = Math.max(0, e.clientY - drag.y); drag.o.el.style.transform = `translateY(${drag.d}px)`; });
  for (const t of ['pointerup', 'pointercancel']) document.addEventListener(t, e => {
    if (!drag) return;
    const { o, d, t: t0 } = drag; drag = null;
    if (d > 110 || (d > 30 && d / (e.timeStamp - t0) > 0.6)) { closeSheet(); return; }
    o.el.style.transform = '';
    if (d) move(o.el, [{ transform: `translateY(${d}px)` }, { transform: 'none' }], 160);
  });
  document.addEventListener('keydown', e => {
    if (e.key === 'Escape') { if (document.fullscreenElement) return; pop(); }
    if (e.key === 'Enter' && e.target.dataset?.enter) { e.preventDefault(); const f = actions[e.target.dataset.enter]; f?.(parse(e.target.dataset.v), e.target, e); }
  });
}
export function startAt(name) { if (TABS.some(t => t[0] === name)) stack = [{ name }]; render(); }
