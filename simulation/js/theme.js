// Aussehen der App: eine Farbe und ein Hintergrund. Alle anderen Farben rechnet derive() daraus aus.
// Der obere Teil benutzt nur Zahlen und Texte und lässt sich eins zu eins nach Kotlin übertragen.

export const COLORS = [
  { id: 'moos', name: 'Moos', hex: '#364F29' },
  { id: 'stahlblau', name: 'Stahlblau', hex: '#29414F' },
  { id: 'violett', name: 'Violett', hex: '#43345A' },
  { id: 'ochsenblut', name: 'Ochsenblut', hex: '#572018' },
  { id: 'rost', name: 'Rost', hex: '#74391F' },
  { id: 'senf', name: 'Senf', hex: '#6E5A1C' },
  { id: 'knochen', name: 'Knochen', hex: '#C9C6AE' },
];

export const GROUNDS = [
  { id: 'dunkel', name: 'Dunkel' },
  { id: 'schwarz', name: 'Schwarz' },
  { id: 'hell', name: 'Hell' },
];

export const PRESETS = [
  { id: 'gruen', name: 'Schwarz-Grün', hex: '#364F29', ground: 'dunkel' },
  { id: 'blau', name: 'Schwarz-Blau', hex: '#29414F', ground: 'dunkel' },
  { id: 'rot', name: 'Schwarz-Rot', hex: '#572018', ground: 'dunkel' },
  { id: 'hell', name: 'Hell', hex: '#364F29', ground: 'hell' },
];

// ---------------------------------------------------------------- Farbraum OKLCH
const toLinear = v => (v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4);
const toGamma = v => (v <= 0.0031308 ? v * 12.92 : 1.055 * v ** (1 / 2.4) - 0.055);
const channels = hex => [1, 3, 5].map(i => toLinear(parseInt(hex.slice(i, i + 2), 16) / 255));

/** '#RRGGBB' -> { l: 0..1, c: 0..0.32, h: 0..360 } */
export function toLch(hex) {
  const [r, g, b] = channels(hex);
  const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  const A = 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s;
  const B = 0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s;
  return {
    l: 0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
    c: Math.hypot(A, B),
    h: (Math.atan2(B, A) * 180 / Math.PI + 360) % 360,
  };
}

function lchToLinear(L, C, H) {
  const a = C * Math.cos(H * Math.PI / 180), b = C * Math.sin(H * Math.PI / 180);
  const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
}

const inGamut = rgb => rgb.every(v => v >= -0.0005 && v <= 1.0005);

/** Nicht darstellbare Farben verlieren so lange Sättigung, bis sie passen. Helligkeit und Farbton bleiben. */
export function toHex(L, C, H) {
  const light = Math.min(1, Math.max(0, L));
  let rgb = lchToLinear(light, C, H);
  if (!inGamut(rgb)) {
    let lo = 0, hi = C;
    for (let i = 0; i < 14; i++) {
      const mid = (lo + hi) / 2;
      if (inGamut(lchToLinear(light, mid, H))) lo = mid; else hi = mid;
    }
    rgb = lchToLinear(light, lo, H);
  }
  return '#' + rgb.map(v => Math.round(toGamma(Math.min(1, Math.max(0, v))) * 255).toString(16).padStart(2, '0')).join('').toUpperCase();
}

const luminance = hex => { const [r, g, b] = channels(hex); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };

export function contrast(a, b) {
  const x = luminance(a), y = luminance(b);
  return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
}

/** Schiebt die Helligkeit in Richtung dir (+1 heller, -1 dunkler), bis der Kontrast gegen alle Gründe reicht. */
function push(L, C, H, against, min, dir) {
  let l = L;
  for (;;) {
    const hex = toHex(l, C, H);
    if (against.every(g => contrast(hex, g) >= min) || (dir < 0 ? l <= 0 : l >= 1)) return { hex, l };
    l += dir * 0.005;
  }
}

// ---------------------------------------------------------------- Ableitung
// Je Rolle: Helligkeit und größte Sättigung. Flächen sind fast neutral und nur einen Hauch in der gewählten Farbe getönt.
const DARK = {
  bg: [0.168, 0.008], surface: [0.200, 0.010], surfaceHigh: [0.243, 0.012], line: [0.302, 0.014], lineStrong: [0.390, 0.016],
  steel: [0.520, 0.018], muted: [0.680, 0.016], text: [0.935, 0.008],
};
const BLACK = { ...DARK, bg: [0, 0], surface: [0.165, 0.008], surfaceHigh: [0.215, 0.011], line: [0.275, 0.013] };
const LIGHT = {
  bg: [0.995, 0.002], surface: [0.972, 0.005], surfaceHigh: [0.942, 0.008], line: [0.880, 0.010], lineStrong: [0.780, 0.014],
  steel: [0.600, 0.018], muted: [0.470, 0.018], text: [0.230, 0.012],
};
const BASE = { dunkel: DARK, schwarz: BLACK, hell: LIGHT };

const hueDistance = (a, b) => { const d = Math.abs(a - b) % 360; return Math.min(d, 360 - d); };

/** Aus einer beliebigen Farbe und einem Hintergrund alle Farben der App. */
export function derive(seedHex, ground) {
  const seed = toLch(seedHex), base = BASE[ground] || DARK, dark = base !== LIGHT, dir = dark ? 1 : -1;
  const grey = seed.c < 0.012, hue = grey ? 140 : seed.h, tint = grey ? 0.25 : 1;
  const out = {};
  for (const [role, [L, C]] of Object.entries(base)) out[role] = toHex(L, C * tint, hue);
  const grounds = [out.bg, out.surface, out.surfaceHigh];

  // Fläche: genau die gewählte Farbe, solange man sie vom Hintergrund unterscheiden kann
  const chroma = grey ? seed.c : Math.max(seed.c, 0.02), minFill = dark ? 1.5 : 1.6;
  out.accent = contrast(seedHex, out.bg) >= minFill ? seedHex.toUpperCase() : push(seed.l, chroma, hue, [out.bg], minFill, dir).hex;

  // Schrift darauf: fast weiß oder fast schwarz, notfalls ganz (eines davon schafft immer 4,5)
  const inks = [toHex(0.97, 0.006 * tint, hue), toHex(0.17, 0.008 * tint, hue)];
  let on = contrast(inks[0], out.accent) >= 4.5 ? inks[0] : inks[1];
  if (contrast(on, out.accent) < 4.5) on = contrast('#FFFFFF', out.accent) >= contrast('#000000', out.accent) ? '#FFFFFF' : '#000000';
  out.onAccent = on;
  out.accentEdge = toHex(toLch(out.accent).l + (luminance(on) > luminance(out.accent) ? 0.07 : -0.09), chroma, hue); // feiner Rand der Haupttaste

  // Linien, Symbole und kleine Schrift in Akzentfarbe
  const lineC = grey ? seed.c : Math.min(0.3, seed.c * 1.25);
  const line = push(dark ? Math.max(0.53, seed.l) : Math.min(0.46, seed.l), dark ? lineC : seed.c, hue, grounds, 3, dir);
  out.accentLine = line.hex;
  out.accentText = push(line.l, dark ? lineC : seed.c, hue, grounds, 4.5, dir).hex;
  out.accentDim = toHex(dark ? (ground === 'schwarz' ? 0.235 : 0.265) : 0.925, Math.min(0.032, seed.c * 0.5), hue); // Schiene von Balken, aktiver Bereich unten

  // Drei Stufen für den Kalender: leicht, mittel, schwer
  const step = toLch(out.accentLine).l, low = dark ? 0.29 : 0.86;
  out.level1 = toHex(low, chroma * 0.75, hue);
  out.level2 = toHex(low + (step - low) * 0.45, chroma, hue);
  out.level3 = out.accentLine;

  // Warnfarbe weicht aus, wenn die gewählte Farbe selbst rot oder rostig ist
  const clash = seed.c > 0.05 && hueDistance(hue, 28) < 38;
  const alarm = clash ? [dark ? 0.76 : 0.42, dark ? 0.13 : 0.09, 82] : [dark ? 0.66 : 0.48, 0.16, 27];
  out.danger = push(...alarm, grounds, 4.5, dir).hex;
  return out;
}

// ---------------------------------------------------------------- Anwenden im Browser
const kebab = role => role.replace(/[A-Z]/g, c => '-' + c.toLowerCase());
const app = () => document.getElementById('app');

/** Als Text für ein style-Attribut, damit eine Vorschau andere Farben zeigen kann als die App. */
export const styleOf = colors => Object.entries(colors).map(([k, v]) => `--${kebab(k)}:${v}`).join(';');

let current = {};
export function applyLook({ hex, ground }) {
  current = derive(hex, ground);
  const el = app();
  for (const [k, v] of Object.entries(current)) el.style.setProperty('--' + kebab(k), v);
  el.dataset.ground = ground;
}

/** Farbe nach Rolle, zum Beispiel color('accentLine') für das Gym. */
export const color = role => current[role];

export const calm = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Die neuen Farben breiten sich in 0,4 s als Kreis von (x, y) aus. change() setzt Zustand und Anzeige um. */
export function spreadLook(look, x, y, change) {
  const run = () => { applyLook(look); change(); };
  if (calm()) return run();
  const el = app();
  if (!document.startViewTransition) {
    run();
    el.animate([{ opacity: 0.3 }, { opacity: 1 }], { duration: 250, easing: 'ease-out' });
    return;
  }
  const box = el.getBoundingClientRect();
  const cx = x - box.left, cy = y - box.top;
  const r = Math.hypot(Math.max(cx, box.width - cx), Math.max(cy, box.height - cy));
  document.startViewTransition(run).ready.then(() => {
    document.documentElement.animate(
      { clipPath: [`circle(0px at ${cx}px ${cy}px)`, `circle(${r}px at ${cx}px ${cy}px)`] },
      { duration: 400, easing: 'cubic-bezier(0.3, 0, 0.2, 1)', pseudoElement: '::view-transition-new(app)' },
    );
  }).catch(() => {});
}
