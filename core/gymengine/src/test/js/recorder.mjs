// Zeichnet auf, was die Simulation auf ein Canvas malt, als Liste von Flächen mit Farbe, Lage und Größe.
// Dieselben Zahlen rechnet Recorder.kt für die Kotlin-Fassung aus.
const color = c => (c.startsWith('rgb') ? '#' + c.match(/\d+/g).slice(0, 3).map(v => (+v).toString(16).padStart(2, '0')).join('') : c).toLowerCase();

class Gradient {
  constructor() {
    this.stops = [];
  }
  addColorStop(t, c) {
    this.stops.push([t, c]);
  }
}

export class FakeContext {
  constructor(canvas) {
    this.canvas = canvas;
    this.ops = [];
    this.m = [1, 0, 0, 1, 0, 0];
    this.stack = [];
    this.fillStyle = '#000000';
    this.strokeStyle = '#000000';
    this.globalAlpha = 1;
    this.lineWidth = 1;
    this.path = [];
  }
  save() {
    this.stack.push([this.m.slice(), this.fillStyle, this.strokeStyle, this.globalAlpha, this.lineWidth, this.clips]);
    this.clips = 0;
  }
  restore() {
    for (let i = 0; i < (this.clips || 0); i++) this.ops.push({ kind: 'e' });
    const s = this.stack.pop();
    if (s) [this.m, this.fillStyle, this.strokeStyle, this.globalAlpha, this.lineWidth, this.clips] = s;
  }
  setTransform(a, b, c, d, e, f) {
    this.m = [a, b, c, d, e, f];
  }
  translate(x, y) {
    const m = this.m;
    m[4] += m[0] * x + m[2] * y;
    m[5] += m[1] * x + m[3] * y;
  }
  scale(x, y) {
    const m = this.m;
    this.m = [m[0] * x, m[1] * x, m[2] * y, m[3] * y, m[4], m[5]];
  }
  at(x, y) {
    const m = this.m;
    return [m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5]];
  }
  beginPath() {
    this.path = [];
  }
  moveTo(x, y) {
    this.path.push([this.at(x, y)]);
  }
  lineTo(x, y) {
    this.path[this.path.length - 1].push(this.at(x, y));
  }
  closePath() {
    const c = this.path[this.path.length - 1];
    if (c) c.closed = true;
  }
  rect(x, y, w, h) {
    const c = [this.at(x, y), this.at(x + w, y), this.at(x + w, y + h), this.at(x, y + h)];
    c.closed = true;
    this.path.push(c);
  }
  ellipse(x, y, rx, ry, rot = 0, a0 = 0, a1 = 7) {
    const n = 48,
      c = [],
      full = a1 - a0 >= 6.283;
    for (let i = 0; i < n; i++) {
      const t = full ? (i / n) * 2 * Math.PI : a0 + ((a1 - a0) * i) / (n - 1),
        u = rx * Math.cos(t),
        v = ry * Math.sin(t);
      c.push(this.at(x + u * Math.cos(rot) - v * Math.sin(rot), y + u * Math.sin(rot) + v * Math.cos(rot)));
    }
    c.closed = full;
    c.round = true;
    this.path.push(c);
  }
  arc(x, y, r, a0, a1) {
    this.ellipse(x, y, r, r, 0, a0, a1);
  }
  add(o) {
    if (!this.canvas || !this.canvas.mute) this.ops.push(o);
  }
  fill() {
    this.add({ kind: 'f', c: color(this.fillStyle), a: this.globalAlpha, p: this.path });
  }
  stroke() {
    this.add({ kind: 's', c: color(this.strokeStyle), a: this.globalAlpha, w: this.lineWidth * Math.hypot(this.m[0], this.m[1]), p: this.path });
  }
  clip() {
    this.clips = (this.clips || 0) + 1;
    this.add({ kind: 'c', p: this.path });
  }
  fillRect(x, y, w, h) {
    if (this.fillStyle instanceof Gradient) {
      const [cx, cy] = this.at(0, 0);
      this.add({ kind: 'g', x: cx, y: cy, rx: this.m[0], ry: this.m[3], stops: this.fillStyle.stops, a: this.globalAlpha });
      return;
    }
    this.path = [];
    this.rect(x, y, w, h);
    this.fill();
  }
  clearRect() {
    this.ops.length = 0;
  }
  createRadialGradient() {
    return new Gradient();
  }
  drawImage(img, x, y, w = img.width, h = img.height) {
    const a = this.at(x, y),
      b = this.at(x + w, y + h);
    this.add({ kind: 'i', a: this.globalAlpha, x: a[0], y: a[1], w: b[0] - a[0], h: b[1] - a[1] });
  }
}

export class FakeCanvas {
  constructor(w = 300, h = 150) {
    this.width = w;
    this.height = h;
    this.style = {};
  }
  getContext() {
    return this.ctx || (this.ctx = new FakeContext(this));
  }
  addEventListener() {}
  removeEventListener() {}
  setPointerCapture() {}
  getBoundingClientRect() {
    return { left: 0, top: 0, width: this.cssWidth || this.width, height: this.cssHeight || this.height };
  }
}

/** Umrisse als [Anzahl, Punkte, Mitte x, Mitte y, Fläche]. Kreise zählen nicht mit ihren Punkten, die legt jede Fassung anders. */
function measure(path) {
  let n = 0,
    x = 0,
    y = 0,
    area = 0,
    k = 0,
    round = false;
  for (const c of path) {
    if (c.length < 2) continue;
    k++;
    let s = 0;
    for (let i = 0; i < c.length; i++) {
      const p = c[i],
        q = c[(i + 1) % c.length];
      x += p[0];
      y += p[1];
      s += p[0] * q[1] - q[0] * p[1];
    }
    n += c.length;
    area += Math.abs(s) / 2;
    round = round || c.round;
  }
  return [k, round ? 0 : n, n ? x / n : 0, n ? y / n : 0, area];
}
const f = (v, d) => {
  const s = v.toFixed(d);
  return s.includes('.') ? s.replace(/0+$/, '').replace(/\.$/, '').replace(/^-0$/, '0') : s;
};

/** Eine Zeile je Fläche: Art, Farbe, Deckkraft, dann die Maße. */
export function lines(ops) {
  return ops.map(o => {
    if (o.kind === 'e') return 'e';
    if (o.kind === 'i') return ['i', f(o.a, 3), f(o.x, 1), f(o.y, 1), f(o.w, 1), f(o.h, 1)].join(' ');
    if (o.kind === 'g')
      return ['g', f(o.x, 2), f(o.y, 2), f(o.rx, 2), f(o.ry, 2), ...o.stops.map(([t, c]) => f(t, 3) + '/' + c.replace(/ /g, ''))].join(' ');
    const [k, n, x, y, a] = measure(o.p),
      m = [k, n, f(x, 2), f(y, 2), f(a, 1)];
    if (o.kind === 'c') return ['c', ...m].join(' ');
    if (o.kind === 's') return ['s', o.c.slice(1), f(o.a, 3), f(o.w, 2), k, n, f(x, 2), f(y, 2)].join(' ');
    return ['f', o.c.slice(1), f(o.a, 3), ...m].join(' ');
  });
}

/** Das ganze Bild als wenige Summen. Farbe, Lage, Größe und Reihenfolge gehen ein, jeder Fehler ändert mindestens eine. */
export function digest(ops) {
  const s = [0, 0, 0, 0, 0, 0, 0, 0, 0],
    list = ops.filter(o => o.kind === 'f' || o.kind === 's');
  list.forEach((o, i) => {
    const [, n, x, y, a] = measure(o.p),
      c = parseInt(o.c.slice(1), 16),
      col = (c >> 16) + 2 * ((c >> 8) & 255) + 3 * (c & 255),
      w = (i + 1) / list.length,
      area = o.kind === 'f' ? a : 0;
    s[0]++;
    s[1] += n;
    s[2] += x;
    s[3] += y;
    s[4] += area;
    s[5] += col;
    s[6] += o.a;
    s[7] += w * (x + 2 * y);
    s[8] += w * col;
  });
  return ['d', ...s.map(v => f(v, 3))].join(' ');
}
