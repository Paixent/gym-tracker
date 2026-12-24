// Prüft die Pläne: Wechsel, Wochentage, ausgelassene Tage, Verschieben. node test/plaene.mjs
import assert from 'node:assert/strict';
import { advance, cycleAt, dueOn, editCycle, fromTemplate, nextTraining, removeDay, shiftTo, short, TEMPLATES } from '../js/plans.js';
import { addDays } from '../js/dates.js';
const t = id => fromTemplate(TEMPLATES.find(x => x.id === id), '2026-10-29', 'p');
const names = (p, from, n, today = from) => Array.from({ length: n }, (_, i) => dueOn(p, addDays(from, i), today).day?.name || '-').join(' ');
let p = t('torso');
assert.equal(names(p, '2026-10-29', 7), 'Torso Limbs - Torso Limbs - Torso');
// Ausgelassen: Torso wartet, danach geht der Wechsel normal weiter.
assert.equal(names(p, '2026-10-31', 4), 'Torso Limbs - Torso');
advance(p, 'p-0', '2026-10-31');
assert.equal(names(p, '2026-11-01', 3), 'Limbs - Torso');
// Nach Limbs vergeht die Pause von allein, auch wenn man eine Woche nichts macht.
advance(p, 'p-1', '2026-11-01');
assert.equal(dueOn(p, '2026-11-02', '2026-11-02').day, null);
assert.equal(dueOn(p, '2026-11-09', '2026-11-09').day.name, 'Torso');
// Läuft nach Kalender weiter: nichts wartet.
p = t('torso'); p.missed = 'WEITER';
assert.equal(names(p, '2026-10-31', 4), '- Torso Limbs -');
advance(p, 'p-0', '2026-10-31');
assert.equal(names(p, '2026-10-31', 4), '- Torso Limbs -');
// Anderen Tag vorgezogen: der Wechsel macht nach diesem Tag weiter.
p = t('torso'); advance(p, 'p-1', '2026-10-29');
assert.equal(names(p, '2026-10-30', 3), '- Torso Limbs');
p = t('ppl'); shiftTo(p, 2, '2026-10-29');
assert.equal(names(p, '2026-10-29', 3), 'Beine - Push');
assert.equal(nextTraining(p, '2026-10-29', '2026-10-29').day.name, 'Push');
// Feste Wochentage: Donnerstag, 29. Oktober 2026.
p = t('upper');
assert.equal(names(p, '2026-10-26', 7, '2026-10-29'), 'Upper Lower - Upper Lower - -');
advance(p, 'p-0', '2026-10-29');
assert.equal(dueOn(p, '2026-10-30', '2026-10-29').day.name, 'Lower');
// Bearbeiten ändert nicht, was heute dran ist.
p = t('torso'); shiftTo(p, 1, '2026-10-29');
editCycle(p, '2026-10-29', l => [{ id: null, now: false }, ...l]);
assert.equal(dueOn(p, '2026-10-29', '2026-10-29').day.name, 'Limbs');
removeDay(p, 'p-1', '2026-10-29');
assert.deepEqual(p.cycle, [null, 'p-0', null]); assert.equal(p.days.length, 1); assert.ok(cycleAt(p, '2026-10-29') < 3);
removeDay(p, 'p-0', '2026-10-29');
assert.equal(dueOn(p, '2026-10-29', '2026-10-29'), null);
// Nur Pausen, leerer Wechsel und alle Vorlagen: kein Absturz, jede Vorlage hat Training.
p = t('torso'); p.cycle = [null, null]; assert.equal(nextTraining(p, '2026-10-29', '2026-10-29'), null); assert.equal(dueOn(p, '2027-10-29', '2027-10-29').day, null);
p.cycle = []; assert.equal(dueOn(p, '2026-10-29', '2026-10-29'), null); advance(p, 'p-0', '2026-10-29');
for (const x of TEMPLATES) assert.ok(nextTraining(t(x.id), '2026-10-29', '2026-10-29'), x.id);
assert.equal(short('Torso'), 'Torso'); assert.equal(short('Oberkörper'), 'Oberk.'); assert.equal(short('Ganzkörper A'), 'Ganz A'); assert.equal(short('Tag 1 lang'), 'Tag 1.');
console.log('Pläne: alle Prüfungen bestanden');
