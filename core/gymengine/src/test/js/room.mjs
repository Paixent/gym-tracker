// Leere Räume: Größen, Wände, Böden, beide Stile, Renovierungen, dazu das Türblatt.
import { FakeCanvas, lines } from './recorder.mjs';

const WALLS = ['standard', 'beton', 'ziegel', 'oelsockel', 'fliesen', 'wellblech'],
  FLOORS = ['standard', 'estrich', 'holz', 'rasen', 'riffelblech'],
  JOBS = ['muell', 'schimmel', 'licht', 'rohr', 'fenster', 'tuer', 'waende', 'boden'];

/** [Stil, Ausbaustufe, Wand, Boden, offene Arbeiten] */
function* rooms() {
  for (const style of ['keller', 'clean'])
    for (let size = 0; size < 6; size++) {
      for (let i = 0; i < WALLS.length; i++) yield [style, size, WALLS[i], FLOORS[(i + size) % 5], []];
      for (const f of FLOORS) yield [style, size, 'standard', f, []];
    }
  for (let size = 0; size < 6; size++) yield ['keller', size, WALLS[size], FLOORS[size % 5], JOBS];
  for (const j of JOBS) {
    yield ['keller', 2, 'standard', 'standard', [j]];
    yield ['keller', 4, 'ziegel', 'holz', JOBS.filter(k => k !== j)];
  }
}

export default async function room({ sim, File }) {
  const { buildRoom, drawOps, doorSolids, FLOORS: SIZES, K0 } = await sim('room.js'),
    { Scene } = await sim('engine.js'),
    { RENO_MATS } = await sim('reno.js'),
    { makeLook } = await sim('look.js');
  const file = new File('room'),
    sizes = SIZES.map(f => f.size || f.f || f);
  const ops = list => {
    const c = new FakeCanvas().getContext();
    drawOps(c, list);
    return c.ops;
  };
  const seen = new Set();
  for (const [style, size, wall, floor, open] of rooms()) {
    const title = [style, size, wall, floor, open.join('+') || '-'].join(' ');
    if (seen.has(title)) continue;
    seen.add(title);
    const r = buildRoom(sizes[size], makeLook(style), wall, floor, open);
    file.picture(title + ' base', ops(r.base));
    const late = ops(r.late);
    file.picture(title + ' late', late);
    file.values(title + ' glows', lines(late.filter(o => 'gce'.includes(o.kind))));
    file.picture(title + ' lamp', ops(r.lampOps));
    if (r.glowOps) file.picture(title + ' bulb', ops(r.glowOps));
    r.decor.forEach((d, i) => {
      file.picture(title + ' piece' + i, ops(d.ops));
      file.values(title + ' box' + i, [[d.kind, ...d.box.map(v => v.toFixed(4)), d.drop ? d.drop[1].toFixed(4) : '-'].join(' ')]);
    });
    file.values(title + ' opening', [r.opening.flat().map(v => v.toFixed(3)).join(' ')]);
  }
  for (const style of ['keller', 'clean'])
    for (const old of [false, true]) {
      const sc = new Scene({ k: K0, mats: { ...makeLook(style).mats, ...RENO_MATS } }),
        o = [];
      sc.solids(doorSolids(style, old), o);
      file.picture(['door', style, old].join(' '), ops(o));
    }
  file.write();
}
