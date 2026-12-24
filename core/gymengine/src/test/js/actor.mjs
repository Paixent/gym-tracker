// Das Männchen in Bewegung: jede Übung einmal von Anfang bis Ende, dazu freie Läufe mit wechselndem Training in verschieden vollen Räumen.
export default async function actor({ sim, File, all }) {
  const { Actor } = await sim('actor.js'),
    { Gym, placeAll } = await sim('gym.js'),
    { Machine } = await sim('machines.js'),
    { EX } = await sim('exercises.js'),
    { FOOT } = await sim('objects.js');
  const file = new File('actor'),
    n3 = v => String(+(v || 0).toFixed(3)),
    dt = 0.02,
    every = all ? 10 : 125;
  const setup = (body, level, items) => {
    const g = { floorLevel: level, items: items.map((item, i) => ({ id: i + 1, item, level: 1 + (i % 3), cell: null, rotation: 0 })) };
    placeAll(g);
    const G = new Gym(g),
      bar = G.has('langhantel') || G.has('power_rack'),
      events = [],
      a = new Actor(e => events.push([e.itemId, e.nameDe, e.exerciseId, e.exerciseDe].join('/')));
    a.setBody(body);
    a.setGym(G, new Map(G.items.map(o => [o.id, new Machine(o, { style: 'keller', bar })])));
    return { a, events };
  };
  const w = v => (v ? v[0] + 2 * v[1] + 3 * v[2] : 0),
    side = j => [w(j.foot), j.fyaw / 50, j.pitch / 50, w(j.knee), w(j.hand), w(j.elb), w(j.grip)].map(n3),
    row = (i, s) => {
      if (!s) return i + ' -';
      const W = s.W,
        H = s.hold && s.hold.kind ? s.hold : null,
        L = s.L || {},
        q = s.seg;
      return [
        i,
        s.hidden ? 'hidden' : 'da',
        q.door ? 'herein' : q.leave ? 'hinaus' : '',
        s.ex ? s.ex.id : '',
        H ? H.kind : '',
        H && H.src ? H.src.id + ':' + H.tags.join('+') : '',
        s.m ? s.m.id : '',
        ...[H && H.turn !== undefined ? H.turn : -1, s.ph || 0, s.grab ?? 1, s.turn ?? L.turn ?? 0, L.press || 0, L.cup ? 1 : 0].map(n3),
        ...W.pel.map(n3),
        ...[W.yaw / 50, W.lean / 50, W.bend / 50, W.twist / 50, W.head / 50].map(n3),
        ...side(W.sd[-1]),
        ...side(W.sd[1])
      ].join(' ');
    };
  const everything = Object.keys(FOOT);
  Object.keys(EX).forEach((id, n) => {
    const { a, events } = setup(n % 2 ? 'frau' : 'mann', 5, everything),
      rows = [];
    a.force = id;
    a.setTraining({ exerciseId: id });
    for (let i = 1; i <= 2000; i++) {
      a.update(dt);
      if (i % every === 0) rows.push(row(i, a.state));
    }
    file.values(['übung', id, n % 2 ? 'frau' : 'mann'].join(' '), [events.join('|'), ...rows]);
  });
  const rooms = [
      [0, 'kurzhanteln matte'],
      [1, 'langhantel kettlebells flachbank'],
      [2, 'hantelregal laufband wasserspender brustpresse'],
      [3, 'power_rack hantelregal latzug kabelzug matte'],
      [4, 'boxring laufband sprungbox spinning_rad wasserspender kurzhanteln langhantel'],
      [5, everything.join(' ')],
      [0, 'pflanze']
    ],
    trainings = [
      { exerciseId: 'dumbbell-curl', nameDe: 'Bizepscurl', equipment: 'KURZHANTEL' },
      { exerciseId: 'barbell-bench-press', nameDe: 'Bankdrücken', equipment: 'LANGHANTEL' },
      { exerciseId: 'treadmill', nameDe: 'Laufband', equipment: 'CARDIO' },
      { exerciseId: 'xyz', nameDe: 'Etwas anderes', equipment: 'MASCHINE' },
      null
    ];
  rooms.forEach(([level, items], n) => {
    const { a, events } = setup(n % 2 ? 'frau' : 'mann', level, items.split(' ')),
      rows = [];
    a.setTraining(trainings[n % 4]);
    for (let i = 1; i <= 15000; i++) {
      if (i % 3700 === 0) a.setTraining(trainings[(n + i / 3700) % 5 | 0] || (i > 12000 ? null : trainings[1]));
      if (i > 6000 && i < 9000) a.bob = 0.5;
      a.update(dt);
      if (i % (every * 2) === 0) rows.push(row(i, a.state));
    }
    file.values(['frei', n, n % 2 ? 'frau' : 'mann', level, items].join(' '), [events.join('|'), ...rows]);
  });
  file.write();
}
