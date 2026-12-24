// Notlösung, bis js/gym/index.js da ist: zeigt Kästen auf einem Raster, damit Kaufen und Umstellen schon gehen.
export const GYM_ITEMS = [['matte', [2, 1]], ['pflanze', [1, 1]], ['kettlebells', [1, 1]], ['sprungbox', [1, 1]], ['wasserspender', [1, 1]], ['kurzhanteln', [1, 1]], ['flachbank', [1, 2]], ['langhantel', [2, 1]], ['hantelregal', [2, 1]], ['spinning_rad', [1, 2]], ['laufband', [1, 2]], ['rudergeraet', [1, 3]], ['brustpresse', [2, 2]], ['latzug', [2, 2]], ['beinpresse', [2, 3]], ['power_rack', [2, 2]], ['kabelzug', [3, 2]], ['boxring', [4, 4]]].map(([id, footprint]) => ({ id, footprint }));
export const FLOORS = [[6, 5], [7, 6], [8, 7], [9, 8], [10, 9], [12, 10]].map((size, level) => ({ level, size }));
export const WALLS = [['standard', 'Ziegel', 0, '#3A2A24'], ['beton', 'Beton', 150, '#5D635E'], ['schwarz', 'Schwarz', 150, '#1C1F1C'], ['gruen', 'Grün', 200, '#364F29']].map(([id, nameDe, price, color]) => ({ id, nameDe, price, colors: [color] }));
export const FLOORINGS = [['standard', 'Gummi', 0, '#1A1C1A'], ['beton', 'Estrich', 200, '#6B716B'], ['holz', 'Holz', 250, '#6B4A2C']].map(([id, nameDe, price, color]) => ({ id, nameDe, price, colors: [color] }));

export function createGymView(canvas, { onEvent }) {
  const ctx = canvas.getContext('2d');
  let gym = { items: [], floorLevel: 0 }, sel = null, accent = '#728C4D', style = 'KELLER', build = false, drag = null, box = { x: 0, y: 0, u: 20 };
  const foot = o => { const [w, d] = GYM_ITEMS.find(i => i.id === o.item).footprint; return o.rotation % 2 ? [d, w] : [w, d]; };
  function draw() {
    const r = canvas.getBoundingClientRect(), k = devicePixelRatio || 1;
    if (!r.width) return;
    canvas.width = r.width * k; canvas.height = r.height * k; ctx.scale(k, k);
    const [w, d] = FLOORS[gym.floorLevel].size, u = Math.min((r.width - 40) / w, (r.height - 40) / d);
    box = { x: (r.width - w * u) / 2, y: (r.height - d * u) / 2, u };
    ctx.fillStyle = style === 'KELLER' ? '#141614' : '#C9CFCB'; ctx.fillRect(box.x, box.y, w * u, d * u);
    ctx.strokeStyle = 'rgba(128,128,128,.25)';
    if (build) for (let i = 0; i <= w; i++) { ctx.beginPath(); ctx.moveTo(box.x + i * u, box.y); ctx.lineTo(box.x + i * u, box.y + d * u); ctx.stroke(); }
    if (build) for (let i = 0; i <= d; i++) { ctx.beginPath(); ctx.moveTo(box.x, box.y + i * u); ctx.lineTo(box.x + w * u, box.y + i * u); ctx.stroke(); }
    ctx.font = '600 11px Barlow'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    for (const o of gym.items) if (o.cell) {
      const [a, b] = foot(o), c = drag?.id === o.id ? drag.cell : o.cell, x = box.x + c.x * u, y = box.y + c.y * u;
      ctx.fillStyle = '#3B433A'; ctx.fillRect(x + 2, y + 2, a * u - 4, b * u - 4);
      ctx.lineWidth = o.id === sel ? 3 : 1; ctx.strokeStyle = o.id === sel ? accent : '#6F7871'; ctx.strokeRect(x + 2, y + 2, a * u - 4, b * u - 4);
      ctx.fillStyle = '#fff'; ctx.fillText(o.item.slice(0, 9), x + a * u / 2, y + b * u / 2);
    }
  }
  const cellAt = e => { const r = canvas.getBoundingClientRect(); return { x: Math.floor((e.clientX - r.left - box.x) / box.u), y: Math.floor((e.clientY - r.top - box.y) / box.u) }; };
  const hit = c => gym.items.find(o => { if (!o.cell) return false; const [a, b] = foot(o); return c.x >= o.cell.x && c.y >= o.cell.y && c.x < o.cell.x + a && c.y < o.cell.y + b; });
  canvas.onpointerdown = e => { const c = cellAt(e), o = hit(c); if (!o) return; if (!build) { onEvent({ type: 'tapItem', id: o.id }); return; } sel = o.id; onEvent({ type: 'select', id: o.id }); drag = { id: o.id, cell: { ...o.cell }, off: { x: c.x - o.cell.x, y: c.y - o.cell.y } }; canvas.setPointerCapture(e.pointerId); draw(); };
  canvas.onpointermove = e => { if (!drag) return; const c = cellAt(e), o = gym.items.find(i => i.id === drag.id), [a, b] = foot(o), [w, d] = FLOORS[gym.floorLevel].size; drag.cell = { x: Math.max(0, Math.min(w - a, c.x - drag.off.x)), y: Math.max(0, Math.min(d - b, c.y - drag.off.y)) }; draw(); };
  canvas.onpointerup = () => { if (!drag) return; const o = gym.items.find(i => i.id === drag.id), cell = drag.cell; drag = null; if (cell.x !== o.cell.x || cell.y !== o.cell.y) onEvent({ type: 'move', id: o.id, cell, rotation: o.rotation }); draw(); };
  return {
    setState(g) { gym = g; draw(); }, setStyle(s) { style = s; draw(); }, setAccent(h) { accent = h; draw(); }, setLook() {}, setTraining() {}, setMode(m) { build = m === 'build'; draw(); },
    select(id) { sel = id; draw(); }, rotateSelected() { const o = gym.items.find(i => i.id === sel); if (o) onEvent({ type: 'move', id: o.id, cell: o.cell, rotation: (o.rotation + 1) % 4 }); return !!o; }, resize: draw, pause() {}, resume: draw, destroy() {},
  };
}
export function drawFigurePreview(canvas, look) {
  const ctx = canvas.getContext('2d');
  const paint = l => { const k = devicePixelRatio || 1, r = canvas.getBoundingClientRect(); canvas.width = r.width * k; canvas.height = r.height * k; ctx.scale(k * r.width / 100, k * r.width / 100); ctx.fillStyle = '#C89B78'; ctx.beginPath(); ctx.arc(50, 24, 10, 0, 7); ctx.fill(); ctx.fillRect(28, 38, 8, 34); ctx.fillRect(64, 38, 8, 34); ctx.fillRect(39, 74, 9, 44); ctx.fillRect(52, 74, 9, 44); ctx.fillStyle = l.shirtColor; ctx.fillRect(l.body === 'FRAU' ? 36 : 33, 37, l.body === 'FRAU' ? 28 : 34, 36); ctx.fillStyle = l.trousersColor; const h = l.trousers === 'LANG' ? 44 : 18; ctx.fillRect(38, 72, 11, h); ctx.fillRect(51, 72, 11, h); };
  paint(look);
  return { setLook: paint, destroy() {} };
}
