#!/usr/bin/env python3
"""Berlin, Hamburg, Frankfurt (Oder), München, Köln, Kiel: their city lines cut out of the regional GTFS files (build.py calls cut()).
Berlin: VBB (Verkehrsverbund Berlin-Brandenburg, www.vbb.de/vbbgtfs, CC BY 4.0) – BVG's buses, trams, U-Bahn and ferries
and S-Bahn Berlin's trains (its replacement buses too).
Hamburg: hvv (Hamburger Verkehrsverbund, Transparenzportal Hamburg, dl-de/by-2.0) – the lines of HOCHBAHN (U-Bahn, buses),
VHH, S-Bahn Hamburg and HADAG's ferries that stop in Hamburg itself (stop ids de:02000:…); the hvv file names no operators,
only its agency numbers, so those are listed here.
Only the files a timetable needs are written (the stop times and shapes of the lines kept)."""
import collections, csv, io, json, os, re, sys, urllib.request, zipfile

CITIES = {
    'ber': {'agencies': {'1', '796'}, 'stop_prefix': None},
    'ham': {'agencies': {'61', '66', '73', '76', '361'}, 'stop_prefix': 'de:02000:'},
    # (inne duże pliki krajowe i regionalne, z których wycinane są linie miejskie – ten sam sposób)
    # Amsterdam (GVB) i Den Haag (HTM): krajowy plik OVapi (gtfs.ovapi.nl, CC0)
    'ams': {'agencies': {'GVB'}, 'stop_prefix': None},
    'haa': {'agencies': {'HTM'}, 'stop_prefix': None},
    # Oslo (Ruter, Entur, NLOD): metro, tramwaje, promy B… i autobusy miejskie 20–99 (z wariantami E, X, N); bez linii
    # Akershus (100+) i szkolnych
    'osl': {'agencies': None, 'stop_prefix': None,
            'route': lambda r: r['route_type'] in ('401', '900', '902', '1000', '1008') or (r['route_type'] in ('700', '702', '704', '705', '3') and re.fullmatch(r'\d{1,2}[A-Z]?', r['route_short_name'].strip()))},
    # Bergen (Skyss, Entur, NLOD): Bybanen 1, 2 i autobusy miejskie 3–99 (z wariantami E); bez linii regionalnych 100+, szkolnych i promów
    'brg': {'agencies': None, 'stop_prefix': None,
            'route': lambda r: r['route_type'] in ('900', '901', '902') or (r['route_type'] in ('700', '704') and re.fullmatch(r'\d{1,2}[A-Z]?', r['route_short_name'].strip()) and 'skole' not in (r.get('route_long_name') or '').lower())},
    # Brno (IDS JMK, KORDIS, CC BY 4.0): linie miejskie DPMB – tramwaje, trolejbusy, autobusy 1–99, nocne N…, E… i x…
    'brn': {'agencies': None, 'stop_prefix': None,
            'route': lambda r: r['route_type'] in ('0', '800', '11', '3') and re.fullmatch(r'\d{1,2}|N\d{2}|[EePpHhXx]\d{1,2}', r['route_short_name'].strip())},
    # Ostrava (DPO): krajowe dane CIS JŘ (Ministerstwo Dopravy ČR) w GTFS z JrUtil (data.jr.ggu.cz); linie DPO
    'ost': {'agencies': None, 'stop_prefix': None, 'agency_name': ('DPO', 'Dopravní podnik Ostrava a.s.')},   # (tangero: AG_… zmienne – po nazwie; JrUtil: JDFA-61974757-1)
    # Frankfurt (Oder): SVF (Stadtverkehrsgesellschaft Frankfurt (Oder)) z pliku VBB; München: MVG (swm-07) z pliku MVV (bez autobusów
    # zastępczych S-Bahn); Köln: KVB (1) z pliku VRS; Kiel: KVG (601) i promy SFK (1150) z pliku Szlezwika-Holsztyna
    'ffo': {'agencies': {'84'}, 'stop_prefix': None},
    'muc': {'agencies': {'swm-07', 'ddb-800725'}, 'stop_prefix': None},   # (ddb-800725: S-Bahn München – DB Regio Bayern, w pliku MVV)
    'kol': {'agencies': {'1'}, 'stop_prefix': None},
    'kie': {'agencies': {'601', '1150'}, 'stop_prefix': None},
    'ffm': {'agencies': None, 'stop_prefix': None, 'agency_name': ('traffiQ',)},   # (gtfs.de: traffiQ – sieć miejska Frankfurtu nad Menem; numer agencji bywa inny – zapasowo po nazwie)
}
# zapasowo z ogólnoniemieckiego gtfs.de, gdy plik hvv / VRS jest niedostępny albo się skończył: linie związku, które mają w mieście
# co najmniej podaną część przystanków (nazwa stacji nadrzędnej zaczyna się od miasta)
CITIES['ham_de'] = {'agencies': None, 'stop_prefix': None, 'agency_name': ('Hamburger Verkehrsverbund',), 'town': ('Hamburg', .1), 'types': {'1': '402', '4': '1200'},
                    'route': lambda r: re.fullmatch(r'\d{1,3}(\(Shuttle\))?|[UXS]\d{1,2}', r['route_short_name'].strip())}
# (S-Bahn Hamburg jest w osobnym pliku kolejowym gtfs.de – rv_free)
CITIES['ham_s'] = {'agencies': None, 'stop_prefix': None, 'agency_name': ('S-Bahn Hamburg',), 'types': {'2': '109'}}
CITIES['kol_de'] = {'agencies': None, 'stop_prefix': None, 'agency_name': ('Verkehrsverbund Rhein-Sieg',), 'town': ('Köln', .25),
                    'route': lambda r: re.fullmatch(r'\d{1,2}|1\d\d', r['route_short_name'].strip())}
HVV_SEARCH = ('https://suche.transparenz.hamburg.de/api/3/action/package_search?q=hvv%20Rohdaten%20GTFS'
              '&sort=metadata_modified%20desc&rows=5')


def hvv_url():
    """the newest hvv GTFS file on the Transparenzportal (its address changes with each timetable)"""
    req = urllib.request.Request(HVV_SEARCH, headers={'User-Agent': 'rozklady-trojmiasto/1.0'})
    j = json.load(urllib.request.urlopen(req, timeout=60))
    for p in j['result']['results']:
        for r in p.get('resources', []):
            u = r.get('url') or ''
            if re.search(r'GTFS.*\.zip$', u, re.I): return u
    raise RuntimeError('hvv: brak pliku GTFS w Transparenzportal')


def one_platform(out):
    """gtfs.de podaje każdy tor stacji jako osobny przystanek bez numeru peronu – ta sama stacja była na liście linii kilka razy (S1 w Hamburgu: 58
    zbędnych wierszy). Linia w jednym kierunku staje na stacji na jednym peronie – najczęściej używanym; tam, gdzie kurs jest na stacji dwa razy
    (pętle), bez zmian. Zwraca liczbę zmienionych odjazdów."""
    R = lambda n: csv.DictReader(open(os.path.join(out, n), encoding='utf-8-sig', newline=''))
    par = {s['stop_id']: (s.get('parent_station') or s['stop_id'], s['stop_name']) for s in R('stops.txt')}   # (nazwa też – przystanek autobusowy „U Volksdorf” osobno)
    rt = {t['trip_id']: t['route_id'] for t in R('trips.txt')}
    with open(os.path.join(out, 'stop_times.txt'), encoding='utf-8', newline='') as f: r = csv.reader(f); hdr = next(r); rows = list(r)
    it, isd = hdr.index('trip_id'), hdr.index('stop_id'); n = collections.defaultdict(collections.Counter); seen = set(); twice = set()
    # kierunek (plik nie ma direction_id): z kolejności stacji względem przebiegów linii już przydzielonych, od najczęstszego; bez dwóch wspólnych stacji – osobno
    iq = hdr.index('stop_sequence'); T = collections.defaultdict(list); of = {}
    for x in rows: T[x[it]].append((int(x[iq]), par[x[isd]]))
    P = collections.defaultdict(collections.Counter); sq = {}
    for t, v in T.items(): sq[t] = tuple(y for _, y in sorted(v)); P[rt[t]][sq[t]] += 1
    D = {}
    for r_, c in P.items():
        left = [p for p, _ in sorted(c.items(), key=lambda q: (-q[1], str(q[0])))]; done = []; g = 0
        while left:
            hit = None
            for p in left:
                pos = {y: i for i, y in enumerate(p)}
                for q, gd in done:
                    w = [pos[y] for y in q if y in pos]; up = sum(b > a for a, b in zip(w, w[1:])); dn = sum(b < a for a, b in zip(w, w[1:]))
                    if up != dn: hit = (p, (gd[0], gd[1] ^ (dn > up))); break
                if hit: break
            if not hit: hit = (left[0], (g, 0)); g += 1
            left.remove(hit[0]); done.append(hit); D[r_, hit[0]] = hit[1]
    for t in sq: of[t] = (rt[t], D[rt[t], sq[t]])
    # (ten sam kierunek zapisany w trips.txt – bez direction_id kursy metra i S-Bahn w obie strony trafiały do jednego kierunku)
    tr = list(R('trips.txt'))
    if tr and not any(t.get('direction_id') for t in tr):
        for t in tr: t['direction_id'] = of[t['trip_id']][1][1] if t['trip_id'] in of else 0
        with open(os.path.join(out, 'trips.txt'), 'w', encoding='utf-8', newline='') as f: w = csv.DictWriter(f, fieldnames=list(tr[0])); w.writeheader(); w.writerows(tr)
    for x in rows:
        k = (of[x[it]], par[x[isd]]); n[k][x[isd]] += 1
        if (x[it], k[1]) in seen: twice.add(k)
        seen.add((x[it], k[1]))
    to = {k: max(sorted(c), key=c.get) for k, c in n.items() if len(c) > 1 and k not in twice}; ch = 0
    for x in rows:
        q = to.get((of[x[it]], par[x[isd]]))
        if q and q != x[isd]: x[isd] = q; ch += 1
    with open(os.path.join(out, 'stop_times.txt'), 'w', encoding='utf-8', newline='') as f: w = csv.writer(f); w.writerow(hdr); w.writerows(rows)
    return ch


def cut(src_zip, out, area, log=print):
    C = CITIES[area]; os.makedirs(out, exist_ok=True)
    z = zipfile.ZipFile(src_zip)
    rd = lambda n: csv.DictReader(io.TextIOWrapper(z.open(n), encoding='utf-8-sig'))

    def write(name, rows, fields=None):
        rows = list(rows)
        if not rows: return
        with open(os.path.join(out, name), 'w', encoding='utf-8', newline='') as f:
            w = csv.DictWriter(f, fieldnames=fields or list(rows[0].keys()), extrasaction='ignore'); w.writeheader(); w.writerows(rows)
    if C.get('agency_name'):
        C = dict(C, agencies={a['agency_id'] for a in rd('agency.txt') if a.get('agency_name', '').strip() in C['agency_name'] or a.get('agency_id') == 'JDFA-61974757-1'})
    routes = [r for r in rd('routes.txt') if (C['agencies'] is None or r.get('agency_id') in C['agencies']) and (not C.get('route') or C['route'](r))]
    rids = {r['route_id'] for r in routes}
    for r in routes: r['route_type'] = C.get('types', {}).get(r['route_type'], r['route_type'])
    trips = [t for t in rd('trips.txt') if t['route_id'] in rids]
    tids = {t['trip_id'] for t in trips}
    # the stop times of those trips (read once: the file is big)
    st_path = os.path.join(out, 'stop_times.txt'); used = set(); trip_stops = {}
    with z.open('stop_times.txt') as fh:
        r_ = csv.reader(io.TextIOWrapper(fh, encoding='utf-8-sig')); hdr = next(r_); it = hdr.index('trip_id'); isd = hdr.index('stop_id')
        if not C['stop_prefix'] and not C.get('town'):   # (bez wyboru po przystankach: zapis od razu, bez trzymania wierszy w pamięci – pliki krajowe mają ponad 1 GB)
            used = set()
            with open(st_path, 'w', encoding='utf-8', newline='') as f:
                w = csv.writer(f); w.writerow(hdr)
                for row in r_:
                    if row[it] in tids: w.writerow(row); used.add(row[isd])
            rows = None
        else: rows = [row for row in r_ if row[it] in tids]
    if C['stop_prefix']:   # Hamburg: only the lines with a stop in the city
        inside = set()
        for row in rows:
            if row[isd].startswith(C['stop_prefix']): inside.add(row[it])
        keep_r = {t['route_id'] for t in trips if t['trip_id'] in inside}
        routes = [r for r in routes if r['route_id'] in keep_r]; rids = keep_r
        trips = [t for t in trips if t['route_id'] in rids]; tids = {t['trip_id'] for t in trips}
        rows = [row for row in rows if row[it] in tids]
    if C.get('town'):   # (gtfs.de: miasto po nazwie stacji nadrzędnej; linia zostaje, gdy ma w nim dość przystanków)
        nm = {s['stop_id']: (s['stop_name'], s.get('parent_station')) for s in rd('stops.txt')}; town, frac = C['town']
        inn = lambda s: (nm.get(nm[s][1]) or nm[s])[0].startswith(town); rs_ = collections.defaultdict(set); of = {t['trip_id']: t['route_id'] for t in trips}
        for row in rows: rs_[of[row[it]]].add(row[isd])
        rids = {k for k, v in rs_.items() if sum(map(inn, v)) >= frac * len(v)}
        routes = [r for r in routes if r['route_id'] in rids]; trips = [t for t in trips if t['route_id'] in rids]; tids = {t['trip_id'] for t in trips}
        rows = [row for row in rows if row[it] in tids]
    if rows is not None:
        with open(st_path, 'w', encoding='utf-8', newline='') as f:
            w = csv.writer(f); w.writerow(hdr); w.writerows(rows)
        used = {row[isd] for row in rows}
    del rows
    stops = [s for s in rd('stops.txt') if s['stop_id'] in used]
    sids = {t['service_id'] for t in trips}; shp = {t.get('shape_id') for t in trips if t.get('shape_id')}
    agencies = [a for a in rd('agency.txt') if C['agencies'] is None or a.get('agency_id') in C['agencies']]
    write('agency.txt', agencies); write('routes.txt', routes, list(dict.fromkeys(k for r in routes for k in r))); write('trips.txt', trips); write('stops.txt', stops)
    for n in ('calendar.txt', 'calendar_dates.txt'):
        if n in z.namelist(): write(n, (r for r in rd(n) if r['service_id'] in sids))
    if 'feed_info.txt' in z.namelist(): write('feed_info.txt', rd('feed_info.txt'))
    if 'shapes.txt' in z.namelist():
        with z.open('shapes.txt') as fh, open(os.path.join(out, 'shapes.txt'), 'w', encoding='utf-8', newline='') as fo:
            r_ = csv.reader(io.TextIOWrapper(fh, encoding='utf-8-sig')); hdr = next(r_); i = hdr.index('shape_id')
            w = csv.writer(fo); w.writerow(hdr)
            for row in r_:
                if row[i] in shp: w.writerow(row)
    log('%s: %d linii, %d kursów, %d przystanków' % (area, len(routes), len(trips), len(stops)))
    if area in ('ham_de', 'ham_s', 'kol_de'): log('%s: odjazdy przeniesione na wspólny peron stacji: %d' % (area, one_platform(out)))


if __name__ == '__main__':
    cut(sys.argv[1], sys.argv[2], sys.argv[3])
