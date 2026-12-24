// Exercises are data. Units: tiles and degrees, [forward, side, up]; sides are mirrored. One key = [phase 0..1, what changes].
// pel hips · lean direction of the torso · bend extra rounding · head · foot/hand targets or arm [flex, abduct, elbow] · z0 support height
// item = place it happens at (null = free on the floor), pos/yaw = in the space of the item, free ones: yaw seen from the camera (45 = towards the viewer)
// at = [x, y, yaw] where the figure stands before it starts, mid = poses that pull the way from standing to the first pose
import { norm, sub } from './engine.js';
import { PRESS, SLED, BIKE, ROW, BOX, RACK, BENCH, CABLE, RING } from './objects.js';
const STAND = { pel: [0, 0.965], foot: [0, 0.17, 0] },
  RAD = Math.PI / 180;
const grips = p => {
  const a = (PRESS.a0 + (PRESS.a1 - PRESS.a0) * p) * RAD,
    x = PRESS.px + Math.cos(a) * PRESS.len,
    z = PRESS.pz + Math.sin(a) * PRESS.len;
  return [
    [x, 0.55, z],
    [x, 1.45, z]
  ];
};
const SIT = {
  pel: [0.03, 0.8],
  lean: 36,
  head: 14,
  bend: 10,
  foot: [0.3, 0.2, 0],
  knee: [1, 0.15, 1],
  hand: [0.42, 0.26, 0.8],
  elb: [-0.5, 0.6, -0.2]
};
const LIE = {
  pel: [0.2, 0.775],
  lean: 8,
  head: 4,
  foot: [0.52, 0.3, 0],
  knee: [1, 0.5, 1],
  hand: [0.42, 0.3, 0.98],
  elb: [-0.4, 0.8, -0.4],
  grip: [0, 1, 0]
}; // sitting at the end of the bench
const BENT = { pel: [-0.2, 0.88], lean: 62, head: 38, bend: -5, foot: [0, 0.14, 0], knee: [1, 0.05, 0] };
const FRONT = { ...STAND, foot: [0, 0.21, 0], toe: 18, knee: [1, 0.4, 0], hand: [0.21, 0.3, -0.02], elb: [1, 0.25, -0.1], grip: [0, 1, 0] }; // bar on the front of the shoulders
const SQUAT = [
  [0, { pel: [0, 0.955], lean: 1, head: 0, bend: 0 }],
  [0.42, { pel: [-0.2, 0.47], lean: 20, head: 0, bend: -6 }],
  [0.5, { pel: [-0.2, 0.47], lean: 20, head: 0, bend: -6 }],
  [0.86, { pel: [0, 0.955], lean: 1, head: 0, bend: 0 }]
];
const SEAT = { pel: [0.2, 0.775], lean: 1, foot: [0.6, 0.2, 0], toe: 10, knee: [1, 0.3, 1] }; // sitting upright at the end of the bench
const DUCK = {
  pel: [0.3, 0.66],
  lean: 58,
  head: 30,
  bend: 14,
  foot: [0.28, 0.17, 0],
  knee: [1, 0.3, 0],
  hand: [0.62, 0.22, 0.74],
  elb: [-0.4, 0.6, -0.4]
}; // backwards under the bar
const LAYDOWN = [
  {
    pel: [-0.1, 0.42],
    lean: 44,
    head: 20,
    bend: 12,
    foot: [0.46, 0.14, 0],
    knee: [0.6, 0.3, 1],
    hand: [-0.3, 0.34, 0.16],
    elb: [-1, 0.4, 0.2]
  },
  { pel: [0, 0.16], lean: 20, head: 14, foot: [0.46, 0.14, 0], knee: [0.4, 0.3, 1], hand: [-0.3, 0.36, 0.14], elb: [-1, 0.4, 0.4] }
];
const ONFLOOR = [
  {
    pel: [-0.22, 0.62],
    lean: 100,
    head: 60,
    bend: 20,
    foot: [-0.45, 0.11, 0],
    knee: [1, 0.1, -0.2],
    hand: [0.46, 0.3, 0.1],
    elb: [-0.6, 1, 0.3]
  }
];
const mid2 = (a, b) => [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2];
const DB = ['kurzhanteln', 'hantelregal'];
export const EX = {
  // ---- machines
  brustpresse: {
    de: 'Brustpresse',
    item: 'brustpresse',
    pos: [1.25, 1],
    z0: 0.775,
    dur: 3.0,
    at: [1.55, 1, 0],
    mid: [SIT],
    own: true,
    hands: L => grips(L.press),
    base: {
      press: 0,
      pel: [0, 0.775],
      lean: -9,
      head: 2,
      foot: [0.3, 0.2, 0],
      knee: [1, 0.15, 1],
      elb: [-0.35, 1, -0.45],
      grip: [0, 1, 0]
    },
    keys: [
      [0, { press: 0, bend: 4 }],
      [0.34, { press: 1, bend: -3 }],
      [0.46, { press: 1, bend: -3 }],
      [0.94, { press: 0, bend: 4 }]
    ]
  },
  latzug: {
    de: 'Latzug',
    item: 'latzug',
    pos: [1.27, 1],
    yaw: 180,
    z0: 0.775,
    dur: 2.8,
    at: [1.34, 1.66, 180],
    hold: 'bar',
    mid: [
      {
        pel: [-0.02, 0.98],
        lean: 14,
        head: 0,
        foot: [0.3, 0.12, 0.05],
        knee: [1, 0.1, 0.6],
        hand: [0.2, 0.4, 1.75],
        elb: [-0.2, 1, -0.4],
        grip: [0, 1, 0]
      }
    ],
    base: { pel: [0, 0.775], foot: [0.34, 0.13, 0], knee: [1, 0.06, 1], elb: [-0.5, 0.8, -1], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.15, 0.5, 2.03], lean: -4, head: -10, bend: 4 }],
      [0.36, { hand: [0.13, 0.5, 1.44], lean: -17, head: -14, bend: -8 }],
      [0.46, { hand: [0.13, 0.5, 1.44], lean: -17, head: -14, bend: -8 }],
      [0.94, { hand: [0.15, 0.5, 2.03], lean: -4, head: -10, bend: 4 }]
    ]
  },
  latzug_eng: {
    de: 'Latzug mit engem Griff',
    item: 'latzug',
    pos: [1.27, 1],
    yaw: 180,
    z0: 0.775,
    dur: 2.8,
    at: [1.34, 1.66, 180],
    hold: 'bar',
    mid: [
      {
        pel: [-0.02, 0.98],
        lean: 14,
        head: 0,
        foot: [0.3, 0.12, 0.05],
        knee: [1, 0.1, 0.6],
        hand: [0.2, 0.4, 1.75],
        elb: [-0.2, 1, -0.4],
        grip: [0, 1, 0]
      }
    ],
    base: { pel: [0, 0.775], foot: [0.34, 0.13, 0], knee: [1, 0.06, 1], elb: [0.1, 0.3, -1], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.15, 0.16, 2.05], lean: -3, head: -10, bend: 4 }],
      [0.36, { hand: [0.2, 0.16, 1.38], lean: -20, head: -12, bend: -8 }],
      [0.46, { hand: [0.2, 0.16, 1.38], lean: -20, head: -12, bend: -8 }],
      [0.94, { hand: [0.15, 0.16, 2.05], lean: -3, head: -10, bend: 4 }]
    ]
  },
  beinpresse: {
    de: 'Beinpresse',
    item: 'beinpresse',
    pos: [0.98, 1],
    z0: 0.62,
    dur: 3.0,
    at: [0.7, 1.8, 90],
    mid: [{ pel: [-0.02, 0.8], lean: 10, head: 6, foot: [0.42, 0.22, 0.3], knee: [1, 0.3, 1], hand: [0.0, 0.36, 0.72], elb: [-0.8, 0.7, 0] }],
    base: {
      air: 1,
      sled: 0,
      pel: [0, 0.62],
      lean: -46,
      head: -22,
      pitch: -128,
      toe: 6,
      knee: [-0.1, 0.3, 1],
      hand: [-0.12, 0.34, 0.6],
      elb: [-1, 0.6, -0.1],
      grip: [0, 0, 1]
    },
    f(ph) {
      const u = 0.5 - 0.5 * Math.cos(2 * Math.PI * ph),
        s = -0.4 * u ** 0.9 - 0.02,
        c = Math.cos(SLED.a),
        q = Math.sin(SLED.a),
        d = SLED.x + s * c - 0.98 - 0.165 * c,
        z = SLED.z + s * q - 0.165 * q;
      return { sled: s, foot: [d - 0.1 * q, 0.17, z + 0.1 * c - 0.1 - 0.02], bend: 6 * u };
    }
  },
  laufband: {
    de: 'Laufen auf dem Laufband',
    item: 'laufband',
    pos: [1.78, 0.5],
    yaw: 180,
    z: 0.235,
    dur: 2 / 3,
    alt: 0.5,
    flow: true,
    long: 13,
    belt: 1.8,
    at: [1.78, 0.5, 180],
    base: { lean: 12, head: 5, toe: 2, bend: 4, knee: [1, 0.05, 0.2], elb: [-1, 0.3, -0.3] },
    keys: [
      [0, { foot: [0.3, 0.1, 0.02], pitch: -12, pel: [0, 0.92], arm: [-42, 10, 88], twist: -9 }],
      [0.17, { foot: [0.02, 0.1, 0], pitch: 0, pel: [0, 0.89], arm: [-20, 9, 82], twist: -5 }],
      [0.36, { foot: [-0.33, 0.1, 0.09], pitch: 42, pel: [0, 0.95], arm: [22, 8, 88], twist: 7 }],
      [0.52, { foot: [-0.44, 0.1, 0.36], pitch: 78, pel: [0, 0.92], arm: [36, 6, 98], twist: 9 }],
      [0.68, { foot: [-0.1, 0.1, 0.4], pitch: 48, pel: [0, 0.89], arm: [20, 8, 95], twist: 4 }],
      [0.86, { foot: [0.32, 0.1, 0.2], pitch: 2, pel: [0, 0.95], arm: [-26, 10, 90], twist: -7 }]
    ]
  },
  gehen: {
    de: 'Gehen auf dem Laufband',
    item: 'laufband',
    pos: [1.72, 0.5],
    yaw: 180,
    z: 0.235,
    dur: 1.12,
    alt: 0.5,
    flow: true,
    long: 13,
    belt: 0.84,
    at: [1.72, 0.5, 180],
    base: { lean: 5, head: 2, toe: 4, bend: 3, knee: [1, 0.05, 0.1], elb: [-1, 0.3, -0.3] },
    keys: [
      [0, { foot: [0.25, 0.09, 0.01], pitch: -15, pel: [0, 0.935], arm: [-20, 9, 18], twist: -7 }],
      [0.12, { foot: [0.145, 0.09, 0], pitch: 0, pel: [0, 0.945], arm: [-15, 9, 18], twist: -5 }],
      [0.3, { foot: [-0.01, 0.09, 0], pitch: 0, pel: [0, 0.96], arm: [0, 9, 22], twist: 0 }],
      [0.52, { foot: [-0.19, 0.09, 0.04], pitch: 24, pel: [0, 0.938], arm: [22, 8, 34], twist: 7 }],
      [0.62, { foot: [-0.24, 0.09, 0.11], pitch: 46, pel: [0, 0.945], arm: [20, 8, 32], twist: 5 }],
      [0.78, { foot: [0.02, 0.09, 0.12], pitch: 20, pel: [0, 0.96], arm: [2, 9, 24], twist: 0 }],
      [0.92, { foot: [0.24, 0.09, 0.06], pitch: -14, pel: [0, 0.942], arm: [-16, 9, 18], twist: -5 }]
    ]
  },
  spinning: {
    de: 'Spinning',
    item: 'spinning_rad',
    pos: [BIKE.seat[0], 0.5],
    z0: 1.03,
    dur: 0.72,
    long: 15,
    at: [0.62, 1.3, 0],
    at2: [0.62, -0.3, 0],
    alt: 0.5,
    mid: [
      {
        pel: [0.1, 1.22],
        lean: 26,
        head: 6,
        foot: [0.2, 0.24, 0.55],
        knee: [1, 0.5, 0.6],
        hand: [0.72, 0.24, 1.36],
        elb: [-0.4, 0.7, -0.6],
        grip: [1, 0, 0]
      }
    ],
    base: {
      air: 1,
      pel: [0, 1.155],
      lean: 38,
      head: 14,
      bend: 12,
      toe: 0,
      hand: [1.0, 0.255, 1.385],
      elb: [-0.3, 0.5, -1],
      grip: [1, 0, 0.2],
      knee: [1, 0.04, 0.4]
    },
    f(ph) {
      const a = -ph * 2 * Math.PI,
        x = BIKE.c[0] - BIKE.seat[0] + BIKE.r * Math.cos(a),
        z = BIKE.c[1] + BIKE.r * Math.sin(a);
      return {
        turn: ph,
        pitch: 14 - 12 * Math.sin(a),
        foot: [x - 0.1, 0.175, z + 0.02],
        twist: 0,
        side: 0.012 * Math.sin(2 * Math.PI * ph)
      };
    }
  },
  rudergeraet: {
    de: 'Rudern am Gerät',
    item: 'rudergeraet',
    pos: [ROW.seat, 0.5],
    yaw: 180,
    z0: 0.57,
    dur: 2.0,
    long: 16,
    hold: 'bar',
    at: [1.72, 1.32, 180],
    at2: [1.72, -0.32, 180],
    mid: [
      {
        pel: [0.1, 0.86],
        lean: 20,
        head: 6,
        foot: [0.6, 0.16, 0.35],
        knee: [1, 0.2, 1],
        hand: [0.55, 0.18, 0.95],
        elb: [-0.5, 0.6, -0.5],
        grip: [0, 1, 0]
      }
    ],
    base: { air: 1, foot: [0.8, 0.17, 0.5], pitch: -38, toe: 0, knee: [0.3, 0.16, 1], elb: [-0.8, 0.5, -0.3], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [0.4, 0.705], lean: 26, bend: 14, head: 6, hand: [1.1, 0.15, 0.8] }],
      [0.2, { pel: [0.08, 0.705], lean: 10, bend: 4, head: 2, hand: [0.74, 0.15, 0.86] }],
      [0.36, { pel: [0, 0.705], lean: -20, bend: 2, head: -6, hand: [0.02, 0.16, 0.98] }],
      [0.44, { pel: [0, 0.705], lean: -20, bend: 2, head: -6, hand: [0.02, 0.16, 0.98] }],
      [0.6, { pel: [0.04, 0.705], lean: 18, bend: 10, head: 4, hand: [0.8, 0.15, 0.82] }],
      [0.94, { pel: [0.4, 0.705], lean: 26, bend: 14, head: 6, hand: [1.1, 0.15, 0.8] }]
    ]
  },
  // ---- rack
  kniebeuge: {
    de: 'Kniebeuge mit Langhantel',
    item: 'power_rack',
    hold: 'back',
    frame: 'torso',
    pos: [1.2, 1.5],
    dur: 3.0,
    at: [1.56, 1.5, 0],
    unrack: { pos: [1.435, 1.5] },
    base: { ...STAND, foot: [0, 0.24, 0], toe: 22, knee: [1, 0.45, 0], hand: [-0.15, 0.47, 0.035], elb: [-0.5, 0.1, -1], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [0, 0.955], lean: 5, head: 0, bend: 0 }],
      [0.42, { pel: [-0.26, 0.47], lean: 35, head: 12, bend: -7 }],
      [0.5, { pel: [-0.26, 0.47], lean: 35, head: 12, bend: -7 }],
      [0.86, { pel: [0, 0.955], lean: 5, head: 0, bend: 0 }]
    ]
  },
  klimmzug: {
    de: 'Klimmzug',
    item: 'power_rack',
    pos: [1.5, 1.5],
    dur: 2.8,
    at: [1.62, 1.5, 180],
    yaw: 180,
    z0: 2.55,
    hang: true,
    hands: () => [
      [RACK.F, 1.96, 2.55],
      [RACK.F, 1.04, 2.55]
    ],
    base: { air: 1, elb: [0.15, 1, -0.8], grip: [0, 1, 0], knee: [1, 0.1, 0.1], pitch: 30, toe: 4 },
    keys: [
      [0, { pel: [-0.03, 1.3], lean: 2, head: -6, bend: 0, foot: [-0.16, 0.1, 0.45] }],
      [0.38, { pel: [-0.12, 1.83], lean: -8, head: -14, bend: -8, foot: [-0.26, 0.09, 1.02] }],
      [0.46, { pel: [-0.12, 1.83], lean: -8, head: -14, bend: -8, foot: [-0.26, 0.09, 1.02] }],
      [0.94, { pel: [-0.03, 1.3], lean: 2, head: -6, bend: 0, foot: [-0.16, 0.1, 0.45] }]
    ]
  },
  front_rack: {
    de: 'Frontkniebeuge im Rack',
    item: 'power_rack',
    hold: 'bar',
    frame: 'torso',
    pos: [1.07, 1.5],
    dur: 3.0,
    at: [1.6, 1.5, 0],
    unrack: {},
    mid: [DUCK],
    base: FRONT,
    keys: SQUAT
  },
  schulter_rack: {
    de: 'Schulterdrücken im Rack',
    item: 'power_rack',
    hold: 'bar',
    pos: [1.07, 1.5],
    dur: 2.5,
    at: [1.6, 1.5, 0],
    unrack: {},
    mid: [DUCK],
    base: { ...STAND, foot: [0, 0.19, 0], elb: [0.35, 0.55, -1], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.2, 0.42, 1.62], lean: -5, head: -6 }],
      [0.36, { hand: [0.02, 0.42, 2.24], lean: 1, head: 2 }],
      [0.46, { hand: [0.02, 0.42, 2.24], lean: 1, head: 2 }],
      [0.92, { hand: [0.2, 0.42, 1.62], lean: -5, head: -6 }]
    ]
  },
  good_morning: {
    de: 'Good Morning',
    item: 'power_rack',
    hold: 'back',
    frame: 'torso',
    pos: [0.98, 1.5],
    dur: 3.0,
    at: [1.56, 1.5, 0],
    unrack: { pos: [1.435, 1.5] },
    base: { ...STAND, foot: [0, 0.19, 0], toe: 10, knee: [1, 0.15, 0], hand: [-0.15, 0.47, 0.035], elb: [-0.5, 0.1, -1], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [0, 0.96], lean: 3 }],
      [0.42, { pel: [-0.27, 0.915], lean: 70, head: 44, bend: -5 }],
      [0.48, { pel: [-0.27, 0.915], lean: 70, head: 44, bend: -5 }],
      [0.9, { pel: [0, 0.96], lean: 3 }]
    ]
  },
  waden_rack: {
    de: 'Wadenheben mit Langhantel',
    item: 'power_rack',
    hold: 'back',
    frame: 'torso',
    pos: [1.2, 1.5],
    dur: 1.9,
    at: [1.56, 1.5, 0],
    unrack: { pos: [1.435, 1.5] },
    base: { ...STAND, foot: [0, 0.15, 0], toe: 6, hand: [-0.15, 0.47, 0.035], elb: [-0.5, 0.1, -1], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [0, 0.96], lean: 3 }],
      [0.36, { pel: [0.04, 1.05], lean: 2, foot: [0.035, 0.15, 0.095], pitch: 36 }],
      [0.52, { pel: [0.04, 1.05], lean: 2, foot: [0.035, 0.15, 0.095], pitch: 36 }],
      [0.94, { pel: [0, 0.96], lean: 3 }]
    ]
  },
  // ---- bench
  bankdruecken_kh: {
    de: 'Bankdrücken mit Kurzhanteln',
    item: 'flachbank',
    need: DB,
    hold: 'db',
    pos: [1.52, 1],
    z0: 0.775,
    dur: 3.0,
    at: [2.16, 1, 0],
    mid: [LIE, LIE],
    own: true,
    base: {
      pel: [0, 0.775],
      lean: -90,
      head: -88,
      foot: [0.36, 0.4, 0],
      toe: 12,
      knee: [0.6, 0.9, 1],
      elb: [0.3, 1, -0.6],
      grip: [0, 1, 0]
    },
    keys: [
      [0, { hand: [-0.5, 0.5, 0.95] }],
      [0.36, { hand: [-0.58, 0.25, 1.49] }],
      [0.46, { hand: [-0.58, 0.25, 1.49] }],
      [0.92, { hand: [-0.5, 0.5, 0.95] }]
    ]
  },
  bankdruecken: {
    de: 'Bankdrücken',
    item: 'flachbank',
    needBar: true,
    hold: 'bar',
    pos: [1.52, 1],
    z0: 0.775,
    dur: 3.0,
    at: [2.16, 1, 0],
    mid: [LIE, LIE],
    own: true,
    unrack: { hand: [BENCH.bar[0] - 1.52, 0.42, BENCH.bar[2]] },
    base: {
      pel: [0, 0.775],
      lean: -90,
      head: -88,
      foot: [0.36, 0.4, 0],
      toe: 12,
      knee: [0.6, 0.9, 1],
      elb: [0.3, 1, -0.6],
      grip: [0, 1, 0]
    },
    keys: [
      [0, { hand: [-0.6, 0.42, 1.47], bend: 0 }],
      [0.4, { hand: [-0.46, 0.42, 0.99], bend: -8 }],
      [0.48, { hand: [-0.46, 0.42, 0.99], bend: -8 }],
      [0.88, { hand: [-0.6, 0.42, 1.47], bend: 0 }]
    ]
  },
  fliegende: {
    de: 'Fliegende auf der Bank',
    item: 'flachbank',
    need: DB,
    hold: 'db',
    pos: [1.52, 1],
    z0: 0.775,
    dur: 3.2,
    at: [2.16, 1, 0],
    mid: [LIE, LIE],
    own: true,
    base: {
      pel: [0, 0.775],
      lean: -90,
      head: -88,
      foot: [0.36, 0.4, 0],
      toe: 12,
      knee: [0.6, 0.9, 1],
      elb: [0.1, 1, -0.9],
      grip: [1, 0, 0]
    },
    keys: [
      [0, { hand: [-0.56, 0.13, 1.47] }],
      [0.42, { hand: [-0.52, 0.8, 0.98] }],
      [0.48, { hand: [-0.52, 0.8, 0.98] }],
      [0.9, { hand: [-0.56, 0.13, 1.47] }]
    ]
  },
  pullover: {
    de: 'Überzüge auf der Bank',
    item: 'flachbank',
    need: DB,
    hold: 'one',
    axis: J => norm(sub(mid2(J.sd[1].w, J.sd[-1].w), J.shc)),
    drop: -0.1,
    pos: [1.52, 1],
    z0: 0.775,
    dur: 3.0,
    at: [2.16, 1, 0],
    mid: [LIE, LIE],
    own: true,
    base: {
      pel: [0, 0.775],
      lean: -90,
      head: -88,
      foot: [0.36, 0.4, 0],
      toe: 12,
      knee: [0.6, 0.9, 1],
      elb: [-0.1, 0.8, 1],
      grip: [1, 0, 0]
    },
    keys: [
      [0, { hand: [-0.52, 0.075, 1.45], grip: [1, 0, 0] }],
      [0.42, { hand: [-1.16, 0.075, 1.08], grip: [0.4, 0, 1] }],
      [0.48, { hand: [-1.16, 0.075, 1.08], grip: [0.4, 0, 1] }],
      [0.9, { hand: [-0.52, 0.075, 1.45], grip: [1, 0, 0] }]
    ]
  },
  curl_sitzend: {
    de: 'Curls im Sitzen',
    item: 'flachbank',
    need: DB,
    hold: 'db',
    pos: [1.52, 1],
    z0: 0.775,
    dur: 2.4,
    alt: 0.5,
    at: [2.16, 1, 0],
    own: true,
    base: { ...SEAT, grip: [0.3, 1, 0] },
    keys: [
      [0, { arm: [-2, 20, 8], twist: -5 }],
      [0.1, { arm: [-2, 20, 8], twist: -5 }],
      [0.42, { arm: [20, 14, 128], twist: 5 }],
      [0.54, { arm: [20, 14, 128], twist: 5 }],
      [0.92, { arm: [-2, 20, 8], twist: -5 }]
    ]
  },
  schulter_sitzend: {
    de: 'Schulterdrücken im Sitzen',
    item: 'flachbank',
    need: DB,
    hold: 'db',
    pos: [1.52, 1],
    z0: 0.775,
    dur: 2.2,
    at: [2.16, 1, 0],
    own: true,
    base: { ...SEAT, elb: [0.15, 1, -1], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.24, 0.53, 1.49] }],
      [0.38, { hand: [0.2, 0.33, 2.07] }],
      [0.46, { hand: [0.2, 0.33, 2.07] }],
      [0.92, { hand: [0.24, 0.53, 1.49] }]
    ]
  },
  dips: {
    de: 'Dips an der Bank',
    item: 'flachbank',
    pos: [1.18, 1.26],
    yaw: 90,
    dur: 2.0,
    at: [1.18, 1.62, 90],
    own: true,
    mid: [{ pel: [0.24, 0.74], lean: 14, head: 4, foot: [0.52, 0.13, 0], hand: [-0.03, 0.29, 0.7], elb: [-1, 0.3, 0], grip: [0, 1, 0] }],
    base: {
      foot: [0.74, 0.12, 0.02],
      pitch: -22,
      toe: 4,
      knee: [0.3, 0.1, 1],
      hand: [-0.06, 0.28, 0.685],
      elb: [-1, 0.25, 0],
      grip: [0, 1, 0]
    },
    keys: [
      [0, { pel: [0.17, 0.79], lean: -4, head: 0 }],
      [0.42, { pel: [0.19, 0.47], lean: 3, head: 0 }],
      [0.48, { pel: [0.19, 0.47], lean: 3, head: 0 }],
      [0.9, { pel: [0.17, 0.79], lean: -4, head: 0 }]
    ]
  },
  bulgarisch: {
    de: 'Bulgarische Kniebeuge',
    item: 'flachbank',
    need: DB,
    hold: 'db',
    pos: [2.44, 1],
    dur: 2.8,
    at: [2.44, 1, 0],
    own: true,
    base: { arm: [2, 13, 10], grip: [1, -0.1, 0], toe: 4 },
    f(ph) {
      const u = 0.5 - 0.5 * Math.cos(2 * Math.PI * ph);
      return {
        pel: [-0.05 - 0.13 * u, 0.945 - 0.36 * u],
        lean: 4 + 16 * u,
        head: 6 * u,
        sd: {
          1: { foot: [0.14, 0.12, 0], knee: [1, 0.2, 0] },
          [-1]: { foot: [-0.7, 0.11, 0.735], pitch: 96, toe: 0, knee: [0.4, 0.1, -1] }
        }
      };
    }
  },
  // ---- bar on the floor
  kreuzheben: {
    de: 'Kreuzheben',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 3.2,
    at: [1.5, 0.1, 90],
    mid: [],
    floorBar: true,
    base: { ...STAND, foot: [0, 0.15, 0], toe: 10, knee: [1, 0.25, 0], elb: [-1, 0.2, 0], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [-0.27, 0.56], lean: 50, head: 26, bend: -4, hand: [0.2, 0.34, 0.42] }],
      [0.16, { pel: [-0.24, 0.7], lean: 50, head: 24, bend: -4, hand: [0.17, 0.34, 0.6] }],
      [0.4, { pel: [0, 0.965], lean: -3, head: 0, bend: -3, hand: [0.13, 0.33, 0.835] }],
      [0.52, { pel: [0, 0.965], lean: -3, head: 0, bend: -3, hand: [0.13, 0.33, 0.835] }],
      [0.78, { pel: [-0.24, 0.7], lean: 50, head: 24, bend: -4, hand: [0.17, 0.34, 0.6] }],
      [0.92, { pel: [-0.27, 0.56], lean: 50, head: 26, bend: -4, hand: [0.2, 0.34, 0.42] }]
    ]
  },
  rudern_lh: {
    de: 'Langhantelrudern',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.2,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...BENT, elb: [-0.7, 0.55, 1], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.3, 0.38, 0.48] }],
      [0.34, { hand: [0.1, 0.38, 0.93] }],
      [0.44, { hand: [0.1, 0.38, 0.93] }],
      [0.92, { hand: [0.3, 0.38, 0.48] }]
    ]
  },
  curl_lh: {
    de: 'Langhantelcurl',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.2,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, elb: [-0.9, 0.15, -0.6], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.15, 0.27, 0.87], lean: 2 }],
      [0.36, { hand: [0.3, 0.27, 1.52], lean: -6, bend: -5 }],
      [0.46, { hand: [0.3, 0.27, 1.52], lean: -6, bend: -5 }],
      [0.94, { hand: [0.15, 0.27, 0.87], lean: 2 }]
    ]
  },
  schulter_lh: {
    de: 'Schulterdrücken mit Langhantel',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.4,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, elb: [0.35, 0.55, -1], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.2, 0.34, 1.62], lean: -5, head: -6 }],
      [0.36, { hand: [0.02, 0.34, 2.27], lean: 1, head: 2 }],
      [0.46, { hand: [0.02, 0.34, 2.27], lean: 1, head: 2 }],
      [0.92, { hand: [0.2, 0.34, 1.62], lean: -5, head: -6 }]
    ]
  },
  rdl_lh: {
    de: 'Rumänisches Kreuzheben (Langhantel)',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.8,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, foot: [0, 0.14, 0], knee: [1, 0.1, 0], grip: [0, 1, 0] },
    keys: [
      [0, { arm: [10, 9, 4] }],
      [0.42, { pel: [-0.27, 0.9], lean: 74, head: 46, bend: -5, arm: [-5, 9, 4] }],
      [0.48, { pel: [-0.27, 0.9], lean: 74, head: 46, bend: -5, arm: [-5, 9, 4] }],
      [0.9, { arm: [10, 9, 4] }]
    ]
  },
  sumo_lh: {
    de: 'Sumo-Kreuzheben',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 3.0,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, foot: [0, 0.4, 0], toe: 40, knee: [0.7, 1, 0], elb: [-1, 0.1, 0], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [0, 0.885], lean: -2, hand: [0.14, 0.16, 0.78] }],
      [0.4, { pel: [-0.16, 0.56], lean: 38, head: 20, bend: -4, hand: [0.2, 0.16, 0.42] }],
      [0.46, { pel: [-0.16, 0.56], lean: 38, head: 20, bend: -4, hand: [0.2, 0.16, 0.42] }],
      [0.88, { pel: [0, 0.885], lean: -2, hand: [0.14, 0.16, 0.78] }]
    ]
  },
  front_lh: {
    de: 'Frontkniebeuge',
    item: 'langhantel',
    hold: 'bar',
    frame: 'torso',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 3.0,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: FRONT,
    keys: SQUAT
  },
  aufrecht_lh: {
    de: 'Aufrechtes Rudern (Langhantel)',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.2,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, elb: [-0.1, 1, 0.6], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.15, 0.17, 0.84] }],
      [0.38, { hand: [0.21, 0.17, 1.46], lean: -2 }],
      [0.46, { hand: [0.21, 0.17, 1.46], lean: -2 }],
      [0.94, { hand: [0.15, 0.17, 0.84] }]
    ]
  },
  thruster_lh: {
    de: 'Thruster (Langhantel)',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 3.0,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, foot: [0, 0.23, 0], toe: 18, knee: [1, 0.45, 0], elb: [0.6, 0.5, -0.8], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.21, 0.34, 1.58] }],
      [0.34, { pel: [-0.24, 0.5], lean: 24, head: 4, bend: -5, hand: [0.32, 0.34, 1.1] }],
      [0.38, { pel: [-0.24, 0.5], lean: 24, head: 4, bend: -5, hand: [0.32, 0.34, 1.1] }],
      [0.58, { hand: [0.21, 0.34, 1.66], head: -5 }],
      [0.7, { hand: [0.02, 0.34, 2.26] }],
      [0.76, { hand: [0.02, 0.34, 2.26] }],
      [0.96, { hand: [0.21, 0.34, 1.58] }]
    ]
  },
  trizeps_lh: {
    de: 'French Press im Stehen',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.4,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, elb: [0.8, 0.3, 0.9], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.02, 0.2, 2.24] }],
      [0.4, { hand: [-0.29, 0.2, 1.76], lean: -3, head: 5 }],
      [0.48, { hand: [-0.29, 0.2, 1.76], lean: -3, head: 5 }],
      [0.88, { hand: [0.02, 0.2, 2.24] }]
    ]
  },
  umsetzen: {
    de: 'Umsetzen',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 4.0,
    reps: 4,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, foot: [0, 0.16, 0], toe: 12, knee: [1, 0.3, 0], elb: [-0.3, 0.8, 0.4], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.13, 0.33, 0.835] }],
      [0.16, { pel: [-0.27, 0.58], lean: 50, head: 26, bend: -4, hand: [0.2, 0.33, 0.44] }],
      [0.2, { pel: [-0.27, 0.58], lean: 50, head: 26, bend: -4, hand: [0.2, 0.33, 0.44] }],
      [0.34, { pel: [-0.1, 0.9], lean: 24, head: 6, hand: [0.16, 0.33, 0.86] }],
      [0.41, { pel: [0.03, 1.02], lean: -7, foot: [0.025, 0.16, 0.06], pitch: 24, hand: [0.16, 0.33, 1.2], elb: [-0.1, 1, 0.6] }],
      [0.49, { pel: [-0.14, 0.74], lean: 14, head: 0, foot: [0, 0.2, 0], hand: [0.24, 0.33, 1.32], elb: [0.9, 0.5, -0.2] }],
      [0.62, { hand: [0.21, 0.33, 1.57], elb: [0.9, 0.4, -0.4] }],
      [0.74, { hand: [0.21, 0.33, 1.57], elb: [0.9, 0.4, -0.4] }],
      [0.86, { pel: [-0.03, 0.93], hand: [0.24, 0.33, 1.18], elb: [-0.2, 1, 0.1] }],
      [0.96, { hand: [0.13, 0.33, 0.835] }]
    ]
  },
  push_press: {
    de: 'Push Press',
    item: 'langhantel',
    hold: 'bar',
    pos: [1.5, 0.3],
    yaw: 90,
    dur: 2.6,
    at: [1.5, 0.06, 90],
    floorBar: true,
    base: { ...STAND, foot: [0, 0.19, 0], toe: 14, knee: [1, 0.4, 0], elb: [0.6, 0.5, -0.9], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.21, 0.34, 1.58], head: -4 }],
      [0.18, { pel: [-0.04, 0.8], lean: 4, hand: [0.22, 0.34, 1.42], head: -4 }],
      [0.31, { pel: [0.02, 1.03], foot: [0.02, 0.19, 0.05], pitch: 18, hand: [0.14, 0.34, 1.94], head: -6 }],
      [0.42, { hand: [0.02, 0.34, 2.27] }],
      [0.56, { hand: [0.02, 0.34, 2.27] }],
      [0.8, { hand: [0.21, 0.34, 1.62], head: -5 }],
      [0.88, { pel: [-0.02, 0.92], hand: [0.21, 0.34, 1.52], head: -4 }],
      [0.97, { hand: [0.21, 0.34, 1.58], head: -4 }]
    ]
  },
  // ---- dumbbells, free on the floor
  // curl: frontal view, both arms at once, palms turn up on the way. hammer: side view, handles upright, arms work like pistons
  bizepscurl: {
    de: 'Bizepscurl',
    hold: 'db',
    yaw: 45,
    dur: 2.0,
    base: { ...STAND, grip: [0, 1, 0] },
    keys: [
      [0, { arm: [3, 13, 8], grip: [0.75, 1, 0] }],
      [0.14, { arm: [6, 14, 48], grip: [0, 1, 0] }],
      [0.38, { arm: [18, 15, 136], lean: -4, bend: -4, grip: [0, 1, 0] }],
      [0.48, { arm: [18, 15, 136], lean: -4, bend: -4, grip: [0, 1, 0] }],
      [0.94, { arm: [3, 13, 8], grip: [0.75, 1, 0] }]
    ]
  },
  hammercurl: {
    de: 'Hammercurl',
    hold: 'db',
    yaw: -42,
    dur: 2.2,
    alt: 0.5,
    base: { ...STAND, foot: [0, 0.16, 0], grip: 'ham' },
    keys: [
      [0, { arm: [-6, 9, 6], twist: -7 }],
      [0.1, { arm: [-6, 9, 6], twist: -6 }],
      [0.44, { arm: [24, 7, 112], twist: 7 }],
      [0.56, { arm: [24, 7, 112], twist: 7 }],
      [0.94, { arm: [-6, 9, 6], twist: -7 }]
    ]
  },
  seitheben: {
    de: 'Seitheben',
    hold: 'db',
    yaw: 40,
    dur: 2.0,
    base: { ...STAND, lean: 4, grip: [1, 0, 0] },
    keys: [
      [0, { arm: [4, 9, 8] }],
      [0.36, { arm: [8, 88, 14] }],
      [0.46, { arm: [8, 88, 14] }],
      [0.92, { arm: [4, 9, 8] }]
    ]
  },
  schulterdruecken: {
    de: 'Schulterdrücken',
    hold: 'db',
    yaw: 35,
    dur: 2.0,
    base: { ...STAND, grip: [0, 1, 0], elb: [0.15, 1, -1] },
    keys: [
      [0, { hand: [0.05, 0.53, 1.7] }],
      [0.36, { hand: [0.02, 0.33, 2.27] }],
      [0.46, { hand: [0.02, 0.33, 2.27] }],
      [0.92, { hand: [0.05, 0.53, 1.7] }]
    ]
  },
  rudern: {
    de: 'Rudern vorgebeugt',
    hold: 'db',
    yaw: -30,
    dur: 2.0,
    base: { ...BENT, elb: [-0.7, 0.3, 1], grip: [1, 0, 0] },
    keys: [
      [0, { hand: [0.34, 0.36, 0.46] }],
      [0.34, { hand: [0.1, 0.37, 0.95] }],
      [0.46, { hand: [0.1, 0.37, 0.95] }],
      [0.92, { hand: [0.34, 0.36, 0.46] }]
    ]
  },
  goblet: {
    de: 'Goblet-Kniebeuge',
    hold: 'goblet',
    frame: 'torso',
    yaw: 30,
    dur: 3.0,
    base: { ...STAND, foot: [0, 0.24, 0], toe: 24, knee: [1, 0.6, 0], hand: [0.29, 0.115, -0.1], elb: [0.1, 0.35, -1], grip: [0, 0, 1] },
    keys: [
      [0, { pel: [0, 0.955], lean: 2, head: 0, bend: 0 }],
      [0.42, { pel: [-0.22, 0.47], lean: 24, head: 6, bend: -5 }],
      [0.5, { pel: [-0.22, 0.47], lean: 24, head: 6, bend: -5 }],
      [0.86, { pel: [0, 0.955], lean: 2, head: 0, bend: 0 }]
    ]
  },
  frontheben: {
    de: 'Frontheben',
    hold: 'db',
    yaw: -35,
    dur: 2.6,
    alt: 0.5,
    base: { ...STAND, lean: -1, grip: [0, 1, 0] },
    keys: [
      [0, { arm: [3, 8, 8] }],
      [0.24, { arm: [90, 4, 8] }],
      [0.3, { arm: [90, 4, 8] }],
      [0.54, { arm: [3, 8, 8] }],
      [0.96, { arm: [3, 8, 8] }]
    ]
  },
  reverse_fly: {
    de: 'Reverse Flys',
    hold: 'db',
    yaw: 40,
    dur: 2.4,
    base: { ...BENT, elb: [-0.4, 0.5, 1], grip: [1, 0, 0] },
    keys: [
      [0, { hand: [0.34, 0.16, 0.52] }],
      [0.36, { hand: [0.28, 0.91, 1.2] }],
      [0.44, { hand: [0.28, 0.91, 1.2] }],
      [0.92, { hand: [0.34, 0.16, 0.52] }]
    ]
  },
  arnold: {
    de: 'Arnold Press',
    hold: 'db',
    yaw: 38,
    dur: 2.8,
    base: { ...STAND, grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.27, 0.15, 1.6], elb: [0.7, 0.1, -1], lean: -2 }],
      [0.18, { hand: [0.14, 0.47, 1.74], elb: [0.3, 1, -1] }],
      [0.4, { hand: [0.02, 0.3, 2.27], elb: [0.15, 1, -1] }],
      [0.48, { hand: [0.02, 0.3, 2.27], elb: [0.15, 1, -1] }],
      [0.7, { hand: [0.14, 0.47, 1.74], elb: [0.3, 1, -1] }],
      [0.92, { hand: [0.27, 0.15, 1.6], elb: [0.7, 0.1, -1], lean: -2 }]
    ]
  },
  trizeps_kopf: {
    de: 'Trizepsstrecken über Kopf',
    hold: 'one',
    drop: -0.1,
    yaw: -48,
    dur: 2.2,
    base: { ...STAND, lean: -3, grip: [0, 0, 1], elb: [0.8, 0.25, 0.9] },
    keys: [
      [0, { hand: [-0.3, 0.075, 1.78], head: 4 }],
      [0.38, { hand: [-0.03, 0.075, 2.25], head: 0 }],
      [0.46, { hand: [-0.03, 0.075, 2.25], head: 0 }],
      [0.92, { hand: [-0.3, 0.075, 1.78], head: 4 }]
    ]
  },
  kickback: {
    de: 'Trizeps-Kickback',
    hold: 'db',
    yaw: -34,
    dur: 2.0,
    base: { ...BENT, grip: [0, 0, 1] },
    keys: [
      [0, { arm: [-66, 6, 96] }],
      [0.36, { arm: [-72, 6, 8] }],
      [0.48, { arm: [-72, 6, 8] }],
      [0.92, { arm: [-66, 6, 96] }]
    ]
  },
  ausfallschritt: {
    de: 'Ausfallschritte',
    hold: 'db',
    yaw: -30,
    dur: 4.0,
    reps: 3,
    base: { ...STAND, arm: [2, 13, 12], grip: [1, -0.1, 0] },
    f: lunge
  },
  rdl: {
    de: 'Rumänisches Kreuzheben',
    hold: 'db',
    yaw: -34,
    dur: 2.8,
    base: { ...STAND, foot: [0, 0.14, 0], knee: [1, 0.1, 0], grip: [0.25, 1, 0] },
    keys: [
      [0, { arm: [12, 4, 6] }],
      [0.42, { pel: [-0.28, 0.9], lean: 76, head: 48, bend: -5, arm: [-4, 6, 4] }],
      [0.48, { pel: [-0.28, 0.9], lean: 76, head: 48, bend: -5, arm: [-4, 6, 4] }],
      [0.9, { arm: [12, 4, 6] }]
    ]
  },
  wadenheben: {
    de: 'Wadenheben',
    hold: 'db',
    yaw: -38,
    dur: 1.8,
    base: { ...STAND, foot: [0, 0.13, 0], toe: 5, arm: [2, 12, 10], grip: [1, -0.1, 0] },
    keys: [
      [0, {}],
      [0.36, { pel: [0.05, 1.055], foot: [0.035, 0.13, 0.095], pitch: 36 }],
      [0.52, { pel: [0.05, 1.055], foot: [0.035, 0.13, 0.095], pitch: 36 }],
      [0.94, {}]
    ]
  },
  thruster: {
    de: 'Thruster',
    hold: 'db',
    yaw: 32,
    dur: 2.8,
    base: { ...STAND, foot: [0, 0.23, 0], toe: 18, knee: [1, 0.5, 0], elb: [0.3, 0.8, -1], grip: [1, 0.3, 0] },
    keys: [
      [0, { hand: [0.14, 0.32, 1.62] }],
      [0.34, { pel: [-0.24, 0.5], lean: 26, head: 6, bend: -5, hand: [0.27, 0.32, 1.14] }],
      [0.38, { pel: [-0.24, 0.5], lean: 26, head: 6, bend: -5, hand: [0.27, 0.32, 1.14] }],
      [0.58, { hand: [0.12, 0.33, 1.7] }],
      [0.7, { hand: [0.02, 0.32, 2.27] }],
      [0.76, { hand: [0.02, 0.32, 2.27] }],
      [0.96, { hand: [0.14, 0.32, 1.62] }]
    ]
  },
  sumo: {
    de: 'Sumo-Kniebeuge',
    hold: 'one',
    drop: -0.12,
    yaw: 36,
    dur: 2.8,
    base: { ...STAND, foot: [0, 0.33, 0], toe: 34, knee: [0.7, 1, 0], elb: [-0.6, 0.8, 0], grip: [0, 0, 1] },
    keys: [
      [0, { pel: [0, 0.925], hand: [0.16, 0.075, 0.82], lean: 3 }],
      [0.42, { pel: [-0.1, 0.54], lean: 14, head: 4, bend: -4, hand: [0.17, 0.075, 0.47] }],
      [0.5, { pel: [-0.1, 0.54], lean: 14, head: 4, bend: -4, hand: [0.17, 0.075, 0.47] }],
      [0.9, { pel: [0, 0.925], hand: [0.16, 0.075, 0.82], lean: 3 }]
    ]
  },
  aufrecht: {
    de: 'Aufrechtes Rudern',
    hold: 'db',
    yaw: 38,
    dur: 2.2,
    base: { ...STAND, elb: [-0.1, 1, 0.6], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.17, 0.15, 0.86] }],
      [0.38, { hand: [0.2, 0.2, 1.46], lean: -2 }],
      [0.46, { hand: [0.2, 0.2, 1.46], lean: -2 }],
      [0.94, { hand: [0.17, 0.15, 0.86] }]
    ]
  },
  kniebeuge_kh: {
    de: 'Kniebeuge mit Kurzhanteln',
    hold: 'db',
    yaw: -26,
    dur: 2.8,
    base: { ...STAND, foot: [0, 0.19, 0], toe: 16, knee: [1, 0.35, 0], arm: [2, 14, 10], grip: [1, -0.1, 0] },
    keys: [
      [0, {}],
      [0.42, { pel: [-0.26, 0.5], lean: 36, head: 14, bend: -6, arm: [34, 16, 6] }],
      [0.5, { pel: [-0.26, 0.5], lean: 36, head: 14, bend: -6, arm: [34, 16, 6] }],
      [0.88, {}]
    ]
  },
  ausfall_seite: {
    de: 'Seitliche Ausfallschritte',
    hold: 'goblet',
    frame: 'torso',
    yaw: 40,
    dur: 4.4,
    reps: 3,
    base: { ...STAND, foot: [0, 0.42, 0], toe: 16, knee: [1, 0.5, 0], hand: [0.29, 0.115, -0.1], elb: [0.1, 0.35, -1], grip: [0, 0, 1] },
    f(ph) {
      const s = Math.sin(2 * Math.PI * ph),
        a = Math.abs(s) ** 1.5;
      return { side: 0.25 * Math.sign(s) * a, pel: [-0.2 * a, 0.9 - 0.33 * a], lean: 3 + 22 * a, head: 8 * a, bend: -4 * a };
    }
  },
  farmers: {
    de: 'Farmer’s Walk',
    hold: 'db',
    yaw: 0,
    dur: 1,
    route: 3,
    base: { ...STAND, arm: [2, 13, 12], grip: [1, -0.1, 0] },
    keys: [
      [0, {}],
      [0.5, {}]
    ]
  },
  // ---- box
  boxsprung: {
    de: 'Boxsprung',
    item: 'sprungbox',
    pos: [1.42, 0.5],
    yaw: 180,
    dur: 3.6,
    sides: 4,
    at: [1.42, 0.5, 180],
    own: true,
    reps: 5,
    flow: false,
    base: { ...STAND, foot: [0, 0.15, 0], toe: 4, knee: [1, 0.25, 0.2], elb: [-1, 0.3, -0.2] },
    keys: [
      [0, { pel: [0, 0.965], arm: [4, 10, 14] }],
      [0.1, { pel: [-0.2, 0.6], lean: 46, head: 22, bend: 6, arm: [-34, 10, 20] }],
      [0.15, { pel: [-0.18, 0.58], lean: 46, head: 22, bend: 6, arm: [-18, 10, 22] }],
      [0.215, { pel: [0.14, 1.12], lean: 14, head: 4, arm: [44, 12, 40], foot: [0.02, 0.15, 0.12], pitch: 38 }],
      [0.3, { air: 1, pel: [0.6, 1.52], lean: 24, head: 10, arm: [80, 14, 40], foot: [0.62, 0.16, 0.92], pitch: 6 }],
      [0.365, { pel: [0.76, BOX.h + 0.62], lean: 38, head: 16, arm: [64, 14, 50], foot: [0.92, 0.16, BOX.h], pitch: 0 }],
      [0.4, { pel: [0.76, BOX.h + 0.6], lean: 38, head: 16, arm: [50, 14, 50], foot: [0.92, 0.16, BOX.h] }],
      [0.52, { pel: [0.92, BOX.h + 0.965], lean: 2, arm: [4, 10, 14], foot: [0.92, 0.16, BOX.h] }],
      [0.62, { pel: [0.92, BOX.h + 0.965], lean: 2, arm: [4, 10, 14], foot: [0.92, 0.16, BOX.h] }],
      [0.7, { pel: [0.78, BOX.h + 0.72], lean: 26, head: 14, arm: [-20, 12, 30], foot: [0.9, 0.16, BOX.h] }],
      [0.775, { air: 1, pel: [0.32, 1.42], lean: 14, head: 12, arm: [34, 16, 40], foot: [0.4, 0.16, 0.66], pitch: 14 }],
      [0.85, { pel: [-0.04, 0.74], lean: 32, head: 16, arm: [20, 14, 40], foot: [0.02, 0.15, 0] }],
      [0.88, { pel: [-0.06, 0.7], lean: 34, head: 16, arm: [10, 14, 40], foot: [0.0, 0.15, 0] }],
      [0.97, { pel: [0, 0.965], arm: [4, 10, 14] }]
    ]
  },
  stepup: {
    de: 'Step-up',
    item: 'sprungbox',
    pos: [1.28, 0.5],
    yaw: 180,
    dur: 2.6,
    sides: 4,
    at: [1.28, 0.5, 180],
    own: true,
    reps: 6,
    base: { ...STAND, foot: [0, 0.12, 0], toe: 4, knee: [1, 0.15, 0.2], elb: [-1, 0.3, -0.2] },
    f(ph) {
      // left foot goes first in the first half, right foot in the second
      return stepPose(ph, 1);
    }
  },
  liegestuetz_box: {
    de: 'Liegestütz an der Box',
    item: 'sprungbox',
    pos: [1.62, 0.5],
    yaw: 180,
    dur: 2.1,
    sides: 4,
    at: [1.42, 0.5, 180],
    own: true,
    mid: [{ pel: [-0.02, 0.8], lean: 46, head: 20, foot: [-0.1, 0.13, 0], hand: [0.8, 0.26, 0.66], elb: [-0.5, 0.7, 0], grip: [0.3, 1, 0] }],
    base: {
      foot: [-0.34, 0.11, 0.07],
      pitch: 48,
      toe: 0,
      knee: [0.6, 0.05, -0.4],
      hand: [0.82, 0.27, 0.63],
      elb: [-0.6, 0.9, 0],
      grip: [0.3, 1, 0]
    },
    keys: [
      [0, { pel: [0.2, 0.8], lean: 38, head: 26 }],
      [0.42, { pel: [0.335, 0.665], lean: 51, head: 36 }],
      [0.48, { pel: [0.335, 0.665], lean: 51, head: 36 }],
      [0.88, { pel: [0.2, 0.8], lean: 38, head: 26 }]
    ]
  },
  // ---- kettlebell
  kb_swing: {
    de: 'Kettlebell-Swing',
    hold: 'kb',
    yaw: -28,
    dur: 1.5,
    need: ['kettlebells'],
    base: { ...STAND, foot: [0, 0.24, 0], toe: 14, knee: [1, 0.35, 0.1], elb: [-0.4, 0.5, -0.5], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [-0.3, 0.74], lean: 66, head: 34, bend: -4, hand: [-0.18, 0.04, 0.62] }],
      [0.08, { pel: [-0.3, 0.74], lean: 66, head: 34, bend: -4, hand: [-0.2, 0.04, 0.63] }],
      [0.28, { pel: [-0.02, 0.955], lean: 4, head: 2, hand: [0.52, 0.04, 1.1] }],
      [0.46, { pel: [0.03, 0.965], lean: -5, head: 0, bend: -3, hand: [0.72, 0.04, 1.52] }],
      [0.54, { pel: [0.03, 0.965], lean: -5, head: 0, bend: -3, hand: [0.72, 0.04, 1.53] }],
      [0.76, { pel: [-0.04, 0.95], lean: 12, head: 6, hand: [0.5, 0.04, 1.02] }]
    ]
  },
  kb_goblet: {
    de: 'Kettlebell-Kniebeuge',
    hold: 'kbg',
    yaw: 34,
    dur: 3.0,
    need: ['kettlebells'],
    frame: 'torso',
    base: { ...STAND, foot: [0, 0.24, 0], toe: 24, knee: [1, 0.6, 0], hand: [0.27, 0.1, -0.06], elb: [0.1, 0.5, -1], grip: [0, 0.3, 1] },
    keys: [
      [0, { pel: [0, 0.955], lean: 2 }],
      [0.42, { pel: [-0.22, 0.47], lean: 24, head: 6, bend: -5 }],
      [0.5, { pel: [-0.22, 0.47], lean: 24, head: 6, bend: -5 }],
      [0.86, { pel: [0, 0.955], lean: 2 }]
    ]
  },
  kb_heben: {
    de: 'Kettlebell-Kreuzheben',
    hold: 'kb',
    yaw: -30,
    dur: 2.8,
    need: ['kettlebells'],
    base: { ...STAND, foot: [0, 0.22, 0], toe: 16, knee: [1, 0.4, 0], elb: [-0.5, 0.5, 0], grip: [0, 1, 0] },
    keys: [
      [0, { hand: [0.15, 0.04, 0.86], lean: 1 }],
      [0.42, { pel: [-0.27, 0.62], lean: 54, head: 28, bend: -4, hand: [0.14, 0.04, 0.47] }],
      [0.48, { pel: [-0.27, 0.62], lean: 54, head: 28, bend: -4, hand: [0.14, 0.04, 0.47] }],
      [0.9, { hand: [0.15, 0.04, 0.86], lean: 1 }]
    ]
  },
  kb_press: {
    de: 'Kettlebell-Drücken',
    hold: 'kb1',
    yaw: 30,
    dur: 2.6,
    need: ['kettlebells'],
    rackKb: /* direction from the ball to the handle */ J => {
      const k = Math.max(0, Math.min(1, (J.sd[-1].w[2] - J.shc[2]) / 0.5));
      return [0, 1, 2].map(i => J.l2[i] * (0.75 - 0.4 * k) + J.fr[i] * 0.8 * k + (i === 2 ? 0.85 - 0.4 * k : 0));
    },
    base: { ...STAND, foot: [0, 0.19, 0] },
    f(ph) {
      const k = keyed(ph, [
        [0, 0],
        [0.38, 1],
        [0.5, 1],
        [0.9, 0],
        [1, 0]
      ]);
      return {
        lean: -2 * k,
        twist: 4 * k,
        arm: [-4, 16, 14],
        sd: {
          1: { arm: [-4, 18 + 10 * k, 14] },
          [-1]: {
            hand: [lerp(0.17, 0.02, k), lerp(0.27, 0.28, k) + 0.06 * Math.sin(Math.PI * k), lerp(1.5, 2.25, k)],
            elb: [0.3 * (1 - k), 0.3 + 0.7 * k, -1],
            grip: [lerp(1, 0, k), lerp(0.15, 1, k), 0]
          }
        }
      };
    }
  },
  kb_rudern: {
    de: 'Kettlebell-Rudern',
    hold: 'kb1',
    yaw: 50,
    dur: 2.0,
    need: ['kettlebells'],
    base: { ...BENT, foot: [0, 0.16, 0] },
    f(ph) {
      const k = keyed(ph, [
        [0, 0],
        [0.36, 1],
        [0.46, 1],
        [0.92, 0],
        [1, 0]
      ]);
      return {
        twist: 6 - 14 * k,
        arm: [0, 0, 0],
        sd: {
          1: { foot: [0.2, 0.15, 0], hand: [0.2, 0.16, 0.64], elb: [-0.6, 0.8, 0.2], grip: [0, 1, 0] },
          [-1]: {
            foot: [-0.22, 0.15, 0.02],
            pitch: 14,
            hand: [lerp(0.32, 0.04, k), lerp(0.22, 0.3, k), lerp(0.6, 0.98, k)],
            elb: [-0.6, 0.25, 1],
            grip: [1, 0, 0]
          }
        }
      };
    }
  },
  kb_halo: {
    de: 'Kettlebell-Halo',
    hold: 'kb',
    yaw: 38,
    dur: 3.0,
    reps: 4,
    need: ['kettlebells'],
    rackKb: () => [0, 0, 1],
    base: { ...STAND, foot: [0, 0.18, 0] },
    f(ph) {
      const a = 2 * Math.PI * ph,
        c = Math.cos(a),
        s = Math.sin(a),
        x = 0.33 * c - 0.01,
        y = 0.3 * s,
        z = 1.56 + 0.1 * (1 - c) + 0.04 * Math.abs(s);
      return {
        lean: 1 - 3 * (1 - c),
        bend: -2 + 2 * c,
        arm: [0, 0, 0],
        sd: {
          1: { hand: [x, y + 0.045, z], elb: [c < 0 ? 0.5 : 0.1, 1, -0.4 - 0.6 * c], grip: [0, 1, 0] },
          [-1]: { hand: [x, -y + 0.045, z], elb: [c < 0 ? 0.5 : 0.1, 1, -0.4 - 0.6 * c], grip: [0, 1, 0] }
        }
      };
    }
  },
  // ---- cable
  trizeps_kabel: {
    de: 'Trizepsdrücken am Kabel',
    item: 'kabelzug',
    hold: 'rope',
    pulley: [2.3, 1.4],
    use: [1, 0],
    pos: [1.02, CABLE.y + 0.1],
    yaw: 180,
    dur: 2.0,
    at: [1.02, CABLE.y + 0.22, 180],
    own: true,
    base: { ...STAND, foot: [0, 0.13, 0], lean: 13, head: 6, elb: [-1, 0.1, -0.2], grip: [0, 1, 0] },
    keys: [
      [0, { arm: [4, 7, 116] }],
      [0.36, { arm: [-2, 7, 12] }],
      [0.46, { arm: [-2, 7, 12] }],
      [0.94, { arm: [4, 7, 116] }]
    ]
  },
  kabel_fliegende: {
    de: 'Fliegende am Kabelzug',
    item: 'kabelzug',
    hold: 'handles',
    pulley: [2.1, 2.1],
    use: [1, 1],
    pos: [1.5, 1.22],
    yaw: 90,
    dur: 2.6,
    at: [1.5, 1.3, 90],
    base: { ...STAND, foot: [0, 0.15, 0], pel: [0, 0.955], lean: 16, head: 8, elb: [-0.6, 1, 0.1], grip: [0, 0, 1] },
    keys: [
      [0, { hand: [0.1, 0.8, 1.4], bend: -6 }],
      [0.38, { hand: [0.56, 0.09, 1.12], bend: 6 }],
      [0.48, { hand: [0.56, 0.09, 1.12], bend: 6 }],
      [0.94, { hand: [0.1, 0.8, 1.4], bend: -6 }]
    ]
  },
  facepull: {
    de: 'Face Pull',
    item: 'kabelzug',
    hold: 'rope',
    pulley: [1.75, 1.4],
    use: [1, 0],
    pos: [1.42, CABLE.y + 0.1],
    yaw: 180,
    dur: 2.0,
    at: [1.42, CABLE.y + 0.22, 180],
    own: true,
    base: { ...STAND, foot: [0, 0.16, 0], grip: [0, 0, 1], elb: [-0.3, 1, 0.15] },
    keys: [
      [0, { hand: [0.7, 0.09, 1.62], lean: 2 }],
      [0.36, { hand: [0.2, 0.3, 1.74], lean: -7, bend: -6 }],
      [0.46, { hand: [0.2, 0.3, 1.74], lean: -7, bend: -6 }],
      [0.94, { hand: [0.7, 0.09, 1.62], lean: 2 }]
    ]
  },
  kabel_curl: {
    de: 'Bizepscurl am Kabel',
    item: 'kabelzug',
    hold: 'rope',
    pulley: [0.35, 1.4],
    use: [1, 0],
    pos: [1.1, CABLE.y + 0.1],
    yaw: 180,
    dur: 2.1,
    at: [1.1, CABLE.y + 0.22, 180],
    own: true,
    base: { ...STAND, foot: [0, 0.15, 0], lean: -4, elb: [-1, 0.15, -0.4], grip: [0, 0, 1] },
    keys: [
      [0, { hand: [0.22, 0.09, 0.9] }],
      [0.38, { hand: [0.3, 0.09, 1.48], bend: -4 }],
      [0.46, { hand: [0.3, 0.09, 1.48], bend: -4 }],
      [0.94, { hand: [0.22, 0.09, 0.9] }]
    ]
  },
  kabel_rudern: {
    de: 'Rudern am Kabel',
    item: 'kabelzug',
    hold: 'rope',
    pulley: [1.05, 1.4],
    use: [1, 0],
    pos: [1.6, CABLE.y + 0.1],
    yaw: 180,
    dur: 2.1,
    at: [1.6, CABLE.y + 0.22, 180],
    own: true,
    base: { ...STAND, foot: [0.04, 0.19, 0], knee: [1, 0.3, 0], pel: [-0.14, 0.84], elb: [-1, 0.35, -0.1], grip: [0, 0, 1] },
    keys: [
      [0, { hand: [0.62, 0.09, 1.18], lean: 16, head: 4, bend: 4 }],
      [0.38, { hand: [0.1, 0.2, 1.1], lean: 0, bend: -6 }],
      [0.46, { hand: [0.1, 0.2, 1.1], lean: 0, bend: -6 }],
      [0.94, { hand: [0.62, 0.09, 1.18], lean: 16, head: 4, bend: 4 }]
    ]
  },
  holzhacker: {
    de: 'Holzhacker am Kabel',
    item: 'kabelzug',
    hold: 'rope',
    pulley: [2.1, 1.4],
    use: [1, 0],
    pos: [1.35, CABLE.y + 0.06],
    yaw: 90,
    dur: 2.6,
    at: [1.35, CABLE.y + 0.24, 90],
    own: true,
    base: { ...STAND, foot: [0, 0.25, 0], toe: 14, knee: [1, 0.4, 0], grip: [0, 0, 1] },
    f(ph) {
      const k = keyed(ph, [
          [0, 0],
          [0.36, 1],
          [0.46, 1],
          [0.94, 0],
          [1, 0]
        ]),
        x = 0.28 + 0.2 * Math.sin(Math.PI * k),
        y = lerp(0.4, -0.38, k),
        z = lerp(1.8, 0.82, k),
        t = lerp(34, -34, k);
      return {
        pel: [-0.05 * k, 0.955 - 0.09 * k],
        side: lerp(0.05, -0.05, k),
        lean: 4 + 14 * k,
        twist: t,
        head: 4 + 4 * k,
        arm: [0, 0, 0],
        sd: { 1: { hand: [x, y + 0.05, z], elb: [-0.2, 0.6, -0.8] }, [-1]: { hand: [x, -y + 0.05, z], elb: [-0.2, 0.6, -0.8] } }
      };
    }
  },
  kabel_seitheben: {
    de: 'Seitheben am Kabel',
    item: 'kabelzug',
    hold: 'handles',
    pulley: [0.35, 1.4],
    use: [1, 0],
    cross: true,
    pos: [1.25, 0.56],
    yaw: 90,
    dur: 2.2,
    at: [1.25, 0.62, 90],
    own: true,
    base: { ...STAND },
    f(ph) {
      const k = keyed(ph, [
        [0, 0],
        [0.38, 1],
        [0.48, 1],
        [0.94, 0],
        [1, 0]
      ]);
      return {
        lean: 2,
        arm: [0, 0, 0],
        sd: {
          1: { hand: [0.03, 0.27, 1.02], elb: [-0.5, 1, 0], grip: [1, 0, 0] },
          [-1]: { arm: [lerp(22, 10, k), lerp(-10, 86, k), 12], grip: [1, 0, 0] }
        }
      };
    }
  },
  crossover: {
    de: 'Crossover von unten',
    item: 'kabelzug',
    hold: 'handles',
    pulley: [0.35, 0.35],
    use: [1, 1],
    pos: [1.5, 1.22],
    yaw: 90,
    dur: 2.6,
    at: [1.5, 1.3, 90],
    base: { ...STAND, foot: [0, 0.15, 0], pel: [0, 0.955], lean: 6, head: 2, elb: [-0.6, 0.8, -0.4], grip: [0, 0, 1] },
    keys: [
      [0, { hand: [0.02, 0.56, 0.98], bend: -5 }],
      [0.4, { hand: [0.5, 0.09, 1.52], bend: 4 }],
      [0.48, { hand: [0.5, 0.09, 1.52], bend: 4 }],
      [0.94, { hand: [0.02, 0.56, 0.98], bend: -5 }]
    ]
  },
  // ---- mat
  crunch: {
    de: 'Crunch',
    item: 'matte',
    pos: [1.3, 0.5],
    z0: 0.16,
    dur: 2.0,
    at: [1.42, 0.5, 0],
    own: true,
    mid: [
      {
        pel: [-0.1, 0.42],
        lean: 44,
        head: 20,
        bend: 12,
        foot: [0.46, 0.14, 0],
        knee: [0.6, 0.3, 1],
        hand: [-0.3, 0.34, 0.16],
        elb: [-1, 0.4, 0.2]
      },
      { pel: [0, 0.16], lean: 20, head: 14, foot: [0.46, 0.14, 0], knee: [0.4, 0.3, 1], hand: [-0.3, 0.36, 0.14], elb: [-1, 0.4, 0.4] }
    ],
    base: { pel: [0, 0.165], foot: [0.46, 0.14, 0.035], knee: [0.3, 0.2, 1], elb: [0.2, 1, 0.5], grip: [0, 0, 1] },
    keys: [
      [0, { lean: -86, head: -80, hand: [-0.72, 0.22, 0.3], bend: 0 }],
      [0.4, { lean: -58, head: -36, hand: [-0.6, 0.22, 0.55], bend: 34 }],
      [0.5, { lean: -58, head: -36, hand: [-0.6, 0.22, 0.55], bend: 34 }],
      [0.92, { lean: -86, head: -80, hand: [-0.72, 0.22, 0.3], bend: 0 }]
    ]
  },
  liegestuetz: {
    de: 'Liegestütz',
    item: 'matte',
    pos: [1.02, 0.5],
    yaw: 180,
    dur: 2.2,
    at: [1.5, 0.5, 180],
    own: true,
    mid: [
      {
        pel: [-0.22, 0.62],
        lean: 100,
        head: 60,
        bend: 20,
        foot: [-0.45, 0.11, 0],
        knee: [1, 0.1, -0.2],
        hand: [0.46, 0.3, 0.1],
        elb: [-0.6, 1, 0.3]
      }
    ],
    base: { foot: [-0.93, 0.1, 0.06], pitch: 62, toe: 0, knee: [0.2, 0.05, -1], elb: [-0.7, 0.8, 0.2], grip: [1, 0.2, 0] },
    keys: [
      [0, { pel: [-0.13, 0.5], lean: 73, head: 52, hand: [0.44, 0.33, 0.09] }],
      [0.42, { pel: [-0.1, 0.235], lean: 86, head: 64, hand: [0.44, 0.33, 0.09] }],
      [0.48, { pel: [-0.1, 0.235], lean: 86, head: 64, hand: [0.44, 0.33, 0.09] }],
      [0.88, { pel: [-0.13, 0.5], lean: 73, head: 52, hand: [0.44, 0.33, 0.09] }]
    ]
  },
  plank: {
    de: 'Unterarmstütz',
    item: 'matte',
    pos: [1.02, 0.5],
    yaw: 180,
    dur: 3.2,
    long: 11,
    at: [1.5, 0.5, 180],
    own: true,
    mid: [
      {
        pel: [-0.22, 0.6],
        lean: 100,
        head: 60,
        bend: 20,
        foot: [-0.45, 0.11, 0],
        knee: [1, 0.1, -0.2],
        hand: [0.46, 0.24, 0.1],
        elb: [-0.6, 1, 0.3]
      }
    ],
    base: {
      foot: [-0.93, 0.1, 0.06],
      pitch: 62,
      toe: 0,
      knee: [0.2, 0.05, -1],
      elb: [-0.4, 0.1, -1],
      hand: [0.74, 0.2, 0.09],
      grip: [0, 0.4, 1]
    },
    keys: [
      [0, { pel: [-0.12, 0.345], lean: 84, head: 64, bend: 3 }],
      [0.5, { pel: [-0.12, 0.37], lean: 82, head: 62, bend: 6 }]
    ]
  },
  bruecke: {
    de: 'Beckenheben',
    item: 'matte',
    pos: [1.3, 0.5],
    z0: 0.16,
    dur: 2.2,
    at: [1.42, 0.5, 0],
    own: true,
    mid: LAYDOWN,
    base: { foot: [0.44, 0.14, 0.035], knee: [0.3, 0.2, 1], hand: [-0.1, 0.32, 0.12], elb: [-0.6, 1, 0.3], grip: [1, 0, 0] },
    keys: [
      [0, { pel: [0, 0.165], lean: -89, head: -82 }],
      [0.38, { pel: [0.02, 0.47], lean: -121, head: -84, bend: -4 }],
      [0.5, { pel: [0.02, 0.47], lean: -121, head: -84, bend: -4 }],
      [0.92, { pel: [0, 0.165], lean: -89, head: -82 }]
    ]
  },
  russian_twist: {
    de: 'Russian Twist',
    item: 'matte',
    pos: [1.02, 0.5],
    z0: 0.16,
    dur: 1.9,
    reps: 8,
    at: [1.3, 0.5, 0],
    own: true,
    mid: [LAYDOWN[0]],
    base: { air: 1, pel: [0, 0.165], foot: [0.56, 0.08, 0.3], pitch: -14, toe: 0, knee: [0.3, 0.1, 1], grip: [0, 0, 1] },
    f(ph) {
      const s = Math.sin(2 * Math.PI * ph),
        t = Math.sign(s) * Math.abs(s) ** 0.7,
        y = 0.36 * t,
        x = 0.2 - 0.1 * Math.abs(t),
        z = 0.52 - 0.22 * Math.abs(t);
      return {
        lean: -36,
        head: -12,
        bend: 10,
        twist: 40 * t,
        arm: [0, 0, 0],
        sd: { 1: { hand: [x, y + 0.04, z], elb: [-0.2, 1, -0.3] }, [-1]: { hand: [x, -y + 0.04, z], elb: [-0.2, 1, -0.3] } }
      };
    }
  },
  beinheben: {
    de: 'Beinheben',
    item: 'matte',
    pos: [1.1, 0.5],
    z0: 0.16,
    dur: 2.8,
    at: [1.42, 0.5, 0],
    own: true,
    mid: LAYDOWN,
    base: {
      air: 1,
      pel: [0, 0.165],
      lean: -89,
      head: -76,
      toe: 0,
      knee: [0.2, 0.1, 1],
      hand: [-0.08, 0.3, 0.12],
      elb: [-0.6, 1, 0.3],
      grip: [1, 0, 0]
    },
    f(ph) {
      const a = (8 + 74 * (0.5 - 0.5 * Math.cos(2 * Math.PI * ph))) * RAD,
        l = 0.79;
      return { foot: [l * Math.cos(a), 0.075, 0.165 + l * Math.sin(a)], pitch: -62 - a / RAD };
    }
  },
  bergsteiger: {
    de: 'Mountain Climbers',
    item: 'matte',
    pos: [1.02, 0.5],
    yaw: 180,
    dur: 0.84,
    alt: 0.5,
    long: 11,
    flow: true,
    at: [1.5, 0.5, 180],
    own: true,
    mid: ONFLOOR,
    base: {
      air: 1,
      pel: [-0.13, 0.53],
      lean: 72,
      head: 52,
      toe: 0,
      knee: [1, 0.1, -0.2],
      elb: [-0.7, 0.8, 0.2],
      hand: [0.44, 0.3, 0.09],
      grip: [1, 0.2, 0]
    },
    keys: [
      [0, { foot: [-0.93, 0.1, 0.06], pitch: 62 }],
      [0.22, { foot: [-0.52, 0.11, 0.16], pitch: 70 }],
      [0.42, { foot: [-0.08, 0.12, 0.12], pitch: 48 }],
      [0.56, { foot: [-0.08, 0.12, 0.1], pitch: 44 }],
      [0.8, { foot: [-0.6, 0.11, 0.15], pitch: 72 }]
    ]
  },
  superman: {
    de: 'Superman',
    item: 'matte',
    pos: [0.98, 0.5],
    yaw: 180,
    z0: 0.15,
    dur: 2.6,
    at: [1.5, 0.5, 180],
    own: true,
    mid: ONFLOOR,
    base: { air: 1, pel: [0, 0.155], toe: 0, knee: [0, 0.1, -1], elb: [-0.1, 1, 0.4], grip: [0, 1, 0] },
    keys: [
      [0, { lean: 88, head: 78, hand: [1.25, 0.24, 0.1], foot: [-0.86, 0.1, 0.12], pitch: 100 }],
      [0.36, { lean: 80, head: 62, bend: -22, hand: [1.22, 0.24, 0.4], foot: [-0.82, 0.11, 0.36], pitch: 114 }],
      [0.54, { lean: 80, head: 62, bend: -22, hand: [1.22, 0.24, 0.4], foot: [-0.82, 0.11, 0.36], pitch: 114 }],
      [0.92, { lean: 88, head: 78, hand: [1.25, 0.24, 0.1], foot: [-0.86, 0.1, 0.12], pitch: 100 }]
    ]
  },
  // ---- ring
  schattenboxen: {
    de: 'Schattenboxen',
    item: 'boxring',
    hold: 'gloves',
    pos: [2.1, 1.9],
    yaw: 8,
    cam: true,
    z: RING.z,
    dur: 1.9,
    long: 14,
    at: [2.1, 1.9, 0],
    base: { ...STAND, knee: [1, 0.2, 0.1], bend: 8, grip: null },
    f: box1
  },
  haken: {
    de: 'Haken und Aufwärtshaken',
    item: 'boxring',
    hold: 'gloves',
    pos: [2.1, 1.9],
    yaw: 8,
    cam: true,
    z: RING.z,
    dur: 2.2,
    long: 13,
    at: [2.1, 1.9, 0],
    base: { ...STAND, knee: [1, 0.2, 0.1], bend: 8, grip: null },
    f: box2
  },
  ausweichen: {
    de: 'Ausweichen und Abtauchen',
    item: 'boxring',
    hold: 'gloves',
    frame: 'torso',
    pos: [2.1, 1.9],
    yaw: 8,
    cam: true,
    z: RING.z,
    dur: 1.9,
    long: 12,
    at: [2.1, 1.9, 0],
    base: { ...STAND, knee: [1, 0.3, 0.1], grip: null, hand: [0.3, 0.13, 0.1], elb: [0.1, 0.3, -1] },
    f(ph) {
      const s = Math.sin(2 * Math.PI * ph),
        d = Math.cos(2 * Math.PI * ph) ** 2;
      return {
        pel: [-0.04 * d, 0.9 - 0.24 * d],
        side: 0.17 * s,
        lean: 12 + 16 * d,
        head: 2 + 4 * d,
        bend: 8,
        twist: -22 + 16 * s,
        sd: { 1: { foot: [0.24, 0.15, 0], toe: 10 }, [-1]: { foot: [-0.24, 0.18, 0.03], pitch: 20, toe: 30 } }
      };
    }
  },
  beinarbeit: {
    de: 'Beinarbeit',
    item: 'boxring',
    hold: 'gloves',
    pos: [2.1, 1.9],
    yaw: 8,
    cam: true,
    z: RING.z,
    dur: 3.2,
    long: 13,
    at: [2.1, 1.9, 0],
    base: { ...STAND, knee: [1, 0.2, 0.1], bend: 8, grip: null },
    f: shuffle
  },
  seilspringen: {
    de: 'Seilspringen',
    item: 'boxring',
    hold: 'skip',
    pos: [2.1, 1.9],
    yaw: 20,
    cam: true,
    z: RING.z,
    dur: 0.6,
    long: 13,
    at: [2.1, 1.9, 0],
    base: { ...STAND, foot: [0, 0.08, 0], toe: 5, elb: [-0.7, 0.4, -0.6], grip: [0.2, 1, 0] },
    f(ph) {
      const p = ((ph % 1) + 1) % 1,
        h = Math.sin(Math.PI * Math.max(0, Math.min(1, (p - 0.64) / 0.36 + 0.11))),
        b = 1 - Math.abs(h);
      return {
        pel: [0, 0.935 + 0.075 * h - 0.02 * b],
        foot: [0, 0.08, 0.075 * h],
        pitch: 8 + 24 * h,
        hand: [0.12, 0.4, 0.98 + 0.05 * h],
        lean: 3
      };
    }
  },
  // ---- water, warm-up
  trinken: {
    de: 'Trinkpause',
    item: 'wasserspender',
    hold: 'cup',
    pos: [0.5, 1.22],
    yaw: -90,
    dur: 7.0,
    reps: 1,
    at: [0.5, 1.22, -90],
    own: true,
    pause: true,
    base: { ...STAND, foot: [0, 0.13, 0] },
    f: drink
  },
  hampelmann: {
    de: 'Hampelmann',
    yaw: 45,
    dur: 1.0,
    warm: true,
    reps: 14,
    base: { ...STAND, knee: [1, 0.2, 0.1] },
    f(ph) {
      const u = 0.5 - 0.5 * Math.cos(2 * Math.PI * ph),
        hop = Math.abs(Math.sin(2 * Math.PI * ph));
      return {
        pel: [0, 0.925 + 0.06 * hop - 0.03 * u],
        foot: [0, 0.1 + 0.26 * u, 0.055 * hop],
        pitch: 24 * hop,
        arm: [2, 12 + 150 * u, 14 + 10 * hop],
        toe: 8 + 6 * u
      };
    }
  },
  armkreisen: {
    de: 'Armkreisen',
    yaw: 40,
    dur: 1.4,
    warm: true,
    reps: 7,
    base: { ...STAND },
    f(ph) {
      const a = 2 * Math.PI * ph;
      return { hand: [0.34 * Math.sin(a), 0.92, 1.62 + 0.22 * Math.cos(a)], elb: [-0.6, 0.1, -1], bend: 3 * Math.sin(a) };
    }
  },
  dehnen: {
    de: 'Dehnen',
    yaw: -35,
    dur: 5.0,
    warm: true,
    reps: 2,
    base: { ...STAND, foot: [0, 0.13, 0] },
    keys: [
      [0, { hand: [0.16, 0.34, 0.86] }],
      [0.2, { hand: [0.05, 0.12, 2.24], lean: -7, head: -16, bend: -10 }],
      [0.3, { hand: [0.05, 0.12, 2.24], lean: -7, head: -16, bend: -10 }],
      [0.58, { hand: [0.42, 0.12, 0.24], pel: [-0.2, 0.93], lean: 104, head: 92, bend: 34 }],
      [0.76, { hand: [0.42, 0.12, 0.18], pel: [-0.2, 0.93], lean: 108, head: 96, bend: 36 }],
      [0.96, { hand: [0.16, 0.34, 0.86] }]
    ]
  },
  kniebeuge_frei: {
    de: 'Kniebeuge ohne Gewicht',
    yaw: 36,
    dur: 2.6,
    warm: true,
    reps: 6,
    base: { ...STAND, foot: [0, 0.22, 0], toe: 20, knee: [1, 0.45, 0], elb: [-0.3, 0.8, -0.6], grip: [0, 1, 0] },
    keys: [
      [0, { pel: [0, 0.96], hand: [0.22, 0.26, 0.92] }],
      [0.42, { pel: [-0.26, 0.5], lean: 34, head: 10, bend: -6, hand: [0.62, 0.22, 1.1] }],
      [0.5, { pel: [-0.26, 0.5], lean: 34, head: 10, bend: -6, hand: [0.62, 0.22, 1.1] }],
      [0.9, { pel: [0, 0.96], hand: [0.22, 0.26, 0.92] }]
    ]
  }
};
// ---- poses from functions; `sd` replaces values of one side: { 1: left, [-1]: right }
const lerp = (a, b, t) => a + (b - a) * t,
  sm = t => {
    t = Math.max(0, Math.min(1, t));
    return t * t * (3 - 2 * t);
  };
function keyed(ph, list) {
  let i = 0;
  while (i < list.length - 1 && list[i + 1][0] <= ph) i++;
  const [a, A] = list[i],
    [b, B] = list[Math.min(list.length - 1, i + 1)],
    t = b > a ? sm((ph - a) / (b - a)) : 0;
  return Array.isArray(A) ? A.map((v, k) => lerp(v, B[k], t)) : lerp(A, B, t);
}
function lunge(ph) {
  // backwards, first the left leg, then the right one
  const h = (ph * 2) % 1,
    g = ph % 1 < 0.5 ? 1 : -1,
    u = keyed(h, [
      [0, 0],
      [0.03, 0],
      [0.27, 1],
      [0.64, 1],
      [0.9, 0],
      [1, 0]
    ]),
    d = keyed(h, [
      [0, 0],
      [0.1, 0.05],
      [0.42, 1],
      [0.48, 1],
      [0.8, 0.08],
      [0.94, 0],
      [1, 0]
    ]),
    air = Math.sin(Math.PI * u) * 0.07;
  return {
    pel: [-0.3 * d, 0.965 - 0.4 * d],
    lean: 2 + 9 * d,
    head: 3 * d,
    sd: {
      [g]: { foot: [-0.72 * u, 0.13, 0.115 * u + air], pitch: 50 * u, toe: 2, knee: [1, 0.05, -0.3] },
      [-g]: { foot: [0, 0.13, 0], toe: 4 }
    }
  };
}
function stepPose(ph) {
  const h = BOX.h,
    X = 0.74; // up left, up right, down left, down right
  const L = keyed(ph, [
      [0, [0, 0]],
      [0.05, [0, 0]],
      [0.13, [0.36, h + 0.1]],
      [0.2, [X, h]],
      [0.56, [X, h]],
      [0.64, [0.36, h + 0.06]],
      [0.74, [0, 0]],
      [1, [0, 0]]
    ]),
    R = keyed(ph, [
      [0, [0, 0]],
      [0.24, [0, 0.0]],
      [0.33, [0.34, h + 0.1]],
      [0.42, [X, h]],
      [0.76, [X, h]],
      [0.84, [0.36, h + 0.06]],
      [0.94, [0, 0]],
      [1, [0, 0]]
    ]);
  const pel = keyed(ph, [
      [0, [0, 0.965]],
      [0.18, [0.16, 0.955]],
      [0.24, [0.26, 1.0]],
      [0.38, [X - 0.02, h + 0.955]],
      [0.5, [X, h + 0.965]],
      [0.58, [X - 0.06, h + 0.93]],
      [0.74, [0.2, 1.0]],
      [0.8, [0.12, 0.965]],
      [0.94, [0, 0.965]],
      [1, [0, 0.965]]
    ]),
    lean = keyed(ph, [
      [0, 2],
      [0.2, 24],
      [0.36, 12],
      [0.48, 2],
      [0.7, 16],
      [0.94, 2],
      [1, 2]
    ]),
    s = Math.sin(2 * Math.PI * ph);
  return {
    air: 0,
    pel,
    lean,
    head: lean * 0.4,
    foot: [L[0], 0.12, L[1]],
    sd: { 1: { arm: [-16 * s, 9, 30] }, [-1]: { foot: [R[0], 0.12, R[1]], arm: [16 * s, 9, 30] } },
    arm: [0, 9, 30]
  };
}
function box1(ph) {
  // guard, jab, cross, jab-cross, hook; feet bounce in the stance
  const p = (a, b, c, d) => (ph < a || ph > d ? 0 : ph < b ? sm((ph - a) / (b - a)) : ph < c ? 1 : 1 - sm((ph - c) / (d - c))),
    jab = Math.max(p(0.04, 0.1, 0.12, 0.2), p(0.42, 0.47, 0.49, 0.55)),
    cross = Math.max(p(0.18, 0.25, 0.28, 0.38), p(0.52, 0.59, 0.62, 0.72)),
    hook = p(0.72, 0.8, 0.83, 0.95),
    b = Math.abs(Math.sin(2 * Math.PI * ph * 2)),
    tw = -26 - 12 * jab + 58 * cross - 24 * hook,
    G = [0.3, 0.17, 1.66];
  const mix3 = (a, c, t) => a.map((v, i) => lerp(v, c[i], t));
  let l = mix3(G, [0.86, 0.02, 1.66], jab),
    r = mix3([0.22, 0.2, 1.6], [0.92, -0.04, 1.66], cross);
  l = mix3(l, [0.46, -0.1, 1.66], hook);
  return {
    pel: [0.02 * jab + 0.05 * cross, 0.905 + 0.022 * b],
    lean: 9 + 5 * cross,
    head: 3,
    twist: tw,
    foot: [0.24, 0.13, 0.012 * b],
    pitch: 6 * b,
    toe: 12,
    hand: l,
    elb: hook > 0.3 ? [-0.2, 1, 0.1] : [-0.2, 0.5, -1],
    sd: { [-1]: { foot: [-0.22, 0.16, 0.012 * b], pitch: 22 + 16 * cross, toe: 34 - 30 * cross, hand: r, elb: [-0.2, 0.5, -1] } }
  };
}
function box2(ph) {
  // left uppercut, right uppercut, left hook, right hook
  const G = [0.3, 0.17, 1.66],
    Q = [0.22, 0.2, 1.6],
    l = keyed(ph, [
      [0, G],
      [0.06, [0.2, 0.24, 1.26]],
      [0.12, [0.52, 0.04, 1.72]],
      [0.15, [0.52, 0.04, 1.72]],
      [0.25, G],
      [0.5, G],
      [0.57, [0.38, 0.42, 1.58]],
      [0.63, [0.54, -0.06, 1.66]],
      [0.66, [0.54, -0.06, 1.66]],
      [0.76, G],
      [1, G]
    ]),
    r = keyed(ph, [
      [0, Q],
      [0.22, Q],
      [0.3, [0.14, 0.24, 1.22]],
      [0.37, [0.56, 0.02, 1.74]],
      [0.4, [0.56, 0.02, 1.74]],
      [0.5, Q],
      [0.72, Q],
      [0.8, [0.26, 0.46, 1.56]],
      [0.87, [0.56, -0.06, 1.66]],
      [0.9, [0.56, -0.06, 1.66]],
      [1, Q]
    ]);
  const tw = keyed(ph, [
      [0, -26],
      [0.06, -8],
      [0.12, -46],
      [0.16, -46],
      [0.25, -26],
      [0.3, -34],
      [0.37, 34],
      [0.41, 34],
      [0.5, -26],
      [0.57, -6],
      [0.63, -50],
      [0.67, -50],
      [0.76, -26],
      [0.8, -34],
      [0.87, 36],
      [0.91, 36],
      [1, -26]
    ]),
    d = keyed(ph, [
      [0, 0],
      [0.06, 1],
      [0.13, 0],
      [0.24, 0],
      [0.3, 1],
      [0.38, 0],
      [1, 0]
    ]),
    out = (a, b) => (ph > a && ph < b ? 1 : 0),
    c = keyed(ph, [
      [0, 0],
      [0.3, 0],
      [0.37, 1],
      [0.5, 0],
      [0.8, 0],
      [0.87, 1],
      [1, 0]
    ]);
  return {
    pel: [0.03 * c, 0.905 - 0.09 * d],
    lean: 10 + 4 * d,
    head: 3,
    twist: tw,
    foot: [0.24, 0.13, 0],
    toe: 12,
    hand: l,
    elb: out(0.52, 0.74) ? [-0.2, 1, 0.1] : [-0.2, 0.4, -1],
    sd: {
      [-1]: {
        foot: [-0.22, 0.16, 0],
        pitch: 20 + 18 * c,
        toe: 34 - 28 * c,
        hand: r,
        elb: out(0.75, 0.97) ? [-0.2, 1, 0.1] : [-0.2, 0.4, -1]
      }
    }
  };
}
function shuffle(ph) {
  // side steps in the stance: the foot on the side of the way goes first
  const P = [0, 0.24, 0.48, 0.24, 0, -0.24, -0.48, -0.24],
    n = P.length,
    q = (ph % 1) * n,
    i = Math.floor(q),
    t = q - i,
    a = P[i],
    b = P[(i + 1) % n],
    left = b > a,
    one = sm(t / 0.48),
    two = sm((t - 0.44) / 0.48),
    h = u => 0.05 * Math.sin(Math.PI * u),
    L = left ? one : two,
    R = left ? two : one,
    B = sm((t - 0.1) / 0.8);
  return {
    pel: [0, 0.895 + 0.02 * Math.sin(Math.PI * t)],
    side: lerp(a, b, B),
    lean: 9,
    head: 3,
    twist: -26,
    hand: [0.3, 0.17 + lerp(a, b, B), 1.65],
    elb: [-0.2, 0.5, -1],
    sd: {
      1: { foot: [0.22, 0.14 + lerp(a, b, L), h(L)], toe: 12, pitch: 5 },
      [-1]: { foot: [-0.22, 0.16 - lerp(a, b, R), h(R)], toe: 32, pitch: 20, hand: [0.22, 0.2 - lerp(a, b, B), 1.59], elb: [-0.2, 0.5, -1] }
    }
  };
}
function drink(ph) {
  // fill the cup, drink, put it away
  const h = keyed(ph, [
      [0, [0.12, 0.22, 0.86]],
      [0.1, [0.44, 0.1, 0.8]],
      [0.36, [0.44, 0.1, 0.8]],
      [0.48, [0.24, 0.1, 1.5]],
      [0.56, [0.215, 0.05, 1.66]],
      [0.8, [0.215, 0.05, 1.68]],
      [0.92, [0.2, 0.22, 1.1]],
      [1, [0.12, 0.22, 0.86]]
    ]),
    tilt = keyed(ph, [
      [0, 0],
      [0.5, 0],
      [0.6, 62],
      [0.78, 82],
      [0.86, 0],
      [1, 0]
    ]),
    lean = keyed(ph, [
      [0, 2],
      [0.12, 22],
      [0.34, 22],
      [0.48, 0],
      [0.6, -6],
      [0.8, -9],
      [0.92, 0],
      [1, 2]
    ]);
  return {
    lean,
    head: keyed(ph, [
      [0, 0],
      [0.12, 26],
      [0.34, 26],
      [0.5, 0],
      [0.6, -14],
      [0.78, -24],
      [0.88, 0],
      [1, 0]
    ]),
    bend: lean * 0.3,
    arm: [3, 9, 16],
    cup: ph > 0.06 && ph < 0.97 ? 1 : 0,
    fill: keyed(ph, [
      [0, 0],
      [0.14, 0],
      [0.34, 1],
      [0.58, 1],
      [0.8, 0],
      [1, 0]
    ]),
    tilt,
    sd: { 1: { hand: h, elb: [-0.4, 0.5, -1], grip: [Math.sin(-tilt * RAD), 0, Math.cos(tilt * RAD)] } }
  };
}
for (const [id, e] of Object.entries(EX)) {
  e.id = id;
  if (e.hold && ['db', 'goblet', 'one'].includes(e.hold) && !e.need) e.need = DB;
}
export { STAND, BENT, DB, keyed, sm };
