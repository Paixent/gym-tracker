"""Schreibt die modulepreload-Zeilen in index.html: alle Module, die js/main.js direkt oder über andere lädt."""
import os, re
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
seen, todo = [], ['js/main.js']
while todo:
    f = todo.pop(0)
    if f in seen: continue
    seen.append(f)
    t = open(f, encoding='utf-8').read()
    for m in re.findall(r"""(?:^|\n)\s*(?:import|export)\b[^'";]*?(?:from\s*)?['"](\.[^'"]+)['"]""", t):
        todo.append(os.path.normpath(os.path.join(os.path.dirname(f), m)))
h = open('index.html', encoding='utf-8').read()
h = re.sub(r'<link rel="modulepreload"[^>]*>\n', '', h)
h = h.replace('</head>', ''.join(f'<link rel="modulepreload" href="{f}">\n' for f in seen) + '</head>')
open('index.html', 'w', encoding='utf-8').write(h)
alle = {os.path.join(d, f) for d, _, fs in os.walk('js') for f in fs if f.endswith('.js')}
print(len(seen), 'Module, nicht erreicht:', sorted(alle - set(seen)))
