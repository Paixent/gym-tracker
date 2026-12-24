// Zustand der Simulation. Liegt im Speicher und, wenn der Browser es erlaubt, in localStorage.
import { blankState, demoState } from './demo.js';
import { GROUNDS } from './theme.js';

const KEY = 'gymtracker-simulation-3';
export let S = null;
/** Gilt nur für diese Sitzung: gewählter Monat, Filter, aufgeklappte Zeilen. */
export const ui = {};

export function loadState() {
  try {
    const raw = localStorage.getItem(KEY);
    const old = raw && JSON.parse(raw);
    if (old?.v === 3 && old.workouts && old.plans) {
      if (!GROUNDS.some(g => g.id === old.look.ground)) old.look.ground = GROUNDS[0].id; // Hintergrund aus einer früheren Fassung
      S = old; return;
    }
  } catch { /* kein Speicher oder kaputter Inhalt: mit Beispieldaten anfangen */ }
  S = fresh();
}
function fresh(blank) { const s = blank ? blankState() : demoState(); s.v = 3; s.custom = []; return s; }
/** Zurück auf die Beispieldaten oder, mit blank, auf eine ganz leere App. */
export function resetState(blank) { S = fresh(blank); for (const k of Object.keys(ui)) delete ui[k]; saveNow(); }

let timer;
export function save() { clearTimeout(timer); timer = setTimeout(saveNow, 250); }
export function saveNow() {
  clearTimeout(timer);
  try { localStorage.setItem(KEY, JSON.stringify(S)); } catch { /* dann eben nur bis zum Schließen */ }
}
addEventListener('pagehide', saveNow);
document.addEventListener('visibilitychange', () => { if (document.hidden) saveNow(); });
