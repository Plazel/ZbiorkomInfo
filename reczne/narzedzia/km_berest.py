"""Jednorazowo (23.12.2026): przystanki Berest Koczwarówka, Czyrna Banica, Czyrna Świetlica; położenia przystanków w Bereście, Piorunce
i Czyrnej według słupków OpenStreetMap (zbiór Overture Maps 2026-12-16); przebiegi po drogach dla nowych i brakujących odcinków.
python3 km_berest.py segmenty.json  (Overture transportation/segment dla 20.84–21.07, 49.32–49.53)"""
import json, os, sys, math, struct, heapq, re
F = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'krynica_muszyna.json')
K = json.load(open(F, encoding='utf-8')); S, L = K['stops'], K['legs']
base = lambda s: re.sub(r'[bc]$', '', s)
POS = {  # środek pary słupków w OSM
 'km139': (49.50275, 20.9699), 'km138': (49.49866, 20.9576), 'km137': (49.48832, 20.95803), 'km136': (49.47474, 20.95626), 'km78': (49.46206, 20.95622),
 'km144': (49.49014, 20.99043), 'km145': (49.49252, 20.99717), 'km146': (49.48591, 21.0172), 'km147': (49.4787, 21.02117), 'km148': (49.46994, 21.02142)}
for k, p in POS.items(): S[k][2:5] = [p[0], p[1], 'osm']
S['km160'] = ['Berest Koczwarówka', '', 49.49667, 20.97326, 'est']   # z czasów przejazdu (2 min od Berestu, 3 min do Piorunki Szkoły)
S['km161'] = ['Czyrna Banica', '', 49.47514, 21.02267, 'est']        # skręt na Banicę
S['km162'] = ['Czyrna Świetlica', '', 49.48013, 21.0205, 'est']      # przy remizie OSP
mi = lambda h: int(h[:2]) * 60 + int(h[3:]); hm = lambda m: '%02d:%02d' % divmod(m, 60)
n = 0
for t in K['trips']:
    o = []
    for i, (s, h) in enumerate(t['st']):
        o.append([s, h]); q = t['st'][i + 1] if i + 1 < len(t['st']) else None
        if not q: continue
        a = (s, q[0]); m0, m1 = mi(h), mi(q[1])
        if a in (('km144', 'km140'), ('km144', 'km139')): o.append(['km160', hm(m0 + 3)])
        elif a in (('km140', 'km144'), ('km139', 'km144')): o.append(['km160', hm(m1 - 3)])
        elif a in (('km148', 'km147'), ('km147', 'km148')): o.append(['km161', hm(m0 + 1)])
        elif a == ('km147', 'km146'): o.append(['km162', h])          # tylko w stronę Piorunki
    assert all(mi(x[1]) <= mi(y[1]) for x, y in zip(o, o[1:])), (t['line'], o)
    n += len(o) - len(t['st']); t['st'] = o
# drogi
W = {'motorway': 1, 'trunk': 1, 'primary': 1, 'secondary': 1, 'tertiary': 1, 'unclassified': 1.1, 'residential': 1.15, 'living_street': 1.4, 'service': 2}
CX, CY = 72400, 111200; dist = lambda a, b: math.hypot((a[1] - b[1]) * CX, (a[0] - b[0]) * CY); G = {}; EC = {}
for x in json.load(open(sys.argv[1])):
    if x['subtype'] != 'road' or x['class'] not in W: continue
    b = bytes.fromhex(x['geometry']); e = '<' if b[0] else '>'; k = struct.unpack(e + 'I', b[5:9])[0]; v = struct.unpack(e + '%dd' % (2 * k), b[9:9 + 16 * k])
    p = [(round(v[i + 1], 6), round(v[i], 6)) for i in range(0, 2 * k, 2)]
    for a, c in zip(p, p[1:]):
        m = max(1, math.ceil(dist(a, c) / 8)); z = [a] + [(round(a[0] + (c[0] - a[0]) * j / m, 7), round(a[1] + (c[1] - a[1]) * j / m, 7)) for j in range(1, m)] + [c]
        for u, w in zip(z, z[1:]):
            d = dist(u, w) * W[x['class']]; G.setdefault(u, []).append((w, d)); G.setdefault(w, []).append((u, d)); EC[u] = EC[w] = x['class']
near = lambda p: min((q for q in G if EC[q] != 'service'), key=lambda q: dist(p, q)); NR = {}
def snap(s):
    if s not in NR: NR[s] = near(S[s][2:4]); assert dist(NR[s], S[s][2:4]) < 120, s
    return NR[s]
def rdp(p, e=2.5):
    if len(p) < 3: return p
    a, b = p[0], p[-1]; dx, dy = (b[1] - a[1]) * CX, (b[0] - a[0]) * CY; q = dx * dx + dy * dy or 1; best = (0, 0)
    for i in range(1, len(p) - 1):
        px, py = (p[i][1] - a[1]) * CX, (p[i][0] - a[0]) * CY; t = max(0, min(1, (px * dx + py * dy) / q)); best = max(best, (math.hypot(px - t * dx, py - t * dy), i))
    return [a, b] if best[0] < e else rdp(p[:best[1] + 1], e)[:-1] + rdp(p[best[1]:], e)
def route(a, b):
    a, b = snap(a), snap(b); Q = [(0, a, None)]; P = {}
    while Q:
        d, u, f = heapq.heappop(Q)
        if u in P: continue
        P[u] = f
        if u == b: break
        for v, w in G[u]:
            if v not in P: heapq.heappush(Q, (d + w, v, u))
    if b not in P: return None
    r = [b]
    while P[r[-1]]: r.append(P[r[-1]])
    return [[round(x, 5), round(y, 5)] for x, y in rdp(r[::-1])]
moved = set(POS) | {'km160', 'km161', 'km162'}
for k in [k for k in L if set(k.split()) & moved]: del L[k]
for t in K['trips']:
    x = [base(s) for s, h in t['st']]
    for a, b in zip(x, x[1:]):
        if a + ' ' + b in L or b + ' ' + a in L: continue
        r = route(a, b); d = dist(S[a][2:4], S[b][2:4])
        if not r: print('BRAK', a, b); continue
        l = sum(dist(u, w) for u, w in zip(r, r[1:])); L[a + ' ' + b] = r
        print('%-36s → %-36s %5.0f m po drodze, %5.0f m w linii; od drogi %3.0f/%3.0f m' % (S[a][0], S[b][0], l, d, dist(r[0], S[a][2:4]), dist(r[-1], S[b][2:4])))
print('dopisane postoje:', n)
json.dump(K, open(F, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
