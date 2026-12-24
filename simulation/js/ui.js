// Kleine Helfer für die Anzeige: Texte, Zeichen, Bausteine, Blätter und Bewegung.
import { calm } from './theme.js';

export const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
const nf = d => new Intl.NumberFormat('de-DE', { maximumFractionDigits: d });
const whole = nf(0), one = nf(1), two = nf(2);
export const n0 = v => whole.format(v);
export const n1 = v => one.format(v);
export const kg = v => two.format(v);
export const plural = (n, single, many) => `${n0(n)} ${n === 1 ? single : many}`;
export const clock = sec => { const s = Math.max(0, Math.ceil(sec)); return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`; };

// ---------------------------------------------------------------- Zeichen
const gear = (() => {
  const p = [];
  for (let i = 0; i < 8; i++) for (const [w, r] of [[-0.26, 7], [-0.19, 9.9], [0.19, 9.9], [0.26, 7]]) {
    const a = i / 8 * Math.PI * 2 + w;
    p.push(`${(12 + Math.cos(a) * r).toFixed(2)} ${(12 + Math.sin(a) * r).toFixed(2)}`);
  }
  return `<path d="M${p.join('L')}Z"/><circle cx="12" cy="12" r="2.9"/>`;
})();
const PATHS = {
  training: '<path stroke="none" fill="currentColor" d="M6 4.500h3.600v15H6zM14.400 4.500H18v15h-3.600zM2.300 8h2.600v8H2.300zM19.100 8h2.600v8h-2.600zM9.600 10.800h4.800v2.400H9.600z"/>',
  uebungen: '<path d="M9 6.200h12M9 12h12M9 17.800h12"/><path stroke="none" fill="currentColor" d="M3 4.700h3v3H3zM3 10.500h3v3H3zM3 16.300h3v3H3z"/>',
  verlauf: '<path d="M4 3.500V20h17"/><path d="m7.500 15.500 4-4.500 3.200 2.800L20 7"/>',
  plan: '<rect x="4" y="5" width="16" height="15" rx="2"/><path d="M4 9.800h16M8.500 2.800v4M15.500 2.800v4M8 13.800h3M8 16.800h6"/>',
  heute: '<path stroke="none" fill="currentColor" d="M6 4.500h3.600v15H6zM14.400 4.500H18v15h-3.600zM2.300 8h2.600v8H2.300zM19.100 8h2.600v8h-2.600zM9.600 10.800h4.800v2.400H9.600z"/>', gym: '<path d="M4 10 12 4l8 6v10H4zM9.500 20v-6h5v6"/>',
  left: '<path d="m14.500 5.500-6.500 6.500 6.500 6.500"/>', right: '<path d="m9.500 5.500 6.500 6.500-6.500 6.500"/>', down: '<path d="m6 9 6 6 6-6"/>', up: '<path d="m6 15 6-6 6 6"/>',
  check: '<path d="m4.500 12.500 5 5L20 6.500"/>', plus: '<path d="M12 4.500v15M4.500 12h15"/>', minus: '<path d="M4.500 12h15"/>', x: '<path d="m6 6 12 12M18 6 6 18"/>',
  search: '<circle cx="10.500" cy="10.500" r="6"/><path d="m15 15 6 6"/>', gear,
  pen: '<path d="M4 20l1-4.500L16 4.500 19.500 8 8.500 19zM13.500 7l3.500 3.500"/>', swap: '<path d="M4 8.500h14M14 4l4.500 4.500L14 13M20 15.500H6M10 11l-4.500 4.500L10 20"/>',
  trash: '<path d="M4.500 7h15M9 7V4h6v3M6.500 7l1 13h9l1-13M10.500 11v5.500M13.500 11v5.500"/>', coin: '<circle cx="12" cy="12" r="8.500"/><circle cx="12" cy="12" r="3.200"/>',
  more: '<path stroke="none" fill="currentColor" d="M5 10.200a1.800 1.800 0 1 0 0 3.600 1.800 1.800 0 0 0 0-3.600zM12 10.200a1.800 1.800 0 1 0 0 3.600 1.800 1.800 0 0 0 0-3.600zM19 10.200a1.800 1.800 0 1 0 0 3.600 1.800 1.800 0 0 0 0-3.600z"/>',
  pin: '<path d="M12 21c4.500-5 7-8.300 7-11.300A7 7 0 0 0 5 9.700C5 12.700 7.500 16 12 21z"/><circle cx="12" cy="9.700" r="2.500"/>', note: '<path d="M9 18V5.500l10-2V16"/><circle cx="6.500" cy="18" r="2.500"/><circle cx="16.500" cy="16" r="2.500"/>',
  medal: '<circle cx="12" cy="14.500" r="5.500"/><path d="M8.700 9.800 6 3h12l-2.700 6.800M12 12.500v4"/>', heart: '<path d="M12 20C6.500 15.800 3.500 12.800 3.500 9.200A4.700 4.700 0 0 1 12 6.500a4.700 4.700 0 0 1 8.500 2.700c0 3.600-3 6.600-8.500 10.800z"/>', hammer: '<path d="M13.500 9.500 5 18l2.500 2.500L16 12M11 6l4-3 6.500 6.500-3 2.500-2-1.500-2 .500-3-3z"/>',
  list: '<path d="M4 6h16M4 12h16M4 18h16"/>', turn: '<path d="M19 12a7 7 0 1 1-2.200-5.100M17.500 2.800v4.600H13"/>', box: '<path d="M4 8l8-4 8 4v8.500l-8 4-8-4zM4 8l8 4 8-4M12 12v8.500"/>',
  target: '<circle cx="12" cy="12" r="8.500"/><circle cx="12" cy="12" r="4"/><path d="M12 1.500v4M12 18.500v4M1.500 12h4M18.500 12h4"/>', brush: '<path d="M4 4h13v6H4zM17 7h3v6h-8v3M10 16h4v5h-4z"/>',
  area: '<path d="M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5"/>',
};
/** Alle Zeichen gleich fein. Andere Strichstärken setzt nur css/base.css (.chk, .done, .sq, .ib, .nav). */
export const icon = (name, size = 24) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.25" aria-hidden="true">${PATHS[name]}</svg>`;

// ---------------------------------------------------------------- Bausteine
/** data-a ist die Aktion, data-v ihr Wert. */
export const act = (a, v) => `data-a="${a}"${v === undefined ? '' : ` data-v="${esc(typeof v === 'object' ? JSON.stringify(v) : v)}"`}`;
export const btn = (label, a, v, cls = '', extra = '') => `<button class="btn cut ${cls}" ${act(a, v)} ${extra}>${label}</button>`;
export const iconBtn = (name, label, a, v, cls = 'ib', size = 24) => `<button class="${cls}" ${act(a, v)} aria-label="${esc(label)}">${icon(name, size)}</button>`;
export const check = (on, label, a, v, extra = '') => `<button class="chk cut ${on ? 'acc' : 'leer'}" role="checkbox" aria-checked="${!!on}" aria-label="${esc(label)}" ${act(a, v)} ${extra}>${icon('check', 28)}</button>`;
export const segment = (options, value, a) => `<div class="sg cut leer">${options.map(([v, l]) => `<button aria-pressed="${v === value}" ${act(a, v)}>${l}</button>`).join('')}</div>`;
export const toggle = (on, label, a, v) => `<button class="tg" role="switch" aria-checked="${!!on}" aria-label="${esc(label)}" ${act(a, v)}><i class="cut"><u></u></i></button>`;
export const chips = (options, value, a) => `<div class="chips">${options.map(([v, l]) => `<button aria-pressed="${v === value}" ${act(a, v)}><span class="cut ${v === value ? 'acc' : ''}">${l}</span></button>`).join('')}</div>`;
export const stepper = (value, a, label, cls = '') => `<div class="stp">${iconBtn('minus', `${label} weniger`, a, -1, 'sq cut', 26)}<b class="${cls}">${value}</b>${iconBtn('plus', `${label} mehr`, a, 1, 'sq cut', 26)}</div>`;
export const row = (title, sub, right = '', a, v) => {
  const inner = `<span class="f"><span class="z" style="display:block">${title}</span>${sub ? `<span class="m s" style="display:block">${sub}</span>` : ''}</span>${right}`;
  return a ? `<button class="li" ${act(a, v)}>${inner}<span class="pf">${icon('right', 24)}</span></button>` : `<div class="li">${inner}</div>`;
};
export const back = title => `<div class="kopf sub">${iconBtn('left', 'Zurück', 'back', undefined, 'ib', 26)}<h1 class="t">${title}</h1></div>`;

// ---------------------------------------------------------------- DOM abgleichen, ohne Fokus, Scrollen oder Animationen zu verlieren
export function morph(parent, html) {
  const t = document.createElement('template');
  t.innerHTML = html;
  sync(parent, t.content);
}
const keyOf = n => (n.nodeType === 1 ? n.getAttribute('data-key') : null);
function sync(a, b) {
  let cur = a.firstChild;
  const keyed = new Map();
  for (let n = cur; n; n = n.nextSibling) { const k = keyOf(n); if (k) keyed.set(k, n); }
  for (let want = b.firstChild; want;) {
    const next = want.nextSibling, k = keyOf(want);
    let have = k ? keyed.get(k) : cur;
    if (have && !k && keyOf(have)) { let n = have; while (n && keyOf(n)) n = n.nextSibling; have = n; }
    if (have && have.nodeType === want.nodeType && have.nodeName === want.nodeName) {
      if (have !== cur) a.insertBefore(have, cur); else cur = cur.nextSibling;
      patch(have, want);
    } else a.insertBefore(want, cur);
    want = next;
  }
  while (cur) { const n = cur.nextSibling; cur.remove(); cur = n; }
}
function patch(have, want) {
  if (have.nodeType !== 1) { if (have.data !== want.data) have.data = want.data; return; }
  if (have.hasAttribute('data-keep') && want.hasAttribute('data-keep')) return;
  for (const { name, value } of want.attributes) if (have.getAttribute(name) !== value) have.setAttribute(name, value);
  for (const { name } of [...have.attributes]) if (!want.hasAttribute(name)) have.removeAttribute(name);
  if (have.nodeName === 'INPUT') { if (document.activeElement !== have && have.value !== want.getAttribute('value')) have.value = want.getAttribute('value') ?? ''; return; }
  if (have.nodeName === 'TEXTAREA') { if (document.activeElement !== have) have.value = want.value; return; }
  sync(have, want);
}

// ---------------------------------------------------------------- Bewegung, nur transform und opacity
export const EASE = 'cubic-bezier(0.2, 0, 0, 1)';
export function move(el, frames, ms, opts = {}) {
  if (!el || calm()) return null;
  return el.animate(frames, { duration: ms, easing: EASE, fill: 'backwards', ...opts });
}
/** Satz abgehakt: die Platte schlägt auf, der Haken zeichnet sich. */
export function slam(el) {
  if (!el) return;
  try { navigator.vibrate?.(18); } catch { /* gibt es nicht überall */ }
  move(el, [{ transform: 'scale(1.22)' }, { transform: 'scale(.95)', offset: 0.55 }, { transform: 'scale(1)' }], 230);
  const path = el.querySelector('svg path');
  if (path && !calm()) {
    const len = path.getTotalLength();
    path.animate([{ strokeDasharray: len, strokeDashoffset: len }, { strokeDasharray: len, strokeDashoffset: 0 }], { duration: 170, delay: 50, fill: 'backwards', easing: 'ease-out' });
  }
}

let toastTimer;
export function toast(text) {
  const box = document.getElementById('toast');
  clearTimeout(toastTimer);
  box.innerHTML = `<div>${esc(text)}</div>`;
  move(box.firstChild, [{ transform: 'translateY(16px)', opacity: 0 }, { transform: 'none', opacity: 1 }], 180);
  toastTimer = setTimeout(() => { box.textContent = ''; }, 2600);
}
