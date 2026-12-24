// Music in the room: membranes, lights, notes. Only the moving bits, drawn over the finished bitmap of the item.
import { SOUND } from './objects.js';
import { rgb, hex } from './engine.js';
const C30 = Math.sqrt(3) / 2,
  flat = p => [(p[0] - p[1]) * C30, (p[0] + p[1]) / 2 - p[2]],
  TAU = Math.PI * 2,
  UP = [0, -1];
/** prepares one placed system: everything the camera can see, in tiles on the screen */
export function soundOf(m) {
  const S = SOUND[m.level] || SOUND[4],
    v = m.X.v,
    p = q => flat(m.X.p(q)),
    seen = n => n[0] + n[1] + n[2] > 0.1,
    side = n => (n[0] ? [0, 1, 0] : [1, 0, 0]);
  const cones = S.cones.filter(c => seen(v(c.n))).map(c => ({ c: p(c.c), r: c.r, hi: !!c.hi, u: flat(v(side(c.n))), n: flat(v(c.n)) })),
    leds = S.leds
      .filter(l => seen(v(l.n)))
      .map(l => {
        const s = side(l.n),
          at = (i, j) => p([l.c[0] + s[0] * i * l.w, l.c[1] + s[1] * i * l.w, l.c[2] + j * l.h]);
        return { ...l, q: [at(-1, -1), at(1, -1), at(1, 1), at(-1, 1)] };
      }),
    f = m.X.p([1, 1.75, 0]),
    a = m.area,
    box = [a[0] - 0.45, a[1] - 1.5, a[2] + 0.45, a[3] + 0.1];
  if (S.light) {
    const [x, y] = flat(f);
    box[0] = Math.min(box[0], x - 2.9);
    box[2] = Math.max(box[2], x + 2.9);
    box[1] = Math.min(box[1], y - 1.7);
    box[3] = Math.max(box[3], y + 1.7);
  }
  return { cones, leds, tops: S.tops.map(p), rate: S.rate, size: S.size, light: !!S.light, X: m.X, box };
}
/** the accent colour as a lamp: same hue, full brightness */
export const lit = c => {
  const v = rgb(c),
    m = 236 / Math.max(1, ...v);
  return hex(v.map(x => x * m * 0.92 + 18));
};
const hit = (b, k) => Math.exp(-k * (b - Math.floor(b)));
/** membranes and lamps of one system. glow = colour of the lamps, beat = beats since the start, or -1 for a still picture with music */
export function drawCones(c, R, s, dim, k, ox, oy, beat, glow) {
  const still = beat < 0,
    P = (z, d, r, a) => {
      const X = (z.c[0] + z.n[0] * d) * k + ox,
        Y = (z.c[1] + z.n[1] * d) * k + oy,
        q = r * k;
      c.beginPath();
      for (let i = 0; i < 16; i++) {
        const g = (i * TAU) / 16,
          x = Math.cos(g) * q,
          y = Math.sin(g) * q,
          u = X + z.u[0] * x + UP[0] * y,
          w = Y + z.u[1] * x + UP[1] * y;
        i ? c.lineTo(u, w) : c.moveTo(u, w);
      }
      c.fillStyle = a;
      c.fill();
    };
  for (const z of s.cones) {
    const p = still ? 0.35 : z.hi ? 0.65 * hit(beat * 2 + 0.5, 5) : hit(beat, 3.6);
    P(z, 0, z.r, R.color('rubber', 2, dim));
    P(z, 0.03 * p, z.r * (0.78 + 0.16 * p), R.color('stack', 2, dim));
    P(z, 0.05 * p, z.r * (0.6 + 0.16 * p), R.color('stack', 1, dim));
    P(z, 0.07 * p, z.r * (0.26 + 0.12 * p), R.color('stack', 0, dim));
  }
  const n = Math.max(0, Math.floor(beat * 2)),
    vu = still ? 0.6 : 0.35 + 0.65 * Math.max(hit(beat, 3), 0.7 * hit(beat * 2 + 0.5, 4));
  for (const l of s.leds) {
    const on = l.vu !== undefined ? vu + 0.12 * Math.sin(n * 1.7 + l.i) > l.vu : still || (n + l.i) % 3 !== 0;
    if (!on) continue;
    c.beginPath();
    for (let i = 0; i < 4; i++) c[i ? 'lineTo' : 'moveTo'](l.q[i][0] * k + ox, l.q[i][1] * k + oy);
    c.fillStyle = l.m && l.m !== 'screen' ? R.color(l.m, 0, 1) : glow;
    c.fill();
  }
}
/** soft light that wanders over the floor in front of the big system. g = small picture of a glow, floor = path of the floor */
export function drawLight(c, s, k, ox, oy, beat, g, floor) {
  c.save();
  floor(c);
  c.clip();
  const b = Math.max(0, beat);
  for (let i = 0; i < 2; i++) {
    const w = b / 9 + i * 0.5,
      [x, y] = flat(s.X.p([1 + 1.05 * Math.sin(w * TAU), 1.8 + 0.5 * Math.cos(w * TAU * 0.7 + i), 0])),
      r = 0.95;
    c.globalAlpha = 0.3 + 0.14 * (beat < 0 ? 0 : hit(beat, 3));
    c.drawImage(g, (x - r * 1.2247) * k + ox, (y - r * 0.7071) * k + oy, r * 2.4495 * k, r * 1.4142 * k);
  }
  c.restore();
}
/** notes that rise from the boxes, over everything */
export function drawNotes(c, s, k, ox, oy, beat, sec, colors) {
  const LIFE = 2.3,
    one = (p, i, u, a) => {
      const z = s.size * k,
        x = (p[0] + Math.sin(i * 2.4 + u * 4) * 0.12 + (((i * 37) % 11) - 5) * 0.035) * k + ox,
        y = (p[1] - 0.12 - u * 1.05) * k + oy,
        two = i % 3 === 1;
      c.globalAlpha = a;
      for (const [col, g] of [
        [colors[1], 0.028 * k],
        [colors[0], 0]
      ]) {
        c.fillStyle = col;
        c.beginPath();
        for (const dx of two ? [0, 0.62] : [0]) {
          c.moveTo(x + dx * z + 0.21 * z + g, y);
          c.ellipse(x + dx * z, y, 0.21 * z + g, 0.15 * z + g, -0.35, 0, TAU);
          c.rect(x + (dx + 0.13) * z - g, y - 0.72 * z - g, 0.075 * z + 2 * g, 0.72 * z + g);
        }
        if (two) c.rect(x + 0.13 * z - g, y - 0.78 * z - g, 0.695 * z + 2 * g, 0.16 * z + 2 * g);
        else {
          c.moveTo(x + 0.13 * z - g, y - 0.74 * z - g);
          c.lineTo(x + 0.46 * z + g, y - 0.5 * z);
          c.lineTo(x + 0.42 * z + g, y - 0.26 * z + g);
          c.lineTo(x + 0.13 * z - g, y - 0.5 * z + g);
        }
        c.fill();
      }
    };
  if (beat < 0) s.tops.forEach((p, i) => one(p, i + 1, 0.35, 0.85));
  else {
    const last = Math.floor(beat * s.rate);
    for (let i = last; i >= 0; i--) {
      const age = (beat - i / s.rate) * sec;
      if (age > LIFE) break;
      const u = age / LIFE;
      one(s.tops[i % s.tops.length], i, u, 0.9 * Math.min(1, u * 7, (1 - u) * 2.4));
    }
  }
  c.globalAlpha = 1;
}
