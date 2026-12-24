// Figure of convex solids. One rig, two bodies. Local frame of a pose: [forward, side, up], origin on the floor under the hips.
import { add, sub, mul, dot, cross, norm, len, mean, Builder } from './engine.js';
const rad = d => (d * Math.PI) / 180,
  lerp = (a, b, t) => a + (b - a) * t,
  lerp3 = (a, b, t) => a.map((x, i) => x + (b[i] - x) * t);
// len = bone lengths in tiles BEFORE `size`; everything else = radii of the solids. Exercise data is written for size 1.
// ring lists: [height, half depth, half width, shift forward]
const BODIES = {
  mann: {
    size: 1,
    len: { hip: 0.114, sp1: 0.26, sp2: 0.34, sh: 0.28, ua: 0.36, fa: 0.38, th: 0.44, shn: 0.44, ank: 0.1 },
    pel: [
      [-0.13, 0.09, 0.14],
      [-0.09, 0.12, 0.178],
      [0, 0.134, 0.192],
      [0.07, 0.128, 0.182],
      [0.09, 0.115, 0.165]
    ],
    belly: [
      [-0.05, 0.128, 0.186],
      [0.05, 0.134, 0.191],
      [0.16, 0.14, 0.197],
      [0.27, 0.144, 0.202],
      [0.32, 0.125, 0.18]
    ],
    chest: [
      [-0.06, 0.125, 0.176],
      [0.02, 0.145, 0.208, 0.004],
      [0.15, 0.172, 0.262, 0.014],
      [0.25, 0.168, 0.274, 0.012],
      [0.33, 0.135, 0.245, 0],
      [0.385, 0.098, 0.17, -0.012],
      [0.425, 0.062, 0.105, -0.018]
    ],
    neck: [0.082, 0.076],
    head: 0.95,
    hair: [1.09, 1.085, -0.004, 0.86],
    arm: { slv: [0.112, 0.101], ua: [0.088, 0.077], fa: [0.082, 0.052], hand: 0.069 },
    leg: { lang: [0.13, 0.098, 0.094, 0.074], kurz: [0.134, 0.126], skin: [0.108, 0.086, 0.088, 0.054] },
    foot: 1.04
  },
  frau: {
    size: 0.95,
    len: { hip: 0.112, sp1: 0.26, sp2: 0.34, sh: 0.236, ua: 0.36, fa: 0.38, th: 0.44, shn: 0.44, ank: 0.1 },
    pel: [
      [-0.13, 0.09, 0.145],
      [-0.09, 0.12, 0.182],
      [0, 0.132, 0.192],
      [0.07, 0.12, 0.172],
      [0.1, 0.104, 0.148]
    ],
    belly: [
      [-0.05, 0.134, 0.196],
      [0.04, 0.126, 0.182],
      [0.15, 0.115, 0.158],
      [0.25, 0.112, 0.156],
      [0.31, 0.098, 0.14]
    ],
    chest: [
      [-0.07, 0.1, 0.138],
      [0.02, 0.12, 0.166, 0.004],
      [0.13, 0.142, 0.196, 0.016],
      [0.22, 0.14, 0.206, 0.014],
      [0.32, 0.108, 0.194, 0],
      [0.375, 0.075, 0.135, -0.008],
      [0.41, 0.05, 0.085, -0.012]
    ],
    neck: [0.06, 0.056],
    head: 0.95,
    hair: [1.1, 1.1, -0.01, 0.9],
    tail: true,
    arm: { slv: [0.09, 0.08], ua: [0.069, 0.06], fa: [0.063, 0.042], hand: 0.06 },
    leg: { lang: [0.124, 0.086, 0.083, 0.062], kurz: [0.128, 0.117], skin: [0.1, 0.076, 0.079, 0.046] },
    foot: 0.92
  }
};

// ---- solids
function capsule(o, a, b, r1, r2, mat, n = 12, fa = false, fb = false) {
  const d = norm(sub(b, a)),
    k = [60, 30, 0],
    R = [],
    N = o.rnorm(d, n); // fa, fb: flat ends for hems
  for (const e of fa ? [0] : k) R.push(o.ring(add(a, mul(d, -r1 * Math.sin(rad(e)))), d, r1 * Math.cos(rad(e)), n));
  for (const e of fb ? [0] : [...k].reverse()) R.push(o.ring(add(b, mul(d, r2 * Math.sin(rad(e)))), d, r2 * Math.cos(rad(e)), n));
  const s = o.loft(R, mat, { dirs: [d], nr: R.map(() => N) });
  s.seg = [a, b];
  for (const f of s.F)
    if (f.cap) {
      const x = dot(f.n, d);
      if (!(x < 0 && fa) && !(x > 0 && fb)) f.vn = N;
    }
  return s;
}
function body(o, c, f, l, u, list, mat, n = 16) {
  return o.loft(
    list.map(([h, rx, ry, sx = 0]) =>
      Array.from({ length: n }, (_, i) => {
        const t = ((i + 0.5) / n) * 2 * Math.PI;
        return add(add(c, mul(u, h)), add(mul(f, sx + rx * Math.cos(t)), mul(l, ry * Math.sin(t))));
      })
    ),
    mat,
    { dirs: [u], smooth: true }
  );
}
// trunk halves are shaded like one tube: the axial part of the normals is mostly removed, so chest and belly share their tone borders
function tubeShade(s, u, k) {
  for (const f of s.F)
    f.vn = f.vn.map(q => {
      const x = dot(q, u);
      return norm(sub(q, mul(u, x * (typeof k === 'function' ? k(x) : k))));
    });
  return s;
}
function cut(s, p, n) {
  // keep the half of a convex solid with (q-p)*n<=0
  const F = [],
    rim = [];
  for (const { f, n: m, vn } of s.F) {
    const o = [],
      w = vn ? [] : null;
    for (let i = 0; i < f.length; i++) {
      const j = (i + 1) % f.length,
        a = f[i],
        b = f[j],
        A = dot(sub(a, p), n),
        B = dot(sub(b, p), n);
      if (A <= 0) {
        o.push(a);
        w && w.push(vn[i]);
      }
      if (A <= 0 !== B <= 0) {
        const t = A / (A - B),
          q = add(a, mul(sub(b, a), t));
        o.push(q);
        w && w.push(add(mul(vn[i], 1 - t), mul(vn[j], t)));
        rim.push(q);
      }
    }
    if (o.length > 2) F.push({ f: o, n: m, ...(w ? { vn: w } : {}) });
  }
  if (rim.length) {
    const c = mean(rim),
      x = norm(sub(rim[0], c)),
      y = cross(n, x);
    rim.sort((a, b) => Math.atan2(dot(sub(a, c), y), dot(sub(a, c), x)) - Math.atan2(dot(sub(b, c), y), dot(sub(b, c), x)));
    F.push({ f: rim, n });
  }
  s.F = F;
  s.pts = F.flatMap(q => q.f);
  return s;
}

// ---- two bone inverse kinematics; pole = direction the elbow or knee points to
const miss = { max: 0, what: '' };
function ik(S, T, a, b, pole, tag = '') {
  let d = sub(T, S),
    D = len(d);
  const u = norm(d),
    lim = a + b - 0.004;
  if (D > lim) {
    if (D - lim > miss.max) {
      miss.max = D - lim;
      miss.what = tag;
    }
    D = lim;
  }
  const x = (a * a - b * b + D * D) / (2 * D),
    h = Math.sqrt(Math.max(0, a * a - x * x));
  const p = norm(sub(pole, mul(u, dot(pole, u))));
  return [add(add(S, mul(u, x)), mul(p, h)), add(S, mul(u, D))];
}

const DEF = {
  pel: [0, 0.97],
  lean: 0,
  bend: 0,
  twist: 0,
  foot: [0, 0.15, 0],
  pitch: 0,
  toe: 8,
  knee: [1, 0.12, 0.1],
  elb: [-0.6, 0.35, -0.5],
  arm: null,
  hand: null,
  grip: null
};
const yawV = (y, p) => {
  const c = Math.cos(rad(y)),
    s = Math.sin(rad(y));
  return [p[0] * c - p[1] * s, p[0] * s + p[1] * c, p[2]];
};
// torso from a world pose: hips -> spine joint -> shoulder centre. `lean` is the direction hips->shoulders, `bend` (+ = rounded forward) splits it on both halves,
// so a pose keeps its shoulders (and hands) when bend is added.
function torso(W, b) {
  const L = b.len,
    z = b.size,
    V = p => yawV(W.yaw, p),
    k = L.sp1 + L.sp2,
    a1 = rad(W.lean - (W.bend * L.sp2) / k),
    a2 = rad(W.lean + (W.bend * L.sp1) / k),
    tw = rad(W.twist);
  const up = a => [Math.sin(a), 0, Math.cos(a)],
    fw = a => [Math.cos(a), 0, -Math.sin(a)],
    u1 = up(a1),
    f1 = fw(a1),
    u2 = up(a2),
    f2 = fw(a2);
  const l2 = add(mul([0, 1, 0], Math.cos(tw)), mul(f2, -Math.sin(tw))),
    g2 = add(mul(f2, Math.cos(tw)), mul([0, 1, 0], Math.sin(tw)));
  const sp = add(W.pel, V(mul(u1, L.sp1 * z))),
    shc = add(sp, V(mul(u2, L.sp2 * z)));
  const T = { pel: W.pel, sp, shc, u1: V(u1), f1: V(f1), u2: V(u2), f2: V(f2), g2: V(g2), l2: V(l2), lh: V([0, 1, 0]), fr: V([1, 0, 0]) };
  T.T = q => add(shc, add(add(mul(T.f2, q[0] * z), mul(T.l2, q[1] * z)), mul(T.u2, q[2] * z)));
  T.sh = g => add(shc, mul(T.l2, L.sh * z * g));
  return T;
}

// ---- exercise pose (local, size 1) -> world pose (item space, then room through X=xform(item)). Same data for both bodies:
// free poses scale from the floor, seated or lying ones from the support height ex.z0; hands = fixed grip points of a machine
function toWorld(PL, PR, ex, b, { X = null, hands = null } = {}) {
  const z = b.size,
    z0 = ex.z0 || 0,
    yaw = ex.yaw || 0,
    o = [(ex.pos || [0, 0])[0], (ex.pos || [0, 0])[1], ex.z || 0];
  const fit = p => add(o, yawV(yaw, [p[0] * z, p[1] * z, z0 + (p[2] - z0) * z])),
    P = PL;
  const W = {
    z,
    yaw,
    pel: fit([P.pel[0], P.side || 0, P.pel[1]]),
    lean: P.lean,
    bend: P.bend,
    twist: P.twist,
    head: P.head ?? P.lean * 0.4,
    sd: {},
    gz: P.air ? -9 : o[2]
  };
  const T = torso(W, b);
  for (const g of [-1, 1]) {
    const Q = g > 0 ? PL : PR,
      m = q => [q[0], q[1] * g, q[2]],
      j = {};
    j.foot = ex.hang ? fit([Q.foot[0], Q.foot[1] * g, Q.foot[2]]) : add(o, yawV(yaw, [Q.foot[0] * z, Q.foot[1] * g * z, Q.foot[2] * z]));
    j.fyaw = yaw + Q.toe * g;
    j.pitch = Q.pitch;
    j.knee = yawV(yaw, m(Q.knee));
    if (hands || Q.hand) {
      j.hand = hands ? hands[g > 0 ? 1 : 0] : ex.frame === 'torso' ? T.T(m(Q.hand)) : fit(m(Q.hand));
      j.elb = yawV(yaw, m(Q.elb));
    } else {
      const [fl, ab, el] = Q.arm.map(rad),
        d0 = [0, Math.sin(ab) * g, -Math.cos(ab)],
        r = q => [q[0] * Math.cos(fl) - q[2] * Math.sin(fl), q[1], q[0] * Math.sin(fl) + q[2] * Math.cos(fl)];
      const d = yawV(yaw, r(d0)),
        f = yawV(yaw, r([1, 0, 0])),
        S = T.sh(g),
        e = add(S, mul(d, b.len.ua * z)),
        fa = add(mul(d, Math.cos(el)), mul(f, Math.sin(el)));
      j.hand = add(e, mul(fa, b.len.fa * z));
      const u = norm(sub(j.hand, S)),
        q = sub(d, mul(u, dot(d, u)));
      j.elb = len(q) < 0.03 ? yawV(yaw, [-1, 0, 0]) : norm(q);
    }
    const ham = Q.grip === 'ham';
    j.grip = Q.grip && !ham ? norm(yawV(yaw, m(Q.grip))) : null;
    if (ham) j.grip = norm(cross(norm(sub(j.hand, ik(T.sh(g), j.hand, b.len.ua * z, b.len.fa * z, j.elb)[0])), T.lh));
    W.sd[g] = j;
  }
  return X ? moveW(W, X) : W;
}
const moveW = (W, X) => {
  const q = j => ({
    ...j,
    foot: X.p(j.foot),
    fyaw: j.fyaw + X.yaw,
    knee: X.v(j.knee),
    hand: X.p(j.hand),
    elb: X.v(j.elb),
    grip: j.grip && X.v(j.grip)
  });
  return { ...W, yaw: W.yaw + X.yaw, pel: X.p(W.pel), sd: { 1: q(W.sd[1]), [-1]: q(W.sd[-1]) } };
};
const angMix = (a, b, t) => {
  let d = ((((b - a) % 360) + 540) % 360) - 180;
  return a + d * t;
};
function blendW(A, B, t) {
  const n = k => lerp(A[k], B[k], t),
    W = {
      z: A.z ?? B.z,
      yaw: angMix(A.yaw, B.yaw, t),
      pel: lerp3(A.pel, B.pel, t),
      lean: n('lean'),
      bend: n('bend'),
      twist: n('twist'),
      head: n('head'),
      gz: n('gz'),
      sd: {}
    };
  for (const g of [-1, 1]) {
    const a = A.sd[g],
      b = B.sd[g];
    let ga = a.grip,
      gb = b.grip;
    if (ga && gb && dot(ga, gb) < 0) gb = mul(gb, -1);
    W.sd[g] = {
      foot: lerp3(a.foot, b.foot, t),
      fyaw: angMix(a.fyaw, b.fyaw, t),
      pitch: lerp(a.pitch, b.pitch, t),
      knee: lerp3(a.knee, b.knee, t),
      hand: lerp3(a.hand, b.hand, t),
      elb: lerp3(a.elb, b.elb, t),
      grip: ga && gb ? norm(lerp3(ga, gb, t)) : t < 0.5 ? ga : gb
    };
  }
  return W;
}

// ---- world pose -> joints
function solve(W, b) {
  const z = b.size,
    L = b.len,
    T = torso(W, b),
    V = p => yawV(W.yaw, p),
    hd = rad(W.head),
    uh = V([Math.sin(hd), 0, Math.cos(hd)]),
    fh = V([Math.cos(hd), 0, -Math.sin(hd)]);
  const J = {
    ...T,
    b,
    uh,
    fh,
    neck: add(T.shc, mul(T.u2, 0.05 * z)),
    head: add(add(T.shc, mul(T.u2, 0.1 * z)), mul(uh, 0.17 * z)),
    sd: {}
  };
  for (const g of [-1, 1]) {
    const Q = W.sd[g],
      j = {};
    j.s = T.sh(g);
    j.h = add(W.pel, mul(T.lh, L.hip * z * g));
    [j.e, j.w] = ik(j.s, Q.hand, L.ua * z, L.fa * z, Q.elb, 'arm');
    const pc = Math.cos(rad(Q.pitch)),
      pn = Math.sin(rad(Q.pitch)),
      fz = Math.max(Q.foot[2], (Q.gz ?? W.gz) + Math.max(0.2 * pn, -0.1 * pn) * z * b.foot + 0.1 * z * pc - L.ank * z); // sole never below the ground
    [j.k, j.a] = ik(j.h, [Q.foot[0], Q.foot[1], fz + L.ank * z], L.th * z, L.shn * z, Q.knee, 'leg');
    const tf = [Math.cos(rad(Q.fyaw)), Math.sin(rad(Q.fyaw)), 0];
    j.ff = add(mul(tf, pc), [0, 0, -pn]);
    j.fu = add(mul(tf, pn), [0, 0, pc]);
    j.fl = [-tf[1], tf[0], 0];
    j.grip = Q.grip || norm(sub(j.w, j.e));
    J.sd[g] = j;
  }
  return J;
}

// ---- joints -> solids, each with an id for the order rules. lag = head offset a moment ago (moves the ponytail)
const SOLE = [
  [-0.105, -0.03],
  [-0.075, -0.058],
  [0.02, -0.062],
  [0.13, -0.07],
  [0.195, -0.055],
  [0.225, -0.022],
  [0.225, 0.022],
  [0.195, 0.055],
  [0.13, 0.07],
  [0.02, 0.062],
  [-0.075, 0.058],
  [-0.105, 0.03]
];
const ANK = [
  [-0.09, -0.024],
  [-0.07, -0.046],
  [-0.03, -0.054],
  [0.01, -0.052],
  [0.045, -0.04],
  [0.062, -0.016],
  [0.062, 0.016],
  [0.045, 0.04],
  [0.01, 0.052],
  [-0.03, 0.054],
  [-0.07, 0.046],
  [-0.09, 0.024]
];
const HEAD = [
  [-0.19, 0.055, 0.05, 0.035],
  [-0.165, 0.1, 0.09, 0.02],
  [-0.1, 0.14, 0.128, 0.005],
  [0, 0.158, 0.145],
  [0.08, 0.152, 0.14],
  [0.14, 0.118, 0.108],
  [0.185, 0.06, 0.055]
];
function build(J, out = { pants: 'lang' }, lag = [0, 0, 0]) {
  const o = new Builder(),
    b = J.b,
    z = b.size,
    long = out.pants !== 'kurz',
    sc = (l, q = 1) => l.map(([h, x, y, s = 0]) => [h * z * q, x * z * q, y * z * q, s * z * q]);
  const tag = (s, id, g = 0, grp, chain) => {
    s.id = id;
    s.g = g;
    s.grp = grp;
    s.fig = true;
    s.live = true;
    if (chain) s.chain = chain + g;
    return s;
  };
  tag(body(o, J.pel, J.f1, J.lh, J.u1, sc(b.pel), 'pants'), 'pel');
  tag(tubeShade(body(o, J.pel, J.f1, J.lh, J.u1, sc(b.belly), 'shirt'), J.u1, 0.92), 'belly', 0, 0, 'to');
  tag(
    tubeShade(body(o, J.sp, J.g2, J.l2, J.u2, sc(b.chest), 'shirt'), J.u2, x => (x < 0 ? 0.75 : 0)),
    'chest',
    0,
    0,
    'to'
  );
  tag(capsule(o, J.neck, add(J.neck, mul(J.uh, 0.12 * z)), b.neck[0] * z, b.neck[1] * z, 'skin', 10), 'neck');
  const hs = b.head * z,
    hl = HEAD.map(q => q.map(x => x * hs)),
    p = add(J.head, mul(J.uh, 0.035 * hs)),
    n = norm(add(mul(J.uh, b.hair[3]), mul(J.fh, -0.62)));
  tag(cut(body(o, J.head, J.fh, J.lh, J.uh, hl, 'skin'), p, n), 'head');
  tag(
    cut(
      body(
        o,
        J.head,
        J.fh,
        J.lh,
        J.uh,
        hl.map(([h, x, y, s = 0]) => [h * b.hair[0] + 0.004, x * b.hair[1], y * b.hair[1], s + b.hair[2]]),
        'hair'
      ),
      add(p, mul(n, 0.001)),
      mul(n, -1)
    ),
    'hair'
  );
  if (b.tail) {
    const at = add(J.head, add(mul(J.uh, 0.045 * z), mul(J.fh, -0.15 * z))),
      q1 = add(at, add(mul(J.fh, -0.085 * z), mul(J.uh, -0.005 * z)));
    const down = norm(add(add([0, 0, -1], mul(J.fh, -0.16)), mul([lag[0], lag[1], lag[2] * 0.6], 2.4))),
      q2 = add(q1, mul(down, 0.13 * z)),
      q3 = add(q2, mul(norm(add(down, mul([lag[0], lag[1], 0], 1.6))), 0.13 * z));
    tag(capsule(o, at, q1, 0.032 * z, 0.04 * z, 'tie', 8), 'tail', 0);
    const t1 = tag(capsule(o, q1, q2, 0.056 * z, 0.052 * z, 'hair', 10), 'tail', 1),
      t2 = tag(capsule(o, q2, q3, 0.052 * z, 0.022 * z, 'hair', 10), 'tail', 2);
    t1.chain = t2.chain = 'ta';
  }
  for (const g of [-1, 1]) {
    const j = J.sd[g],
      at = (a, b, t) => add(a, mul(sub(b, a), t)),
      A = b.arm,
      G = b.leg,
      r = x => x * z;
    tag(capsule(o, at(j.s, j.e, 0.56), j.e, r(A.ua[0]), r(A.ua[1]), 'skin', 12, true), 'ua', g, 'arm', 'ar');
    tag(capsule(o, j.s, at(j.s, j.e, 0.56), r(A.slv[0]), r(A.slv[1]), 'shirt', 12, false, true), 'slv', g, 'arm');
    tag(capsule(o, j.e, at(j.e, j.w, 0.84), r(A.fa[0]), r(A.fa[1]), 'skin'), 'fa', g, 'arm', 'ar');
    tag(capsule(o, add(j.w, mul(j.grip, -0.03 * z)), add(j.w, mul(j.grip, 0.03 * z)), r(A.hand), r(A.hand), 'skin', 10), 'hand', g, 'arm');
    if (long) {
      tag(capsule(o, j.h, j.k, r(G.lang[0]), r(G.lang[1]), 'pants'), 'sho', g, 'leg', 'le');
      tag(capsule(o, j.k, at(j.k, j.a, 0.93), r(G.lang[2]), r(G.lang[3]), 'pants', 12, false, true), 'shn', g, 'leg', 'le');
    } else {
      tag(capsule(o, at(j.h, j.k, 0.62), j.k, r(G.skin[0]), r(G.skin[1]), 'skin', 12, true), 'th', g, 'leg', 'le');
      tag(capsule(o, j.h, at(j.h, j.k, 0.66), r(G.kurz[0]), r(G.kurz[1]), 'pants', 12, false, true), 'sho', g, 'leg');
      tag(capsule(o, j.k, j.a, r(G.skin[2]), r(G.skin[3]), 'skin'), 'shn', g, 'leg', 'le');
    }
    const f = b.foot * z,
      q = (l, k, h) => l.map(([x, y]) => add(add(add(j.a, mul(j.ff, x * f * k)), mul(j.fl, y * f * k)), mul(j.fu, h * z)));
    tag(o.loft([q(SOLE, 1.0, -0.1), q(SOLE, 1.03, -0.066)], 'sole', { dirs: [j.fu] }), 'sole', g, 'leg');
    const mid = SOLE.map(([x, y]) => [x > 0.1 ? x * 0.9 : x, y * 0.93]);
    tag(o.loft([q(SOLE, 0.985, -0.066), q(mid, 0.985, -0.03), q(ANK, 1, 0.04)], 'shoe', { dirs: [j.fu], smooth: true }), 'foot', g, 'leg');
  }
  return o.s;
}

// ---- order rules inside the figure; everything else goes through the separating planes
const V = norm([1, 1, 1]);
function rule(a, b) {
  // >0: a in front
  const same = a.g === b.g,
    is = (x, y) => a.id === x && b.id === y;
  if (same && (is('slv', 'ua') || is('sho', 'th'))) return dot(norm(sub(b.seg[1], b.seg[0])), V) > 0 ? -1 : 1;
  const j = p => {
    const d = dot(sub(mean(a.pts), p), V) - dot(sub(mean(b.pts), p), V);
    return d >= 0 ? 1 : -1;
  };
  if (same && (is('ua', 'fa') || is('fa', 'hand') || is('th', 'shn') || is('sho', 'shn'))) return j(b.seg[0]);
  if (same && is('shn', 'foot')) return 1;
  if (same && is('shn', 'sole')) return 1;
  if (is('pel', 'sho')) return dot(sub(b.seg[1], b.seg[0]), V) > 0.02 ? -1 : 1;
  if (is('belly', 'pel') || is('chest', 'belly') || is('chest', 'pel')) return j([0, 0, 0]);
  if (is('belly', 'sho')) return dot(sub(mean(a.pts), mean(b.pts)), V) > 0 ? 1 : -1;
  if (is('chest', 'neck')) return dot(sub(b.seg[1], b.seg[0]), V) > 0 ? -1 : 1;
  if (is('head', 'neck') || is('hair', 'neck')) return 1;
  if (a.id === 'tail' && b.id === 'tail') return j([0, 0, 0]);
  const grip = (b.id === 'handle' && (b.g === a.g || !b.g)) || (b.id === 'bar' && b.thin);
  if (a.id === 'hand' && grip) return 1;
  if (a.id === 'fa' && grip && len(sub(a.seg[1], closest(a.seg, [b.a, b.b])[1])) < 0.12)
    return dot(sub(a.seg[0], a.seg[1]), V) > 0 ? 1 : -1;
  if (a.seg && b.seg && a.fig && b.fig && a.id !== 'tail' && b.id !== 'tail') {
    const [p, q] = closest(a.seg, b.seg);
    const d = dot(sub(p, q), V);
    if (Math.abs(d) > 0.004) return d > 0 ? 1 : -1;
  }
  return 0;
}
function closest([p1, q1], [p2, q2]) {
  const d1 = sub(q1, p1),
    d2 = sub(q2, p2),
    r = sub(p1, p2),
    a = dot(d1, d1),
    e = dot(d2, d2),
    f = dot(d2, r),
    c = dot(d1, r),
    b = dot(d1, d2),
    D = a * e - b * b,
    cl = x => Math.max(0, Math.min(1, x));
  let s = D > 1e-9 ? cl((b * f - c * e) / D) : 0.5,
    t = (b * s + f) / e;
  if (t < 0) {
    t = 0;
    s = cl(-c / a);
  } else if (t > 1) {
    t = 1;
    s = cl((b - c) / a);
  }
  return [add(p1, mul(d1, s)), add(p2, mul(d2, t))];
}

// ---- things in the hands; the same solid lies in the rack, so nothing jumps when it is picked up
function dumbbell(o, c, ax, g = 0, r = 0.122, hw = 0.09, w = 0.128) {
  ax = norm(ax);
  const p = t => add(c, mul(ax, t));
  for (const s of [-1, 1]) {
    const h = o.caps(
      o.rod(p(s * hw), p(s * (hw + w)), r, 'dbell', r, 8),
      [
        [r * 0.64, 'dcap:1'],
        [r * 0.46, 'dbell:2']
      ],
      14
    );
    h.id = 'dhead';
    h.g = g;
  }
  const k = o.rod(p(-hw), p(hw), 0.034, 'steel', 0.034, 10);
  k.id = 'handle';
  k.g = g;
}
export {
  body,
  cut,
  tubeShade,
  SOLE,
  ANK,
  HEAD,
  BODIES,
  DEF,
  toWorld,
  moveW,
  blendW,
  torso,
  solve,
  build,
  rule,
  closest,
  dumbbell,
  capsule,
  miss,
  rad,
  lerp,
  lerp3,
  yawV,
  angMix
};
