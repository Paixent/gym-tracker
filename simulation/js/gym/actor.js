// The person in the gym: comes in through the door, walks to a station, trains, puts things back, goes on or goes home.
// Everything is a queue of segments { n seconds, f(t) -> state }. When the queue is empty the next plan is made.
import { DEF, BODIES, toWorld, blendW, solve, torso } from './figure.js';
import { planWalk, walkPose } from './walk.js';
import { EX, STAND } from './exercises.js';
import { poseW, dataW, mountW, curveW, sm } from './play.js';
import { accessOf } from './gym.js';
import { rackDb, DB_SMALL, KB, RING } from './objects.js';
import { BAR0 } from './machines.js';
import { choose } from './match.js';
export const ITEM_DE = {
  matte: 'Matte',
  pflanze: 'Pflanze',
  kettlebells: 'Kettlebells',
  sprungbox: 'Sprungbox',
  wasserspender: 'Wasserspender',
  kurzhanteln: 'Kurzhanteln',
  flachbank: 'Flachbank',
  langhantel: 'Langhantel',
  hantelregal: 'Hantelregal',
  spinning_rad: 'Spinning-Rad',
  laufband: 'Laufband',
  rudergeraet: 'Rudergerät',
  brustpresse: 'Brustpresse',
  latzug: 'Latzug',
  beinpresse: 'Beinpresse',
  power_rack: 'Power Rack',
  kabelzug: 'Kabelzug',
  boxring: 'Boxring',
  musikanlage: 'Musikanlage'
};
const TS = 0.43,
  feetOf = W => ({ 1: { p: [...W.sd[1].foot], yaw: W.sd[1].fyaw }, [-1]: { p: [...W.sd[-1].foot], yaw: W.sd[-1].fyaw } }),
  clone = W => ({ ...W, pel: [...W.pel], sd: { 1: { ...W.sd[1] }, [-1]: { ...W.sd[-1] } } });
export class Actor {
  constructor(emit) {
    this.emit = emit;
    this.q = [];
    this.t = 0;
    this.on = false;
    this.at = null;
    this.hold = null;
    this.door = 0;
    this.last = '';
    this.count = 0;
    this.training = null;
    this.b = BODIES.mann;
    this.seed = 7;
    this.force = null;
    this.bob = 0; // 0 to 1 in time with the music, 0 = no music
  }
  rnd() {
    this.seed = (this.seed * 16807) % 2147483647;
    return this.seed / 2147483647;
  }
  setBody(name) {
    this.b = BODIES[name] || BODIES.mann;
    if (this.q.length || this.at) this.reset();
  }
  /** new furniture: whoever is inside stands on the nearest free place and plans again */
  setGym(gym, machines) {
    this.gym = gym;
    this.m = machines;
    if (this.at) this.reset();
  }
  reset() {
    this.q.length = 0;
    this.hold = null;
    this.t = 0;
    if (!this.at || this.at.out) {
      this.at = null;
      return;
    }
    const p = this.gym.spot(this.at.p, 0.4) || this.gym.inDoor();
    this.at = this.standing(p, this.at.yaw || 0);
  }
  /** null = go home; inside = stand in the middle right away instead of coming through the door */
  setTraining(t, inside = false) {
    const same = t && this.training && t.exerciseId === this.training.exerciseId && t.equipment === this.training.equipment;
    this.training = t ? { ...t } : null;
    if (same) return;
    this.soon = true;
    if (t && !this.at && !this.q.length) {
      if (inside) this.at = this.standing(this.gym.spot([this.gym.size[0] / 2, this.gym.size[1] / 2]) || this.gym.inDoor(), 45);
      else this.enter();
    }
  }
  get present() {
    return !!(this.at || this.q.length);
  }
  add(n, f, o = {}) {
    this.q.push({ n: Math.max(0.01, n), f, ...o });
  }
  // ---- poses
  stand(p, yaw, o = {}, z = 0) {
    const L = { ...DEF, ...STAND, foot: [0, 0.142, 0], arm: [3, 9, 14], ...o };
    return toWorld(L, L, { pos: p, yaw, z }, this.b);
  }
  standing(p, yaw, z = 0) {
    const W = this.stand(p, yaw, {}, z);
    return { p: [p[0], p[1]], yaw, W, z };
  }
  carryArms(W, kind) {
    if (!kind || kind === 'db') return W;
    const T = torso(W, this.b),
      q = kind === 'kb' ? [0.2, 0.035, -0.64] : [0.3, 0.085, -0.4];
    for (const g of [1, -1]) {
      W.sd[g].hand = T.T([q[0], q[1] * g, q[2]]);
      W.sd[g].elb = T.f2.map((v, i) => -v * 0.8 + T.l2[i] * g * 0.5 - T.u2[i] * 0.5);
      W.sd[g].grip = kind === 'kb' ? T.l2 : T.u2;
    }
    return W;
  }
  // ---- building blocks
  /** walks over a polyline to p, ends with the feet of endW (or a normal stance) */
  walk(P, yaw, { endW = null, ground = null } = {}) {
    const A = this.at,
      b = this.b,
      H = this.hold,
      kind = H ? (H.kind === 'db' ? 'db' : H.kind) : null,
      to = P[P.length - 1],
      W1 =
        endW ||
        this.stand(
          to,
          yaw,
          kind === 'db' ? { arm: [2, 13, 12], grip: [1, -0.1, 0], foot: [0, 0.16, 0] } : {},
          ground ? ground(to[0], to[1]) : 0
        );
    if (kind && kind !== 'db') this.carryArms(W1, kind);
    const pts = P.filter((q, i) => !i || Math.hypot(q[0] - P[i - 1][0], q[1] - P[i - 1][1]) > 0.02);
    if (pts.length < 2 || (pts.length === 2 && Math.hypot(pts[0][0] - pts[1][0], pts[0][1] - pts[1][1]) < 0.12)) {
      const W0 = A.W;
      this.add(0.5, t => ({ W: mountW([W0, W1], t / 0.5), hold: H }));
      this.at = { p: [to[0], to[1]], yaw, W: W1, z: ground ? ground(to[0], to[1]) : 0 };
      return;
    }
    const plan = planWalk(pts, { p: pts[0], yaw: A.yaw, feet: feetOf(A.W) }, { p: to, yaw, feet: feetOf(W1) }, b, ground ? { ground } : {}),
      n = plan.M * TS,
      W0 = A.W;
    plan.z0 = A.z || 0;
    this.add(
      n,
      t => {
        let W = walkPose(plan, t / TS, b, { carry: kind === 'db' });
        W = this.carryArms(W, kind);
        if (t < 0.3) W = this.softArms(W0, W, t / 0.3);
        if (t > n - 0.3) W = this.softArms(W, W1, (t - n + 0.3) / 0.3);
        return { W, hold: H, walk: true, z: W.gz };
      },
      { walk: true }
    );
    this.at = { p: [to[0], to[1]], yaw, W: W1, z: ground ? ground(to[0], to[1]) : 0 };
  }
  softArms(A, B, t) {
    return blendW(A, B, sm(t));
  }
  walkTo(p, yaw, o = {}) {
    const w = this.gym.way(this.at.p, p, o.soft);
    if (!w) return false;
    this.walk([this.at.p, ...w.slice(1), ...(o.then || [])], yaw, o);
    return true;
  }
  enter() {
    const { y } = this.gym.door,
      p = [-1.05, y];
    this.at = this.standing(p, 0);
    this.at.out = true;
    const W = this.at.W;
    this.add(0.38, () => ({ W, hidden: true, door: true }));
    this.walk([p, [0.62, y]], 0);
    this.q[this.q.length - 1].door = true;
  }
  leave() {
    const { y } = this.gym.door;
    if (!this.walkTo([0.55, y], 180, { then: [[-1.05, y]] })) {
      this.at = null;
      this.q.length = 0;
      return;
    }
    this.q[this.q.length - 1].leave = true;
    this.add(0.25, () => ({ W: this.at.W, hidden: true }), {
      end: () => {
        this.at = null;
      }
    });
  }
  idle(n) {
    const W = this.at.W;
    this.add(n, t => {
      const V = clone(W),
        s = Math.sin(t * 2.4);
      V.lean += 0.7 * s;
      V.pel[2] -= 0.004 * (1 + s) + 0.016 * this.bob;
      return { W: V, hold: this.hold };
    });
  }
  blendTo(W1, n) {
    const W0 = this.at.W,
      H = this.hold;
    this.add(n, t => ({ W: mountW([W0, W1], t / n), hold: H }));
    this.at = { ...this.at, W: W1 };
  }
  // ---- things to carry
  source(need) {
    const l = this.gym.items
      .filter(o => need.includes(o.item))
      .map(o => ({ o, a: accessOf(this.gym, o) }))
      .filter(s => s.a && s.a.ok);
    if (!l.length) return null;
    l.sort((a, b) => need.indexOf(b.o.item) - need.indexOf(a.o.item));
    return l[Math.floor(this.rnd() * l.length)].o;
  }
  /** where dumbbells or the kettlebell lie: centres in room space and the tags that disappear */
  pick(o, kind) {
    const m = this.m.get(o.id),
      X = m.X,
      L = m.level;
    if (o.item === 'kettlebells') return { m, tags: ['kb'], c: [X.p([KB.c[0], KB.c[1], 2.28 * KB.r])], x: KB.c[0], y: 1.24, level: L };
    if (o.item === 'kurzhanteln') {
      const d = L === 1 ? DB_SMALL[0] : [rackDb(2, 2, 0.28), rackDb(3, 2, 0.28)],
        ids = L === 1 ? [0, 1] : [2, 3],
        one = kind !== 'db';
      return {
        m,
        tags: one ? ['db' + ids[1]] : ids.map(i => 'db' + i),
        c: (one ? [d[1]] : d).map(q => X.p(q.c)),
        r: d.map(q => q.r),
        x: one ? d[1].c[0] : 0.5,
        y: 1.26,
        level: L
      };
    }
    // the rack is wide: take a pair one can stand in front of, something may stand next to the rack
    const one = kind !== 'db',
      placeX = ids => {
        const [u, v] = ids.map(i => rackDb(i, 6).c[0]);
        return one ? v : (u + v) / 2;
      },
      pairs = [
        [6, 7],
        [8, 9],
        [6, 7],
        ...(L > 1
          ? [
              [10, 11],
              [10, 11]
            ]
          : [])
      ].map(ids => {
        const p = X.p([placeX(ids), 1.22, 0]);
        return { ids, room: this.gym.reach([p[0], p[1]]) ? this.gym.clearance(p, 0.4) : -1 };
      }),
      most = Math.max(...pairs.map(q => q.room)),
      good = pairs.filter(q => q.room > Math.min(0.22, most) - 1e-6),
      ids = good[Math.floor(this.rnd() * good.length)].ids,
      d = ids.map(i => rackDb(i, 6));
    return {
      m,
      tags: one ? ['db' + ids[1]] : ids.map(i => 'db' + i),
      c: (one ? [d[1]] : d).map(q => X.p(q.c)),
      r: d.map(q => q.r),
      x: placeX(ids),
      y: 1.22,
      level: L
    };
  }
  poses(P, kind) {
    const X = P.m.X,
      p = X.p([P.x, P.y, 0]),
      yaw = X.yaw - 90,
      low = P.c[0][2] < 0.5,
      at = this.stand([p[0], p[1]], yaw, { foot: [0, 0.16, 0] }),
      reach = this.stand([p[0], p[1]], yaw, {
        ...(low
          ? { pel: [-0.2, 0.56], lean: 58, bend: 12, head: 34, knee: [1, 0.4, 0] }
          : { pel: [-0.1, 0.93], lean: 34, bend: 9, head: 22 }),
        foot: [0, 0.16, 0],
        hand: [0.5, 0.2, 1],
        elb: [-0.4, 0.6, -1],
        grip: [1, 0, 0]
      });
    const two = P.c.length === 2;
    for (const g of [1, -1]) {
      const c = two ? P.c[g > 0 ? 1 : 0] : P.c[0],
        s = X.v([1, 0, 0]);
      reach.sd[g].hand = two ? [...c] : kind === 'kb' ? c.map((v, i) => v + s[i] * 0.035 * g) : c.map((v, i) => v + s[i] * 0.1 * g);
      if (kind === 'kb') reach.sd[g].grip = s;
    }
    let carry = this.stand(
      [p[0], p[1]],
      yaw,
      kind === 'db' ? { foot: [0, 0.16, 0], arm: [2, 13, 12], grip: [1, -0.1, 0] } : { foot: [0, 0.16, 0] }
    );
    if (kind !== 'db') carry = this.carryArms(carry, kind);
    const lift = blendW(reach, carry, 0.35);
    for (const g of [1, -1]) {
      const h = reach.sd[g].hand;
      lift.sd[g].hand = [h[0], h[1], h[2] + 0.16];
    }
    return { p: [p[0], p[1]], yaw, at, reach, carry, lift, axis: X.v([0, 1, 0]) };
  }
  take(o, kind) {
    const P = this.pick(o, kind),
      Q = this.poses(P, kind);
    if (!this.walkTo(Q.p, Q.yaw, { endW: Q.at })) return false;
    const H = { kind, r: P.r || [0.13, 0.13], tags: P.tags, src: P.m, o, P, level: P.level },
      n = 1.2,
      a = Q.axis;
    this.add(n, t => {
      const u = t / n;
      if (u < 0.45) return { W: blendW(Q.at, Q.reach, sm(u / 0.45)) };
      const k = sm((u - 0.5) / 0.5);
      return { W: curveW([Q.reach, Q.lift, Q.carry], k), hold: { ...H, axis: a, turn: k } };
    });
    this.hold = H;
    this.at = { p: Q.p, yaw: Q.yaw, W: Q.carry, z: 0 };
    return true;
  }
  put() {
    const H = this.hold;
    if (!H) return true;
    const Q = this.poses(H.P, H.kind);
    if (!this.walkTo(Q.p, Q.yaw, { endW: Q.carry })) {
      this.hold = null;
      return true;
    }
    const n = 1.05,
      a = Q.axis;
    this.add(n, t => {
      const u = t / n;
      if (u > 0.56) return { W: blendW(Q.reach, Q.at, sm((u - 0.56) / 0.44)) };
      const k = sm(u / 0.5);
      return { W: curveW([Q.carry, Q.lift, Q.reach], k), hold: { ...H, axis: a, turn: 1 - k } };
    });
    this.hold = null;
    this.at = { p: Q.p, yaw: Q.yaw, W: Q.at, z: 0 };
    return true;
  }
  // ---- one exercise from start to end. Returns false when it cannot be reached
  perform(ex, sets) {
    const kind =
      ex.hold === 'db' ? 'db' : ex.hold === 'goblet' || ex.hold === 'one' ? 'one' : ex.hold && ex.hold.startsWith('kb') ? 'kb' : null;
    if (this.hold && this.hold.kind !== kind && !this.put()) return false;
    let src = null;
    if (kind && !this.hold) {
      src = this.source(ex.need);
      if (!src || !this.take(src, kind)) return false;
    }
    let m = null,
      X = null,
      over = null,
      X0 = null,
      S = null,
      ground = null,
      z = ex.z || 0;
    if (ex.item) {
      const l = this.gym.items
        .filter(o => o.item === ex.item)
        .map(o => ({ o, a: accessOf(this.gym, o) }))
        .filter(s => s.a.ok);
      if (!l.length) return false;
      const { o, a } = l[Math.floor(this.rnd() * l.length)];
      m = this.m.get(o.id);
      if (ex.needBar && !m.groups.bar) return false;
      X0 = m.X;
      X = X0;
      if (ex.sides || (ex.item === 'langhantel' && a.i === 1)) {
        const r = ex.sides ? a.i : 2;
        X = turned(X0, r);
      }
      const at = a.i === 1 && ex.at2 ? ex.at2 : ex.at,
        p = X.p([at[0], at[1], 0]),
        yaw = at[2] + X.yaw,
        soft = [o.id];
      S = this.stand([p[0], p[1]], yaw, kind === 'db' ? { arm: [2, 13, 12], grip: [1, -0.1, 0] } : {});
      if (kind && kind !== 'db') this.carryArms(S, kind);
      if (ex.item === 'laufband') {
        const inv = X0.inv;
        ground = (x, y) => {
          const q = inv([x, y, 0]);
          return q[0] > 0.8 && q[0] < 2.92 && q[1] > 0.06 && q[1] < 0.94 ? ex.z : 0;
        };
        if (a.i === 0) {
          const e = X.p([3.18, 0.5, 0]);
          if (!this.walkTo([e[0], e[1]], yaw, { then: [[p[0], p[1]]], ground })) return false;
        } else {
          const s = a.i === 1 ? 1 : -1,
            e = X.p([1.86, 0.5 + s * 0.84, 0]);
          if (!this.walkTo([e[0], e[1]], X.yaw - 90 * s)) return false;
          const T = this.stand([p[0], p[1]], yaw, { foot: [0, 0.1, 0] }, ex.z),
            W0 = this.at.W;
          this.add(1.25, t => ({ W: mountW([W0, blendW(W0, T, 0.5), T], t / 1.25), m }));
          this.at = { p: [p[0], p[1]], yaw, W: T, z: ex.z, from: e };
        }
      } else if (ex.item === 'boxring') {
        const inv = X0.inv;
        ground = (x, y) => {
          const q = inv([x, y, 0]);
          return q[0] > 3.95 || q[1] < 0.05 || q[1] > 3.95 ? 0 : q[0] > RING.x + 0.01 ? 0.17 : RING.z;
        };
        const e = X.p([4.35, 1.85, 0]),
          i = X.p([3.15, 1.85, 0]);
        if (
          !this.walkTo([e[0], e[1]], yaw, {
            then: [
              [i[0], i[1]],
              [p[0], p[1]]
            ],
            ground
          })
        )
          return false;
        this.out = [
          [i[0], i[1]],
          [e[0], e[1]]
        ];
      } else if (!this.walkTo([p[0], p[1]], yaw, { soft: ex.item === 'matte' ? soft : null, endW: S })) return false;
      S = this.at.W;
    } else if (ex.route) {
      // carries the weights from place to place
      const P = [this.gym.size[0], this.gym.size[1]],
        spots = [
          [P[0] * 0.8, P[1] * 0.5],
          [P[0] * 0.5, P[1] * 0.85],
          [P[0] * 0.3, P[1] * 0.4]
        ];
      let n = 0;
      for (let i = 0; i < ex.route + 1; i++) {
        const p = this.gym.spot(spots[i % 3], 0.5);
        if (
          p &&
          Math.hypot(p[0] - this.at.p[0], p[1] - this.at.p[1]) > 1.2 &&
          this.walkTo(p, (Math.atan2(p[1] - this.at.p[1], p[0] - this.at.p[0]) * 180) / Math.PI)
        ) {
          this.idle(0.5);
          n++;
        }
      }
      return n > 1;
    } else {
      const near = src || (this.hold && this.hold.o),
        c = near ? this.m.get(near.id) : null,
        p = this.gym.spot(c ? [c.x + c.w / 2, c.y + c.d / 2] : this.at.p, 0.75, Math.floor(this.rnd() * 9)) || this.at.p;
      over = { pos: p, yaw: ex.yaw };
      if (!this.walkTo(p, ex.yaw)) return false;
      S = this.at.W;
    }
    // ---- get in position
    const b = this.b,
      H = this.hold ? { ...this.hold, kind: ex.hold } : ex.hold ? { kind: ex.hold } : null,
      P0 = poseW(ex, 0, b, X, over),
      base = { ex, m },
      frame = { hold: H, r: H && H.r };
    let W0 = P0.W,
      un = null,
      free = !!(ex.hold === 'bar' || ex.hold === 'back' || ex.hold === 'rope' || ex.hold === 'handles');
    const mids = (ex.mid || []).map(q => dataW(ex, { ...ex.base, ...q }, b, X, over)),
      Tm = ex.flow ? 0.15 : 0.55 + 0.3 * (mids.length + (ex.air ? 1 : 0));
    if (ex.unrack) {
      un = clone(poseW(ex, 0, b, X, ex.unrack.pos ? { pos: ex.unrack.pos } : null).W);
      const r = X0.p(BAR0[ex.item]);
      if (ex.hold === 'back') {
        un.sd[1].foot = [...S.sd[1].foot];
        un.sd[-1].foot = [...S.sd[-1].foot];
        for (let i = 0; i < 2; i++) {
          const J = solve(un, b),
            q = J.T([-0.15, 0, 0.035]);
          un.pel = un.pel.map((v, k) => v + r[k] - q[k]);
        }
        const T = torso(un, b);
        for (const g of [1, -1]) un.sd[g].hand = T.T([-0.15, 0.47 * g, 0.035]);
      } else for (const g of [1, -1]) un.sd[g].hand = X0.p([BAR0[ex.item][0], BAR0[ex.item][1] + g * 0.42, BAR0[ex.item][2]]);
    }
    if (ex.floorBar) {
      un = clone(dataW(EX.kreuzheben, { ...EX.kreuzheben.base, ...EX.kreuzheben.keys[0][1] }, b, X));
      const c = BAR0.langhantel;
      for (const g of [1, -1]) un.sd[g].hand = X.p([c[0] - g * 0.34, c[1], c[2]]);
    }
    const st0 = { ex, m, L: P0.L, ph: 0 },
      fromS = S,
      M1 = un || W0,
      inList = ex.flow ? [fromS, fromS] : [fromS, ...mids, M1],
      late = u => (free && !un ? sm((u - 0.7) / 0.3) : 0);
    const seated = t => ({ W: mountW(inList, t), ...st0, hold: this.holdIn(H, ex, t), grab: late(t), turn: 0 });
    this.add(Tm, t => seated(t / Tm));
    if (un) {
      const n = ex.floorBar ? 1.0 : 0.85,
        md =
          ex.floorBar && ex.id !== 'kreuzheben'
            ? [un, blendW(un, dataW(EX.kreuzheben, { ...EX.kreuzheben.base, ...EX.kreuzheben.keys[2][1] }, b, X), 1), W0]
            : [un, W0];
      if (ex.id !== 'kreuzheben') {
        this.add(n, t => ({ W: mountW(md, t / n), ...st0, grab: sm(t / 0.2) }));
        this.back = () => this.add(n, t => ({ W: mountW([...md].reverse(), t / n), ...st0, grab: 1 - sm((t - n + 0.15) / 0.15) }));
      } else this.back = null;
    } else this.back = null;
    // ---- sets
    const dur = ex.dur,
      reps = ex.long ? Math.round(ex.long / dur) : ex.reps || (dur > 2.6 ? 5 : 6),
      nSets = ex.pause || ex.warm ? 1 : ex.long ? 1 : sets;
    const work = (ph, L) => ({ hold: H, grab: 1, ex, m, ph, L });
    for (let s = 0; s < nSets; s++) {
      const ramp = ex.flow || ex.long ? 0.55 : 0,
        tot = reps * dur,
        T = tot + ramp;
      this.add(
        T,
        (t, seg) => {
          let u = t;
          const e = seg.n;
          if (ramp) u = t < ramp ? (t * t) / (2 * ramp) : t > e - ramp ? e - ramp - (e - t) ** 2 / (2 * ramp) : t - ramp / 2;
          const ph = u / dur,
            q = poseW(ex, ph, b, X, over),
            W = ex.flow ? blendW(S, q.W, Math.min(sm(t / 0.45), sm((e - t) / 0.45))) : q.W;
          return { ...work(ph, q.L), W, turn: ph, z };
        },
        { rep: dur, ramp, trains: ex }
      );
      if (s < nSets - 1) {
        const n = 1.6 + this.rnd();
        this.add(
          n,
          t => {
            const V = clone(W0),
              k = Math.sin(Math.PI * Math.min(1, t / n));
            V.lean += 1.3 * Math.sin(t * 4.2) * k;
            V.pel[2] -= 0.01 * k * (1 + Math.sin(t * 4.2)) + 0.016 * k * this.bob;
            return { ...work(0, P0.L), W: V, z };
          },
          { pause: true }
        );
      }
    }
    // ---- and out again
    if (this.back) this.back();
    const outList = ex.id === 'kreuzheben' ? [W0, ...mids, S] : [...inList].reverse();
    this.add(Tm * 0.95, t => ({ ...seated(1 - t / (Tm * 0.95)), W: mountW(outList, t / (Tm * 0.95)) }));
    if (ex.item === 'laufband') {
      const f = this.at.from;
      if (f) {
        const e = this.standing([f[0], f[1]], X.yaw - 90 * (ex.pos[1] < X0.inv([f[0], f[1], 0])[1] ? -1 : 1)),
          A = this.at.W;
        this.add(1.2, t => ({ W: mountW([A, blendW(A, e.W, 0.5), e.W], t / 1.2), m }));
        this.at = e;
      } else {
        const e = X.p([3.22, 0.5, 0]);
        this.walk([this.at.p, [e[0], e[1]]], X.yaw, { ground });
      }
    }
    if (ex.item === 'boxring') this.walk([this.at.p, ...this.out], X.yaw, { ground });
    return true;
  }
  holdIn(H, ex, t) {
    return H && ['db', 'goblet', 'one', 'kb', 'kbg', 'kb1'].includes(ex.hold)
      ? { ...H, kind: ex.hold, blend: 1 - sm(t) }
      : ex.hold === 'gloves' || ex.hold === 'skip'
        ? { kind: t > 0.5 ? ex.hold : null }
        : null;
  }
  // ---- what next?
  plan() {
    if (!this.training) {
      if (this.hold) this.put();
      this.leave();
      return;
    }
    this.soon = false;
    const c = choose(this);
    for (const ex of c) {
      const n = this.q.length,
        at = this.at,
        hold = this.hold;
      if (this.perform(ex, ex.warm ? 1 : 2)) {
        if (ex.id !== this.last || !ex.warm) {
          const it = ex.item || (this.hold && this.hold.o.item) || null,
            o = ex.item ? this.gym.items.find(i => i.item === ex.item) : this.hold ? this.hold.o : null,
            ev = {
              type: 'stationChanged',
              itemId: o ? o.id : null,
              nameDe: it ? ITEM_DE[it] : 'Aufwärmen',
              exerciseId: ex.id,
              exerciseDe: ex.de
            };
          this.q[n].start = () => this.emit(ev);
        }
        this.last = ex.id;
        this.count++;
        return;
      }
      this.q.length = n;
      this.at = at;
      this.hold = hold;
    }
    this.idle(2);
  }
  /** a change shortens what is running: at most the current repetition is finished */
  cut() {
    if (!this.soon || !this.q.length) return;
    const s = this.q[0];
    if (s.rep) s.n = Math.min(s.n, Math.ceil((this.t + 0.01) / s.rep) * s.rep + (s.ramp || 0));
    this.q = this.q.filter((x, i) => !i || !(x.rep || x.pause));
    this.soon = false;
  }
  update(dt) {
    if (this.soon) this.cut();
    this.t += dt;
    let g = 0;
    while (g++ < 40) {
      if (!this.q.length) {
        if (!this.at) return (this.state = null);
        this.plan();
        this.t = Math.min(this.t, 0.02);
        if (!this.q.length) return (this.state = null);
      }
      const s = this.q[0];
      if (s.start) {
        const f = s.start;
        s.start = null;
        f();
      }
      if (this.t < s.n) {
        const r = s.f(this.t, s);
        r.seg = s;
        return (this.state = r);
      }
      this.t -= s.n;
      this.q.shift();
      if (s.end) s.end();
    }
    return this.state;
  }
}
function turned(X, r) {
  let v = X;
  for (let i = 0; i < (r & 3); i++) {
    const w = v;
    const c = [X.x + X.w / 2, X.y + X.d / 2],
      P = q => [c[0] - (q[1] - c[1]), c[1] + (q[0] - c[0]), q[2]],
      I = q => [c[0] + (q[1] - c[1]), c[1] - (q[0] - c[0]), q[2]];
    v = {
      ...w,
      yaw: w.yaw + 90,
      p: q => P(w.p(q)),
      v: q => {
        const u = w.v(q);
        return [-u[1], u[0], u[2]];
      },
      inv: q => w.inv(I(q))
    };
  }
  return v;
}
