// Jede Übung mit beiden Körpern und beiden Hosen in mehreren Augenblicken, dazu der Weg vom Stehen in die erste Haltung.
import { FakeCanvas } from './recorder.mjs';

export default async function poses({ sim, File }) {
  const { Machine } = await sim('machines.js'),
    { LiveRenderer } = await sim('live.js'),
    { makeLook, outfitMats } = await sim('look.js'),
    { Rig } = await sim('rig.js'),
    { EX, STAND } = await sim('exercises.js'),
    { DEF, toWorld } = await sim('figure.js'),
    { poseW, dataW, mountW } = await sim('play.js');
  const file = new File('poses'),
    style = 'keller',
    R = new LiveRenderer({ ...makeLook(style).mats, ...outfitMats({}) }, null);
  R.prepare(80, 400, 300, 2);
  let n = 0;
  for (const [id, ex] of Object.entries(EX))
    for (const body of ['mann', 'frau'])
      for (const long of [true, false]) {
        const rig = new Rig(style, body, long),
          rotation = n++ % 4,
          m = ex.item ? new Machine({ id: 1, item: ex.item, level: 1 + (n % 3), cell: { x: 2, y: 2 }, rotation }, { style, bar: true, dim: 0.9 }) : null,
          over = m ? null : { pos: [3, 3], yaw: ex.yaw },
          X = m && m.X,
          paint = (title, st, dt) => {
            const c = new FakeCanvas().getContext(),
              list = rig.pose({ ex, m, level: 1, ...st }, dt, 0.95);
            for (const p of list) R.update(p);
            R.draw(c, list);
            file.picture([id, body, long ? 'lang' : 'kurz', title].join(' '), c.ops, id === 'latzug' && body === 'frau' && long);
          };
        for (let i = 0; i < 7; i++) {
          const ph = i * 0.143 + (i > 3 ? 1 : 0),
            { W, L } = poseW(ex, ph, rig.b, X, over);
          paint(String(i), { W, L, ph, hold: ex.hold, grab: 1, turn: ph }, i ? 0.03 : 0);
        }
        const L = { ...DEF, ...STAND, foot: [0, 0.142, 0], arm: [3, 9, 14] },
          at = m ? X.p([...ex.at.slice(0, 2), 0]) : [3, 3, 0],
          S = toWorld(L, L, { pos: at.slice(0, 2), yaw: m ? ex.at[2] + X.yaw : ex.yaw, z: 0 }, rig.b),
          first = poseW(ex, 0, rig.b, X, over),
          list = [S, ...(ex.mid || []).map(q => dataW(ex, { ...ex.base, ...q }, rig.b, X, over)), first.W];
        for (const t of [0.25, 0.7]) paint('hin' + t, { W: mountW(list, t), L: first.L, ph: 0, hold: null, grab: t, turn: 0 }, 0.05);
      }
  file.write();
}
