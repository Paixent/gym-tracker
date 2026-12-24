// Einstellungen: eine kurze Liste, dazu die Seiten Aussehen und Männchen.
import { S, save, ui } from '../store.js';
import { actions, changed, inputs, openSheet, render, sheets, views } from '../router.js';
import { applyLook, COLORS, derive, GROUNDS, PRESETS, spreadLook, styleOf, toHex, toLch } from '../theme.js';
import { act, back, btn, esc, icon, plural, row, segment, stepper, toast, toggle } from '../ui.js';
import { plateSmall } from '../plates.js';
import { gymView } from '../gymview.js';

export const SHIRTS = [['Schwarz', '#17191A'], ['Grau', '#7E8583'], ['Weiß', '#E4E6E0'], ['Moos', '#4C6A3A'], ['Blau', '#3A5F8F'], ['Rot', '#93352B'], ['Orange', '#B8662C']];
export const TROUSERS = [['Schwarz', '#15181A'], ['Anthrazit', '#41474A'], ['Grau', '#8E9491'], ['Dunkelblau', '#22345E'], ['Oliv', '#525C33'], ['Beige', '#B7A27A'], ['Weiß', '#E4E6E0']];
const same = (a, b) => a.toLowerCase() === b.toLowerCase();
/** Kleine Vorschau eines Bildschirms in anderen Farben. */
const mini = (hex, ground) => `<span class="mv" data-ground="${ground}" style="${styleOf(derive(hex, ground))}"><u style="width:70%;height:9px;background:var(--text)"></u><u style="display:flex;gap:3px;margin:8px 0;align-items:center;height:18px">${plateSmall(3, 0.4)}${plateSmall(2, 0.4)}${plateSmall(1, 0.4)}</u><u style="height:4px;background:var(--accent-line);width:80%"></u><u style="height:3px;background:var(--steel);margin-top:5px"></u><u style="height:3px;background:var(--steel);width:60%;margin-top:4px"></u><u style="height:18px;background:var(--accent);margin-top:9px"></u></span>`;
const swatches = (list, value, a) => `<div class="farben">${list.map(([n, h]) => `<button class="fa cut ${same(h, value) ? 'sel' : ''}" ${act(a, h)} aria-pressed="${same(h, value)}" aria-label="${n}"><i class="cut" style="--f:${h}"></i></button>`).join('')}</div>`;
const nameOf = (list, v, other) => list.find(([, h]) => same(h, v))?.[0] || other;
const colorList = COLORS.map(c => [c.name, c.hex]);

// ---- Farbmischer: Farbton, Kraft und Helligkeit in OKLCH, Kraft als Anteil des Möglichen
const MAXC = 0.2;
function picker() { // eigener Stand, damit Grau oder Schwarz den Farbton nicht verliert
  const m = ui.mix;
  if (m && same(m.hex, S.look.hex)) return m;
  const { l, c, h } = toLch(S.look.hex);
  return (ui.mix = { l: Math.round(l * 100), c: Math.min(100, Math.round(c / MAXC * 100)), h: c < 0.004 ? m?.h ?? 130 : Math.round(h), hex: S.look.hex });
}
const mixed = m => toHex(m.l / 100, m.c / 100 * MAXC, m.h);
const track = f => { const m = picker(), n = f === 'h' ? 12 : 6, max = f === 'h' ? 360 : 100, s = []; for (let i = 0; i <= n; i++) s.push(mixed({ ...m, ...(f === 'h' ? { l: Math.max(35, Math.min(75, m.l)), c: Math.max(35, m.c) } : {}), [f]: i / n * max })); return `linear-gradient(90deg,${s.join(',')})`; };
const slider = (f, label, max, ends) => { const m = picker(); return `<div class="regler"><div class="zw"><span id="l-${f}">${label}</span><span>${ends}</span></div><input type="range" min="0" max="${max}" step="1" value="${m[f]}" data-i="mischen" data-f="${f}" aria-labelledby="l-${f}" style="--spur:${track(f)}"></div>`; };
const mixer = () => `<div id="mischer">${slider('h', 'Farbton', 360, '')}${slider('c', 'Kraft', 100, 'schlicht bis kräftig')}${slider('l', 'Helligkeit', 100, 'dunkel bis hell')}<div class="probe"><i class="cut" id="probe" style="--f:${S.look.hex}"></i><label><span class="m s">Farbcode</span><span class="inp cut"><input data-i="farbcode" value="${S.look.hex.toUpperCase()}" maxlength="7" autocapitalize="characters" autocomplete="off" spellcheck="false" aria-label="Farbcode"></span></label></div></div>`;

const ROOM = {
  KELLER: () => { let b = ''; for (let r = 0; r < 8; r++) for (let c = -1; c < 9; c++) b += `<rect x="${c * 22 + (r % 2) * 11 + 0.7}" y="${r * 8 + 0.7}" width="20.600" height="6.600" fill="${['#33302A', '#2C2A25', '#383429', '#27251F', '#302E28', '#2A2B24', '#3B362C', '#252420', '#312F27'][(r * 7 + c * 13 + 40) % 9]}"/>`; return `<rect width="171" height="86" fill="#181713"/>${b}<path d="M0 9H171" stroke="#59615B" stroke-width="5"/><path d="M34 5v8M122 5v8" stroke="#3A403B" stroke-width="4"/><path d="M0 64H171V86H0z" fill="#0B0C0B"/><path d="M48 0v20" stroke="#0B0C0B" stroke-width="2"/><path d="M42 20h12l4 7H38z" fill="#0B0C0B"/><path d="M40 27h16L82 64H14z" fill="#FFE9B0" opacity=".14"/>${rack('#6F7871', '#111311', '#BFC6BF')}`; },
  CLEAN: () => `<rect width="171" height="86" fill="#DDE1DE"/><path d="M12 12h48v36H12z" fill="#EEF2F0" stroke="#B5BCB8" stroke-width="2"/><path d="M0 64H171V86H0z" fill="#B3BAB6"/><path d="M0 62H171" stroke="#F6F8F7" stroke-width="4"/>${rack('#8B9590', '#3B4340', '#6A736E')}`,
};
function rack(c, p, h) { return `<path d="M96 22v50M132 22v50M90 72h12M126 72h12" stroke="${c}" stroke-width="4"/><path d="M78 36h72" stroke="${h}" stroke-width="2.500"/><path d="M84 24h5v24h-5zM139 24h5v24h-5zM79 28h4v16h-4zM145 28h4v16h-4z" fill="${p}"/>`; }

const sw = (name, sub, on, a, v) => `<div class="li"><span class="f"><span class="z" style="display:block">${name}</span><span class="m s" style="display:block">${sub}</span></span>${toggle(on, name, a, v)}</div>`;
const custom = () => !colorList.some(([, h]) => same(h, S.look.hex));
views.einstellungen = {
  html() {
    const supp = S.supps.flatMap(s => s.times.map(t => `${esc(s.name)} ${t}`)).join(', '), f = S.figure;
    return `<div class="scroll">${back('Einstellungen')}
<div class="liste" style="margin-top:8px">${row('Aussehen', `${custom() ? 'Eigene Farbe' : nameOf(colorList, S.look.hex)}, ${GROUNDS.find(g => g.id === S.look.ground).name}`, `<i class="punkt" style="--f:${S.look.hex}"></i>`, 'oeffne', 'aussehen')}${row('Dein Männchen', `${f.body === 'FRAU' ? 'Frau' : 'Mann'}, ${f.trousers === 'LANG' ? 'lange' : 'kurze'} Hose`, '', 'oeffne', 'maennchen')}
<div class="li"><span class="f"><span class="z" style="display:block">Wochenziel</span><span class="m s" style="display:block">Coins gibt es für höchstens ${plural(S.goal + 1, 'Besuch', 'Besuche')}</span></span>${stepper(S.goal, 'ziel', 'Besuche pro Woche')}</div></div>
<section class="g"><h2 class="ab">Erinnerungen</h2><div class="liste">${sw('Supplements', supp || 'Noch keine eingetragen', S.reminders.supplements, 'erinnern', 'supplements')}${sw('Pausenuhr', 'Auch bei gesperrtem Handy', S.reminders.rest, 'erinnern', 'rest')}</div></section>
<section class="g"><h2 class="ab">Im Gym</h2><div class="liste">${sw('Gym erkennen', 'Schaut nur beim Tippen auf „Ich bin im Gym“, wo du bist. Der Ort bleibt auf deinem Handy.', S.locate, 'schalter', 'locate')}${sw('Musik mitspielen', 'Hörst du Musik, spielt die Anlage in deinem Gym sichtbar mit.', S.music, 'schalter', 'music')}</div></section>
<section class="g"><h2 class="ab">App</h2><div class="liste">${row('Datensicherung', 'Letzte Sicherung: Mittwoch, 18:38', '', 'oeffne', 'sicherung')}<div class="li"><span class="f"><span class="z" style="display:block">Version 0.4</span><span class="m s" style="display:block">${ui.update || 'Heute gesucht, alles aktuell'}</span></span>${btn('Suchen', 'updatesuchen', undefined, 'klein', 'style="width:auto"')}</div>${row('Quellen', 'Zeichnungen, Karte und Schrift', '', 'info', 'bilder')}${sw('Bilder pro Sekunde zeigen', 'Zum Prüfen, ob alles flüssig läuft', S.fps, 'fps')}</div></section></div>`;
  },
};
views.sicherung = { html: () => `<div class="scroll">${back('Datensicherung')}<p class="m" style="margin:4px 0 14px">Nach jedem Training legt die App eine Kopie deiner Daten in einen Ordner auf deinem Handy.</p><div class="liste">${row('Ordner', 'Dokumente/Gym-Tracker', '', 'info', 'ordner')}${row('Daten wiederherstellen', 'Zwei Sicherungen vorhanden', '', 'info', 'zurueck')}</div></div>` };
views.aussehen = {
  html() {
    const { hex, ground } = S.look, own = custom(), open = ui.mischen ?? own, clean = S.gym.renovated.includes('clean');
    return `<div class="scroll">${back('Aussehen')}
<section class="g" style="margin-top:12px"><h2 class="ab">Fertige Designs</h2><div class="vor">${PRESETS.map(p => { const on = same(p.hex, hex) && p.ground === ground; return `<button ${act('vorlage', p.id)} aria-pressed="${on}"><span class="cut ${on ? 'sel' : ''}">${mini(p.hex, p.ground)}</span><small>${p.name}</small></button>`; }).join('')}</div></section>
<section class="g"><div class="zw"><h2 class="ab">Farbe</h2><span class="m s">${own ? 'Eigene Farbe' : nameOf(colorList, hex)}</span></div><div class="farben">${colorList.map(([n, h]) => `<button class="fa cut ${same(h, hex) ? 'sel' : ''}" ${act('farbe', h)} aria-pressed="${same(h, hex)}" aria-label="${n}"><i class="cut" style="--f:${h}"></i></button>`).join('')}</div><button class="btn klein cut mix ${own ? 'sel' : ''}" ${act('mischer')} aria-expanded="${open}"><i class="bunt"></i>Eigene Farbe${icon(open ? 'up' : 'down', 22)}</button>${open ? mixer() : ''}</section>
<section class="g"><h2 class="ab">Hintergrund</h2><div class="paar p3">${GROUNDS.map(g => `<button ${act('grund', g.id)} aria-pressed="${g.id === ground}"><span class="cut ${g.id === ground ? 'sel' : ''}"><span class="mv" data-ground="${g.id}" style="${styleOf(derive(hex, g.id))}"><u style="width:55%;height:8px;background:var(--text)"></u><u style="width:80%;height:4px;margin-top:9px;background:var(--accent-line)"></u><u style="width:64%;height:3px;margin-top:6px;background:var(--steel)"></u></span></span><small>${g.name}</small></button>`).join('')}</div></section>
<section class="g"><h2 class="ab">Gym-Stil</h2><div class="paar p2">${[['KELLER', 'Keller'], ['CLEAN', 'Modern']].map(([k, n]) => `<button ${act('gymstil', k)} aria-pressed="${S.gymStyle === k}"><span class="cut ${S.gymStyle === k ? 'sel' : ''}"><svg viewBox="0 0 171 86" preserveAspectRatio="xMidYMid slice" aria-hidden="true">${ROOM[k]()}</svg></span><small>${n}</small></button>`).join('')}</div>${clean ? '' : '<p class="m s" style="margin-top:8px">Modern schaltest du im Laden mit „Modern umbauen“ frei.</p>'}</section></div>`;
  },
};
views.maennchen = {
  html() {
    const f = S.figure;
    return `<div class="scroll">${back('Dein Männchen')}<div class="figur" style="margin-top:14px"><canvas id="figur" data-keep="1" role="img" aria-label="Vorschau deines Männchens"></canvas><div>${segment([['MANN', 'Mann'], ['FRAU', 'Frau']], f.body, 'koerper')}<span class="z">Hose</span>${segment([['LANG', 'Lang'], ['KURZ', 'Kurz']], f.trousers, 'hose')}</div></div>
<div class="zw" style="margin-top:20px"><span class="z">T-Shirt</span><span class="m s">${nameOf(SHIRTS, f.shirtColor, '')}</span></div>${swatches(SHIRTS, f.shirtColor, 'shirt')}
<div class="zw" style="margin-top:12px"><span class="z">Hosenfarbe</span><span class="m s">${nameOf(TROUSERS, f.trousersColor, '')}</span></div>${swatches(TROUSERS, f.trousersColor, 'hosenfarbe')}</div>`;
  },
  mount(el) { try { figure = gymView.drawFigurePreview(el.querySelector('#figur'), S.figure, { exercise: null }); } catch (e) { console.warn('Vorschau:', e); figure = null; } },
  hide() { try { figure?.destroy(); } catch { /* egal */ } figure = null; },
};
let figure = null;
const look = l => { S.look = l; };
function spread(l, el, e) { const r = el.getBoundingClientRect(), x = e.clientX || r.left + r.width / 2, y = e.clientY || r.top + r.height / 2; spreadLook(l, x, y, () => { look(l); changed(); }); }
const dress = patch => { S.figure = { ...S.figure, ...patch }; changed(); try { figure?.setLook(S.figure); } catch { /* egal */ } };
Object.assign(actions, {
  vorlage(id, el, e) { const p = PRESETS.find(x => x.id === id); spread({ hex: p.hex, ground: p.ground }, el, e); },
  farbe(h, el, e) { ui.mischen = false; spread({ ...S.look, hex: h }, el, e); },
  mischer() { ui.mischen = !document.getElementById('mischer'); render(); },
  grund(g, el, e) { spread({ ...S.look, ground: g }, el, e); },
  gymstil(k) { if (k === 'CLEAN' && !S.gym.renovated.includes('clean')) { toast('Erst im Laden „Modern umbauen“ kaufen'); return; } S.gymStyle = k; changed(); },
  schalter(k) { S[k] = !S[k]; changed(); },
  koerper: v => dress({ body: v }), hose: v => dress({ trousers: v }), shirt: v => dress({ shirtColor: v }), hosenfarbe: v => dress({ trousersColor: v }),
  ziel(d) { S.goal = Math.max(1, Math.min(7, S.goal + d)); changed(); },
  erinnern(k) { S.reminders[k] = !S.reminders[k]; changed(); },
  fps() { S.fps = !S.fps; changed(); },
  updatesuchen() { ui.update = 'Suche …'; render(); setTimeout(() => { ui.update = 'Gerade gesucht, alles aktuell'; render(); }, 900); },
  info: k => openSheet('info', k),
});

// Beim Ziehen nur Farben setzen, kein Neuaufbau: das bleibt flüssig.
let frame = 0;
function live(hex) {
  S.look = { ...S.look, hex };
  cancelAnimationFrame(frame);
  frame = requestAnimationFrame(() => {
    applyLook(S.look); save();
    const box = document.getElementById('mischer');
    if (!box) return;
    box.querySelector('#probe').style.setProperty('--f', hex);
    for (const i of box.querySelectorAll('input[type=range]')) i.style.setProperty('--spur', track(i.dataset.f));
    const code = box.querySelector('[data-i=farbcode]');
    if (document.activeElement !== code) code.value = hex.toUpperCase();
  });
}
Object.assign(inputs, {
  mischen(v, el) { const m = picker(); m[el.dataset.f] = +v; m.hex = mixed(m); live(m.hex); },
  farbcode(v) { const t = v.trim().replace(/^#?/, '#'); if (/^#[0-9a-f]{6}$/i.test(t)) { live(t); const m = picker(); for (const i of document.querySelectorAll('#mischer input[type=range]')) i.value = m[i.dataset.f]; } },
});
document.addEventListener('change', e => { if (['mischen', 'farbcode'].includes(e.target.dataset?.i)) render(); });

const INFO = {
  ordner: ['Ordner', '<p>Nach jedem Training legt die App eine Kopie deiner Daten in diesem Ordner ab. So bleibt alles da, auch wenn du die App löschst oder das Handy wechselst.</p><p class="m" style="margin-top:10px">In der Simulation gibt es keinen echten Ordner. Deine Eingaben bleiben nur in diesem Browser.</p>'],
  zurueck: ['Wiederherstellen', '<div class="liste"><div class="li"><span class="f"><span class="z" style="display:block">Mittwoch, 28. Oktober, 18:38</span><span class="m s" style="display:block">Beispiel</span></span></div><div class="li"><span class="f"><span class="z" style="display:block">Montag, 26. Oktober, 18:51</span><span class="m s" style="display:block">Beispiel</span></span></div></div><p class="m" style="margin-top:12px">Die echte App fragt vor dem Wiederherstellen nach und sichert den jetzigen Stand mit.</p>'],
  bilder: ['Quellen', '<p>Die Übungszeichnungen stammen von Everkinetic und stehen unter der Lizenz CC BY-SA. Sie wurden eingefärbt und zugeschnitten.</p><p style="margin-top:10px">Geräte, Räume und Männchen sind eigens für diese App gezeichnet.</p><p style="margin-top:10px">Karte: © OpenStreetMap-Mitwirkende, Overture Maps Foundation, Lizenz ODbL. Straßen und Parks in der Beispielkarte sind echt, die Gyms darauf erfunden.</p><p style="margin-top:10px">Schrift: Barlow und Barlow Condensed, SIL Open Font License.</p>'],
};
sheets.info = { title: k => INFO[k][0], html: k => INFO[k][1], foot: () => btn('Schließen', 'schliessen', undefined, 'klein') };
