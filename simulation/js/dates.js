// Tage als Text 'JJJJ-MM-TT'. Gerechnet wird in UTC, damit die Sommerzeit nichts verschiebt.
const DAY = 864e5;
const ms = s => Date.UTC(+s.slice(0, 4), +s.slice(5, 7) - 1, +s.slice(8, 10));
const iso = t => new Date(t).toISOString().slice(0, 10);

export const addDays = (s, n) => iso(ms(s) + n * DAY);
export const daysBetween = (a, b) => Math.round((ms(b) - ms(a)) / DAY);
export const weekday = s => (new Date(ms(s)).getUTCDay() + 6) % 7; // 0 = Montag
export const weekStart = s => addDays(s, -weekday(s));
export const monthStart = s => s.slice(0, 8) + '01';
export const addMonths = (s, n) => { const d = new Date(ms(monthStart(s))); d.setUTCMonth(d.getUTCMonth() + n); return iso(d.getTime()); };
export const dayNo = s => +s.slice(8, 10);

export const WEEKDAYS = ['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So'];
const f = opt => { const x = new Intl.DateTimeFormat('de-DE', { timeZone: 'UTC', ...opt }); return s => x.format(ms(s)); };
export const fmtLong = f({ weekday: 'long', day: 'numeric', month: 'long' });
export const fmtDay = f({ day: 'numeric', month: 'long' });
export const fmtShort = s => `${dayNo(s)}.${+s.slice(5, 7)}.`;
export const fmtMonth = f({ month: 'long' });
export const fmtMonthShort = s => fmtMonth(s).slice(0, 3);
export const fmtWeekday = f({ weekday: 'long' });

export const timeNow = () => { const d = new Date(); return `${d.getHours()}:${String(d.getMinutes()).padStart(2, '0')}`; };
/** 'Heute', 'Gestern' oder das Datum. */
export function relDay(s, today) {
  const d = daysBetween(s, today);
  return d === 0 ? 'Heute' : d === 1 ? 'Gestern' : d > 1 && d < 7 ? fmtWeekday(s) : fmtDay(s);
}
