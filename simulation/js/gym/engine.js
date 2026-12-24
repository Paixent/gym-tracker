// Mini engine: convex solids -> flat polygon list (solid fill + optional alpha), exact draw order through separating planes.
// A primitive is {p:[[x,y],..],c:'#rrggbb',a?} or {pp:[contour,..],c,a?} (one path, non-zero winding) or {g:{x,y,rx,ry,stops},clip} (static layer only).
const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]],
  sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const mul = (a, s) => [a[0] * s, a[1] * s, a[2] * s],
  dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const len = a => Math.hypot(...a),
  norm = a => {
    const l = len(a) || 1;
    return mul(a, 1 / l);
  };
const mean = ps => mul(ps.reduce(add, [0, 0, 0]), 1 / ps.length);
// ---- colour
const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)),
  hex = c =>
    '#' +
    c
      .map(v =>
        Math.max(0, Math.min(255, Math.round(v)))
          .toString(16)
          .padStart(2, '0')
      )
      .join('');
const mix = (a, b, t) => {
  const A = rgb(a),
    B = rgb(b);
  return hex(A.map((v, i) => v + (B[i] - v) * t));
};
const dimmed = (h, f) => (f === 1 ? h : hex(rgb(h).map((v, i) => v * (f + (i === 2 ? 0.02 : 0) * (1 - f)))));
const VIEW = { v: norm([1, 1, 1]), L: norm([-0.5, 0.34, 0.8]), P: p => [((p[0] - p[1]) * Math.sqrt(3)) / 2, (p[0] + p[1]) / 2 - p[2]] };
const LIGHT = 0.6,
  MID = -0.12; // a surface is light from n*L>=LIGHT, mid from n*L>=MID, dark below

class Builder {
  constructor() {
    this.s = [];
    this.live = false;
  }
  // ---- base primitive: loft through rings of equal point count (must be convex). o.nr = ring vertex normals (smooth shading)
  loft(rings, mat, o = {}) {
    const n = rings[0].length,
      faces = [],
      m = rings.length;
    for (let r = 0; r + 1 < m; r++)
      for (let i = 0; i < n; i++) {
        const j = (i + 1) % n;
        const f = [rings[r][i], rings[r][j], rings[r + 1][j], rings[r + 1][i]];
        f.id = [
          [r, i],
          [r, j],
          [r + 1, j],
          [r + 1, i]
        ];
        faces.push(f);
      }
    faces.push(rings[0].slice(), rings[m - 1].slice());
    faces[faces.length - 2].id = rings[0].map((_, i) => [0, i]);
    faces[faces.length - 1].id = rings[0].map((_, i) => [m - 1, i]);
    const pts = rings.flat(),
      c = mean(pts);
    const F = faces
      .map((f, k) => {
        let nn = [0, 0, 0];
        for (let i = 0; i < f.length; i++) nn = add(nn, cross(sub(f[i], f[0]), sub(f[(i + 1) % f.length], f[0])));
        const ar = len(nn);
        nn = norm(nn);
        if (dot(nn, sub(mean(f), c)) < 0) nn = mul(nn, -1);
        return { f, n: nn, ar, id: f.id, cap: k >= faces.length - 2 };
      })
      .filter(f => len(f.n) > 0.5);
    let nr = o.nr;
    if (o.smooth) {
      nr = rings.map(r => r.map(() => [0, 0, 0]));
      for (const q of F) for (const [r, i] of q.id) nr[r][i] = add(nr[r][i], mul(q.n, q.ar));
      nr = nr.map(r => r.map(norm));
    }
    if (nr) for (const q of F) if (!q.cap || o.smooth) q.vn = q.id.map(([r, i]) => nr[r][i]);
    for (const q of F) {
      delete q.id;
      delete q.ar;
      delete q.f.id;
    }
    return this.push({ pts, F, mat, dirs: o.dirs || [], decals: [], round: !!nr });
  }
  push(s) {
    if (this.live) s.live = this.live || '';
    this.s.push(s);
    return s;
  }
  box(x0, y0, z0, x1, y1, z1, mat) {
    const r = z => [
      [x0, y0, z],
      [x1, y0, z],
      [x1, y1, z],
      [x0, y1, z]
    ];
    const s = this.loft([r(z0), r(z1)], mat, {
      dirs: [
        [1, 0, 0],
        [0, 1, 0],
        [0, 0, 1]
      ]
    });
    s.bx = [x0, y0, z0, x1, y1, z1];
    return s;
  }
  tube(a, b, s, mat = 'steel', s2 = s) {
    const d = norm(sub(b, a));
    let u = Math.abs(d[2]) > 0.99 ? [1, 0, 0] : norm(cross(d, [0, 0, 1]));
    const w = norm(cross(d, u));
    const r = p =>
      [
        [1, 1],
        [1, -1],
        [-1, -1],
        [-1, 1]
      ].map(([i, j]) => add(p, add(mul(u, (i * s) / 2), mul(w, (j * s2) / 2))));
    return this.loft([r(a), r(b)], mat, { dirs: [d, u, w] });
  }
  frame(d) {
    const u = Math.abs(d[2]) > 0.99 ? [1, 0, 0] : norm(cross(d, [0, 0, 1]));
    return [u, norm(cross(d, u))];
  }
  ring(c, d, r, n) {
    const [u, w] = this.frame(d);
    return Array.from({ length: n }, (_, i) => {
      const t = ((i + 0.5) / n) * 2 * Math.PI;
      return add(c, add(mul(u, r * Math.cos(t)), mul(w, r * Math.sin(t))));
    });
  }
  rnorm(d, n) {
    return this.ring([0, 0, 0], d, 1, n);
  }
  rod(a, b, r, mat = 'steel', r2 = r, n = 16) {
    const d = norm(sub(b, a)),
      N = this.rnorm(d, n);
    const s = this.loft([this.ring(a, d, r, n), this.ring(b, d, r2, n)], mat, { dirs: [d], nr: n > 9 ? [N, N] : null });
    s.a = a;
    s.b = b;
    s.d = d;
    s.r = r;
    return s;
  }
  // disc decals on both ends of a rod: [[radius, colour], ...]
  caps(s, list, n = 20) {
    for (const [c, d] of [
      [s.a, mul(s.d, -1)],
      [s.b, s.d]
    ])
      for (const [r, m, al] of list) s.decals.push({ pts: this.ring(add(c, mul(d, 0.002)), s.d, r, n), n: d, m, a: al });
    return s;
  }
  // upholstered pad: centre, half axes U,V (vectors), thickness vector W, rounded corners and bevel
  pad(c, U, V, W, mat = 'pad', rad = 0.08, bev = 0.035) {
    const lu = len(U),
      lv = len(V),
      u = norm(U),
      v = norm(V),
      w = norm(W),
      h = len(W);
    const ring = (q, ins) => {
      const o = [];
      for (const [su, sv, a0] of [
        [1, 1, 0],
        [-1, 1, 90],
        [-1, -1, 180],
        [1, -1, 270]
      ])
        for (const a of [0, 30, 60, 90]) {
          const t = ((a + a0) * Math.PI) / 180;
          o.push(
            add(
              add(c, mul(w, q)),
              add(mul(u, su * (lu - rad) + (rad - ins) * Math.cos(t)), mul(v, sv * (lv - rad) + (rad - ins) * Math.sin(t)))
            )
          );
        }
      return o;
    };
    const s = this.loft([ring(-h / 2, bev), ring(-h / 2 + bev, 0), ring(h / 2 - bev, 0), ring(h / 2, bev)], mat, { dirs: [u, v, w] });
    for (const f of s.F) {
      let a = dot(f.n, u),
        b = dot(f.n, v);
      if (Math.abs(a) > Math.abs(b)) b = 0;
      else a = 0;
      f.t = norm(add(add(mul(u, a), mul(v, b)), mul(w, dot(f.n, w))));
    }
    s.pf = [c, u, v, w, lu, lv, h];
    return s;
  }
  extrude(pts, vec, mat) {
    return this.loft([pts, pts.map(p => add(p, vec))], mat, { dirs: [norm(vec), norm(sub(pts[1], pts[0]))] });
  }
  leaf(pts, mat = 'leaf') {
    const c = norm(cross(sub(pts[1], pts[0]), sub(pts[2], pts[0])));
    return this.push({
      pts,
      F: [
        { f: pts, n: c },
        { f: pts, n: mul(c, -1) }
      ],
      mat,
      dirs: pts.map((p, i) => norm(sub(pts[(i + 1) % pts.length], p))),
      decals: []
    });
  }
  decal(s, pts, n, m, a) {
    s.decals.push({ pts, n, m, a });
    return s;
  }
}

// ---- 2D helpers
const area = p => {
  let s = 0;
  for (let i = 0; i < p.length; i++) {
    const a = p[i],
      b = p[(i + 1) % p.length];
    s += a[0] * b[1] - b[0] * a[1];
  }
  return s / 2;
};
function hull2(ps) {
  ps = ps.map(p => [p[0], p[1]]).sort((a, b) => a[0] - b[0] || a[1] - b[1]);
  const c = (o, a, b) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
  const h = q => {
    const r = [];
    for (const p of q) {
      while (r.length > 1 && c(r[r.length - 2], r[r.length - 1], p) <= 1e-12) r.pop();
      r.push(p);
    }
    r.pop();
    return r;
  };
  return [...h(ps), ...h([...ps].reverse())];
}
function thin(p, eps) {
  // drops points that lie (almost) on the line of their neighbours
  let ch = true;
  p = p.slice();
  while (ch && p.length > 3) {
    ch = false;
    for (let i = 0; i < p.length && p.length > 3; i++) {
      const a = p[(i + p.length - 1) % p.length],
        b = p[i],
        c = p[(i + 1) % p.length];
      const l = Math.hypot(c[0] - a[0], c[1] - a[1]);
      const d = l < 1e-9 ? 0 : Math.abs((c[0] - a[0]) * (a[1] - b[1]) - (a[0] - b[0]) * (c[1] - a[1])) / l;
      if (d < eps) {
        p.splice(i, 1);
        ch = true;
        i++;
      }
    }
  }
  return p;
}
function grow(h, w) {
  // convex outline moved outwards by w
  const n = h.length,
    s = area(h) > 0 ? 1 : -1;
  return h.map((p, i) => {
    const a = h[(i + n - 1) % n],
      b = h[(i + 1) % n];
    const n1 = [(p[1] - a[1]) * s, (a[0] - p[0]) * s],
      n2 = [(b[1] - p[1]) * s, (p[0] - b[0]) * s];
    const l1 = Math.hypot(...n1) || 1,
      l2 = Math.hypot(...n2) || 1;
    let m = [n1[0] / l1 + n2[0] / l2, n1[1] / l1 + n2[1] / l2];
    const q = (m[0] * m[0] + m[1] * m[1]) / 2 || 1;
    const f = Math.min(1 / q, 1.6);
    return [p[0] + m[0] * w * f, p[1] + m[1] * w * f];
  });
}
const key = p => Math.round(p[0] * 50) + ',' + Math.round(p[1] * 50);
// union outline of neighbouring faces, cut along the iso line value>=c (so tone borders glide instead of jumping face by face)
function region(faces, c) {
  const E = new Map();
  for (const { p, v } of faces) {
    let q = p;
    if (typeof v === 'number') {
      if (v < c) continue;
    } else {
      q = [];
      for (let i = 0; i < p.length; i++) {
        const j = (i + 1) % p.length,
          a = v[i] - c,
          b = v[j] - c;
        if (a >= 0) q.push(p[i]);
        if (a >= 0 !== b >= 0) {
          const t = a / (a - b);
          q.push([p[i][0] + (p[j][0] - p[i][0]) * t, p[i][1] + (p[j][1] - p[i][1]) * t]);
        }
      }
    }
    if (q.length < 3) continue;
    const k = q.map(key);
    for (let i = 0; i < q.length; i++) {
      const j = (i + 1) % q.length;
      if (k[i] === k[j]) continue;
      const r = k[j] + '|' + k[i];
      if (E.has(r)) E.delete(r);
      else E.set(k[i] + '|' + k[j], [q[i], k[i], k[j]]);
    }
  }
  const from = new Map();
  for (const e of E.values()) {
    if (!from.has(e[1])) from.set(e[1], []);
    from.get(e[1]).push(e);
  }
  const loops = [];
  for (const [k0] of from) {
    let l = from.get(k0);
    while (l && l.length) {
      const o = [];
      let k = k0,
        g = 0;
      while (g++ < 2000) {
        const a = from.get(k);
        if (!a || !a.length) break;
        const e = a.pop();
        o.push(e[0]);
        k = e[2];
        if (k === k0) break;
      }
      if (o.length > 2 && Math.abs(area(o)) > 0.25) loops.push(thin(o, 0.06));
      l = from.get(k0);
    }
  }
  return loops;
}
function clip(poly, ax, lim, keepLess) {
  const o = [];
  const ins = p => (keepLess ? p[ax] <= lim : p[ax] >= lim);
  for (let i = 0; i < poly.length; i++) {
    const a = poly[i],
      b = poly[(i + 1) % poly.length],
      A = ins(a),
      B = ins(b);
    if (A) o.push(a);
    if (A !== B) {
      const t = (lim - a[ax]) / (b[ax] - a[ax]);
      o.push([a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t]);
    }
  }
  return o;
}
const clipBox = (h, x0, x1, y0, y1) => clip(clip(clip(clip(h, 0, x0), 0, x1, true), 1, y0), 1, y1, true);

// ---- ordering
const iv = (pts, n) => {
  let a = 1e9,
    b = -1e9;
  for (const p of pts) {
    const d = dot(p, n);
    if (d < a) a = d;
    if (d > b) b = d;
  }
  return [a, b];
};
function axesOf(s) {
  if (s.ax) return s.ax;
  const o = [],
    e = s.round ? 0.94 : 0.999;
  for (const { n } of s.F) if (!o.some(m => Math.abs(dot(m, n)) > e)) o.push(n);
  return (s.ax = o);
}
function front(A, B, v) {
  // >0: A in front of B
  const ax = [...axesOf(A), ...axesOf(B)];
  for (const d of A.dirs)
    for (const e of B.dirs) {
      const c = cross(d, e);
      if (len(c) > 0.05) ax.push(norm(c));
    }
  let best = -1e9,
    res = 0;
  for (let n of ax) {
    const k = dot(n, v);
    if (Math.abs(k) < 0.02) continue;
    if (k < 0) n = mul(n, -1);
    const a = iv(A.pts, n),
      b = iv(B.pts, n),
      g1 = a[0] - b[1],
      g2 = b[0] - a[1];
    if (g1 > best) {
      best = g1;
      res = 1;
    }
    if (g2 > best) {
      best = g2;
      res = -1;
    }
  }
  return res;
}
function overlap2(a, b) {
  for (const [p, q] of [
    [a, b],
    [b, a]
  ])
    for (let i = 0; i < p.length; i++) {
      const e = p[i],
        f = p[(i + 1) % p.length],
        n = [f[1] - e[1], e[0] - f[0]],
        l = Math.hypot(...n) || 1;
      let m = -1e9;
      for (const r of p) m = Math.max(m, (r[0] * n[0] + r[1] * n[1]) / l);
      let k = 1e9;
      for (const r of q) k = Math.min(k, (r[0] * n[0] + r[1] * n[1]) / l);
      if (k >= m - 0.004) return false;
    }
  return true;
}
let cycles = 0;
function order(items, hulls, inFront, depth) {
  // topological painter sort
  const n = items.length,
    after = Array.from({ length: n }, () => []),
    deg = Array(n).fill(0);
  for (let i = 0; i < n; i++)
    for (let j = i + 1; j < n; j++) {
      if (!overlap2(hulls[i], hulls[j])) continue;
      const f = inFront(items[i], items[j]);
      if (f > 0) {
        after[j].push(i);
        deg[i]++;
      } else if (f < 0) {
        after[i].push(j);
        deg[j]++;
      }
    }
  const left = new Set(items.keys()),
    out = [];
  while (left.size) {
    let pick = -1,
      d = 1e9,
      free = false;
    for (const i of left) {
      const z = depth(items[i]);
      if (deg[i] === 0) {
        if (!free || z < d) {
          pick = i;
          d = z;
          free = true;
        }
      } else if (!free && z < d) {
        pick = i;
        d = z;
      }
    }
    if (!free) {
      cycles++;
      if (globalThis.DBG_ORDER) {
        const nm = i => (items[i].id || 'eq' + i + items[i].mat) + (items[i].g || '');
        let i = [...left][0];
        const seen = [];
        while (!seen.includes(i)) {
          seen.push(i);
          i = [...left].find(q => after[q].includes(i));
        }
        console.log('cycle', seen.slice(seen.indexOf(i)).map(nm).reverse().join(' < '));
      }
    }
    left.delete(pick);
    out.push(items[pick]);
    for (const k of after[pick]) deg[k]--;
  }
  return out;
}

// ---- scene: projection, shading, polygon output
class Scene {
  constructor({ k, ox = 0, oy = 0, mats, rule, lamp = null }) {
    Object.assign(this, VIEW, { k, ox, oy, mats, rule, lamp, lw: 0.9 });
  }
  p(q) {
    const [a, b] = this.P(q);
    return [a * this.k + this.ox, b * this.k + this.oy];
  }
  poly(pts, c, a) {
    const o = { p: pts.map(q => this.p(q)), c };
    if (a !== undefined && a < 1) o.a = a;
    return o;
  }
  col(m, n, f = 1) {
    if (m[0] === '#') return dimmed(m, f);
    const [a, t] = m.split(':');
    const M = this.mats[a];
    const v = dot(n, this.L);
    return dimmed(M[t !== undefined ? +t : v >= LIGHT ? 0 : v >= MID ? 1 : 2], f);
  }
  hull(s) {
    return hull2(s.pts.map(q => this.p(q)));
  }
  outline(s, out) {
    const m = this.mats[s.mat];
    out.push({ p: grow(thin(this.hull(s), 0.04), this.lw / 2), c: dimmed(m[3] || m[2], s.dim || 1) });
  }
  // one solid = [outline] + dark silhouette + mid region + light region + optional rim light + decals
  solid(s, out = [], withLine = true) {
    const m = this.mats[s.mat],
      f = s.dim || 1,
      faces = [];
    for (const q of s.F) {
      if (dot(q.n, this.v) <= 1e-4) continue;
      let p = q.f.map(x => this.p(x)),
        nn = q.vn;
      const ar = area(p);
      if (Math.abs(ar) < 1e-6) continue;
      if (ar < 0) {
        p = p.slice().reverse();
        nn = nn && nn.slice().reverse();
      }
      faces.push({ p, nn, n: q.t || q.n });
    }
    const val = L => faces.map(q => ({ p: q.p, v: q.nn ? q.nn.map(x => dot(x, L)) : dot(q.n, L) }));
    if (withLine) this.outline(s, out);
    if (!withLine || m[3]) {
      const h = thin(this.hull(s), 0.04);
      out.push({ p: withLine ? h : grow(h, -0.45), c: dimmed(m[2], f) });
    } // chain members: slightly smaller, no dark fringe at the joint
    const main = val(this.L),
      put = (loops, c, a) => {
        if (loops.length === 1) out.push({ p: loops[0], c, ...(a && a < 1 ? { a } : {}) });
        else if (loops.length) out.push({ pp: loops, c, ...(a && a < 1 ? { a } : {}) });
      };
    put(region(main, MID), dimmed(m[1], f));
    put(region(main, LIGHT), dimmed(m[0], f));
    if (m.rim && s.round) put(region(val(m.rim.L), m.rim.t), dimmed(m.rim.c, f));
    for (const e of s.decals) if (dot(e.n, this.v) > 0.01) out.push(this.poly(e.pts, this.col(e.m, e.n, f), e.a));
    return out;
  }
  sort(list) {
    const v = this.v;
    const hs = new Map(list.map(s => [s, hull2(s.pts.map(q => this.P(q)))]));
    this._h = hs;
    return order(
      list,
      list.map(s => hs.get(s)),
      (a, b) => this.cmp(a, b),
      s => dot(mean(s.pts), v)
    );
  }
  cmp(a, b) {
    const r = this.rule && (a.id || b.id) ? this.rule(a, b) || -this.rule(b, a) : 0;
    return r || front(a, b, this.v);
  }
  solids(list, out = []) {
    const o = this.sort(list),
      first = {};
    o.forEach((s, i) => {
      if (!s.chain) {
        this.solid(s, out);
        return;
      } // members of a chain share one outline, so joints show no seam
      if (first[s.chain] === undefined) {
        first[s.chain] = i;
        for (const q of o) if (q.chain === s.chain) this.outline(q, out);
        this.solid(s, out, false);
        return;
      }
      let free = true;
      for (let j = first[s.chain] + 1; j < i && free; j++)
        if (o[j].chain !== s.chain && overlap2(this._h.get(o[j]), this._h.get(s))) free = false;
      if (!free) this.outline(s, out);
      this.solid(s, out, false);
    });
    return out;
  }
  // shadow on the floor: all contours in ONE path, so overlaps do not darken twice
  shadow(solids, { c = '#000000', a = 0.4, box = [0, 8, 0, 8], z = 0 } = {}) {
    const pp = [],
      S = this.lamp;
    for (const s of solids) {
      const h0 = s.pts.map(p => {
        const h = Math.max(0, p[2] - z);
        if (S) {
          const f = h / (S[2] - p[2]);
          return [p[0] + (p[0] - S[0]) * f, p[1] + (p[1] - S[1]) * f];
        }
        return [p[0] - (this.L[0] * h) / this.L[2], p[1] - (this.L[1] * h) / this.L[2]];
      });
      const h = clipBox(hull2(h0), ...box);
      if (h.length > 2) {
        let q = thin(
          h.map(p => this.p([p[0], p[1], z])),
          0.15
        );
        if (area(q) < 0) q.reverse();
        if (area(q) > 0.5) pp.push(q);
      }
    }
    return pp.length ? { pp, c, a } : null;
  }
}
// item footprint (x,y,w,d) with rotation r = quarter turns clockwise on screen (+x towards +y). p = point, v = direction
function xform({ x = 0, y = 0, w = 1, d = 1, r = 0 } = {}) {
  const R = [p => p, ([a, b, c]) => [-b, a, c], ([a, b, c]) => [-a, -b, c], ([a, b, c]) => [b, -a, c]][r & 3],
    o = [
      [0, 0],
      [d, 0],
      [w, d],
      [0, w]
    ][r & 3];
  const I = [p => p, ([a, b, c]) => [b, -a, c], ([a, b, c]) => [-a, -b, c], ([a, b, c]) => [-b, a, c]][r & 3];
  return {
    r: r & 3,
    yaw: 90 * (r & 3),
    v: R,
    inv: q => I([q[0] - x - o[0], q[1] - y - o[1], q[2]]),
    p: q => {
      const t = R(q);
      return [t[0] + x + o[0], t[1] + y + o[1], t[2]];
    },
    w: r & 1 ? d : w,
    d: r & 1 ? w : d,
    x,
    y
  };
}
const place = (solids, X, o = {}) =>
  solids.map(s => ({
    ...s,
    ...o,
    ax: axesOf(s).map(X.v),
    dirs: s.dirs.map(X.v),
    pts: s.pts.map(X.p),
    F: s.F.map(q => ({ ...q, f: q.f.map(X.p), n: X.v(q.n), ...(q.t ? { t: X.v(q.t) } : {}), ...(q.vn ? { vn: q.vn.map(X.v) } : {}) })),
    decals: s.decals.map(d => ({ ...d, pts: d.pts.map(X.p), n: X.v(d.n) })),
    ...(s.a ? { a: X.p(s.a), b: X.p(s.b), d: X.v(s.d) } : {}),
    ...(s.seg ? { seg: s.seg.map(X.p) } : {})
  }));
const count = pr => pr.reduce((n, q) => n + (q.pp ? q.pp.length : q.p ? 1 : 0), 0),
  verts = pr => pr.reduce((n, q) => n + (q.pp ? q.pp.reduce((a, b) => a + b.length, 0) : q.p ? q.p.length : 0), 0);
const seed = s => () => (s = (s * 16807) % 2147483647) / 2147483647;
const cycleCount = () => cycles;
export {
  front,
  axesOf,
  iv,
  overlap2,
  add,
  sub,
  mul,
  dot,
  cross,
  norm,
  len,
  mean,
  VIEW,
  Builder,
  Scene,
  hull2,
  clip,
  clipBox,
  order,
  place,
  xform,
  area,
  thin,
  grow,
  mix,
  dimmed,
  rgb,
  hex,
  count,
  verts,
  seed,
  cycleCount
};
