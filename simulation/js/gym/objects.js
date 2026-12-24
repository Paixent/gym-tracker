// The 19 things of the shop as convex solids. Item space in tiles: x along the first footprint side, y along the second, z up.
// Every builder returns solids; s.live = name of a moving group (see machines.js), everything else never moves.
import { Builder, add, mul, norm, cross, seed } from './engine.js';
import { dumbbell } from './figure.js';
const X = [1, 0, 0],
  Y = [0, 1, 0],
  Z = [0, 0, 1];

// ---- surface: chips and rust on boxes. Better levels are better kept
const AGE = [1, 0.5, 0.16, 0.1];
function wear(o, S, sd = 1, amount = 1, mats = ['post', 'cover', 'frame', 'accent', 'wood', 'iron']) {
  if (S.style !== 'keller') return o.s;
  amount *= AGE[S.level - 1];
  const r = seed(sd * 7919 + 13);
  for (const s of o.s) {
    if (!s.bx || !mats.includes(s.mat)) continue;
    const [x0, y0, z0, x1, y1, z1] = s.bx,
      wood = s.mat === 'wood';
    const face = (n, U, V, c, lu, lv) => {
      if (lu * lv < 0.012) return;
      const long = Math.max(lu, lv),
        flip = lv > lu,
        P = (a, b) => add(add(add(c, mul(U, flip ? b : a)), mul(V, flip ? a : b)), mul(n, 0.0015)),
        wd = Math.min(lu, lv),
        m = Math.round(long * amount * 1.5 + r() * 1.2 * amount);
      for (let i = 0; i < m; i++) {
        const L = Math.min(long * 0.4, 0.05 + r() * 0.13),
          h = Math.min(wd * 0.42, 0.014 + r() * 0.03),
          a = r() * (long - L),
          e = r() < 0.5;
        s.decals.push({
          pts: [
            [0, 0],
            [L, 0],
            [L * 0.86, h * 0.6],
            [L * 0.55, h],
            [L * 0.3, h * 0.55],
            [L * 0.12, h * 0.8]
          ].map(([u, v]) => P(a + u, e ? v : wd - v)),
          n,
          m: wood ? 'wood:2' : r() < 0.72 ? 'raw:' + (r() < 0.5 ? 1 : 2) : 'rust:1'
        });
      }
      if (!wood && r() < 0.35 * amount) {
        const L = Math.min(long * 0.5, 0.12 + r() * 0.2),
          a = r() * (long - L);
        s.decals.push({
          pts: [
            [0, 0.2],
            [L * 0.4, 0.1],
            [L, 0.3],
            [L * 0.9, 0.75],
            [L * 0.35, 0.9]
          ].map(([u, v]) => P(a + u, v * wd)),
          n,
          m: 'rust:1',
          a: 0.55
        });
      }
    };
    face(X, Y, Z, [x1, y0, z0], y1 - y0, z1 - z0);
    face(Y, X, Z, [x0, y1, z0], x1 - x0, z1 - z0);
    face(Z, X, Y, [x0, y0, z1], x1 - x0, y1 - y0);
  }
  return o.s;
}
// ---- parts
const rect = (o, s, c, u, v, n, m, a) =>
  o.decal(s, [add(add(c, mul(u, -1)), mul(v, -1)), add(add(c, u), mul(v, -1)), add(add(c, u), v), add(add(c, mul(u, -1)), v)], n, m, a);
export function plate(o, c, d, r, t, mat, S, sd = 1) {
  // weight plate; d = axis
  const s = o.rod(add(c, mul(d, -t / 2)), add(c, mul(d, t / 2)), r, mat, r, 28);
  if (S.style !== 'keller')
    return o.caps(
      s,
      [
        [r * 0.8, mat + ':2'],
        [r * 0.74, mat],
        [r * 0.24, 'steel']
      ],
      24
    );
  o.caps(
    s,
    [
      [r * 0.97, 'raw:2'],
      [r * 0.9, mat + ':1'],
      [r * 0.7, mat + ':2'],
      [r * 0.62, mat + ':0'],
      [r * 0.56, mat + ':1'],
      [r * 0.25, 'raw:1'],
      [r * 0.12, 'raw:2']
    ],
    22
  );
  if (S.level < 3) {
    const q = seed(sd * 331 + 7),
      [u, w] = o.frame(d);
    for (let i = 0; i < 2; i++) {
      const a = q() * 6.28,
        b = 0.1 + q() * 0.12,
        k = 0.05 + q() * 0.07,
        P = (t, f) => add(add(s.b, mul(d, 0.003)), add(mul(u, r * f * Math.cos(t)), mul(w, r * f * Math.sin(t))));
      s.decals.push({
        pts: [P(a - b, 0.99), P(a, 0.995), P(a + b, 0.99), P(a + b * 0.4, 0.93 - k * 0.4), P(a - b * 0.3, 0.92 - k)],
        n: d,
        m: 'raw:0'
      });
    }
  }
  return s;
}
/** pad: level 1 torn and taped, level 2 stitched, level 3 with a stripe in the accent colour */
function cushion(o, c, U, V, W, S, sd = 1, rad = 0.08) {
  const s = o.pad(c, U, V, W, 'pad', rad),
    [, u, v, w, lu, lv, h] = s.pf,
    P = (a, b) => add(add(c, mul(w, h / 2 + 0.002)), add(mul(u, a * lu), mul(v, b * lv))),
    q = seed(sd * 97 + 5);
  if (S.level === 3) {
    for (const k of [-0.62, 0.62])
      s.decals.push({ pts: [P(-0.9, k - 0.07), P(0.9, k - 0.07), P(0.9, k + 0.07), P(-0.9, k + 0.07)], n: w, m: 'accent' });
    return s;
  }
  if (S.level === 2) {
    for (const k of [-0.7, 0.7])
      s.decals.push({ pts: [P(-0.9, k - 0.025), P(0.9, k - 0.025), P(0.9, k + 0.025), P(-0.9, k + 0.025)], n: w, m: 'pad:0' });
    return s;
  }
  if (S.style !== 'keller') return s;
  const a = -0.5 + q() * 0.9,
    b = -0.4 + q() * 0.5;
  s.decals.push({ pts: [P(a, b), P(a + 0.34, b + 0.06), P(a + 0.33, b + 0.36), P(a - 0.01, b + 0.3)], n: w, m: 'tape:1' });
  for (let i = 0; i < 3; i++) {
    const x = -0.7 + q() * 1.2,
      y = -0.7 + q() * 1.2;
    s.decals.push({ pts: [P(x, y), P(x + 0.14, y + 0.07), P(x + 0.3, y + 0.05), P(x + 0.15, y + 0.12)], n: w, m: 'pad:2' });
  }
  return s;
}
/** loaded bar. half = where the sleeve begins, plates = [[radius, width, colour], ..] from the inside out */
export function barbell(o, c, S, { d = Y, half = 1.12, end = 1.48, plates = [[0.42, 0.11, 'plate1']] } = {}) {
  const D = norm(d),
    at = t => add(c, mul(D, t));
  o.rod(at(-half), at(half), 0.033, 'steel', 0.033, 10).thin = true;
  if (S.style === 'keller')
    for (const g of [-1, 1]) o.rod(at(g * 0.34), at(g * Math.min(0.62, half - 0.06)), 0.036, 'chalk', 0.036, 10).thin = true;
  for (const s of [-1, 1]) {
    let t = half;
    o.rod(at(s * t), at(s * (t + 0.035)), 0.065, 'steel', 0.065, 12);
    t += 0.035;
    plates.forEach(([r, w, m], i) => {
      plate(o, at(s * (t + w / 2)), mul(D, s), r, w - 0.01, m, S, i + s + 5);
      t += w;
    });
    if (t < end) o.rod(at(s * t), at(s * end), 0.045, 'steel', 0.045, 10);
  }
  return o;
}
/** what is on a bar at each level */
export const LOAD = [
  [[0.42, 0.11, 'plate1']],
  [
    [0.42, 0.11, 'plate1'],
    [0.42, 0.1, 'plate2']
  ],
  [
    [0.42, 0.1, 'plate1'],
    [0.42, 0.09, 'plate2'],
    [0.32, 0.07, 'accent']
  ]
];
export const SHORT = {
  half: 0.64,
  end: 0.98,
  load: [
    [[0.33, 0.09, 'plate1']],
    [
      [0.33, 0.09, 'plate1'],
      [0.33, 0.08, 'plate2']
    ],
    [
      [0.33, 0.08, 'plate1'],
      [0.33, 0.08, 'plate2'],
      [0.26, 0.06, 'accent']
    ]
  ]
};
const slab = (o, x0, y0, x1, y1, z, h, m, S, side) => {
  const b = o.box(x0, y0, z, x1, y1, z + h, m);
  if (side === 'y')
    o.decal(
      b,
      [
        [(x0 + x1) / 2 - 0.04, y1 + 0.001, z + 0.02],
        [(x0 + x1) / 2 + 0.04, y1 + 0.001, z + 0.02],
        [(x0 + x1) / 2 + 0.04, y1 + 0.001, z + h - 0.02],
        [(x0 + x1) / 2 - 0.04, y1 + 0.001, z + h - 0.02]
      ],
      Y,
      S.style === 'keller' ? 'frame:2' : 'white'
    );
  else
    o.decal(
      b,
      [
        [x1 + 0.001, (y0 + y1) / 2 - 0.04, z + 0.02],
        [x1 + 0.001, (y0 + y1) / 2 + 0.04, z + 0.02],
        [x1 + 0.001, (y0 + y1) / 2 + 0.04, z + h - 0.02],
        [x1 + 0.001, (y0 + y1) / 2 - 0.04, z + h - 0.02]
      ],
      X,
      S.style === 'keller' ? 'frame:2' : 'white'
    );
  return b;
};
/** weight stack: n plates, the lower `rest` stay, the rest is group `live` */
function stack(o, x0, y0, x1, y1, z, n, rest, live, S, side) {
  const h = 0.072;
  for (let i = 0; i < n; i++) {
    o.live = i < rest ? '' : live;
    slab(o, x0, y0, x1, y1, z + i * 0.088, h, i === rest ? 'pin' : 'stack', S, side);
  }
  o.live = '';
  return z + n * 0.088;
}

// ---- 19 items ------------------------------------------------------------------------------------------------------------
export const RACK = { B: 0.4, F: 1.5, y: [0.44, 2.56], h: 0.052, hook: 1.53 };
function power_rack(o, S) {
  // 2 x 3, open side +x
  const { B, F, h } = RACK,
    H = 2.62,
    L = S.level;
  for (const y of RACK.y) {
    for (const x of [B, F]) {
      const u = o.box(x - h, y - h, 0, x + h, y + h, H, 'post');
      for (let z = 0.5; z < 2.45; z += 0.2) {
        o.decal(
          u,
          [
            [x + h + 0.001, y - 0.02, z],
            [x + h + 0.001, y + 0.02, z],
            [x + h + 0.001, y + 0.02, z + 0.05],
            [x + h + 0.001, y - 0.02, z + 0.05]
          ],
          X,
          'frame:2'
        );
        o.decal(
          u,
          [
            [x - 0.02, y + h + 0.001, z],
            [x + 0.02, y + h + 0.001, z],
            [x + 0.02, y + h + 0.001, z + 0.05],
            [x - 0.02, y + h + 0.001, z + 0.05]
          ],
          Y,
          'frame:2'
        );
      }
    }
    o.box(B + h, y - 0.05, 0.02, F - h, y + 0.05, 0.12, 'post');
    o.box(B + h, y - 0.05, H - 0.12, F - h, y + 0.05, H - 0.01, L > 2 ? 'accent' : 'post');
    o.box(F + h, y - 0.05, 0.02, F + 0.4, y + 0.05, 0.11, 'post');
    o.box(B + h, y - 0.04, 0.8, F - h, y + 0.04, 0.9, 'safety');
    o.box(F - h - 0.05, y - 0.05, 1.39, F - h - 0.001, y + 0.05, 1.65, 'frame');
    o.box(F - 0.27, y - 0.05, 1.39, F - h - 0.051, y + 0.05, 1.465, 'frame');
    o.box(F - 0.31, y - 0.05, 1.39, F - 0.271, y + 0.05, 1.56, 'frame');
    if (L > 1)
      for (const z of L > 2 ? [0.55, 1.35] : [0.55]) {
        const s = y < 1.5 ? 1 : -1;
        o.rod([B - h, y, z], [0.03, y, z], 0.035, 'steel', 0.035, 10);
        plate(o, [0.27, y, z], [1, 0, 0], 0.33, 0.09, z > 1 ? 'plate2' : 'plate1', S, 3 + s);
        plate(o, [0.16, y, z], [1, 0, 0], z > 1 ? 0.24 : 0.33, 0.08, z > 1 ? 'accent' : 'plate3', S, 6 + s);
      }
  }
  for (const z of [0.02, H - 0.12])
    o.box(B - 0.05, RACK.y[0] + h, z, B + 0.05, RACK.y[1] - h, z + 0.11, z > 1 && L > 2 ? 'accent' : 'post');
  o.rod([F, RACK.y[0] + h, H - 0.07], [F, RACK.y[1] - h, H - 0.07], 0.04, 'steel', 0.04, 12);
  wear(o, S, 3);
  o.live = 'bar';
  barbell(o, [F - 0.215, 1.5, RACK.hook - 0.03], S, { plates: LOAD[L - 1] });
}
export const PRESS = { px: 0.93, pz: 1.98, len: Math.hypot(0.71, 0.73), a0: -59, a1: -29 };
function brustpresse(o, S) {
  // 2 x 2, user faces +x
  const L = S.level,
    K = S.style === 'keller';
  o.box(0.08, 0.92, 0.0, 1.22, 1.08, 0.12, 'post');
  o.box(0.1, 0.35, 0, 0.24, 0.919, 0.1, 'post');
  o.box(0.1, 1.081, 0, 0.24, 1.65, 0.1, 'post');
  o.box(1.221, 0.62, 0, 1.34, 1.38, 0.1, 'post');
  for (const x of [0.14, 0.78]) o.box(x - 0.055, 0.94, 0.12, x + 0.055, 1.06, 2.1, 'post');
  o.box(0.06, 0.88, 2.1, 0.86, 1.12, 2.22, L > 2 ? 'accent' : 'cover');
  o.box(1.1, 0.95, 0.12, 1.2, 1.05, 0.5, 'post');
  cushion(o, [1.22, 1, 0.58], [0.3, 0, 0], [0, 0.27, 0], [0, 0, 0.14], S, 2);
  cushion(o, [0.985, 1, 1.14], [0.09, 0, -0.5], [0, 0.25, 0], [0.135, 0, 0.025], S, 8);
  o.tube([0.84, 1, 1.2], [0.91, 1, 1.2], 0.1, 'post');
  o.rod([0.93, 0.3, 1.98], [0.93, 1.7, 1.98], 0.05, 'steel', 0.05, 12);
  o.box(0.836, 0.95, 1.93, 0.88, 1.05, 2.03, 'steel');
  wear(o, S, 11);
  const n = [9, 11, 14][L - 1],
    z1 = stack(o, 0.215, 0.78, 0.705, 1.22, 0.16, n, 5, 'stk', S, 'y');
  for (const x of [0.34, 0.58]) {
    o.rod([x, 1, z1], [x, 1, 2.1], 0.022, 'steel', 0.022, 8);
    o.live = 'gap';
    o.rod([x, 1, 0.59], [x, 1, 0.61], 0.022, 'steel', 0.022, 8);
    o.live = '';
  }
  o.live = 'arm';
  const a = (PRESS.a0 * Math.PI) / 180,
    q = l => [PRESS.px + Math.cos(a) * l, PRESS.pz + Math.sin(a) * l],
    [gx, gz] = q(PRESS.len);
  for (const s of [-1, 1]) {
    const y = 1 + s * 0.64,
      e = q(PRESS.len - 0.04);
    o.tube([0.93, y, 1.98], [e[0], y, e[1]], 0.085, 'arm');
    const g = o.rod([gx, y + s * 0.05, gz], [gx, y - s * 0.36, gz], 0.05, 'rubber', 0.05, 12);
    g.grip = 1;
    o.rod([gx, y - s * 0.361, gz], [gx, y - s * 0.4, gz], 0.062, L > 2 ? 'accent' : 'knob', 0.062, 12);
  }
  void K;
}
export const LAT = { x: 1.1, z: 2.66 };
function latzug(o, S) {
  // 2 x 2, user faces -x
  const L = S.level;
  o.box(0.1, 0.94, 0, 1.62, 1.06, 0.1, 'post');
  o.box(0.1, 0.45, 0, 0.24, 0.939, 0.1, 'post');
  o.box(0.1, 1.061, 0, 0.24, 1.55, 0.1, 'post');
  o.box(1.621, 0.66, 0, 1.74, 1.34, 0.1, 'post');
  for (const y of [0.72, 1.28]) o.box(0.2, y - 0.05, 0.1, 0.3, y + 0.05, 2.62, 'post');
  o.box(0.18, 0.67, 2.62, 0.32, 1.33, 2.75, L > 2 ? 'accent' : 'cover');
  o.box(0.321, 0.94, 2.64, 1.2, 1.06, 2.75, 'post');
  o.rod([LAT.x, 0.955, 2.6], [LAT.x, 1.045, 2.6], 0.075, 'steel', 0.075, 16);
  o.box(0.7, 0.95, 0.1, 0.8, 1.05, 0.66, 'post');
  o.box(0.801, 0.955, 0.56, 0.96, 1.045, 0.66, 'post');
  o.rod([0.9, 0.64, 0.855], [0.9, 1.36, 0.855], 0.085, 'pad', 0.085, 16);
  o.box(0.86, 0.96, 0.661, 0.94, 1.04, 0.8, 'post');
  o.box(1.22, 0.95, 0.1, 1.32, 1.05, 0.5, 'post');
  cushion(o, [1.27, 1, 0.58], [0.21, 0, 0], [0, 0.23, 0], [0, 0, 0.14], S, 5);
  wear(o, S, 17);
  const n = [9, 12, 15][L - 1],
    z1 = stack(o, 0.13, 0.8, 0.37, 1.2, 0.16, n, 5, 'stk', S, 'x');
  for (const y of [0.88, 1.12]) {
    o.rod([0.25, y, z1], [0.25, y, 2.62], 0.02, 'steel', 0.02, 8);
    o.live = 'gap';
    o.rod([0.25, y, 0.59], [0.25, y, 0.61], 0.02, 'steel', 0.02, 8);
    o.live = '';
  }
  o.live = 'cable';
  o.rod([0, 0, 0], [0, 0, 1], 0.012, 'cable', 0.012, 6);
  o.live = 'bar';
  o.rod([0, -0.36, 0], [0, 0.36, 0], 0.032, 'steel', 0.032, 10);
  for (const s of [-1, 1]) o.rod([0, s * 0.36, 0], [0, s * 0.66, -0.1], 0.042, L > 2 ? 'accent' : 'rubber', 0.042, 10);
  o.box(-0.02, -0.03, 0.02, 0.02, 0.03, 0.12, 'steel');
  o.live = '';
}
export const SLED = { a: (43 * Math.PI) / 180, x: 1.72, z: 1.3 };
function beinpresse(o, S) {
  // 3 x 2, user faces +x
  const L = S.level,
    ca = Math.cos(SLED.a),
    sa = Math.sin(SLED.a),
    d = [ca, 0, sa],
    n = [-sa, 0, ca],
    R = t => [1.12 + ca * t, 0, 0.42 + sa * t];
  for (const y of [0.5, 1.5]) {
    o.box(0.18, y - 0.055, 0, 2.86, y + 0.055, 0.1, 'post');
    const a = R(0),
      b = R(2.06);
    o.tube([a[0], y, a[2]], [b[0], y, b[2]], 0.085, 'steel');
    o.box(2.56, y - 0.05, 0.1, 2.66, y + 0.05, 1.7, 'post');
    o.box(1.08, y - 0.05, 0.1, 1.17, y + 0.05, 0.37, 'post');
  }
  o.box(0.18, 0.556, 0, 0.3, 1.444, 0.1, 'post');
  o.box(2.74, 0.556, 0, 2.86, 1.444, 0.1, 'post');
  o.box(2.57, 0.551, 1.58, 2.65, 1.449, 1.68, L > 2 ? 'accent' : 'cover');
  o.box(0.62, 0.93, 0.0, 0.74, 1.07, 0.5, 'post');
  o.box(0.3, 0.94, 0.02, 0.619, 1.06, 0.1, 'post');
  cushion(o, [0.9, 1, 0.47], [0.23, 0, 0.08], [0, 0.28, 0], [-0.045, 0, 0.13], S, 6);
  cushion(o, [0.475, 1, 0.87], [0.31, 0, -0.36], [0, 0.28, 0], [0.1, 0, 0.088], S, 9);
  for (const y of [0.66, 1.34]) o.rod([0.86, y, 0.42], [0.86, y, 0.62], 0.035, 'rubber', 0.035, 10);
  o.box(0.8, 0.62, 0.38, 0.92, 1.38, 0.42, 'post');
  wear(o, S, 23);
  o.live = 'sled';
  const c = [SLED.x, 1, SLED.z],
    q = add(c, add(mul(d, 0.52), mul(n, 0.06)));
  o.pad(c, mul(n, 0.25), [0, 0.34, 0], mul(d, 0.06), 'frame', 0.05, 0.015);
  for (const y of [0.8, 1.2]) {
    const e = add(c, mul(d, 0.035)),
      f = add(q, mul(d, -0.055));
    o.tube([e[0], y, e[2]], [f[0], y, f[2]], 0.07, 'post');
  }
  o.tube([q[0], 0.34, q[2]], [q[0], 1.66, q[2]], 0.1, L > 2 ? 'accent' : 'post');
  LOAD[L - 1].forEach(([r, w, m], i) => {
    for (const s of [-1, 1]) plate(o, [q[0], 1 + s * (0.7 + i * 0.1), q[2]], [0, s, 0], Math.min(r, 0.3), 0.09, m, S, i + 3 * s + 4);
  });
  o.live = '';
}
function laufband(o, S) {
  // 3 x 1, console at low x
  const L = S.level;
  o.box(0.78, 0.1, 0.02, 2.86, 0.9, 0.2, 'frame');
  for (const y of [0.1, 0.77]) o.box(0.78, y, 0.2, 2.86, y + 0.13, 0.27, L > 2 ? 'accent' : 'post');
  o.extrude(
    [
      [0.2, 0.1, 0.0],
      [0.78, 0.1, 0.0],
      [0.78, 0.1, 0.3],
      [0.62, 0.1, 0.42],
      [0.3, 0.1, 0.42],
      [0.2, 0.1, 0.3]
    ],
    [0, 0.8, 0],
    'cover'
  );
  for (const y of [0.06, 0.94]) {
    o.tube([0.5, y, 0], [0.7, y, 1.43], 0.09, 'post', 0.13);
    o.rod([0.74, y, 1.16], [1.3, y, 1.08], 0.04, 'rubber', 0.04, 10);
    o.tube([1.28, y, 1.06], [1.02, y, 0.27], 0.05, 'post');
  }
  const n = norm([0.62, 0, 0.78]),
    u = [-n[2], 0, n[0]],
    c = [0.74, 0.5, 1.5],
    s = o.pad(c, mul(u, 0.3), [0, 0.5, 0], mul(n, 0.12), 'frame', 0.07, 0.02),
    q = (a, b) => add(add(c, mul(n, 0.061)), add(mul(u, a), [0, b, 0])),
    r = (a0, a1, b0, b1, m) => o.decal(s, [q(a0, b0), q(a1, b0), q(a1, b1), q(a0, b1)], n, m);
  if (L === 1) {
    r(-0.02, 0.2, -0.22, 0.22, '#0B0E0C');
    r(0.05, 0.13, -0.15, 0.15, 'screen:2');
  } else {
    r(-0.08, 0.22, -0.4, 0.4, '#0B0E0C');
    [0.08, 0.13, 0.2, 0.16, 0.24, 0.18, 0.22]
      .slice(0, L === 3 ? 7 : 6)
      .forEach((h, i) => r(-0.05, -0.05 + h, -0.34 + i * 0.1, -0.27 + i * 0.1, 'screen:1'));
  }
  r(-0.21, -0.13, -0.09, 0.09, 'red:1');
  if (L > 1) for (const y of [0.13, 0.8]) o.rod([0.6, y + 0.035, 1.6], [0.6, y + 0.035, 1.76], 0.045, L > 2 ? 'accent' : 'blue', 0.045, 10);
  wear(o, S, 5, 0.8);
  o.live = 'belt';
  for (let i = 0; i < 6; i++) o.box(0, 0.32, 0, 0.05, 0.68, 0.004, 'frame');
  o.live = '';
  o.box(0.78, 0.235, 0.2, 2.84, 0.765, 0.232, 'rubber');
}
export const BIKE = { c: [0.9, 0.44], r: 0.155, seat: [0.56, 1.0], bar: [1.4, 1.3] };
function spinning_rad(o, S) {
  // 2 x 1, faces +x
  const L = S.level,
    [cx, cz] = BIKE.c;
  for (const x of [0.24, 1.74]) {
    o.box(x - 0.055, 0.16, 0.02, x + 0.055, 0.84, 0.1, 'post');
    for (const y of [0.14, 0.8]) o.box(x - 0.07, y, 0, x + 0.07, y + 0.06, 0.12, 'rubber');
  }
  o.tube([0.28, 0.5, 0.12], [0.86, 0.5, 0.4], 0.1, 'post');
  o.tube([0.94, 0.5, 0.46], [1.34, 0.5, 0.78], 0.1, 'post');
  o.tube([0.86, 0.5, 0.5], [0.62, 0.5, 0.9], 0.075, 'post');
  o.rod([0.64, 0.5, 0.84], [0.585, 0.5, 0.955], 0.035, 'steel', 0.035, 10);
  for (const y of [0.4, 0.6]) o.tube([1.36, y, 0.84], [1.7, y, 0.12], 0.045, L > 2 ? 'accent' : 'post', 0.05);
  o.box(1.3, 0.37, 0.8, 1.42, 0.63, 0.9, L > 2 ? 'accent' : 'post');
  o.rod([1.36, 0.5, 0.9], [1.4, 0.5, 1.26], 0.035, 'steel', 0.035, 10);
  o.rod([1.4, 0.22, 1.29], [1.4, 0.78, 1.29], 0.036, 'rubber', 0.036, 10);
  for (const y of [0.24, 0.76]) o.rod([1.42, y, 1.3], [1.64, y, 1.38], 0.036, 'rubber', 0.036, 10);
  cushion(o, [0.56, 0.5, 0.99], [0.17, 0, 0], [0, 0.11, 0], [0, 0, 0.07], { ...S, level: Math.max(2, L) }, 3, 0.07);
  if (L > 1) {
    const n = norm([-0.7, 0, 0.7]),
      c = [1.52, 0.5, 1.44],
      u = [n[2], 0, -n[0]],
      s = o.pad(c, mul(u, 0.11), [0, 0.16, 0], mul(n, 0.05), 'frame', 0.03, 0.01);
    rect(o, s, add(c, mul(n, 0.027)), mul(u, 0.08), [0, 0.13, 0], n, 'screen:' + (L > 2 ? 1 : 2));
    o.rod([1.12, 0.5, 0.68], [1.02, 0.5, 0.86], 0.05, L > 2 ? 'accent' : 'blue', 0.05, 10);
  }
  wear(o, S, 27);
  o.live = 'wheel';
  const w = o.rod([1.5, 0.465, 0.46], [1.5, 0.535, 0.46], 0.335, 'iron', 0.335, 28);
  o.caps(
    w,
    [
      [0.325, 'raw:1'],
      [0.27, 'iron:1'],
      [0.1, 'raw:2'],
      [0.05, 'raw:0']
    ],
    24
  );
  for (const a of [0, 2.094, 4.189])
    for (const y of [0.536, 0.464])
      w.decals.push({
        pts: [
          [-0.09, 0.13],
          [0.09, 0.13],
          [0.13, 0.23],
          [-0.13, 0.23]
        ].map(([u, v]) => [1.5 + u * Math.cos(a) - v * Math.sin(a), y, 0.46 + u * Math.sin(a) + v * Math.cos(a)]),
        n: [0, y > 0.5 ? 1 : -1, 0],
        m: L > 2 ? 'accent:1' : 'iron:2'
      });
  o.live = 'crank';
  o.rod([cx, 0.42, cz], [cx, 0.58, cz], 0.06, 'steel', 0.06, 12);
  for (const s of [-1, 1]) o.tube([cx, 0.5 + s * 0.1, cz], [cx + s * BIKE.r, 0.5 + s * 0.1, cz], 0.035, 'steel');
  for (const s of [-1, 1]) {
    o.live = s > 0 ? 'pedL' : 'pedR';
    o.box(-0.075, s > 0 ? 0.02 : -0.13, -0.018, 0.075, s > 0 ? 0.13 : -0.02, 0.018, 'rubber');
  }
  o.live = '';
}
export const ROW = { seat: 1.9, foot: [0.96, 0.6], z: 0.7, cable: [0.66, 0.74] };
function rudergeraet(o, S) {
  // 3 x 1, user faces -x
  const L = S.level;
  o.box(0.2, 0.18, 0, 0.32, 0.82, 0.08, 'post');
  o.box(2.72, 0.25, 0, 2.82, 0.75, 0.07, 'post');
  o.tube([0.26, 0.5, 0.06], [0.52, 0.5, 0.3], 0.09, 'post');
  o.box(2.72, 0.45, 0.07, 2.82, 0.55, 0.36, 'post');
  o.box(0.78, 0.45, 0.36, 2.88, 0.55, 0.45, L > 2 ? 'accent' : 'steel');
  const w = o.rod([0.44, 0.39, 0.56], [0.44, 0.61, 0.56], 0.33, 'cover', 0.33, 24);
  o.caps(
    w,
    [
      [0.27, 'iron:2'],
      [0.22, 'iron:1'],
      [0.17, 'iron:2'],
      [0.12, 'iron:1'],
      [0.07, L > 2 ? 'accent:1' : 'raw:1']
    ],
    22
  );
  o.box(0.6, 0.42, 0.3, 0.779, 0.58, 0.5, 'post');
  for (const y of [0.33, 0.67]) {
    const s = o.pad([0.93, y, 0.555], [0.115, 0, -0.115], [0, 0.075, 0], [0.03, 0, 0.03], 'frame', 0.03, 0.008);
    rect(o, s, [0.947, y, 0.572], [0.012, 0, -0.012], [0, 0.07, 0], norm([1, 0, 1]), 'tape:1');
  }
  o.box(0.9, 0.25, 0.4, 0.97, 0.449, 0.45, 'post');
  o.box(0.9, 0.551, 0.4, 0.97, 0.75, 0.45, 'post');
  o.tube([0.52, 0.5, 0.86], [0.6, 0.5, 1.22], 0.04, 'post');
  {
    const n = norm([0.86, 0, 0.5]),
      c = [0.64, 0.5, 1.3],
      u = [-n[2], 0, n[0]],
      s = o.pad(c, mul(u, L > 1 ? 0.13 : 0.09), [0, L > 1 ? 0.16 : 0.12, 0], mul(n, 0.05), 'frame', 0.03, 0.01);
    rect(o, s, add(c, mul(n, 0.027)), mul(u, L > 1 ? 0.09 : 0.06), [0, L > 1 ? 0.12 : 0.08, 0], n, 'screen:' + (L > 1 ? 1 : 2));
  }
  wear(o, S, 29);
  o.live = 'cable';
  o.rod([0, 0, 0], [0, 0, 1], 0.012, 'cable', 0.012, 6);
  o.live = 'bar';
  o.rod([0, -0.27, 0], [0, 0.27, 0], 0.034, L > 2 ? 'accent' : 'rubber', 0.034, 10);
  o.box(-0.1, -0.03, -0.03, -0.03, 0.03, 0.03, 'steel');
  o.live = 'seat';
  cushion(o, [ROW.seat, 0.5, 0.535], [0.14, 0, 0], [0, 0.17, 0], [0, 0, 0.07], { ...S, level: Math.max(2, L) }, 4, 0.06);
  o.box(ROW.seat - 0.09, 0.43, 0.452, ROW.seat + 0.09, 0.57, 0.498, 'post');
  o.live = '';
}
export const CABLE = { x: [0.3, 2.7], y: 0.74 };
function kabelzug(o, S) {
  // 3 x 2, open towards +y
  const L = S.level;
  CABLE.x.forEach((x, i) => {
    o.box(x - 0.22, 0.08, 0, x + 0.22, 0.86, 0.09, 'post');
    for (const y of [0.14, 0.56]) o.box(x - 0.05, y - 0.05, 0.09, x + 0.05, y + 0.05, 2.5, 'post');
    o.box(x - 0.035, 0.66, 0.09, x + 0.035, 0.7, 2.5, 'steel');
    o.box(x - 0.1, 0.06, 2.5, x + 0.1, 0.76, 2.62, L > 2 ? 'accent' : 'cover');
    const n = [9, 12, 15][L - 1],
      z1 = stack(o, x - 0.15, 0.2, x + 0.15, 0.5, 0.13, n, 5, 's' + i, S, 'x');
    o.rod([x, 0.35, z1], [x, 0.35, 2.5], 0.02, 'steel', 0.02, 8);
    o.live = 'g' + i;
    o.rod([x, 0.35, 0.56], [x, 0.35, 0.58], 0.02, 'steel', 0.02, 8);
    o.live = '';
  });
  o.box(CABLE.x[0] + 0.101, 0.1, 2.52, CABLE.x[1] - 0.101, 0.2, 2.62, 'post');
  o.box(CABLE.x[0] + 0.101, 0.5, 2.52, CABLE.x[1] - 0.101, 0.6, 2.62, 'post');
  if (L > 1) for (const x of [1.1, 1.9]) o.rod([x, 0.61, 2.57], [x, 0.92, 2.62], 0.035, 'rubber', 0.035, 10);
  wear(o, S, 31);
  for (const i of [0, 1]) {
    o.live = 'c' + i;
    o.box(-0.065, -0.1, -0.09, 0.065, -0.03, 0.09, 'frame');
    o.rod([-0.03, 0.02, 0], [0.03, 0.02, 0], 0.06, L > 2 ? 'accent' : 'steel', 0.06, 14);
    o.live = 'k' + i;
    o.rod([0, 0, 0], [0, 0, 1], 0.012, 'cable', 0.012, 6);
    o.live = 'h' + i;
    o.rod([-0.09, 0, 0], [0.09, 0, 0], 0.032, 'rubber', 0.032, 10);
    o.live = '';
  }
}
export const BENCH = { bar: [0.6, 1, 1.385] };
function flachbank(o, S) {
  // 2 x 2, head at low x. S.bar = uprights with a bar (when a barbell is owned)
  const L = S.level,
    m = L > 1 ? 'steel' : 'post';
  for (const x of [0.42, 1.65]) {
    o.box(x - 0.06, 0.7, 0, x + 0.06, 1.3, 0.1, 'post');
    o.box(x - 0.05, 0.95, 0.1, x + 0.05, 1.05, 0.44, m);
  }
  o.box(0.48, 0.95, 0.0, 1.59, 1.05, 0.09, 'post');
  o.box(0.36, 0.9, 0.44, 1.75, 1.1, 0.5, L > 2 ? 'accent' : 'frame');
  cushion(o, [1.06, 1, 0.58], [0.8, 0, 0], [0, L > 1 ? 0.26 : 0.24, 0], [0, 0, 0.15], S, 4);
  if (L > 1) for (const y of [0.72, 1.28]) o.rod([1.78, y - 0.02, 0.07], [1.78, y + 0.02, 0.07], 0.07, 'rubber', 0.07, 14);
  if (S.bar)
    for (const y of [0.46, 1.54]) {
      o.box(0.43, y - 0.04, 0.0, 0.51, y + 0.04, 1.5, m);
      o.box(0.511, y - 0.045, 1.26, 0.69, y + 0.045, 1.345, 'frame');
      o.box(0.651, y - 0.045, 1.346, 0.69, y + 0.045, 1.43, 'frame');
      o.box(0.2, y - 0.045, 0, 0.429, y + 0.045, 0.08, 'post');
      o.box(0.511, y - 0.045, 0, 0.86, y + 0.045, 0.08, 'post');
    }
  if (S.bar) o.box(0.43, 0.501, 0.16, 0.51, 1.499, 0.24, 'post');
  wear(o, S, 21);
  if (S.bar) {
    o.live = 'bar';
    barbell(o, BENCH.bar, S, { half: SHORT.half, end: SHORT.end, plates: SHORT.load[L - 1] });
    o.live = '';
  }
}
export const FLOORBAR = { y: 0.5, z: 0.42 };
function langhantel(o, S) {
  // 3 x 1, lifter stands at low y and faces +y
  const L = S.level;
  if (L > 1) {
    const p = o.box(0.03, 0.03, 0, 2.97, 0.97, 0.03, 'rubber');
    o.decal(
      p,
      [
        [0.78, 0.06, 0.031],
        [2.22, 0.06, 0.031],
        [2.22, 0.94, 0.031],
        [0.78, 0.94, 0.031]
      ],
      Z,
      S.style === 'keller' ? 'wood:' + (L > 2 ? 0 : 1) : 'wood:0'
    );
    for (let i = 1; i < 4; i++)
      o.decal(
        p,
        [
          [0.78, 0.06 + i * 0.22, 0.032],
          [2.22, 0.06 + i * 0.22, 0.032],
          [2.22, 0.07 + i * 0.22, 0.032],
          [0.78, 0.07 + i * 0.22, 0.032]
        ],
        Z,
        'wood:2'
      );
    if (L > 2)
      for (const [a, b] of [
        [0.74, 0.78],
        [2.22, 2.26]
      ])
        o.decal(
          p,
          [
            [a, 0.06, 0.032],
            [b, 0.06, 0.032],
            [b, 0.94, 0.032],
            [a, 0.94, 0.032]
          ],
          Z,
          'accent:1'
        );
  }
  o.live = 'bar';
  barbell(o, [1.5, FLOORBAR.y, FLOORBAR.z], S, { d: X, plates: LOAD[L - 1] });
  o.live = '';
}
/** dumbbells in a rack: place i -> centre and radius. cols x tiers, front tier first */
const TIER = [
  [0.42, 0.36, 0.146],
  [0.98, 0.13, 0.118],
  [1.5, -0.02, 0.1]
];
export const rackDb = (i, cols, x0 = 0.41) => {
  const t = Math.floor(i / cols),
    [z, y, r] = TIER[t],
    R = r + (i % cols) * 0.005;
  return { c: [x0 + (i % cols) * 0.437, y + 0.232, z - 0.04 + R], r: R };
};
function rackFrame(o, S, x0, x1, tiers) {
  const L = S.level;
  for (const x of [x0, x1]) {
    o.box(x - 0.05, 0.08, 0, x + 0.05, 0.95, 0.1, 'post');
    o.box(x - 0.05, 0.1, 0.1, x + 0.05, 0.22, tiers > 2 ? 1.58 : 1.04, 'post');
    o.tube([x, 0.9, 0.1], [x, 0.62, 0.9], 0.1, 'post', 0.1);
    o.box(x - 0.05, 0.22, 0.8, x + 0.05, 0.62, 0.9, 'post');
  }
  for (let t = 0; t < tiers; t++) {
    const [z, y] = TIER[t];
    o.box(x0 + 0.051, Math.max(0.0, y), z - 0.1, x1 - 0.051, y + 0.5, z - 0.04, 'frame');
    o.box(x0 + 0.051, y + 0.501, z - 0.1, x1 - 0.051, y + 0.55, z + 0.02, L > 2 ? 'accent' : 'steel');
  }
}
const put = (o, d, tag) => {
  const k = o.s.length;
  dumbbell(o, d.c, d.ax || Y, 0, d.r);
  for (const s of o.s.slice(k)) {
    delete s.g;
    delete s.id;
    s.tag = tag;
  }
};
function hantelregal(o, S) {
  // 3 x 1, back at y=0, faces +y
  const L = S.level,
    T = L > 2 ? 3 : 2;
  rackFrame(o, S, 0.1, 2.9, T);
  wear(o, S, 8, 0.6);
  const n = [8, 12, 18][L - 1];
  for (let i = 0; i < n; i++) {
    const k = L === 1 ? [0, 1, 2, 3, 6, 7, 8, 9][i] : i;
    put(o, rackDb(k, 6), 'db' + k);
  }
}
export const DB_SMALL = [
  [
    { c: [0.3, 0.66, 0.122], r: 0.122 },
    { c: [0.7, 0.66, 0.122], r: 0.122 }
  ],
  [
    { c: [0.3, 0.3, 0.098], r: 0.098 },
    { c: [0.66, 0.28, 0.098], r: 0.098 }
  ]
];
function kurzhanteln(o, S) {
  // 1 x 1, faces +y
  if (S.level === 1) {
    DB_SMALL.flat().forEach((d, i) => put(o, d, 'db' + i));
    return;
  }
  rackFrame(o, S, 0.06, 0.94, S.level);
  wear(o, S, 9, 0.6);
  for (let i = 0; i < S.level * 2; i++) put(o, rackDb(i, 2, 0.28), 'db' + i);
}
/** kettlebell with its base at c. Grip axis = x */
export function kettlebell(o, c, r, S, band, tag) {
  const k = o.s.length,
    n = 14,
    ring = (z, q) =>
      Array.from({ length: n }, (_, i) => {
        const t = ((i + 0.5) / n) * 6.2832;
        return [c[0] + q * r * Math.cos(t), c[1] + q * r * Math.sin(t), c[2] + z * r];
      });
  o.loft([ring(0, 0.6), ring(0.2, 0.84), ring(0.62, 0.99), ring(1.02, 0.99), ring(1.42, 0.82), ring(1.66, 0.54)], 'iron', {
    dirs: [Z],
    smooth: true
  });
  const p = (x, z) => [c[0] + x * r, c[1], c[2] + z * r],
    w = 0.2 * r,
    b = o.rod(p(0, 1.6), p(0, 1.74), 0.5 * r, band, 0.46 * r, 14);
  void b;
  o.rod(p(-0.46, 1.62), p(-0.6, 2.2), w, 'iron', w * 0.9, 8);
  o.rod(p(0.46, 1.62), p(0.6, 2.2), w, 'iron', w * 0.9, 8);
  o.rod(p(-0.62, 2.28), p(0.62, 2.28), w * 0.92, S.style === 'keller' ? 'raw' : 'iron', w * 0.92, 10);
  if (tag) for (const s of o.s.slice(k)) s.tag = tag;
}
export const KB = { c: [0.5, 0.72, 0], r: 0.195 };
function kettlebells(o, S) {
  // 1 x 1, the front one is taken
  const L = S.level,
    B = ['plate3', 'plate1', 'plate2', 'accent', 'accent'];
  kettlebell(o, KB.c, KB.r, S, L > 2 ? 'accent' : 'plate1', 'kb');
  if (L === 1) {
    kettlebell(o, [0.25, 0.27, 0], 0.17, S, 'plate2');
    kettlebell(o, [0.73, 0.27, 0], 0.15, S, 'plate3');
    return;
  }
  for (const x of [0.08, 0.92]) {
    o.box(x - 0.04, 0.08, 0, x + 0.04, 0.5, 0.08, 'post');
    o.box(x - 0.04, 0.1, 0.08, x + 0.04, 0.2, L > 2 ? 1.02 : 0.5, 'post');
  }
  const T = L > 2 ? [0.3, 0.8] : [0.3];
  for (const z of T) {
    o.box(0.121, 0.08, z, 0.879, 0.46, z + 0.05, 'frame');
    o.box(0.121, 0.461, z, 0.879, 0.5, z + 0.09, L > 2 ? 'accent' : 'steel');
  }
  wear(o, S, 12, 0.7);
  T.forEach((z, t) =>
    [0.27, 0.52, 0.76].forEach((x, i) => kettlebell(o, [x, 0.27, z + 0.051], t ? 0.095 : 0.112 + i * 0.008, S, B[(i + t * 2) % 5]))
  );
}
export const BOX = { h: 0.6 };
function sprungbox(o, S) {
  // 1 x 1
  const L = S.level,
    h = BOX.h,
    b = o.box(0.1, 0.1, 0, 0.9, 0.9, h, L > 2 ? 'frame' : 'wood'),
    hole = (n, c, u) => {
      const v = [0, 0, 0.035];
      o.decal(
        b,
        [
          add(add(c, mul(u, -0.13)), mul(v, -1)),
          add(add(c, mul(u, 0.13)), mul(v, -1)),
          add(add(c, mul(u, 0.16)), [0, 0, 0]),
          add(add(c, mul(u, 0.13)), v),
          add(add(c, mul(u, -0.13)), v),
          add(add(c, mul(u, -0.16)), [0, 0, 0])
        ],
        n,
        L > 2 ? 'frame:2' : 'wood:2'
      );
    };
  hole(X, [0.901, 0.5, 0.4], Y);
  hole(Y, [0.5, 0.901, 0.4], X);
  if (L < 3)
    for (const [n, u, c] of [
      [X, Y, [0.9012, 0.5, 0]],
      [Y, X, [0.5, 0.9012, 0]]
    ])
      for (const z of [0.2, 0.52])
        for (const s of [-1, 1]) {
          const q = add(add(c, mul(u, s * 0.34)), [0, 0, z]);
          rect(o, b, q, mul(u, 0.012), [0, 0, 0.012], n, 'wood:2');
        }
  if (L > 1)
    for (const [x, y] of [
      [0.9, 0.9],
      [0.9, 0.1],
      [0.1, 0.9]
    ])
      for (const [n, u] of [
        [X, Y],
        [Y, X]
      ]) {
        const on = n === X ? x > 0.5 : y > 0.5;
        if (!on) continue;
        const s = n === X ? (y > 0.5 ? -1 : 1) : x > 0.5 ? -1 : 1,
          p = n === X ? [0.9015, y, 0] : [x, 0.9015, 0];
        o.decal(
          b,
          [p, add(p, mul(u, s * 0.07)), add(add(p, mul(u, s * 0.07)), [0, 0, h]), add(p, [0, 0, h])],
          n,
          L > 2 ? 'accent' : 'steel'
        );
      }
  const t = z => [
    [0.14, 0.14, z],
    [0.86, 0.14, z],
    [0.86, 0.86, z],
    [0.14, 0.86, z]
  ];
  if (L > 1) {
    o.decal(b, t(h + 0.001), Z, 'rubber:1');
    if (L > 2)
      for (const y of [0.24, 0.7])
        o.decal(
          b,
          [
            [0.18, y, h + 0.002],
            [0.82, y, h + 0.002],
            [0.82, y + 0.05, h + 0.002],
            [0.18, y + 0.05, h + 0.002]
          ],
          Z,
          'accent:1'
        );
  }
  wear(o, S, 14, 1.2);
}
function matte(o, S) {
  // 2 x 1
  const K = S.style === 'keller',
    m = o.box(0.1, 0.1, 0, 1.93, 0.9, 0.035, 'mat'),
    l = (y0, y1, x0 = 0.16, x1 = 1.88) =>
      o.decal(
        m,
        [
          [x0, y0, 0.036],
          [x1, y0, 0.036],
          [x1, y1, 0.036],
          [x0, y1, 0.036]
        ],
        Z,
        K ? 'matline:1' : 'matline:0'
      );
  l(0.17, 0.2);
  l(0.8, 0.83);
  o.caps(o.rod([0.1, 0.1, 0.055], [0.1, 0.9, 0.055], 0.055, 'mat', 0.055, 14), [[0.03, 'mat:2']]);
}
function pflanze(o) {
  // 1 x 1
  o.rod([0.5, 0.5, 0], [0.5, 0.5, 0.4], 0.2, 'pot', 0.28, 20);
  const rim = o.rod([0.5, 0.5, 0.4], [0.5, 0.5, 0.46], 0.3, 'pot', 0.3, 20);
  o.caps(rim, [[0.25, 'soil:1']]);
  const blade = (az, el, h, l, w) => {
    const c = Math.cos,
      n = Math.sin,
      out = [c(az), n(az), 0],
      sd = [-n(az), c(az), 0],
      base = add(add([0.5, 0.5, 0], mul(out, 0.03 + 0.1 * c(el))), [0, 0, h]),
      d = add(mul(out, c(el)), [0, 0, n(el)]),
      up = add(mul(out, -n(el)), [0, 0, c(el)]);
    o.rod([0.5 + 0.05 * c(az), 0.5 + 0.05 * n(az), 0.46], base, 0.018, 'leaf', 0.014, 6);
    for (const g of [-1, 1]) {
      const f = add(mul(sd, g * 0.9), mul(up, 0.42));
      o.leaf(
        [
          [0, 0],
          [0.18, 0.75],
          [0.45, 1],
          [0.75, 0.7],
          [1, 0]
        ].map(([t, u]) => add(add(base, mul(d, t * l)), mul(f, u * w)))
      );
    }
  };
  for (let i = 0; i < 5; i++) blade(i * 1.257 + 0.35, -0.15, 0.76 + 0.05 * (i % 2), 0.36, 0.14);
  for (let i = 0; i < 4; i++) blade(i * 1.571 + 1.0, 0.3, 1.1 + 0.06 * (i % 2), 0.38, 0.15);
  for (let i = 0; i < 3; i++) blade(i * 2.094 + 0.2, 0.85, 1.36 + 0.05 * i, 0.44, 0.13);
}
export const WATER = { tap: [0.4, 0.84, 0.8] };
function wasserspender(o, S) {
  // 1 x 1, faces +y
  const b = o.box(0.22, 0.16, 0, 0.78, 0.72, 1.12, 'white'),
    f = (x0, x1, z0, z1, m) =>
      o.decal(
        b,
        [
          [x0, 0.721, z0],
          [x1, 0.721, z0],
          [x1, 0.721, z1],
          [x0, 0.721, z1]
        ],
        Y,
        m
      );
  f(0.28, 0.72, 0.62, 1.0, 'frame:2');
  f(0.28, 0.72, 0.08, 0.54, 'white:2');
  f(0.3, 0.7, 0.1, 0.52, 'white:1');
  o.box(0.3, 0.721, 0.6, 0.7, 0.84, 0.65, 'frame');
  o.box(0.36, 0.721, 0.84, 0.44, 0.8, 0.92, 'red');
  o.box(0.56, 0.721, 0.84, 0.64, 0.8, 0.92, 'blue');
  o.rod([0.5, 0.44, 1.12], [0.5, 0.44, 1.17], 0.13, 'water');
  o.rod([0.5, 0.44, 1.17], [0.5, 0.44, 1.3], 0.13, 'water', 0.235);
  o.rod([0.5, 0.44, 1.3], [0.5, 0.44, 1.46], 0.235, 'water');
  o.rod([0.5, 0.44, 1.46], [0.5, 0.44, 1.5], 0.215, 'water');
  o.rod([0.5, 0.44, 1.5], [0.5, 0.44, 1.72], 0.235, 'water');
  wear(o, S, 33, 0.7, ['white']);
}
export const RING = { x: 3.55, z: 0.32, gate: [1.35, 2.35] };
function boxring(o, S) {
  // 4 x 4, way in from +x
  const L = S.level,
    z = RING.z,
    a = 0.08,
    b = RING.x,
    y1 = 3.92,
    c = o.box(a, a, 0, b, y1, z - 0.05, 'frame'),
    t = o.box(a, a, z - 0.05, b, y1, z, 'canvas');
  void c;
  const P = [
      [a + 0.17, a + 0.17],
      [b - 0.17, a + 0.17],
      [b - 0.17, y1 - 0.17],
      [a + 0.17, y1 - 0.17]
    ],
    up = [0.42, 0.78, 1.14];
  o.decal(
    t,
    [
      [a + 0.3, a + 0.3, z + 0.001],
      [b - 0.3, a + 0.3, z + 0.001],
      [b - 0.3, y1 - 0.3, z + 0.001],
      [a + 0.3, y1 - 0.3, z + 0.001]
    ],
    Z,
    'canvas:' + (S.style === 'keller' ? 2 : 1),
    0.35
  );
  if (L > 1) {
    const m = [(a + b) / 2, (a + y1) / 2],
      C = (r, col, k) =>
        o.decal(
          t,
          Array.from({ length: 24 }, (_, i) => [m[0] + r * Math.cos(i * 0.2618), m[1] + r * Math.sin(i * 0.2618), z + 0.002 + k * 0.0005]),
          Z,
          col
        );
    C(0.72, 'accent:' + (L > 2 ? 1 : 2), 0);
    C(0.62, 'canvas:1', 1);
    if (L > 2) C(0.4, 'accent:1', 2);
  }
  if (S.style === 'keller') {
    const r = seed(61);
    for (let i = 0; i < 26 * AGE[L - 1]; i++) {
      const x = a + 0.3 + r() * 2.8,
        y = a + 0.3 + r() * 3.1,
        w = 0.05 + r() * 0.16;
      o.decal(
        t,
        [
          [x, y, z + 0.004],
          [x + w, y + w * 0.2, z + 0.004],
          [x + w * 0.9, y + w * 0.7, z + 0.004],
          [x + w * 0.2, y + w * 0.6, z + 0.004]
        ],
        Z,
        r() < 0.3 ? 'rust:1' : 'canvas:2',
        0.3
      );
    }
  }
  for (const [n, q] of [
    [X, u => [b + 0.001, u, 0]],
    [Y, u => [u, y1 + 0.001, 0]]
  ])
    if (L > 1) {
      const e = n === X ? y1 : b;
      o.decal(
        o.s[0],
        [add(q(a), [0, 0, 0.09]), add(q(e), [0, 0, 0.09]), add(q(e), [0, 0, 0.19]), add(q(a), [0, 0, 0.19])],
        n,
        L > 2 ? 'accent' : 'bone'
      );
    }
  P.forEach(([x, y], i) => {
    o.rod([x, y, z], [x, y, z + 1.32], 0.05, 'post', 0.05, 12);
    const sx = x < 2 ? 1 : -1,
      sy = y < 2 ? 1 : -1,
      n = norm([sx, sy, 0]),
      u = [-n[1], n[0], 0],
      m = [
        ['plate1', 'bone', 'plate2', 'bone'],
        ['plate1', 'accent', 'plate2', 'accent'],
        ['accent', 'bone', 'accent', 'bone']
      ][L - 1][i];
    for (const h of up) o.pad([x + n[0] * 0.12, y + n[1] * 0.12, z + h], mul(u, 0.09), [0, 0, 0.11], mul(n, 0.1), m, 0.03, 0.02);
  });
  const rope = (p, q, h, i) =>
      o.rod(
        [p[0], p[1], z + h],
        [q[0], q[1], z + h],
        0.024,
        L > 2 && i === 1 ? 'accent' : i === 0 ? 'rope' : i === 1 ? 'plate1' : 'rope',
        0.024,
        8
      ),
    G = RING.gate;
  up.forEach((h, i) => {
    rope(P[0], P[1], h, i);
    rope(P[3], P[0], h, i);
    rope(P[2], P[3], h, i);
    rope(P[1], [P[1][0], G[0]], h, i);
    rope([P[1][0], G[1]], P[2], h, i);
  });
  for (const y of G) o.rod([P[1][0], y, z], [P[1][0], y, z + 1.22], 0.032, 'steel', 0.032, 10);
  o.box(b + 0.02, G[0] + 0.05, 0, b + 0.37, G[1] - 0.05, 0.17, 'wood');
  wear(o, S, 41, 0.8);
}
/** loudspeakers, four levels on the same 2 x 1 tiles, front = +y. cones = membranes [centre, normal, radius], leds = lamps, tops = where
 *  notes rise. The same table draws the item (here) and moves it (music.js) */
export const SOUND = (() => {
  const cone = (x, y, z, r, hi = false, n = Y) => ({ c: [x, y, z], n, r, hi }),
    led = (x, y, z, w, h, i, o = {}) => ({ c: [x, y, z], n: Y, w, h, i, ...o }),
    seq = (n, f) => Array.from({ length: n }, (_, i) => f(i));
  return {
    1: {
      cones: [cone(1.345, 0.52, 0.58, 0.125, false, X), cone(0.655, 0.52, 0.58, 0.125, false, mul(X, -1))],
      leds: seq(4, i => led(0.86 + i * 0.09, 0.684, 0.58, 0.022, 0.022, i)),
      tops: [[1, 0.5, 0.75]],
      rate: 0.5,
      size: 0.3
    },
    2: {
      cones: [cone(0.86, 0.742, 0.36, 0.2), cone(0.86, 0.742, 0.82, 0.2), cone(0.86, 0.742, 1.1, 0.055, true)],
      leds: [
        ...seq(5, i => led(0.68 + i * 0.09, 0.743, 1.205, 0.028, 0.018, i)),
        ...seq(2, i => led(0.6 + i * 0.52, 0.743, 0.59, 0.014, 0.42, i * 2))
      ],
      tops: [
        [0.7, 0.5, 1.35],
        [1.05, 0.5, 1.35]
      ],
      rate: 0.75,
      size: 0.32
    },
    3: {
      cones: [
        ...[0.28, 1.72].flatMap(x => [
          cone(x, 0.622, 0.3, 0.14),
          cone(x, 0.622, 0.66, 0.14),
          cone(x, 0.622, 0.99, 0.095, true),
          cone(x, 0.622, 1.22, 0.045, true)
        ]),
        cone(1, 0.742, 0.35, 0.235)
      ],
      leds: [
        ...seq(6, i => led(0.83 + i * 0.05, 0.642, 0.79, 0.018, 0.03, i, { vu: 0.25 + i * 0.13, m: i > 4 ? 'red' : 'screen' })),
        led(1.27, 0.743, 0.6, 0.018, 0.018, 0)
      ],
      tops: [
        [0.28, 0.4, 1.5],
        [1.72, 0.4, 1.5]
      ],
      rate: 1,
      size: 0.34
    },
    4: {
      cones: [0.32, 1.68].flatMap(x => [
        cone(x, 0.782, 0.36, 0.25),
        cone(x, 0.642, 0.9, 0.15, true),
        cone(x, 0.642, 1.29, 0.15, true),
        cone(x, 0.642, 1.68, 0.15, true)
      ]),
      leds: [
        ...seq(3, j =>
          seq(7, i =>
            led(0.79 + i * 0.07, 0.722, 0.24 + j * 0.24, 0.025, 0.04, j * 2 + i, {
              vu: 0.15 + i * 0.12,
              m: i > 5 ? 'red' : i > 4 ? 'yellow' : 'screen'
            })
          )
        ).flat(),
        ...seq(3, i => led(0.66 + i * 0.34, 0.592, 1.98, 0.075, 0.06, i)),
        ...[0.32, 1.68].flatMap(x => seq(2, i => led(x - 0.24 + i * 0.48, 0.783, 0.62, 0.022, 0.022, i)))
      ],
      tops: [
        [0.32, 0.4, 2.05],
        [1.68, 0.4, 2.05],
        [1, 0.45, 1.3]
      ],
      rate: 1.5,
      size: 0.36,
      light: true
    }
  };
})();
function musikanlage(o, S) {
  // 2 x 1, front = +y
  const L = Math.min(4, S.level),
    T = SOUND[L],
    K = S.style === 'keller',
    black = K ? 'post' : 'frame',
    /** cabinet with a black front, foam edge and a plate with sockets at the back */
    cab = (x0, y0, z0, x1, y1, z1, m) => {
      const s = o.box(x0, y0, z0, x1, y1, z1, m),
        f = (a, b, c, d, y, n, k) =>
          o.decal(
            s,
            [
              [a, y, c],
              [b, y, c],
              [b, y, d],
              [a, y, d]
            ],
            n,
            k
          );
      f(x0 + 0.025, x1 - 0.025, z0 + 0.025, z1 - 0.025, y1 + 0.001, Y, 'rubber:2');
      const cx = (x0 + x1) / 2,
        cz = z0 + (z1 - z0) * 0.55;
      f(cx - 0.12, cx + 0.12, cz - 0.1, cz + 0.1, y0 - 0.001, mul(Y, -1), 'stack:2');
      for (const i of [-0.06, 0.05]) f(cx + i - 0.02, cx + i + 0.02, cz - 0.03, cz + 0.02, y0 - 0.002, mul(Y, -1), 'rubber:2');
      return s;
    },
    crate = (x0, y0, x1, y1, h) => {
      const s = o.box(x0, y0, 0, x1, y1, h, 'wood');
      for (const z of [0.33, 0.66])
        for (const [n, p] of [
          [Y, a => [x0 + a * (x1 - x0), y1 + 0.001, 0]],
          [X, a => [x1 + 0.001, y0 + a * (y1 - y0), 0]],
          [mul(Y, -1), a => [x0 + a * (x1 - x0), y0 - 0.001, 0]],
          [mul(X, -1), a => [x0 - 0.001, y0 + a * (y1 - y0), 0]]
        ])
          o.decal(
            s,
            [
              add(p(0), [0, 0, h * z - 0.012]),
              add(p(1), [0, 0, h * z - 0.012]),
              add(p(1), [0, 0, h * z + 0.012]),
              add(p(0), [0, 0, h * z + 0.012])
            ],
            n,
            'wood:2'
          );
      for (const i of [0.33, 0.66]) {
        const y = y0 + (y1 - y0) * i;
        o.decal(
          s,
          [
            [x0, y - 0.01, h + 0.001],
            [x1, y - 0.01, h + 0.001],
            [x1, y + 0.01, h + 0.001],
            [x0, y + 0.01, h + 0.001]
          ],
          Z,
          'wood:2'
        );
      }
    };
  let front = null;
  if (L === 1) {
    crate(0.52, 0.2, 1.48, 0.84, 0.42);
    const s = (front = o.rod([0.66, 0.52, 0.58], [1.34, 0.52, 0.58], 0.16, 'accent', 0.16, 22));
    o.caps(s, [
      [0.155, 'rubber:1'],
      [0.135, 'rubber:2']
    ]);
    o.box(0.94, 0.5, 0.735, 1.06, 0.55, 0.755, 'rubber');
  } else if (L === 2) {
    front = cab(0.54, 0.22, 0.05, 1.18, 0.74, 1.26, black);
    for (const x of [0.62, 1.1]) o.box(x - 0.05, 0.28, 0, x + 0.05, 0.68, 0.05, 'rubber');
    o.box(0.66, 0.42, 1.26, 0.7, 0.54, 1.34, 'steel');
    o.box(1.02, 0.42, 1.26, 1.06, 0.54, 1.34, 'steel');
    o.box(0.66, 0.44, 1.34, 1.06, 0.52, 1.38, 'steel');
    crate(1.36, 0.3, 1.84, 0.72, 0.4);
    o.box(1.46, 0.42, 0.4, 1.58, 0.6, 0.415, 'rubber');
  } else if (L === 3) {
    for (const x of [0.28, 1.72]) {
      o.box(x - 0.22, 0.14, 0, x + 0.22, 0.66, 0.04, black);
      cab(x - 0.185, 0.18, 0.04, x + 0.185, 0.62, 1.4, 'wood');
    }
    for (const x of [0.72, 1.28]) o.box(x - 0.04, 0.2, 0, x + 0.04, 0.7, 0.04, 'rubber');
    cab(0.66, 0.16, 0.04, 1.34, 0.74, 0.68, black);
    front = o.box(0.74, 0.22, 0.68, 1.26, 0.64, 0.88, 'stack');
    rect(o, front, [0.95, 0.641, 0.79], [0.16, 0, 0], [0, 0, 0.055], Y, 'rubber:2');
    rect(o, front, [1.18, 0.641, 0.78], [0.035, 0, 0], [0, 0, 0.035], Y, 'steel:0');
  } else {
    for (const x of [0.32, 1.68]) {
      cab(x - 0.29, 0.12, 0.03, x + 0.29, 0.78, 0.7, black);
      for (let i = 0; i < 3; i++) cab(x - 0.23, 0.18, 0.72 + i * 0.39, x + 0.23, 0.64, 1.09 + i * 0.39, black);
      o.rod([x, 0.4, 1.87], [x, 0.4, 2.12], 0.025, 'steel', 0.025, 8);
    }
    front = cab(0.7, 0.2, 0.02, 1.3, 0.72, 0.9, 'stack');
    o.box(0.66, 0.16, 0.9, 1.34, 0.76, 0.98, black);
    const mx = o.box(0.92, 0.24, 0.98, 1.08, 0.7, 1.01, 'stack');
    for (const y of [0.34, 0.46, 0.58]) rect(o, mx, [1, y, 1.011], [0.045, 0, 0], [0, 0.02, 0], Z, 'screen');
    for (const x of [0.79, 1.21])
      o.caps(o.rod([x, 0.46, 0.98], [x, 0.46, 1.01], 0.115, 'rubber', 0.115, 18), [
        [0.1, 'rubber:2'],
        [0.035, 'accent']
      ]);
    o.rod([0.14, 0.4, 2.14], [1.86, 0.4, 2.14], 0.032, 'steel', 0.032, 10);
    for (const x of [0.66, 1, 1.34]) {
      o.rod([x, 0.4, 2.0], [x, 0.4, 2.11], 0.02, black, 0.02, 6);
      o.box(x - 0.095, 0.36, 1.9, x + 0.095, 0.59, 2.06, black);
    }
  }
  const near = c =>
    o.s.reduce(
      (b, s) =>
        s.bx && c.n[1] && Math.abs(s.bx[4] - c.c[1]) < 0.006 && c.c[0] > s.bx[0] && c.c[0] < s.bx[3] && c.c[2] > s.bx[2] && c.c[2] < s.bx[5]
          ? s
          : b,
      front
    );
  for (const c of T.cones) {
    const s = near(c);
    for (const [r, m] of [
      ...(L === 2 && c.r > 0.1 ? [[1.13, 'accent']] : [[1.1, 'stack:2']]),
      [1, 'rubber:2'],
      [0.8, 'stack:2'],
      [0.62, 'stack:1'],
      [0.27, 'stack:0']
    ])
      o.decal(s, o.ring(c.c, c.n, c.r * r, 20), c.n, m);
  }
  for (const l of T.leds) rect(o, near(l), l.c, [l.w, 0, 0], [0, 0, l.h], Y, 'accent:2');
  wear(o, S, 47, 0.7, K ? ['wood', 'post'] : []);
}

const MAKE = {
  matte,
  pflanze,
  kettlebells,
  sprungbox,
  wasserspender,
  kurzhanteln,
  flachbank,
  langhantel,
  hantelregal,
  spinning_rad,
  laufband,
  rudergeraet,
  brustpresse,
  latzug,
  beinpresse,
  power_rack,
  kabelzug,
  boxring,
  musikanlage
};
export const FOOT = {
  matte: [2, 1],
  pflanze: [1, 1],
  kettlebells: [1, 1],
  sprungbox: [1, 1],
  wasserspender: [1, 1],
  kurzhanteln: [1, 1],
  flachbank: [2, 2],
  langhantel: [3, 1],
  hantelregal: [3, 1],
  spinning_rad: [2, 1],
  laufband: [3, 1],
  rudergeraet: [3, 1],
  brustpresse: [2, 2],
  latzug: [2, 2],
  beinpresse: [3, 2],
  power_rack: [2, 3],
  kabelzug: [3, 2],
  boxring: [4, 4],
  musikanlage: [2, 1]
};
/** solids of an item. style 'keller' | 'clean', level 1-3 (musikanlage 1-4), bar = bench gets uprights and a bar */
export function makeItem(id, S) {
  const o = new Builder();
  o.live = '';
  MAKE[id](o, { style: 'keller', level: 1, ...S });
  return o.s;
}
