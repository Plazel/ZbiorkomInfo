"""Łączenie plików GZM na prawdziwych plikach (/tmp/gz/zip/NN.zip, pobrane z portalu): python3 t/gzmt.py [RRRRMMDD – udawane „dziś”]
→ /tmp/gz/out<data>; dla każdej daty liczba kursów i linii po złączeniu = w pliku źródłowym"""
import sys, os, glob, datetime, collections, csv, time, zipfile, shutil
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); import gzm_gtfs as g
T = sys.argv[1] if len(sys.argv) > 1 else datetime.date.today().strftime('%Y%m%d'); t = datetime.datetime.strptime(T, '%Y%m%d').date()
class D(datetime.date):
    today = classmethod(lambda c: t)
import types; M = types.SimpleNamespace(date=D, datetime=datetime.datetime, timedelta=datetime.timedelta)
g.datetime = M; F = sorted(glob.glob('/tmp/gz/zip/*.zip')); g.resources = lambda: F; g._get = lambda u, *a, **k: open(u, 'rb').read()
O = '/tmp/gz/out' + T; shutil.rmtree(O, ignore_errors=True); a = time.time(); g.build(O); print('czas %.0f s' % (time.time() - a))
rd = lambda n: csv.DictReader(open(O + '/' + n, encoding='utf-8'))
sd = collections.defaultdict(set); [sd[r['service_id']].add(r['date']) for r in rd('calendar_dates.txt')]
N = collections.Counter(); L = collections.defaultdict(set)
for r in rd('trips.txt'):
    for d in sd[r['service_id']]: N[d] += 1; L[d].add(r['route_id'])
S = {}
for f in F:
    z = zipfile.ZipFile(f); v = g._service_days(z); c = collections.Counter(); l = collections.defaultdict(set)
    for r in g._rows(z, 'trips.txt'):
        for d in v[r['service_id']]: c[d] += 1; l[d].add(r['route_id'])
    for d in c: S[d.strftime('%Y%m%d')] = (c[d], len(l[d]))
bad = [(d, N[d], len(L[d]), S.get(d)) for d in S if d >= T and (N[d], len(L[d])) != S[d]]
print({d: (N[d], len(L[d])) for d in sorted(N)}); print('linii razem', len(set().union(*L.values())), '; niezgodne dni:', bad)
