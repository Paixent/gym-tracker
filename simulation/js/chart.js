// Liniengraph mit Kranktagen und Ablesen per Finger. Breite 350, skaliert mit.
import { addDays, addMonths, daysBetween, fmtMonthShort, monthStart } from './dates.js';
import { n0, n1 } from './ui.js';
const W = 350, L = 36, R = 12, T = 26, B = 26;
const nice = x => { const p = 10 ** Math.floor(Math.log10(x)), f = x / p; return (f <= 1 ? 1 : f <= 2 ? 2 : f <= 2.5 ? 2.5 : f <= 5 ? 5 : 10) * p; };

export function layout({ pts, from, to, h }) {
  const span = Math.max(1, daysBetween(from, to)), lo = Math.min(...pts.map(p => p.v)), hi = Math.max(...pts.map(p => p.v));
  const step = nice(Math.max((hi - lo) / 2.6, hi * 0.01, 0.5)), min = Math.floor(lo / step) * step, max = Math.max(min + step, Math.ceil(hi / step) * step);
  return { X: d => L + daysBetween(from, d) / span * (W - L - R), Y: v => T + (max - v) / (max - min) * (h - T - B), min, max, step };
}
export function chart({ pts, sick, from, to, unit, h = 226, id }) {
  const { X, Y, min, max, step } = layout({ pts, from, to, h });
  let g = `<text x="0" y="12">${unit}</text>`;
  for (const p of sick) { if (p.to < from || p.from > to) continue; const a = X(p.from < from ? from : p.from), b = Math.max(a + 4, X(addDays(p.to, 1))); g += `<rect x="${a.toFixed(1)}" y="${T - 6}" width="${(b - a).toFixed(1)}" height="${h - T - B + 6}" fill="url(#k-${id})"/><text x="${((a + b) / 2).toFixed(1)}" y="12" text-anchor="middle">krank</text>`; }
  for (let v = min; v <= max + 1e-6; v += step) g += `<path d="M${L} ${Y(v).toFixed(1)}H${W}" stroke="var(--line)" stroke-width="${v === min ? 2 : 1}"/><text x="${L - 8}" y="${(Y(v) + 4.5).toFixed(1)}" text-anchor="end">${v >= 1000 ? n1(v / 1000) + 't' : n1(v)}</text>`;
  const months = [];
  for (let m = monthStart(from); m <= to; m = addMonths(m, 1)) months.push(m);
  const every = Math.ceil(months.length / 7);
  months.forEach((m, i) => { if (i % every) return; const a = m < from ? from : m, n = addMonths(m, 1), b = n > to ? to : n, x = (X(a) + X(b)) / 2; if (months.length > 1 && X(b) - X(a) < 22) return; g += `<text x="${x.toFixed(1)}" y="${h - 4}" text-anchor="middle">${fmtMonthShort(m)}</text>`; });
  const d = pts.map((p, i) => (i ? 'L' : 'M') + X(p.date).toFixed(1) + ' ' + Y(p.v).toFixed(1)).join('');
  const e = pts.at(-1);
  g += `<path class="linie" d="${d}" fill="none" stroke="var(--accent-line)" stroke-width="3" stroke-linejoin="miter"/>`;
  g += `<path id="${id}-stab" d="M0 ${T - 6}V${h - B}" stroke="var(--text)" stroke-width="1.500" visibility="hidden"/><g id="${id}-punkt" transform="translate(${X(e.date).toFixed(1)} ${Y(e.v).toFixed(1)})"><circle r="9.500" fill="var(--bg)"/><circle r="7.500" fill="var(--accent-line)"/><circle r="2.500" fill="var(--bg)"/></g>`;
  return `<svg class="ch" id="${id}" viewBox="0 0 ${W} ${h}" role="img" aria-label="Verlauf von ${n0(pts[0].v)} auf ${n0(e.v)} ${unit}"><defs><pattern id="k-${id}" width="5" height="5" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><path d="M0 0V5" stroke="var(--sick)" stroke-width="3" opacity=".7"/></pattern></defs>${g}</svg>`;
}
/** Finger oder Maus über dem Graphen: nächster Punkt wird markiert, show(punkt) meldet ihn. show(null) beim Loslassen. */
export function readout(svg, opts, show) {
  const { X, Y } = layout(opts), xs = opts.pts.map(p => X(p.date)), stab = svg.querySelector(`#${opts.id}-stab`), dot = svg.querySelector(`#${opts.id}-punkt`);
  let last = -1;
  const set = i => { if (i === last) return; last = i; const p = opts.pts[i < 0 ? xs.length - 1 : i], x = X(p.date).toFixed(1); stab.setAttribute('visibility', i < 0 ? 'hidden' : 'visible'); stab.setAttribute('transform', `translate(${x} 0)`); dot.setAttribute('transform', `translate(${x} ${Y(p.v).toFixed(1)})`); show(i < 0 ? null : p); };
  const move = e => { const r = svg.getBoundingClientRect(), x = (e.clientX - r.left) / r.width * W; let b = 0; xs.forEach((v, i) => { if (Math.abs(v - x) < Math.abs(xs[b] - x)) b = i; }); set(b); };
  svg.onpointerdown = svg.onpointermove = move;
  svg.onpointerleave = svg.onpointercancel = () => set(-1);
  svg.onpointerup = e => { if (e.pointerType !== 'mouse') setTimeout(() => set(-1), 1600); };
}
