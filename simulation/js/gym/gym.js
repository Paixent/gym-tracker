// What stands where: cells, obstacles, ways, free spots. No drawing in here.
import { FOOT } from './objects.js';
import { FLOORS, doorOf } from './room.js';
import { route } from './path.js';
import { xform } from './engine.js';
export const footprint = (item, rotation = 0) => {
  const [w, d] = FOOT[item] || [1, 1];
  return rotation & 1 ? [d, w] : [w, d];
};
export const floorSize = level => FLOORS[Math.max(0, Math.min(5, level | 0))].size;
/** solid boxes of the items in item space [x0, y0, x1, y1]; the rest of the footprint can be walked on */
const SOLID = {
  matte: [[0.08, 0.1, 1.95, 0.9]],
  pflanze: [[0.2, 0.2, 0.8, 0.8]],
  kettlebells: [[0.06, 0.06, 0.94, 0.92]],
  sprungbox: [[0.1, 0.1, 0.9, 0.9]],
  wasserspender: [[0.2, 0.14, 0.8, 0.84]],
  kurzhanteln: [[0.04, 0.06, 0.96, 0.95]],
  flachbank: [
    [0.2, 0.42, 0.88, 1.58],
    [0.88, 0.72, 1.88, 1.28]
  ],
  langhantel: [
    [0, 0.42, 3, 0.58],
    [0, 0.08, 0.45, 0.92],
    [2.55, 0.08, 3, 0.92]
  ],
  hantelregal: [[0.04, 0.06, 2.96, 0.95]],
  spinning_rad: [[0.18, 0.16, 1.82, 0.84]],
  laufband: [[0.2, 0.06, 2.86, 0.94]],
  rudergeraet: [[0.1, 0.2, 2.88, 0.8]],
  brustpresse: [[0.06, 0.32, 1.28, 1.68]],
  latzug: [
    [0.1, 0.4, 0.36, 1.6],
    [0.36, 0.64, 1.74, 1.36]
  ],
  beinpresse: [
    [0.14, 0.62, 1.1, 1.38],
    [1.05, 0.32, 2.9, 1.68]
  ],
  power_rack: [
    [0.0, 0.34, 0.46, 2.66],
    [0.34, 0.34, 1.56, 0.54],
    [0.34, 2.46, 1.56, 2.66],
    [1.2, 0, 1.36, 3]
  ],
  kabelzug: [
    [0.06, 0.06, 0.56, 0.92],
    [2.44, 0.06, 2.94, 0.92]
  ],
  boxring: [[0.05, 0.05, 3.95, 3.95]],
  musikanlage: [[0.04, 0.1, 1.96, 0.86]]
};
export class Gym {
  constructor(state) {
    this.state = state;
    this.size = floorSize(state.floorLevel);
    this.door = doorOf(this.size);
    this.items = state.items.filter(i => i.cell && FOOT[i.item]);
  }
  has(item) {
    return this.items.some(i => i.item === item);
  }
  xform(o) {
    const [w, d] = FOOT[o.item];
    return xform({ x: o.cell.x, y: o.cell.y, w, d, r: o.rotation || 0 });
  }
  boxes(skip = null) {
    const out = [];
    for (const o of this.items) {
      if (skip && skip.includes(o.id)) continue;
      const X = this.xform(o);
      for (const [a, b, c, d] of SOLID[o.item]) {
        const p = X.p([a, b, 0]),
          q = X.p([c, d, 0]);
        out.push([Math.min(p[0], q[0]), Math.min(p[1], q[1]), Math.max(p[0], q[0]), Math.max(p[1], q[1])]);
      }
    }
    return out;
  }
  /** way between two points, null when there is none. soft = items that may be walked on (their own station) */
  way(from, to, soft = null) {
    return route(this.boxes(soft), this.size, from, to);
  }
  inDoor() {
    return [0.55, this.door.y];
  }
  /** can a figure get from the door to this point? One flood fill over a quarter tile grid answers it for all points */
  flood() {
    if (this.reached) return this.reached;
    const R = 0.25,
      [X, Y] = this.size,
      nx = Math.round(X / R) + 1,
      ny = Math.round(Y / R) + 1,
      B = this.boxes(),
      g = new Uint8Array(nx * ny),
      c = 0.27,
      m = 0.28;
    for (let i = 0; i < nx; i++)
      for (let j = 0; j < ny; j++) {
        const x = i * R,
          y = j * R;
        if (x < m || y < m || x > X - m || y > Y - m) g[i * ny + j] = 1;
      }
    for (const b of B)
      for (let i = Math.max(0, Math.ceil((b[0] - c) / R)); i <= Math.min(nx - 1, (b[2] + c) / R); i++)
        for (let j = Math.max(0, Math.ceil((b[1] - c) / R)); j <= Math.min(ny - 1, (b[3] + c) / R); j++)
          if (i * R > b[0] - c && i * R < b[2] + c && j * R > b[1] - c && j * R < b[3] + c) g[i * ny + j] = 1;
    const [dx, dy] = this.inDoor(),
      st = [];
    for (let i = 0; i < 6; i++)
      for (let j = -2; j < 3; j++) {
        const k = Math.round(dx / R + i / 2 - 0.5) * ny + Math.round(dy / R + j / 2);
        if (g[k] === 0) {
          g[k] = 2;
          st.push(k);
        }
      }
    while (st.length) {
      const k = st.pop(),
        i = Math.floor(k / ny),
        j = k % ny;
      for (const [a, b] of [
        [1, 0],
        [-1, 0],
        [0, 1],
        [0, -1]
      ]) {
        const u = i + a,
          v = j + b;
        if (u < 0 || v < 0 || u >= nx || v >= ny || g[u * ny + v] !== 0) continue;
        g[u * ny + v] = 2;
        st.push(u * ny + v);
      }
    }
    return (this.reached = { g, nx, ny, R });
  }
  reach(p) {
    const { g, nx, ny, R } = this.flood(),
      I = Math.round(p[0] / R),
      J = Math.round(p[1] / R);
    for (const d of [0, 1, 2])
      for (let i = I - d; i <= I + d; i++)
        for (let j = J - d; j <= J + d; j++)
          if (i >= 0 && j >= 0 && i < nx && j < ny && g[i * ny + j] === 2 && !this.crosses([i * R, j * R], p)) return true;
    return false;
  }
  crosses(a, b) {
    const B = this.all || (this.all = this.boxes()),
      n = Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / 0.08);
    for (let i = 1; i < n; i++) {
      const x = a[0] + ((b[0] - a[0]) * i) / n,
        y = a[1] + ((b[1] - a[1]) * i) / n;
      if (x < 0.1 || y < 0.1 || x > this.size[0] - 0.1 || y > this.size[1] - 0.1) return true;
      for (const k of B) if (x > k[0] - 0.06 && x < k[2] + 0.06 && y > k[1] - 0.06 && y < k[3] + 0.06) return true;
    }
    return false;
  }
  /** distance from a point to the nearest item, never more than max */
  clearance(p, max) {
    const B = this.all || (this.all = this.boxes());
    let g = max;
    for (const b of B) g = Math.min(g, Math.hypot(Math.max(b[0] - p[0], 0, p[0] - b[2]), Math.max(b[1] - p[1], 0, p[1] - b[3])));
    return g;
  }
  /** free place on the floor with room around it, near a point and rather near the light */
  spot(near, R = 0.72, seed = 0) {
    const B = this.boxes(),
      [X, Y] = this.size;
    let best = null,
      bs = 1e9;
    const list = [];
    for (let x = 0.75; x <= X - 0.7; x += 0.25)
      for (let y = 0.75; y <= Y - 0.7; y += 0.25) {
        let g = Math.min(x, y, X - x, Y - y) + 0.1;
        for (const b of B) {
          const dx = Math.max(b[0] - x, 0, x - b[2]),
            dy = Math.max(b[1] - y, 0, y - b[3]);
          g = Math.min(g, Math.hypot(dx, dy));
        }
        if (Math.hypot(x - 0.5, y - this.door.y) < 0.8) g -= 0.4;
        const s =
          Math.max(0, R - g) * 9 +
          Math.hypot(x - near[0], y - near[1]) * 0.55 +
          Math.hypot(x - X * 0.56, y - Y * 0.5) * 0.3 +
          ((x * 7.3 + y * 3.1 + seed) % 1) * 0.5;
        list.push([s, x, y, g]);
      }
    list.sort((a, b) => a[0] - b[0]);
    for (const q of list.slice(0, 24))
      if (q[3] > 0.3 && this.reach([q[1], q[2]])) {
        best = [q[1], q[2]];
        bs = q[0];
        break;
      }
    void bs;
    return best;
  }
}
// ---- placing
const overlap = (a, b) => a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3];
export const cellsOf = o => {
  const [w, d] = footprint(o.item, o.rotation);
  return [o.cell.x, o.cell.y, o.cell.x + w, o.cell.y + d];
};
/** 'ok' | 'aussen' | 'belegt' | 'tuer' | 'weg' for an item at a place. The way has to stay free for everything that was reachable before */
export function checkPlace(state, item, cell, rotation, ignoreId = null, deep = true) {
  const [X, Y] = floorSize(state.floorLevel),
    me = cellsOf({ item, cell, rotation });
  if (me[0] < 0 || me[1] < 0 || me[2] > X || me[3] > Y) return 'aussen';
  const d = doorOf([X, Y]).cell;
  const rest = state.items.filter(o => o.cell && o.id !== ignoreId && FOOT[o.item]);
  if (rest.some(o => overlap(me, cellsOf(o)))) return 'belegt';
  if (overlap(me, [d.x, d.y, d.x + 1, d.y + 1])) return 'tuer';
  if (!deep) return 'ok';
  const g = new Gym({ ...state, items: [...rest, { id: -7, item, cell, rotation, level: 1 }] }),
    old = new Gym({ ...state, items: rest }),
    p = accessOf(g, g.items[g.items.length - 1]);
  if (p && !p.ok) return 'weg';
  for (const o of rest) {
    const b = accessOf(g, o);
    if (b && !b.ok) {
      const a = accessOf(old, o);
      if (a && a.ok) return 'weg';
    }
  }
  return 'ok';
}
/** where the figure stands to use an item (first reachable side). null = nobody has to get there */
export const ACCESS = {
  brustpresse: [[1.62, 1]],
  latzug: [[1.34, 1.66]],
  beinpresse: [[0.7, 1.8]],
  laufband: [
    [3.18, 0.5],
    [1.9, 1.32],
    [1.9, -0.32]
  ],
  spinning_rad: [
    [0.62, 1.24],
    [0.62, -0.24]
  ],
  rudergeraet: [
    [1.72, 1.26],
    [1.72, -0.26]
  ],
  power_rack: [[1.86, 1.5]],
  flachbank: [[2.17, 1]],
  langhantel: [
    [1.5, 0.06],
    [1.5, 0.94]
  ],
  sprungbox: [
    [1.42, 0.5],
    [0.5, 1.42],
    [-0.42, 0.5],
    [0.5, -0.42]
  ],
  kabelzug: [[1.5, 1.3]],
  matte: [
    [1.5, 1.3],
    [1.5, -0.3],
    [2.3, 0.5]
  ],
  boxring: [[4.35, 1.85]],
  wasserspender: [[0.5, 1.22]],
  kurzhanteln: [[0.5, 1.32]],
  hantelregal: [[1.5, 1.32]],
  kettlebells: [[0.5, 1.3]]
};
export function accessOf(gym, o) {
  const A = ACCESS[o.item];
  if (!A) return null;
  const X = gym.xform(o);
  for (let i = 0; i < A.length; i++) {
    const p = X.p([...A[i], 0]);
    if (p[0] < 0.24 || p[1] < 0.24 || p[0] > gym.size[0] - 0.24 || p[1] > gym.size[1] - 0.24) continue;
    if (gym.reach([p[0], p[1]])) return { ok: true, i, p: [p[0], p[1]] };
  }
  const p = X.p([...A[0], 0]);
  return { ok: false, i: -1, p: [p[0], p[1]] };
}
/** first good place for an item: door and ways stay free. Big things belong to the walls */
export function findPlace(state, item) {
  const [X, Y] = floorSize(state.floorLevel);
  let best = null,
    bs = 1e9;
  const PREF = {
    hantelregal: 0,
    kabelzug: 0,
    wasserspender: 0,
    kurzhanteln: 0,
    kettlebells: 0,
    brustpresse: 0,
    latzug: 0,
    pflanze: 0,
    musikanlage: 0
  };
  for (const rotation of [0, 3, 1, 2]) {
    const [w, d] = footprint(item, rotation);
    for (let y = 0; y + d <= Y; y++)
      for (let x = 0; x + w <= X; x++) {
        let s = 0;
        const back = Math.min(x, y);
        s += back * (item in PREF ? 3 : 0.8);
        s += (x + y) * 0.12 + (rotation ? 0.7 : 0) + (rotation === 2 || rotation === 1 ? 2.5 : 0);
        if (item === 'laufband' || item === 'spinning_rad' || item === 'matte' || item === 'flachbank' || item === 'langhantel')
          s =
            Math.abs(x + w / 2 - X * 0.6) +
            Math.abs(y + d / 2 - Y * 0.68) +
            (rotation ? 0.9 : 0) +
            (rotation === 2 || rotation === 1 ? 1.5 : 0);
        if (
          s < bs &&
          checkPlace(state, item, { x, y }, rotation, null, false) === 'ok' &&
          checkPlace(state, item, { x, y }, rotation) === 'ok'
        ) {
          bs = s;
          best = { cell: { x, y }, rotation };
        }
      }
  }
  return best;
}
/** gives every item without a cell a place, big ones first. Changes the state it gets */
export function placeAll(state) {
  const area = o => {
    const [w, d] = footprint(o.item);
    return w * d;
  };
  for (const o of state.items.filter(i => !i.cell).sort((a, b) => area(b) - area(a))) {
    const p = findPlace(state, o.item);
    if (p) {
      o.cell = p.cell;
      o.rotation = p.rotation;
    }
  }
  return state;
}
