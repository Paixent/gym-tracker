// The room in any size: walls, floor, door, fixed cellar details, light. Everything is a list of flat polygons that is
// computed once per room and only drawn again (scaled) when the picture is baked. Layers: base -> shadows -> late.
import { add, mul, norm, Builder, Scene, hull2, clipBox, seed, mix, area } from './engine.js';
import { accentLine, accentFill } from './look.js';
import { H, B4, MOULD, blob, crack, inside, mould } from './dirt.js';
import {
  RENO_MATS,
  ruinWall,
  plasterCrumbs,
  ruinFloor,
  ruinEdge,
  wallMould,
  floorMould,
  rustRuns,
  boardedWindow,
  bareBulb,
  oldDoor,
  decorOf,
  webs
} from './reno.js';
export { H };
export const K0 = 33.2;
const T = 0.2;
export const FLOORS = [
  [5, 5],
  [6, 6],
  [7, 7],
  [8, 8],
  [10, 9],
  [12, 11]
].map((size, level) => ({ level, size }));
export const WALLS = [
  ['standard', 'Beton und Ziegel', 0, ['#6E7164', '#62503F'], ['#4A544F', '#56733C']],
  ['beton', 'Sichtbeton', 150, ['#6E7164', '#4C4E4A'], ['#B9BDB8', '#9BA19C']],
  ['ziegel', 'Alter Ziegel', 200, ['#6A5342', '#4D4034'], ['#E4E2DA', '#C9C7BE']],
  ['oelsockel', 'Ölsockel', 250, ['#364F29', '#77786A'], ['#56733C', '#E6E6DF']],
  ['fliesen', 'Alte Fliesen', 300, ['#A3A394', '#5E6056'], ['#F1F1EC', '#56733C']],
  ['wellblech', 'Wellblech', 400, ['#6D726C', '#7A4A2F'], ['#BCC4C6', '#939DA0']]
].map(([id, nameDe, price, colors, colorsClean]) => ({ id, nameDe, price, colors, colorsClean }));
export const FLOORINGS = [
  ['standard', 'Gummiplatten', 0, ['#434640', '#171916'], ['#38413C', '#2A312D']],
  ['estrich', 'Estrich', 200, ['#66685E', '#4A4C44'], ['#A9ADA8', '#8F948F']],
  ['holz', 'Dielen', 300, ['#5E4A32', '#3C2D1B'], ['#C39A64', '#A67F4C']],
  ['rasen', 'Kunstrasen', 350, ['#34462A', '#A3A394'], ['#4E7A3C', '#F1F1EC']],
  ['riffelblech', 'Riffelblech', 450, ['#5A5E59', '#7C7F78'], ['#A7AFB2', '#C9CFD1']]
].map(([id, nameDe, price, colors, colorsClean]) => ({ id, nameDe, price, colors, colorsClean }));
/** door in the left wall: opening, and the cell in front of it that has to stay free */
export const doorOf = ([, NY]) => ({ y0: NY - 1.95, y1: NY - 1.05, h: 2.04, y: NY - 1.5, cell: { x: 0, y: NY - 2 } });
/** lamp and pool of light for a room size */
export const lampOf = ([NX, NY]) => {
  const c = [NX * 0.56, NY * 0.5],
    s = (NX + NY) / 16;
  return {
    p: [c[0], c[1], (c[0] + c[1]) / 2 + 2.5],
    c,
    r0: 1.6 * s,
    r1: 6.8 * s,
    min: 0.46 + 0.12 * Math.max(0, Math.min(1, (s - 0.9) / 0.5)),
    s
  };
};
export const dimOf = (L, x, y) => {
  const t = Math.max(0, Math.min(1, (Math.hypot(x - L.c[0], y - L.c[1]) - L.r0) / (L.r1 - L.r0)));
  return (L.f || 1) * (1 - (1 - L.min) * t * t * (3 - 2 * t));
};

const FL = (x, y) => [x, y, 0],
  WX = (y, z) => [0, y, z],
  WY = (x, z) => [x, 0, z];
// ---- walls: every painter covers one wall of length n. q(pts, colour, alpha) clips to the wall. c = { r, clean, ac, right }
const WALL = {
  beton(q, n, c) {
    const { r, clean } = c,
      m = Math.max(3, Math.round(n / 1.6)),
      PW = n / m,
      PH = H / 3,
      base = clean ? '#B4B9B4' : '#6E7164',
      hi = clean ? '#CDD1CC' : '#83857A',
      lo = clean ? '#9CA29D' : '#22241E',
      line = clean ? '#858B86' : '#1D1F1A';
    q(B4(0, 0, n, H), base);
    for (let i = 0; i < m; i++)
      for (let j = 0; j < 3; j++) {
        const k = (r() - 0.5) * 0.16,
          y0 = i * PW,
          z0 = j * PH;
        q(B4(y0, z0, y0 + PW, z0 + PH), k > 0 ? hi : lo, Math.abs(k) * (clean ? 2 : 1.6));
        if (clean) continue;
        for (let g = 1; g < 5; g++) {
          const z = z0 + (g * PH) / 5 + (r() - 0.5) * 0.02;
          q(
            [
              [y0, z],
              [y0 + PW, z + (r() - 0.5) * 0.012],
              [y0 + PW, z + 0.012],
              [y0, z + 0.012]
            ],
            '#2C2E28',
            0.3 + r() * 0.2
          );
        }
        for (let g = 0; g < 5; g++) {
          const z = z0 + r() * PH,
            y = y0 + r() * PW * 0.8,
            l = 0.1 + r() * 0.35;
          q(
            [
              [y, z],
              [y + l, z + 0.004],
              [y + l * 0.9, z + 0.016],
              [y + 0.02, z + 0.013]
            ],
            r() < 0.5 ? '#7A7C70' : '#34362E',
            0.5
          );
        }
      }
    for (let i = 1; i < m; i++) {
      q(B4(i * PW - 0.014, 0, i * PW + 0.014, H), line);
      q(B4(i * PW + 0.014, 0, i * PW + 0.026, H), clean ? '#D9DCD8' : '#7E8074', 0.4);
    }
    for (let j = 1; j < 3; j++) {
      q(B4(0, j * PH - 0.013, n, j * PH + 0.013), line);
      q(B4(0, j * PH - 0.026, n, j * PH - 0.013), clean ? '#D9DCD8' : '#7E8074', 0.35);
    }
    for (let i = 0; i < m; i++)
      for (let j = 0; j < 3; j++)
        for (const [u, v] of [
          [0.28, 0.26],
          [0.72, 0.26],
          [0.28, 0.76],
          [0.72, 0.76]
        ]) {
          const cy = (i + u) * PW,
            cz = (j + v) * PH,
            d = (R, k, a) =>
              q(
                Array.from({ length: 9 }, (_, g) => [cy + R * Math.cos(g * 0.698), cz + R * Math.sin(g * 0.698)]),
                k,
                a
              );
          d(0.045, hi, 0.5);
          d(0.03, clean ? '#7B817C' : '#141612');
          if (!clean && r() < 0.45) {
            const l = 0.2 + r() * 0.6;
            q(
              [
                [cy - 0.018, cz - 0.02],
                [cy + 0.018, cz - 0.02],
                [cy + 0.008, cz - l * 0.7],
                [cy, cz - l],
                [cy - 0.01, cz - l * 0.6]
              ],
              r() < 0.35 ? '#4E3521' : '#20261A',
              0.45
            );
          }
        }
    if (!clean) {
      for (let i = 0; i < n * 1.1; i++)
        q(blob(r, r() * n, 0.4 + r() * 2.4, 0.3 + r() * 0.5, 0.2 + r() * 0.4, 11), r() < 0.6 ? '#1E201A' : '#83857A', 0.13);
      const cr = [];
      for (let i = 0; i < n / 2.6; i++) crack(r, 0.8 + i * 2.6 + r(), 0.9 + r() * 1.2, r() < 0.5 ? -1.2 : 1.9, 1.2, 0.027, cr);
      for (const p of cr) q(p, '#12140F', 0.9);
    }
  },
  ziegel(q, n, c) {
    const { r, clean, ac, marks } = c,
      bh = 0.155,
      bl = 0.42,
      g = 0.017,
      tones = clean
        ? ['#E6E4DC', '#DFDDD5', '#EAE8E1', '#D9D7CF']
        : c.right
          ? ['#62503F', '#6A5342', '#574637', '#72604A', '#4D4034', '#605743']
          : ['#735A46', '#7B6048', '#66503E', '#806A50', '#5A4838', '#6D604A'];
    q(B4(0, 0, n, H), clean ? '#B9B7AE' : '#262420');
    const paint = marks || [];
    for (let j = 0; j < Math.ceil(H / bh); j++)
      for (let i = -1; i < n / bl; i++) {
        const x0 = Math.max(0, i * bl + ((j % 2) * bl) / 2 + g / 2),
          x1 = Math.min(n, (i + 1) * bl + ((j % 2) * bl) / 2 - g / 2),
          z0 = j * bh + g / 2,
          z1 = Math.min(H, (j + 1) * bh - g / 2);
        if (x1 - x0 < 0.03 || z1 - z0 < 0.02) continue;
        const f0 = r();
        let k = tones[Math.floor(r() * tones.length)];
        if (clean) {
          q(B4(x0, z0, x1, z1), k);
          continue;
        }
        k = mix(k, '#000000', r() * 0.18);
        if (f0 < 0.012 && z0 < 1.1) {
          q(B4(x0, z0, x1, z1), '#100E0B');
          continue;
        }
        const cut = r() < 0.13 ? 0.03 + r() * 0.05 : 0,
          w = x1 - x0;
        q(
          cut
            ? [
                [x0, z0],
                [x1 - cut, z0],
                [x1, z0 + cut * 0.8],
                [x1, z1],
                [x0, z1]
              ]
            : B4(x0, z0, x1, z1),
          k
        );
        q(B4(x0, z1 - 0.018, x1, z1), mix(k, '#C4B496', 0.22), 0.7);
        if (r() < 0.25) {
          const u = x0 + r() * w * 0.6,
            v = z0 + r() * 0.07;
          q(
            [
              [u, v],
              [u + 0.07, v + 0.01],
              [u + 0.06, v + 0.04],
              [u + 0.01, v + 0.03]
            ],
            r() < 0.5 ? '#27201A' : '#6A5A4A',
            0.7
          );
        }
        for (const s of paint) {
          const p = clipBox(s.p, x0, x1, z0, z1);
          if (p.length < 3 || Math.abs(area(p)) < 4e-4) continue;
          const f = r();
          if (f < s.miss) continue;
          q(p, mix(s.big ? accentLine(ac) : ac, f < 0.5 ? '#DCDCCB' : '#10140C', s.tone * (f < 0.5 ? 0.7 : 0.6) * r()), 0.94);
          if (f > 0.68) {
            const u = x0 + r() * w * 0.7,
              v = z0 + r() * 0.08,
              l = 0.04 + r() * 0.09,
              h = inside(
                [
                  [u, v],
                  [u + l, v + 0.012],
                  [u + l * 0.8, v + 0.045],
                  [u + l * 0.2, v + 0.03]
                ],
                x0,
                x1,
                z0,
                z1
              );
            if (h) q(h, k);
          }
        }
      }
    if (!clean)
      for (let i = 0; i < n * 1.2; i++)
        q(blob(r, r() * n, 0.3 + r() * 2.6, 0.35 + r() * 0.6, 0.2 + r() * 0.4, 11), r() < 0.7 ? '#0E0D09' : '#857A62', 0.12);
  },
  oelsockel(q, n, c) {
    // plaster with a coat of old oil paint up to the shoulder
    const { r, clean, ac } = c,
      z = 1.36,
      top = clean ? '#E4E4DD' : '#77786A',
      lo = clean ? ac : mix(accentFill(ac), ac, 0.35);
    q(B4(0, 0, n, H), top);
    q(B4(0, 0, n, z), lo);
    q(B4(0, z, n, z + 0.05), clean ? mix(ac, '#000000', 0.3) : '#14170F');
    if (clean) {
      q(B4(0, z - 0.12, n, z - 0.07), mix(ac, '#ffffff', 0.45));
      return;
    }
    for (let i = 0; i < n * 2.2; i++)
      q(blob(r, r() * n, z + 0.2 + r() * 1.5, 0.3 + r() * 0.5, 0.2 + r() * 0.35, 11), r() < 0.6 ? '#3B3D33' : '#93947F', 0.16);
    for (let i = 0; i < n * 3; i++) {
      const x = r() * n,
        l = 0.2 + r() * 0.5;
      q(
        [
          [x, 0.1 + r() * 1.1],
          [x + l, 0.12 + r() * 1.1],
          [x + l * 0.9, 0.2 + r() * 1.1]
        ],
        mix(ac, '#DCDCCB', 0.3),
        0.1
      );
    }
    for (let i = 0; i < n * 1.5; i++) {
      const x = r() * n,
        y = 0.1 + r() * (z - 0.2),
        s = 0.05 + r() * r() * 0.26,
        b = blob(r, x, y, s, s * 0.7, 10, 0.5);
      q(
        b.map(([a, d]) => [a + 0.012, Math.min(z, d + 0.014)]),
        mix(ac, '#DCDCCB', 0.4),
        0.8
      );
      q(
        b.map(([a, d]) => [a, Math.min(z, d)]),
        '#7C7D6D'
      );
      if (s > 0.16) q(blob(r, x, y, s * 0.5, s * 0.32, 8, 0.5), '#5B4A3A');
    }
    q(B4(0, z - 0.02, n, z), mix(ac, '#DCDCCB', 0.35), 0.5);
    const cr = [];
    for (let i = 0; i < n / 2.4; i++) crack(r, 0.5 + i * 2.4 + r(), 2.7, -1.4, 1.3, 0.022, cr);
    for (const p of cr) q(p, '#2A2B22', 0.9);
  },
  fliesen(q, n, c) {
    const { r, clean, ac } = c,
      s = clean ? [0.4, 0.2] : [0.26, 0.26],
      top = clean ? H : 2.21,
      g = 0.01;
    q(B4(0, 0, n, H), clean ? '#CFCFC9' : '#5B5D52');
    if (!clean) {
      for (let i = 0; i < n * 1.4; i++)
        q(blob(r, r() * n, 2.3 + r() * 0.8, 0.3 + r() * 0.4, 0.2 + r() * 0.3, 11), r() < 0.6 ? '#2A2C24' : '#7B7D6E', 0.2);
      q(B4(0, 0, n, top), '#23251D');
    }
    for (let j = 0; j < Math.ceil(top / s[1]); j++)
      for (let i = -1; i < n / s[0]; i++) {
        const o = clean && j % 2 ? s[0] / 2 : 0,
          x0 = Math.max(0, i * s[0] + o + g),
          x1 = Math.min(n, (i + 1) * s[0] + o - g),
          z0 = j * s[1] + g,
          z1 = Math.min(top, (j + 1) * s[1] - g);
        if (x1 - x0 < 0.03 || z1 - z0 < 0.02) continue;
        const f = r(),
          row = clean ? j === 7 : j === 6;
        if (clean) {
          q(B4(x0, z0, x1, z1), row ? ac : f < 0.5 ? '#F3F3EE' : '#ECECE6');
          continue;
        }
        if (f < 0.045) {
          q(B4(x0, z0, x1, z1), f < 0.02 ? '#3A3B31' : '#565749');
          continue;
        }
        const k = row ? mix(accentFill(ac), ac, 0.5 * r() + 0.3) : mix('#A3A394', f < 0.5 ? '#5C6048' : '#B9B9A8', r() * 0.45);
        q(B4(x0, z0, x1, z1), k);
        q(
          [
            [x0, z1 - 0.03],
            [x0, z1],
            [x1, z1],
            [x1, z1 - 0.015]
          ],
          '#D3D3C2',
          0.28
        );
        if (f > 0.93) {
          const a = x0 + r() * 0.1;
          q(
            [
              [a, z0],
              [a + 0.012, z0],
              [x1 - 0.02, z1],
              [x1 - 0.035, z1]
            ],
            '#26281F',
            0.9
          );
        } else if (f > 0.88)
          q(
            [
              [x0, z0],
              [x0 + 0.09, z0],
              [x0, z0 + 0.07]
            ],
            '#23251D'
          );
      }
    if (!clean)
      for (let i = 0; i < n * 2; i++) {
        const x = r() * n,
          l = 0.3 + r() * 1.1,
          w = 0.03 + r() * 0.04;
        q(
          [
            [x - w, top],
            [x + w, top],
            [x + w * 0.4, top - l * 0.7],
            [x, top - l],
            [x - w * 0.6, top - l * 0.6]
          ],
          '#3E4A26',
          0.3
        );
      }
  },
  wellblech(q, n, c) {
    const { r, clean } = c,
      w = 0.17,
      A = clean ? ['#C7CED0', '#AFB8BB', '#949EA2', '#E2E7E8'] : ['#777C75', '#5A5F59', '#383C37', '#969A90'];
    q(B4(0, 0, n, H), A[1]);
    for (let x = 0; x < n; x += w) {
      q(B4(x, 0, x + w * 0.3, H), A[2]);
      q(B4(x + w * 0.3, 0, x + w * 0.42, H), A[1]);
      q(B4(x + w * 0.42, 0, x + w * 0.82, H), A[0]);
      q(B4(x + w * 0.5, 0, x + w * 0.6, H), A[3], 0.7);
    }
    for (const z of [1.02, 2.06]) {
      q(B4(0, z - 0.02, n, z), clean ? '#7E888C' : '#1B1E1A', 0.8);
      for (let x = w * 0.62; x < n; x += w * 3)
        q(
          Array.from({ length: 7 }, (_, i) => [x + 0.018 * Math.cos(i * 0.9), z + 0.05 + 0.018 * Math.sin(i * 0.9)]),
          clean ? '#7E888C' : '#22251F'
        );
    }
    if (!clean) {
      for (let i = 0; i < n * 7; i++) {
        const j = Math.floor((r() * n) / w),
          x = j * w + w * (0.05 + r() * 0.3),
          top = r() < 0.5 ? 1.02 : r() < 0.5 ? 2.06 : H,
          l = 0.15 + r() * r() * 1.1,
          v = 0.02 + r() * 0.05;
        q(
          [
            [x - v, top],
            [x + v, top],
            [x + v * 0.5, top - l * 0.7],
            [x, top - l],
            [x - v * 0.6, top - l * 0.5]
          ],
          r() < 0.5 ? '#6B3F27' : '#4B2D1C',
          0.55
        );
      }
      for (let i = 0; i < n * 2; i++)
        q(blob(r, r() * n, r() * 0.5, 0.2 + r() * 0.4, 0.1 + r() * 0.22, 11, 0.5), r() < 0.6 ? '#5F3823' : '#3C2417', 0.55);
      for (let i = 0; i < n * 0.8; i++) q(blob(r, r() * n, 0.8 + r() * 1.8, 0.15 + r() * 0.3, 0.1 + r() * 0.2, 9, 0.5), '#1A1D18', 0.25);
    }
  }
};
// ---- floors
const FLOOR = {
  standard(P, X, Y, c) {
    const { r, clean, ac } = c;
    P(B4(0, 0, X, Y), clean ? '#38413C' : '#171916');
    if (clean) {
      for (let x = 0; x < X; x++) for (let y = 0; y < Y; y++) if ((x + y) % 2) P(B4(x, y, x + 1, y + 1), '#343C38');
      for (let i = 0; i < X * Y * 8; i++) {
        const x = 0.06 + r() * (X - 0.2),
          y = 0.06 + r() * (Y - 0.2),
          s = 0.02 + r() * 0.026;
        P(
          [
            [x, y],
            [x + s, y + s * 0.3],
            [x + s * 0.7, y + s]
          ],
          i % 4 ? '#4B5650' : mix(ac, '#ffffff', 0.1)
        );
      }
      for (let i = 1; i < X; i++) P(B4(i - 0.015, 0, i + 0.015, Y), '#2A312D');
      for (let i = 1; i < Y; i++) P(B4(0, i - 0.015, X, i + 0.015), '#2A312D');
      return;
    }
    for (let x = 0; x < X; x++)
      for (let y = 0; y < Y; y++) {
        const k = r(),
          col = mix('#434640', k < 0.5 ? '#000000' : '#74776E', Math.abs(k - 0.5) * 0.22),
          g = 0.018,
          cx = r() < 0.09 ? 0.1 + r() * 0.1 : 0,
          q = B4(x + g, y + g, x + 1 - g, y + 1 - g);
        if (cx) {
          const w = Math.floor(r() * 4),
            A = q[(w + 3) % 4],
            B = q[w],
            D = q[(w + 1) % 4],
            e = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t];
          P(q, '#5E6056');
          q.splice(w, 1, e(B, A, cx), e(e(B, A, cx * 0.4), e(B, D, cx * 0.5), 0.5), e(B, D, cx * 0.8));
        }
        P(q, col);
      }
    for (let i = 0; i < X * Y * 13; i++) {
      const x = 0.05 + r() * (X - 0.12),
        y = 0.05 + r() * (Y - 0.12),
        s = 0.014 + r() * 0.022;
      P(
        [
          [x, y],
          [x + s, y + s * 0.3],
          [x + s * 0.7, y + s]
        ],
        i % 9 === 0 ? mix(ac, '#101410', 0.2) : i % 3 ? '#5E6259' : '#242622'
      );
    }
  },
  estrich(P, X, Y, c) {
    const { r, clean, ac } = c;
    P(B4(0, 0, X, Y), clean ? '#A9ADA8' : '#575A50');
    for (let i = 0; i < X * Y * 0.8; i++)
      P(
        blob(r, r() * X, r() * Y, 0.4 + r() * 0.9, 0.3 + r() * 0.7, 13, 0.35),
        clean ? (r() < 0.5 ? '#B4B8B3' : '#9FA49F') : r() < 0.55 ? '#42443B' : '#6F7265',
        clean ? 0.35 : 0.28
      );
    for (let i = 0; i < X * Y * 4; i++) {
      const x = r() * X,
        y = r() * Y,
        s = 0.01 + r() * 0.025;
      P(
        [
          [x, y],
          [x + s, y + s * 0.3],
          [x + s * 0.6, y + s]
        ],
        clean ? '#8F948F' : r() < 0.5 ? '#33352D' : '#7E8173',
        0.7
      );
    }
    for (let i = 3; i < X; i += 3) P(B4(i - 0.012, 0, i + 0.012, Y), clean ? '#878C87' : '#22241D');
    for (let i = 3; i < Y; i += 3) P(B4(0, i - 0.012, X, i + 0.012), clean ? '#878C87' : '#22241D');
    if (clean) return;
    const cr = [];
    for (let i = 0; i < (X * Y) / 9; i++) crack(r, r() * X, r() * Y, r() * 6.28, 1.1 + r() * 1.3, 0.026, cr);
    for (const p of cr) P(p, '#1E2019', 0.9);
    for (const [x0, y0, x1, y1] of [
      [0.55, 0.55, X - 0.5, 0.63],
      [0.55, 0.63, 0.63, Y - 0.5]
    ]) {
      const hz = x1 - x0 > y1 - y0,
        n = Math.round((hz ? x1 - x0 : y1 - y0) / 0.22);
      for (let i = 0; i < n; i++)
        if (r() < 0.72) {
          const a = i / n,
            b = (i + 0.9 + r() * 0.1) / n;
          P(
            hz
              ? B4(x0 + (x1 - x0) * a, y0, x0 + (x1 - x0) * b, y1 - r() * 0.02)
              : B4(x0, y0 + (y1 - y0) * a, x1 - r() * 0.02, y0 + (y1 - y0) * b),
            mix(ac, '#8A8450', 0.25),
            0.55
          );
        }
    }
  },
  holz(P, X, Y, c) {
    const { r, clean } = c,
      w = 0.25;
    P(B4(0, 0, X, Y), clean ? '#8E6B3E' : '#1C150D');
    for (let j = 0; j * w < Y; j++) {
      let x = -r() * 1.6;
      while (x < X) {
        const l = 1.5 + r() * 1.1,
          a = Math.max(0, x) + 0.006,
          b = Math.min(X, x + l) - 0.006,
          y0 = j * w + 0.007,
          y1 = Math.min(Y, (j + 1) * w) - 0.007;
        if (b - a > 0.02) {
          const k = mix(
            clean ? '#C39A64' : '#54432E',
            r() < 0.5 ? (clean ? '#D8B27E' : '#6C583D') : clean ? '#B08850' : '#3A2D1D',
            r() * 0.8
          );
          P(B4(a, y0, b, y1), k);
          for (let i = 0; i < 3; i++) {
            const u = a + r() * (b - a) * 0.7,
              v = y0 + 0.03 + r() * 0.16,
              L = Math.min(b - u, 0.2 + r() * 0.7);
            P(
              [
                [u, v],
                [u + L * 0.5, v + 0.004],
                [u + L, v],
                [u + L * 0.5, v + 0.012]
              ],
              clean ? '#9A7443' : '#2A2015',
              0.55
            );
          }
          if (!clean && r() < 0.3)
            P(
              blob(r, a + r() * (b - a), y0 + 0.12, 0.1 + r() * 0.3, 0.05, 9, 0.4).map(([u, v]) => [
                Math.max(a, Math.min(b, u)),
                Math.max(y0, Math.min(y1, v))
              ]),
              r() < 0.5 ? '#80694A' : '#201810',
              0.4
            );
          for (const u of [a + 0.05, b - 0.05]) P(B4(u - 0.008, y0 + 0.05, u + 0.008, y0 + 0.066), clean ? '#7A5A30' : '#12100B');
        }
        x += l;
      }
    }
  },
  rasen(P, X, Y, c) {
    const { r, clean, ac } = c,
      g = clean ? mix('#4E7A3C', ac, 0.4) : '#33422A';
    P(B4(0, 0, X, Y), g);
    for (let x = 0; x < X; x += 2) P(B4(x, 0, Math.min(X, x + 1), Y), clean ? mix(g, '#ffffff', 0.08) : '#2B3823', 0.8);
    for (let i = 0; i < X * Y * 26; i++) {
      const x = r() * X,
        y = r() * Y,
        l = 0.03 + r() * 0.05;
      P(
        [
          [x, y],
          [x + 0.012, y],
          [x + 0.004 + l * 0.3, y - l]
        ].map(([a, b]) => [Math.max(0, Math.min(X, a)), Math.max(0, Math.min(Y, b))]),
        r() < 0.5 ? mix(g, '#C9D3A0', 0.22) : mix(g, '#000000', 0.3),
        0.8
      );
    }
    if (!clean)
      for (let i = 0; i < (X * Y) / 5; i++) {
        const p = inside(blob(r, r() * X, r() * Y, 0.2 + r() * 0.5, 0.15 + r() * 0.4, 13, 0.5), 0, X, 0, Y);
        if (p) P(p, r() < 0.5 ? '#1D2416' : '#4C4A34', 0.4);
      }
    const L = (p, a) => P(p, clean ? '#F1F1EC' : '#B5B5A4', a);
    const w = 0.06;
    for (const v of [0.8, Y - 0.8 - w]) L(B4(0.8, v, X - 0.8, v + w), clean ? 0.95 : 0.5);
    for (const v of [0.8, X - 0.8 - w]) L(B4(v, 0.8, v + w, Y - 0.8), clean ? 0.95 : 0.5);
    L(B4(X / 2 - w / 2, 0.8, X / 2 + w / 2, Y - 0.8), clean ? 0.95 : 0.45);
  },
  riffelblech(P, X, Y, c) {
    const { r, clean } = c,
      A = clean ? ['#A7AFB2', '#CDD3D5', '#7F898D'] : ['#4A4E49', '#777B73', '#24272A'];
    const line = clean ? '#7F898D' : '#1B1D1A';
    P(B4(0, 0, X, Y), A[0]);
    for (let x = 0; x < X; x += 2)
      for (let y = 0; y < Y; y += 2) {
        const k = r();
        P(B4(x, y, Math.min(X, x + 2), Math.min(Y, y + 2)), k < 0.5 ? '#000000' : '#ffffff', Math.abs(k - 0.5) * 0.12);
      }
    const s = 0.2;
    for (let i = 0; i < X / s; i++)
      for (let j = 0; j < Y / s; j++) {
        const x = (i + 0.5) * s,
          y = (j + 0.5) * s,
          f = (i + j) % 2 ? 1 : -1,
          l = 0.062,
          w = 0.017;
        if (!clean && r() < 0.06) continue;
        P(
          [
            [x - l, y - f * l],
            [x - w, y + w * f],
            [x + l, y + f * l],
            [x + w, y - w * f]
          ],
          A[1],
          clean ? 0.9 : 0.4 + r() * 0.35
        );
      }
    for (let x = 0; x <= X; x += 2) P(B4(Math.max(0, x - 0.015), 0, Math.min(X, x + 0.015), Y), line);
    for (let y = 0; y <= Y; y += 2) P(B4(0, Math.max(0, y - 0.015), X, Math.min(Y, y + 0.015)), line);
    for (let x = 0; x < X; x += 2)
      for (let y = 0; y < Y; y += 2)
        for (const [a, b] of [
          [0.14, 0.14],
          [1.86, 0.14],
          [0.14, 1.86],
          [1.86, 1.86]
        ])
          if (x + a < X && y + b < Y)
            P(
              Array.from({ length: 8 }, (_, i) => [x + a + 0.035 * Math.cos(i * 0.785), y + b + 0.035 * Math.sin(i * 0.785)]),
              line
            );
    if (!clean)
      for (let i = 0; i < (X * Y) / 2.5; i++) {
        const p = inside(blob(r, r() * X, r() * Y, 0.1 + r() * 0.4, 0.08 + r() * 0.3, 11, 0.5), 0, X, 0, Y);
        if (p) P(p, r() < 0.6 ? '#5C351F' : '#14160F', 0.28);
      }
  }
};
// hand painted stripe and stencil UG 1 (= basement level 1), placed at u
function marksAt(n) {
  const S = [],
    Q = (p, o = {}) => S.push({ p, miss: 0.012, tone: 0.22, big: 1, ...o }),
    box = (x0, z0, x1, z1) => Q(B4(x0, z0, x1, z1));
  Q(
    [
      [0, 1.285],
      [n, 1.31],
      [n, 1.43],
      [0, 1.415]
    ],
    { miss: 0.07, tone: 0.3, big: 0 }
  );
  const z0 = 1.72,
    h = 0.78,
    t = 0.17,
    u = n * 0.506;
  box(u, z0 + 0.2, u + t, z0 + h);
  box(u + 0.38, z0 + 0.2, u + 0.38 + t, z0 + h);
  Q([
    [u, z0 + 0.16],
    [u + 0.1, z0],
    [u + 0.25, z0],
    [u + 0.25, z0 + 0.16]
  ]);
  Q([
    [u + 0.3, z0],
    [u + 0.45, z0],
    [u + 0.55, z0 + 0.16],
    [u + 0.3, z0 + 0.16]
  ]);
  const G = u + 0.72;
  box(G, z0 + 0.16, G + t, z0 + h - 0.16);
  Q([
    [G, z0 + 0.12],
    [G + 0.1, z0],
    [G + 0.27, z0],
    [G + 0.27, z0 + 0.15]
  ]);
  Q([
    [G, z0 + h - 0.12],
    [G + 0.27, z0 + h - 0.15],
    [G + 0.27, z0 + h],
    [G + 0.1, z0 + h]
  ]);
  Q([
    [G + 0.32, z0 + h - 0.15],
    [G + 0.55, z0 + h - 0.18],
    [G + 0.55, z0 + h - 0.08],
    [G + 0.46, z0 + h],
    [G + 0.32, z0 + h]
  ]);
  Q([
    [G + 0.32, z0],
    [G + 0.55, z0],
    [G + 0.55, z0 + 0.34],
    [G + 0.38, z0 + 0.34],
    [G + 0.38, z0 + 0.15],
    [G + 0.32, z0 + 0.15]
  ]);
  box(G + 0.28, z0 + 0.28, G + 0.36, z0 + 0.4);
  const I = u + 1.56;
  box(I, z0, I + t, z0 + h);
  Q([
    [I - 0.16, z0 + h - 0.24],
    [I - 0.03, z0 + h - 0.12],
    [I - 0.03, z0 + h],
    [I - 0.16, z0 + h - 0.11]
  ]);
  return S;
}
/** polygon lists of an empty room at scale K0. look = makeLook(style, accent), open = renovation jobs that are not done (cellar only) */
export function buildRoom([X, Y], look, wallId = 'standard', floorId = 'standard', open = []) {
  const K = look.style === 'keller',
    jobs = new Set(K ? open : []),
    ac = look.accent,
    r = seed(4711),
    base = [],
    late = [],
    lamp = { ...lampOf([X, Y]), ...(jobs.has('licht') ? { f: 0.86 } : {}) },
    door = doorOf([X, Y]),
    m = {
      ...look.mats,
      ...(jobs.size ? RENO_MATS : {}),
      slab: K ? ['#4B4D47', '#2B2D28', '#1B1D19'] : ['#4E5752', '#39423D', '#262D29'],
      wallC: K ? ['#3E4139', '#6E7164', '#6E7164'] : ['#7C8681', '#4A544F', '#3B443F'],
      wallB: K ? ['#36342C', '#38302A', '#231E1A'] : ['#8B958F', '#6C7670', '#4A544F']
    };
  const sc = new Scene({ k: K0, mats: m }),
    st = s => sc.solid(s, base),
    P = o => (pts, c, a) => o.push(sc.poly(pts, c, a)),
    b = new Builder();
  b.box(-T, -T, -0.42, X, Y, -0.001, 'slab');
  b.box(-T, -T, -0.001, -0.001, Y, H, 'wallC');
  b.box(0, -T, -0.001, X, -0.001, H, 'wallB');
  b.s.forEach(st);
  const PB = P(base);
  if (K)
    for (const [f, n] of [
      [(u, z) => [X, u, z], Y],
      [(u, z) => [u, Y, z], X]
    ]) {
      PB([f(0, -0.05), f(n, -0.05), f(n, 0), f(0, 0)], '#0E100E');
      PB([f(0, -0.09), f(n, -0.09), f(n, -0.05), f(0, -0.05)], '#575A50', 0.7);
      for (let i = 0; i < n * 6; i++) {
        const x = r() * n * 0.98,
          z = -0.14 - r() * 0.25,
          s = 0.03 + r() * 0.06;
        PB([f(x, z), f(x + s, z + 0.01), f(x + s * 0.8, z - 0.03), f(x + s * 0.2, z - 0.035)], r() < 0.5 ? '#3C3E38' : '#121410', 0.7);
      }
      mould(
        (p, c, a) => {
          const q = inside(p, 0, n, -0.42, -0.06);
          if (q)
            PB(
              q.map(k => f(...k)),
              c,
              a
            );
        },
        r,
        t => [t * n, -0.13],
        { n: n * 9, w: 0.35, a: 0.6, s: 0.05, flat: 0.35 }
      );
    }
  // walls
  const on = (F, n) => (p, c, a) => {
      const q = inside(p, 0, n, 0, H);
      if (q)
        PB(
          q.map(k => F(...k)),
          c,
          a
        );
    },
    qx = on(WX, Y),
    qy = on(WY, X),
    clean = !K,
    raw = jobs.has('waende'), // the chosen wall is painted into nothing, so that the dirt that follows keeps its place
    wx = raw ? () => {} : qx,
    wy = raw ? () => {} : qy;
  if (raw)
    for (const [F, n, right] of [
      [WX, Y, false],
      [WY, X, true]
    ])
      ruinWall(
        on(F, n),
        (l, c, a) => {
          const pp = l.map(p => inside(p, 0, n, 0, H)).filter(Boolean);
          base.push({ pp: pp.map(p => p.map(q => sc.p(F(...q)))), c, a });
        },
        n,
        right,
        door
      );
  if (wallId === 'standard') {
    if (K) {
      WALL.beton(wx, Y, { r });
      WALL.ziegel(wy, X, { r, ac, right: true, marks: marksAt(X) });
    } else {
      qx(B4(0, 0, Y, H), '#59645E');
      qy(B4(0, 0, X, H), ac);
      qy(B4(0, 1.3, X, 1.36), mix(ac, '#ffffff', 0.25));
    }
  } else {
    const W = WALL[wallId] || WALL.beton;
    W(wx, Y, { r, clean, ac });
    W(wy, X, { r, clean, ac, right: true, marks: K && wallId === 'ziegel' ? marksAt(X) : null });
    if (K && ['beton', 'wellblech'].includes(wallId)) for (const s of marksAt(X)) if (s.big) wy(s.p, accentLine(ac), 0.8);
  }
  if (clean && wallId !== 'standard') qx(B4(0, 0, Y, H), '#10181A', 0.13);
  if (K) {
    // drips, damp, mould
    if (!raw && ['standard', 'ziegel'].includes(wallId))
      for (const [t, z, l] of [
        [0.43, 1.3, 0.34],
        [0.61, 1.3, 0.2],
        [0.76, 1.3, 0.42],
        [0.87, 1.3, 0.25],
        [0.503 + 0.01, 1.74, 0.22]
      ]) {
        const x = t * X;
        qy(
          [
            [x - 0.02, z],
            [x + 0.02, z],
            [x + 0.013, z - l * 0.8],
            [x, z - l],
            [x - 0.012, z - l * 0.8]
          ],
          mix(ac, '#10140C', 0.12),
          0.85
        );
      }
    const damp = (q, n, lo, am, c1) => {
      const top = [];
      for (let y = 0; y <= n + 0.01; y += 0.25) top.push([y, lo + r() * am]);
      q([...top, ...top.map(([y, z]) => [y, z + 0.035]).reverse()], '#9A9C8A', 0.22);
      q([[0, 0], [n, 0], ...top.reverse()], c1, 0.46);
    };
    damp(qx, Y, 0.34, 0.36, '#181C14');
    damp(qy, X, 0.22, 0.3, '#0F110B');
    const dr = [];
    for (let y = 0.55; y < Y; y += 1.35 + r() * 0.5) if (y < door.y0 - 0.2 || y > door.y1 + 0.2) dr.push([y, 1.1 + r() * 0.8]);
    for (const [y, l] of dr) {
      const w = 0.07 + r() * 0.08;
      qx(
        [
          [y - w, 2.62],
          [y + w, 2.62],
          [y + w * 0.7, 2.62 - l * 0.5],
          [y + w * 0.2, 2.62 - l],
          [y - w * 0.2, 2.62 - l * 0.92],
          [y - w * 0.8, 2.62 - l * 0.4]
        ],
        '#161A12',
        0.38
      );
      qx(
        [
          [y - w * 0.5, 2.62],
          [y + w * 0.6, 2.62],
          [y + w * 0.35, 2.62 - l * 0.45],
          [y, 2.62 - l * 0.8],
          [y - w * 0.3, 2.62 - l * 0.4]
        ],
        '#344325',
        0.42
      );
    }
    qy(B4(0, H - 0.4, X, H), '#000000', 0.18);
    mould(qx, r, t => [0.05, t * H], { n: 230, w: 0.46, a: 0.66, base: 0.5 });
    mould(qy, r, t => [0.05, t * H], { n: 230, w: 0.46, a: 0.68, base: 0.5 });
    mould(qx, r, t => [0.2, 0.1], { n: 80, w: 0.8, a: 0.62, base: 0.55 });
    mould(qy, r, t => [0.2, 0.1], { n: 80, w: 0.85, a: 0.66, base: 0.55 });
    mould(qx, r, t => [0.3, 2.75], { n: 60, w: 0.55, a: 0.5 });
    mould(qy, r, t => [0.3, 2.95], { n: 60, w: 0.7, a: 0.6 });
    mould(qx, r, t => [t * Y, 0.05], { n: Y * 37, w: 0.36, a: 0.66, base: 0.45, flat: 0.8 });
    mould(qy, r, t => [t * X, 0.05], { n: X * 32, w: 0.3, a: 0.66, base: 0.4, flat: 0.8 });
    mould(qx, r, t => [t * Y, 2.62], { n: Y * 15, w: 0.17, a: 0.5, s: 0.035, base: 0.2, flat: 0.9 });
    for (const [y] of dr) mould(qx, r, t => [y + (t - 0.5) * 0.2, 2.55 - t], { n: 40, w: 0.16, a: 0.55, s: 0.04, base: 0.3 });
    mould(qy, r, t => [X - 0.3, 0.3 + t * 2.4], { n: 110, w: 0.55, a: 0.6, base: 0.5 });
    mould(qy, r, t => [X * 0.33 + t * 0.5, 2.95 - t * 0.5], { n: 45, w: 0.3, a: 0.5 });
    mould(qy, r, t => [X * 0.79, 3.0 - t * 0.5], { n: 36, w: 0.3, a: 0.5 });
    if (jobs.has('schimmel')) {
      wallMould(qx, Y, false, door);
      wallMould(qy, X, true, door);
    }
  }
  // floor
  const rf = seed(99),
    pf = (p, c, a) =>
      PB(
        p.map(q => FL(q[0], q[1])),
        c,
        a
      ),
    cf = (p, c, a) => {
      const q = inside(p, 0, X, 0, Y);
      if (q) pf(q, c, a);
    };
  const old = jobs.has('boden');
  (FLOOR[floorId] || FLOOR.standard)(old ? () => {} : cf, X, Y, { r: rf, clean, ac });
  if (old) {
    ruinFloor(cf, X, Y, door);
    ruinEdge(PB, X, Y);
  }
  if (K) {
    const q8 = [X / 8, Y / 8];
    for (const [x, y, rx, ry] of [
      [5.6, 2.2, 0.9, 0.7],
      [5.9, 4.2, 0.8, 1.1],
      [2.6, 3.6, 0.6, 1.0],
      [4.6, 5.0, 1.1, 0.6]
    ]) {
      cf(blob(rf, x * q8[0], y * q8[1], rx, ry, 14, 0.3), '#868A7E', 0.07);
      cf(blob(rf, x * q8[0], y * q8[1], rx * 0.6, ry * 0.6, 12, 0.3), '#868A7E', 0.08);
    }
    for (let i = 0; i < X * Y * 0.5; i++) {
      const x = 0.4 + rf() * (X - 1),
        y = 0.6 + rf() * (Y - 1.2),
        a = rf() * 6.28,
        l = 0.12 + rf() * 0.34,
        d = (rf() - 0.5) * 0.5,
        w = 0.008 + rf() * 0.012,
        p = t => [x + Math.cos(a) * l * t - Math.sin(a) * d * l * t * t, y + Math.sin(a) * l * t + Math.cos(a) * d * l * t * t],
        q = t => {
          const [u, v] = p(t);
          return [u - Math.sin(a) * w, v + Math.cos(a) * w];
        };
      cf([p(0), p(0.5), p(1), q(0.9), q(0.5), q(0.1)], rf() < 0.6 ? '#151713' : '#868A7E', 0.45);
    }
    for (const [x, y, s] of [
      [4.1, 5.4, 0.62],
      [0.9, 1.0, 0.75],
      [2.7, 6.0, 0.3],
      [7.3, 1.5, 0.5],
      [7.1, 4.8, 0.34]
    ]) {
      const u = x * q8[0],
        v = y * q8[1],
        q = (k, a, c, dx = 0, dy = 0) => cf(blob(rf, u + dx, v + dy, s * k, s * k * 0.8, 14, 0.35), c, a);
      q(1, 0.26, '#0A0E09');
      q(0.68, 0.32, '#0A0E09');
      q(0.26, 0.2, '#97A78C', s * 0.12, s * 0.16);
      q(0.12, 0.26, '#B9C6A8', -s * 0.2, s * 0.1);
    }
    const dx = Math.round(X * 0.5) + 0.05,
      dy = Math.round(Y * 0.66) + 0.05;
    pf(B4(dx - 0.17, dy - 0.17, dx + 0.17, dy + 0.17), '#73766B');
    pf(B4(dx - 0.14, dy - 0.14, dx + 0.14, dy + 0.14), '#0A0C09');
    for (let i = 0; i < 4; i++) pf(B4(dx - 0.14, dy - 0.115 + i * 0.07, dx + 0.14, dy - 0.095 + i * 0.07), '#81857A');
    const e1 = [],
      e2 = [];
    for (let t = 0; t <= Y; t += 0.3) e1.push([0.07 + rf() * 0.16, t]);
    for (let t = 0; t <= X; t += 0.3) e2.push([t, 0.07 + rf() * 0.16]);
    pf([[0, 0], ...e1, [0, Y]], '#0B0D09', 0.55);
    pf([[0, 0], ...e2, [X, 0]], '#0B0D09', 0.55);
    mould(cf, rf, t => [0.05, t * Y], { n: Y * 24, w: 0.28, a: 0.55, base: 0.35 });
    mould(cf, rf, t => [t * X, 0.05], { n: X * 21, w: 0.26, a: 0.55, base: 0.35 });
    mould(cf, rf, () => [0.25, 0.25], { n: 110, w: 0.9, a: 0.6, base: 0.5 });
    if (floorId === 'standard' && !old)
      for (let i = 0; i < X * Y * 0.7; i++) {
        const v = rf() < 0.5,
          x = Math.round(rf() * (v ? X : Y)),
          y = rf() * (v ? Y : X);
        if (Math.abs((v ? x : y) - lamp.c[0]) + Math.abs((v ? y : x) - lamp.c[1]) < 2.4 * lamp.s) continue;
        mould(cf, rf, t => (v ? [x, y + t * 0.5] : [y + t * 0.5, x]), { n: 7, w: 0.05, a: 0.55, s: 0.03, base: 0 });
      }
    mould(cf, rf, t => [dx + Math.cos(t * 6.28) * 0.24, dy + Math.sin(t * 6.28) * 0.24], { n: 46, w: 0.13, a: 0.5, s: 0.034, base: 0.2 });
    if (raw) plasterCrumbs(cf, X, Y, door);
    if (jobs.has('schimmel')) floorMould(cf, X, Y, door);
  } else {
    const k = new Builder();
    k.box(0, 0, 0, 0.05, Y, 0.16, 'white');
    k.box(0.05, 0, 0, X, 0.05, 0.16, 'white');
    k.s.forEach(st);
  }
  fixtures(sc, look, late, X, Y, door, jobs, lamp);
  if (jobs.has('muell')) webs(sc, late, X, Y);
  // light: pool, then dark corners
  if (K) {
    const f = B4(0, 0, X, Y).map(p => sc.p(FL(...p))),
      wl = [
        [0, 0, 0],
        [0, Y, 0],
        [0, Y, H],
        [0, 0, H]
      ].map(p => sc.p(p)),
      wr = [
        [0, 0, 0],
        [X, 0, 0],
        [X, 0, H],
        [0, 0, H]
      ].map(p => sc.p(p)),
      c = lamp.c,
      s = lamp.s,
      big = Math.max(0, Math.min(1, (s - 0.9) / 0.5)),
      rad = (q, R, stops, clip) => {
        const [x, y] = sc.p(q);
        late.push({ g: { x, y, rx: R * Math.sqrt(1.5) * K0, ry: R * Math.SQRT1_2 * K0, stops }, clip });
      };
    const dull = jobs.has('licht'),
      shade = dull ? [0.2, 0.25, 0.42, 0.76] : [0, 0.04, 0.3, 0.72];
    rad(
      [c[0], c[1], 0],
      (dull ? 2.4 : 3.5) * s,
      dull
        ? [
            [0, 'rgba(224,170,84,.24)'],
            [0.4, 'rgba(206,158,84,.12)'],
            [1, 'rgba(190,150,84,0)']
          ]
        : [
            [0, 'rgba(226,224,140,.30)'],
            [0.4, 'rgba(220,222,140,.17)'],
            [1, 'rgba(200,210,130,0)']
          ],
      [f]
    );
    rad(
      [c[0] - 1.3 * s, c[1] - 1.3 * s, 0],
      6.6 * s,
      [
        [0, `rgba(5,8,3,${shade[0]})`],
        [0.34, `rgba(5,8,3,${shade[1]})`],
        [0.62, `rgba(5,8,3,${(shade[2] - 0.12 * big).toFixed(2)})`],
        [1, `rgba(5,8,3,${(shade[3] - 0.24 * big).toFixed(2)})`]
      ],
      [f, wl, wr]
    );
  }
  const bulb = jobs.has('licht') ? bareBulb(sc, lamp) : null;
  return {
    size: [X, Y],
    base,
    late,
    lamp,
    door,
    lampOps: bulb ? bulb.ops : K ? hangingLamp(sc, lamp) : [],
    glowOps: bulb ? bulb.glow : null,
    decor: jobs.size ? decorOf(sc, X, Y, door, jobs) : [],
    jobs,
    opening: B4(door.y0, 0, door.y1, door.h).map(p => sc.p(WX(...p))),
    slab: [sc.p([0, 0, H]), sc.p([X, Y, 0]), sc.p([0, Y, 0]), sc.p([X, 0, 0])]
  };
}
function fixtures(sc, look, o, X, Y, door, jobs, lamp) {
  const K = look.style === 'keller',
    w = new Builder(),
    P = (pts, c, a) => o.push(sc.poly(pts, c, a)),
    { y0, y1, h } = door,
    dimAt = s => {
      const v = i => {
        const a = s.pts.map(p => p[i]);
        return (Math.min(...a) + Math.max(...a)) / 2;
      };
      return K ? dimOf(lamp, v(0), v(1)) * 0.55 + 0.45 : 1;
    };
  // opening with a dark passage behind it
  const cut = pts => {
      const q = hullClip(
        pts.map(p => sc.p(p)),
        B4(y0, 0, y1, h).map(p => sc.p(WX(...p)))
      );
      return q;
    },
    D = (pts, c, a) => {
      const p = cut(pts);
      if (p && p.length > 2) o.push({ p, c, ...(a ? { a } : {}) });
    };
  P(
    B4(y0, 0, y1, h).map(p => WX(...p)),
    K ? '#080A07' : '#39423D'
  );
  D(
    [
      [-1.6, y0, 0],
      [0, y0, 0],
      [0, y1, 0],
      [-1.6, y1, 0]
    ],
    K ? '#1E2119' : '#59635D'
  );
  D(
    [
      [-1.6, y0, 0],
      [0, y0, 0],
      [0, y0, h],
      [-1.6, y0, h]
    ],
    K ? '#15180F' : '#4A544F'
  );
  D(
    [
      [-0.5, y0, 0],
      [0, y0, 0],
      [0, y1, 0],
      [-0.5, y1, 0]
    ],
    K ? '#34372B' : '#6C7670',
    0.7
  );
  const jamb = jobs.has('tuer') ? 'rust' : K ? 'frame' : 'white',
    pipe = jobs.has('rohr') ? 'rustpipe' : 'pipe';
  w.box(0, y0 - 0.09, 0, 0.05, y0, h + 0.09, jamb);
  w.box(0, y1, 0, 0.05, y1 + 0.09, h + 0.09, jamb);
  w.box(0, y0, h, 0.05, y1, h + 0.09, jamb);
  if (jobs.has('rohr')) rustRuns(P, Y, door);
  if (K) {
    const v0 = 0.72,
      v1 = 1.62,
      z0 = 2.02,
      z1 = 2.42,
      W = (a, b, c, d, k, al) =>
        P(
          B4(a, b, c, d).map(p => WX(...p)),
          k,
          al
        );
    W(v0 - 0.09, z0 - 0.09, v1 + 0.09, z1 + 0.07, '#2B2D26');
    if (jobs.has('fenster')) boardedWindow(w, P, v0, v1, z0, z1);
    else {
      W(v0, z0, v1, z1, '#0F1412');
      W(v0 + 0.04, z0 + 0.05, v1 - 0.04, z1, '#2C3830');
      P([WX(v0 + 0.04, z0 + 0.22), WX(v1 - 0.04, z0 + 0.3), WX(v1 - 0.04, z1), WX(v0 + 0.04, z1)], '#435246', 0.8);
      W(v0 - 0.09, z0 - 0.09, v1 + 0.09, z0 - 0.04, '#7D7F72');
      for (let i = 0; i < 6; i++) {
        const y = 0.8 + i * 0.148;
        w.rod([0.03, y, 1.98], [0.03, y, 2.44], 0.017, 'post', 0.017, 8);
      }
      w.box(0.005, 0.7, 2.19, 0.05, 1.64, 2.225, 'post');
    }
    w.rod([0.13, 0.13, 2.8], [0.13, Y, 2.8], 0.085, pipe, 0.085, 14);
    w.rod([0.13, 0.13, 2.885], [0.13, 0.13, 0.0], 0.085, pipe, 0.085, 14);
    for (let y = 2.1; y < Y - 0.4; y += 2.2) {
      w.rod([0.13, y - 0.05, 2.8], [0.13, y + 0.05, 2.8], 0.108, pipe, 0.108, 14);
      w.box(0.0, y - 0.02, 2.88, 0.13, y + 0.02, 2.94, 'post');
    }
    w.rod([0.13, 0.13, 1.12], [0.13, 0.13, 1.22], 0.108, pipe, 0.108, 14);
    w.rod([0.13, 0.13, 0.42], [0.13, 0.13, 0.5], 0.108, pipe, 0.108, 14);
    const pr = seed(31);
    for (const s of w.s)
      if (s.mat === pipe && Math.abs(s.d[1]) > 0.9)
        for (let i = 0; i < 34; i++) {
          const y = pr() * (s.b[1] - s.a[1]) + s.a[1],
            a = 0.9 + pr() * 1.5,
            k = 0.03 + pr() * 0.05,
            R = s.r + 0.001,
            q = (u, v) => [s.a[0] + Math.cos(v) * R, u, s.a[2] + Math.sin(v) * R];
          s.decals.push({
            pts: [q(y, a - 0.3), q(y + k, a - 0.1), q(y + k * 0.8, a + 0.3), q(y - k * 0.4, a + 0.35), q(y - k * 0.7, a)],
            n: norm([Math.cos(a), 0, Math.sin(a)]),
            m: (pipe === 'pipe' ? MOULD : ['#C07A45', '#2C160B', '#8A4C26', '#3B4E26', '#1A0E07'])[Math.floor(pr() * 5)],
            a: 0.75
          });
        }
    w.rod([0.07, 0.3, 2.6], [0.07, Y, 2.6], 0.032, 'copper', 0.032, 8);
    w.rod([0.07, 0.3, 2.6], [0.07, 0.3, 1.0], 0.032, 'copper', 0.032, 8);
    w.rod([0.07, 0.3, 1.02], [0.17, 0.3, 1.02], 0.03, 'copper', 0.03, 8);
    {
      const v = w.rod([0.17, 0.3, 1.02], [0.19, 0.3, 1.02], 0.085, 'red', 0.085, 12);
      w.caps(v, [[0.05, 'red:2']]);
    }
    w.rod([0.35, 0.03, 2.72], [X - 0.1, 0.03, 2.72], 0.016, 'cable', 0.016, 8);
    w.rod([0.35, 0.055, 2.66], [X - 0.1, 0.055, 2.66], 0.013, 'cable', 0.013, 8);
    for (let x = 0.9; x < X; x += 1.1) w.box(x - 0.03, 0, 2.63, x + 0.03, 0.08, 2.75, 'post');
    w.box(1.92, 0, 2.52, 2.1, 0.07, 2.8, 'frame');
    w.rod([2.01, 0.03, 2.52], [2.01, 0.03, 1.52], 0.013, 'cable', 0.013, 8);
    w.box(1.93, 0, 1.34, 2.09, 0.06, 1.54, 'frame');
    for (const [cx, l] of [
      [0.8, 1.25],
      [1.02, 0.85]
    ]) {
      w.rod([cx, 0, 2.5], [cx, 0.09, 2.5], 0.018, 'steel', 0.018, 8);
      for (let i = 0; i < l / 0.075; i++) {
        const z = 2.47 - i * 0.075;
        i % 2
          ? w.box(cx - 0.011, 0.028, z - 0.052, cx + 0.011, 0.078, z + 0.045, 'stack')
          : w.box(cx - 0.028, 0.042, z - 0.052, cx + 0.028, 0.064, z + 0.045, 'stack');
      }
    }
  } else {
    // clean room: strip of light and a clock
    w.box(0.02, Y * 0.12, 2.6, 0.07, Math.max(Y * 0.12 + 0.8, door.y0 - 0.4), 2.66, 'white');
    const cx = X * 0.5,
      k = w.rod([cx, 0, 2.35], [cx, 0.06, 2.35], 0.26, 'frame', 0.26, 24);
    w.caps(k, [[0.22, 'white:0']], 22);
    for (const [a, l] of [
      [1.1, 0.11],
      [-0.5, 0.16]
    ])
      w.decal(
        k,
        [
          [cx - 0.012, 0.064, 2.35],
          [cx + 0.012, 0.064, 2.35],
          [cx + 0.012 + Math.sin(a) * l, 0.064, 2.35 + Math.cos(a) * l],
          [cx - 0.012 + Math.sin(a) * l, 0.064, 2.35 + Math.cos(a) * l]
        ],
        [0, 1, 0],
        'frame:2'
      );
  }
  sc.solids(
    w.s.map(s => ({ ...s, dim: s.dim || dimAt(s) })),
    o
  );
}
// polygon clipped to a convex polygon (screen space)
function hullClip(p, c) {
  const s = area(c) > 0 ? 1 : -1;
  for (let i = 0; i < c.length && p.length; i++) {
    const a = c[i],
      b = c[(i + 1) % c.length],
      f = q => s * ((b[0] - a[0]) * (q[1] - a[1]) - (b[1] - a[1]) * (q[0] - a[0])),
      o = [];
    for (let j = 0; j < p.length; j++) {
      const u = p[j],
        v = p[(j + 1) % p.length],
        A = f(u),
        B = f(v);
      if (A >= 0) o.push(u);
      if (A >= 0 !== B >= 0) {
        const t = A / (A - B);
        o.push([u[0] + (v[0] - u[0]) * t, u[1] + (v[1] - u[1]) * t]);
      }
    }
    p = o;
  }
  return p;
}
/** door leaf in hinge space: hinge at the origin, leaf along +y, outside faces the room (+x) */
export function doorSolids(style, old = false) {
  if (old) return oldDoor();
  const o = new Builder(),
    K = style === 'keller',
    d = o.box(0.0, 0, 0.02, 0.045, 0.9, 2.04, K ? 'door' : 'white'),
    D = (a0, a1, z0, z1, c, al) => {
      o.decal(
        d,
        [
          [0.046, a0, z0],
          [0.046, a1, z0],
          [0.046, a1, z1],
          [0.046, a0, z1]
        ],
        [1, 0, 0],
        c,
        al
      );
    };
  if (K) {
    D(0.08, 0.82, 1.12, 1.92, 'door:0', 0.5);
    D(0.1, 0.8, 1.14, 1.9, 'door:2');
    D(0.08, 0.82, 0.12, 1.0, 'door:0', 0.5);
    D(0.1, 0.8, 0.14, 0.98, 'door:2');
    for (let i = 0; i < 4; i++) D(0.28, 0.62, 1.56 + i * 0.07, 1.59 + i * 0.07, '#0A0C0A');
    D(0, 0.9, 0.02, 0.1, 'rust:1', 0.7);
    D(0.02, 0.2, 0.1, 0.2, 'rust:1', 0.6);
    D(0.6, 0.8, 0.6, 0.7, 'rust:2', 0.5);
  } else {
    D(0.24, 0.66, 1.05, 1.8, 'frame:1');
    D(0.27, 0.63, 1.08, 1.77, '#A9C3C9');
    D(0.27, 0.45, 1.08, 1.77, '#C6D8DB');
  }
  o.box(0.046, 0.75, 0.98, 0.085, 0.79, 1.16, 'steel');
  return o.s;
}
function hangingLamp(sc, L) {
  const o = [],
    b = new Builder(),
    [x, y] = L.c,
    z = L.p[2] - 0.5,
    cs = sc.p([x, y, z]),
    k = sc.k;
  for (let i = 0; i < 9; i++) {
    const R = 1.25 - i * 0.125;
    o.push({
      p: Array.from({ length: 28 }, (_, j) => [
        cs[0] + R * k * Math.cos(j * 0.2244),
        cs[1] + 0.16 * k + R * k * 0.95 * Math.sin(j * 0.2244)
      ]),
      c: '#E9E58F',
      a: 0.022 + i * 0.004
    });
  }
  b.rod([x, y, z + 0.16], [x, y, z + 9], 0.012, 'cable', 0.012, 6);
  b.rod([x, y, z + 0.09], [x, y, z + 0.22], 0.055, 'shade', 0.04, 12);
  b.rod([x, y, z + 0.02], [x, y, z + 0.09], 0.21, 'shade', 0.08, 18);
  b.rod([x, y, z - 0.1], [x, y, z + 0.02], 0.1, 'bulb', 0.1, 14);
  b.rod([x, y, z - 0.17], [x, y, z - 0.1], 0.055, 'bulb', 0.1, 14);
  sc.solids(b.s, o);
  for (let i = 0; i < 8; i++) {
    const a = (i * Math.PI) / 4 + 0.2,
      q = (R, h) => [x + R * Math.cos(a), y + R * Math.sin(a), z + h];
    if (Math.cos(a) + Math.sin(a) < -0.2) continue;
    const w = new Builder();
    w.tube(q(0.135, 0.02), q(0.135, -0.12), 0.013, 'post');
    w.tube(q(0.135, -0.12), q(0.05, -0.22), 0.013, 'post');
    sc.solids(w.s, o);
  }
  return o;
}
/** draws a polygon list; the context has to be scaled already */
export function drawOps(c, list, from = 0, to = list.length) {
  const path = p => {
    c.moveTo(p[0][0], p[0][1]);
    for (let i = 1; i < p.length; i++) c.lineTo(p[i][0], p[i][1]);
    c.closePath();
  };
  for (let i = from; i < to; i++) {
    const q = list[i];
    c.globalAlpha = q.a === undefined ? 1 : q.a;
    if (q.g) {
      const g = q.g;
      c.save();
      c.beginPath();
      for (const p of q.clip) path(p);
      c.clip();
      c.translate(g.x, g.y);
      c.scale(g.rx, g.ry);
      const s = c.createRadialGradient(0, 0, 0, 0, 0, 1);
      for (const [t, k] of g.stops) s.addColorStop(t, k);
      c.fillStyle = s;
      c.fillRect(-30, -30, 60, 60);
      c.restore();
      continue;
    }
    c.fillStyle = q.c;
    c.beginPath();
    if (q.pp) for (const p of q.pp) path(p);
    else path(q.p);
    c.fill();
  }
  c.globalAlpha = 1;
}
void add;
void mul;
void hull2;
