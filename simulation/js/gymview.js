// Holt die echte Gym-Ansicht. Fehlt sie oder ist sie kaputt, springt die Notlösung ein.
import * as stub from './gym-stub.js';
export let gymView = stub;
export let isStub = true;
export async function loadGymView() {
  try {
    const m = await import('./gym/index.js');
    if (m.createGymView && m.GYM_ITEMS && m.FLOORS) { gymView = m; isStub = false; }
  } catch { /* Notlösung bleibt */ }
}
export const footprint = (id, rotation = 0) => { const [w, d] = gymView.GYM_ITEMS.find(i => i.id === id)?.footprint || [1, 1]; return rotation % 2 ? [d, w] : [w, d]; };
export const floorSize = level => gymView.FLOORS.find(f => f.level === level)?.size || gymView.FLOORS.at(-1).size;
export function isFree(gym, item, cell, rotation, ignore) {
  if (gymView.checkPlace) return gymView.checkPlace(gym, item, cell, rotation, ignore) === 'ok'; // kennt auch Tür und Laufwege
  const [w, d] = footprint(item, rotation), [W, D] = floorSize(gym.floorLevel);
  if (cell.x < 0 || cell.y < 0 || cell.x + w > W || cell.y + d > D) return false;
  return !gym.items.some(o => { if (!o.cell || o.id === ignore) return false; const [a, b] = footprint(o.item, o.rotation); return cell.x < o.cell.x + a && o.cell.x < cell.x + w && cell.y < o.cell.y + b && o.cell.y < cell.y + d; });
}
const WHY = { aussen: 'Da ist die Wand', belegt: 'Da steht schon etwas', tuer: 'Die Tür muss frei bleiben', weg: 'Sonst kommt man nicht mehr an alle Geräte' };
/** Warum ein Platz nicht geht, als kurzer Satz. */
export const whyNot = (gym, item, cell, rotation, ignore) => WHY[gymView.checkPlace?.(gym, item, cell, rotation, ignore)] || 'Da ist kein Platz';
/** Erster freier Platz, möglichst mit einem Feld Abstand zu den Nachbarn. */
export function findPlace(gym, item) {
  if (gymView.findPlace) return gymView.findPlace(gym, item);
  const [W, D] = floorSize(gym.floorLevel);
  for (const gap of [1, 0]) for (const rotation of [0, 1]) {
    const [w, d] = footprint(item, rotation);
    for (let y = 0; y + d <= D; y++) for (let x = 0; x + w <= W; x++) {
      const spaced = !gap || !gym.items.some(o => { if (!o.cell) return false; const [a, b] = footprint(o.item, o.rotation); return x < o.cell.x + a + 1 && o.cell.x < x + w + 1 && y < o.cell.y + b + 1 && o.cell.y < y + d + 1; });
      if (spaced && isFree(gym, item, { x, y }, rotation)) return { cell: { x, y }, rotation };
    }
  }
  return null;
}
/** Stellt alles auf, was noch nie einen Platz hatte: Großes zuerst. */
export function placeAll(gym) {
  if (gymView.placeAll) { gymView.placeAll(gym); return; }
  const area = o => { const [a, b] = footprint(o.item); return a * b; };
  for (const o of gym.items.filter(i => !i.cell).sort((a, b) => area(b) - area(a))) Object.assign(o, findPlace(gym, o.item) || {});
}
/** Größere Fläche: die Tür wandert mit. Nur Geräte, die jetzt im Weg stehen, bekommen einen neuen Platz. */
export function growRoom(gym, level) {
  gym.floorLevel = level;
  for (const deep of [false, true]) for (const o of gym.items) {
    if (!o.cell || (gymView.checkPlace ? gymView.checkPlace(gym, o.item, o.cell, o.rotation, o.id, deep) === 'ok' : isFree(gym, o.item, o.cell, o.rotation, o.id))) continue;
    o.cell = null; Object.assign(o, findPlace(gym, o.item) || {});
  }
}
