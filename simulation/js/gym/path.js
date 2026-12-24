// way from one place to the next: A* on a quarter tile grid around the footprints, pulled straight, corners rounded
const RES = 0.25;
export function route(blocks, size, from, to, { clear = 0.27, margin = 0.28 } = {}) {
  const [NX, NY] = size,
    nx = Math.round(NX / RES) + 1,
    ny = Math.round(NY / RES) + 1;
  const hit = (x, y, c) => {
    if (x < margin || y < margin || x > NX - margin || y > NY - margin) return true;
    for (const b of blocks) if (x > b[0] - c && x < b[2] + c && y > b[1] - c && y < b[3] + c) return true;
    return false;
  };
  const free = new Uint8Array(nx * ny);
  for (let i = 0; i < nx; i++) for (let j = 0; j < ny; j++) free[i * ny + j] = hit(i * RES, j * RES, clear) ? 0 : 1;
  const near = p => {
    let k = -1,
      d = 1e9;
    for (let i = 0; i < nx; i++)
      for (let j = 0; j < ny; j++)
        if (free[i * ny + j]) {
          const q = Math.hypot(i * RES - p[0], j * RES - p[1]);
          if (q < d) {
            d = q;
            k = i * ny + j;
          }
        }
    return k;
  };
  const s = near(from),
    e = near(to);
  if (s < 0 || e < 0) return null;
  const pos = k => [Math.floor(k / ny) * RES, (k % ny) * RES],
    E = pos(e),
    g = new Float64Array(nx * ny).fill(1e9),
    prev = new Int32Array(nx * ny).fill(-1),
    done = new Uint8Array(nx * ny),
    open = [s];
  g[s] = 0;
  const h = k => {
    const p = pos(k);
    return Math.hypot(p[0] - E[0], p[1] - E[1]);
  };
  const F = new Float64Array(nx * ny);
  F[s] = h(s);
  open.length = 1; // binary heap on F
  const push = k => {
      let i = open.length;
      open.push(k);
      while (i) {
        const q = (i - 1) >> 1;
        if (F[open[q]] <= F[k]) break;
        open[i] = open[q];
        i = q;
      }
      open[i] = k;
    },
    pop = () => {
      const r = open[0],
        k = open.pop(),
        n = open.length;
      if (n) {
        let i = 0;
        for (;;) {
          let c = 2 * i + 1;
          if (c >= n) break;
          if (c + 1 < n && F[open[c + 1]] < F[open[c]]) c++;
          if (F[open[c]] >= F[k]) break;
          open[i] = open[c];
          i = c;
        }
        open[i] = k;
      }
      return r;
    };
  while (open.length) {
    const c = pop();
    if (c === e) break;
    if (done[c]) continue;
    done[c] = 1;
    const ci = Math.floor(c / ny),
      cj = c % ny;
    for (let a = -1; a < 2; a++)
      for (let b = -1; b < 2; b++) {
        if (!a && !b) continue;
        const i = ci + a,
          j = cj + b;
        if (i < 0 || j < 0 || i >= nx || j >= ny) continue;
        const k = i * ny + j;
        if (!free[k] || done[k] || (a && b && (!free[ci * ny + j] || !free[i * ny + cj]))) continue;
        const n = g[c] + Math.hypot(a, b) * RES;
        if (n < g[k] - 1e-9) {
          g[k] = n;
          prev[k] = c;
          F[k] = n + h(k);
          push(k);
        }
      }
  }
  if (s !== e && prev[e] < 0) return null;
  let P = [];
  for (let k = e; k >= 0; k = prev[k]) P.unshift(pos(k));
  const see = (a, b) => {
    const n = Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / 0.06);
    for (let i = 1; i < n; i++) if (hit(a[0] + ((b[0] - a[0]) * i) / n, a[1] + ((b[1] - a[1]) * i) / n, clear - 0.02)) return false;
    return true;
  };
  const o = [P[0]];
  let i = 0;
  while (i < P.length - 1) {
    let j = P.length - 1;
    while (j > i + 1 && !see(P[i], P[j])) j--;
    o.push(P[j]);
    i = j;
  }
  P = [from, ...o, to].filter((p, i, a) => !i || Math.hypot(p[0] - a[i - 1][0], p[1] - a[i - 1][1]) > 0.12);
  if (P[P.length - 1] !== to) P[P.length - 1] = to;
  if (P.length > 2 && Math.hypot(P[1][0] - from[0], P[1][1] - from[1]) < 0.3 && see(P[2], from)) P.splice(1, 1);
  if (P.length > 2) {
    const q = P[P.length - 2];
    if (Math.hypot(q[0] - to[0], q[1] - to[1]) < 0.3 && see(P[P.length - 3], to)) P.splice(P.length - 2, 1);
  }
  return P;
}
// polyline -> dense curve with rounded corners, points every ~2 cm with arc length
export function curve(P, R = 0.55) {
  const o = [P[0]];
  for (let i = 1; i < P.length - 1; i++) {
    const a = P[i - 1],
      b = P[i],
      c = P[i + 1],
      la = Math.hypot(a[0] - b[0], a[1] - b[1]),
      lc = Math.hypot(c[0] - b[0], c[1] - b[1]),
      r = Math.min(R, la * 0.5, lc * 0.5),
      p = [b[0] + ((a[0] - b[0]) / la) * r, b[1] + ((a[1] - b[1]) / la) * r],
      q = [b[0] + ((c[0] - b[0]) / lc) * r, b[1] + ((c[1] - b[1]) / lc) * r];
    for (let k = 0; k <= 12; k++) {
      const t = k / 12,
        u = 1 - t;
      o.push([u * u * p[0] + 2 * u * t * b[0] + t * t * q[0], u * u * p[1] + 2 * u * t * b[1] + t * t * q[1]]);
    }
  }
  o.push(P[P.length - 1]);
  const L = [0];
  for (let i = 1; i < o.length; i++) L.push(L[i - 1] + Math.hypot(o[i][0] - o[i - 1][0], o[i][1] - o[i - 1][1]));
  const D = L[L.length - 1];
  const at = s => {
    s = Math.max(0, Math.min(D, s));
    let a = 0,
      b = L.length - 1;
    while (b - a > 1) {
      const m = (a + b) >> 1;
      if (L[m] <= s) a = m;
      else b = m;
    }
    const t = L[b] - L[a] > 1e-9 ? (s - L[a]) / (L[b] - L[a]) : 0;
    return [o[a][0] + (o[b][0] - o[a][0]) * t, o[a][1] + (o[b][1] - o[a][1]) * t];
  };
  const yaw = s => {
    const w = 0.2,
      a = at(Math.max(0, s - w)),
      b = at(Math.min(D, s + w));
    return (Math.atan2(b[1] - a[1], b[0] - a[0]) * 180) / Math.PI;
  };
  return { D, at, yaw };
}
