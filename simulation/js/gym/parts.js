// The figure and the things in its hands as rigid parts for the fast renderer. Built once per body and outfit, then only moved.
import { Builder, norm, mul, add } from './engine.js';
import { BODIES, body, cut, tubeShade, SOLE, ANK, HEAD, capsule, dumbbell } from './figure.js';
import { Part, toMesh } from './live.js';
const O = [0, 0, 0],
  X = [1, 0, 0],
  Y = [0, 1, 0],
  Z = [0, 0, 1];

export class Figure {
  constructor(bodyName, long) {
    const b = (this.b = BODIES[bodyName]),
      z = b.size,
      L = b.len,
      B = new Builder(),
      sc = l => l.map(([h, x, y, s = 0]) => [h * z, x * z, y * z, s * z]);
    this.parts = [];
    this.long = long;
    this.shadowParts = [];
    const put = (solid, id, g, o = {}, seg) => {
      const p = new Part(toMesh(solid, { seg }), { id, g, fig: true, ...o });
      this.parts.push(p);
      return p;
    };
    const cap = (l, r1, r2, mat, n, fa, fb) => capsule(B, O, [0, 0, l], r1 * z, r2 * z, mat, n, fa, fb),
      lo = (l, m) => body(B, O, X, Y, Z, sc(l), m),
      full = s => {
        s.dirs = [Z, X, Y];
        return s;
      };
    this.pel = put(full(lo(b.pel, 'pants')), 'pel', 0);
    this.belly = put(full(tubeShade(lo(b.belly, 'shirt'), Z, 0.92)), 'belly', 0, { chain: 'to' });
    this.chest = put(full(tubeShade(lo(b.chest, 'shirt'), Z, x => (x < 0 ? 0.75 : 0))), 'chest', 0, { chain: 'to' });
    this.neck = put(cap(0.12 * z, ...b.neck, 'skin', 10), 'neck', 0, { limb: true });
    const hs = b.head * z,
      hl = HEAD.map(q => q.map(x => x * hs)),
      p = [0, 0, 0.035 * hs],
      n = norm([-0.62, 0, b.hair[3]]),
      hb = (l, m) => body(B, O, X, Y, Z, l, m);
    this.head = put(full(cut(hb(hl, 'skin'), p, n)), 'head', 0);
    this.hair = put(
      full(
        cut(
          hb(
            hl.map(([h, x, y, s = 0]) => [h * b.hair[0] + 0.004, x * b.hair[1], y * b.hair[1], s + b.hair[2]]),
            'hair'
          ),
          add(p, mul(n, 0.001)),
          mul(n, -1)
        )
      ),
      'hair',
      0
    );
    if (b.tail) {
      this.tie = put(cap(0.085 * z, 0.032, 0.04, 'tie', 8), 'tail', 0);
      this.t1 = put(cap(0.13 * z, 0.056, 0.052, 'hair', 10), 'tail', 1, { chain: 'ta' });
      this.t2 = put(cap(0.13 * z, 0.052, 0.022, 'hair', 10), 'tail', 2, { chain: 'ta' });
    }
    this.sd = {};
    for (const g of [-1, 1]) {
      const A = b.arm,
        G = b.leg,
        q = {},
        u = L.ua * z,
        f = L.fa * z,
        t = L.th * z,
        s = L.shn * z,
        li = { limb: true };
      q.ua = put(cap(u * 0.44, ...A.ua, 'skin', 12, true), 'ua', g, { ...li, chain: 'ar' + g });
      q.slv = put(cap(u * 0.56, ...A.slv, 'shirt', 12, false, true), 'slv', g, li);
      q.fa = put(cap(f * 0.84, ...A.fa, 'skin'), 'fa', g, { ...li, chain: 'ar' + g });
      q.hand = put(cap(0.06 * z, A.hand, A.hand, 'skin', 10), 'hand', g, li);
      if (long) {
        q.sho = put(cap(t, G.lang[0], G.lang[1], 'pants'), 'sho', g, { ...li, chain: 'le' + g });
        q.shn = put(cap(s * 0.93, G.lang[2], G.lang[3], 'pants', 12, false, true), 'shn', g, { ...li, chain: 'le' + g });
      } else {
        q.th = put(cap(t * 0.38, G.skin[0], G.skin[1], 'skin', 12, true), 'th', g, { ...li, chain: 'le' + g });
        q.sho = put(cap(t * 0.66, ...G.kurz, 'pants', 12, false, true), 'sho', g, li);
        q.shn = put(cap(s, G.skin[2], G.skin[3], 'skin'), 'shn', g, { ...li, chain: 'le' + g });
      }
      const k = b.foot * z,
        r = (l, m, h) => l.map(([x, y]) => [x * k * m, y * k * m, h * z]),
        mid = SOLE.map(([x, y]) => [x > 0.1 ? x * 0.9 : x, y * 0.93]);
      q.sole = put(B.loft([r(SOLE, 1, -0.1), r(SOLE, 1.03, -0.066)], 'sole', { dirs: [Z] }), 'sole', g, {}, [
        [-0.06 * k, 0, -0.08 * z],
        [0.17 * k, 0, -0.08 * z]
      ]);
      q.foot = put(
        B.loft([r(SOLE, 0.985, -0.066), r(mid, 0.985, -0.03), r(ANK, 1, 0.04)], 'shoe', { dirs: [Z], smooth: true }),
        'foot',
        g,
        {},
        [
          [-0.05 * k, 0, -0.03 * z],
          [0.15 * k, 0, -0.05 * z]
        ]
      );
      this.sd[g] = q;
      this.shadowParts.push(q.fa, q.shn, q.sho, q.sole, q.slv);
    }
    this.shadowParts.push(this.chest, this.belly, this.hair);
  }
  /** joints J of solve() -> transforms. lag = where the head was a moment ago, relative to now */
  pose(J, lag) {
    const z = this.b.size,
      at = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t],
      mad = (a, v, s) => [a[0] + v[0] * s, a[1] + v[1] * s, a[2] + v[2] * s];
    this.pel.set(J.f1, J.lh, J.u1, J.pel);
    this.belly.set(J.f1, J.lh, J.u1, J.pel);
    this.chest.set(J.g2, J.l2, J.u2, J.sp);
    this.neck.along(J.neck, mad(J.neck, J.uh, 0.12 * z));
    this.head.set(J.fh, J.lh, J.uh, J.head);
    this.hair.set(J.fh, J.lh, J.uh, J.head);
    if (this.tie) {
      const a = mad(mad(J.head, J.uh, 0.045 * z), J.fh, -0.15 * z),
        q1 = mad(mad(a, J.fh, -0.085 * z), J.uh, -0.005 * z),
        d = norm([-0.16 * J.fh[0] + 2.4 * lag[0], -0.16 * J.fh[1] + 2.4 * lag[1], -1 - 0.16 * J.fh[2] + 1.4 * lag[2]]),
        q2 = mad(q1, d, 0.13 * z),
        e = norm([d[0] + 1.6 * lag[0], d[1] + 1.6 * lag[1], d[2]]);
      this.tie.along(a, q1);
      this.t1.along(q1, q2);
      this.t2.along(q2, mad(q2, e, 0.13 * z));
    }
    for (const g of [-1, 1]) {
      const j = J.sd[g],
        q = this.sd[g],
        el = at(j.s, j.e, 0.56);
      q.ua.along(el, j.e);
      q.slv.along(j.s, el);
      q.fa.along(j.e, j.w);
      q.hand.along(mad(j.w, j.grip, -0.03 * z), mad(j.w, j.grip, 0.03 * z));
      if (this.long) {
        q.sho.along(j.h, j.k);
      } else {
        q.th.along(at(j.h, j.k, 0.62), j.k);
        q.sho.along(j.h, j.k);
      }
      q.shn.along(j.k, j.a);
      q.sole.set(j.ff, j.fl, j.fu, j.a);
      q.foot.set(j.ff, j.fl, j.fu, j.a);
    }
  }
}
/** Things in the hands: meshes along +z, all parts of a tool share one transform. */
export function tool(make, g = 0) {
  const o = new Builder();
  make(o);
  return o.s.map(s => new Part(toMesh(s), { id: s.id === 'handle' || s.thin ? 'grip' : s.id || 'tool', g }));
}
export const dumbbellTool = (r, g) => tool(o => dumbbell(o, O, Z, g, r), g);
