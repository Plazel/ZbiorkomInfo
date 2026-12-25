"""Pamięć dopasowania przebiegów: zapis bez strat, dawny format, odczyt w match_all, limit wielkości. python3 t/dopas.py [stary_plik.json]"""
import json, os, random, sys, tempfile
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import dopasuj as D
random.seed(1); d = tempfile.mkdtemp(); p = os.path.join(d, 'c.json')
R = lambda n: [[round(random.uniform(-60, 60), 6), round(random.uniform(-179, 179), 6)] for _ in range(n)]
S = [R(random.randint(2, 60)) for _ in range(3000)] + [[[54.0, 18.0], [54.0, 18.0]]]
assert all(D.unpack(D.pack(x)) == x for x in S), 'strata przy zapisie'
if len(sys.argv) > 1:
    o = json.load(open(sys.argv[1], encoding='utf-8')); assert all(D.unpack(v) == D.unpack(D.pack(D.unpack(v))) for v in o.values())
    print('plik:', len(o), 'przebiegów bez zmian')
class M:                                        # atrapa: „dopasowanie” przesuwa punkty
    n = 0
    def __init__(s, *a, **k): pass
    def match(s, q): M.n += 1; return [[round(a + .001, 6), b] for a, b in q]
D.Matcher = M; q = lambda *_: None
sh = {'a%d' % i: [[54 + i / 1000, 18.5], [54.01 + i / 1000, 18.51]] for i in range(20)}
a = dict(sh); D.match_all(a, list(a), lambda k: 'X', p, q); assert M.n == 20
b = dict(sh); D.match_all(b, list(b), lambda k: 'X', p, q); assert M.n == 20 and a == b, 'odczyt z pamięci'
json.dump({k: D.unpack(v) for k, v in json.load(open(p)).items()}, open(p, 'w'))   # dawny format
c = dict(sh); D.match_all(c, list(c), lambda k: 'X', p, q); assert M.n == 20 and a == c, 'dawny format'
D.CACHE_MAX = 300
e = {'n': [[50.0, 14.0], [50.02, 14.02]]}; D.match_all(e, ['n'], lambda k: 'X', p, q); assert len(json.load(open(p))) == 1, 'limit'
print('ok')
