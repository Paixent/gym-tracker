// Karte aller Gyms auf einer Leinwand: ziehen, zoomen, Nadeln antippen. Die Straßen kommen aus data/karte-berlin.json.
import { color, calm } from './theme.js';

const SIZE = 4096;
let ground = null; // Pfade, einmal geladen
async function load() {
  if (ground) return ground;
  const d = await (await fetch('data/karte-berlin.json')).json();
  const path = p => new Path2D(Array.isArray(p) ? p.join('') : p || '');
  return (ground = { b: d.b, water: path(d.water), park: path(d.park), r1: path(d.r1), r2: path(d.r2), r3: path(d.r3), rail: path(d.rail), labels: d.labels || [] });
}
const merc = lat => Math.log(Math.tan(Math.PI / 4 + lat * Math.PI / 360));
/** Breite und Länge auf die Fläche 0 bis 4096. */
export const project = (b, lat, lon) => [(lon - b[0]) / (b[2] - b[0]) * SIZE, (merc(b[3]) - merc(lat)) / (merc(b[3]) - merc(b[1])) * SIZE];

export function createMap(canvas, { pins, here, selected, face, onTap }) {
  const g = canvas.getContext('2d');
  let W = 0, H = 0, R = 1, base = null, view = null, gone = false, frame = 0, run = null, sheet = null;
  const min = () => Math.max(W, H) / SIZE, max = 0.9;
  const clamp = v => { const k = Math.min(max, Math.max(min(), v.k)), hx = W / 2 / k, hy = H / 2 / k; return { k, x: Math.min(SIZE - hx, Math.max(hx, v.x)), y: Math.min(SIZE - hy, Math.max(hy, v.y)) }; };
  const spots = () => pins().map(p => { const [x, y] = project(base.b, p.lat, p.lon); return { ...p, x, y }; });
  const screen = (x, y, v = view) => [(x - v.x) * v.k + W / 2, (y - v.y) * v.k + H / 2];

  /** Der Grund wird größer als das Bild vorgezeichnet und beim Ziehen nur verschoben. */
  function paintGround(v) {
    const c = sheet?.c || document.createElement('canvas'), pad = 0.35, w = Math.round(W * (1 + 2 * pad) * R), h = Math.round(H * (1 + 2 * pad) * R);
    if (c.width !== w || c.height !== h) { c.width = w; c.height = h; }
    const q = c.getContext('2d');
    q.setTransform(1, 0, 0, 1, 0, 0); q.fillStyle = color('surface'); q.fillRect(0, 0, w, h);
    q.setTransform(v.k * R, 0, 0, v.k * R, w / 2 - v.x * v.k * R, h / 2 - v.y * v.k * R);
    q.lineJoin = q.lineCap = 'round';
    q.fillStyle = color('accentDim'); q.fill(base.park, 'evenodd');
    q.fillStyle = color('line'); q.fill(base.water, 'evenodd');
    const line = (p, c, px) => { q.strokeStyle = c; q.lineWidth = px / v.k; q.stroke(p); };
    if (v.k > 0.16) line(base.r3, color('line'), Math.min(3, 1 + v.k * 3));
    line(base.r2, color('lineStrong'), 1 + v.k * 5);
    line(base.r1, color('lineStrong'), 1.8 + v.k * 6);
    q.setTransform(R, 0, 0, R, 0, 0);
    q.font = '500 13px Barlow, sans-serif'; q.textAlign = 'center'; q.textBaseline = 'middle';
    for (const [x, y, name] of base.labels) { const sx = (x - v.x) * v.k + w / R / 2, sy = (y - v.y) * v.k + h / R / 2; q.lineWidth = 4; q.strokeStyle = color('surface'); q.strokeText(name, sx, sy); q.fillStyle = color('muted'); q.fillText(name, sx, sy); }
    sheet = { c, v: { ...v }, look: color('accent') + color('bg') };
  }
  function draw() {
    frame = 0;
    if (gone || !base || !W) return;
    view = clamp(view);
    const s = sheet, moved = s && [(s.v.x - view.x) * view.k, (s.v.y - view.y) * view.k];
    if (!s || s.look !== color('accent') + color('bg') || (!busy && s.v.k !== view.k) || Math.abs(moved[0]) > W * 0.33 || Math.abs(moved[1]) > H * 0.33 || Math.abs(s.v.k / view.k - 1) > 0.3) paintGround(view);
    const f = view.k / sheet.v.k, w = sheet.c.width / R * f, h = sheet.c.height / R * f;
    g.setTransform(R, 0, 0, R, 0, 0);
    g.fillStyle = color('surface'); g.fillRect(0, 0, W, H);
    g.drawImage(sheet.c, W / 2 - w / 2 + (sheet.v.x - view.x) * view.k, H / 2 - h / 2 + (sheet.v.y - view.y) * view.k, w, h);
    const me = here(), sel = selected();
    for (const p of spots().sort((a, b) => (a.id === me) - (b.id === me) || a.y - b.y)) pin(p, p.id === me, p.id === sel);
  }
  function pin(p, me, sel) {
    const [x, y] = screen(p.x, p.y), r = me ? 27 : 18, cy = y - r - 9;
    if (x < -60 || x > W + 60 || y < -20 || cy > H + 60) return;
    g.fillStyle = 'rgba(0,0,0,.35)'; g.beginPath(); g.ellipse(x, y, r * 0.45, 3.5, 0, 0, 7); g.fill();
    g.fillStyle = color(me ? 'surfaceHigh' : 'accent');
    g.strokeStyle = color(sel ? 'text' : me ? 'accentLine' : 'accentEdge'); g.lineWidth = sel || me ? 2.5 : 1.5;
    g.beginPath(); g.moveTo(x, y); g.arc(x, cy, r, Math.PI * 0.72, Math.PI * 0.28); g.closePath(); g.fill(); g.stroke();
    if (me && face?.width) { g.save(); g.beginPath(); g.arc(x, cy, r - 2, 0, 7); g.clip(); const k = (r * 2.5) / face.width; g.drawImage(face, x - face.width * k / 2, cy - r * 1.02, face.width * k, face.height * k); g.restore(); badge(x + r * 0.78, cy - r * 0.72, p.visits); } else { g.fillStyle = color('onAccent'); g.font = '600 16px Barlow, sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(p.visits, x, cy + 0.5); }
    if (sel || view.k > 0.2) { g.font = '600 13px Barlow, sans-serif'; g.textAlign = 'center'; g.textBaseline = 'top'; g.lineWidth = 4; g.strokeStyle = color('bg'); g.strokeText(p.name, x, y + 5); g.fillStyle = color('text'); g.fillText(p.name, x, y + 5); }
  }
  function badge(x, y, n) { g.font = '600 13px Barlow, sans-serif'; const w = Math.max(22, g.measureText(n).width + 12); g.fillStyle = color('accent'); g.strokeStyle = color('accentEdge'); g.lineWidth = 1.5; g.beginPath(); g.roundRect(x - w / 2, y - 11, w, 22, 11); g.fill(); g.stroke(); g.fillStyle = color('onAccent'); g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(n, x, y + 0.5); }
  const ask = () => { frame ||= requestAnimationFrame(draw); };

  function fly(to) {
    cancelAnimationFrame(run); to = clamp(to);
    if (calm()) { view = to; ask(); return; }
    const from = { ...view }, t0 = performance.now();
    const step = t => { if (gone) return; const x = Math.min(1, (t - t0) / 380), e = 1 - (1 - x) ** 3; view = { k: from.k * (to.k / from.k) ** e, x: from.x + (to.x - from.x) * e, y: from.y + (to.y - from.y) * e }; busy = x < 1; draw(); if (x < 1) run = requestAnimationFrame(step); };
    run = requestAnimationFrame(step);
  }
  function fit() { // alle Nadeln mit etwas Luft
    const l = spots(); if (!l.length) return { x: SIZE / 2, y: SIZE / 2, k: 0.2 };
    const xs = l.map(p => p.x), ys = l.map(p => p.y), a = Math.min(...xs), b = Math.max(...xs), c = Math.min(...ys), d = Math.max(...ys);
    const k = Math.min(0.42, (W - 170) / Math.max(1, b - a), (H - 170) / Math.max(1, d - c)); // Platz für Nadelkopf oben, Name und Quelle unten, Zoomtasten rechts
    return { x: (a + b) / 2 + 20 / k, y: (c + d) / 2 - 5 / k, k };
  }
  function resize() {
    const r = canvas.getBoundingClientRect(); if (!r.width) return;
    W = r.width; H = r.height; R = Math.min(2.5, devicePixelRatio || 1); canvas.width = Math.round(W * R); canvas.height = Math.round(H * R);
    sheet = null; if (base) { view ||= fit(); draw(); }
  }
  // ---- Finger und Maus
  const fingers = new Map(); let busy = false, start = null, dist = 0;
  const local = e => { const r = canvas.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; };
  const zoomAt = (k, [x, y]) => { const v = clamp({ ...view, k }), f = v.k; view = { k: f, x: view.x + (x - W / 2) * (1 / view.k - 1 / f), y: view.y + (y - H / 2) * (1 / view.k - 1 / f) }; };
  canvas.addEventListener('pointerdown', e => { if (!view) return; cancelAnimationFrame(run); canvas.setPointerCapture(e.pointerId); fingers.set(e.pointerId, local(e)); busy = true; if (fingers.size === 1) start = { p: local(e), far: false }; });
  canvas.addEventListener('pointermove', e => {
    const old = fingers.get(e.pointerId); if (!old) return;
    const now = local(e);
    if (fingers.size === 1) { if (Math.hypot(now[0] - start.p[0], now[1] - start.p[1]) > 7) start.far = true; if (start.far) { view.x -= (now[0] - old[0]) / view.k; view.y -= (now[1] - old[1]) / view.k; } fingers.set(e.pointerId, now); } else {
      const [a, b] = [...fingers.values()], d0 = Math.hypot(a[0] - b[0], a[1] - b[1]); fingers.set(e.pointerId, now);
      const [c, d] = [...fingers.values()], d1 = Math.hypot(c[0] - d[0], c[1] - d[1]); start.far = true;
      if (d0 > 10) zoomAt(view.k * d1 / d0, [(c[0] + d[0]) / 2, (c[1] + d[1]) / 2]);
      view.x -= (c[0] + d[0] - a[0] - b[0]) / 2 / view.k; view.y -= (c[1] + d[1] - a[1] - b[1]) / 2 / view.k;
    }
    ask();
  });
  for (const t of ['pointerup', 'pointercancel']) canvas.addEventListener(t, e => {
    if (!fingers.delete(e.pointerId) || fingers.size) return;
    busy = false; ask();
    if (t === 'pointerup' && !start.far) { const [x, y] = start.p, hit = spots().map(p => { const [sx, sy] = screen(p.x, p.y); return { p, d: Math.hypot(sx - x, sy - 28 - y) }; }).sort((a, b) => a.d - b.d)[0]; onTap(hit && hit.d < 36 ? hit.p.id : null); }
  });
  let calmDown;
  canvas.addEventListener('wheel', e => { if (!view) return; e.preventDefault(); cancelAnimationFrame(run); busy = true; clearTimeout(calmDown); calmDown = setTimeout(() => { busy = false; ask(); }, 140); zoomAt(view.k * Math.exp(-e.deltaY * 0.0016), local(e)); ask(); }, { passive: false });
  canvas.addEventListener('keydown', e => { const d = { ArrowLeft: [-60, 0], ArrowRight: [60, 0], ArrowUp: [0, -60], ArrowDown: [0, 60] }[e.key]; if (d && view) { e.preventDefault(); view.x += d[0] / view.k; view.y += d[1] / view.k; ask(); } if (e.key === '+' || e.key === '-') api.zoom(e.key === '+' ? 1 : -1); });
  const seen = new ResizeObserver(resize); seen.observe(canvas);
  load().then(d => { if (gone) return; base = d; resize(); setTimeout(ask, 400); }, () => { canvas.parentElement?.classList.add('ohnekarte'); });
  const api = {
    draw: () => { if (base) ask(); },
    zoom: d => { if (view) fly({ ...view, k: view.k * (d > 0 ? 1.7 : 1 / 1.7) }); },
    focus: id => { const p = base && spots().find(q => q.id === id); if (p) fly({ x: p.x, y: p.y - 30 / 0.4, k: Math.max(view.k, 0.4) }); },
    fitAll: () => { if (base) fly(fit()); },
    destroy: () => { gone = true; seen.disconnect(); cancelAnimationFrame(run); cancelAnimationFrame(frame); },
  };
  return api;
}
