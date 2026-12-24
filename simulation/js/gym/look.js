// The look: one place for room style, accent colour and outfit. Everything else asks for materials by name.
import { mix, norm, rgb } from './engine.js';
// moss family: this one value is the shirt and the paint; line/highlight (~#718C4E) and fill (~#364F29) are derived from it
const ACCENT = '#56733C',
  BONE = '#DCDCCB',
  BACKDROP = '#0A0D09';
const accentLine = a => mix(a, BONE, 0.2),
  accentFill = a => mix(a, BACKDROP, 0.42);
// material = [light, mid, dark, (outline)]
const clean = a => ({
  steel: ['#D6DDDF', '#9CA7AB', '#667075'],
  post: ['#D6DDDF', '#9CA7AB', '#667075'],
  frame: ['#6A757B', '#4A5459', '#30383C'],
  pad: ['#555D63', '#40474C', '#2E3438'],
  rubber: ['#3A4044', '#282D30', '#1A1E20'],
  stack: ['#6A757B', '#4A5459', '#30383C'],
  red: ['#E25B4F', '#C8372D', '#922820'],
  blue: ['#4B80D8', '#2C62B8', '#1F4683'],
  yellow: ['#F3CD63', '#E0B02B', '#A57E1A'],
  plate1: ['#E25B4F', '#C8372D', '#922820'],
  plate2: ['#4B80D8', '#2C62B8', '#1F4683'],
  plate3: ['#F3CD63', '#E0B02B', '#A57E1A'],
  safety: ['#E25B4F', '#C8372D', '#922820'],
  knob: ['#E25B4F', '#C8372D', '#922820'],
  pin: ['#F3CD63', '#E0B02B', '#A57E1A'],
  white: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  cover: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  arm: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  pot: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  leaf: ['#5DA35F', '#357A48', '#22563A'],
  water: ['#A9CFF0', '#78ACDD', '#4C80B4'],
  soil: ['#5A4636', '#46362A', '#33271E'],
  screen: [mix(a, '#ffffff', 0.2), a, mix(a, '#000000', 0.4)],
  mat: ['#4B80D8', '#2C62B8', '#1F4683'],
  matline: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  dbell: ['#646F76', '#485157', '#2A3135'],
  dcap: ['#D6DDDF', '#9CA7AB', '#667075'],
  accent: [mix(a, '#ffffff', 0.2), a, mix(a, '#000000', 0.4)],
  wood: ['#E2C08E', '#C99F66', '#8E6B3E'],
  canvas: ['#F4F4EE', '#E1E1DA', '#A9ABA3'],
  iron: ['#5E686E', '#434C52', '#272E32'],
  bone: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  rope: ['#F4F4EE', '#E1E1DA', '#A9ABA3'],
  raw: ['#D6DDDF', '#9CA7AB', '#667075'],
  rust: ['#C8CDCF', '#9CA7AB', '#667075'],
  chalk: ['#FAFAF6', '#E8E8E2', '#AEB0A8'],
  tape: ['#8A959B', '#6A757B', '#4A5459'],
  pipe: ['#D6DDDF', '#9CA7AB', '#667075'],
  cable: ['#3A4044', '#282D30', '#1A1E20'],
  door: ['#6A757B', '#4A5459', '#30383C']
});
const keller = a => ({
  steel: ['#B4B6AC', '#7E8179', '#42453F'], // raw steel: bars, rods, stack
  post: ['#6C7270', '#3B403F', '#181B1A', '#0A0C0B'], // black powder coat, worn: frames
  frame: ['#565C59', '#313634', '#161918', '#0A0C0B'],
  pad: ['#53554F', '#2F312D', '#171916', '#0A0B0A'],
  rubber: ['#454A47', '#252827', '#111413'],
  stack: ['#979A90', '#646860', '#33362F'],
  red: ['#7E4034', '#5E2D24', '#361813'],
  blue: ['#4A5A62', '#334047', '#1B2427'],
  yellow: ['#93793B', '#6F5A2A', '#3F3217'],
  plate1: ['#7A3F36', '#57302A', '#2E1714', '#130908'],
  plate2: ['#4C5A66', '#343F49', '#1A2127', '#0A0D10'],
  plate3: ['#93793B', '#6F5A2A', '#3F3217', '#171207'],
  safety: ['#9FA197', '#6E7168', '#3A3C36'],
  knob: ['#7A3F36', '#57302A', '#2E1714'],
  pin: ['#A98A42', '#856A30', '#4A3A1A'],
  white: ['#A9A99C', '#7E7F73', '#45473E'],
  cover: ['#686E69', '#454B47', '#202422', '#0C0E0D'],
  arm: ['#B4B6AC', '#7E8179', '#42453F'],
  pot: ['#7C7D72', '#56584E', '#2C2E28'],
  leaf: ['#5C7048', '#3D5231', '#223019'],
  water: ['#7E958E', '#54706A', '#2F453F'],
  soil: ['#3E332A', '#2C241D', '#1B1612'],
  screen: [mix(a, BONE, 0.42), accentLine(a), a],
  mat: ['#4A4F49', '#30352F', '#191C18'],
  matline: [mix(a, '#ffffff', 0.12), a, mix(a, '#000000', 0.4)],
  dbell: ['#737975', '#3F4542', '#1A1D1C', '#0A0B0B'],
  dcap: ['#B4B6AC', '#7E8179', '#42453F'],
  raw: ['#B9BBB0', '#8E9187', '#53564E'],
  rust: ['#7A4A2F', '#5C351F', '#361F13'],
  chalk: ['#DEDFD2', '#C2C4B6', '#8E9184'],
  tape: ['#8E918A', '#6A6D66', '#3F423C'],
  accent: [accentLine(a), a, accentFill(a), '#0C0F0A'],
  wood: ['#8A6E48', '#6A5234', '#3C2D1B', '#1A130B'],
  canvas: ['#A3A396', '#7F8074', '#4A4C43'],
  iron: ['#5B605D', '#353A38', '#171A19', '#0A0B0B'],
  bone: ['#C9C9B8', '#A3A394', '#66675B'],
  rope: ['#B7B7A6', '#8D8D7E', '#55564B'],
  concrete: ['#6A6C67', '#4C4E4A', '#2B2D2B'],
  pipe: ['#6F7266', '#4C4F45', '#262822'],
  copper: ['#6E6A48', '#4E4F34', '#2A2C1C'],
  cable: ['#2A2C2A', '#1A1C1A', '#0C0D0C'],
  door: ['#59635A', '#38423A', '#1C221D', '#0C0F0C'],
  bulb: ['#F6F2B4', '#EDE796', '#CFC66E'],
  shade: ['#59635A', '#38423A', '#1C221D', '#0C0F0C']
});
// lamp: position of the hanging light; pool: floor centre, full light up to r0, down to `min` at r1
const LAMP = { p: [5, 4, 5.6], c: [5, 4], r0: 1.6, r1: 6.8, min: 0.44 };
function makeLook(style = 'keller', accent = ACCENT) {
  const L = {
    style,
    accent,
    mats: (style === 'keller' ? keller : clean)(accent),
    lamp: style === 'keller' ? LAMP.p : null,
    shadow: style === 'keller' ? 0.52 : 0.34
  };
  L.pool = LAMP;
  L.dim =
    style === 'keller'
      ? (x, y) => {
          const t = Math.max(0, Math.min(1, (Math.hypot(x - LAMP.c[0], y - LAMP.c[1]) - LAMP.r0) / (LAMP.r1 - LAMP.r0)));
          return 1 - (1 - LAMP.min) * t * t * (3 - 2 * t);
        }
      : () => 1;
  return L;
}
// ---- outfit
const OUTFIT = { body: 'mann', shirt: ACCENT, pants: 'lang', pantsColor: '#15181A', hair: '#3A2A20', skin: '#D9A27B', shoes: '#1E2022' };
const lum = h => {
  const c = rgb(h);
  return (c[0] * 0.3 + c[1] * 0.59 + c[2] * 0.11) / 255;
};
function cloth(h) {
  const l = lum(h),
    d = l < 0.16; // dark cloth is lifted, otherwise black trousers sink into the black floor
  if (d) return [mix(h, '#ffffff', 0.25), mix(h, '#ffffff', 0.1), mix(h, '#000000', 0.3)];
  const m = l < 0.55; // muted colours: warm light side, not too deep shade, so the figure stands out from the room
  return [
    mix(h, m ? '#DDE3B4' : '#ffffff', m ? 0.3 : 0.2),
    m ? mix(h, '#DDE3B4', 0.05) : mix(h, '#000000', 0.07),
    mix(h, '#000000', m ? 0.36 : 0.42)
  ];
}
const RIM = norm([0.62, -0.7, 0.25]); // back light from the right, catches the edge of dark cloth
function outfitMats(o = {}) {
  o = { ...OUTFIT, ...o };
  const m = {
    shirt: cloth(o.shirt),
    pants: cloth(o.pantsColor),
    hair: [mix(o.hair, '#ffffff', 0.17), o.hair, mix(o.hair, '#000000', 0.38)],
    skin: [mix(o.skin, '#ffffff', 0.26), o.skin, mix(o.skin, '#3A1408', 0.3)],
    shoe: cloth(o.shoes),
    sole: ['#F2F3EE', '#D5D8D2', '#8E938E'],
    tie: [mix(o.shirt, '#ffffff', 0.2), o.shirt, mix(o.shirt, '#000000', 0.4)]
  };
  for (const k of ['pants', 'shoe']) if (lum(m[k][1]) < 0.2) m[k].rim = { L: RIM, t: 0.78, c: mix(m[k][1], '#B9C0A8', 0.45) };
  if (lum(m.shirt[1]) < 0.45) m.shirt.rim = { L: RIM, t: 0.86, c: mix(m.shirt[1], '#E6EBC8', 0.42) };
  return m;
}
export { ACCENT, BONE, BACKDROP, accentLine, accentFill, LAMP, makeLook, OUTFIT, outfitMats };
