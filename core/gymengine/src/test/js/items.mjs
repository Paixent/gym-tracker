// Alle Geräte in Ruhelage: Stufen, Drehungen, beide Stile.
import { FakeCanvas } from './recorder.mjs';

export default async function items({ sim, File }) {
  const { Machine } = await sim('machines.js'),
    { LiveRenderer } = await sim('live.js'),
    { makeLook } = await sim('look.js'),
    { FOOT } = await sim('objects.js');
  const file = new File('items');
  for (const style of ['keller', 'clean']) {
    const R = new LiveRenderer(makeLook(style).mats, null);
    for (const item of Object.keys(FOOT))
      for (let level = 1; level <= (item === 'musikanlage' ? 4 : 3); level++)
        for (let rotation = 0; rotation < 4; rotation++)
          for (const bar of item === 'flachbank' ? [false, true] : [false]) {
            const m = new Machine({ id: 1, item, level, cell: { x: 2, y: 3 }, rotation }, { style, bar, dim: style === 'keller' ? 0.9 : 1 }),
              c = new FakeCanvas().getContext(),
              list = [...m.fixed, ...m.moving];
            R.prepare(80, 400, 200, 2);
            for (const p of list) R.update(p);
            R.draw(c, list);
            file.picture([style, item, level, rotation, bar ? 'bar' : ''].join(' ').trim(), c.ops, style === 'keller' && rotation === 1 && level === 1 && item === 'brustpresse');
          }
  }
  file.write();
}
