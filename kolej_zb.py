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
        for x in st: out['stop_times.txt'].append(dict(x, trip_id=P + x['trip_id']))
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
