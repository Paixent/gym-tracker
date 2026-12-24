// Walking with planted feet: footprints are fixed in the room, the hips glide over them, legs follow by IK. Nothing can slide.
// Time runs in steps: footprint m lands at tau=m, its foot swings from m-1+DS to m (DS = share with both feet on the floor).
import { add, sub, mul, norm, len, dot, cross } from './engine.js';
import { torso, yawV, angMix, rad, lerp } from './figure.js';
import { curve } from './path.js';
const DS = 0.2,
  sm = t => {
    t = Math.max(0, Math.min(1, t));
    return t * t * (3 - 2 * t);
  },
  cl = (t, a = 0, b = 1) => Math.max(a, Math.min(b, t));
const side = (p, yaw, g, w) => {
  const v = yawV(yaw, [0, g * w, 0]);
  return [p[0] + v[0], p[1] + v[1]];
};
const ease = t => 0.45 * sm(t) + 0.55 * cl(t); // turns on the spot: feet must not fall behind by half a turn
const wrap = d => (((d % 360) + 540) % 360) - 180;
// plan: walk along a polyline from a stance to a stance. from/to = {p:[x,y],yaw,feet?:{1:{p:[x,y,z],yaw},-1:{..}}}
export function planWalk(P, from, to, b, { step = 0.74, wide = 0.095, ground = () => 0 } = {}) {
  const z = b.size,
    C = curve(P),
    n = Math.max(1, Math.round(C.D / (step * z))),
    L = C.D / n,
    w = wide * z;
  const y0 = C.yaw(0),
    y1 = C.yaw(C.D),
    d0 = wrap(y0 - from.yaw),
    d1 = wrap(to.yaw - y1),
    t0 = Math.abs(d0) > 50 ? Math.ceil(Math.abs(d0) / 62) : 0,
    t1 = Math.abs(d1) > 50 ? Math.ceil(Math.abs(d1) / 62) : 0;
  const stance = s =>
      s.feet || {
        1: { p: [...side(s.p, s.yaw, 1, w * 1.5), ground(...s.p)], yaw: s.yaw + 8 },
        [-1]: { p: [...side(s.p, s.yaw, -1, w * 1.5), ground(...s.p)], yaw: s.yaw - 8 }
      },
    F0 = stance(from),
    F1 = stance(to);
  const M = t0 + n + 1 + t1,
    q = to.settle || C.at(C.D); // settle = body place after the last turn
  const s = t => (t <= 0 ? 0 : t < 1 ? (L * t * t) / 2 : t <= n ? (t - 0.5) * L : t < n + 1 ? C.D - (L * (n + 1 - t) ** 2) / 2 : C.D);
  const h = x => {
    let y = C.yaw(x);
    if (!t0) {
      const k = 1 - sm(x / 0.7);
      y += wrap(from.yaw - y) * k;
    }
    if (!t1) {
      const k = sm((x - C.D + 0.7) / 0.7);
      y += wrap(to.yaw - y) * k;
    }
    return y;
  };
  const body = t => {
    if (t < t0) {
      const k = ease(t / t0);
      return [...C.at(0), from.yaw + d0 * k];
    }
    if (t <= t0 + n + 1) {
      const x = s(t - t0);
      return [...C.at(x), h(x)];
    }
    const k = ease((t - t0 - n - 1) / Math.max(1, t1)),
      e = C.at(C.D);
    return [e[0] + (q[0] - e[0]) * k, e[1] + (q[1] - e[1]) * k, y1 + d1 * k];
  };
  let g = (t0 ? d0 : t1 ? d1 : 1) > 0 ? 1 : -1;
  const steps = [];
  for (let m = 1; m <= M; m++, g = -g) {
    let c, y;
    if (m <= t0) {
      c = C.at(0);
      y = from.yaw + (d0 * m) / t0;
    } else if (m <= t0 + n + 1) {
      const x = Math.min(C.D, (m - t0) * L);
      c = C.at(x);
      y = h(x);
    } else {
      const k = (m - t0 - n - 1) / t1,
        e = C.at(C.D);
      c = [e[0] + (q[0] - e[0]) * k, e[1] + (q[1] - e[1]) * k];
      y = y1 + d1 * k;
    }
    if (m > M - 2) steps.push({ g, p: F1[g].p, yaw: F1[g].yaw });
    else {
      const p = side(c, y, g, w);
      steps.push({ g, p: [...p, ground(...p)], yaw: y });
    }
  }
  // directions of the feet count on without a jump at 180 degrees, so a foot always turns the same way round as the body
  const U = [body(0)[2]];
  for (let i = 1; i <= M * 4; i++) U.push(U[i - 1] + wrap(body(i / 4)[2] - U[i - 1]));
  const turn = t => {
    const u = U[Math.max(0, Math.min(M * 4, Math.floor(t * 4)))];
    return u + wrap(body(t)[2] - u);
  };
  const near = (o, t) => {
    const y = turn(t);
    return { ...o, yaw: y + wrap(o.yaw - y) };
  };
  steps.forEach((o, i) => {
    steps[i] = near(o, i + 1);
  });
  for (const g of [1, -1]) F0[g] = near(F0[g], 0);
  return { F0, steps, body, turn, M, z0: ground(...from.p), speed: n > 1 ? 1 : 0.6 };
}
// world pose at tau. carry = dumbbells in the hands
export function walkPose(plan, tau, b, { carry = false } = {}) {
  const z = b.size,
    { steps, F0, M, body } = plan;
  tau = cl(tau, 0, M);
  const [x, y] = body(tau),
    yaw = plan.turn(tau),
    env = sm(Math.min(tau, M - tau) / 0.9) * plan.speed;
  // ground under the hips follows the weight from one footprint to the next
  let gz = plan.z0,
    before = plan.z0;
  for (let m = 1; m <= M; m++) {
    const h = steps[m - 1].p[2],
      up = h > before,
      a = up ? m - 0.12 : m - 0.55;
    if (tau > a && h !== before) gz = lerp(gz, h, sm((tau - a) / (up ? 0.85 : 0.95)));
    before = h;
  }
  const W = { yaw, pel: [0, 0, 0], lean: 4 * env, bend: 3 * env, twist: 0, head: 1, gz: 0, sd: {} };
  let sup = 0;
  for (const g of [-1, 1]) {
    let i = -1;
    for (let m = 1; m <= M; m++) if (steps[m - 1].g === g && m <= tau) i = m;
    let nx = 0;
    for (let m = Math.max(1, i + 1); m <= M; m++)
      if (steps[m - 1].g === g) {
        nx = m;
        break;
      }
    const A = i > 0 ? steps[i - 1] : F0[g],
      B = nx ? steps[nx - 1] : null,
      j = {};
    const reach = (P, Q) => cl(Math.hypot(P.p[0] - Q.p[0], P.p[1] - Q.p[1]) / (1.2 * z)),
      hUp = B ? 34 * reach(A, B) + (Math.abs(B.p[2] - A.p[2]) > 0.1 ? 14 : 0) : 0,
      before = i > 2 ? steps[i - 3] : F0[g],
      hIn = i > 0 ? -15 * reach(before, A) : 0;
    const pose = (F, th) => {
      const P = th > 0 ? 0.17 : -0.1,
        f = (P - (P * Math.cos(rad(th)) - 0.1 * Math.sin(rad(th)))) * z,
        u = (P * Math.sin(rad(th)) + 0.1 * Math.cos(rad(th)) - 0.1) * z,
        d = yawV(F.yaw, [f, 0, 0]);
      return [F.p[0] + d[0], F.p[1] + d[1], F.p[2] + Math.max(0, u)];
    };
    const ss = nx ? nx - 1 + DS : 1e9;
    if (tau < ss) {
      let th = i > 0 ? hIn * (1 - sm((tau - i) / 0.16)) : 0;
      if (B) th += hUp * sm((tau - ss + 0.42) / 0.42) ** 1.4;
      j.foot = pose(A, th);
      j.pitch = th;
      j.fyaw = A.yaw;
      j.gz = A.p[2];
    } else {
      const u = (tau - ss) / (1 - DS),
        e = 0.5 * sm(u) + 0.5 * (u < 1 ? u : 1),
        hE = -15 * reach(A, B),
        p = pose(A, hUp),
        q = pose(B, hE),
        dz = B.p[2] - A.p[2],
        lift = (0.055 + 0.045 * reach(A, B) + Math.abs(dz) * 0.32) * z * Math.sin(Math.PI * Math.min(1, u * 1.05)) ** 0.9;
      const kz = dz > 0 ? sm(u * 1.7) : sm(u * 1.7 - 0.7);
      j.foot = [lerp(p[0], q[0], e), lerp(p[1], q[1], e), lerp(p[2] - A.p[2], q[2] - B.p[2], e) + A.p[2] + dz * kz + lift];
      j.pitch = u < 0.28 ? lerp(hUp, hUp * 1.35, sm(u / 0.28)) : lerp(hUp * 1.35, hE, sm((u - 0.28) / 0.62));
      j.fyaw = lerp(A.yaw, B.yaw, sm(u));
      j.gz = Math.min(A.p[2], B.p[2]) - 1;
    }
    j.knee = yawV(yaw + (j.fyaw - yaw) * 0.5, [1, 0.06 * g, 0.1]);
    W.sd[g] = j;
  }
  const sway = (() => {
    const m = Math.floor(tau),
      a = m > 0 ? steps[m - 1].g : 0,
      b = m < M ? steps[m].g : 0;
    return -Math.cos(Math.PI * (tau - m)) * 0 + (m < M ? -b : 0) * Math.sin(Math.PI * cl(tau - m));
  })();
  const sv = yawV(yaw, [0, sway * 0.022 * z * env, 0]),
    bob = (-0.016 - 0.016 * Math.cos(2 * Math.PI * (tau - 0.1))) * env;
  W.pel = [x + sv[0], y + sv[1], gz + (0.965 + bob) * z];
  // arms swing against the legs
  const ph = (() => {
    const m = Math.floor(tau),
      g = m > 0 ? steps[Math.min(M, m) - 1].g : -steps[0].g;
    return Math.cos(Math.PI * (tau - m)) * g;
  })(); // +1: left foot in front
  W.twist = -7 * ph * env;
  const T = torso(W, b);
  for (const g of [-1, 1]) {
    const s = -ph * g * env,
      arm = carry ? [2 + 5 * s, 13, 12] : [3 + 21 * s, 9, 14 + 12 * env + 10 * Math.max(0, s)];
    Object.assign(W.sd[g], fkArm(T, yaw, b, g, arm));
    W.sd[g].grip = carry ? norm(yawV(yaw, [1, -0.1 * g, 0])) : null;
  }
  return W;
}
export function fkArm(T, yaw, b, g, arm) {
  const z = b.size,
    [fl, ab, el] = arm.map(rad),
    d0 = [0, Math.sin(ab) * g, -Math.cos(ab)],
    r = q => [q[0] * Math.cos(fl) - q[2] * Math.sin(fl), q[1], q[0] * Math.sin(fl) + q[2] * Math.cos(fl)];
  const d = yawV(yaw, r(d0)),
    f = yawV(yaw, r([1, 0, 0])),
    S = T.sh(g),
    e = add(S, mul(d, b.len.ua * z)),
    hand = add(e, mul(add(mul(d, Math.cos(el)), mul(f, Math.sin(el))), b.len.fa * z)),
    u = norm(sub(hand, S)),
    q = sub(d, mul(u, dot(d, u)));
  return { hand, elb: len(q) < 0.03 ? yawV(yaw, [-1, 0, 0]) : norm(q) };
}
export { side, wrap, sm };
