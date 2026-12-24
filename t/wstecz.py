"""Kursy zapisane w złym kierunku: przebieg, który przez stacje najczęstszego przebiegu kierunku jedzie w odwrotnej kolejności. python3 t/wstecz.py [katalog rp albo r] [miasto …]"""
import json, glob, os, re, sys, collections
D = sys.argv[1] if len(sys.argv) > 1 else 'data/rp'; W = sys.argv[2:]; N = {}
for f in glob.glob(os.path.dirname(D.rstrip('/')) + '/ix/*.json'): N.update({k: v[0] for k, v in json.load(open(f, encoding='utf-8'))['stops'].items()})
C = collections.defaultdict(lambda: [0, []])
for f in sorted(glob.glob(D + '/*.json')):
    b = os.path.basename(f); a = b.rsplit('_', 1)[0] if '_' in b else re.match('[a-z]*', b)[0]
    if W and a not in W: continue
    J = json.load(open(f, encoding='utf-8')); J = {J['id']: J} if 'dirs' in J else J.get('routes', J)
    for k, L in J.items():
        C[a][0] += 1; n = 0
        for d in L['dirs']:
            nm = [N.get(s[0], s[0]) for s in d['stops']]; P = [[nm[i] for i in p] for p in d['pats']]
            if not P: continue
            pos = {}
            for i, x in enumerate(P[0]): pos.setdefault(x, i)
            for p in P[1:]:
                w = [pos[x] for x in p if x in pos]; n += sum(b < a for a, b in zip(w, w[1:])) > sum(b > a for a, b in zip(w, w[1:]))
        if n: C[a][1].append((n, k))
for a, (n, l) in sorted(C.items()): print(a, 'linii', n, 'z przebiegami wstecz', len(l), sorted(l, reverse=True)[:12])
