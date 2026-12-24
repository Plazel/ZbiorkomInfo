"""Zbędnie powtórzone przystanki na liście linii (data/rp): ta sama nazwa więcej razy, niż przejeżdża przez nią którykolwiek kurs. python3 t/powt.py [katalog rp] [miasto …]"""
import json, glob, os, re, sys, collections
D = sys.argv[1] if len(sys.argv) > 1 else 'data/rp'; W = sys.argv[2:]
C = collections.defaultdict(lambda: [0, 0, []])
N = {}
for f in glob.glob(os.path.dirname(D.rstrip('/')) + '/ix/*.json'): N.update({k: v[0] for k, v in json.load(open(f, encoding='utf-8'))['stops'].items()})
for f in sorted(glob.glob(D + '/*.json')):
    a = os.path.basename(f).rsplit('_', 1)[0] if '_' in os.path.basename(f) else re.match('[a-z]*', os.path.basename(f))[0]
    if W and a not in W: continue
    J = json.load(open(f, encoding='utf-8')); J = {J['id']: J} if 'dirs' in J else J.get('routes', J)   # (też katalog data/r z t/kopia.py – po jednej linii w pliku)
    for k, L in J.items():
        w = 0
        for d in L['dirs']:
            nm = [N.get(s[0], s[0]) for s in d['stops']]; mx = collections.Counter()
            for p in d['pats']:
                idx = p if isinstance(p, list) else p.get('s') or p.get('i') or []
                for n, v in collections.Counter(nm[i if isinstance(i, int) else i[0]] for i in idx).items(): mx[n] = max(mx[n], v)
            w += sum(max(0, v - mx[n]) for n, v in collections.Counter(nm).items())
        C[a][0] += 1
        if w: C[a][1] += 1; C[a][2].append((w, k))
for a, (n, m, l) in sorted(C.items()): print(a, 'linii', n, 'z powtórzeniami', m, 'nadmiar', sum(x for x, _ in l), sorted(l, reverse=True)[:8])
