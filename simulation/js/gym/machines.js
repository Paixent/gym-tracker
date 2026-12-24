// Moving parts of the machines: rest position and position while somebody trains. Everything rigid, cables are stretched.
import { norm, xform } from './engine.js';
import { Part, toMesh } from './live.js';
import { makeItem, FOOT, PRESS, LAT, SLED, BIKE, ROW, CABLE, BENCH, RACK, FLOORBAR } from './objects.js';
const X = [1, 0, 0],
  Y = [0, 1, 0],
  Z = [0, 0, 1],
  O = [0, 0, 0];
const rotY = a => {
  const c = Math.cos(a),
    s = Math.sin(a);
  return [[c, 0, s], Y, [-s, 0, c]];
}; // turns x towards z

/** One placed item: parts in room coordinates, moving groups, footprint. */
export class Machine {
  constructor(own, { style, bar = false, dim = 1 }) {
    this.id = own.id;
    this.item = own.item;
    this.level = own.level || 1;
    const [w, d] = FOOT[own.item];
    this.bar = bar && own.item === 'flachbank';
    this.X = xform({ x: own.cell.x, y: own.cell.y, w, d, r: own.rotation || 0 });
    this.x = own.cell.x;
    this.y = own.cell.y;
    this.w = this.X.w;
    this.d = this.X.d;
    this.fixed = [];
    this.moving = [];
    this.groups = {};
    this.tags = {};
    const v = this.X.v,
      cu = v(X),
      cw = v(Y),
      cd = v(Z),
      o = this.X.p(O);
    this.cols = [cu, cw, cd];
    let gap = 0;
    for (const s of makeItem(own.item, { style, level: this.level, bar: this.bar })) {
      const g = s.live,
        p = new Part(toMesh(s), {
          id:
            g === 'stk' || /^s\d/.test(g)
              ? 'stk'
              : g === 'gap' || /^g\d/.test(g)
                ? 'gap'
                : s.grip || s.thin || g === 'bar'
                  ? s.grip || s.thin || ['latzug', 'rudergeraet'].includes(own.item)
                    ? 'grip'
                    : ''
                  : /^h\d/.test(g)
                    ? 'grip'
                    : '',
          dim
        });
      p.set(cu, cw, cd, o);
      if (g) {
        (this.groups[g] || (this.groups[g] = [])).push(p);
        this.moving.push(p);
      } else this.fixed.push(p);
      if (s.tag) {
        p.tag = s.tag;
        (this.tags[s.tag] || (this.tags[s.tag] = [])).push(p);
      }
      void gap;
    }
    this.rest();
  }
  /** group g: columns (item space) and origin */
  put(g, cols, o) {
    const G = this.groups[g];
    if (!G) return;
    const v = this.X.v,
      a = v(cols[0]),
      b = v(cols[1]),
      c = v(cols[2]),
      q = this.X.p(o);
    for (const p of G) p.set(a, b, c, q);
  }
  move(g, x, y, z) {
    const G = this.groups[g];
    if (!G) return;
    const q = this.X.p([x, y, z]);
    for (const p of G) p.set(this.cols[0], this.cols[1], this.cols[2], q);
  }
  turn(g, piv, a, dx = 0, dz = 0) {
    const R = rotY(a);
    this.put(g, R, [piv[0] - (R[0][0] * piv[0] + R[2][0] * piv[1]) + dx, 0, piv[1] - (R[0][2] * piv[0] + R[2][2] * piv[1]) + dz]);
  }
  cable(g, a, b) {
    const G = this.groups[g];
    if (!G) return;
    const p = this.X.p(a),
      q = this.X.p(b);
    for (const c of G) c.along(p, q, 1);
  }
  /** cable to a point given in room space */
  cableTo(g, a, q) {
    const G = this.groups[g];
    if (!G) return;
    const p = this.X.p(a);
    for (const c of G) c.along(p, q, 1);
  }
  /** bar in the hands: centre and direction in room space */
  barAt(c, dir, up = Z) {
    const G = this.groups.bar;
    if (!G) return;
    const along = this.item === 'langhantel' ? 0 : 1,
      d = norm(dir),
      n = norm([up[1] * d[2] - up[2] * d[1], up[2] * d[0] - up[0] * d[2], up[0] * d[1] - up[1] * d[0]]),
      u = [d[1] * n[2] - d[2] * n[1], d[2] * n[0] - d[0] * n[2], d[0] * n[1] - d[1] * n[0]],
      b = BAR0[this.item] || O,
      cols = along ? [[-n[0], -n[1], -n[2]], d, u] : [d, n, u];
    for (const p of G)
      p.set(
        cols[0],
        cols[1],
        cols[2],
        [0, 1, 2].map(i => c[i] - cols[0][i] * b[0] - cols[1][i] * b[1] - cols[2][i] * b[2])
      );
  }
  gapRod(g, z0, up) {
    const G = this.groups[g];
    if (!G) return;
    for (const p of G) {
      const c = p.mesh.c;
      const s = Math.max(0.02, up) / 0.02;
      const q = this.X.p([0, 0, z0 - s * (c[2] - 0.01)]);
      p.set(this.cols[0], this.cols[1], this.cols[2], q, s);
    }
  }
  rest() {
    this.at(REST[this.item] || {});
  }
  /** L = values of the exercise, see DRIVE */
  at(L) {
    const f = DRIVE[this.item];
    if (f) f(this, L);
  }
}
/** where the bar lies in the item (centre), needed to move it to the hands */
export const BAR0 = {
  power_rack: [RACK.F - 0.215, 1.5, RACK.hook - 0.03],
  flachbank: BENCH.bar,
  langhantel: [1.5, FLOORBAR.y, FLOORBAR.z],
  latzug: O,
  rudergeraet: O
};
const REST = {
  brustpresse: { press: 0 },
  latzug: { hand: [1.12, 1, 2.07], pull: 0 },
  beinpresse: { sled: 0 },
  laufband: { belt: 0 },
  spinning_rad: { turn: 0.1 },
  rudergeraet: { seat: 0, hand: [0.8, 0.5, 0.74] },
  kabelzug: { pz: [1.4, 1.4], pull: [0, 0] }
};
const lift = (m, s, g, up, z0 = 0.585) => {
  m.move(s, 0, 0, up);
  m.gapRod(g, z0, up);
};
export const DRIVE = {
  brustpresse(m, L) {
    const a = ((PRESS.a1 - PRESS.a0) * L.press * Math.PI) / 180;
    m.turn('arm', [PRESS.px, PRESS.pz], a);
    lift(m, 'stk', 'gap', L.press * 0.26);
  },
  latzug(m, L) {
    const h = L.hand;
    m.move('bar', ...h);
    m.cable('cable', [LAT.x, 1, 2.55], [h[0], h[1], h[2] + 0.12]);
    lift(m, 'stk', 'gap', (L.pull || 0) * 0.5);
  },
  beinpresse(m, L) {
    m.move('sled', Math.cos(SLED.a) * L.sled, 0, Math.sin(SLED.a) * L.sled);
  },
  laufband(m, L) {
    const G = m.groups.belt;
    G.forEach((p, i) => {
      const t = (((L.belt + i / 6) % 1) + 1) % 1;
      p.set(...m.cols, m.X.p([0.8 + t * 1.98, 0, 0.2325]));
    });
  },
  spinning_rad(m, L) {
    const a = -L.turn * 6.2832,
      [cx, cz] = BIKE.c;
    m.turn('crank', BIKE.c, a);
    m.turn('wheel', [1.5, 0.46], a * 3.2);
    for (const [g, s] of [
      ['pedL', 1],
      ['pedR', -1]
    ])
      m.move(g, cx + s * BIKE.r * Math.cos(a), 0.5 + s * 0.1, cz + s * BIKE.r * Math.sin(a));
  },
  rudergeraet(m, L) {
    const h = L.hand;
    m.move('seat', L.seat, 0, 0);
    m.move('bar', ...h);
    m.cable('cable', [ROW.cable[0], 0.5, ROW.cable[1]], [h[0] - 0.1, h[1], h[2]]);
  },
  kabelzug(m, L) {
    for (const i of [0, 1]) {
      const x = CABLE.x[i],
        z = L.pz[i],
        p = [x, CABLE.y + 0.1, z],
        h = (L.hands && L.hands[i]) || null;
      m.move('c' + i, x, CABLE.y + 0.06, z);
      if (h) {
        m.cableTo('k' + i, p, h);
      } else m.cable('k' + i, p, [x, p[1] + 0.02, z - 0.16]);
      if (L.grips && L.grips[i]) {
        const G = m.groups['h' + i],
          g = L.grips[i];
        for (const q of G) handle(q, h, g);
      } else m.move('h' + i, x, p[1] + 0.02, z - 0.17);
      lift(m, 's' + i, 'g' + i, (L.pull[i] || 0) * 0.5, 0.555);
    }
  }
};
function handle(p, c, g) {
  const l = Math.hypot(g[0], g[1]) || 1e-6,
    u = [g[0], g[1], g[2]],
    w = Math.abs(g[2]) > 0.95 ? [0, 1, 0] : [-g[1] / l, g[0] / l, 0],
    d = [u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0]];
  p.set(u, w, d, c);
}
