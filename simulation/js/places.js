// Orte: In welchem Gym trainiert wird. Die echte App nimmt den Standort beim Tippen auf „Ich bin im Gym“
// und vergleicht ihn mit einer Gym-Liste, die in der App steckt. Hier sind Ort und Namen erfunden.
export const KNOWN = [
  { id: 'stamm', name: 'Mein Stammgym', lat: 52.5262, lon: 13.4085 },
  { id: 'nord', name: 'Gym Nord', lat: 52.5466, lon: 13.3920 },
  { id: 'park', name: 'Gym am Park', lat: 52.5106, lon: 13.3625 },
  { id: 'kanal', name: 'Gym am Kanal', lat: 52.4962, lon: 13.4205 },
  { id: 'west', name: 'Gym West', lat: 52.5058, lon: 13.3305 },
  { id: 'ost', name: 'Gym Ost', lat: 52.5160, lon: 13.4545 },
];
export const placeById = (state, id) => KNOWN.find(p => p.id === id) || state.places.find(p => p.id === id) || null;
/** Alle Gyms mit Besuchen: { place, visits, last }, das meistbesuchte zuerst. */
export function visited(state) {
  const m = new Map();
  for (const w of state.workouts) {
    if (!w.place) continue;
    const x = m.get(w.place) || { place: placeById(state, w.place), days: new Set(), last: '' };
    x.days.add(w.date); if (w.date > x.last) x.last = w.date;
    m.set(w.place, x);
  }
  return [...m.values()].filter(x => x.place).map(x => ({ place: x.place, visits: x.days.size, last: x.last })).sort((a, b) => b.visits - a.visits);
}
