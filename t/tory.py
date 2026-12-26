"""Przebiegi po ulicach i torach w miastach bez przebiegów w pliku przewoźnika (street_shapes wycięte z build.py, na opublikowanych rozkładach i prawdziwych kafelkach mapy –
potrzebny dostęp do tiles.openfreemap.org; zapis odcinków w katalogu tymczasowym, repozytorium bez zmian):
  python3 t/tory.py miasto[,miasto…]   – tramwaje poza torami (% długości), zjazdy „do przystanku i z powrotem” i długość tras: na stronie teraz → po zmianie"""
import csv, json, glob, math, collections, sys, os, tempfile, shutil, time, re
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + '/'; sys.path.insert(0, H); import drogi
HERE = tempfile.mkdtemp(); os.makedirs(HERE + '/reczne'); [shutil.copy2(H + 'reczne/' + f, HERE + '/reczne') for f in ('drogi_cache.json', 'polozenia.json')]
src = open(H + 'build.py', encoding='utf-8').read(); i = src.index('_POL = None; ZLE_POL'); SHAPE_OF = {}; KM_SHAPES = {}; KM_KEY = {}
exec(src[i:src.index('\ndef _psig(it)', i)], globals())
I = json.load(open(H + 'data/index.json')); RT = {r['id']: r for r in I['routes']}; STOPS = {k: list(v) for k, v in I['stops'].items()}
def tnij(Q, ids):   # zjazdy w przebiegu: (liczba, długość)
    n = l = 0; k = math.cos(math.radians(Q[0][0]))
    for w in range(1, len(Q) - 1):
        p, q, r = Q[w - 1:w + 2]; a = ((p[1] - q[1]) * k, p[0] - q[0]); b = ((r[1] - q[1]) * k, r[0] - q[0]); la, lb = math.hypot(*a), math.hypot(*b)
        if not la or not lb or (a[0] * b[0] + a[1] * b[1]) / (la * lb) < .9: continue
        P = bez_zjazdu(Q[:w + 1], Q[w:], q, 1e9)[0]; d = drogi.dist(P[-1], q)
        if d >= 50 and min(drogi.dist(STOPS[x][2:4], q) for x in (ids[0], ids[-1])) > 60: n += 1; l += d
    return n, l
ln = lambda Q: sum(drogi.dist(u, w) for u, w in zip(Q, Q[1:]))
for A in sys.argv[1].split(','):
    t0 = time.time(); G = collections.defaultdict(list); SHAPE_OF.clear(); old = {}
    for f in glob.glob(H + 'data/rp/%s_*.json' % A) + ([H + 'data/rp/%s.json' % A] if os.path.exists(H + 'data/rp/%s.json' % A) else []):
        for rid, L in json.load(open(f)).items():
            if rid not in RT or RT[rid]['t'] in ('rail', 'ferry', 'cable') or RT[rid].get('cat') in ('metro', 'ferry', 'cable'): continue
            for d in L['dirs']:
                for p in d['prof']: G[rid].append(('w0', False, d['d'], [(d['stops'][j][0], t, '0', '0') for j, t in zip(d['pats'][p[0]], p[1])]))
    for f in ([H + 'data/map_%s.json' % A] if os.path.exists(H + 'data/map_%s.json' % A) else [H + 'data/map.json']):
        for rid, m in json.load(open(f))['routes'].items():
            for v in m['vr']:
                if rid in G and v.get('m'):
                    x = y = 0; g = []
                    for k in range(0, len(v['g']) - 1, 2): x += v['g'][k]; y += v['g'][k + 1]; g.append([-y / 1e5, x / 1e5 / math.cos(math.radians(54.45))])
                    old[rid, tuple(v['s'])] = g
    tr = {r for r in G if RT[r]['t'] == 'tram'}; street_shapes(dict(G), A, trams=tr); new = {k: KM_SHAPES[v] for k, v in SHAPE_OF.items()}
    wsp = [k for k in new if k in old and len(old[k]) > 2 and len(new[k]) > 2]; T = None
    if tr:
        la = [q[0] for k in wsp if k[0] in tr for q in new[k]]; lo = [q[1] for k in wsp if k[0] in tr for q in new[k]]
        T = drogi.TileRouter((min(la), max(la), min(lo), max(lo)), costs=dict(transit=1, rail=1), log=lambda m: None)
    def poza(Q):
        n = b = 0
        for u, w in zip(Q, Q[1:]):
            m = max(1, round(drogi.dist(u, w) / 40))
            for i in range(m): r = T.nearest((u[0] + (w[0] - u[0]) * i / m, u[1] + (w[1] - u[1]) * i / m), 1); n += 1; b += not r or r[0][0] > 25
        return n, b
    R = {}
    for nz, Z in (('teraz', old), ('po', new)):
        z = [tnij(Z[k], k[1]) for k in wsp]; p = [poza(Z[k]) for k in wsp if k[0] in tr]
        R[nz] = (sum(x[0] for x in z), sum(x[1] for x in z) / 1000, sum(ln(Z[k]) for k in wsp) / 1000, 100 * sum(x[1] for x in p) / max(1, sum(x[0] for x in p)))
    print('%s: przebiegów %d (porównane %d) | zjazdy %d → %d (%.1f → %.1f km) | długość %.0f → %.0f km | tramwaje poza torami %.1f → %.1f %% | %d s' % (A, len(new), len(wsp), R['teraz'][0], R['po'][0], R['teraz'][1], R['po'][1], R['teraz'][2], R['po'][2], R['teraz'][3], R['po'][3], time.time() - t0))
shutil.rmtree(HERE)
