// Hantelscheiben von vorne für den Trainingskalender. 1 = leicht, 2 = mittel, 3 = schwer, 'r' = Ruhetag, 'k' = krank.
// Flach gezeichnet: Größe und Farbstufe zeigen beide, wie schwer das Training war.
export const RADIUS = { 1: 10, 2: 14, 3: 18, r: 2, k: 10 };
const disc = (r, fill) => `<circle r="${r}" fill="${fill}"/>`;
const ring = (r, w, c) => `<circle r="${r}" fill="none" stroke="${c}" stroke-width="${w}"/>`;
const HOLE = { 1: 2.4, 2: 2.8, 3: 3.2 };
function draw(kind) {
  if (kind === 'r') return disc(2, 'var(--line-strong)');
  if (kind === 'k') return ring(9.25, 1.5, 'var(--muted)') + '<path d="M0-4.500V4.500M-4.500 0H4.500" fill="none" stroke="var(--muted)" stroke-width="1.750" stroke-linecap="round"/>';
  const r = RADIUS[kind];
  return disc(r, `var(--level${kind})`) + (kind > 1 ? ring(r * 0.64, 1.25, 'var(--bg)').replace('/>', ' opacity=".55"/>') : '') + disc(HOLE[kind], 'var(--bg)');
}
const cache = new Map();
/** Ganze Zelle, 48 x 48. */
export function plate(kind) {
  if (!cache.has(kind)) cache.set(kind, `<svg width="48" height="48" viewBox="-24 -24 48 48" aria-hidden="true">${draw(kind)}</svg>`);
  return cache.get(kind);
}
/** Knapp beschnitten, für Legende und Zeilen. */
export function plateSmall(kind, scale = 1) {
  const r = RADIUS[kind], w = +(2 * r * scale).toFixed(1);
  return `<svg width="${w}" height="${w}" viewBox="${-r} ${-r} ${2 * r} ${2 * r}" aria-hidden="true">${draw(kind)}</svg>`;
}
