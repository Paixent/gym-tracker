// The picture: baked layers, one live list, camera, fingers, build mode.
// Order: room (floor, walls, all standing shadows, light) - door - shadow of the figure - things behind - live parts - things in front - lamp.
import { makeLook, outfitMats } from './look.js';
import { buildRoom, drawOps, doorSolids, dimOf, K0, H as WALL_H } from './room.js';
import { Machine } from './machines.js';
import { LiveRenderer, Part, toMesh } from './live.js';
import { Rig } from './rig.js';
import { Actor } from './actor.js';
import { Gym, checkPlace, footprint, cellsOf } from './gym.js';
import { openJobs, dustOf, flicker, DROP, DOOR_TILT } from './reno.js';
import { soundOf, drawCones, drawLight, drawNotes, lit } from './music.js';
const C30 = Math.sqrt(3) / 2,
  clamp = (v, a, b) => (v < a ? a : v > b ? b : v),
  now = () => performance.now();
const DEFAULT_LOOK = { body: 'MANN', shirtColor: '#56733C', trousers: 'LANG', trousersColor: '#15181A' };
const SURFACE = {
  matte: [0.036, 0.1, 0.1, 1.93, 0.9],
  langhantel: [0.031, 0.03, 0.03, 2.97, 0.97],
  laufband: [0.236, 0.78, 0.24, 2.84, 0.76],
  boxring: [0.321, 0.08, 0.08, 3.55, 3.92],
  sprungbox: [0.601, 0.1, 0.1, 0.9, 0.9]
};
const mk = (w, h) => {
  const c = document.createElement('canvas');
  c.width = Math.max(1, Math.ceil(w));
  c.height = Math.max(1, Math.ceil(h));
  return c;
};
/** order of two footprints: 1 = a in front, -1 = b in front, 0 = side by side on the screen (or on top of each other) */
const boxCmp = (a, b) => {
  const front = a.x >= b.x + b.w - 1e-6 || a.y >= b.y + b.d - 1e-6,
    back = b.x >= a.x + a.w - 1e-6 || b.y >= a.y + a.d - 1e-6;
  return front === back ? 0 : front ? 1 : -1;
};
/** area an item covers on the screen, in tiles relative to the origin of the room */
function screenBox(m) {
  let x0 = 1e9,
    y0 = 1e9,
    x1 = -1e9,
    y1 = -1e9;
  for (const list of [m.fixed, m.moving])
    for (const { mesh, M } of list)
      for (let i = 0; i < mesh.P.length; i += 3) {
        const a = mesh.P[i],
          b = mesh.P[i + 1],
          c = mesh.P[i + 2],
          x = M[0] * a + M[3] * b + M[6] * c + M[9],
          y = M[1] * a + M[4] * b + M[7] * c + M[10],
          u = (x - y) * C30,
          v = (x + y) / 2 - (M[2] * a + M[5] * b + M[8] * c + M[11]);
        if (u < x0) x0 = u;
        if (u > x1) x1 = u;
        if (v < y0) y0 = v;
        if (v > y1) y1 = v;
      }
  return [x0 - 0.05, y0 - 0.05, x1 + 0.05, y1 + 0.05];
}
const covers = (a, b) => a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3];
const FX = 0.62, // seconds of a renovation: the old room fades, dust rises
  SOFT = 28; // milliseconds between two pictures when only music, drop or bulb move
const FREE = 0,
  MIXED = 1,
  FRONT = 2,
  BACK = 3;

export class GymView {
  constructor(canvas, options = {}) {
    this.cv = canvas;
    this.ctx = canvas.getContext('2d');
    this.emit = options.onEvent || (() => {});
    this.style = 'keller';
    this.accent = '#56733C';
    this.look = { ...DEFAULT_LOOK };
    this.gymState = { items: [], floorLevel: 0, wallId: 'standard', floorId: 'standard' };
    this.mode = 'view';
    this.sel = null;
    this.running = true;
    this.dead = false;
    this.cam = { k: 0, x: 0, y: 0 };
    this.goal = null;
    this.vel = [0, 0];
    this.ptr = new Map();
    this.drag = null;
    this.jobs = [];
    this.raf = 0;
    this.t = 0;
    this.stat = { n: 0, sum: 0, max: 0, list: [] };
    this.actor = new Actor(e => this.emit(e));
    this.m = new Map();
    this.sprites = new Map();
    this.mark = {};
    this.decor = [];
    this.drip = null; // [x, y] under the leaking pipe
    this.sound = []; // loudspeakers in the room
    this.music = null; // { bpm, t0 }
    this.fx = null; // renovation that is running
    this.full = true; // false = the next picture only needs the small moving parts
    this.last = [];
    this.timer = 0;
    this.frame = this.frame.bind(this);
    this.on = [];
    const L = (e, f, o) => {
      canvas.addEventListener(e, f, o);
      this.on.push(() => canvas.removeEventListener(e, f, o));
    };
    canvas.style.touchAction = 'none';
    canvas.style.userSelect = 'none';
    canvas.style.webkitUserSelect = 'none';
    L('pointerdown', e => this.down(e));
    L('pointermove', e => this.moveP(e));
    L('pointerup', e => this.up(e));
    L('pointercancel', e => this.up(e, true));
    L('wheel', e => this.wheel(e), { passive: false });
    L('contextmenu', e => e.preventDefault());
    if (typeof ResizeObserver !== 'undefined') {
      const ro = new ResizeObserver(() => this.resize());
      ro.observe(canvas);
      this.on.push(() => ro.disconnect());
    }
    const vis = () => {
      this.t = 0;
      this.kick();
    };
    document.addEventListener('visibilitychange', vis);
    this.on.push(() => document.removeEventListener('visibilitychange', vis));
    const mq = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)');
    this.calm = !!(mq && mq.matches);
    if (mq && mq.addEventListener) {
      const f = () => {
        this.calm = mq.matches;
        this.kick();
      };
      mq.addEventListener('change', f);
      this.on.push(() => mq.removeEventListener('change', f));
    }
    this.makeMats();
    this.makeRig();
    this.resize();
  }
  // ---- what the page calls
  setState(gym) {
    const s = {
        ...gym,
        items: gym.items.map(i => ({ ...i, rotation: (((i.rotation || 0) % 4) + 4) % 4, cell: i.cell ? { ...i.cell } : null }))
      },
      jobs = openJobs(s),
      size = JSON.stringify([s.floorLevel, s.wallId, s.floorId, jobs]),
      old = this.roomKey,
      sig = JSON.stringify(s.items.map(i => [i.id, i.item, i.level, i.cell, i.rotation]));
    this.gymState = s;
    if (this.drag && !s.items.some(i => i.id === this.drag.id && i.cell)) this.drag = null;
    if (this.sel != null && !s.items.some(i => i.id === this.sel && i.cell)) this.sel = null;
    if (size !== old) {
      const lv = this.level;
      this.fx = null;
      if (lv === s.floorLevel) this.renovate(jobs);
      this.jobsOpen = jobs;
      this.roomKey = size;
      this.level = s.floorLevel;
      this.room = null;
      if (lv !== s.floorLevel) this.cam.k = 0;
    }
    if (sig === this.sig && size === old) return;
    this.sig = sig;
    this.layout();
    this.kick();
  }
  /** the picture before a job was done stays for a moment and fades. Not at the first state, there is nothing to compare with */
  renovate(jobs) {
    const done = (this.jobsOpen || []).filter(id => !jobs.includes(id));
    if (!done.length || !this.small || !this.room || this.style !== 'keller') return;
    const { size, door, lamp } = this.room;
    this.fx = {
      u: -1,
      small: this.small,
      big: this.big,
      leaf: this.leaf,
      lamp: this.lampSp,
      old: this.room,
      light: done.includes('licht'),
      dust: this.calm ? [] : done.flatMap(id => dustOf(id, size, door, lamp, this.decor)).slice(0, 160)
    };
  }
  /** music that plays somewhere else, for example on the phone: { playing, bpm } */
  setMusic(m) {
    const bpm = clamp(+(m && m.bpm) || 112, 50, 200),
      o = this.music,
      on = !!(m && m.playing);
    if (!on && !o) return;
    this.music = on ? { bpm, t0: o ? this.time() - (this.beat() * 60) / bpm : this.time() } : null;
    this.kick();
  }
  setStyle(s) {
    const v = String(s).toUpperCase() === 'CLEAN' ? 'clean' : 'keller';
    if (v === this.style) return;
    this.style = v;
    this.fx = null;
    this.room = null;
    this.m.clear();
    this.makeMats();
    this.makeRig();
    if (this.roomKey) this.layout(true); // before the first setState there is no room to build
    this.kick();
  }
  setAccent(hex) {
    if (!/^#[0-9a-f]{6}$/i.test(hex) || hex.toLowerCase() === this.accent.toLowerCase()) return;
    this.accent = hex;
    this.room = null;
    this.makeMats();
    if (this.roomKey) this.layout(true); // before the first setState there is no room to build
    this.kick();
  }
  setLook(l) {
    const n = { ...this.look, ...l },
      b = n.body !== this.look.body || n.trousers !== this.look.trousers;
    this.look = n;
    this.makeMats();
    if (b) this.makeRig();
    this.kick();
  }
  setTraining(t) {
    this.actor.setTraining(t, false);
    this.kick();
  }
  setMode(m) {
    this.mode = m === 'build' ? 'build' : 'view';
    this.drag = null;
    if (this.mode === 'view') this.sel = null;
    this.kick();
  }
  select(id) {
    this.sel = id ?? null;
    this.kick();
  }
  rotateSelected() {
    const o = this.item(this.sel);
    if (!o || !o.cell) return false;
    const [w, d] = footprint(o.item, o.rotation);
    for (const q of [1, 2, 3]) {
      const r = (o.rotation + q) % 4,
        [a, b] = footprint(o.item, r),
        x = Math.round(o.cell.x + (w - a) / 2),
        y = Math.round(o.cell.y + (d - b) / 2),
        C = [
          [x, y],
          [o.cell.x, o.cell.y],
          [x - 1, y],
          [x + 1, y],
          [x, y - 1],
          [x, y + 1]
        ];
      if (a === w) C.length = q === 2 ? 2 : C.length;
      for (const [i, j] of C)
        if (checkPlace(this.gymState, o.item, { x: i, y: j }, r, o.id) === 'ok') {
          this.commit(o, { x: i, y: j }, r);
          return true;
        }
    }
    this.bad = { id: o.id, t: now() };
    this.kick();
    return false;
  }
  resize() {
    const r = this.cv.getBoundingClientRect(),
      d = Math.min(3, window.devicePixelRatio || 1);
    if (!r.width || !r.height) return;
    const w = Math.round(r.width * d),
      h = Math.round(r.height * d);
    if (this.cv.width === w && this.cv.height === h && this.cam.k) return;
    const f = this.fitK,
      c = this.cam,
      rel = f ? c.k / f : 1;
    this.cv.width = w;
    this.cv.height = h;
    this.W = r.width;
    this.H = r.height;
    this.dpr = d;
    if (c.k) {
      const nf = this.fit().k;
      c.k = nf * rel;
      this.limit(1);
    }
    this.big = null;
    this.kick();
  }
  pause() {
    this.running = false;
    clearTimeout(this.timer);
    if (this.raf) cancelAnimationFrame(this.raf);
    this.raf = 0;
  }
  resume() {
    this.running = true;
    this.t = 0;
    this.kick();
  }
  destroy() {
    this.pause();
    this.dead = true;
    this.on.forEach(f => f());
    this.sprites.clear();
    this.m.clear();
    this.room = null;
    this.small = this.big = this.fx = null;
  }
  // ---- models
  item(id) {
    return this.gymState.items.find(i => i.id === id);
  }
  makeMats() {
    this.lk = makeLook(this.style, this.accent);
    const o = {
        body: this.look.body === 'FRAU' ? 'frau' : 'mann',
        shirt: this.look.shirtColor,
        pants: this.look.trousers === 'KURZ' ? 'kurz' : 'lang',
        pantsColor: this.look.trousersColor
      },
      mats = { ...this.lk.mats, ...outfitMats(o) };
    if (!this.R) {
      this.R = new LiveRenderer(mats, null);
      this.B = new LiveRenderer(mats, null);
    }
    this.R.setMats(mats);
    this.B.setMats(mats);
  }
  makeRig() {
    const b = this.look.body === 'FRAU' ? 'frau' : 'mann';
    this.rig = new Rig(this.style, b, this.look.trousers !== 'KURZ');
    if (this.actor.b !== this.rig.b) this.actor.setBody(b);
  }
  ensureRoom() {
    if (this.room) return;
    const g = this.gymState,
      G = new Gym(g);
    this.room = buildRoom(G.size, this.lk, g.wallId || 'standard', g.floorId || 'standard', openJobs(g));
    this.R.lamp = this.B.lamp = this.style === 'keller' ? this.room.lamp.p : null;
    this.small = this.big = null;
    this.lampSp = null;
    this.leaf = doorSolids(this.style, this.room.jobs.has('tuer')).map(s => new Part(toMesh(s), { id: 'door' }));
    const d = this.room.door,
      v = this.style === 'keller' ? dimOf(this.room.lamp, 0.3, d.y) * 0.6 + 0.4 : 1;
    for (const p of this.leaf) p.dim = v;
  }
  /** machines, their order, shadows. Called when something was moved, bought or removed */
  layout(all = false) {
    this.ensureRoom();
    const g = (this.gym = new Gym(this.gymState)),
      keep = new Map(),
      bar = g.has('langhantel') || g.has('power_rack');
    if (all) this.sprites.clear();
    for (const o of g.items) {
      const key = [
          o.item,
          o.level,
          o.rotation,
          o.cell.x,
          o.cell.y,
          this.style,
          bar && o.item === 'flachbank',
          g.size,
          this.room.lamp.f
        ].join(),
        old = this.m.get(o.id);
      if (old && old.key === key) {
        keep.set(o.id, old);
        continue;
      }
      const X = g.xform(o),
        dim = this.style === 'keller' ? dimOf(this.room.lamp, o.cell.x + X.w / 2, o.cell.y + X.d / 2) : 1,
        m = new Machine(o, { style: this.style, bar, dim });
      m.key = key;
      m.look = [o.item, o.level, o.rotation, m.bar, dim.toFixed(2)].join();
      m.area = screenBox(m);
      if (o.item === 'musikanlage') m.snd = soundOf(m);
      keep.set(o.id, m);
    }
    this.m = keep;
    for (const id of [...this.sprites.keys()]) if (!keep.has(id)) this.sprites.delete(id);
    this.order = this.sortItems([...keep.values()]);
    this.sound = this.order.filter(m => m.snd);
    // things that lie around make room for an item, the bucket stands under the first leak that is free
    const cells = g.items.map(cellsOf);
    this.drip = null;
    this.decor = this.room.decor.filter(({ box: b, drop }) => {
      if ((drop && this.drip) || cells.some(c => b[0] < c[2] && c[0] < b[2] && b[1] < c[3] && c[1] < b[3])) return false;
      if (drop) this.drip = drop;
      return true;
    });
    this.actor.setGym(g, keep);
    if (this.small) this.small.fresh = false;
    if (this.big) this.big.fresh = false;
  }
  sortItems(l) {
    const n = l.length,
      deg = Array(n).fill(0),
      af = l.map(() => []),
      out = [],
      used = Array(n).fill(false);
    for (let i = 0; i < n; i++)
      for (let j = i + 1; j < n; j++) {
        const c = boxCmp(l[i], l[j]);
        if (c > 0) {
          af[j].push(i);
          deg[i]++;
        } else if (c < 0) {
          af[i].push(j);
          deg[j]++;
        }
      }
    for (let s = 0; s < n; s++) {
      let p = -1,
        z = 1e9;
      for (let i = 0; i < n; i++)
        if (!used[i] && deg[i] === 0) {
          const q = l[i].x + l[i].y;
          if (q < z) {
            z = q;
            p = i;
          }
        }
      if (p < 0) p = used.indexOf(false);
      used[p] = true;
      out.push(l[p]);
      for (const k of af[p]) deg[k]--;
    }
    return out;
  }
  // ---- camera. Point (x, y, z) of the room -> CSS pixels
  P(x, y, z = 0) {
    const c = this.cam;
    return [(x - y) * C30 * c.k + c.x, ((x + y) / 2 - z) * c.k + c.y];
  }
  floorAt(px, py) {
    const c = this.cam,
      a = (px - c.x) / (C30 * c.k),
      b = ((py - c.y) / c.k) * 2;
    return [(a + b) / 2, (b - a) / 2];
  }
  fit() {
    const [X, Y] = this.gym.size,
      w = (X + Y) * C30 + 0.5,
      h = (X + Y) / 2 + WALL_H + 0.9,
      k = Math.min(this.W / w, this.H / h);
    this.fitK = k;
    return { k, x: this.W / 2 - ((X - Y) / 2) * C30 * k, y: this.H / 2 - (((X + Y) / 2 - WALL_H + 0.1) / 2) * k };
  }
  get kMax() {
    return Math.max(this.fitK * 2.4, 92);
  }
  /** keeps the room on the screen; s = share of the way back (1 = at once). true when something was out of bounds */
  limit(s) {
    const c = this.cam,
      [X, Y] = this.gym.size,
      f = this.fit(),
      k = clamp(c.k, f.k, this.kMax),
      q = c.k / f.k;
    let out = false;
    if (Math.abs(k - c.k) > 0.01) {
      const n = c.k + (k - c.k) * s,
        mx = this.W / 2,
        my = this.H / 2;
      c.x = mx + ((c.x - mx) * n) / c.k;
      c.y = my + ((c.y - my) * n) / c.k;
      c.k = n;
      out = true;
    }
    const L = -Y * C30 * c.k,
      R = X * C30 * c.k,
      T = -WALL_H * c.k,
      B = ((X + Y) / 2 + 0.4) * c.k,
      ax = (lo, hi, size, v) => {
        const m = Math.min(28, size * 0.08);
        if (hi - lo <= size - 2 * m || q <= 1.001) return size / 2 - (lo + hi) / 2;
        return clamp(v, size - m - hi, m - lo);
      },
      tx = ax(L, R, this.W, c.x),
      ty = ax(T, B, this.H, c.y);
    if (Math.abs(tx - c.x) > 0.3 || Math.abs(ty - c.y) > 0.3) {
      c.x += (tx - c.x) * s;
      c.y += (ty - c.y) * s;
      out = true;
    } else {
      c.x = tx;
      c.y = ty;
    }
    return out;
  }
  zoomAt(px, py, f, soft = false) {
    const c = this.cam,
      lo = this.fitK * (soft ? 0.78 : 1),
      hi = this.kMax * (soft ? 1.18 : 1),
      n = clamp(c.k * f, lo, hi);
    c.x = px + ((c.x - px) * n) / c.k;
    c.y = py + ((c.y - py) * n) / c.k;
    c.k = n;
    this.goal = null;
  }
  resetCamera() {
    if (!this.gym) return;
    const c = this.cam;
    this.goal = { from: { ...c }, to: this.fit(), t: 0 };
    this.vel = [0, 0];
    this.kick();
  }
  // ---- baking
  region(big) {
    const d = this.dpr,
      c = this.cam;
    if (!big) {
      const f = this.fit(),
        k = f.k * d,
        [X, Y] = this.gym.size;
      return { k, x: -(Y * C30 + 0.3) * k, y: -(WALL_H + 0.3) * k, w: ((X + Y) * C30 + 0.6) * k, h: ((X + Y) / 2 + WALL_H + 0.9) * k };
    }
    const m = 90 * d,
      k = c.k * d;
    return { k, x: -c.x * d - m, y: -c.y * d - m, w: this.W * d + 2 * m, h: this.H * d + 2 * m };
  }
  /** room bitmaps for a region: base, late (transparent) and the finished picture with shadows */
  bakeRoom(q, slice) {
    const r = this.room,
      A = mk(q.w, q.h),
      L = mk(q.w, q.h),
      a = A.getContext('2d'),
      l = L.getContext('2d'),
      s = q.k / K0;
    q.x = Math.round(q.x);
    q.y = Math.round(q.y);
    for (const c of [a, l]) c.setTransform(s, 0, 0, s, -q.x, -q.y);
    const o = { ...q, A, L, S: mk(q.w, q.h), fresh: false, ready: false };
    if (!slice) {
      drawOps(a, r.base);
      drawOps(l, r.late);
      o.ready = true;
      return o;
    }
    for (let i = 0; i < r.base.length; i += 500) slice(() => drawOps(a, r.base, i, Math.min(r.base.length, i + 500)));
    slice(() => {
      drawOps(l, r.late);
      o.ready = true;
    });
    return o;
  }
  /** puts base + shadows + late together */
  finish(o) {
    const c = o.S.getContext('2d'),
      R = this.B;
    c.clearRect(0, 0, o.S.width, o.S.height);
    c.drawImage(o.A, 0, 0);
    if (this.decor.length) {
      const s = o.k / K0;
      c.setTransform(s, 0, 0, s, -o.x, -o.y);
      for (const d of this.decor) drawOps(c, d.ops);
      c.setTransform(1, 0, 0, 1, 0, 0);
    }
    R.prepare(o.k, -o.x, -o.y, this.dpr);
    const parts = [];
    for (const m of this.order) {
      if (this.drag && this.drag.moving && m.id === this.drag.id) continue;
      if (!m.sh) {
        m.sh = true;
        for (const p of m.fixed) R.update(p);
        for (const p of m.moving) R.update(p);
      }
      for (const p of m.fixed) parts.push(p);
      for (const p of m.rest0 || (m.rest0 = m.moving.filter(p => p.id !== 'gap'))) parts.push(p);
    }
    if (parts.length) R.shadow(c, parts, this.lk.shadow, [0, 0, ...this.gym.size]);
    c.drawImage(o.L, 0, 0);
    o.fresh = true;
  }
  /** picture of one item at a scale. kind: 'full' with its moving parts at rest, 'fixed' without them */
  sprite(m, kind) {
    let s = this.sprites.get(m.id);
    if (!s) this.sprites.set(m.id, (s = {}));
    const hide = m.hidden || '',
      key = m.look + hide + this.accent,
      cur = s[kind];
    if (cur && cur.key === key && (cur.k === this.kd || this.moving)) return cur;
    if (cur && cur.key === key && !cur.want) {
      cur.want = true;
      this.jobs.push(() => {
        s[kind] = this.bakeItem(m, kind, key);
      });
      return cur;
    }
    if (cur && cur.key === key) return cur;
    return (s[kind] = this.bakeItem(m, kind, key));
  }
  bakeItem(m, kind, key) {
    const R = this.B,
      k = this.kd,
      list = [];
    if (kind === 'full' && !m.used) m.rest();
    R.prepare(k, 0, 0, this.dpr);
    let x0 = 1e9,
      y0 = 1e9,
      x1 = -1e9,
      y1 = -1e9;
    const use = p => {
      if (m.hidden && p.tag && m.hidden.includes(p.tag + ',')) return;
      R.update(p);
      list.push(p);
      x0 = Math.min(x0, p.bb[0]);
      y0 = Math.min(y0, p.bb[1]);
      x1 = Math.max(x1, p.bb[2]);
      y1 = Math.max(y1, p.bb[3]);
    };
    m.fixed.forEach(use);
    if (kind === 'full') m.moving.forEach(use);
    m.cam = '';
    const pad = Math.ceil(2 * this.dpr),
      ox = Math.floor(x0) - pad,
      oy = Math.floor(y0) - pad,
      c = mk(x1 - ox + pad, y1 - oy + pad),
      g = c.getContext('2d');
    g.translate(-ox, -oy);
    R.draw(g, list);
    const [bx, by] = [(m.x - m.y) * C30 * k, ((m.x + m.y) / 2) * k];
    return { c, k, dx: ox - bx, dy: oy - by, key, w: c.width, h: c.height };
  }
  drawSprite(m, kind, at = null, alpha = 1) {
    const s = this.sprite(m, kind),
      f = this.kd / s.k,
      x = at ? at[0] : m.x,
      y = at ? at[1] : m.y,
      X = (x - y) * C30 * this.kd + this.ox + s.dx * f,
      Y = ((x + y) / 2) * this.kd + this.oy + s.dy * f,
      c = this.ctx;
    if (!at && !this.sees(X, Y, X + s.w * f, Y + s.h * f)) return;
    if (alpha < 1) c.globalAlpha = alpha;
    if (f === 1) c.drawImage(s.c, Math.round(X), Math.round(Y));
    else c.drawImage(s.c, X, Y, s.w * f, s.h * f);
    if (alpha < 1) c.globalAlpha = 1;
    if (m.snd && this.music && !at)
      drawCones(c, this.R, m.snd, m.fixed[0].dim, this.kd, this.ox, this.oy, this.calm ? -1 : this.beat(), lit(this.accent));
  }
  // ---- one frame
  /** soft = only music, the drop or the bulb moved, everything else can stay */
  kick(soft = false) {
    if (!soft) this.full = true;
    if (!this.raf && this.running && !this.dead) this.raf = requestAnimationFrame(this.frame);
  }
  time() {
    return now() / 1000;
  }
  beat() {
    return this.music ? ((this.time() - this.music.t0) * this.music.bpm) / 60 : 0;
  }
  /** what moves without anybody in the room: areas on the screen in device pixels, or how long nothing will happen */
  ambient() {
    const a = this.amb || (this.amb = {}),
      t = this.time(),
      add = (x0, y0, x1, y1) => {
        const k = this.kd,
          x = Math.max(0, Math.floor(x0 * k + this.ox)),
          y = Math.max(0, Math.floor(y0 * k + this.oy)),
          u = Math.min(this.cv.width, Math.ceil(x1 * k + this.ox)),
          v = Math.min(this.cv.height, Math.ceil(y1 * k + this.oy));
        if (u > x && v > y) a.areas.push([x, y, u, v]);
      };
    a.on = a.all = false;
    a.wait = Infinity;
    a.areas = [];
    this.bulb = 1;
    if (this.calm) return a;
    if (this.music && this.sound.length) {
      a.on = true;
      for (const m of this.sound) add(...m.snd.box);
    }
    if (!this.room) return a;
    if (this.drip) {
      const u = t % DROP.every,
        [x, y] = this.drip,
        X = (x - y) * C30,
        Y = (x + y) / 2;
      if (u < DROP.grow + DROP.fall + DROP.ring) {
        a.on = true;
        add(X - 0.3, Y - 2.85, X + 0.3, Y + 0.05);
      } else a.wait = DROP.every - u;
    }
    if (this.room.glowOps) {
      const f = flicker(t);
      this.bulb = f.v;
      if (f.wait) a.wait = Math.min(a.wait, f.wait);
      else a.on = a.all = true;
    }
    return a;
  }
  /** false when a part of the picture lies outside of what is painted now */
  sees(x0, y0, x1, y1) {
    return !this.part || this.part.some(a => x0 < a[2] && a[0] < x1 && y0 < a[3] && a[1] < y1);
  }
  /** paints only the given areas again, in the usual order */
  drawPart(areas) {
    const c = this.ctx;
    this.part = areas;
    c.save();
    c.setTransform(1, 0, 0, 1, 0, 0);
    c.beginPath();
    for (const [x, y, u, v] of areas) c.rect(x, y, u - x, v - y);
    c.clip();
    try {
      this.draw(0);
    } finally {
      c.restore();
      this.part = null;
    }
  }
  /** an error in one frame must never stop the picture: the figure starts again from a free place */
  frame(ts) {
    this.raf = 0;
    try {
      this.tick(ts);
    } catch (e) {
      console.error(e);
      this.fails = (this.fails || 0) + 1;
      this.actor.reset();
      if (this.fails < 50) this.kick();
    }
  }
  tick(ts) {
    if (!this.running || this.dead || !this.W || !this.gym) return;
    if (!this.full && ts - this.t < SOFT) return this.kick(true);
    const soft = !this.full;
    this.full = false;
    const dt = this.t ? Math.min(0.1, (ts - this.t) / 1000) : 0;
    this.t = ts;
    const t0 = now(),
      busy = this.camera(dt),
      live = this.actor.present,
      a = this.ambient(),
      areas = [...a.areas, ...this.last];
    this.actor.bob = this.music && this.sound.length && !this.calm ? 0.5 + 0.5 * Math.cos(this.beat() * 6.2832) : 0;
    if (live || this.actor.training) this.actor.update(this.step ?? dt);
    // the areas of the picture before are painted once more, so nothing of a drop or a note stays behind
    if (soft && !busy && !live && !a.all && !this.lastAll) this.drawPart(areas);
    else this.draw(dt);
    this.last = a.areas;
    this.lastAll = a.all;
    const t1 = now(),
      s = this.stat;
    s.n++;
    s.sum += t1 - t0;
    s.max = Math.max(s.max, t1 - t0);
    s.list.push(t1 - t0);
    if (s.list.length > 1200) s.list.shift();
    while (this.jobs.length && now() - t1 < 5 && !this.moving) this.jobs.shift()();
    clearTimeout(this.timer);
    if (busy || this.actor.present || this.actor.training || this.drag || this.jobs.length || this.flash || this.fx || this.doorA > 0.001)
      this.kick();
    else if (a.on) this.kick(true);
    else {
      this.t = 0;
      if (a.wait < Infinity) this.timer = setTimeout(() => this.kick(true), a.wait * 1000 + 20);
    }
  }
  camera(dt) {
    const c = this.cam;
    if (!c.k) Object.assign(c, this.fit());
    let busy = false;
    if (this.goal) {
      const g = this.goal;
      g.t = Math.min(1, g.t + dt / 0.32 + 0.001);
      const u = 1 - (1 - g.t) ** 3;
      for (const i of ['k', 'x', 'y']) c[i] = g.from[i] + (g.to[i] - g.from[i]) * u;
      if (g.t >= 1) this.goal = null;
      busy = true;
    } else if (!this.ptr.size) {
      const v = this.vel,
        sp = Math.hypot(...v);
      if (sp > 12) {
        c.x += v[0] * dt;
        c.y += v[1] * dt;
        const f = Math.exp(-dt * 5.2);
        v[0] *= f;
        v[1] *= f;
        busy = true;
      } else v[0] = v[1] = 0;
      if (dt > 0 && !(this.wheelT && now() - this.wheelT < 90) && this.limit(1 - Math.exp(-dt * 13))) busy = true;
    } else busy = this.gesture;
    if (this.wheelT) {
      if (now() - this.wheelT < 160) busy = true;
      else this.wheelT = 0;
    }
    this.moving = busy;
    if (!busy) {
      c.x = Math.round(c.x * this.dpr) / this.dpr;
      c.y = Math.round(c.y * this.dpr) / this.dpr;
    }
    this.kd = c.k * this.dpr;
    this.ox = c.x * this.dpr;
    this.oy = c.y * this.dpr;
    return busy;
  }
  layer(o) {
    const f = this.kd / o.k,
      c = this.ctx,
      x = this.ox + o.x * f,
      y = this.oy + o.y * f;
    if (Math.abs(f - 1) < 1e-4) c.drawImage(o.S, Math.round(x), Math.round(y));
    else c.drawImage(o.S, x, y, o.S.width * f, o.S.height * f);
  }
  draw(dt) {
    const c = this.ctx,
      R = this.R,
      cv = this.cv,
      st = this.actor.state && this.actor.present ? this.actor.state : null;
    this.ensureRoom();
    if (!this.small || Math.abs(this.small.k - this.fit().k * this.dpr) > 0.5) this.small = this.bakeRoom(this.region(false));
    if (!this.small.fresh) this.finish(this.small);
    // sharp picture of the visible part when zoomed in, baked in slices after the fingers are gone
    const zoomed = this.kd > this.small.k * 1.03;
    if (zoomed && !this.moving) {
      const b = this.big,
        e = 2,
        ok =
          b &&
          Math.abs(b.k - this.kd) < 1e-3 &&
          -this.ox >= b.x - e &&
          -this.oy >= b.y - e &&
          -this.ox + cv.width <= b.x + b.S.width + e &&
          -this.oy + cv.height <= b.y + b.S.height + e;
      if (!ok && !this.next) {
        const slices = [];
        this.next = this.bakeRoom(this.region(true), f => slices.push(f));
        const n = this.next,
          run = this.room;
        for (const f of slices)
          this.jobs.push(() => {
            if (this.next === n && run === this.room) f();
          });
        this.jobs.push(() => {
          if (this.next === n && run === this.room) this.big = n;
          if (this.next === n) this.next = null;
        });
      }
    }
    if (this.moving && this.next) {
      this.next = null;
      this.jobs.length = 0;
      for (const s of this.sprites.values()) for (const k in s) s[k].want = false;
    }
    if (!zoomed) this.big = null;
    if (this.big && this.big.ready && !this.big.fresh) this.finish(this.big);
    c.setTransform(1, 0, 0, 1, 0, 0);
    c.globalAlpha = 1;
    c.clearRect(0, 0, cv.width, cv.height);
    if (!(this.big && Math.abs(this.big.k - this.kd) < 1e-3 && this.big.fresh && this.covers(this.big))) this.layer(this.small);
    if (this.big && this.big.fresh) this.layer(this.big);
    const fx = this.fx;
    if (fx) {
      fx.u = fx.u < 0 ? 0 : fx.u + dt / FX;
      const u = Math.min(1, fx.u * 1.2);
      c.globalAlpha = 1 - u * u * (3 - 2 * u);
      this.layer(fx.big && fx.big.fresh && this.covers(fx.big) ? fx.big : fx.small);
      c.globalAlpha = 1;
    }
    R.prepare(this.kd, this.ox, this.oy, this.dpr);
    this.drawDoor(st, dt);
    if (this.drip) this.drawDrop();
    if (this.mode === 'build') this.drawGrid();
    else if (this.music) this.floorLight();
    const cam = this.kd.toFixed(3) + '|' + this.ox.toFixed(1) + '|' + this.oy.toFixed(1),
      dg = this.drag && this.drag.moving ? this.drag : null,
      hid = st && st.hold && st.hold.src ? st.hold.src : null,
      tags = hid && st.hold.tags ? st.hold.tags.join(',') + ',' : '';
    for (const m of this.order) m.hidden = m === hid ? tags : '';
    if (!st || st.hidden) {
      for (const m of this.order) if (!dg || m.id !== dg.id) this.item1(m);
      if (dg) this.drawDrag(dg);
      this.over();
      return;
    }
    // figure and everything that touches it
    const pel = st.W.pel,
      dim =
        (this.style === 'keller' ? Math.max(0.84, dimOf(this.room.lamp, pel[0], pel[1])) : 1) *
        (pel[0] < 0.3 ? clamp(0.35 + (0.65 * (pel[0] + 0.9)) / 1.2, 0.3, 1) : 1),
      used = st.m || null;
    if (used) used.used = true;
    const H = st.hold || null,
      list = this.rig.pose({ ...st, hold: this.holdKind(H, st), r: H && H.r, level: H && H.level }, this.jump ? 0 : dt, dim),
      J = this.rig.J;
    if (H && H.turn !== undefined) this.placeHeld(H, J, st);
    let x0 = 1e9,
      y0 = 1e9,
      x1 = -1e9,
      y1 = -1e9;
    for (const q of [J.pel, J.head, J.sd[1].w, J.sd[-1].w, J.sd[1].a, J.sd[-1].a, J.sd[1].k, J.sd[-1].k]) {
      x0 = Math.min(x0, q[0]);
      y0 = Math.min(y0, q[1]);
      x1 = Math.max(x1, q[0]);
      y1 = Math.max(y1, q[1]);
    }
    const fb = { x: x0 - 0.07, y: y0 - 0.07, w: x1 - x0 + 0.14, d: y1 - y0 + 0.14 },
      core = { x: pel[0] - 0.16, y: pel[1] - 0.16, w: 0.32, d: 0.32 };
    for (const p of list) R.update(p);
    const door = pel[0] < 0.5;
    if (door) {
      const o = this.room.opening,
        s = this.kd / K0;
      R.clip = g => {
        o.forEach((p, i) => (i ? g.lineTo(p[0] * s + this.ox, p[1] * s + this.oy) : g.moveTo(p[0] * s + this.ox, p[1] * s + this.oy)));
        g.closePath();
      };
    }
    for (const p of list) p.cut = door && p.c[0] < 0.06;
    if (!door || pel[0] > 0) R.shadow(c, this.shadowList(H), this.lk.shadow * 0.85, [0, 0, ...this.gym.size]);
    const live = this.liveList || (this.liveList = []);
    live.length = 0;
    for (const p of list) live.push(p);
    const front = this.frontList || (this.frontList = []);
    front.length = 0;
    const kind = this.classify(list, used, fb, core);
    for (let i = 0; i < this.order.length; i++) {
      const m = this.order[i];
      if (dg && m.id === dg.id) continue;
      if (kind[i] !== MIXED) {
        if (m.used) {
          m.used = false;
          m.rest();
        }
        if (kind[i] === FRONT) front.push(m);
        else this.item1(m);
        continue;
      }
      this.drawSprite(m, 'fixed');
      if (m !== used) {
        if (m.used) {
          m.used = false;
          m.rest();
        }
        for (const p of m.moving) live.push(p);
      }
      if (m.cam !== cam) {
        m.cam = cam;
        for (const p of m.fixed) R.update(p);
      }
      if (m !== used) for (const p of m.moving) R.update(p);
      const sf = SURFACE[m.item];
      if (sf && (m.item !== 'sprungbox' || (J.sd[1].a[2] > 0.6 && J.sd[-1].a[2] > 0.6)) && !(m.item === 'langhantel' && m.level < 2)) {
        const a = m.X.p([sf[1], sf[2], 0]),
          b = m.X.p([sf[3], sf[4], 0]);
        R.shadow(
          c,
          this.shadowList(H),
          this.lk.shadow * 0.8,
          [Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1])],
          sf[0]
        );
      }
      this.addFront(m, live);
    }
    const p0 = R.polys;
    R.draw(c, live);
    this.polys = R.polys - p0;
    this.liveN = live.length;
    R.clip = null;
    for (const m of front) this.item1(m);
    if (dg) this.drawDrag(dg);
    this.over();
  }
  /** Where does every item belong while the figure is in the room?
   *  MIXED = touched by the figure, its parts are sorted together with the body · FRONT = painted after the body · BACK / FREE = before.
   *  Items keep their own order: whatever covers a FRONT item goes to the front as well, and a FRONT item that has to stay under a MIXED or BACK one is mixed. */
  classify(list, used, fb, core) {
    const O = this.order,
      n = O.length,
      kind = this.kind && this.kind.length >= n ? this.kind : (this.kind = new Uint8Array(n + 8)),
      A = this.figArea || (this.figArea = [0, 0, 0, 0]);
    A[0] = A[1] = 1e9;
    A[2] = A[3] = -1e9;
    for (const { bb } of list) {
      if (bb[0] < A[0]) A[0] = bb[0];
      if (bb[1] < A[1]) A[1] = bb[1];
      if (bb[2] > A[2]) A[2] = bb[2];
      if (bb[3] > A[3]) A[3] = bb[3];
    }
    A[0] = (A[0] - this.ox) / this.kd;
    A[2] = (A[2] - this.ox) / this.kd;
    A[1] = (A[1] - this.oy) / this.kd;
    A[3] = (A[3] - this.oy) / this.kd;
    const pull = i => {
      for (let j = 0; j < i; j++)
        if (kind[j] === FRONT && covers(O[j].area, O[i].area)) {
          kind[j] = MIXED;
          pull(j);
        }
    };
    for (let i = 0; i < n; i++) {
      const m = O[i];
      if (m === used || (fb.x < m.x + m.w && m.x < fb.x + fb.w && fb.y < m.y + m.d && m.y < fb.y + fb.d)) kind[i] = MIXED;
      else if (!covers(m.area, A)) kind[i] = FREE;
      else
        kind[i] =
          (boxCmp(m, core) || boxCmp(m, fb) || (m.x + m.w / 2 + m.y + m.d / 2 > core.x + core.y + 0.32 ? 1 : -1)) > 0 ? FRONT : BACK;
      if (kind[i] === FREE) {
        for (let j = 0; j < i; j++)
          if (kind[j] === FRONT && covers(O[j].area, m.area)) {
            kind[i] = FRONT;
            break;
          }
      } else if (kind[i] !== FRONT) pull(i);
    }
    return kind;
  }
  /** everything above the things: lamp, notes, dust */
  over() {
    const c = this.ctx,
      fx = this.fx,
      dark = (1 - (this.bulb ?? 1)) * 0.2 + (fx && fx.light ? 0.3 * Math.max(0, 1 - fx.u * 1.6) : 0);
    if (dark > 0.004) {
      const [X, Y] = this.gym.size;
      c.beginPath();
      [
        [0, 0, WALL_H],
        [X, 0, WALL_H],
        [X, 0, 0],
        [X, Y, 0],
        [0, Y, 0],
        [0, Y, WALL_H]
      ].forEach(([x, y, z], i) => c[i ? 'lineTo' : 'moveTo']((x - y) * C30 * this.kd + this.ox, ((x + y) / 2 - z) * this.kd + this.oy));
      c.fillStyle = '#050803';
      c.globalAlpha = dark;
      c.fill();
      c.globalAlpha = 1;
    }
    this.lampDraw();
    if (this.music && this.mode !== 'build')
      for (const m of this.sound)
        drawNotes(c, m.snd, this.kd, this.ox, this.oy, this.calm ? -1 : this.beat(), 60 / this.music.bpm, [
          this.lk.mats.bone[0],
          this.lk.mats.accent[2]
        ]);
    if (fx) {
      this.drawDust(fx);
      if (fx.u >= 1) this.fx = null;
    }
  }
  drawDust({ dust, u }) {
    const c = this.ctx,
      k = this.kd;
    dust.forEach(([x, y, z, s], i) => {
      const t = clamp(u * 1.25 - (i % 5) * 0.05, 0, 1);
      if (t <= 0 || t >= 1) return;
      const e = 1 - (1 - t) ** 2,
        X = (x - y) * C30 * k + this.ox,
        Y = ((x + y) / 2 - z - 0.35 * e) * k + this.oy,
        r = s * (0.35 + 0.8 * e) * k;
      c.globalAlpha = 0.5 * Math.min(1, t * 6) * (1 - t);
      for (const [q, d, f] of [
        ['#6E6A58', 0, 1],
        ['#ACA78F', -0.16, 0.78]
      ]) {
        c.fillStyle = q;
        c.beginPath();
        c.arc(X + d * r, Y + d * r, r * f, 0, 7);
        c.fill();
      }
    });
    c.globalAlpha = 1;
  }
  /** drop under the leaking pipe and rings in the bucket */
  drawDrop() {
    const c = this.ctx,
      k = this.kd,
      [x, y] = this.drip,
      X = (x - y) * C30 * k + this.ox,
      F = ((x + y) / 2) * k + this.oy,
      u = this.calm ? 0.5 * DROP.grow : this.time() % DROP.every,
      { grow, fall, ring } = DROP,
      top = 2.71,
      low = 0.24;
    if (!this.sees(X - 0.3 * k, F - 2.9 * k, X + 0.3 * k, F)) return;
    const drop = (z, s) => {
      const Y = F - z * k,
        r = 0.044 * s * k;
      for (const [q, g] of [
        ['#16211F', 0.35 * this.dpr],
        ['#A9C6C2', 0]
      ]) {
        c.fillStyle = q;
        c.beginPath();
        c.arc(X, Y, r + g, -0.5, Math.PI + 0.5);
        c.lineTo(X, Y - 2.6 * r - g);
        c.closePath();
        c.fill();
      }
    };
    drop(top - 0.02, u < grow ? 0.35 + 0.65 * (u / grow) : 0.35);
    if (u >= grow && u < grow + fall) drop(top - (top - low) * ((u - grow) / fall) ** 2, 1);
    const w = (u - grow - fall) / ring;
    if (w > 0 && w < 1) {
      c.strokeStyle = '#A9C6C2';
      c.lineWidth = 0.02 * k;
      c.globalAlpha = 0.8 * (1 - w);
      const r = (0.03 + 0.09 * w) * k,
        o = 0.08 * k;
      c.beginPath();
      c.ellipse(X + o * C30, F - (low - 0.04) * k, r * 1.2247, r * 0.7071, 0, 0, 7);
      c.stroke();
      c.fillStyle = '#A9C6C2';
      for (const g of [-1, 1]) {
        c.beginPath();
        c.arc(X + o * C30 + g * (0.05 + 0.16 * w) * k, F - (low + 0.5 * w - 0.62 * w * w) * k, 0.018 * k, 0, 7);
        c.fill();
      }
      c.globalAlpha = 1;
    }
  }
  /** light of the big system on the floor */
  floorLight() {
    for (const m of this.sound) {
      if (!m.snd.light) continue;
      const g = this.glowPic();
      drawLight(this.ctx, m.snd, this.kd, this.ox, this.oy, this.calm ? -1 : this.beat(), g, c => {
        const [X, Y] = this.gym.size;
        c.beginPath();
        [
          [0, 0],
          [X, 0],
          [X, Y],
          [0, Y]
        ].forEach(([x, y], i) => c[i ? 'lineTo' : 'moveTo']((x - y) * C30 * this.kd + this.ox, ((x + y) / 2) * this.kd + this.oy));
        c.closePath();
      });
    }
  }
  /** one round glow in the accent colour, painted once */
  glowPic() {
    const col = lit(this.accent);
    if (!this.glow || this.glow.col !== col) {
      const c = mk(96, 96),
        g = c.getContext('2d'),
        s = g.createRadialGradient(48, 48, 0, 48, 48, 48);
      s.addColorStop(0, col);
      s.addColorStop(0.45, col + '88');
      s.addColorStop(1, col + '00');
      g.fillStyle = s;
      g.fillRect(0, 0, 96, 96);
      this.glow = { c, col };
    }
    return this.glow.c;
  }
  covers(b) {
    const e = 1;
    return (
      -this.ox >= b.x - e &&
      -this.oy >= b.y - e &&
      -this.ox + this.cv.width <= b.x + b.S.width + e &&
      -this.oy + this.cv.height <= b.y + b.S.height + e
    );
  }
  holdKind(H, st) {
    if (!H) return st.hold && typeof st.hold === 'string' ? st.hold : null;
    if (H.turn !== undefined && H.kind !== 'db') return null;
    return H.kind === 'one' && !(st.ex && st.ex.hold === 'one') ? 'one' : H.kind;
  }
  /** one dumbbell or kettlebell while it is being taken up: turns from how it lies to how it is carried */
  placeHeld(H, J, st) {
    void st;
    if (H.kind === 'db') return;
    const a = J.sd[1].w,
      b = J.sd[-1].w,
      c = [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2],
      rig = this.rig,
      k = H.turn;
    if (H.kind === 'kb') {
      const n = rig.list.length;
      rig.pose({ ...this.actor.state, hold: 'kb', level: H.level, m: null }, 0, rig.fig.parts[0].dim);
      void n;
      void c;
      return;
    }
    const T = rig.dumbbell(H.r[0], 0),
      u = [0, 1, 2].map(i => H.axis[i] * (1 - k) + J.u2[i] * k),
      l = Math.hypot(...u);
    for (const p of T) {
      p.dim = rig.fig.parts[0].dim;
      p.along(c, [c[0] + u[0] / l, c[1] + u[1] / l, c[2] + u[2] / l]);
      rig.list.push(p);
    }
  }
  shadowList() {
    const l = this.shL || (this.shL = []);
    l.length = 0;
    for (const p of this.rig.fig.shadowParts) l.push(p);
    for (const p of this.rig.list) if (!p.fig && p.id !== 'grip' && p.id !== 'stk' && p.id !== 'gap') l.push(p);
    return l;
  }
  item1(m) {
    if (m.used) {
      m.used = false;
      m.rest();
    }
    this.drawSprite(m, 'full');
  }
  /** fixed parts of a machine that are in front of something moving are painted again, sorted with it */
  addFront(m, live) {
    const R = this.R,
      F = m.fixed,
      n = F.length,
      n0 = live.length;
    if (!m.over) {
      m.over = F.map(() => []);
      for (let i = 0; i < n; i++)
        for (let j = 0; j < n; j++)
          if (i < j && R.overlap(F[i], F[j])) {
            const r = R.cmp(F[i], F[j]);
            if (r > 0) m.over[j].push(i);
            else if (r < 0) m.over[i].push(j);
          }
    }
    const inn = m.inn || (m.inn = new Uint8Array(n)),
      st = this.stk || (this.stk = []);
    inn.fill(0);
    st.length = 0;
    for (let i = 0; i < n; i++) {
      const p = F[i];
      if (p.tag && m.hidden && m.hidden.includes(p.tag + ',')) continue;
      for (let j = 0; j < n0; j++) {
        const q = live[j];
        if (R.overlap(p, q) && R.cmp(p, q) > 0) {
          inn[i] = 1;
          st.push(i);
          break;
        }
      }
    }
    while (st.length)
      for (const i of m.over[st.pop()])
        if (!inn[i]) {
          inn[i] = 1;
          st.push(i);
        }
    for (let i = 0; i < n; i++) if (inn[i] && !(F[i].tag && m.hidden && m.hidden.includes(F[i].tag + ','))) live.push(F[i]);
  }
  drawDoor(st, dt) {
    const d = this.room.door,
      seg = st && st.seg,
      near = st && seg && (seg.door || (seg.leave && st.W.pel[0] < 1.6)) && !(st.W.pel[0] > 0.85 && !(seg && seg.leave));
    const a = this.doorA || 0,
      to = near ? 1 : 0;
    this.doorA = this.jump ? to : a + clamp(to - a, -dt * 2.6, dt * 3.4);
    const u = this.doorA,
      t = (u * u * (3 - 2 * u) * 100 * Math.PI) / 180,
      c = Math.cos(t),
      s = Math.sin(t),
      old = this.fx && this.fx.u < 0.45 ? this.fx : null,
      leaf = old ? old.leaf : this.leaf,
      a1 = (old ? old.old : this.room).jobs.has('tuer') ? DOOR_TILT : 0,
      e = Math.cos(a1),
      f = Math.sin(a1),
      X = -d.y0 * C30 * this.kd + this.ox,
      Y = (d.y0 / 2) * this.kd + this.oy;
    if (!this.sees(X - 1.2 * this.kd, Y - 2.4 * this.kd, X + this.kd, Y + this.kd)) return;
    for (const p of leaf) {
      if (a1) p.set([c, -s, 0], [s * e, c * e, -f], [s * f, c * f, e], [0.052, d.y0, 0]);
      else p.set([c, -s, 0], [s, c, 0], [0, 0, 1], [0.052, d.y0, 0]);
      this.R.update(p);
    }
    this.R.draw(this.ctx, leaf);
  }
  lampDraw() {
    if (!this.room.lampOps.length) return;
    const L = this.room.lamp,
      bake = ops => {
        const k = this.kd,
          s = k / K0,
          X = (L.c[0] - L.c[1]) * C30 * k,
          Y = ((L.c[0] + L.c[1]) / 2 - L.p[2] + 0.5) * k,
          r = 1.4 * k,
          up = 1.6 * k,
          c = mk(2 * r, r + up),
          g = c.getContext('2d');
        g.setTransform(s, 0, 0, s, r - X, up - Y);
        drawOps(g, ops);
        return { c, k, r, up };
      };
    if (!this.lampSp || (Math.abs(this.lampSp.k - this.kd) > 0.5 && !this.moving)) {
      this.lampSp = bake(this.room.lampOps);
      this.lampSp.glow = this.room.glowOps ? bake(this.room.glowOps) : null;
    }
    const S = this.fx && this.fx.u < 0.35 && this.fx.lamp ? this.fx.lamp : this.lampSp,
      f = this.kd / S.k,
      X = Math.round((L.c[0] - L.c[1]) * C30 * this.kd + this.ox - S.r * f),
      Y = Math.round(((L.c[0] + L.c[1]) / 2 - L.p[2] + 0.5) * this.kd + this.oy - S.up * f),
      a = this.mode === 'build' ? 0.35 : 1;
    this.ctx.globalAlpha = a;
    this.ctx.drawImage(S.c, X, Y, S.c.width * f, S.c.height * f);
    if (S.glow) {
      this.ctx.globalAlpha = a * (this.bulb ?? 1);
      this.ctx.drawImage(S.glow.c, X, Y, S.c.width * f, S.c.height * f);
    }
    this.ctx.globalAlpha = 1;
  }
  // ---- build mode
  quad(x0, y0, x1, y1, fill, a, line = null, lw = 1.5) {
    const c = this.ctx,
      k = this.kd,
      P = (x, y) => [(x - y) * C30 * k + this.ox, ((x + y) / 2) * k + this.oy];
    c.beginPath();
    [
      [x0, y0],
      [x1, y0],
      [x1, y1],
      [x0, y1]
    ].forEach(([x, y], i) => {
      const p = P(x, y);
      i ? c.lineTo(p[0], p[1]) : c.moveTo(p[0], p[1]);
    });
    c.closePath();
    if (fill) {
      c.globalAlpha = a;
      c.fillStyle = fill;
      c.fill();
    }
    if (line) {
      c.globalAlpha = 1;
      c.strokeStyle = line;
      c.lineWidth = lw * this.dpr;
      c.lineJoin = 'round';
      c.stroke();
    }
    c.globalAlpha = 1;
  }
  drawGrid() {
    const c = this.ctx,
      [X, Y] = this.gym.size,
      k = this.kd,
      K = this.style === 'keller',
      hi = this.lk.mats.accent[0],
      d = this.room.door.cell;
    c.strokeStyle = K ? '#DCDCCB' : '#FFFFFF';
    c.globalAlpha = K ? 0.2 : 0.42;
    c.lineWidth = this.dpr;
    c.beginPath();
    for (let i = 0; i <= X; i++) {
      c.moveTo(i * C30 * k + this.ox, (i / 2) * k + this.oy);
      c.lineTo((i - Y) * C30 * k + this.ox, ((i + Y) / 2) * k + this.oy);
    }
    for (let i = 0; i <= Y; i++) {
      c.moveTo(-i * C30 * k + this.ox, (i / 2) * k + this.oy);
      c.lineTo((X - i) * C30 * k + this.ox, ((X + i) / 2) * k + this.oy);
    }
    c.stroke();
    c.globalAlpha = 1;
    this.quad(d.x + 0.06, d.y + 0.06, d.x + 0.94, d.y + 0.94, K ? '#DCDCCB' : '#FFFFFF', 0.16);
    for (let i = 0; i < 4; i++) {
      const u = d.x + 0.14 + i * 0.2;
      this.quad(u, d.y + 0.14, u + 0.07, d.y + 0.86, K ? '#DCDCCB' : '#FFFFFF', 0.3);
    }
    const o = this.item(this.sel),
      dg = this.drag && this.drag.moving ? this.drag : null;
    if (o && o.cell && !dg) {
      const [x0, y0, x1, y1] = cellsOf(o),
        bad = this.bad && this.bad.id === o.id && now() - this.bad.t < 420;
      this.flash = !!bad;
      this.quad(x0 + 0.03, y0 + 0.03, x1 - 0.03, y1 - 0.03, bad ? '#A8422F' : hi, 0.34, bad ? '#C75A44' : hi, 2.2);
    } else this.flash = false;
    if (dg) {
      const [w, h] = footprint(dg.o.item, dg.o.rotation),
        ok = dg.why === 'ok',
        col = ok ? hi : '#C75A44';
      if (dg.ghost)
        this.quad(
          dg.o.cell.x + 0.05,
          dg.o.cell.y + 0.05,
          dg.o.cell.x + w - 0.05,
          dg.o.cell.y + h - 0.05,
          null,
          0,
          'rgba(220,220,203,.35)',
          1.2
        );
      this.quad(dg.cell.x + 0.03, dg.cell.y + 0.03, dg.cell.x + w - 0.03, dg.cell.y + h - 0.03, ok ? hi : '#A8422F', 0.42, col, 2.4);
      if (!ok) {
        for (let i = 0; i < w + h; i++) {
          const a = Math.max(0, i - h + 0.5),
            b = Math.min(w, i + 0.5);
          if (b - a > 0.1) {
            const P = (x, y) => [(x - y) * C30 * k + this.ox, ((x + y) / 2) * k + this.oy],
              p = P(dg.cell.x + a, dg.cell.y + i + 0.5 - a),
              q = P(dg.cell.x + b, dg.cell.y + i + 0.5 - b);
            c.strokeStyle = '#C75A44';
            c.globalAlpha = 0.55;
            c.lineWidth = 3 * this.dpr;
            c.beginPath();
            c.moveTo(...p);
            c.lineTo(...q);
            c.stroke();
            c.globalAlpha = 1;
          }
        }
      }
    }
  }
  drawDrag(d) {
    const m = this.m.get(d.id);
    if (!m) return;
    const L = 0.1;
    this.ctx.save();
    this.ctx.translate(0, -L * this.kd);
    this.drawSprite(m, 'full', d.pos, d.why === 'ok' ? 1 : 0.72);
    this.ctx.restore();
  }
  commit(o, cell, rotation) {
    const ev = { type: 'move', id: o.id, cell: { ...cell }, rotation };
    const s = { ...this.gymState, items: this.gymState.items.map(i => (i.id === o.id ? { ...i, cell: { ...cell }, rotation } : i)) };
    this.setState(s);
    this.emit(ev);
    this.kick();
  }
  // ---- fingers
  pos(e) {
    const r = this.cv.getBoundingClientRect();
    return [((e.clientX - r.left) * this.W) / r.width, ((e.clientY - r.top) * this.H) / r.height];
  }
  hit(p) {
    if (!this.gym) return null;
    const R = this.R,
      x = p[0] * this.dpr,
      y = p[1] * this.dpr;
    R.prepare(this.kd, this.ox, this.oy, this.dpr);
    for (const pad of [0, 9 * this.dpr])
      for (let i = this.order.length - 1; i >= 0; i--) {
        const m = this.order[i];
        m.cam = '';
        for (const L of [m.fixed, m.moving])
          for (const q of L) {
            R.update(q);
            const b = q.bb;
            if (x < b[0] - pad || x > b[2] + pad || y < b[1] - pad || y > b[3] + pad) continue;
            if (pad) {
              if (b[2] - b[0] < 60 * this.dpr) return m;
              continue;
            }
            let inn = false;
            const s = q.sil;
            for (let a = 0, z = q.ns - 1; a < q.ns; z = a++) {
              const xa = s[2 * a],
                ya = s[2 * a + 1],
                xb = s[2 * z],
                yb = s[2 * z + 1];
              if (ya > y !== yb > y && x < ((xb - xa) * (y - ya)) / (yb - ya) + xa) inn = !inn;
            }
            if (inn) return m;
          }
      }
    const f = this.floorAt(...p);
    return this.order.find(m => f[0] >= m.x && f[0] < m.x + m.w && f[1] >= m.y && f[1] < m.y + m.d) || null;
  }
  down(e) {
    if (e.button > 0) return;
    try {
      this.cv.setPointerCapture(e.pointerId);
    } catch {
      /* old browser */
    }
    const p = this.pos(e);
    this.ptr.set(e.pointerId, { p, s: p, t: now(), l: [[now(), p]] });
    this.vel = [0, 0];
    this.goal = null;
    if (this.ptr.size === 2) {
      this.drag = null;
      this.pinch = this.two();
      this.tap = null;
    } else if (this.ptr.size === 1) {
      this.tap = { p, t: now() };
      this.gesture = false;
      if (this.mode === 'build') {
        const m = this.hit(p);
        if (m) {
          const o = this.item(m.id),
            f = this.floorAt(...p);
          this.drag = { id: m.id, o, off: [f[0] - m.x, f[1] - m.y], pos: [m.x, m.y], cell: { ...o.cell }, why: 'ok', moving: false };
        }
      }
    }
    this.kick();
  }
  two() {
    const [a, b] = [...this.ptr.values()];
    return { d: Math.hypot(a.p[0] - b.p[0], a.p[1] - b.p[1]), c: [(a.p[0] + b.p[0]) / 2, (a.p[1] + b.p[1]) / 2] };
  }
  moveP(e) {
    const q = this.ptr.get(e.pointerId);
    if (!q) return;
    const p = this.pos(e),
      d = [p[0] - q.p[0], p[1] - q.p[1]];
    q.p = p;
    q.l.push([now(), p]);
    if (q.l.length > 6) q.l.shift();
    if (this.ptr.size === 2) {
      const n = this.two(),
        o = this.pinch;
      if (o && o.d > 4) {
        this.cam.x += n.c[0] - o.c[0];
        this.cam.y += n.c[1] - o.c[1];
        this.zoomAt(n.c[0], n.c[1], n.d / o.d, true);
      }
      this.pinch = n;
      this.gesture = true;
      this.kick();
      return;
    }
    if (this.tap && Math.hypot(p[0] - this.tap.p[0], p[1] - this.tap.p[1]) > (e.pointerType === 'mouse' ? 4 : 9)) {
      this.tap = null;
      if (this.drag) {
        this.drag.moving = true;
        this.drag.ghost = true;
        if (this.sel !== this.drag.id) {
          this.sel = this.drag.id;
          this.emit({ type: 'select', id: this.drag.id });
        }
        if (this.small) this.small.fresh = false;
        if (this.big) this.big.fresh = false;
      } else this.gesture = true;
    }
    if (this.tap) return;
    if (this.drag) {
      const g = this.drag,
        f = this.floorAt(...p),
        [w, h] = footprint(g.o.item, g.o.rotation),
        [X, Y] = this.gym.size;
      g.pos = [clamp(f[0] - g.off[0], -0.35, X - w + 0.35), clamp(f[1] - g.off[1], -0.35, Y - h + 0.35)];
      const c = { x: clamp(Math.round(g.pos[0]), 0, X - w), y: clamp(Math.round(g.pos[1]), 0, Y - h) };
      if (c.x !== g.cell.x || c.y !== g.cell.y) {
        g.cell = c;
        g.why = c.x === g.o.cell.x && c.y === g.o.cell.y ? 'ok' : checkPlace(this.gymState, g.o.item, c, g.o.rotation, g.id);
      }
    } else {
      const c = this.cam,
        over = this.outside();
      c.x += d[0] * (over[0] ? 0.45 : 1);
      c.y += d[1] * (over[1] ? 0.45 : 1);
    }
    this.kick();
  }
  outside() {
    const [X, Y] = this.gym.size,
      c = this.cam,
      L = c.x - Y * C30 * c.k,
      R = c.x + X * C30 * c.k,
      T = c.y - WALL_H * c.k,
      B = c.y + ((X + Y) / 2 + 0.4) * c.k;
    return [L > 24 || R < this.W - 24, T > 24 || B < this.H - 24];
  }
  up(e, cancel = false) {
    const q = this.ptr.get(e.pointerId);
    if (!q) return;
    this.ptr.delete(e.pointerId);
    if (this.ptr.size === 1) {
      const r = [...this.ptr.values()][0];
      r.l = [[now(), r.p]];
      this.tap = null;
      this.gesture = true;
      this.pinch = null;
      return;
    }
    this.gesture = false;
    this.pinch = null;
    const g = this.drag;
    this.drag = null;
    if (g && g.moving) {
      if (this.small) this.small.fresh = false;
      if (this.big) this.big.fresh = false;
      if (!cancel && g.why === 'ok' && (g.cell.x !== g.o.cell.x || g.cell.y !== g.o.cell.y)) this.commit(g.o, g.cell, g.o.rotation);
      else if (g.why !== 'ok') {
        this.bad = { id: g.id, t: now() };
      }
      this.kick();
      return;
    }
    if (this.tap && !cancel) {
      const m = this.hit(this.tap.p),
        t = now(),
        id = m ? m.id : null,
        dbl = this.lastTap && t - this.lastTap.t < 320 && Math.hypot(this.lastTap.p[0] - q.p[0], this.lastTap.p[1] - q.p[1]) < 28;
      this.lastTap = dbl ? null : { t, p: q.p };
      if (dbl) this.resetCamera();
      else if (this.mode === 'build') {
        if (id !== this.sel) {
          this.sel = id;
          this.emit({ type: 'select', id });
        }
      } else if (m) this.emit({ type: 'tapItem', id });
      this.tap = null;
      this.kick();
      return;
    }
    const a = q.l[0],
      b = q.l[q.l.length - 1],
      s = (b[0] - a[0]) / 1000;
    if (s > 0.01 && now() - b[0] < 60) this.vel = [(b[1][0] - a[1][0]) / s, (b[1][1] - a[1][1]) / s].map(v => clamp(v, -2600, 2600));
    this.kick();
  }
  wheel(e) {
    e.preventDefault();
    const p = this.pos(e),
      u = e.deltaMode === 1 ? 16 : 1;
    if (!e.ctrlKey && Math.abs(e.deltaX) > Math.abs(e.deltaY)) {
      this.cam.x -= e.deltaX * u;
    } else this.zoomAt(p[0], p[1], Math.exp(-clamp(e.deltaY * u, -120, 120) * (e.ctrlKey ? 0.01 : 0.0022)), true);
    this.wheelT = now();
    this.vel = [0, 0];
    this.kick();
  }
}
