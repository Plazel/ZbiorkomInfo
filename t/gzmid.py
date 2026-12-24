"""GZM: linie o oznaczeniach różniących się tylko znakiem (tramwaj T13, autobus zastępczy T-13) mają osobne pliki – blok miast z build.py
tylko dla GZM, na scalonym pliku (katalog GTFS z gzm_gtfs.build). python3 t/gzmid.py KATALOG_GTFS [linie, domyślnie T13,T-13]"""
import os, re, sys, json, io, csv, math, collections, datetime, time, zipfile, shutil, urllib.request, concurrent.futures
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0, H)
SRC = sys.argv[1]; LN = (sys.argv[2] if len(sys.argv) > 2 else 'T13,T-13').split(','); sys.argv = ['build.py']
src = open(H + '/build.py', encoding='utf-8').read(); g = globals(); HERE = H
def cut(a, b): i = src.index(a); return src[i:src.index(b, i)]
W = os.environ.get('TMPDIR', '/tmp') + '/gzmid'; shutil.rmtree(W, ignore_errors=True); OUT = W + '/out'; SCR = W + '/scr'; os.makedirs(OUT); os.makedirs(SCR + '/gzm')
rows = lambda f: csv.DictReader(open(SRC + '/' + f, encoding='utf-8-sig'))
rid = {r['route_id'] for r in rows('routes.txt') if r['route_short_name'] in LN}; tid = {r['trip_id'] for r in rows('trips.txt') if r['route_id'] in rid}
def put(f, ok):
    r = rows(f); w = csv.DictWriter(open(SCR + '/gzm/' + f, 'w', encoding='utf-8', newline=''), r.fieldnames); w.writeheader(); w.writerows(x for x in r if ok(x))
put('routes.txt', lambda x: x['route_id'] in rid); put('trips.txt', lambda x: x['trip_id'] in tid); put('stop_times.txt', lambda x: x['trip_id'] in tid)
for f in ('stops.txt', 'calendar_dates.txt'): put(f, lambda x: True)
exec(re.search(r'^XAREAS = .*$', src, re.M)[0], g); g['_REG'] = 0
exec(cut('# representative days', '# ---------------- ZTM Gdańsk ----------------'), g); street_shapes = lambda *a, **k: None
exec(cut('def fix_dirs', '\nfor rk in list(groups)'), g)
EXTRA_RAIL = {}; REQ_NAMED = set()
exec(cut('# ---------------- Poznań, Kraków, Warszawa: city GTFS feeds', '\nfor area, A in NEW_AREAS.items():'), g); NEW_AREAS = {'gzm': NEW_AREAS['gzm']}
try: exec(cut('\nfor area, A in NEW_AREAS.items():\n    try:\n        if area in', '# ---------------- second pass'), g)
except FileNotFoundError as e: print('(dalej, za liniami miasta:', os.path.basename(e.filename or ''), '– pominięte)')
for r in ROUTES_OUT:
    d = json.load(open(OUT + '/r/' + r['id'] + '.json'))
    c = lambda k: sum(len(x['plans'][x['tp'][k]]) for x in d['dirs'] if k in x['tp'])
    print(r['id'], r['n'], r['t'], r['ends'] if 'ends' in r else '', {k: c(k) for k in sorted({k for x in d['dirs'] for k in x['tp']})}, d.get('dates'))
