// Fast path for everything that moves. Solids are built ONCE as rigid meshes, per frame only transformed, sorted and filled.
// No hashing, no point lists: tone borders are traced through precomputed neighbour edges into reused typed arrays.
import { norm, cross, sub, dot, mean, dimmed } from './engine.js';
const LIGHT = 0.6,
  MID = -0.12,
  C30 = Math.sqrt(3) / 2,
  VX = 1 / Math.sqrt(3),
  L0 = norm([-0.5, 0.34, 0.8]);

/** Convex solid of the Builder (local coordinates) -> mesh with shared vertices, neighbours and normals. */
export function toMesh(s, o = {}) {
  const ids = new Map(),
    P = [],
    N = [],
    F = [],
    FN = [],
    flat = [],
    key = p => p.map(v => Math.round(v * 5e4)).join();
  const vert = p => {
    const k = key(p);
    if (!ids.has(k)) {
      ids.set(k, P.length);
      P.push(p);
      N.push(null);
    }
    return ids.get(k);
  };
  const c = mean(s.pts);
  for (const q of s.F) {
    let l = q.f.map(vert),
      w = q.vn || null,
      n = q.t || q.n;
    const cl = [],
      cw = [];
    l.forEach((v, i) => {
      if (v !== l[(i + 1) % l.length]) {
        cl.push(v);
        w && cw.push(w[i]);
      }
    });
    l = cl;
    if (l.length < 3) continue;
    let nn = [0, 0, 0];
    for (let i = 0; i < l.length; i++) {
      const a = cross(sub(P[l[i]], P[l[0]]), sub(P[l[(i + 1) % l.length]], P[l[0]]));
      nn = [nn[0] + a[0], nn[1] + a[1], nn[2] + a[2]];
    }
    if (Math.hypot(...nn) < 1e-9) continue;
    if (dot(nn, sub(mean(l.map(i => P[i])), c)) < 0) {
      l.reverse();
      cw.reverse();
    }
    if (w)
      l.forEach((v, i) => {
        N[v] = N[v] || cw[i];
      });
    F.push(l);
    FN.push([q.n, n]);
    flat.push(w ? 0 : 1);
  }
  const ed = new Map(),
    T = [],
    E = [];
  let ne = 0;
  F.forEach((l, f) => {
    T.push(new Int16Array(l.length).fill(-1));
    E.push(new Int16Array(l.length));
    l.forEach((a, i) => {
      const b = l[(i + 1) % l.length],
        r = ed.get(b + '|' + a);
      if (r) {
        T[f][i] = r[0];
        T[r[0]][r[1]] = f;
        E[f][i] = E[r[0]][r[1]];
      } else {
        E[f][i] = ne++;
        ed.set(a + '|' + b, [f, i]);
      }
    });
  });
  const fl = a => Float32Array.from(a.flat());
  return {
    nv: P.length,
    ne,
    P: fl(P),
    N: fl(N.map(n => n || [0, 0, 1])),
    F: F.map(l => Int16Array.from(l)),
    FN: fl(FN.map(n => n[0])),
    FT: fl(FN.map(n => n[1])),
    flat,
    T,
    E,
    mat: s.mat,
    round: !!s.round,
    dirs: (s.dirs || []).slice(0, 3),
    seg: o.seg || s.seg || (s.a ? [s.a, s.b] : null),
    decals: s.decals.map(d => ({ P: fl(d.pts), n: d.n, m: d.m, a: d.a })),
    c
  };
}
let uid = 0;
/** One moving solid: mesh + transform (columns u, w, d and origin o; nu, nw, nd = the same without stretching). */
export class Part {
  constructor(mesh, o = {}) {
    Object.assign(this, { mesh, id: '', g: 0, chain: '', fig: false, dim: 1, on: true, uid: ++uid }, o);
    const n = mesh.nv;
    this.M = new Float64Array([1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0]);
    this.R = this.M.slice(0, 9);
    this.W = new Float32Array(3 * n);
    this.X = new Float32Array(n);
    this.Y = new Float32Array(n);
    this.V = new Float32Array(n);
    this.vis = new Uint8Array(mesh.F.length);
    this.sil = new Float32Array(2 * (n + mesh.ne));
    this.ns = 0;
    this.bb = new Float32Array(4);
    this.c = [0, 0, 0];
    this.seg = mesh.seg
      ? [
          [0, 0, 0],
          [0, 0, 0]
        ]
      : null;
    this.ax = mesh.dirs.map(() => [0, 0, 0]);
    this.k = 0;
    this.rad = 0;
  }
  /** columns u, w, d (unit) at origin o, d stretched by s */
  set(u, w, d, o, s = 1) {
    const M = this.M,
      R = this.R;
    for (let i = 0; i < 3; i++) {
      R[i] = M[i] = u[i];
      R[i + 3] = M[i + 3] = w[i];
      R[i + 6] = d[i];
      M[i + 6] = d[i] * s;
      M[i + 9] = o[i];
    }
  }
  /** mesh along +z laid along a->b (stretched to its length when len is given) */
  along(a, b, len = 0) {
    let x = b[0] - a[0],
      y = b[1] - a[1],
      z = b[2] - a[2];
    const l = Math.hypot(x, y, z) || 1e-6;
    x /= l;
    y /= l;
    z /= l;
    let ux = y - z,
      uy = z - x,
      uz = x - y,
      m = Math.hypot(ux, uy, uz); // u = d x view: outline vertices stay on the outline
    if (m < 1e-3) {
      ux = 0.7071;
      uy = -0.7071;
      uz = 0;
      m = 1;
    }
    ux /= m;
    uy /= m;
    uz /= m;
    const M = this.M,
      R = this.R,
      s = len ? l / len : 1;
    M[0] = R[0] = ux;
    M[1] = R[1] = uy;
    M[2] = R[2] = uz;
    M[3] = R[3] = y * uz - z * uy;
    M[4] = R[4] = z * ux - x * uz;
    M[5] = R[5] = x * uy - y * ux;
    R[6] = x;
    R[7] = y;
    R[8] = z;
    M[6] = x * s;
    M[7] = y * s;
    M[8] = z * s;
    M[9] = a[0];
    M[10] = a[1];
    M[11] = a[2];
  }
}
const mulM = (M, x, y, z, out) => {
  out[0] = M[0] * x + M[3] * y + M[6] * z + M[9];
  out[1] = M[1] * x + M[4] * y + M[7] * z + M[10];
  out[2] = M[2] * x + M[5] * y + M[8] * z + M[11];
};
const MAXID = 4096,
  nxt = new Int32Array(MAXID).fill(-1),
  used = new Int32Array(MAXID),
  CX = new Float32Array(MAXID),
  CY = new Float32Array(MAXID),
  tmp = [0, 0, 0];

export class LiveRenderer {
  constructor(mats, lamp = null) {
    this.mats = mats;
    this.lamp = lamp;
    this.k = 33;
    this.ox = 0;
    this.oy = 0;
    this.cache = new Map();
    this.kept = new Map(); // pair of machine parts -> order
    this.polys = 0;
    this.cyc = 0;
    this.n = 0;
    this.after = [];
    this.deg = new Int16Array(512);
    this.lw = 0.9;
    this.px = 1;
    this.or = 1;
    this.clip = null;
  }
  setMats(m) {
    this.mats = m;
    this.cache.clear();
  }
  color(mat, i, dim) {
    const q = Math.round(dim * 40),
      k = mat + i + '/' + q;
    let c = this.cache.get(k);
    if (c === undefined) {
      const m = this.mats[mat];
      const h = i === 9 ? m.rim && m.rim.c : i === 3 ? m[3] || m[2] : m[i];
      c = h ? dimmed(h, q / 40) : null;
      this.cache.set(k, c);
    }
    return c;
  }
  decalColor(d, R, dim) {
    if (d.m[0] === '#') return d.m;
    const j = d.m.indexOf(':');
    if (j > 0) return this.color(d.m.slice(0, j), +d.m.slice(j + 1), dim);
    const v = this.nl(d.n, R);
    return this.color(d.m, v >= LIGHT ? 0 : v >= MID ? 1 : 2, dim);
  }
  nl(n, R) {
    return (
      (R[0] * n[0] + R[3] * n[1] + R[6] * n[2]) * L0[0] +
      (R[1] * n[0] + R[4] * n[1] + R[7] * n[2]) * L0[1] +
      (R[2] * n[0] + R[5] * n[1] + R[8] * n[2]) * L0[2]
    );
  }
  /** world points, screen points, visible faces, outline */
  update(p) {
    const m = p.mesh,
      M = p.M,
      R = p.R,
      P = m.P,
      W = p.W,
      X = p.X,
      Y = p.Y,
      k = this.k,
      kc = k * C30,
      ox = this.ox,
      oy = this.oy;
    let x0 = 1e9,
      x1 = -1e9,
      y0 = 1e9,
      y1 = -1e9;
    for (let i = 0, j = 0; i < m.nv; i++, j += 3) {
      const a = P[j],
        b = P[j + 1],
        c = P[j + 2],
        x = M[0] * a + M[3] * b + M[6] * c + M[9],
        y = M[1] * a + M[4] * b + M[7] * c + M[10],
        z = M[2] * a + M[5] * b + M[8] * c + M[11];
      W[j] = x;
      W[j + 1] = y;
      W[j + 2] = z;
      const u = (X[i] = (x - y) * kc + ox),
        v = (Y[i] = ((x + y) * 0.5 - z) * k + oy);
      if (u < x0) x0 = u;
      if (u > x1) x1 = u;
      if (v < y0) y0 = v;
      if (v > y1) y1 = v;
    }
    p.bb[0] = x0;
    p.bb[1] = y0;
    p.bb[2] = x1;
    p.bb[3] = y1;
    const vx = R[0] + R[1] + R[2],
      vy = R[3] + R[4] + R[5],
      vz = R[6] + R[7] + R[8],
      FN = m.FN,
      vis = p.vis;
    for (let f = 0, j = 0; f < vis.length; f++, j += 3) vis[f] = FN[j] * vx + FN[j + 1] * vy + FN[j + 2] * vz > 1e-4 ? 1 : 0;
    mulM(M, m.c[0], m.c[1], m.c[2], p.c);
    if (p.seg) {
      mulM(M, ...m.seg[0], p.seg[0]);
      mulM(M, ...m.seg[1], p.seg[1]);
    }
    for (let i = 0; i < p.ax.length; i++) {
      const d = m.dirs[i],
        a = p.ax[i];
      for (let q = 0; q < 3; q++) a[q] = R[q] * d[0] + R[q + 3] * d[1] + R[q + 6] * d[2];
    }
    let n = 0;
    for (let f = 0; f < vis.length; f++)
      if (vis[f]) {
        const l = m.F[f],
          T = m.T[f];
        for (let i = 0; i < l.length; i++)
          if (T[i] < 0 || !vis[T[i]]) {
            nxt[l[i]] = l[i + 1 < l.length ? i + 1 : 0];
            used[n++] = l[i];
          }
      }
    let s = 0;
    if (n) {
      let v = used[0],
        g = 0;
      while (v >= 0 && g++ < n + 1 && s < n) {
        p.sil[2 * s] = X[v];
        p.sil[2 * s + 1] = Y[v];
        s++;
        v = nxt[v];
        if (v === used[0]) break;
      }
      for (let i = 0; i < n; i++) nxt[used[i]] = -1;
    }
    p.ns = s;
  }
  values(p, Lx, Ly, Lz) {
    const R = p.R,
      N = p.mesh.N,
      a = R[0] * Lx + R[1] * Ly + R[2] * Lz,
      b = R[3] * Lx + R[4] * Ly + R[5] * Lz,
      c = R[6] * Lx + R[7] * Ly + R[8] * Lz,
      V = p.V;
    for (let i = 0, j = 0; i < V.length; i++, j += 3) V[i] = N[j] * a + N[j + 1] * b + N[j + 2] * c;
    this.fa = a;
    this.fb = b;
    this.fc = c;
  }
  /** adds the region value >= t to the current path, returns true when something was added */
  region(ctx, p, t) {
    const m = p.mesh,
      X = p.X,
      Y = p.Y,
      V = p.V,
      vis = p.vis,
      FT = m.FT,
      nv = m.nv;
    let n = 0,
      any = false;
    for (let f = 0; f < vis.length; f++) {
      if (!vis[f]) continue;
      const l = m.F[f],
        len = l.length;
      if (m.flat[f]) {
        if (FT[3 * f] * this.fa + FT[3 * f + 1] * this.fb + FT[3 * f + 2] * this.fc < t) continue;
        ctx.moveTo(X[l[0]], Y[l[0]]);
        for (let i = 1; i < len; i++) ctx.lineTo(X[l[i]], Y[l[i]]);
        ctx.closePath();
        any = true;
        this.polys++;
        continue;
      }
      const T = m.T[f],
        E = m.E[f];
      let out = -1,
        inn = -1;
      for (let i = 0; i < len; i++) {
        const a = l[i],
          b = l[i + 1 < len ? i + 1 : 0],
          va = V[a] - t,
          vb = V[b] - t,
          A = va >= 0,
          B = vb >= 0;
        if (!A && !B) continue;
        let ia = a,
          ib = b;
        if (A !== B) {
          const id = nv + E[i],
            q = va / (va - vb);
          CX[id] = X[a] + (X[b] - X[a]) * q;
          CY[id] = Y[a] + (Y[b] - Y[a]) * q;
          if (A) {
            ib = id;
            out = id;
          } else {
            ia = id;
            inn = id;
          }
        }
        const g = T[i];
        if (g < 0 || !vis[g] || m.flat[g]) {
          if (nxt[ia] < 0) used[n++] = ia;
          nxt[ia] = ib;
        }
      }
      if (out >= 0 && inn >= 0) {
        if (nxt[out] < 0) used[n++] = out;
        nxt[out] = inn;
      }
    }
    for (let i = 0; i < n; i++) {
      let v = used[i];
      if (nxt[v] < 0) continue;
      let g = 0;
      const st = v;
      while (v >= 0 && g < 400) {
        const x = v < nv ? X[v] : CX[v],
          y = v < nv ? Y[v] : CY[v];
        g++ ? ctx.lineTo(x, y) : ctx.moveTo(x, y);
        const w = nxt[v];
        nxt[v] = -1;
        v = w;
      }
      if (g) {
        ctx.closePath();
        any = true;
        this.polys++;
      }
      void st;
    }
    return any;
  }
  silPath(ctx, p, w) {
    // outline moved outwards by w pixels
    const s = p.sil,
      n = p.ns;
    if (n < 3) return;
    for (let i = 0; i < n; i++) {
      const a = i ? i - 1 : n - 1,
        b = i + 1 < n ? i + 1 : 0,
        x = s[2 * i],
        y = s[2 * i + 1];
      let nx = y - s[2 * a + 1],
        ny = s[2 * a] - x,
        mx = s[2 * b + 1] - y,
        my = x - s[2 * b],
        l = Math.hypot(nx, ny) || 1,
        q = Math.hypot(mx, my) || 1;
      nx = nx / l + mx / q;
      ny = ny / l + my / q;
      const d = (nx * nx + ny * ny) / 2 || 1,
        f = w * Math.min(1.6, 1 / d),
        X = x + nx * f * this.or,
        Y = y + ny * f * this.or;
      i ? ctx.lineTo(X, Y) : ctx.moveTo(X, Y);
    }
    ctx.closePath();
    this.polys++;
  }
  /** runs f inside the door opening */
  clipped(ctx, p, f) {
    p.cut = false;
    ctx.save();
    ctx.beginPath();
    this.clip(ctx);
    ctx.clip();
    f();
    ctx.restore();
    p.cut = true;
  }
  outline(ctx, p) {
    if (p.cut && this.clip) {
      this.clipped(ctx, p, () => this.outline(ctx, p));
      return;
    }
    ctx.fillStyle = this.color(p.mesh.mat, 3, p.dim);
    ctx.beginPath();
    this.silPath(ctx, p, this.lw / 2);
    ctx.fill();
  }
  paint(ctx, p, line = true) {
    if (p.cut && this.clip) {
      this.clipped(ctx, p, () => this.paint(ctx, p, line));
      return;
    }
    const m = p.mesh,
      mt = this.mats[m.mat],
      d = p.dim;
    if (line) this.outline(ctx, p);
    if (!line || mt[3]) {
      ctx.fillStyle = this.color(m.mat, 2, d);
      ctx.beginPath();
      this.silPath(ctx, p, line ? 0 : -0.45 * this.px);
      ctx.fill();
    }
    this.values(p, L0[0], L0[1], L0[2]);
    ctx.beginPath();
    if (this.region(ctx, p, MID)) {
      ctx.fillStyle = this.color(m.mat, 1, d);
      ctx.fill();
    }
    ctx.beginPath();
    if (this.region(ctx, p, LIGHT)) {
      ctx.fillStyle = this.color(m.mat, 0, d);
      ctx.fill();
    }
    if (mt.rim && m.round) {
      const r = mt.rim;
      this.values(p, r.L[0], r.L[1], r.L[2]);
      ctx.beginPath();
      if (this.region(ctx, p, r.t)) {
        ctx.fillStyle = this.color(m.mat, 9, d);
        ctx.fill();
      }
    }
    const R = p.R,
      M = p.M,
      k = this.k,
      kc = k * C30;
    for (const e of m.decals) {
      const n = e.n;
      if (
        R[0] * n[0] + R[3] * n[1] + R[6] * n[2] + R[1] * n[0] + R[4] * n[1] + R[7] * n[2] + R[2] * n[0] + R[5] * n[1] + R[8] * n[2] <
        0.02
      )
        continue;
      const q = e.P;
      ctx.fillStyle = this.decalColor(e, R, d);
      if (e.a !== undefined) ctx.globalAlpha = e.a;
      ctx.beginPath();
      for (let j = 0; j < q.length; j += 3) {
        mulM(M, q[j], q[j + 1], q[j + 2], tmp);
        const x = (tmp[0] - tmp[1]) * kc + this.ox,
          y = ((tmp[0] + tmp[1]) * 0.5 - tmp[2]) * k + this.oy;
        j ? ctx.lineTo(x, y) : ctx.moveTo(x, y);
      }
      ctx.closePath();
      ctx.fill();
      this.polys++;
      if (e.a !== undefined) ctx.globalAlpha = 1;
    }
  }
  // ---- order
  overlap(a, b) {
    const p = a.bb,
      q = b.bb;
    if (p[0] > q[2] || q[0] > p[2] || p[1] > q[3] || q[1] > p[3]) return false;
    return this.sepBy(a, b) && this.sepBy(b, a);
  }
  sepBy(a, b) {
    const s = a.sil,
      n = a.ns,
      t = b.sil,
      m = b.ns,
      o = this.or;
    for (let i = 0; i < n; i++) {
      const j = i + 1 < n ? i + 1 : 0,
        nx = (s[2 * j + 1] - s[2 * i + 1]) * o,
        ny = (s[2 * i] - s[2 * j]) * o,
        l = Math.hypot(nx, ny);
      if (l < 0.02) continue;
      const c = nx * s[2 * i] + ny * s[2 * i + 1] - 0.15 * l * this.px;
      let out = true;
      for (let q = 0; q < m; q++)
        if (nx * t[2 * q] + ny * t[2 * q + 1] < c) {
          out = false;
          break;
        }
      if (out) return false;
    }
    return true;
  }
  try(A, B, x, y, z) {
    // one candidate plane; keeps the widest gap in this.best
    const l = Math.hypot(x, y, z);
    if (l < 0.05) return;
    let k = ((x + y + z) * VX) / l;
    if (k > -0.02 && k < 0.02) return;
    const s = (k < 0 ? -1 : 1) / l;
    x *= s;
    y *= s;
    z *= s;
    const P = A.W,
      Q = B.W;
    let a0 = 1e9,
      a1 = -1e9,
      b0 = 1e9,
      b1 = -1e9;
    for (let i = 0; i < P.length; i += 3) {
      const d = P[i] * x + P[i + 1] * y + P[i + 2] * z;
      if (d < a0) a0 = d;
      if (d > a1) a1 = d;
    }
    for (let i = 0; i < Q.length; i += 3) {
      const d = Q[i] * x + Q[i + 1] * y + Q[i + 2] * z;
      if (d < b0) b0 = d;
      if (d > b1) b1 = d;
    }
    if (a0 - b1 > this.best) {
      this.best = a0 - b1;
      this.res = 1;
    }
    if (b0 - a1 > this.best) {
      this.best = b0 - a1;
      this.res = -1;
    }
  }
  front(A, B) {
    // >0: A in front of B
    this.best = -1e9;
    this.res = 0;
    for (const a of A.ax) this.try(A, B, a[0], a[1], a[2]);
    for (const b of B.ax) this.try(A, B, b[0], b[1], b[2]);
    for (const a of A.ax)
      for (const b of B.ax) this.try(A, B, a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]);
    if (A.seg && B.seg) {
      closest(A.seg, B.seg);
      this.try(A, B, cp[0] - cp[3], cp[1] - cp[4], cp[2] - cp[5]);
    } else if (A.seg || B.seg) {
      const s = A.seg ? A : B,
        o = A.seg ? B : A;
      PT[0] = PT[1] = o.c;
      closest(s.seg, PT);
      this.try(A, B, cp[0] - cp[3], cp[1] - cp[4], cp[2] - cp[5]);
    }
    return this.res;
  }
  cmp(a, b) {
    const r = rule(a, b) || -rule(b, a);
    return r || this.front(a, b);
  }
  /** order of two machine parts. It only changes when they move against each other, so it is kept */
  rigid(a, b) {
    const key = a.uid * 1048576 + b.uid,
      A = a.M,
      B = b.M;
    let e = this.kept.get(key);
    if (e) {
      const q = e.q;
      let same = true;
      for (let i = 0; i < 9 && same; i++) same = Math.abs(A[i] - q[i]) < 1e-4 && Math.abs(B[i] - q[i + 9]) < 1e-4;
      for (let i = 0; i < 3 && same; i++) same = Math.abs(A[i + 9] - B[i + 9] - q[i + 18]) < 1e-4;
      if (same) return e.f;
    } else {
      if (this.kept.size > 6000) this.kept.clear();
      this.kept.set(key, (e = { f: 0, q: new Float64Array(21) }));
    }
    for (let i = 0; i < 9; i++) {
      e.q[i] = A[i];
      e.q[i + 9] = B[i];
    }
    for (let i = 0; i < 3; i++) e.q[i + 18] = A[i + 9] - B[i + 9];
    return (e.f = this.overlap(a, b) ? this.cmp(a, b) : 0);
  }
  sort(list) {
    // painter order; parts in front come later
    const n = list.length,
      af = this.after,
      deg = this.deg;
    while (af.length < n) af.push([]);
    for (let i = 0; i < n; i++) {
      af[i].length = 0;
      deg[i] = 0;
    }
    for (let i = 0; i < n; i++)
      for (let j = i + 1; j < n; j++) {
        const a = list[i],
          b = list[j];
        const f = a.fig || b.fig ? (this.overlap(a, b) ? this.cmp(a, b) : 0) : this.rigid(a, b);
        if (f > 0) {
          af[j].push(i);
          deg[i]++;
        } else if (f < 0) {
          af[i].push(j);
          deg[j]++;
        }
      }
    const out = this.out || (this.out = []);
    out.length = 0;
    for (let s = 0; s < n; s++) {
      let pick = -1,
        d = 1e9,
        free = false;
      for (let i = 0; i < n; i++) {
        if (deg[i] < 0) continue;
        const c = list[i].c,
          z = c[0] + c[1] + c[2];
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
      if (!free) this.cyc++;
      deg[pick] = -1;
      out.push(list[pick]);
      for (const k of af[pick]) if (deg[k] > 0) deg[k]--;
    }
    return out;
  }
  /** scale in device pixels per tile, origin, px = device pixels per CSS pixel */
  prepare(k, ox, oy, px = 1) {
    if (k !== this.k) this.kept.clear();
    this.k = k;
    this.ox = ox;
    this.oy = oy;
    this.px = px;
    this.lw = 0.9 * px;
  }
  draw(ctx, list) {
    // list has to be updated before
    const o = this.sort(list),
      n = o.length;
    for (let i = 0; i < n; i++) o[i].k = 0;
    for (let i = 0; i < n; i++) {
      const p = o[i];
      if (!p.chain) {
        this.paint(ctx, p);
        continue;
      }
      let f = -1;
      for (let j = 0; j < i; j++)
        if (o[j].chain === p.chain) {
          f = j;
          break;
        }
      if (f < 0) {
        for (let j = i; j < n; j++) if (o[j].chain === p.chain) this.outline(ctx, o[j]);
        this.paint(ctx, p, false);
        continue;
      }
      let free = true;
      for (let j = f + 1; j < i && free; j++) if (o[j].chain !== p.chain && this.overlap(o[j], p)) free = false;
      if (!free) this.outline(ctx, p);
      this.paint(ctx, p, false);
    }
  }
  /** shadow of the given parts on the floor, one path */
  shadow(ctx, list, alpha, box, z0 = 0) {
    ctx.fillStyle = '#000';
    ctx.globalAlpha = alpha;
    ctx.beginPath();
    const S = this.lamp,
      k = this.k,
      kc = k * C30;
    for (const p of list) {
      const W = p.W;
      let n = 0;
      for (let i = 0; i < W.length; i += 3) {
        const h = Math.max(0, W[i + 2] - z0);
        let x, y;
        if (S) {
          const f = h / (S[2] - W[i + 2]);
          x = W[i] + (W[i] - S[0]) * f;
          y = W[i + 1] + (W[i + 1] - S[1]) * f;
        } else {
          x = W[i] - (L0[0] * h) / L0[2];
          y = W[i + 1] - (L0[1] * h) / L0[2];
        }
        HX[n] = Math.max(box[0], Math.min(box[2], x));
        HY[n++] = Math.max(box[1], Math.min(box[3], y));
      }
      const m = hull(n);
      for (let i = 0; i < m; i++) {
        const x = HX[HI[i]],
          y = HY[HI[i]],
          u = (x - y) * kc + this.ox,
          v = ((x + y) * 0.5 - z0) * k + this.oy;
        i ? ctx.lineTo(u, v) : ctx.moveTo(u, v);
      }
      if (m > 2) {
        ctx.closePath();
        this.polys++;
      }
    }
    ctx.fill();
    ctx.globalAlpha = 1;
  }
}
const HX = new Float32Array(512),
  HY = new Float32Array(512),
  HI = new Int16Array(512),
  HO = new Int16Array(512),
  PT = [null, null];
function hull(n) {
  // gift wrapping over few directions is enough for a soft shadow: extreme points in 14 directions
  let m = 0,
    last = -1;
  for (let a = 0; a < 14; a++) {
    const cx = COS[a],
      cy = SIN[a];
    let b = -1e9,
      k = 0;
    for (let i = 0; i < n; i++) {
      const d = HX[i] * cx + HY[i] * cy;
      if (d > b + 1e-7) {
        b = d;
        k = i;
      }
    }
    if (k !== last && !(m && HI[0] === k)) {
      HI[m++] = k;
      last = k;
    }
  }
  return m;
}
const COS = Float32Array.from({ length: 14 }, (_, i) => Math.cos((i * Math.PI) / 7)),
  SIN = Float32Array.from({ length: 14 }, (_, i) => Math.sin((i * Math.PI) / 7));
void HO;
// closest points of two segments -> cp = [ax,ay,az,bx,by,bz]
const cp = new Float64Array(6);
export function closest(A, B) {
  const p = A[0],
    q = A[1],
    r = B[0],
    s = B[1],
    d1x = q[0] - p[0],
    d1y = q[1] - p[1],
    d1z = q[2] - p[2],
    d2x = s[0] - r[0],
    d2y = s[1] - r[1],
    d2z = s[2] - r[2],
    rx = p[0] - r[0],
    ry = p[1] - r[1],
    rz = p[2] - r[2];
  const a = d1x * d1x + d1y * d1y + d1z * d1z || 1e-9,
    e = d2x * d2x + d2y * d2y + d2z * d2z || 1e-9,
    f = d2x * rx + d2y * ry + d2z * rz,
    c = d1x * rx + d1y * ry + d1z * rz,
    b = d1x * d2x + d1y * d2y + d1z * d2z,
    D = a * e - b * b;
  const cl = x => (x < 0 ? 0 : x > 1 ? 1 : x);
  let u = D > 1e-9 ? cl((b * f - c * e) / D) : 0.5,
    t = (b * u + f) / e;
  if (t < 0) {
    t = 0;
    u = cl(-c / a);
  } else if (t > 1) {
    t = 1;
    u = cl((b - c) / a);
  }
  cp[0] = p[0] + d1x * u;
  cp[1] = p[1] + d1y * u;
  cp[2] = p[2] + d1z * u;
  cp[3] = r[0] + d2x * t;
  cp[4] = r[1] + d2y * t;
  cp[5] = r[2] + d2z * t;
  return cp;
}
const vd = (a, b) => a[0] - b[0] + a[1] - b[1] + a[2] - b[2]; // distance towards the viewer (times sqrt 3)
const J2 = (a, b, p) => (vd(a.c, p) - vd(b.c, p) >= 0 ? 1 : -1),
  up = s => vd(s[1], s[0]) > 0;
/** order rules for joints and grips (same as rule() in figure.js) */
function rule(a, b) {
  const i = a.id,
    k = b.id;
  if (!i || !k) return 0;
  const same = a.g === b.g;
  if (same) {
    if ((i === 'slv' && k === 'ua') || (i === 'sho' && k === 'th')) return up(b.seg) ? -1 : 1;
    if ((i === 'ua' && k === 'fa') || (i === 'fa' && k === 'hand') || (i === 'th' && k === 'shn') || (i === 'sho' && k === 'shn'))
      return J2(a, b, b.seg[0]);
    if (i === 'shn' && (k === 'foot' || k === 'sole')) return 1;
    if (i === 'foot' && k === 'sole') return vd(a.c, b.c) > 0 ? 1 : -1;
  }
  if (i === 'pel' && k === 'sho') return vd(b.seg[1], b.seg[0]) > 0.035 ? -1 : 1;
  if ((i === 'belly' && k === 'pel') || (i === 'chest' && (k === 'belly' || k === 'pel')) || (i === 'belly' && k === 'sho'))
    return vd(a.c, b.c) >= 0 ? 1 : -1;
  if (i === 'chest' && k === 'neck') return up(b.seg) ? -1 : 1;
  if ((i === 'head' || i === 'hair') && k === 'neck') return 1;
  if (i === 'hair' && k === 'head') return vd(a.c, b.c) >= 0 ? 1 : -1;
  if (i === 'tail' && k === 'tail') return vd(a.c, b.c) >= 0 ? 1 : -1;
  if (i === 'gap' && k === 'stk') return -1;
  if (i === 'glove' && (k === 'hand' || (k === 'fa' && same))) return k === 'hand' ? 1 : vd(a.c, b.c) >= 0 ? 1 : -1;
  if (k === 'grip' && (b.g === a.g || !b.g)) {
    if (i === 'hand') return 1;
    if (i === 'fa' && b.seg) {
      closest(a.seg, b.seg);
      if (Math.hypot(a.seg[1][0] - cp[3], a.seg[1][1] - cp[4], a.seg[1][2] - cp[5]) < 0.12) return up(a.seg) ? -1 : 1;
    }
  }
  if (a.fig && b.fig && a.seg && b.seg && a.limb && b.limb) {
    closest(a.seg, b.seg);
    const d = cp[0] - cp[3] + cp[1] - cp[4] + cp[2] - cp[5];
    if (d > 0.007 || d < -0.007) return d > 0 ? 1 : -1;
  }
  return 0;
}
