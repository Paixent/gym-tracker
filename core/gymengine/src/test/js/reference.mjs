// Rechnet mit der Simulation Vergleichswerte für die Tests aus.
//   node src/test/js/reference.mjs             schreibt die kleinen Dateien nach src/test/resources/reference
//   node src/test/js/reference.mjs --all DIR   schreibt jeden Fall mit allen Flächen nach DIR (viele Megabyte).
//                                              Die Tests nehmen DIR, wenn GYM_REFERENZ darauf zeigt.
import { writeFileSync, mkdirSync } from 'node:fs';
import { gzipSync } from 'node:zlib';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { FakeCanvas, lines, digest } from './recorder.mjs';

const here = dirname(fileURLToPath(import.meta.url)),
  all = process.argv.includes('--all'),
  out = all ? process.argv[process.argv.indexOf('--all') + 1] : join(here, '../resources/reference'),
  only = process.argv.find(a => a.startsWith('--only='))?.slice(7);
mkdirSync(out, { recursive: true });

globalThis.document = { createElement: () => new FakeCanvas(), addEventListener() {}, removeEventListener() {}, hidden: false };
globalThis.window = { devicePixelRatio: 1, addEventListener() {}, removeEventListener() {} };
const sim = name => import(join(here, '../../../../../simulation/js/gym', name));

/** Datei mit benannten Fällen. [full] sagt, ob ein Fall auch im kleinen Satz alle Flächen behält. */
class File {
  constructor(name) {
    this.name = name;
    this.text = [];
  }
  picture(title, ops, full = false) {
    this.text.push('# ' + title, ...(all || full ? lines(ops) : [digest(ops)]));
  }
  values(title, rows) {
    this.text.push('# ' + title, ...rows);
  }
  write() {
    writeFileSync(join(out, this.name + '.txt.gz'), gzipSync(this.text.join('\n') + '\n', { level: 9 }));
    console.log(this.name, this.text.length, 'Zeilen');
  }
}
export { sim, File, all };

const parts = ['items', 'room', 'poses', 'floor', 'actor'];
for (const p of parts) if (!only || only === p) await (await import('./' + p + '.mjs')).default({ sim, File, all });
