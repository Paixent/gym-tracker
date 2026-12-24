// Größere Fläche kaufen: die Tür wandert, danach darf kein Gerät auf dem neuen Türfeld stehen.
import assert from 'assert';
import { checkPlace, placeAll } from '../js/gym/gym.js';
import { growRoom, loadGymView } from '../js/gymview.js';
import { demoState } from '../js/demo.js';
await loadGymView();
let moved = 0;
for (let n = 0; n < 60; n++) {
  const g = demoState().gym; g.items = g.items.filter((_, i) => (i * 7 + n) % 5); for (const o of g.items) { o.cell = null; o.rotation = (o.id + n) % 4; }
  g.floorLevel = 0; placeAll(g);
  for (let level = 1; level < 5; level++) {
    const stand = g.items.filter(o => o.cell).length, before = JSON.stringify(g.items.map(o => o.cell)); growRoom(g, level);
    assert.equal(g.floorLevel, level);
    assert(g.items.filter(o => o.cell).length >= stand, `Stufe ${level}: ein Gerät hat seinen Platz verloren`);
    for (const o of g.items) if (o.cell) assert.equal(checkPlace(g, o.item, o.cell, o.rotation, o.id), 'ok', `Stufe ${level}: ${o.item}`);
    if (JSON.stringify(g.items.map(o => o.cell)) !== before) moved++;
  }
}
console.log('Fläche: alle Prüfungen bestanden, umgestellt', moved, 'von 240 Käufen');
