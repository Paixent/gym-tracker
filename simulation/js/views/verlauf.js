// Verlauf: Kalender aus Hantelscheiben, die wichtigsten Zahlen und Wege zu den Einzelheiten.
import { S, ui } from '../store.js';
import { actions, push, render, views } from '../router.js';
import { addDays, addMonths, dayNo, fmtDay, fmtMonth, monthStart, relDay, weekday, weekStart, WEEKDAYS } from '../dates.js';
import { doneSets, isSick, sickDaysBetween, streak, visitsBetween, volume } from '../rules.js';
import { LIST } from '../achievements.js';
import { visited } from '../places.js';
import { act, esc, icon, move, n0, plural } from '../ui.js';
import { plate, plateSmall } from '../plates.js';
import { LEVEL, levelOf, workoutOn } from './tag.js';

function dayCell(d, month) {
  if (d.slice(0, 7) !== month.slice(0, 7)) return '<i></i>';
  const ws = workoutOn(d), sick = isSick(S, d), n = dayNo(d), today = d === S.day;
  let pic = '', what = 'kein Training';
  if (ws.length) { const l = Math.max(...ws.map(levelOf)); pic = plate(l); what = `Training, ${LEVEL[l]}`; } else if (sick) { pic = plate('k'); what = 'krank'; } else if (d < S.day) pic = plate('r');
  if (today && !ws.length) { pic = sick ? pic : `<span class="heute cut sel">${n}</span>`; what = 'heute' + (sick ? ', krank' : ''); }
  if (d > S.day) return `<i class="zukunft">${n}</i>`;
  return `<button ${act('tag', d)} aria-label="${fmtDay(d)}, ${what}" class="${today ? 'jetzt' : ''}">${pic}</button>`;
}
function calendar(month) {
  const next = addMonths(month, 1), wd = weekday(S.day), thisMonth = S.day.slice(0, 7) === month.slice(0, 7);
  let h = `<div class="cal">${WEEKDAYS.map((d, i) => `<b class="${thisMonth && i === wd ? 'now' : ''}">${d}</b>`).join('')}`;
  for (let w = weekStart(month); w < next; w = addDays(w, 7)) h += `<section>${Array.from({ length: 7 }, (_, c) => dayCell(addDays(w, c), month)).join('')}</section>`;
  return h + '</div>';
}
const tile = (ic, name, sub, to) => `<button class="karte kachel" ${act('oeffne', to)}><span class="kachelbild">${icon(ic, 24)}</span><span class="ab">${name}</span><span class="m s">${sub}</span></button>`;
views.verlauf = {
  html() {
    const m = ui.month || (ui.month = monthStart(S.day)), end = addDays(addMonths(m, 1), -1), first = S.workouts[0] ? monthStart(S.workouts[0].date) : m;
    const visits = visitsBetween(S, m, end), sick = sickDaysBetween(S, m, end), row = streak(S), gyms = visited(S).length, got = Object.keys(S.earned).length;
    const year = m.slice(0, 4) === S.day.slice(0, 4) ? '' : ' ' + m.slice(0, 4);
    return `<div class="scroll"><div class="kopf"><h1 class="t">${fmtMonth(m)}${year}</h1><button class="ib rechts" ${act('monat', -1)} aria-label="Voriger Monat" ${m <= first ? 'disabled' : ''}>${icon('left')}</button><button class="ib" ${act('monat', 1)} aria-label="Nächster Monat" ${m >= monthStart(S.day) ? 'disabled' : ''}>${icon('right')}</button></div>
${calendar(m)}
<div class="leg"><span>${plateSmall(1, 0.7)}Leicht</span><span>${plateSmall(2, 0.7)}Mittel</span><span>${plateSmall(3, 0.6)}Schwer</span><span>${plateSmall('k', 0.8)}Krank</span></div>
<div class="drei zahlen"><p><b>${visits}</b>${visits === 1 ? 'Besuch' : 'Besuche'}</p><p><b>${row}</b>${row === 1 ? 'Woche' : 'Wochen'} in Folge</p><p><b>${sick}</b>${sick === 1 ? 'Tag' : 'Tage'} krank</p></div>
<div class="kacheln">${tile('verlauf', 'Kraft', 'Gewichte und Rekorde', 'kraft')}${tile('training', 'Muskeln', 'Sätze und Menge', 'muskeln')}${tile('medal', 'Erfolge', `${got} von ${LIST.length}`, 'erfolge')}${tile('pin', 'Meine Gyms', gyms ? plural(gyms, 'Gym', 'Gyms') : 'Noch keins', 'orte')}</div>
${S.workouts.length ? `<section class="g"><h2 class="ab">Letzte Trainings</h2><div class="liste">${S.workouts.slice(-(ui.mehrTrainings || 5)).reverse().map(w => `<button class="li" ${act('tag', w.date)}><span class="mini">${plate(levelOf(w))}</span><span class="f"><span class="z" style="display:block">${esc(w.title)}</span><span class="m s" style="display:block">${relDay(w.date, S.day)}, ${plural(doneSets(w), 'Satz', 'Sätze')}, ${n0(volume(w))} kg</span></span><span class="pf">${icon('right', 22)}</span></button>`).join('')}</div>${S.workouts.length > (ui.mehrTrainings || 5) ? `<button class="klar mehr" ${act('mehrtrainings')}>Mehr zeigen</button>` : ''}</section>` : '<p class="leerstelle">Nach deinem ersten Training füllt sich der Kalender.</p>'}</div>`;
  },
  mount(el) { // Scheiben bauen sich beim ersten Öffnen einmal auf
    el.querySelectorAll('.cal button svg').forEach((s, i) => move(s, [{ transform: 'scale(.3)', opacity: 0 }, { transform: 'none', opacity: 1 }], 220, { delay: i * 9 }));
  },
};
Object.assign(actions, {
  oeffne: to => push(to),
  mehrtrainings() { ui.mehrTrainings = (ui.mehrTrainings || 5) + 15; render(); },
  monat(d) { ui.month = addMonths(ui.month, d); render(); move(document.querySelector('.v-verlauf .cal'), [{ transform: `translateX(${d * 28}px)`, opacity: 0 }, { transform: 'none', opacity: 1 }], 180); },
});
