// Small shapes for dirt, shared by the finished cellar (room.js) and the run down one (reno.js).
import { clipBox } from './engine.js';
/** height of the walls */
export const H = 3.1;
export const blob = (r, cx, cy, rx, ry, n = 9, j = 0.35) =>
  Array.from({ length: n }, (_, i) => {
    const t = (i / n) * 6.2832,
      k = 1 - j + r() * j * 1.6;
    return [cx + Math.cos(t) * rx * k, cy + Math.sin(t) * ry * k];
  });
export function crack(r, x, y, a, l, w, out, depth = 0) {
  let px = x,
    py = y;
  const n = Math.max(3, Math.round(l / 0.13)),
    L = [],
    R = [];
  for (let i = 0; i <= n; i++) {
    const t = w * (1 - i / n) * 0.5 + 0.0015,
      nx = -Math.sin(a),
      ny = Math.cos(a);
    L.push([px + nx * t, py + ny * t]);
    R.unshift([px - nx * t, py - ny * t]);
    a += (r() - 0.5) * 1.3;
    const s = (l / n) * (0.7 + r() * 0.6);
    if (depth < 1 && i > 1 && r() < 0.22) crack(r, px, py, a + (r() < 0.5 ? 1 : -1) * (0.6 + r() * 0.5), l * 0.4, w * 0.7, out, depth + 1);
    px += Math.cos(a) * s;
    py += Math.sin(a) * s;
  }
  out.push([...L, ...R]);
}
export const inside = (p, x0, x1, y0, y1) => {
  const q = clipBox(p, x0, x1, y0, y1);
  return q.length > 2 ? q : null;
};
export const MOULD = ['#2B3B1D', '#3A4E26', '#1C2915', '#4E6636', '#334623'];
export function mould(put, r, line, { n = 60, w = 0.3, a = 0.55, s = 0.045, base = 0.3, flat = 1 } = {}) {
  if (base)
    for (let i = 0; i < Math.ceil(n / 14); i++) {
      const [x, y] = line(r());
      put(
        blob(r, x + (r() - 0.5) * w * 0.6, y + (r() - 0.5) * w * 0.6 * flat, w * (0.5 + r() * 0.5), w * (0.4 + r() * 0.4) * flat, 11, 0.4),
        MOULD[2],
        base * 0.55
      );
    }
  for (let i = 0; i < n; i++) {
    const [x, y] = line(r()),
      g = (r() + r() + r() - 1.5) / 1.5,
      h = (r() + r() + r() - 1.5) / 1.5,
      d = Math.hypot(g, h),
      k = s * (1.25 - d) * (0.5 + r() * 0.9);
    if (k < 0.008) continue;
    put(
      blob(r, x + g * w, y + h * w * flat, k, k * (0.7 + r() * 0.4), k > 0.03 ? 7 : 5, 0.4),
      MOULD[Math.floor(r() * 5)],
      a * (1.1 - d * 0.5) * (0.6 + r() * 0.5)
    );
  }
}
export const B4 = (x0, z0, x1, z1) => [
  [x0, z0],
  [x1, z0],
  [x1, z1],
  [x0, z1]
];
