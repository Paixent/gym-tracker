// Erfolge: was geschafft ist und wie weit man beim Rest ist.
import { S, save } from '../store.js';
import { actions, openSheet, render, sheets, views } from '../router.js';
import { fmtDay } from '../dates.js';
import { byId, collect, GROUPS, LIST, upcoming } from '../achievements.js';
import { act, back, btn, icon, n0, toast } from '../ui.js';

const ICON = { dran: 'plan', gesund: 'heart', kraft: 'training', orte: 'pin', gym: 'hammer' };
const LEN = 2 * Math.PI * 26;
const ring = (a, size = 60) => { const got = S.earned[a.id], part = got ? 1 : Math.min(1, a.value(S) / a.goal); return `<span class="orden ${got ? 'an' : ''}" style="--g:${size}px"><svg width="${size}" height="${size}" viewBox="0 0 60 60" aria-hidden="true"><circle cx="30" cy="30" r="26" fill="none" stroke="var(--line)" stroke-width="3"/>${part > 0 ? `<circle cx="30" cy="30" r="26" fill="none" stroke="var(--accent-line)" stroke-width="3" stroke-linecap="round" stroke-dasharray="${LEN}" stroke-dashoffset="${(LEN * (1 - part)).toFixed(1)}" transform="rotate(-90 30 30)"/>` : ''}</svg>${icon(ICON[a.group], size * 0.42)}</span>`; };
const amount = (v, a) => n0(Math.min(a.goal, Math.floor(v)));
const state = a => (S.earned[a.id] ? fmtDay(S.earned[a.id]) : a.goal > 1 ? `${amount(a.value(S), a)} von ${n0(a.goal)}` : 'Offen');
/** Prüft, ob gerade etwas geschafft wurde, und sagt es kurz. */
export function celebrate() { const l = collect(S); if (!l.length) return; save(); render(); toast(`Erfolg: ${l.map(a => a.name).join(', ')}, ${l.reduce((n, a) => n + a.coins, 0)} Coins`); }
views.erfolge = {
  html() {
    const got = LIST.filter(a => S.earned[a.id]).length, next = upcoming(S).filter(x => x.v > 0).slice(0, 2);
    return `<div class="scroll">${back('Erfolge')}<p class="m" style="margin:2px 0 14px">${got} von ${LIST.length} geschafft</p>
${next.length ? `<section><h2 class="ab">Fast geschafft</h2><div class="liste">${next.map(({ a, v }) => `<button class="li" ${act('erfolg', a.id)}>${ring(a, 52)}<span class="f"><span class="z" style="display:block">${a.name}</span><span class="m s" style="display:block">${a.text}</span></span><span class="s">${amount(v, a)}/${n0(a.goal)}</span></button>`).join('')}</div></section>` : ''}
${Object.entries(GROUPS).map(([g, n]) => `<section class="g"><h2 class="ab">${n}</h2><div class="ordenreihe">${LIST.filter(a => a.group === g).map(a => `<button ${act('erfolg', a.id)} class="${S.earned[a.id] ? '' : 'offen'}">${ring(a)}<span class="s">${a.name}</span><small>${state(a)}</small></button>`).join('')}</div></section>`).join('')}</div>`;
  },
};
actions.erfolg = id => openSheet('erfolg', id);
sheets.erfolg = {
  title: id => byId(id).name,
  html(id) {
    const a = byId(id), got = S.earned[id], v = a.value(S);
    return `<div class="erfolgbild">${ring(a, 104)}</div><p class="mitte">${a.text}.</p><p class="m mitte">${got ? `Geschafft am ${fmtDay(got)}` : a.goal > 1 ? `${amount(v, a)} von ${n0(a.goal)} ${a.unit}` : 'Noch offen'}</p><p class="mitte preis" style="justify-content:center;margin-top:14px">${icon('coin', 22)}${got ? `${a.coins} Coins bekommen` : `${a.coins} Coins Belohnung`}</p>`;
  },
  foot: () => btn('Schließen', 'schliessen', undefined, 'klein'),
};
