"""The index of lines and stops cut into one file per area (data/ix/<area>.json), so the page loads only its city's
part (the whole index.json: all cities, several MB) and joins another area's when its city is opened.
Each file: the index's header fields, 'cities' (every city code the whole data has stops for), the area's lines and the
stops of the area – those with its code and every stop its lines call at.
    python ixsplit.py [data]"""
import collections, json, os, sys
import zapas

import re
# (obszary odczytywane z SEP_AREAS w index.html – wcześniej lista przepisana ręcznie nie miała nowych miast: ich linie trafiały do
#  tri.json, a strona po braku data/ix/<miasto>.json wczytywała cały index.json – kilka MB – przy każdej zmianie miasta)
_HTML = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'index.html')
SEP = tuple(a for a in re.findall(r"'(\w+)'", re.search(r'const SEP_AREAS=\[([^\]]*)\]', open(_HTML, encoding='utf-8').read()).group(1)) if a != 'nm')


def areas_of(r):
    """every area the line belongs to – a line of two cities (pociągi Krynica–Nowy Sącz: c = km, ns) goes into both files;
    earlier only a line of one area got its area and such lines landed in tri.json, missing from both cities"""
    c = r.get('c') or []
    out = {x for x in c if x in SEP}
    if not c or any(x not in SEP for x in c): out.add('tri')
    return out


GRID = 200


def city_grid(stops, out):
    """data/miasta.json – gdzie są przystanki każdego miasta (siatka 1/200 stopnia, bez stacji kolejowych), do rozpoznania miasta z położenia
    bez wczytywania rozkładów wszystkich miast: {q, c: {miasto: {szerokość*q: "długość*q kolejne różnice"}}}"""
    C = collections.defaultdict(lambda: collections.defaultdict(set))
    for v in stops.values():
        if len(v) > 4 and v[4] and v[4] not in ('krkx', 'prgx') and not (len(v) > 5 and v[5] == 'rail'): C[v[4]][round(v[2] * GRID)].add(round(v[3] * GRID))
    enc = lambda xs: ' '.join(str(b - a) for a, b in zip([0] + xs, xs))
    json.dump({'q': GRID, 'c': {c: {str(la): enc(sorted(x)) for la, x in sorted(r.items())} for c, r in sorted(C.items())}},
              open(os.path.join(out, 'miasta.json'), 'w', encoding='utf-8'), separators=(',', ':'))


def build(out):
    idx = json.load(open(os.path.join(out, 'index.json'), encoding='utf-8'))
    stops = idx['stops']; routes = idx['routes']
    if not isinstance(routes, list): return 0
    by = collections.defaultdict(list)
    for r in routes:
        for a in areas_of(r): by[a].append(r)
    used = collections.defaultdict(set)   # area -> stop ids its lines call at
    packs = {}
    for r in routes:
        A = areas_of(r); L = None
        if r.get('rp'):
            if r['rp'] not in packs:
                try: packs[r['rp']] = json.load(open(os.path.join(out, 'rp', r['rp'] + '.json'), encoding='utf-8'))
                except Exception: packs[r['rp']] = {}
            L = packs[r['rp']].get(r['id'])
        else:
            try: L = json.load(open(os.path.join(out, 'r', r['id'] + '.json'), encoding='utf-8'))
            except Exception: L = None
        for d in (L or {}).get('dirs', []):
            for s in zapas.slupki(d) if d.get('stops') else ():   # (także perony poszczególnych pociągów)
                for a in A: used[a].add(s)
    cities = sorted({v[4] for v in stops.values() if len(v) > 4 and v[4]})
    head = {k: v for k, v in idx.items() if k not in ('stops', 'routes')}
    dest = os.path.join(out, 'ix'); os.makedirs(dest, exist_ok=True)
    for f in os.listdir(dest): os.remove(os.path.join(dest, f))
    for a, rs in by.items():
        st = {k: v for k, v in stops.items() if k in used[a] or ((v[4] if len(v) > 4 else '') == a if a != 'tri' else (v[4] if len(v) > 4 else '') not in SEP and v[4:5] not in (['krkx'], ['prgx']))}   # (krkx – dalekie stacje linii regionalnych Krakowa)
        json.dump({**head, 'area': a, 'cities': cities, 'stops': st, 'routes': rs},
                  open(os.path.join(dest, a + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    city_grid(stops, out)
    return len(by)


if __name__ == '__main__':
    print('Indeks wg obszarów:', build(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), 'data')), 'plików')
