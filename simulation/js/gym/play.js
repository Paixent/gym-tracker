// exercise data + phase -> world pose, and the things that move with it
import { DEF, toWorld, blendW, angMix, lerp, lerp3 } from './figure.js';
const mixv = (a, b, t) =>
  typeof a === 'number' ? a + (b - a) * t : Array.isArray(a) ? a.map((x, i) => x + (b[i] - x) * t) : t < 0.5 ? a : b;
/** values of an exercise at a phase (0..1 = one repetition). flow = no stops, spline through the keys; ex.f = values from a function */
export function sample(ex, ph) {
  const u = ph;
  ph = ((ph % 1) + 1) % 1;
  if (ex.f) return { ...DEF, ...ex.base, ...ex.f(ph, u) };
  const ks = ex._k || (ex._k = ex.keys.map(([p, k]) => [p, { ...DEF, ...ex.base, ...k }])),
    n = ks.length;
  let i = n - 1;
  for (let q = 0; q < n; q++) if (ks[q][0] <= ph + 1e-9) i = q;
  const at = q => {
    const m = ((q % n) + n) % n;
    return [ks[m][0] + Math.floor(q / n), ks[m][1]];
  };
  let [a, A] = at(i),
    [b, B] = at(i + 1);
  if (ph < ks[0][0]) {
    [a, A] = at(-1);
    [b, B] = at(0);
  }
  let t = (ph - a) / (b - a);
  const o = {};
  if (!ex.flow) {
    t = t * t * t * (t * (6 * t - 15) + 10) * 0.5 + (0.5 - 0.5 * Math.cos(Math.PI * t)) * 0.5;
    for (const k in A) o[k] = A[k] == null || B[k] == null ? A[k] : mixv(A[k], B[k], t);
    return o;
  }
  const [z, Z] = at(i - 1),
    [c, C] = at(i + 2),
    h = b - a,
    H = (p0, p1, p2, p3) => {
      const m1 = (p2 - p0) / (b - z),
        m2 = (p3 - p1) / (c - a),
        t2 = t * t,
        t3 = t2 * t;
      return (2 * t3 - 3 * t2 + 1) * p1 + (t3 - 2 * t2 + t) * h * m1 + (3 * t2 - 2 * t3) * p2 + (t3 - t2) * h * m2;
    };
  for (const k in A)
    o[k] =
      typeof A[k] === 'number'
        ? H(Z[k], A[k], B[k], C[k])
        : Array.isArray(A[k])
          ? A[k].map((_, q) => H(Z[k][q], A[k][q], B[k][q], C[k][q]))
          : A[k];
  return o;
}
/** world pose of an exercise. X = xform of the machine or null, pos/yaw can be replaced for free exercises */
export function poseW(ex, ph, b, X = null, over = null) {
  const e = over ? { ...ex, ...over } : ex;
  let L = sample(ex, ph),
    R = ex.alt ? sample(ex, ph + ex.alt) : L;
  if (L.sd) {
    const s = L.sd;
    R = { ...L, ...s[-1] };
    if (s[-1] && s[-1].arm) R.hand = null;
    L = { ...L, ...s[1] };
  }
  const hands = ex.hands ? ex.hands(L, R, b) : null;
  return { W: toWorld(L, R, e, b, { X, hands }), L, R };
}
/** single pose given as data in the frame of an exercise */
export const dataW = (ex, p, b, X = null, over = null) => {
  const L = { ...DEF, ...p };
  return toWorld(L, L, over ? { ...ex, ...over } : ex, b, { X });
};
export const sm = t => {
  t = t < 0 ? 0 : t > 1 ? 1 : t;
  return t * t * (3 - 2 * t);
};
/** de Casteljau over world poses: first and last are reached, the ones between pull */
export function curveW(list, t) {
  let l = list;
  while (l.length > 1) {
    const n = [];
    for (let i = 0; i + 1 < l.length; i++) n.push(blendW(l[i], l[i + 1], t));
    l = n;
  }
  return l[0];
}
/** the same, but the feet go one after the other in small steps */
export function mountW(list, t) {
  const A = list[0],
    B = list[list.length - 1],
    u = sm(t),
    W = curveW(list, u);
  if (list.length < 2) return W;
  for (const [g, d] of [
    [1, 0],
    [-1, 0.36]
  ]) {
    const a = A.sd[g],
      b = B.sd[g],
      dist = Math.hypot(a.foot[0] - b.foot[0], a.foot[1] - b.foot[1]),
      j = W.sd[g];
    if (dist < 0.02 && Math.abs(a.foot[2] - b.foot[2]) < 0.02) {
      j.foot = lerp3(a.foot, b.foot, u);
      continue;
    }
    const k = sm((t - d) / 0.64),
      top = Math.max(0, b.foot[2] - a.foot[2]);
    j.foot = lerp3(a.foot, b.foot, k);
    j.foot[2] += Math.sin(Math.PI * k) * (Math.min(0.12, dist * 0.22) + top * 0.25);
    j.fyaw = angMix(a.fyaw, b.fyaw, k);
    j.pitch = lerp(a.pitch, b.pitch, k) + Math.sin(Math.PI * k) * 14;
  }
  const z = W.z ?? 1,
    max = 0.89 * z;
  for (const g of [1, -1]) {
    const f = W.sd[g].foot,
      v = [W.pel[0] - f[0], W.pel[1] - f[1], W.pel[2] - f[2] - 0.1 * z],
      d = Math.hypot(...v),
      q = d > max ? 1 - max / d : 0;
    if (q) for (let i = 0; i < 3; i++) f[i] += v[i] * q;
  } // a leg never stretches: the foot comes along
  return W;
}
