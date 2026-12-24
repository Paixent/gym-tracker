// Einstieg: Zustand laden, Farben setzen, Bereiche anmelden, Simulationsfeld bedienen.
import { loadCatalog, addExercise } from './catalog.js';
import { S, loadState, resetState, save, ui } from './store.js';
import { applyLook } from './theme.js';
import { loadGymView } from './gymview.js';
import { actions, closeAll, go, here, listen, render, startAt, views, watchRun } from './router.js';
import { addDays, fmtLong } from './dates.js';
import { intakeKey, intakeStatus } from './rules.js';
import { KNOWN, placeById } from './places.js';
import { esc, icon, move, toast } from './ui.js';
import './views/heute.js';
import './views/tag.js';
import { finish, miniBar } from './views/training.js';
import './views/exercises.js';
import './views/verlauf.js';
import './views/stats.js';
import { celebrate } from './views/erfolge.js';
import './views/orte.js';
import { settleGym } from './views/gym.js';
import './views/settings.js';
import './views/plan.js';
import './views/supplements.js';

const $ = id => document.getElementById(id);

// ---------------------------------------------------------------- Simulationsfeld
const place = () => (S.sim.place === 'neu' ? 'Unbekanntes Gym' : placeById(S, S.sim.place)?.name || 'Mein Stammgym');
const BUTTONS = [['weiter', () => 'Tag weiter'], ['musik', () => (S.sim.playing ? 'Musik auf dem Handy: an' : 'Musik auf dem Handy: aus')], ['ort', () => `Du bist hier: ${place()}`], ['banner', () => 'Benachrichtigung zeigen'], ['schenken', () => '500 Coins schenken'], ['leer', () => 'Ganz neu anfangen'], ['vonvorn', () => 'Beispieldaten zurückholen']];
function paintPanel() {
  $('panel').innerHTML = `<h1>Simulation</h1><p>Hier probierst du die App aus, bevor sie gebaut wird. Alle Daten sind erfunden, deine Eingaben bleiben in diesem Browser.</p><p class="tag" id="tag">${fmtLong(S.day)}</p><ul>${BUTTONS.map(([a, l]) => `<li><button class="btn cut" data-a="${a}" id="p-${a}">${esc(l())}</button></li>`).join('')}<li class="zu"><button class="btn cut" data-a="panelzu">Schließen</button></li></ul>`;
}
function paintDay() { paintPanel(); $('strip-text').textContent = `Simulation, ${fmtLong(S.day)}`; }
const panel = open => { $('panel').classList.toggle('auf', open); $('strip').setAttribute('aria-expanded', open); };
$('strip').addEventListener('click', () => panel(!$('panel').classList.contains('auf')));
$('app').addEventListener('pointerdown', e => { if (!e.target.closest('#strip')) panel(false); });
let armed = {};
/** Zweimal tippen, statt eine Rückfrage zu öffnen. */
function sure(id, el, f) {
  const label = el.textContent;
  if (Date.now() - (armed[id] || 0) > 3000) { armed[id] = Date.now(); el.textContent = 'Sicher? Nochmal tippen'; setTimeout(() => { if (el.isConnected) el.textContent = label; }, 3000); return; }
  armed = {}; f();
}
function restart(blank, text) { clearBanner(); resetState(blank); settleGym(); applyLook(S.look); paintDay(); go('heute'); panel(false); toast(text); }
Object.assign(actions, {
  panelzu: () => panel(false),
  weiter() {
    if (S.run) { const w = finish(true); toast(w ? 'Training von selbst beendet, deine Sätze sind gespeichert' : 'Training ohne Sätze beendet'); }
    S.day = addDays(S.day, 1); delete ui.month; delete ui.taken; delete ui.supp; clearBanner();
    save(); paintDay(); closeAll(true); if (['fertig', 'training'].includes(here())) go('heute'); else render(); panel(false); celebrate();
  },
  banner() { panel(false); const x = nextReminder(); showBanner(x); },
  schenken() { S.coins.push({ key: `test:${Date.now()}`, amount: 500, reason: 'VERKAUF', text: 'Geschenkt zum Testen', date: S.day }); save(); render(); panel(false); toast('500 Coins sind da'); },
  musik() { S.sim.playing = !S.sim.playing; save(); paintPanel(); render(); },
  ort() { const l = [...KNOWN.map(p => p.id), 'neu']; S.sim.place = l[(l.indexOf(S.sim.place) + 1) % l.length]; save(); paintPanel(); },
  leer: (v, el) => sure('leer', el, () => restart(true, 'So sieht die App ganz am Anfang aus')),
  vonvorn: (v, el) => sure('vonvorn', el, () => restart(false, 'Die Beispieldaten sind zurück')),
});

// ---------------------------------------------------------------- Erinnerung wie auf Android
let laterTimer;
const nextReminder = () => { const all = S.supps.flatMap(s => s.times.map(t => ({ s, t }))); return all.find(x => intakeStatus(S, x.s, S.day, x.t) === 'OFFEN') || all.at(-1) || null; };
function clearBanner() { clearTimeout(laterTimer); $('banner').textContent = ''; }
function showBanner(x) {
  clearBanner();
  if (!x) { toast('Trag erst ein Supplement ein'); return; }
  $('banner').innerHTML = `<div class="no" role="alertdialog" aria-label="Erinnerung"><p class="von s m"><i>${icon('training', 18)}</i>Gym-Tracker<span style="margin-left:auto">jetzt</span></p><p class="z" style="margin-top:10px">Zeit für ${esc(x.s.name)}</p><p class="m">${esc(x.s.amount)}</p><div class="btns"><button class="btn cut klein acc" data-a="bgenommen">${icon('check', 22)}Genommen</button><button class="btn cut klein" data-a="bspaeter">In 30 Minuten</button></div></div>`;
  move($('banner').firstChild, [{ transform: 'translateY(-130%)' }, { transform: 'none' }], 300);
  actions.bgenommen = () => { S.intake[intakeKey(x.s, S.day, x.t)] ||= new Date().toTimeString().slice(0, 5).replace(/^0/, ''); (ui.taken ||= {})[intakeKey(x.s, S.day, x.t)] = 1; save(); hide(); render(); toast(`${x.s.name} abgehakt`); };
  actions.bspaeter = () => { hide(); toast('Kommt wieder. In der Simulation nach 10 Sekunden.'); laterTimer = setTimeout(() => showBanner(x), 10000); };
  const hide = () => { const n = $('banner').firstChild, a = move(n, [{ transform: 'none' }, { transform: 'translateY(-130%)' }], 180, { fill: 'both' }); if (a) a.finished.then(() => n.remove(), () => n.remove()); else n?.remove(); };
}

// ---------------------------------------------------------------- Bildzähler
let fpsBox = null;
function fps() {
  if (!S.fps) { fpsBox?.remove(); fpsBox = null; return; }
  if (!fpsBox) { fpsBox = document.createElement('div'); fpsBox.className = 'fps'; $('app').append(fpsBox); let n = 0, t0 = performance.now(), prev = t0, worst = 0; const f = t => { if (!fpsBox) return; n++; worst = Math.max(worst, t - prev); prev = t; if (t - t0 > 500) { fpsBox.textContent = `${Math.round(n * 1000 / (t - t0))} Bilder/s, längstes ${Math.round(worst)} ms`; n = 0; t0 = t; worst = 0; } requestAnimationFrame(f); }; requestAnimationFrame(f); }
}

// ---------------------------------------------------------------- Start
async function boot() {
  try { await loadCatalog(); } catch (e) { $('stage').innerHTML = `<div class="screen"><div class="scroll"><p class="ab">Die Übungsliste fehlt</p><p class="m">Lade die Seite neu.</p></div></div>`; throw e; }
  loadState();
  for (const ex of S.custom) addExercise(ex);
  applyLook(S.look);
  await loadGymView();
  settleGym();
  watchRun(miniBar);
  listen();
  const base = views.einstellungen.after; views.einstellungen.after = (...a) => { base?.(...a); fps(); };
  paintDay(); fps();
  startAt(location.hash.slice(1) || 'heute');
}
boot();
