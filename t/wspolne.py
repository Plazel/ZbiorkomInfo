"""Linie wspólne (171: ZTM Gdańsk + ZKM Gdynia): każdy kurs z PIERWOTNYCH plików obu przewoźników jest na stronie i nic ponad to.
Przykład: python3 -I t/wspolne.py ztm.zip zkm.zip data   („brak” i „nadmiar” = 0)"""
import collections, csv, datetime, glob, io, json, re, sys, zipfile
Z, Y, D = sys.argv[1:4]
R = lambda z, f: csv.DictReader(io.TextIOWrapper(z.open(f), 'utf-8-sig')); nm = lambda s: re.sub(r'^Gdynia\s+', '', s).strip()
za, zb = zipfile.ZipFile(Z), zipfile.ZipFile(Y); wsp = {r['route_short_name'] for r in R(za, 'routes.txt')} & {r['route_short_name'] for r in R(zb, 'routes.txt')}
P = {}
for f in glob.glob(D + '/rp/*.json'):
    if re.search(r'/(gda|gdy|sop|oth|tri)', f): P.update(json.load(open(f, encoding='utf-8')))
I = {}
for f in glob.glob(D + '/ix/g*.json') + [D + '/index.json']: I.update(json.load(open(f, encoding='utf-8'))['stops'])
bad = 0
for n in sorted(wsp):
    S = collections.defaultdict(collections.Counter); okno = {r['date'] for r in R(za, 'calendar_dates.txt')}; ile = []
    for z in (za, zb):
        rid = {r['route_id'] for r in R(z, 'routes.txt') if r['route_short_name'] == n}; T = {t['trip_id']: t['service_id'] for t in R(z, 'trips.txt') if t['route_id'] in rid}
        N = {s['stop_id']: nm(s['stop_name']) for s in R(z, 'stops.txt')}; dn = collections.defaultdict(set); F = collections.defaultdict(list); k = 0
        for r in R(z, 'calendar_dates.txt'): dn[r['service_id']].add(r['date'])
        for r in R(z, 'stop_times.txt'):
            if r['trip_id'] in T and not (r['pickup_type'] == '1' and r['drop_off_type'] == '1'): F[r['trip_id']].append((int(r['stop_sequence']), N[r['stop_id']], int(r['departure_time'][:2]) * 60 + int(r['departure_time'][3:5])))
        for t, v in F.items():
            for d in dn[T[t]] & okno: S[d][tuple(x[1:] for x in sorted(v))] += 1; k += 1
        ile.append(k)
    L = P[n]; d0 = datetime.datetime.strptime(L['d0'], '%Y%m%d'); b = e = 0; ex = []
    for i in range(len(L['dirs'][0]['dt'])):
        d = (d0 + datetime.timedelta(i)).strftime('%Y%m%d'); G = collections.Counter()
        if d not in okno or d in (L.get('est') or ()): continue
        for q in L['dirs']:
            if q['dt'][i] >= 0:
                for t in q['plans'][q['dt'][i]]: p = q['prof'][t[1]]; G[tuple((' '.join(x for x in I[q['stops'][s][0]][:2] if x), t[0] + o) for s, o in zip(q['pats'][p[0]], p[1]))] += 1
        x, y = S[d] - G, G - S[d]; b += sum(x.values()); e += sum(y.values()); ex += list(x)[:1] + list(y)[:1]
    bad += b + e; print(n, 'kursy × dni ZTM, ZKM:', ile, 'brak', b, 'nadmiar', e, [(q[0], q[-1]) for q in ex[:4]])
print('bad', bad)
