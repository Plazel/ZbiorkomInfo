"""Sieć piesza (walknet.py) bez internetu: sztuczny kafelek z drogami różnych rodzajów → plik części, rodzaje, przeszkody; nieudane pobranie zostawia poprzednie pliki. python3 t/walknet.py"""
import json, os, sys, tempfile
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import basemap, walknet
ok = lambda n, w, x='': (print(('  ok  ' if w else 'ŹLE   ') + n, x), zle.append(n) if not w else None); zle = []
K = lambda **p: walknet.rodzaj(dict(p))
ok('rodzaje', [K(**{'class': 'path', 'subclass': 'footway'}), K(**{'class': 'minor'}), K(**{'class': 'tertiary'}), K(**{'class': 'primary'}), K(**{'class': 'trunk'}), K(**{'class': 'path', 'subclass': 'steps'}), K(**{'class': 'service'}), K(**{'class': 'path', 'subclass': 'cycleway'}), K(**{'class': 'track'})] == [0, 1, 2, 3, 4, 5, 6, 7, 8])
ok('nie dla pieszych', [K(**{'class': 'motorway'}), K(**{'class': 'trunk', 'expressway': 1}), K(**{'class': 'primary', 'foot': 'no'}), K(**{'class': 'service', 'access': 'no'}), K(**{'class': 'rail'})] == [None] * 5 and K(**{'class': 'service', 'access': 'no', 'foot': 'yes'}) == 6)
lat, lon = 54.35, 18.65; tx, ty = basemap.tile_of(lat, lon, 14)
W = {'transportation': [({'class': 'minor'}, 2, [[(1000, 1000), (3000, 1000)]], 4096), ({'class': 'path', 'subclass': 'footway'}, 2, [[(2000, 1000), (2000, 3000)]], 4096), ({'class': 'motorway'}, 2, [[(0, 2000), (4096, 2000)]], 4096), ({'class': 'rail', 'subclass': 'rail'}, 2, [[(0, 2500), (4096, 2500)]], 4096), ({'class': 'rail', 'subclass': 'rail', 'brunnel': 'tunnel'}, 2, [[(0, 500), (4096, 500)]], 4096)], 'waterway': [({'class': 'stream'}, 2, [[(0, 100), (4096, 100)]], 4096)]}
basemap.fetch = lambda u: b'{"tiles":["x/{z}/{x}/{y}"]}' if u == basemap.TILEJSON else u.encode(); basemap.decode_tile = lambda d, w: W if d.decode() == 'x/14/%d/%d' % (tx, ty) else {}
with tempfile.TemporaryDirectory() as D:
    os.makedirs(D + '/walk'); open(D + '/walk/zz_1_1.json', 'w').write('stare'); open(D + '/walk/zzz.json', 'w').write('inne'); walknet.build(D, 'zz', [(lat, lon)], lambda *a: None)
    I = json.load(open(D + '/walk/zz.json')); P = json.load(open(D + '/walk/' + I[0][0] + '.json')); ok('części', len(I) == 1 and P['k'] == '10' and len(P['c']) == 2 and len(P['b']) == 2, (P['k'], len(P['b']))); ok('stare pliki obszaru znikły, inne zostały', not os.path.exists(D + '/walk/zz_1_1.json') and os.path.exists(D + '/walk/zzz.json'))
    def zly(u):
        if u == basemap.TILEJSON: return b'{"tiles":["x/{z}/{x}/{y}"]}'
        raise OSError('brak sieci')
    basemap.fetch = zly
    try: walknet.build(D, 'zz', [(lat, lon)], lambda *a: None); ok('brak kafelków – błąd', False)
    except RuntimeError: ok('brak kafelków – poprzednia sieć zostaje', os.path.exists(D + '/walk/zz.json'))
print('niezaliczone:', len(zle)); sys.exit(1 if zle else 0)
