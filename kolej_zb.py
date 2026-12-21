"""Kolej z zbiorkom.live: pliki GTFS poszczególnych przewoźników (api6-open/pkp/gtfs/<przewoźnik>) złożone w jeden plik
o takim układzie jak polish_trains.zip z mkuran.pl (ten zostaje ostatecznością): identyfikatory tras „PRZEWOŹNIK_NUMER”
(np. SKMT_S1, PR_REG, KML_SKA1), linie Polregio w województwie pomorskim „PR_PM_NUMER”, komunikacja zastępcza „…_BUS”.
Identyfikatory kursów i kalendarzy z przedrostkiem przewoźnika (różne pliki mogą używać tych samych)."""
import csv, io, json, os, re, urllib.request, zipfile, collections

BASE = 'https://api.zbiorkom.live/api6-open/pkp/gtfs/'
OPS = ['PR', 'SKMT', 'IC', 'KM', 'KD', 'KS', 'KML', 'KW', 'SKM', 'WKD', 'LKA', 'AR', 'RJ']
NEED = {'PR', 'SKMT', 'IC', 'KML', 'KW', 'KM'}   # (bez nich plik nie nadaje się do budowania – wtedy mkuran.pl)
POM = (53.48, 16.68, 54.86, 19.67)   # województwo pomorskie (prostokąt)


# (wersje plików przewoźników – nagłówek Last-Modified – zapisywane przy budowaniu; kolej_zmiana.py porównuje je co godzinę z bieżącymi
#  i uruchamia budowanie, gdy przewoźnik wystawił nowy plik. 13.12.2026: budowanie o północy wzięło pliki sprzed zmiany rozkładu
#  (nowe pojawiły się o 5:30), więc przez cały dzień był stary rozkład pociągów, a WKD zniknęła)
VER_F = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'data', 'kolej_wersje.json')
VERS = {}


def _get(url, op=None):
    req = urllib.request.Request(url, headers={'User-Agent': 'rozklady-trojmiasto/1.0'})
    with urllib.request.urlopen(req, timeout=300) as r:
        if op: VERS[op] = r.headers.get('Last-Modified') or ''
        return r.read()


# (kursy z błędnymi przystankami w pliku przewoźnika – 12.2026: w pliku SKM Trójmiasto pociągi R3, R5, R22, R31, RE3, RE31 poza
#  województwem pomorskim mają przystanki z całej Polski (Bielany Wrocławskie, Lotnisko Modlin co drugi przystanek, Рава-Руська),
#  a w ZTM-ie i na mapie trasy Trójmiasta szły przez Opole i Warszawę. Pomijane: kurs z przejazdem szybszym niż 300 km/h między
#  przystankami odległymi o > 5 km; kurs przewoźnika regionalnego Pomorza (SKMT) z przystankiem
#  poza województwem pomorskim (z zapasem)
REGION_BOX = {}   # (dawniej SKMT – kursy z przystankiem poza Pomorzem pomijane; usunięte: R3 do Elbląga, R5 do Iławy to prawdziwe trasy)
MK_URL = 'https://mkuran.pl/gtfs/polish_trains.zip'
_MK = {}
def _mk_index(log):
    # (plik mkuran.pl – kursy według numeru pociągu, do naprawy kursów z błędnymi przystankami)
    if 'idx' in _MK: return _MK['idx']
    _MK['idx'] = None
    try:
        z = zipfile.ZipFile(io.BytesIO(_get(MK_URL)))
        S = {s['stop_id']: s for s in _rows(z, 'stops.txt')[1]}
        T = {t['trip_id']: t for t in _rows(z, 'trips.txt')[1]}
        st = collections.defaultdict(list)
        for x in _rows(z, 'stop_times.txt')[1]:
            if x['trip_id'] in T: st[x['trip_id']].append(x)
        idx = collections.defaultdict(list)
        for tid, L in st.items():
            L.sort(key=lambda x: int(x['stop_sequence'])); t = T[tid]
            for sn in {(t.get('trip_short_name') or '').strip(), (t.get('plk_train_number') or '').strip()} - {''}:
                idx[(t['route_id'].split('_')[0], sn)].append(L)
        _MK['idx'] = (idx, S)
    except Exception as e: log('kolej: mkuran.pl niedostępny – kursy z błędnymi przystankami pominięte (%s)' % e)
    return _MK['idx']
def repair_trips(op, bad, trips, st, stops, log):
    # (12.2026: w pliku SKM Trójmiasto z zbiorkom.live kursy R3, R5, R22, R31, RE3, RE31 poza Trójmiastem mają błędne przystanki
    #  – co drugi „Lotnisko Modlin”, Bielany Wrocławskie – przy prawidłowych godzinach, numerach pociągów i kalendarzach. Przystanki
    #  i godziny brane z tego samego pociągu (numer, przewoźnik, najbliższa godzina odjazdu) z pliku mkuran.pl; stacje dopasowane po
    #  nazwie do stacji pliku przewoźnika, brakujące dopisane z przedrostkiem „mk_”. Kurs bez odpowiednika – pominięty)
    mk = _mk_index(log)
    if not mk: return {}, [], []
    idx, MS = mk; T = {t['trip_id']: t for t in trips}
    by = collections.defaultdict(list)
    for x in st:
        if x['trip_id'] in bad: by[x['trip_id']].append(x)
    byname = {}
    for s_ in stops:
        if not s_.get('parent_station'): byname.setdefault(s_['stop_name'].strip().lower(), s_['stop_id'])
    for s_ in stops: byname.setdefault(s_['stop_name'].strip().lower(), s_['stop_id'])
    fixed, rows, new_stops, seen_new = {}, [], [], set()
    for tid, L in by.items():
        L.sort(key=lambda x: int(x['stop_sequence'])); t = T.get(tid)
        if not t: continue
        t0 = _tsec(L[0].get('departure_time') or L[0].get('arrival_time'))
        cand = idx.get((op, (t.get('trip_short_name') or '').strip()), [])
        if not cand or t0 is None: continue
        best = min(cand, key=lambda M: abs((_tsec(M[0]['departure_time'] or M[0]['arrival_time']) or 0) - t0))
        if abs((_tsec(best[0]['departure_time'] or best[0]['arrival_time']) or 0) - t0) > 1800: continue
        out = []
        for x in best:
            m = MS.get(x['stop_id']) or {}; par = MS.get(m.get('parent_station') or '') or m
            nm = (par.get('stop_name') or m.get('stop_name') or '').strip()
            sid = byname.get(nm.lower())
            if not sid:
                sid = 'mk_' + (par.get('stop_id') or x['stop_id'])
                if sid not in seen_new:
                    seen_new.add(sid); new_stops.append({'stop_id': sid, 'stop_name': nm, 'stop_lat': par.get('stop_lat') or m.get('stop_lat'), 'stop_lon': par.get('stop_lon') or m.get('stop_lon'), 'location_type': '0', 'parent_station': '', 'platform_code': ''})
                    byname[nm.lower()] = sid
            out.append({'trip_id': tid, 'arrival_time': x['arrival_time'], 'departure_time': x['departure_time'], 'stop_id': sid, 'stop_sequence': x['stop_sequence'],
                        'pickup_type': x.get('pickup_type') or '0', 'drop_off_type': x.get('drop_off_type') or '0'})
        fixed[tid] = len(out); rows += out
    return fixed, rows, new_stops
def _tsec(t):
    try: h, m, s_ = (t or '').split(':'); return int(h) * 3600 + int(m) * 60 + int(s_)
    except ValueError: return None
def bad_trips(op, stops, st):
    S = {s['stop_id']: s for s in stops}; by = collections.defaultdict(list)
    for x in st: by[x['trip_id']].append(x)
    box = REGION_BOX.get(op); bad = set()
    for tid, L in by.items():
        L.sort(key=lambda x: int(x.get('stop_sequence') or 0)); prev = None; seen = []
        for x in L:
            p = S.get(x['stop_id'])
            if not p: continue
            try: la, lo = float(p['stop_lat']), float(p['stop_lon'])
            except ValueError: continue
            if box and not (box[0] <= la <= box[2] and box[1] <= lo <= box[3]): bad.add(tid); break
            par = p.get('parent_station') or x['stop_id']
            seen.append(par)
            a = _tsec(x.get('arrival_time') or x.get('departure_time')); d = _tsec(x.get('departure_time') or x.get('arrival_time'))
            if prev and a is not None and prev[2] is not None:
                km = ((la - prev[0]) * 111) ** 2 + ((lo - prev[1]) * 111 * .62) ** 2; km = km ** .5
                if km > 5 and km / (max(60, a - prev[2]) / 3600) > 300: bad.add(tid); break
            prev = (la, lo, d)
    return bad


def _rows(z, name):
    if name not in z.namelist(): return [], []
    t = io.TextIOWrapper(z.open(name), encoding='utf-8-sig')
    r = csv.DictReader(t)
    return r.fieldnames or [], list(r)


def build(dest, log=print):
    out = collections.defaultdict(list); heads = {}
    stops_seen = set(); agencies = {}
    for op in OPS:
        try: data = _get(BASE + op, op)
        except Exception as e:
            if op in NEED: raise RuntimeError('%s: %s' % (op, e))
            log('kolej zbiorkom.live: %s pominięty (%s)' % (op, e)); continue
        if not zipfile.is_zipfile(io.BytesIO(data)):
            if op in NEED: raise RuntimeError('%s: to nie jest plik ZIP' % op)
            continue
        z = zipfile.ZipFile(io.BytesIO(data))
        _, stops = _rows(z, 'stops.txt'); ll = {s['stop_id']: (float(s['stop_lat'] or 0), float(s['stop_lon'] or 0)) for s in stops}
        _, routes = _rows(z, 'routes.txt'); _, trips = _rows(z, 'trips.txt'); _, st = _rows(z, 'stop_times.txt')
        _bad = bad_trips(op, stops, st)
        if _bad:
            _fx, _rw, _ns = repair_trips(op, _bad, trips, st, stops, log)
            _drop = _bad - set(_fx)
            trips = [t for t in trips if t['trip_id'] not in _drop]; st = [x for x in st if x['trip_id'] not in _bad] + _rw; stops = stops + _ns
            log('kolej zbiorkom.live: %s – kursy z błędnymi przystankami: %d, naprawione z mkuran.pl: %d, pominięte: %d' % (op, len(_bad), len(_fx), len(_drop)))
        # trasy Polregio w województwie pomorskim: większość przystanków ich kursów w województwie
        inpom = collections.Counter(); allc = collections.Counter(); r_of = {t['trip_id']: t['route_id'] for t in trips}
        tin = collections.Counter(); tall = collections.Counter()
        if op == 'PR':
            for x in st:
                rid = r_of.get(x['trip_id']); p = ll.get(x['stop_id'])
                if not rid or not p: continue
                allc[rid] += 1; tall[x['trip_id']] += 1
                if POM[0] <= p[0] <= POM[2] and POM[1] <= p[1] <= POM[3]: inpom[rid] += 1; tin[x['trip_id']] += 1
        rmap = {}
        for r in routes:
            sn = (r.get('route_short_name') or '').strip(); bus = r.get('route_type') == '3' or sn.upper().startswith('ZKA ')
            num = re.sub(r'^ZKA\s+', '', sn, flags=re.I).strip().upper().replace(' ', '_') or op
            pre = op + ('_PM' if op == 'PR' and num != 'REG' and allc[r['route_id']] and inpom[r['route_id']] > allc[r['route_id']] / 2 else '')
            nid = (pre + '_' + num if num != op else op) + ('_BUS' if bus else '')
            # (kilka tras o tym samym numerze – np. REG i REG-p – złożone w jedną, jak w pliku mkuran.pl)
            if nid not in rmap.values(): out['routes.txt'].append(dict(r, route_id=nid))
            rmap[r['route_id']] = nid
        for a in _rows(z, 'agency.txt')[1]: agencies[a.get('agency_id') or op] = a
        for s in stops:
            if s['stop_id'] in stops_seen: continue
            stops_seen.add(s['stop_id']); out['stops.txt'].append(s)
        P = op + ':'
        for t in trips:
            if t['route_id'] not in rmap: continue
            nid = rmap[t['route_id']]
            # (Polregio: ten sam numer w kilku województwach – S2 Trójmiasta i S2 Szczecina w jednej trasie pliku; kurs przypisany
            # według województwa większości jego przystanków, nie trasy)
            if op == 'PR' and tall[t['trip_id']]:
                pm = tin[t['trip_id']] > tall[t['trip_id']] / 2
                if pm and not nid.startswith('PR_PM_') and nid.startswith('PR_') and not nid.startswith('PR_REG'): nid = 'PR_PM_' + nid[3:]
                elif not pm and nid.startswith('PR_PM_'): nid = 'PR_' + nid[6:]
                if not any(r['route_id'] == nid for r in out['routes.txt']):
                    src = next(r for r in out['routes.txt'] if r['route_id'] == rmap[t['route_id']]); out['routes.txt'].append(dict(src, route_id=nid))
            out['trips.txt'].append(dict(t, trip_id=P + t['trip_id'], route_id=nid, service_id=P + t['service_id'], shape_id=(P + t['shape_id']) if t.get('shape_id') else ''))
        # (12.2026: postoje techniczne – bez wsiadania i wysiadania (pickup_type = drop_off_type = 1), np. „Gdynia Postojowa”, „Gdynia Cisowa
        #  Postojowa” w pliku SKM Trójmiasto – pomijane; nie ma ich w rozkładach PKP ani Koleo, a w naszych rozkładach były zwykłymi stacjami)
        ntech = 0
        for x in st:
            if (x.get('pickup_type') or '0') == '1' and (x.get('drop_off_type') or '0') == '1': ntech += 1; continue
            out['stop_times.txt'].append(dict(x, trip_id=P + x['trip_id']))
        if ntech: log('kolej zbiorkom.live: %s – pominięte postoje techniczne: %d' % (op, ntech))
        # (przebiegi pociągów po torach z pliku przewoźnika – identyfikatory z przedrostkiem jak kursy; wcześniej pomijane, więc linie
        #  kolejowe były na mapie prostymi odcinkami między stacjami)
        for x in _rows(z, 'shapes.txt')[1]: out['shapes.txt'].append(dict(x, shape_id=P + x['shape_id']))
        for c in _rows(z, 'calendar_dates.txt')[1]: out['calendar_dates.txt'].append(dict(c, service_id=P + c['service_id']))
        for c in _rows(z, 'calendar.txt')[1]: out['calendar.txt'].append(dict(c, service_id=P + c['service_id']))
        log('kolej zbiorkom.live: %s – %d tras, %d kursów' % (op, len(routes), len(trips)))
    out['agency.txt'] = list(agencies.values())
    try:
        with open(VER_F, 'w', encoding='utf-8') as f: json.dump(VERS, f, ensure_ascii=False, indent=0, sort_keys=True)
    except Exception as e: log('kolej: wersje plików nie zapisane (%s)' % e)
    with zipfile.ZipFile(dest, 'w', zipfile.ZIP_DEFLATED) as zo:
        for name, rows in out.items():
            if not rows: continue
            cols = []
            for r in rows:
                for k in r:
                    if k not in cols: cols.append(k)
            b = io.StringIO(); w = csv.DictWriter(b, fieldnames=cols, extrasaction='ignore', lineterminator='\n'); w.writeheader(); w.writerows(rows)
            zo.writestr(name, b.getvalue())
    return dest


if __name__ == '__main__':
    import sys
    build(sys.argv[1] if len(sys.argv) > 1 else 'kolej_zb.zip')
