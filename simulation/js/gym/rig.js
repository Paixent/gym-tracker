// Puts figure, things in the hands and the moving parts of a machine into one pose. All parts exist once and are only moved.
import { norm, sub } from './engine.js';
import { solve, BODIES } from './figure.js';
import { Figure, dumbbellTool, tool } from './parts.js';
import { kettlebell, SLED, ROW, CABLE, LAT, KB } from './objects.js';
import { BAR0 } from './machines.js';
const Z = [0, 0, 1],
  mid = (a, b) => [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2],
  mad = (a, v, s) => [a[0] + v[0] * s, a[1] + v[1] * s, a[2] + v[2] * s],
  mix = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t];
export class Rig {
  constructor(style, body, long) {
    this.style = style;
    this.b = BODIES[body];
    this.fig = new Figure(body, long);
    this.tools = {};
    this.head = [];
    this.list = [];
    this.t = 0;
  }
  dumbbell(r, g) {
    const k = 'db' + Math.round(r * 1e4) + g;
    return this.tools[k] || (this.tools[k] = dumbbellTool(r, g));
  }
  tool(k, make) {
    return this.tools[k] || (this.tools[k] = tool(make));
  }
  /** st = { W, ex, L, ph, hold, grab, r: [right, left], m } -> list of moving parts (not yet projected). dt in seconds, 0 = still picture */
  pose(st, dt, dim) {
    const b = this.b,
      J = (this.J = solve(st.W, b)),
      out = this.list;
    out.length = 0;
    let lag = [0, 0, 0];
    if (this.fig.tie) {
      this.t += dt;
      const h = this.head;
      if (dt <= 0) h.length = 0;
      h.push([this.t, J.head]);
      while (h.length > 2 && h[1][0] < this.t - 0.09) h.shift();
      lag = sub(h[0][1], J.head);
      const l = Math.hypot(...lag);
      if (l > 0.14) lag = lag.map(v => (v * 0.14) / l);
    }
    this.fig.pose(J, lag);
    for (const p of this.fig.parts) {
      p.dim = dim;
      out.push(p);
    }
    const L = J.sd[1],
      R = J.sd[-1],
      c = mid(L.w, R.w),
      g = st.grab ?? 1;
    const add = list => {
      for (const p of list) {
        p.dim = dim;
        out.push(p);
      }
    };
    if (st.hold === 'db')
      for (const [j, k] of [
        [R, -1],
        [L, 1]
      ]) {
        const T = this.dumbbell(st.r ? st.r[k > 0 ? 1 : 0] : 0.122, k),
          e = mad(j.w, j.grip, 1);
        for (const p of T) p.along(j.w, e);
        add(T);
      }
    else if (st.hold === 'goblet') {
      const T = this.dumbbell(st.r ? st.r[0] : 0.13, 0),
        o = J.T([0.29, 0, -0.2]);
      for (const p of T) p.along(o, mad(o, J.u2, 1));
      add(T);
    } else if (st.hold === 'one') {
      const T = this.dumbbell(st.r ? st.r[0] : 0.13, 0),
        a = !st.ex ? J.u2 : st.ex.axis ? st.ex.axis(J) : Z,
        o = mad(c, a, (st.ex && st.ex.drop) || 0);
      for (const p of T) p.along(o, mad(o, a, 1));
      add(T);
    } else if (st.hold === 'kb' || st.hold === 'kbg' || st.hold === 'kb1') {
      const T = this.tool('kb', o =>
        kettlebell(o, [0, 0, -2.28 * KB.r], KB.r, { style: this.style, level: st.level || 1 }, st.level > 2 ? 'accent' : 'plate1')
      );
      let u,
        d,
        o = st.hold === 'kb1' ? R.w : c;
      if (st.hold === 'kb1') {
        u = R.grip;
        d = norm(sub(R.e, R.w));
        if (st.ex && st.ex.rackKb) d = norm(st.ex.rackKb(J));
      } else {
        u = norm(sub(L.w, R.w));
        u = J.l2;
        d = st.hold === 'kbg' ? J.u2 : norm(sub(J.shc, c));
        if (st.hold === 'kbg') o = mad(o, d, 0.1);
        else if (st.ex && st.ex.rackKb) d = mix(d, st.ex.rackKb(J), st.blend ?? 1);
        d = norm(d);
      }
      const k = u[0] * d[0] + u[1] * d[1] + u[2] * d[2];
      u = norm(mad(u, d, -k));
      const w = [d[1] * u[2] - d[2] * u[1], d[2] * u[0] - d[0] * u[2], d[0] * u[1] - d[1] * u[0]];
      for (const p of T) p.set(u, w, d, o);
      add(T);
    } else if (st.hold === 'gloves')
      for (const [j, k] of [
        [R, 'gl-1'],
        [L, 'gl1']
      ]) {
        const T = this.tool(k, o => {
            const n = 12,
              ring = (z, q) =>
                Array.from({ length: n }, (_, i) => {
                  const t = ((i + 0.5) / n) * 6.2832;
                  return [q * Math.cos(t), q * Math.sin(t), z];
                });
            o.loft(
              [ring(-0.11, 0.058), ring(-0.06, 0.062), ring(-0.02, 0.092), ring(0.05, 0.104), ring(0.11, 0.088), ring(0.15, 0.045)],
              this.style === 'keller' ? 'plate1' : 'red',
              { dirs: [[0, 0, 1]], smooth: true }
            );
          }),
          d = norm(sub(j.w, j.e));
        for (const p of T) {
          p.id = 'glove';
          p.g = k === 'gl1' ? 1 : -1;
          p.along(j.w, mad(j.w, d, 1));
        }
        add(T);
      }
    else if (st.hold === 'skip') {
      // rope as nine short rods on a loop that turns around the hands
      const n = 9,
        a = ((-140 - 360 * (st.ph || 0)) * Math.PI) / 180,
        dir = [0, 1, 2].map(i => J.fr[i] * Math.cos(a) + (i === 2 ? Math.sin(a) : 0)),
        H = Math.max(0.2, c[2] - (st.W.gz > -5 ? st.W.gz : 0) - 0.02),
        P = u => {
          const s = Math.sin(Math.PI * u) ** 0.55,
            w = mix(R.w, L.w, u);
          return mad(w, dir, H * s);
        },
        T = this.tool('skip', o => {
          for (let i = 0; i < n; i++) o.rod([0, 0, 0], [0, 0, 1], 0.013, 'accent', 0.013, 6);
        });
      let p = P(0);
      T.forEach((t, i) => {
        const q = P((i + 1) / n);
        t.along(p, q, 1);
        p = q;
      });
      add(T);
    } else if (st.hold === 'cup' && st.L && st.L.cup) {
      const T = this.tool('cup', o => {
          const s = o.rod([0, 0, -0.07], [0, 0, 0.07], 0.04, 'white', 0.052, 12);
          o.caps(s, [[0.044, 'water:1']]);
        }),
        o = mad(L.w, J.fr, 0.055);
      for (const p of T) p.along(o, mad(o, L.grip, 1));
      add(T);
    }
    if (st.m) {
      this.drive(st, J, c, g);
      if (st.hold === 'rope') {
        const T = this.tool('rope', o => {
            o.rod([0, 0, 0], [0, 0, 1], 0.02, 'rope', 0.02, 8);
          }),
          T2 = this.tool('rope2', o => {
            o.rod([0, 0, 0], [0, 0, 1], 0.02, 'rope', 0.02, 8);
          }),
          q = this.ropeAt;
        [
          [T, L],
          [T2, R]
        ].forEach(([t, j]) => {
          t[0].along(q, mad(j.w, j.grip[2] < 0 ? mad([0, 0, 0], j.grip, -1) : j.grip, -0.07), 1);
        });
        add(T);
        add(T2);
      }
      for (const p of st.m.moving) out.push(p);
    }
    return out;
  }
  /** moves the machine with the hands, feet or the clock */
  drive(st, J, c, g) {
    const m = st.m,
      X = m.X,
      L = st.L || {},
      ex = st.ex,
      on = st.on !== false;
    if (!on && !g) {
      m.rest();
      return;
    }
    const rest = q => X.p(q),
      dir = norm(sub(J.sd[1].w, J.sd[-1].w));
    switch (m.item) {
      case 'brustpresse':
        m.at({ press: L.press || 0 });
        break;
      case 'latzug': {
        const r = rest([1.12, 1, 2.07]),
          h = mix(r, [c[0], c[1], c[2] + 0.04], g),
          d = norm(mix(X.v([0, 1, 0]), align(dir, X.v([0, 1, 0])), g));
        m.barAt(h, d);
        m.cableTo('cable', [LAT.x, 1, 2.55], [h[0], h[1], h[2] + 0.12]);
        const up = Math.max(0, 2.07 - h[2]) * 0.45;
        m.move('stk', 0, 0, up);
        m.gapRod('gap', 0.585, up);
        break;
      }
      case 'beinpresse': {
        const a = X.inv(mid(J.sd[1].a, J.sd[-1].a)),
          t = (a[0] - SLED.x) * Math.cos(SLED.a) + (a[2] - SLED.z) * Math.sin(SLED.a) + 0.175;
        m.at({ sled: g * Math.min(0, t) });
        break;
      }
      case 'laufband':
        m.at({ belt: ((st.ph || 0) * (ex.belt || 0)) / 1.98 });
        break;
      case 'spinning_rad':
        m.at({ turn: st.turn ?? L.turn ?? 0 });
        break;
      case 'rudergeraet': {
        const r = rest([0.8, 0.5, 0.74]),
          h = mix(r, c, g),
          d = norm(mix(X.v([0, 1, 0]), align(dir, X.v([0, 1, 0])), g));
        m.barAt(h, d);
        const v = X.v([-0.1, 0, 0]);
        m.cableTo('cable', [ROW.cable[0], 0.5, ROW.cable[1]], mad(h, v, 1));
        m.move('seat', g * (X.inv(J.pel)[0] - ROW.seat), 0, 0);
        break;
      }
      case 'power_rack':
      case 'flachbank':
      case 'langhantel': {
        if (!m.groups.bar || !(ex.hold === 'bar' || ex.hold === 'back')) {
          m.rest();
          if (m.groups.bar) m.move('bar', 0, 0, 0);
          break;
        }
        const r = rest(BAR0[m.item]),
          ax = X.v(m.item === 'langhantel' ? [1, 0, 0] : [0, 1, 0]),
          q = ex.hold === 'back' ? J.T([-0.15, 0, 0.035]) : c,
          h = mix(r, q, g);
        if (m.item === 'langhantel' && h[2] < r[2] && !(m.id === -1)) h[2] = r[2];
        m.barAt(h, norm(mix(ax, align(ex.hold === 'back' ? J.l2 : dir, ax), g)));
        break;
      }
      case 'kabelzug': {
        const use = ex.use || [1, 1],
          pz = ex.pulley || [1.4, 1.4],
          hands = [null, null],
          gr = [null, null],
          pull = [0, 0];
        if (g > 0.5) {
          if (st.hold === 'rope') {
            const p = X.p([CABLE.x[use[0] ? 0 : 1], CABLE.y + 0.1, pz[use[0] ? 0 : 1]]),
              v = norm(sub(p, c));
            this.ropeAt = mad(c, v, 0.15);
            hands[use[0] ? 0 : 1] = this.ropeAt;
          } else {
            const a = ex.cross ? -1 : 1;
            if (use[0]) {
              hands[0] = J.sd[a].w;
              gr[0] = J.sd[a].grip;
            }
            if (use[1]) {
              hands[1] = J.sd[-a].w;
              gr[1] = J.sd[-a].grip;
            }
          }
        }
        for (const i of [0, 1])
          if (hands[i]) {
            const q = X.inv(hands[i]);
            pull[i] = Math.max(0, Math.min(1.2, Math.hypot(q[0] - CABLE.x[i], q[1] - CABLE.y - 0.1, q[2] - pz[i]) - 0.35));
          }
        m.at({ pz, pull, hands, grips: gr });
        break;
      }
      default:
        m.rest();
    }
  }
}
const align = (d, a) => (d[0] * a[0] + d[1] * a[1] + d[2] * a[2] < 0 ? [-d[0], -d[1], -d[2]] : d);
