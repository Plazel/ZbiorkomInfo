"""GZM: portal w trakcie publikowania + poprzednia kopia. /tmp/gz/zip – pełny zbiór; „portal” = N pierwszych plików z dniami od dziś, kopia = wynik pełnego
python3 t/gzmprev.py RRRRMMDD [N] – kursy i linie każdego dnia mają być takie jak przy pełnym zbiorze; drugi przebieg z kopią z pierwszego"""
import sys, os, glob, datetime, collections, csv, shutil, types, zipfile
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); import gzm_gtfs as g
T = sys.argv[1]; N = int(sys.argv[2]) if len(sys.argv) > 2 else 3; t = datetime.datetime.strptime(T, '%Y%m%d').date()
class D(datetime.date):
    today = classmethod(lambda c: t)
g.datetime = types.SimpleNamespace(date=D, datetime=datetime.datetime, timedelta=datetime.timedelta)
F = [f for f in sorted(glob.glob('/tmp/gz/zip/*.zip')) if any(d >= t for d in g._days(zipfile.ZipFile(f)))]; g._get = lambda u, *a, **k: open(u, 'rb').read()
def run(files, name, prev=None):
    O = '/tmp/gz/pv_' + name; shutil.rmtree(O, ignore_errors=True); g.resources = lambda: files; g.build(O, prev=prev)
    rd = lambda n: csv.DictReader(open(O + '/' + n, encoding='utf-8')); sd = collections.defaultdict(set); [sd[r['service_id']].add(r['date']) for r in rd('calendar_dates.txt')]
    c = collections.Counter(); l = collections.defaultdict(set); ids = []
    for r in rd('trips.txt'):
        ids.append(r['trip_id'])
        for d in sd[r['service_id']]: c[d] += 1; l[d].add(r['route_id'])
    assert len(ids) == len(set(ids)), 'powtórzone trip_id'
    z = O + '.zip'
    with zipfile.ZipFile(z, 'w', zipfile.ZIP_DEFLATED, compresslevel=1) as w: [w.write(O + '/' + f, f) for f in os.listdir(O)]
    print(name, 'typy linii', collections.Counter(r['route_type_1'] for r in rd('routes.txt'))); return {d: (c[d], len(l[d])) for d in sorted(c)}, len(set().union(*l.values())), z
A, na, za = run(F, 'pelny' + T); B, nb, zb = run(F[:N], 'czesc' + T, za); C, nc, _ = run(F[:N + 1], 'dalej' + T, zb)
print('linii: pełny %d, część+kopia %d, kolejny %d' % (na, nb, nc)); print('dni', len(A), len(B), len(C), 'niezgodne:', [(d, A[d], B.get(d), C.get(d)) for d in A if not A[d] == B.get(d) == C.get(d)])
