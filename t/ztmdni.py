"""Każda data: odjazdy z kilku przystanków w obu kierunkach (początek, ¼, ½, ¾, przedostatni) ze strony ZTM = data/. python3 t/ztmdni.py <katalog pamięci> <linia> <RRRRMMDD> …"""
import sys, os, re, json, collections, concurrent.futures as cf
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); from ztmstrona import get, stop, NZ, nasze
D, L = sys.argv[1:3]
for day in sys.argv[3:]:
    f = f'{D}/d{L}_{day}.json'
    if not os.path.exists(f):
        u = list(dict.fromkeys(re.findall(r'href="(rozklad-[^"]*dzien-%s\.html)"' % day, get(f'linia-{L}-dzien-{day}.html')))); q = []
        for d in '12':
            v = [x for x in u if re.match(r'rozklad-[^-]*-\d+-' + d, x)]; q += [v[i] for i in sorted({0, len(v) // 4, len(v) // 2, 3 * len(v) // 4, len(v) - 2})] if len(v) > 5 else v
        with cf.ThreadPoolExecutor(2) as ex: json.dump({'all': len(u), 'st': list(ex.map(stop, q))}, open(f, 'w'), ensure_ascii=False)
    Z = json.load(open(f))['st']; a = collections.defaultdict(list)
    for _, h, r, _ in nasze(L, day):
        for n, m in r[:-1]: a[(h, n)].append(m)
    kier = {d: collections.Counter(s['kier'] for s in Z if re.match(r'rozklad-[^-]*-\d+-(\d)', s['u'])[1] == d).most_common(1)[0][0] for d in '12'}
    bad = [];n = 0
    for s in Z:
        z = sorted(m % 1440 for m, *_ in s['dep']); q = sorted(a[(kier[re.match(r'rozklad-[^-]*-\d+-(\d)', s['u'])[1]], NZ(s['nm']))]); n += len(z)
        if z != q: bad.append((s['nm'], s['kier'], len(z), len(q), [f'{x//60}:{x%60:02}' for x in list((collections.Counter(z) - collections.Counter(q)).elements())[:6]], [f'{x//60}:{x%60:02}' for x in list((collections.Counter(q) - collections.Counter(z)).elements())[:6]]))
    print(L, day, 'przystanki', len(Z), 'odjazdy', n, 'ZGODNE' if not bad else bad)
