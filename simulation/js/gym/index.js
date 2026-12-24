// The gym for the page: createGymView, drawFigurePreview and the tables of the shop. Plain ES modules, canvas 2D, no other files.
import { GymView } from './view.js';
import { FOOT } from './objects.js';
import { LiveRenderer } from './live.js';
import { makeLook, outfitMats } from './look.js';
import { Rig } from './rig.js';
import { EX } from './exercises.js';
import { poseW } from './play.js';
export { FLOORS, WALLS, FLOORINGS } from './room.js';
export { RENOVATIONS } from './reno.js';
export { findPlace, placeAll, checkPlace, footprint } from './gym.js';
export const GYM_ITEMS = Object.entries(FOOT).map(([id, footprint]) => ({ id, footprint }));
/** all animations: id, German name, item they need */
export const ANIMATIONS = Object.values(EX).map(e => ({ id: e.id, nameDe: e.de, item: e.item || (e.need ? e.need[0] : null) }));
export function createGymView(canvas, options = {}) {
  const v = new GymView(canvas, options);
  return {
    setState: g => v.setState(g),
    setStyle: s => v.setStyle(s),
    setAccent: h => v.setAccent(h),
    setLook: l => v.setLook(l),
    setTraining: t => v.setTraining(t),
    setMusic: m => v.setMusic(m),
    setMode: m => v.setMode(m),
    select: id => v.select(id),
    rotateSelected: () => v.rotateSelected(),
    resize: () => v.resize(),
    pause: () => v.pause(),
    resume: () => v.resume(),
    destroy: () => v.destroy(),
    resetCamera: () => v.resetCamera(),
    view: v
  };
}
/** the figure alone, large, doing an exercise slowly. exercise = id from ANIMATIONS that needs no machine */
export function drawFigurePreview(canvas, look, { exercise = 'bizepscurl', style = 'KELLER', speed = 0.8 } = {}) {
  const c = canvas.getContext('2d'),
    st = String(style).toUpperCase() === 'CLEAN' ? 'clean' : 'keller',
    R = new LiveRenderer({}, null);
  let L = null,
    rig = null,
    raf = 0,
    t0 = 0,
    T = 0,
    dead = false;
  const ex = EX[exercise] && !EX[exercise].item ? EX[exercise] : EX.bizepscurl;
  const set = l => {
    const n = { body: 'MANN', shirtColor: '#56733C', trousers: 'LANG', trousersColor: '#15181A', ...L, ...l },
      b = n.body === 'FRAU' ? 'frau' : 'mann';
    if (!rig || !L || L.body !== n.body || L.trousers !== n.trousers) rig = new Rig(st, b, n.trousers !== 'KURZ');
    L = n;
    R.setMats({
      ...makeLook(st).mats,
      ...outfitMats({ body: b, shirt: n.shirtColor, pants: n.trousers === 'KURZ' ? 'kurz' : 'lang', pantsColor: n.trousersColor })
    });
  };
  const frame = ts => {
    if (dead) return;
    raf = requestAnimationFrame(frame);
    const dt = t0 ? Math.min(0.1, (ts - t0) / 1000) : 0;
    t0 = ts;
    T += dt * speed;
    paint(dt);
  };
  const paint = dt => {
    const r = canvas.getBoundingClientRect(),
      d = Math.min(3, window.devicePixelRatio || 1);
    if (!r.width || !r.height) return;
    const w = Math.round(r.width * d),
      h = Math.round(r.height * d);
    if (canvas.width !== w || canvas.height !== h) {
      canvas.width = w;
      canvas.height = h;
    }
    const k = Math.min(h / 2.95, w / 2.35),
      { W, L: V } = poseW(ex, T / ex.dur, rig.b, null, { pos: [0, 0] }),
      list = rig.pose({ W, ex, L: V, ph: 0, hold: ex.hold, grab: 1, m: null }, dt, 1);
    R.prepare(k, w / 2, h / 2 + 1.08 * k, d);
    for (const p of list) R.update(p);
    c.setTransform(1, 0, 0, 1, 0, 0);
    c.clearRect(0, 0, w, h);
    c.fillStyle = '#000';
    c.globalAlpha = 0.28;
    c.beginPath();
    c.ellipse(w / 2, h / 2 + 1.08 * k, 0.62 * k, 0.34 * k, 0, 0, 7);
    c.fill();
    c.globalAlpha = 1;
    R.draw(c, list);
  };
  set(look || {});
  paint(0);
  raf = requestAnimationFrame(frame);
  return {
    setLook: l => {
      set(l || {});
      paint(0);
    },
    pause() {
      cancelAnimationFrame(raf);
      raf = 0;
      t0 = 0;
    },
    resume() {
      if (!raf && !dead) raf = requestAnimationFrame(frame);
    },
    destroy() {
      dead = true;
      cancelAnimationFrame(raf);
    }
  };
}
