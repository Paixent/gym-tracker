"""Packt die Übungsbilder in wenige Sammelbilder und schreibt sim/data/exercises.json.
Aufruf: python3 werkzeug/bilder.py   (liest ../exercise-lib/out, fasst nur data/ an)
Bild: 4 Übungen untereinander, links Anfang, rechts Ende. Mini: 8 x 6 Vorschaubilder."""
import json, pathlib
from PIL import Image
sim = pathlib.Path(__file__).resolve().parent.parent
src, out = sim.parent / 'exercise-lib' / 'out', sim / 'data'
BIG, ROWS, SMALL, COLS, LINES = 432, 4, 160, 8, 6
def load(folder, name, size):
    if not name: return None
    try: return Image.open(src / folder / pathlib.Path(name).name).convert('RGBA').resize((size, size), Image.LANCZOS)
    except Exception as e: print('fehlt:', folder, name, type(e).__name__); return None
raw = json.loads((src / 'exercises.json').read_text())
items = raw['exercises'] if isinstance(raw, dict) else raw
items.sort(key=lambda e: (e['popularity'], e['nameDe'].lower().translate(str.maketrans('äöü', 'aou'))))
big, small = [], []
for e in items:
    im = e.get('images') or {}
    a, b = load('img', im.get('start'), BIG), load('img', im.get('end'), BIG)
    t = load('thumb', im.get('thumb') or f"{e['id']}.webp", SMALL) if im else None
    e['bild'] = e['mini'] = None
    if a: e['bild'] = [len(big) // ROWS, len(big) % ROWS, bool(b)]; big.append((a, b))
    if t is None and a: t = a.resize((SMALL, SMALL), Image.LANCZOS)
    if t: e['mini'] = [len(small) // (COLS * LINES), len(small) % (COLS * LINES)]; small.append(t)
    e.pop('images', None)
# nur die Deckkraft zählt (die Farbe gibt das Design), acht Stufen reichen und halbieren die Dateien
alpha = lambda im: Image.merge('RGBA', [Image.new('L', im.size, 255)] * 3 + [im.getchannel('A').point(lambda v: round(v * 7 / 255) * 255 // 7)])
for n in range(0, len(big), ROWS):
    sheet = Image.new('RGBA', (BIG * 2, BIG * ROWS))
    for r, (a, b) in enumerate(big[n:n + ROWS]):
        sheet.paste(a, (0, r * BIG))
        if b: sheet.paste(b, (BIG, r * BIG))
    alpha(sheet).save(out / f'bild-{n // ROWS}.webp', lossless=True, method=6)
per = COLS * LINES
for n in range(0, len(small), per):
    sheet = Image.new('RGBA', (SMALL * COLS, SMALL * LINES))
    for k, t in enumerate(small[n:n + per]): sheet.paste(t, (k % COLS * SMALL, k // COLS * SMALL))
    alpha(sheet).save(out / f'mini-{n // per}.webp', lossless=True, method=6)
(out / 'exercises.json').write_text('[\n' + ',\n'.join(json.dumps(e, ensure_ascii=False, separators=(',', ':')) for e in items) + '\n]\n')
print(len(items), 'Übungen,', len(big), 'mit Bild,', -(-len(big) // ROWS), 'Bildbögen,', -(-len(small) // per), 'Minibögen')
