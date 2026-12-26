"""Linie wspólne dwóch przewoźników (171: ZTM Gdańsk i ZKM Gdynia). Każdy podaje w swoim pliku tylko SWOJE kursy, więc rozkład linii to suma obu plików –
kursy drugiego przewoźnika dopisywane są do pliku pierwszego (te same słupki, godziny i dni, zanim build.py go przeczyta).

dolacz(A, B, pre, norm): A, B – foldery rozpakowanych plików; pre – przedrostek dopisanych identyfikatorów; norm(nazwa przystanku) -> nazwa do porównania
-> {numer linii: (dopisane kursy, pominięte jako te same)}"""
import collections, csv


def rows(p):
    with open(p, encoding='utf-8-sig', newline='') as f: yield from csv.DictReader(f)


def add(p, L):
    if not L: return
    with open(p, encoding='utf-8-sig', newline='') as f: hdr = next(csv.reader(f))
    with open(p, 'rb') as f: f.seek(-1, 2); end = f.read()
    with open(p, 'a', encoding='utf-8', newline='') as f:
        if end != b'\n': f.write('\r\n')
        w = csv.DictWriter(f, hdr, extrasaction='ignore', restval='', lineterminator='\r\n')
        w.writerows(L)


def linia(P, num, stale=None):
    """kursy linii num: {trip_id: (wpis kursu, [wiersze stop_times], daty)}"""
    R = {r['route_id'] for r in rows(P + '/routes.txt') if r['route_short_name'] == num}
    T = {t['trip_id']: t for t in rows(P + '/trips.txt') if t['route_id'] in R}; days = collections.defaultdict(set); seq = collections.defaultdict(list); sv = {t['service_id'] for t in T.values()}
    for r in rows(P + '/calendar_dates.txt'):
        if r['service_id'] in sv and r['exception_type'] == '1': days[r['service_id']].add(r['date'])
    for r in rows(P + '/stop_times.txt'):
        if r['trip_id'] in T: seq[r['trip_id']].append(r)
    for v in seq.values(): v.sort(key=lambda r: int(r['stop_sequence']))
    return R, {t: (x, seq[t], days[x['service_id']]) for t, x in T.items() if seq[t]}


def dolacz(A, B, pre, norm=lambda n: n):
    num = {r['route_short_name'] for r in rows(A + '/routes.txt')} & {r['route_short_name'] for r in rows(B + '/routes.txt')}; out = {}
    if not num: return out
    okno = {r['date'] for r in rows(A + '/calendar_dates.txt')}   # (tylko dni, które obejmuje plik pierwszego przewoźnika – dalsze byłyby połową rozkładu)
    SA = {r['stop_id']: r for r in rows(A + '/stops.txt')}; SB = {r['stop_id']: r for r in rows(B + '/stops.txt')}
    for n in sorted(num):
        RA, TA = linia(A, n); RB, TB = linia(B, n)
        by = collections.defaultdict(list)
        for _, v, _ in TA.values():
            for r in v: by[norm(SA[r['stop_id']]['stop_name'])].append(r['stop_id'])
        for i, r in SA.items(): by[norm(r['stop_name'])].append(i)   # (najpierw słupki tej linii, potem pozostałe)
        blisko = lambda a, b: abs(float(a['stop_lat']) - float(b['stop_lat'])) < .004 and abs(float(a['stop_lon']) - float(b['stop_lon'])) < .006
        mp = {}; nowe = {}
        for _, v, _ in TB.values():
            for r in v:
                i = r['stop_id']
                if i in mp: continue
                mp[i] = next((j for j in by.get(norm(SB[i]['stop_name']), ()) if blisko(SA[j], SB[i])), None)
                if mp[i] is None: mp[i] = pre + i; nowe[mp[i]] = {**SB[i], 'stop_id': mp[i], 'parent_station': ''}   # (słupka nie ma u pierwszego przewoźnika – dopisany)
        par = collections.Counter(); jest = collections.defaultdict(set); ksz = {}
        for t, v, d in TA.values():
            q = [r['stop_id'] for r in v]; ksz.setdefault(tuple(q), t.get('shape_id', ''))
            for a, b in zip(q, q[1:]): par[a, b] += 1 if t.get('direction_id') == '0' else -1
            for x in d: jest[x].add(frozenset((r['stop_id'], r['departure_time'][:5]) for r in v))
        tr = []; stt = []; cal = []; same = 0; shp = set()
        for k, (t, v, d) in sorted(TB.items()):
            q = [mp[r['stop_id']] for r in v]; K = {(s, r['departure_time'][:5]) for s, r in zip(q, v)}
            dd = [x for x in sorted(d & okno) if not any(len(K & j) >= .8 * len(K) for j in jest[x])]; same += len(d & okno) - len(dd)
            if not dd: continue
            i = (pre + k).replace('_', '-'); z = sum((par[a, b] > 0) - (par[a, b] < 0) for a, b in zip(q, q[1:]))   # (kierunek jak u pierwszego przewoźnika: kolejność przystanków)
            sh = ksz.get(tuple(q))
            if sh is None and t.get('shape_id'): sh = pre + t['shape_id']; shp.add(t['shape_id'])
            tr.append({**t, 'route_id': sorted(RA)[0], 'service_id': i, 'trip_id': i, 'shape_id': sh or '', 'direction_id': '0' if z > 0 else '1' if z < 0 else t.get('direction_id', '0')})
            stt += [{**r, 'trip_id': i, 'stop_id': s} for s, r in zip(q, v)]; cal += [{'service_id': i, 'date': x, 'exception_type': '1'} for x in dd]
        if shp: add(A + '/shapes.txt', [{**r, 'shape_id': pre + r['shape_id']} for r in rows(B + '/shapes.txt') if r['shape_id'] in shp])
        add(A + '/stops.txt', list(nowe.values())); add(A + '/trips.txt', tr); add(A + '/stop_times.txt', stt); add(A + '/calendar_dates.txt', cal)
        out[n] = (len(cal), same, len(nowe))
    return out
