// Sucht Klassen, Kennungen und Variablen im CSS, die nirgends mehr benutzt werden, und umgekehrt Klassen ohne CSS-Regel.
import { readFileSync, readdirSync } from 'node:fs';
const root = new URL('..', import.meta.url).pathname, rd = f => readFileSync(root + f, 'utf8');
const css = readdirSync(root + 'css').map(f => [f, rd('css/' + f).replace(/\/\*[\s\S]*?\*\//g, '')]);
const js = ['index.html', ...readdirSync(root + 'js').filter(f => f.endsWith('.js')).map(f => 'js/' + f), ...readdirSync(root + 'js/views').map(f => 'js/views/' + f)].map(rd).join('\n');
const all = css.map(c => c[1]).join('\n'), word = w => new RegExp(`(?<![\\w-])${w}(?![\\w-])`).test(js);
for (const [f, t] of css) {
  const sel = t.replace(/\{[^{}]*\}/g, '{}').replace(/url\([^)]*\)/g, '');
  const names = new Set([...sel.matchAll(/[.#]([a-zA-Z][\w-]*)/g)].map(m => m[1]));
  const dead = [...names].filter(n => !word(n) && !(n.startsWith('v-') && word(n.slice(2))));
  console.log(f, 'ohne Benutzung:', dead.join(' ') || 'keine');
}
const defs = new Set([...(all + js).matchAll(/(--[\w-]+)\s*:/g)].map(m => m[1])), uses = new Set([...(all + js).matchAll(/var\((--[\w-]+)/g)].map(m => m[1]));
console.log('Variablen ohne Benutzung:', [...defs].filter(v => !uses.has(v)).join(' ') || 'keine');
console.log('Variablen ohne Startwert:', [...uses].filter(v => !defs.has(v)).join(' ') || 'keine');
