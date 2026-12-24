// Zufällig gefüllte Räume: wohin Geräte gestellt werden, welche Plätze gehen, wer wie zu ihnen läuft.
export default async function floor({ sim, File }) {
  const { Gym, checkPlace, placeAll, accessOf, floorSize } = await sim('gym.js'),
    { growRoom, loadGymView } = await sim('../gymview.js'),
    { FOOT } = await sim('objects.js'),
    { seed } = await sim('engine.js'),
    { curve } = await sim('path.js');
  await loadGymView();
  const file = new File('floor'),
    kinds = Object.keys(FOOT),
    rnd = seed(4711),
    int = n => Math.floor(rnd() * n),
    n3 = v => String(+v.toFixed(3)),
    places = g => g.items.map(o => (o.cell ? [o.cell.x, o.cell.y, o.rotation].join(',') : '-')).join(' ');
  for (let n = 0; n < 120; n++) {
    const level = n % 6,
      g = { floorLevel: level, items: [] };
    for (let i = 0; i < 3 + int(6 + 3 * level); i++) g.items.push({ id: i + 1, item: kinds[int(kinds.length)], level: 1, cell: null, rotation: 0 });
    const rows = [[level, ...g.items.map(o => o.item)].join(' ')];
    placeAll(g);
    rows.push(places(g));
    const [X, Y] = floorSize(level),
      checks = [];
    for (let i = 0; i < 25; i++) {
      const item = kinds[int(kinds.length)],
        x = int(X + 1) - 1,
        y = int(Y + 1) - 1,
        r = int(4),
        id = rnd() < 0.3 ? 1 + int(g.items.length) : 0;
      checks.push([item, x, y, r, id, checkPlace(g, item, { x, y }, r, id || null)].join(','));
    }
    rows.push(checks.join(' '));
    const G = new Gym(g),
      ways = [],
      reach = G.items.map(o => {
        const a = accessOf(G, o);
        return a ? [a.i, n3(a.p[0]), n3(a.p[1])].join(',') : '-';
      });
    rows.push(reach.join(' '));
    const spots = [];
    for (let i = 0; i < 4; i++) {
      const at = [+n3(rnd() * X), +n3(rnd() * Y)],
        R = +n3(0.4 + 0.4 * rnd()),
        s = int(9),
        p = G.spot(at, R, s);
      spots.push([...at.map(n3), n3(R), s, ...(p || ['-'])].join(','));
    }
    rows.push(spots.join(' '));
    for (let i = 0; i < 6; i++) {
      const from = [+n3(rnd() * X), +n3(rnd() * Y)],
        to = [+n3(rnd() * X), +n3(rnd() * Y)],
        soft = i > 3 && g.items[0].cell ? 1 : 0,
        w = G.way(from, to, soft ? [1] : null);
      if (!w) {
        ways.push([...from, ...to, soft, '-'].join(','));
        continue;
      }
      const c = curve(w),
        s = rnd() * c.D;
      ways.push([...from, ...to, soft, ...w.flat().map(n3), n3(c.D), n3(s), ...c.at(s).map(n3), n3(c.yaw(s))].join(','));
    }
    rows.push(ways.join(' '));
    growRoom(g, Math.min(5, level + 1));
    rows.push(places(g));
    file.values(String(n), rows);
  }
  file.write();
}
