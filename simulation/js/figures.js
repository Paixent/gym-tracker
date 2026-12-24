// Zahlen eines Satzes als Text, je nachdem, was eine Übung misst.
import { kg } from './ui.js';
export const COLS = {
  GEWICHT_WDH: [{ f: 'w', label: 'kg', step: 2.5, min: 0, max: 999, name: 'Gewicht in kg' }, { f: 'r', label: 'Wdh', step: 1, min: 0, max: 100, name: 'Wiederholungen' }],
  KOERPERGEWICHT_WDH: [{ f: 'w', label: '± kg', step: 2.5, min: -200, max: 300, name: 'Zusatzgewicht in kg' }, { f: 'r', label: 'Wdh', step: 1, min: 0, max: 200, name: 'Wiederholungen' }],
  ZEIT: [{ f: 'sec', label: 'Sekunden', step: 5, min: 0, max: 7200, name: 'Zeit in Sekunden' }],
  STRECKE: [{ f: 'km', label: 'km', step: 0.1, min: 0, max: 300, name: 'Strecke in km' }, { f: 'min', label: 'Min', step: 1, min: 0, max: 900, name: 'Zeit in Minuten' }],
};
export const colsOf = ex => COLS[ex.tracking] || COLS.GEWICHT_WDH;
export function setText(s, ex) {
  if (ex.tracking === 'ZEIT') return `${s.sec || 0} s`;
  if (ex.tracking === 'STRECKE') return `${kg(s.km || 0)} km`;
  if (ex.tracking === 'KOERPERGEWICHT_WDH') return s.w ? `${s.w > 0 ? '+' : ''}${kg(s.w)} × ${s.r}` : `${s.r} Wdh`;
  return `${kg(s.w)} × ${s.r}`;
}
export const setTextLong = (s, ex) => (ex.tracking === 'GEWICHT_WDH' ? `${kg(s.w)} kg × ${s.r}` : setText(s, ex));
export const EMPTY = { GEWICHT_WDH: { w: 20, r: 10 }, KOERPERGEWICHT_WDH: { w: 0, r: 10 }, ZEIT: { sec: 45 }, STRECKE: { km: 2, min: 12 } };
