// The run down cellar: what every open renovation job looks like. Nothing in here is drawn once all jobs are done.
// room.js asks for the parts while it builds the polygon lists, so there is no cost per frame except lamp and drop (view.js).
import { Builder, add, mul, norm, seed } from './engine.js';
import { H, B4, blob, crack, inside } from './dirt.js';
/** the jobs in a sensible order. A gym visit brings 100 coins */
export const RENOVATIONS = [
  ['muell', 'Müll raus', 'Kartons, Müllsäcke, der alte Reifen und die Spinnweben kommen weg.', 100],
  ['schimmel', 'Schimmel weg', 'Die großen Schimmel- und Wasserflecken an Wänden und Boden verschwinden.', 150],
  ['licht', 'Neues Licht', 'Statt der flackernden Glühbirne hängt eine helle Kellerlampe im Raum.', 250],
  ['rohr', 'Rohr abdichten', 'Das rostige Rohr tropft nicht mehr, Eimer und Pfütze sind weg.', 300],
  ['fenster', 'Fenster tauschen', 'Die Bretter kommen ab und das Kellerfenster ist wieder sauber.', 400],
  ['tuer', 'Neue Tür', 'Statt der verrosteten, schiefen Tür hängt eine neue im Rahmen.', 500],
  ['waende', 'Wände verputzen', 'Kein bröckelnder Putz und keine Schmierereien mehr, man sieht deine gewählte Wand.', 700],
  ['boden', 'Boden neu', 'Löcher und Risse sind weg, dein gewählter Boden liegt.', 900],
  ['clean', 'Modern umbauen', 'Schaltet den hellen, modernen Stil für dein Gym frei.', 1500]
].map(([id, nameDe, beschreibung, price]) => ({ id, nameDe, beschreibung, price }));
/** jobs that change the picture of the cellar and are still open. No list in the state = everything is done */
export const openJobs = gym =>
  Array.isArray(gym.renovated) ? RENOVATIONS.map(j => j.id).filter(id => id !== 'clean' && !gym.renovated.includes(id)) : [];
export const RENO_MATS = {
  rustpipe: ['#9A5C35', '#6B3C21', '#371E11', '#160B06'],
  carton: ['#A5875A', '#7D633E', '#4B3A23', '#1D150B'],
  bag: ['#4A5154', '#23282A', '#0E1011', '#060707'],
  bag2: ['#51697A', '#2D4250', '#152029', '#080C0F'],
  tyre: ['#4B4D49', '#292B28', '#121312', '#070807'],
  glass: ['#7FA268', '#47683C', '#22361D', '#0C130A'],
  brown: ['#A06A38', '#68421F', '#33200E', '#130B05'],
  zinc: ['#A9ADA6', '#747A74', '#3D423E', '#141614'],
  plank: ['#C29A62', '#9A7747', '#574123', '#1E150B'],
  dull: ['#F0CF7C', '#D2A350', '#8A6528', '#2A1D0A']
};
// ---- walls
/** line of a spray can or chalk through points: calls put with one flat piece per section */
const stroke = (put, p, w, c, a) => {
  for (let i = 1; i < p.length; i++) {
    const [x, y] = p[i - 1],
      [u, v] = p[i],
      l = Math.hypot(u - x, v - y) || 1,
      e = [((u - x) / l) * w * 0.4, ((v - y) / l) * w * 0.4],
      n = [((y - v) / l) * w * 0.5, ((u - x) / l) * w * 0.5];
    put(
      [
        [x - e[0] + n[0], y - e[1] + n[1]],
        [u + e[0] + n[0], v + e[1] + n[1]],
        [u + e[0] - n[0], v + e[1] - n[1]],
        [x - e[0] - n[0], y - e[1] - n[1]]
      ],
      c,
      a
    );
  }
};
const P_ = [
    [0, 1],
    [0.7, 1],
    [1, 0.78],
    [0.7, 0.5],
    [0, 0.5]
  ],
  STEM = [
    [0, 0],
    [0, 1]
  ],
  MID = [
    [0.5, 1],
    [0.5, 0]
  ],
  FONT = {
    S: [
      [
        [1, 0.86],
        [0.7, 1],
        [0.25, 1],
        [0, 0.78],
        [0.2, 0.55],
        [0.8, 0.45],
        [1, 0.22],
        [0.75, 0],
        [0.25, 0],
        [0, 0.15]
      ]
    ],
    P: [STEM, P_],
    R: [
      STEM,
      P_,
      [
        [0.35, 0.5],
        [1, 0]
      ]
    ],
    O: [
      [
        [0.5, 1],
        [0.1, 0.82],
        [0, 0.5],
        [0.1, 0.18],
        [0.5, 0],
        [0.9, 0.18],
        [1, 0.5],
        [0.9, 0.82],
        [0.45, 1]
      ]
    ],
    T: [
      [
        [0, 1],
        [1, 0.97]
      ],
      MID
    ],
    I: [MID],
    M: [
      [
        [0, 0],
        [0.06, 1],
        [0.5, 0.3],
        [0.94, 1],
        [1, 0]
      ]
    ],
    D: [
      STEM,
      [
        [0, 1],
        [0.6, 0.92],
        [1, 0.5],
        [0.6, 0.06],
        [0, 0]
      ]
    ]
  };
/** crumbling plaster over bricks. q = polygon on the wall, qq = one path with holes */
export function ruinWall(q, qq, n, right, door) {
  const r = seed(right ? 1207 : 853),
    tx = Math.max(2.25, n * 0.46),
    taboo = right
      ? [[tx - 0.15, 1.2, tx + 2.5, 2.25]]
      : [
          [0.4, 1.75, 1.95, 2.65],
          [0.85, 1.0, 1.45, 1.6],
          [door.y0 - 0.2, -1, door.y1 + 0.2, 2.35]
        ],
    holes = [];
  for (let i = 0; i < 260 && holes.length < n * (right ? 1.7 : 1.4); i++) {
    const rx = 0.2 + r() * 0.62,
      rz = 0.16 + r() * 0.4,
      u = r() * n,
      z = r() < 0.5 ? r() * 0.4 : 0.6 + r() * 2.4,
      b = [u - rx * 1.2, z - rz * 1.2, u + rx * 1.2, z + rz * 1.2];
    if ([...taboo, ...holes.map(h => h.b)].some(t => b[0] < t[2] + 0.05 && t[0] < b[2] + 0.05 && b[1] < t[3] + 0.05 && t[1] < b[3] + 0.05))
      continue;
    holes.push({ u, z, rx, rz, b, p: blob(r, u, z, rx, rz, 15, 0.3) });
  }
  q(B4(0, 0, n, H), '#1B1713');
  const bh = 0.155,
    bl = 0.42,
    T = ['#7A513C', '#865C45', '#6A4532', '#91684F', '#5B3B2B'];
  for (const h of holes)
    for (let j = Math.floor(h.b[1] / bh); j * bh < h.b[3]; j++)
      for (let i = Math.floor(h.b[0] / bl) - 1; i * bl < h.b[2]; i++) {
        const x = i * bl + ((j & 1) * bl) / 2 + 0.01,
          z = j * bh + 0.01,
          c = T[Math.floor(r() * 5)];
        if (r() < 0.07) continue;
        q(B4(x, z, x + bl - 0.02, z + bh - 0.02), c);
        q(B4(x, z + bh - 0.04, x + bl - 0.02, z + bh - 0.02), '#A98468', 0.35);
        if (r() < 0.3) q(blob(r, x + r() * bl, z + 0.06, 0.07, 0.04, 6), '#2B1C14', 0.6);
      }
  const plaster = (c, a, grow, dz = 0) =>
    qq(
      [
        B4(0, 0, n, H),
        ...holes.map(h =>
          h.p
            .map(([x, y]) => {
              const l = Math.hypot(x - h.u, y - h.z) || 1;
              return [x + ((x - h.u) / l) * grow, y + ((y - h.z) / l) * grow + dz];
            })
            .reverse()
        )
      ],
      c,
      a
    );
  plaster('#080604', 0.6, 0, -0.06);
  plaster(right ? '#A59A80' : '#ADA68F', 1, 0);
  plaster(right ? '#6C634E' : '#767260', 1, 0.028);
  for (let i = 0; i < n * 2.4; i++)
    q(blob(r, r() * n, r() * H, 0.2 + r() * 0.6, 0.15 + r() * 0.5, 11), r() < 0.6 ? '#3C3526' : '#948B72', 0.1 + r() * 0.12);
  const cr = [];
  for (const h of holes)
    for (let i = 0; i < 2; i++) {
      const a = r() * 6.28;
      crack(r, h.u + Math.cos(a) * h.rx * 0.9, h.z + Math.sin(a) * h.rz * 0.9, a, 0.35 + r() * 0.8, 0.034, cr);
    }
  for (let i = 0; i < n / 1.7; i++) crack(r, 0.5 + i * 1.7 + r(), 2.95 - r(), -1.9 + r() * 0.8, 1.1 + r(), 0.036, cr);
  for (const p of cr) q(p, '#15120C', 0.9);
  // scribbles
  const pen = (p, w, c, a) => stroke(q, p, w, c, a),
    say = (t, x, z, h, w, gap, c, lw) =>
      [...t].forEach((k, i) => {
        const u = x + i * gap,
          v = z + (i % 2) * 0.03;
        for (const l of FONT[k] || [])
          pen(
            l.map(([a, b]) => [u + a * w + (r() - 0.5) * 0.015, v + b * h + (r() - 0.5) * 0.015]),
            lw,
            c
          );
        if (FONT[k] && r() < 0.6)
          pen(
            [
              [u + w * 0.5, v + h * 0.1],
              [u + w * 0.5, v - 0.08 - r() * 0.2]
            ],
            0.02,
            c,
            0.8
          );
      });
  if (right) {
    say('SPORT IST', tx, 1.8, 0.34, 0.19, 0.265, '#A5402F', 0.05);
    say('MORD', tx + 0.35, 1.15, 0.48, 0.32, 0.46, '#A5402F', 0.066);
  } else {
    const chalk = '#C9C6B2',
      paint = '#3E5560',
      f = [1.15, 1.32],
      arc = (R, a, b, m, z = 0) =>
        Array.from({ length: m + 1 }, (_, i) => [
          f[0] + R * Math.cos(a + ((b - a) * i) / m),
          f[1] + z + R * Math.sin(a + ((b - a) * i) / m)
        ]);
    for (const u of [0, 0.42].map(k => Math.min(door.y0 - 0.25, 2.8) - k)) {
      for (let i = 0; i < 4; i++)
        pen(
          [
            [u - i * 0.075, 1.3 + r() * 0.03],
            [u - i * 0.075 + 0.02, 1.58]
          ],
          0.02,
          chalk,
          0.75
        );
      pen(
        [
          [u + 0.05, 1.36],
          [u - 0.28, 1.53]
        ],
        0.02,
        chalk,
        0.75
      );
    }
    pen(arc(0.25, 0.3, 6.45, 18), 0.042, paint);
    pen(arc(0.11, 0.4, 2.75, 6, -0.16), 0.036, paint);
    for (const e of [-0.085, 0.085])
      pen(
        [
          [f[0] + e, f[1] + 0.02],
          [f[0] + e, f[1] + 0.12]
        ],
        0.036,
        paint
      );
  }
  q([[0, 0], [n, 0], ...Array.from({ length: 12 }, (_, i) => [n * (1 - i / 11), 0.18 + r() * 0.3])], '#14110B', 0.35);
}
// ---- floor
/** chip of plaster or concrete: dark below, light on top */
const chip = (P, r, x, y, s, c = '#9A937D') => {
  const b = blob(r, x, y, s, s * 0.75, 6, 0.4);
  P(
    b.map(p => [p[0] + s * 0.28, p[1] + s * 0.28]),
    '#12100B',
    0.75
  );
  P(b, c);
};
export function plasterCrumbs(P, X, Y, door) {
  const r = seed(77);
  for (let i = 0; i < (X + Y) * 5; i++) {
    const v = r() < 0.5,
      u = r() * (v ? X : Y),
      d = 0.05 + r() * r() * 0.42;
    if (!v && u > door.y0 - 0.1 && u < door.y1 + 0.1) continue;
    chip(P, r, v ? u : d, v ? d : u, 0.018 + r() * 0.045, r() < 0.2 ? '#7E5642' : '#A19A84');
  }
}
export function ruinFloor(P, X, Y, door) {
  const r = seed(641);
  P(B4(0, 0, X, Y), '#625C4C');
  for (let i = 0; i < X * Y * 0.9; i++)
    P(blob(r, r() * X, r() * Y, 0.3 + r() * 0.8, 0.25 + r() * 0.7, 13), r() < 0.6 ? '#38332A' : '#867E69', 0.16 + r() * 0.16);
  for (let i = 0; i < X * Y * 6; i++) {
    const x = r() * X,
      y = r() * Y,
      s = 0.012 + r() * 0.03;
    P(
      [
        [x, y],
        [x + s, y + s * 0.3],
        [x + s * 0.6, y + s]
      ],
      r() < 0.5 ? '#2A261D' : '#A0987F',
      0.7
    );
  }
  for (let i = 0; i < X * Y * 0.14; i++) {
    const x = r() * X,
      y = r() * Y,
      s = 0.25 + r() * 0.4;
    P(blob(r, x, y, s, s * 0.8, 14), '#15130E', 0.4);
    P(blob(r, x, y, s * 0.6, s * 0.5, 12), '#0C0B08', 0.4);
  }
  const cr = [],
    L = [];
  for (let i = 0; i < X * Y * 0.36; i++) crack(r, r() * X, r() * Y, r() * 6.28, 1.0 + r() * 1.5, 0.05, cr);
  for (const p of cr) {
    P(
      p.map(([x, y]) => [x + 0.016, y + 0.016]),
      '#9C947C',
      0.45
    );
    P(p, '#14110B', 0.95);
  }
  // missing pieces: bright broken edge, inner side towards the viewer, earth and gravel at the bottom
  for (let i = 0; i < 300 && L.length < X * Y * 0.15; i++) {
    const s = 0.2 + r() * 0.34,
      x = 0.5 + r() * (X - 1),
      y = 0.5 + r() * (Y - 1),
      near = (a, b, d) => Math.hypot(x - a, y - b) < d;
    if (near(0.5, door.y, 1) || near(X * 0.5, Y * 0.66, 0.9) || L.some(h => near(h[0], h[1], h[2] + s + 0.5))) continue;
    L.push([x, y, s]);
    const b = blob(r, x, y, s, s * 0.8, 13, 0.32),
      at = (k, d) => b.map(p => [x + (p[0] - x) * k + d, y + (p[1] - y) * k + d]);
    P(at(1.12, 0), '#A79F87');
    P(at(1, 0), '#3A3225');
    P(at(0.84, 0.05), '#1C1710');
    for (let j = 0; j < 9; j++) {
      const a = r() * 6.28,
        d = Math.sqrt(r()) * s * 0.55,
        g = 0.02 + r() * 0.04;
      P(blob(r, x + 0.05 + Math.cos(a) * d, y + 0.05 + Math.sin(a) * d * 0.8, g, g * 0.8, 6), r() < 0.5 ? '#57503F' : '#3B3427');
    }
    if (s > 0.36)
      for (const o of [-0.09, 0.07])
        P(
          [
            [x - s * 0.6, y + o],
            [x + s * 0.62, y + o + 0.03],
            [x + s * 0.62, y + o + 0.055],
            [x - s * 0.6, y + o + 0.025]
          ],
          '#7A4526'
        );
    for (let j = 0; j < 7; j++) {
      const a = r() * 6.28,
        d = s * (1.15 + r() * 0.7);
      chip(P, r, x + Math.cos(a) * d, y + Math.sin(a) * d * 0.8, 0.025 + r() * 0.05);
    }
  }
}
/** broken front edges of the floor slab. PB takes points of the room */
export function ruinEdge(PB, X, Y) {
  const r = seed(415);
  for (const [f, g, n] of [
    [(u, z) => [X, u, z], (u, d) => [X - d, u, 0], Y],
    [(u, z) => [u, Y, z], (u, d) => [u, Y - d, 0], X]
  ])
    for (let u = 0.4 + r() * 0.5; u < n - 0.6; u += 1 + r() * 1.4) {
      const w = 0.2 + r() * 0.35,
        d = 0.08 + r() * 0.12,
        z = 0.12 + r() * 0.16;
      PB([g(u, 0), g(u + w * 0.2, d * 0.8), g(u + w * 0.6, d), g(u + w, 0)], '#2B261B');
      PB([f(u, 0), f(u + w * 0.15, -z * 0.7), f(u + w * 0.55, -z), f(u + w * 0.9, -z * 0.5), f(u + w, 0)], '#14110B');
      PB([f(u + w * 0.15, -z * 0.7), f(u + w * 0.55, -z), f(u + w * 0.9, -z * 0.5), f(u + w * 0.55, -z - 0.03)], '#7E7763');
    }
}
// ---- mould and water
const FUZZ = ['#2C3C1C', '#435829', '#5D7437', '#0F140A', '#374A22'];
function bloom(q, r, x, y, R, flat = 1) {
  q(blob(r, x, y, R * 1.05, R * flat, 15, 0.35), '#10150B', 0.42);
  q(blob(r, x, y, R * 0.7, R * 0.68 * flat, 13, 0.35), '#0C1008', 0.5);
  for (let i = 0; i < 40 + R * 130; i++) {
    const a = r() * 6.2832,
      d = Math.sqrt(r()) * 1.18,
      s = (0.02 + r() * 0.05) * (1.3 - d * 0.6);
    q(
      blob(r, x + Math.cos(a) * d * R, y + Math.sin(a) * d * R * flat, s, s * 0.8, 6, 0.4),
      d > 0.72 && r() < 0.4 ? '#8A9A63' : FUZZ[Math.floor(r() * 5)],
      0.62 + r() * 0.3
    );
  }
}
/** water that came through from above: tide lines and runs */
function leak(q, r, x, z, rx, rz) {
  const a = blob(r, x, z, rx, rz, 15, 0.25),
    s = k => a.map(p => [x + (p[0] - x) * k, z + (p[1] - z) * k + (k < 1 ? 0.03 : 0)]);
  q(s(1), '#2B1F10', 0.55);
  q(s(0.93), '#7A6B4C', 0.4);
  q(s(0.8), '#2B1F10', 0.3);
  q(s(0.74), '#5E523A', 0.4);
  for (let i = 0; i < 4; i++) {
    const u = x + (r() - 0.5) * rx * 1.3,
      l = 0.4 + r() * 0.7,
      w = 0.025 + r() * 0.03;
    q(
      [
        [u - w, z - rz * 0.4],
        [u + w, z - rz * 0.4],
        [u + w * 0.4, z - rz * 0.4 - l * 0.8],
        [u, z - rz * 0.4 - l],
        [u - w * 0.5, z - rz * 0.4 - l * 0.7]
      ],
      '#1E170C',
      0.45
    );
  }
}
export function wallMould(q, n, right, door) {
  const r = seed(right ? 2203 : 1709);
  if (right) {
    leak(q, r, n * 0.3, 2.65, 0.62, 0.6);
    leak(q, r, n * 0.86, 2.75, 0.55, 0.55);
    for (const [x, z, R] of [
      [0.3, 0.8, 0.72],
      [n * 0.45, 0.25, 0.55],
      [n * 0.63, 2.85, 0.5],
      [n - 0.25, 0.6, 0.6],
      ...(n > 6 ? [[n * 0.24, 1.7, 0.45]] : []),
      ...(n > 8 ? [[n * 0.72, 0.5, 0.6]] : [])
    ])
      bloom(q, r, x, z, R);
  } else {
    leak(q, r, door.y0 - 0.75, 2.6, 0.55, 0.6);
    for (const [x, z, R] of [
      [0.25, 2.1, 0.62],
      [1.75, 0.35, 0.6],
      [door.y0 - 0.45, 0.75, 0.38],
      [n - 0.2, 2.5, 0.55],
      ...(n > 6 ? [[n * 0.42, 2.0, 0.5]] : []),
      ...(n > 8 ? [[n * 0.55, 0.4, 0.6]] : [])
    ])
      bloom(q, r, x, z, R);
  }
}
export function floorMould(P, X, Y, door) {
  const r = seed(3307);
  for (const [x, y, R] of [
    [0.55, 0.55, 0.95],
    [X * 0.52, 0.2, 0.5],
    [X - 0.35, 0.3, 0.55],
    [0.25, door.y0 - 0.8, 0.42],
    [0.3, Y - 0.35, 0.45],
    ...(X > 6 ? [[X * 0.74, 0.2, 0.45]] : [])
  ]) {
    P(blob(r, x + 0.1, y + 0.1, R * 1.35, R * 1.2, 15), '#0B0E08', 0.3);
    bloom(P, r, x, y, R, 0.85);
  }
}
// ---- things of the walls: w = Builder, P = polygon into the list
export function rustRuns(P, Y, door) {
  const r = seed(58);
  for (let y = 2.1; y < Y - 0.4; y += 2.2)
    for (let i = 0; i < 3; i++) {
      const u = y + (r() - 0.5) * 0.3,
        w = 0.02 + r() * 0.03,
        l = 0.5 + r() * 0.9,
        z = u > door.y0 - 0.15 && u < door.y1 + 0.15 ? Math.min(l, 0.45) : l;
      P(
        [
          [u - w, 2.72],
          [u + w, 2.72],
          [u + w * 0.5, 2.72 - z * 0.8],
          [u, 2.72 - z],
          [u - w * 0.6, 2.72 - z * 0.7]
        ].map(([a, b]) => [0.002, a, b]),
        '#6E3A1C',
        0.6
      );
    }
}
export function boardedWindow(w, P, v0, v1, z0, z1) {
  const r = seed(219),
    W = (p, c, a) => {
      const q = inside(p, v0, v1, z0, z1);
      if (q)
        P(
          q.map(([y, z]) => [0.002, y, z]),
          c,
          a
        );
    };
  W(B4(v0, z0, v1, z1), '#2E2C20');
  for (let i = 0; i < 9; i++)
    W(blob(r, v0 + r() * 0.9, z0 + r() * 0.4, 0.14 + r() * 0.16, 0.08 + r() * 0.1, 10), r() < 0.5 ? '#57523A' : '#17160F', 0.5);
  W(blob(r, 1.05, 2.25, 0.12, 0.1, 8, 0.6), '#050605');
  for (let i = 0; i < 9; i++) {
    const a = i * 0.698,
      l = 0.2 + r() * 0.25;
    stroke(
      W,
      [
        [1.05 + Math.cos(a) * 0.08, 2.25 + Math.sin(a) * 0.07],
        [1.05 + Math.cos(a + 0.2) * l, 2.25 + Math.sin(a + 0.2) * l]
      ],
      0.014,
      '#B4B49C',
      0.7
    );
  }
  for (const [a, b, h] of [
    [[0.5, 2.12], [1.86, 2.06], 0.15],
    [[0.56, 2.27], [1.8, 2.42], 0.13],
    [[0.52, 2.5], [1.62, 2.1], 0.12]
  ]) {
    const x = h === 0.15 ? 0.045 : h === 0.13 ? 0.075 : 0.105,
      s = Object.assign(w.tube([x, ...a], [x, ...b], 0.028, 'plank', h), { dim: 1.2 }),
      d = norm([0, b[0] - a[0], b[1] - a[1]]),
      up = [0, -d[2], d[1]],
      l = Math.hypot(b[0] - a[0], b[1] - a[1]),
      at = (t, u) => add(add([x + 0.0155, ...a], mul(d, t)), mul(up, u)),
      D = (t0, t1, u, k, c, al) => w.decal(s, [at(t0, u), at(t1, u + 0.004), at(t1, u + k), at(t0, u + k)], [1, 0, 0], c, al);
    for (let i = 0; i < 5; i++) D(r() * l * 0.5, l * (0.5 + r() * 0.45), (r() - 0.5) * h * 0.7, 0.008, 'plank:2', 0.7);
    for (const t of [0.07, l - 0.09]) for (const u of [-0.25, 0.2]) D(t, t + 0.024, u * h, 0.024, '#0B0A08');
  }
}
// ---- light: a bare bulb. ops = always, glow = drawn with the brightness of the moment
export function bareBulb(sc, L) {
  const [x, y] = L.c,
    z = L.p[2] - 0.5,
    b = new Builder(),
    g = new Builder(),
    ops = [],
    glow = [],
    cs = sc.p([x, y, z - 0.08]),
    k = sc.k;
  b.rod([x, y, z + 0.1], [x, y, z + 9], 0.012, 'cable', 0.012, 6);
  b.rod([x, y, z + 0.0], [x, y, z + 0.13], 0.045, 'shade', 0.03, 12);
  b.rod([x, y, z - 0.08], [x, y, z], 0.075, 'dull', 0.035, 14);
  b.rod([x, y, z - 0.15], [x, y, z - 0.08], 0.04, 'dull', 0.075, 14);
  sc.solids(
    b.s.map(s => (s.mat === 'dull' ? { ...s, dim: 0.5 } : s)),
    ops
  );
  for (let i = 0; i < 7; i++) {
    const R = 0.86 - i * 0.115;
    glow.push({
      p: Array.from({ length: 26 }, (_, j) => [cs[0] + R * k * Math.cos(j * 0.2417), cs[1] + R * k * 0.95 * Math.sin(j * 0.2417)]),
      c: '#E8B55A',
      a: 0.03 + i * 0.006
    });
  }
  g.rod([x, y, z - 0.08], [x, y, z], 0.075, 'dull', 0.035, 14);
  g.rod([x, y, z - 0.15], [x, y, z - 0.08], 0.04, 'dull', 0.075, 14);
  sc.solids(g.s, glow);
  return { ops, glow };
}
/** brightness of the old bulb at a time in seconds: 1 = normal. Two soft dips every few seconds, never a strobe */
export const FLICKER = 1.1;
export function flicker(t) {
  const n = Math.floor(t / 6.5),
    a = ((n * 73) % 41) / 10, // start inside the window, 0 to 4 s
    u = t - n * 6.5 - a;
  if (u < 0) return { v: 1, wait: -u };
  if (u >= FLICKER) return { v: 1, wait: (n + 1) * 6.5 + (((n + 1) * 73) % 41) / 10 - t };
  const dip = (m, w, d) => d * Math.max(0, 1 - ((u - m) / w) ** 2);
  return { v: 1 - dip(0.16, 0.12, 0.55) - dip(0.62, 0.2, 0.8), wait: 0 };
}
/** the falling drop in seconds: it grows, falls, makes rings in the bucket, then nothing until the next one */
export const DROP = { every: 3.2, grow: 0.7, fall: 0.62, ring: 0.45 };
// ---- door: rusty, dented, hangs on one hinge
export const DOOR_TILT = (2.4 * Math.PI) / 180;
export function oldDoor() {
  const o = new Builder(),
    r = seed(911),
    d = o.box(0.0, 0.03, 0.05, 0.045, 0.87, 1.98, 'rust'),
    D = (p, c, a) => {
      const q = inside(p, 0.03, 0.87, 0.05, 1.98);
      if (q)
        o.decal(
          d,
          q.map(([y, z]) => [0.046, y, z]),
          [1, 0, 0],
          c,
          a
        );
    };
  // rest of the old paint, then rust eating through it
  for (const [y, z, a, b] of [
    [0.42, 1.55, 0.36, 0.34],
    [0.5, 0.85, 0.34, 0.36],
    [0.3, 1.1, 0.2, 0.3],
    [0.62, 0.35, 0.2, 0.18]
  ])
    D(blob(r, y, z, a, b, 14, 0.4), 'door:1');
  for (let i = 0; i < 16; i++)
    D(
      blob(r, 0.05 + r() * 0.8, 0.1 + r() * 1.85, 0.03 + r() * 0.12, 0.03 + r() * 0.12, 9, 0.5),
      ['rust:0', 'rust:1', 'rust:2'][i % 3],
      0.85
    );
  D(B4(0.03, 0.05, 0.87, 0.2), 'rust:2', 0.8);
  for (const [y, z, s] of [
    [0.33, 0.62, 0.15],
    [0.62, 1.32, 0.11],
    [0.24, 1.66, 0.09]
  ]) {
    D(blob(r, y, z, s, s, 11, 0.15), '#120A06', 0.55);
    D(blob(r, y - s * 0.12, z - s * 0.22, s * 0.8, s * 0.72, 11, 0.15), 'door:0', 0.55);
    D(blob(r, y, z + s * 0.1, s * 0.55, s * 0.5, 9, 0.15), 'rust:2', 0.6);
  }
  for (let i = 0; i < 5; i++) {
    const y = 0.1 + r() * 0.7,
      z = 0.5 + r() * 1.3,
      l = 0.2 + r() * 0.35;
    D(
      [
        [y - 0.014, z],
        [y + 0.014, z],
        [y + 0.005, z - l],
        [y - 0.005, z - l]
      ],
      'rust:0',
      0.8
    );
  }
  o.box(0.046, 0.74, 0.92, 0.08, 0.78, 1.08, 'rust');
  return o.s;
}
// ---- things that lie around. Every piece has a box on the floor; when an item stands there it is left out
export function decorOf(sc, X, Y, door, jobs) {
  const out = [],
    r = seed(1313),
    piece = (kind, box, build, under) => {
      const b = new Builder(),
        ops = [];
      build(b);
      if (under)
        under((p, c, a) =>
          ops.push(
            sc.poly(
              p.map(([x, y]) => [Math.max(0, x), Math.max(0, y), 0]),
              c,
              a
            )
          )
        );
      const s = sc.shadow(b.s, { a: 0.4, box: [0, X, 0, Y] });
      if (s) ops.push(s);
      sc.solids(b.s, ops);
      return out[out.push({ kind, box, ops }) - 1];
    };
  if (jobs.has('rohr'))
    for (let y = 2.1; y < Y - 0.4; y += 2.2) {
      if (y > door.y0 - 0.45 && y < door.y1 + 0.45) continue;
      const c = [0.23, y, 0];
      piece(
        'rohr',
        [0, y - 0.2, 0.42, y + 0.2],
        b => {
          const k = b.rod(c, [c[0], c[1], 0.3], 0.13, 'zinc', 0.175, 20);
          b.caps(k, [
            [0.155, '#16181A'],
            [0.15, 'water:1']
          ]);
          b.rod([c[0], c[1], 0.2], [c[0], c[1], 0.225], 0.166, 'zinc', 0.168, 20);
        },
        P => {
          P(blob(r, 0.42, y + 0.08, 0.5, 0.72, 16, 0.3), '#0B1012', 0.45);
          P(blob(r, 0.44, y + 0.1, 0.38, 0.55, 16, 0.3), '#1E2C2E', 0.75);
          P(blob(r, 0.55, y + 0.28, 0.12, 0.2, 10, 0.3), '#7E9A98', 0.4);
          P(blob(r, 0.6, y - 0.14, 0.06, 0.12, 9, 0.3), '#A9C0BC', 0.4);
        }
      ).drop = [0.14, y];
    }
  if (!jobs.has('muell')) return out;
  // right wall: u = x, left wall: u = y; v = distance from the wall
  const L = [
    ['carton', 0, 1.25],
    ['bags', 1, 1.2],
    ['tyre', 0, X - 1.15],
    ['small', 1, Y - 0.42]
  ];
  for (let u = 2.6, i = 0; u < X - 1.9; u += 1.75, i++) L.push([['bottles', 'bags', 'carton', 'small'][i % 4], 0, u]);
  for (let u = 3.2, i = 0; u < door.y0 - 0.7; u += 2.2, i++) L.push([['tyre', 'carton', 'bottles'][i % 3], 1, u]);
  for (const [k, left, u] of L) {
    const at = (a, v, z) => (left ? [v, u + a, z] : [u + a, v, z]),
      area = w => (left ? [0, u - w, 0.8, u + w] : [u - w, 0, u + w, 0.8]);
    piece(
      'muell',
      area(k === 'carton' ? 0.62 : 0.46),
      b => TRASH[k](b, at, r, left),
      P => {
        for (let i = 0; i < 4; i++) {
          const [x, y] = at((r() - 0.5) * 1.1, 0.5 + r() * 0.4, 0),
            a = r() * 3,
            s = 0.05 + r() * 0.05;
          P(
            [0, 1, 2, 3].map(j => [x + Math.cos(a + j * 1.57) * s, y + Math.sin(a + j * 1.57) * s * 0.8]),
            i % 2 ? '#A7A490' : '#8C7A55',
            0.75
          );
        }
      }
    );
  }
  return out;
}
/** cardboard box turned by an angle, with tape and a wet foot */
function carton(b, [x, y, z], [w, d, h], ang, open = false) {
  const c = Math.cos(ang),
    s = Math.sin(ang),
    p = (u, v, q) => [x + u * c - v * s, y + u * s + v * c, z + q],
    ring = q => [p(-w / 2, -d / 2, q), p(w / 2, -d / 2, q), p(w / 2, d / 2, q), p(-w / 2, d / 2, q)],
    dx = [c, s, 0],
    dy = [-s, c, 0],
    k = b.loft([ring(0), ring(h)], 'carton', { dirs: [dx, dy, [0, 0, 1]] }),
    F = [
      [dx, v => q => p(w / 2 + 0.001, v, q), d],
      [dy, v => q => p(v, d / 2 + 0.001, q), w]
    ];
  for (const [n, f, l] of F) {
    b.decal(k, [f(-0.03)(h), f(0.03)(h), f(0.03)(h * 0.72), f(-0.03)(h * 0.72)], n, '#B9A67E', 0.7);
    b.decal(
      k,
      [f(-l / 2)(0), f(l / 2)(0), f(l / 2)(h * 0.18), f(l * 0.1)(h * 0.3), f(-l * 0.2)(h * 0.16), f(-l / 2)(h * 0.26)],
      n,
      '#2B2011',
      0.5
    );
  }
  if (!open) {
    b.decal(
      k,
      [p(-w / 2, -0.03, h + 0.001), p(w / 2, -0.03, h + 0.001), p(w / 2, 0.03, h + 0.001), p(-w / 2, 0.03, h + 0.001)],
      [0, 0, 1],
      '#B9A67E',
      0.8
    );
    return;
  }
  b.decal(
    k,
    ring(h + 0.001).map((q, i) => add(q, mul(add(dx, dy), [0.012, 0, -0.012, 0][i]))),
    [0, 0, 1],
    '#1A130A'
  );
  b.leaf(
    [p(w / 2, -d / 2, h), p(w / 2, d / 2, h), p(w / 2 + 0.16, d / 2 - 0.02, h - 0.07), p(w / 2 + 0.16, -d / 2 + 0.02, h - 0.07)],
    'carton'
  );
  b.leaf(
    [p(-w / 2, d / 2, h), p(w / 2, d / 2, h), p(w / 2 - 0.02, d / 2 + 0.13, h - 0.1), p(-w / 2 + 0.02, d / 2 + 0.13, h - 0.1)],
    'carton'
  );
}
function bag(b, [x, y], s, mat, r) {
  const n = 12,
    j = Array.from({ length: n }, () => 0.93 + r() * 0.12),
    ring = (R, z) =>
      Array.from({ length: n }, (_, i) => [x + Math.cos(i * 0.5236) * R * s * j[i], y + Math.sin(i * 0.5236) * R * s * j[i], z * s]);
  const k = b.loft([ring(0.26, 0), ring(0.33, 0.1), ring(0.33, 0.24), ring(0.25, 0.4), ring(0.09, 0.52)], mat, { smooth: true });
  b.rod([x, y, 0.52 * s], [x + 0.02, y, 0.64 * s], 0.035 * s, mat, 0.085 * s, 8);
  for (const [a, h] of [
    [0.55, 0.3],
    [1.1, 0.34],
    [0.1, 0.2]
  ]) {
    const e = [Math.cos(a), Math.sin(a), 0],
      t = [-e[1], e[0], 0],
      q = (u, v) => add(add([x, y, (h + v) * s], mul(e, 0.335 * s - Math.max(0, h + v - 0.24) * 0.5 * s)), mul(t, u * s));
    b.decal(k, [q(-0.03, -0.09), q(0.01, 0.0), q(0.0, 0.09), q(-0.045, 0.02)], norm(add(e, [0, 0, 0.3])), mat + ':0', 0.8);
  }
}
function bottle(b, p, mat, lie = null) {
  const d = lie || [0, 0, 1],
    q = t => add(p, mul(d, t));
  b.rod(q(0), q(0.2), 0.052, mat, 0.052, 12);
  b.rod(q(0.2), q(0.25), 0.052, mat, 0.02, 12);
  b.rod(q(0.25), q(0.33), 0.02, mat, 0.02, 10);
}
const TRASH = {
  carton(b, at, r, left) {
    const a = left ? 1.57 : 0;
    carton(b, at(-0.18, 0.34, 0), [0.6, 0.46, 0.44], a + 0.1);
    carton(b, at(-0.2, 0.33, 0.44), [0.42, 0.36, 0.3], a - 0.22);
    carton(b, at(0.4, 0.42, 0), [0.36, 0.34, 0.28], a - 0.35, true);
  },
  bags(b, at, r) {
    bag(b, at(-0.14, 0.36, 0), 1, 'bag', r);
    bag(b, at(0.36, 0.42, 0), 0.72, 'bag2', r);
  },
  tyre(b, at, r, left) {
    const d = norm(left ? [0.92, 0.12, 0.36] : [0.12, 0.92, 0.36]),
      c = at(0, 0.28, 0.36),
      s = b.rod(add(c, mul(d, -0.1)), add(c, mul(d, 0.1)), 0.37, 'tyre', 0.37, 24);
    b.caps(
      s,
      [
        [0.35, 'tyre:0'],
        [0.325, 'tyre:1'],
        [0.25, 'tyre:2'],
        [0.215, '#060705']
      ],
      24
    );
    bottle(b, at(0.42, 0.3, 0), 'glass');
  },
  bottles(b, at, r, left) {
    bottle(b, at(-0.24, 0.24, 0), 'glass');
    bottle(b, at(-0.08, 0.3, 0), 'brown');
    bottle(b, at(0.1, 0.22, 0), 'glass');
    bottle(b, at(0.05, 0.56, 0.052), 'brown', left ? norm([0.4, 0.9, 0]) : norm([0.9, 0.4, 0]));
  },
  small(b, at, r, left) {
    carton(b, at(0.1, 0.3, 0), [0.36, 0.32, 0.26], left ? 1.75 : 0.2, true);
    bottle(b, at(-0.2, 0.2, 0), 'brown');
    bottle(b, at(0.04, 0.62, 0), 'glass');
  }
};
/** cobwebs in the upper corners, thin lines in the picture plane */
export function webs(sc, o, X, Y) {
  const line = (a, b, w, al) => {
      const p = sc.p(a),
        q = sc.p(b),
        l = Math.hypot(q[0] - p[0], q[1] - p[1]) || 1,
        n = [((p[1] - q[1]) / l) * w, ((q[0] - p[0]) / l) * w];
      o.push({
        p: [
          [p[0] + n[0], p[1] + n[1]],
          [q[0] + n[0], q[1] + n[1]],
          [q[0] - n[0], q[1] - n[1]],
          [p[0] - n[0], p[1] - n[1]]
        ],
        c: '#C9CBB8',
        a: al
      });
    },
    web = (c, S) => {
      const at = (i, t) => add(c, mul(add(S[i], mul(c, -1)), t));
      S.forEach((e, i) => {
        line(c, e, 0.45, 0.5);
        for (const t of [0.3, 0.5, 0.7, 0.9])
          if (i) {
            const a = at(i - 1, t),
              b = at(i, t),
              m = add(c, mul(add(mul(add(a, b), 0.5), mul(c, -1)), 0.9));
            line(a, m, 0.38, 0.42);
            line(m, b, 0.38, 0.42);
          }
      });
    };
  web(
    [0.02, 0.02, H],
    [
      [0, 1.15, H - 0.03],
      [0, 0.85, 2.62],
      [0, 0.42, 2.3],
      [0.1, 0.1, 2.0],
      [0.42, 0, 2.3],
      [0.85, 0, 2.62],
      [1.15, 0, H - 0.03]
    ]
  );
  web(
    [0.01, Y - 0.02, H],
    [
      [0, Y - 0.95, H - 0.02],
      [0, Y - 0.72, 2.6],
      [0, Y - 0.35, 2.32],
      [0, Y - 0.02, 2.2]
    ]
  );
  web(
    [X - 0.02, 0.01, H],
    [
      [X - 0.95, 0, H - 0.02],
      [X - 0.72, 0, 2.6],
      [X - 0.35, 0, 2.32],
      [X - 0.02, 0, 2.2]
    ]
  );
  const s = [X * 0.52, 0.05, 0];
  line([s[0], s[1], H], [s[0], s[1], 2.65], 0.35, 0.5);
  const e = sc.p([s[0], s[1], 2.62]);
  for (let i = 0; i < 4; i++)
    for (const g of [-1, 1])
      o.push({
        p: [
          [e[0], e[1] - 0.5],
          [e[0] + g * 3.4, e[1] - 3 + i * 2],
          [e[0] + g * 3.8, e[1] - 2.4 + i * 2],
          [e[0], e[1] + 0.5]
        ],
        c: '#0B0C0A'
      });
  o.push({ p: Array.from({ length: 9 }, (_, i) => [e[0] + 1.7 * Math.cos(i * 0.7), e[1] + 2.1 * Math.sin(i * 0.7)]), c: '#0B0C0A' });
}
/** where dust rises when a job gets done: [x, y, z, size] in the room */
export function dustOf(id, [X, Y], door, lamp, decor) {
  const r = seed(id.length * 97 + 5),
    o = [],
    put = (n, f, s = 0.42) => {
      for (let i = 0; i < n; i++) o.push([...f(r(), r()), s * (0.6 + r() * 0.8)]);
    };
  if (id === 'muell')
    for (const d of decor) put(5, (a, b) => [d.box[0] + a * (d.box[2] - d.box[0]), d.box[1] + b * (d.box[3] - d.box[1]), 0.15]);
  if (id === 'schimmel' || id === 'waende') {
    put(X * 2.2, (a, b) => [a * X, 0.1, 0.1 + b * b * 2.6], 0.5);
    put(Y * 2.2, (a, b) => [0.1, a * Y, 0.1 + b * b * 2.6], 0.5);
  }
  if (id === 'rohr') {
    put(Y * 2, a => [0.15, a * Y, 2.75], 0.3);
    put(6, (a, b) => [0.2 + a * 0.4, 1.8 + b * 0.7, 0.1]);
  }
  if (id === 'licht') put(7, (a, b) => [lamp.c[0] + a - 0.5, lamp.c[1] + b - 0.5, lamp.p[2] - 0.6], 0.3);
  if (id === 'boden') put(X * Y * 0.8, (a, b) => [a * X, b * Y, 0.05], 0.6);
  if (id === 'fenster') put(12, (a, b) => [0.1, 0.6 + a * 1.2, 1.95 + b * 0.5], 0.34);
  if (id === 'tuer') put(14, (a, b) => [0.15, door.y0 + a * 0.9, b * 2], 0.36);
  return o;
}
