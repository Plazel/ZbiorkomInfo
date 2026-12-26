"""Położenia przystanków i obcinanie zjazdów – funkcje wycięte z build.py na opublikowanych danych (bez pobierania):
  python3 t/polozenia.py            – przystanki, do których kurs musiałby jechać > 130 km/h (popraw_polozenia; po przebudowie danych żadnego)
  python3 t/polozenia.py zjazdy     – ile zjazdów „do przystanku i z powrotem” obcina bez_zjazdu na zapisanych odcinkach ulic (reczne/drogi_cache.json), najdłuższe na końcu
  python3 t/polozenia.py mapa       – zjazdy ≥ 50 m w gotowych przebiegach na mapie, na miasto i rodzaj linii: wszystkie / z przystankiem ≤ 60 m od trasy (te powinny znikać)"""
import json, glob, math, collections, sys, os
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + '/'; HERE = H; src = open(H + 'build.py', encoding='utf-8').read()
i = src.index('_POL = None; ZLE_POL'); exec(src[i:src.index('# tramwaje i metro: tory', i)], globals())
I = json.load(open(H + 'data/index.json')); RT = {r['id']: r for r in I['routes']}; STOPS = {k: list(v) for k, v in I['stops'].items()}; tryb = (sys.argv[1:] or [''])[0]
def linie():
    for f in sorted(glob.glob(H + 'data/rp/*.json')):
        for rid, L in json.load(open(f)).items():
            if isinstance(L, dict) and 'dirs' in L and rid in RT: yield RT[rid], L
if not tryb:
    G = collections.defaultdict(lambda: collections.defaultdict(list))
    for r, L in linie():
        if r['t'] in ('rail', 'ferry', 'cable'): continue
        for d in L['dirs']:
            for p in d['prof']: G[(r.get('c') or ['?'])[0]][r['id']].append(('w0', False, d['d'], [(d['stops'][j][0], t, '0', '0') for j, t in zip(d['pats'][p[0]], p[1])]))
    for v in G.values(): popraw_polozenia(v)
    z = {k: (I['stops'][k][2:4], v[2:4]) for k, v in STOPS.items() if v != list(I['stops'][k])}
    print('miast', len(G), 'linii', sum(map(len, G.values())), 'poprawionych przystanków', len(z), z, 'bez wpisu w polozenia.json:', ZLE_POL)
elif tryb == 'zjazdy':
    L_ = collections.defaultdict(dict)
    for k, v in json.load(open(H + 'reczne/drogi_cache.json')).items():
        q = k.split('|')
        if q[0] in ('r2', 'r3'): t = q[1] == 't'; q = q[1 + t:]; L_[t][q[0], q[1]] = v
    n = collections.Counter(); ex = []; seen = set(); ln = lambda Q: sum(math.hypot((a[0] - b[0]) * 111320, (a[1] - b[1]) * 111320 * math.cos(math.radians(a[0]))) for a, b in zip(Q, Q[1:]))
    for r, L in linie():
        t = r['t'] == 'tram'; a = (r.get('c') or ['?'])[0]
        for d in L['dirs']:
            for ps in d['pats']:
                ids = [d['stops'][j][0] for j in ps]
                for x, y, z in zip(ids, ids[1:], ids[2:]):
                    if (x, y, z, t) in seen or (x, y) not in L_[t] or (y, z) not in L_[t]: continue
                    seen.add((x, y, z, t)); P, N = L_[t][x, y], L_[t][y, z]; n[a, 'wszystkie'] += 1; P2, N2 = bez_zjazdu(P, N, STOPS[y][2:4], 90 if t else 60)
                    if P2 is not P: n[a, 'obcięte'] += 1; ex.append((round(ln(P) - ln(P2)), a, r['id'], STOPS[y][0]))
    print(sorted(n.items())); print(*sorted(ex)[-12:], sep='\n')
else:
    c = collections.defaultdict(lambda: [0, 0])
    for f in glob.glob(H + 'data/map*.json'):
        for rid, m in json.load(open(f))['routes'].items():
            for v in m['vr']:
                s = [x for x in v['s'] if x in STOPS]; x = y = 0; g = []
                if not v.get('m') or len(s) < 3 or rid not in RT: continue
                for k in range(0, len(v['g']) - 1, 2): x += v['g'][k]; y += v['g'][k + 1]; g.append([-y / 1e5, x / 1e5 / math.cos(math.radians(54.45))])
                k = math.cos(math.radians(g[0][0]))
                for w in range(1, len(g) - 1):   # (zawrót: w obu kierunkach ten sam ślad)
                    p, q, r_ = g[w - 1:w + 2]; a = ((p[1] - q[1]) * k, p[0] - q[0]); b = ((r_[1] - q[1]) * k, r_[0] - q[0]); la, lb = math.hypot(*a), math.hypot(*b)
                    if not la or not lb or (a[0] * b[0] + a[1] * b[1]) / (la * lb) < .9: continue
                    st = min(s, key=lambda z: math.hypot((STOPS[z][3] - q[1]) * k, STOPS[z][2] - q[0]))
                    if st in (s[0], s[-1]) or math.hypot((STOPS[st][3] - q[1]) * k, STOPS[st][2] - q[0]) * 111320 > 120: continue
                    P, N = g[:w + 1], g[w:]; e = bez_zjazdu(P, N, STOPS[st][2:4], 1e9)
                    if e[0] is P or math.hypot((e[0][-1][1] - q[1]) * k, e[0][-1][0] - q[0]) * 111320 < 50: continue
                    K_ = (RT[rid].get('c') or ['?'])[0], RT[rid]['t']; c[K_][0] += 1; c[K_][1] += bez_zjazdu(P, N, STOPS[st][2:4], 60)[0] is not P
    for k_, v in sorted(c.items()): print(k_, v)
    print('razem', [sum(v[i] for v in c.values()) for i in (0, 1)])
