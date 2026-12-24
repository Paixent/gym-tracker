// Übungsliste und Suche. Verzeiht Tippfehler, kennt englische Namen, Muskeln und Geräte.
export const EQUIPMENT = { LANGHANTEL: 'Langhantel', KURZHANTEL: 'Kurzhanteln', SZ_STANGE: 'SZ-Stange', KABEL: 'Kabelzug', MASCHINE: 'Maschine', KETTLEBELL: 'Kettlebell', KOERPERGEWICHT: 'Körpergewicht', BAND: 'Band', SMITH: 'Multipresse', CARDIO: 'Ausdauer', SONSTIGES: 'Sonstiges' };
export const GROUPS = { BRUST: 'Brust', RUECKEN: 'Rücken', BEINE: 'Beine', SCHULTERN: 'Schultern', ARME: 'Arme', RUMPF: 'Rumpf' };
const MUSCLES = {
  BRUST: ['BRUST', 'Brust'], RUECKEN_LAT: ['RUECKEN', 'Latissimus'], RUECKEN_OBERER: ['RUECKEN', 'Oberer Rücken'], RUECKEN_UNTERER: ['RUECKEN', 'Unterer Rücken'], TRAPEZ: ['RUECKEN', 'Trapez'],
  SCHULTER_VORNE: ['SCHULTERN', 'Vordere Schulter'], SCHULTER_SEITE: ['SCHULTERN', 'Seitliche Schulter'], SCHULTER_HINTEN: ['SCHULTERN', 'Hintere Schulter'],
  BIZEPS: ['ARME', 'Bizeps'], TRIZEPS: ['ARME', 'Trizeps'], UNTERARME: ['ARME', 'Unterarme'], BAUCH: ['RUMPF', 'Bauch'], SEITLICHE_BAUCHMUSKELN: ['RUMPF', 'Seitlicher Bauch'],
  GESAESS: ['BEINE', 'Gesäß'], BEINE_VORNE: ['BEINE', 'Vorderer Oberschenkel'], BEINE_HINTEN: ['BEINE', 'Hinterer Oberschenkel'], ADDUKTOREN: ['BEINE', 'Adduktoren'], ABDUKTOREN: ['BEINE', 'Abduktoren'], WADEN: ['BEINE', 'Waden'],
};
export const groupOf = m => MUSCLES[m]?.[0];
export const muscleName = m => MUSCLES[m]?.[1] || m;
export const groupsOf = ex => [...new Set(ex.primary.map(groupOf))];
export const subtitle = ex => `${groupsOf(ex).map(g => GROUPS[g]).join(' und ')}, ${EQUIPMENT[ex.equipment]}`;

let list = [], byId = new Map();
const fold = s => s.toLowerCase().replace(/ä|ae/g, 'a').replace(/ö|oe/g, 'o').replace(/ü|ue/g, 'u').replace(/ß/g, 'ss').replace(/[^a-z0-9]+/g, ' ').trim();

export async function loadCatalog() {
  const res = await fetch('data/exercises.json');
  const data = await res.json();
  setCatalog(Array.isArray(data) ? data : data.exercises);
}
export function setCatalog(items) {
  list = items.map(ex => {
    const names = [ex.nameDe, ex.nameEn, ...(ex.aliases || [])].filter(Boolean).map(fold);
    const extra = [...ex.primary.map(m => fold(muscleName(m))), ...groupsOf(ex).map(g => fold(GROUPS[g])), fold(EQUIPMENT[ex.equipment])];
    return { ...ex, _first: names[0], _names: [...new Set(names.join(' ').split(' '))], _joined: names.map(n => n.replace(/ /g, '')), _extra: [...new Set(extra.join(' ').split(' '))] };
  });
  byId = new Map(list.map(e => [e.id, e]));
}
export const exercise = id => byId.get(id) || { id, nameDe: 'Unbekannte Übung', equipment: 'SONSTIGES', tracking: 'GEWICHT_WDH', primary: [], secondary: [], stepsDe: [] };
export const allExercises = () => list;
export const addExercise = ex => setCatalog([...list, ex]);

/** Bildausschnitt aus einem Sammelbild, als Maske in der Textfarbe des Designs. which = 0 Anfang, 1 Ende. */
const sprite = (url, x, y, cols, rows) => `<i class="sp" style="--b:url(../data/${url});--g:${cols * 100}% ${rows * 100}%;--o:${cols > 1 ? x / (cols - 1) * 100 : 0}% ${rows > 1 ? y / (rows - 1) * 100 : 0}%"></i>`;
export const picture = (ex, which) => (ex.bild && (!which || ex.bild[2]) ? sprite(`bild-${ex.bild[0]}.webp`, which, ex.bild[1], 2, 4) : '');
export const thumb = ex => (ex.mini ? sprite(`mini-${ex.mini[0]}.webp`, ex.mini[1] % 8, Math.floor(ex.mini[1] / 8), 8, 6) : '');

/** Höchstens max Vertipper zwischen q und dem Anfang von word (auch vertauschte Buchstaben). */
function nearPrefix(q, word, max) {
  if (Math.abs(q[0].charCodeAt(0) - word.charCodeAt(0)) && q[1] !== word[1] && q[0] !== word[1]) return false;
  const n = q.length, m = Math.min(word.length, n + max);
  let a = [], b = Array.from({ length: m + 1 }, (_, j) => j), p = [];
  for (let i = 1; i <= n; i++) {
    p = a; a = b; b = [i];
    for (let j = 1; j <= m; j++) {
      const same = q[i - 1] === word[j - 1];
      b[j] = Math.min(a[j] + 1, b[j - 1] + 1, a[j - 1] + (same ? 0 : 1));
      if (i > 1 && j > 1 && q[i - 1] === word[j - 2] && q[i - 2] === word[j - 1]) b[j] = Math.min(b[j], p[j - 2] + 1);
    }
  }
  return Math.min(...b) <= max;
}
function score(ex, tokens) {
  let sum = 0;
  for (const q of tokens) {
    let s = 0;
    if (ex._first.startsWith(q)) s = 9;
    else if (ex._names.some(w => w.startsWith(q))) s = 8;
    else if (q.length > 2 && ex._joined.some(w => w.includes(q))) s = 6;
    else if (ex._extra.some(w => w.startsWith(q))) s = 5;
    else if (q.length > 3) {
      const max = q.length > 7 ? 2 : 1;
      if (ex._names.some(w => nearPrefix(q, w, max))) s = 3;
      else if (ex._extra.some(w => nearPrefix(q, w, max))) s = 2;
    }
    if (!s) return 0;
    sum += s;
  }
  return sum;
}
/** Ohne Suchtext stehen die eigenen Übungen oben: often(id) sagt, wie oft man sie schon gemacht hat. */
export function search(text, group, equipment, often = () => 0) {
  const tokens = fold(text || '').split(' ').filter(Boolean);
  const hits = [];
  for (const ex of list) {
    if (group && !ex.primary.some(m => groupOf(m) === group)) continue;
    if (equipment && ex.equipment !== equipment) continue;
    const s = tokens.length ? score(ex, tokens) : 1 + often(ex.id);
    if (s) hits.push([s, ex]);
  }
  return hits.sort((a, b) => b[0] - a[0] || a[1].popularity - b[1].popularity || (tokens.length ? a[1].nameDe.length - b[1].nameDe.length : 0) || a[1].nameDe.localeCompare(b[1].nameDe, 'de')).map(h => h[1]);
}
/** Für die Beispieldaten: Kennung, sonst die beste Übung zu diesem Namen. */
export const byName = name => (byId.has(name) ? name : null) || (list.find(e => e.nameDe === name) || search(name.replace(/-/g, ' '))[0])?.id;
