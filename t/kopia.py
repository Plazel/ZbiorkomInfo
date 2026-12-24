"""Kopia strony z podmienionymi danymi miast zbudowanych przez t/miasto_build.py albo t/swbuild.py:
python3 t/kopia.py <katalog kopii> <miasto>=<katalog out> …  → python3 -m http.server w kopii (linie miasta z nowymi danymi, reszta jak na stronie)"""
import json, os, shutil, sys
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0, H); D = sys.argv[1]
shutil.rmtree(D, ignore_errors=True); os.makedirs(D + '/data/r')
for f in os.listdir(H):
    if f not in ('data', '.git', 't'): os.symlink(H + '/' + f, D + '/' + f)
for f in os.listdir(H + '/data'):
    if f not in ('ix', 'r', 'rp', 'index.json', 'miasta.json'): os.symlink(H + '/data/' + f, D + '/data/' + f)
os.symlink(H + '/data/rp', D + '/data/rp')
if os.path.isdir(H + '/data/r'):
    for f in os.listdir(H + '/data/r'): shutil.copy(H + '/data/r/' + f, D + '/data/r/' + f)
I = json.load(open(H + '/data/index.json', encoding='utf-8')); R = {r['id']: r for r in I['routes']}
for a in sys.argv[2:]:
    c, o = a.split('='); N = json.load(open(o + '/idx.json', encoding='utf-8')); I['weeks'], I['days'] = N['weeks'], N['days']; I['opEnd'].update(N['opEnd'])
    for r in N['routes']:
        q = dict(R.get(r['id'], {}), **{k: v for k, v in r.items() if k not in ('f', 'k', 'kt')}); q.setdefault('f', r['f']); q.pop('rp', None); R[r['id']] = q
        shutil.copy(o + '/r/' + r['id'] + '.json', D + '/data/r/' + r['id'] + '.json')
    I['stops'].update({k: (I['stops'][k] if k in I['stops'] and I['stops'][k][0] == v[0] else v) for k, v in N['stops'].items()})
I['routes'] = list(R.values()); json.dump(I, open(D + '/data/index.json', 'w', encoding='utf-8'), ensure_ascii=False)
import ixsplit; print(ixsplit.build(D + '/data'), len(R))
