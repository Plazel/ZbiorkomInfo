"""Ulica, dzielnica i miejscowość każdego przystanku – do koralików (schematów linii z przystankami).

Źródło: OpenStreetMap, z tych samych kafelków wektorowych OpenFreeMap (z14), co podkład mapy i trasy po ulicach (drogi.py):
- ulica: najbliższe nazwane drogi (warstwa transportation_name) w promieniu 40 m – do dwóch nazw (przystanek przy skrzyżowaniu:
  strona wybiera tę, którą jedzie linia, po sąsiednich przystankach),
- dzielnica: najbliższy punkt dzielnicy (place: suburb, quarter) w promieniu 2,5 km,
- miejscowość: najbliższe miasto, miasteczko albo wieś (place: city, town, village) w promieniu 4 km.
Wynik: data/ulice/<obszar>.json – {przystanek: "ulica|druga ulica|dzielnica|miejscowość"}. Wyniki są pamiętane
w reczne/ulice_cache.json (po położeniu przystanku), więc kafelki pobierane są tylko dla nowych lub przesuniętych przystanków.
Użycie: python3 ulice.py [data]   (albo z build.py: ulice.build(STOPS, OUT))"""
import json, math, os, sys, collections, concurrent.futures
import basemap

Z = 14
HERE = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(HERE, 'reczne', 'ulice_cache.json')
SKIP = {'rail', 'transit', 'path', 'track', 'ferry', 'aerialway', 'pier', 'bridge', 'raceway', 'busway'}


def _m(a, b):   # metry między [lat, lon]
    return math.hypot((a[0] - b[0]) * 111320, (a[1] - b[1]) * 111320 * math.cos(math.radians(a[0])))


def _seg_d(p, a, b):
    k = math.cos(math.radians(p[0])) * 111320
    ax, ay, bx, by, px, py = a[1] * k, a[0] * 111320, b[1] * k, b[0] * 111320, p[1] * k, p[0] * 111320
    dx, dy = bx - ax, by - ay; l2 = dx * dx + dy * dy
    t = max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / l2)) if l2 else 0
    return math.hypot(px - ax - t * dx, py - ay - t * dy)


def build(stops, out, log=print):
    """stops: {id: [nazwa, słupek, lat, lon, obszar, …]}; zapisuje out/ulice/<obszar>.json"""
    cache = json.load(open(CACHE, encoding='utf-8')) if os.path.exists(CACHE) else {}
    key = lambda sid, v: '%s|%.5f|%.5f' % (sid, v[2], v[3])
    todo = {sid: v for sid, v in stops.items() if v[2] and key(sid, v) not in cache}
    if todo:
        tj = json.loads(basemap.fetch(basemap.TILEJSON)); url = tj['tiles'][0]
        need = collections.defaultdict(set)   # kafelek -> warstwy
        for v in todo.values():
            x, y = basemap.tile_of(v[2], v[3], Z); need[(x, y)].add('n')
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1): need[(x + dx, y + dy)].add('p')
        log('ulice: %d przystanków, %d kafelków' % (len(todo), len(need)))
        T = {}
        def one(t):
            for _ in range(3):
                try:
                    L = basemap.decode_tile(basemap.fetch(url.replace('{z}', str(Z)).replace('{x}', str(t[0])).replace('{y}', str(t[1]))), {'transportation_name', 'place'})
                    names = [] if 'n' not in need[t] else [(p['name'], [basemap.to_latlon(Z, t[0], t[1], x, y, e) for x, y in part])
                             for p, typ, parts, e in L.get('transportation_name', []) if typ == 2 and p.get('name') and p.get('class') not in SKIP for part in parts]
                    pl = [(p.get('class'), p.get('name'), basemap.to_latlon(Z, t[0], t[1], parts[0][0][0], parts[0][0][1], e))
                          for p, typ, parts, e in L.get('place', []) if typ == 1 and p.get('name') and parts and parts[0]]
                    return t, (names, pl)
                except Exception as ex: err = ex
            return t, None
        with concurrent.futures.ThreadPoolExecutor(6) as ex:
            for t, r in ex.map(one, list(need)):
                if r: T[t] = r
        log('ulice: pobrano %d z %d kafelków' % (len(T), len(need)))
        for sid, v in todo.items():
            p = (v[2], v[3]); x, y = basemap.tile_of(v[2], v[3], Z)
            if (x, y) not in T: continue
            best = {}
            for nm, pts in T[(x, y)][0]:
                d = min(_seg_d(p, pts[i], pts[i + 1]) for i in range(len(pts) - 1)) if len(pts) > 1 else 1e9
                if d < best.get(nm, 1e9): best[nm] = d
            st = sorted((d, n) for n, d in best.items() if d < 40)
            streets = [st[0][1]] + [n for d, n in st[1:2] if d < st[0][0] + 12] if st else []
            places = [q for dx in (-1, 0, 1) for dy in (-1, 0, 1) for q in (T.get((x + dx, y + dy)) or ([], []))[1]]
            def near(cls, lim):
                c = [(_m(p, q[2]), q[1]) for q in places if q[0] in cls]
                c = [z for z in c if z[0] < lim]
                return min(c)[1] if c else ''
            cache[key(sid, v)] = '|'.join([(streets + ['', ''])[0], (streets + ['', ''])[1], near({'suburb', 'quarter'}, 2500), near({'city', 'town', 'village'}, 4000)])
        json.dump(cache, open(CACHE, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    by = collections.defaultdict(dict)
    for sid, v in stops.items():
        r = cache.get(key(sid, v)) if v[2] else None
        if r and r != '|||': by[v[4]][sid] = r
    os.makedirs(os.path.join(out, 'ulice'), exist_ok=True)
    for a, d in by.items():
        json.dump(d, open(os.path.join(out, 'ulice', a + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'), sort_keys=True)
    log('ulice: %d obszarów, %d przystanków z ulicą' % (len(by), sum(1 for d in by.values() for r in d.values() if r.split('|')[0])))


if __name__ == '__main__':
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'data')
    build(json.load(open(os.path.join(out, 'index.json'), encoding='utf-8'))['stops'], out)
