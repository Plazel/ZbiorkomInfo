"""Kierunki kursów: orient_dirs z build.py na prawdziwym pliku GTFS przewoźnika.
python3 t/kier.py plik.zip [linia,linia] → ile kursów zmieniono, kontrola (dla każdej zmiany), rozkład kierunków wybranych linii"""
import ast, collections, csv, io, os, sys, zipfile
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = open(H + '/build.py', encoding='utf-8').read(); STOPS = {}
exec(next(ast.get_source_segment(src, n) for n in ast.parse(src).body if getattr(n, 'name', '') == 'orient_dirs'))
z = zipfile.ZipFile(sys.argv[1]); show = set(sys.argv[2].split(',')) if len(sys.argv) > 2 else set()
def rd(f): return csv.DictReader(io.TextIOWrapper(z.open(next(n for n in z.namelist() if n.split('/')[-1] == f)), encoding='utf-8-sig'))
R = {x['route_id']: x['route_short_name'] for x in rd('routes.txt') if x['route_type'] != '2'}
import re
for x in rd('stops.txt'): STOPS[x['stop_id']] = [re.sub(r'\s+\S*\d+$', '', x['stop_name'])]
T = {x['trip_id']: x for x in rd('trips.txt') if x['route_id'] in R}; st = collections.defaultdict(list)
for x in rd('stop_times.txt'):
    if x['trip_id'] in T: st[x['trip_id']].append((int(x['stop_sequence']), x['stop_id']))
G = collections.defaultdict(list)
for t, v in st.items(): v.sort(); G[T[t]['route_id']].append(('w0', 0, T[t].get('direction_id') or '0', [(s,) for _, s in v]))
tot = {}
for r, tl in G.items():
    o, n = orient_dirs(tl); assert len(o) == len(tl)
    if n: tot[R[r]] = '%d/%d' % (n, len(tl))
    if R[r] in show:
        for k, c in sorted(collections.Counter((i[2], STOPS[i[3][0][0]][0], STOPS[i[3][-1][0]][0]) for i in o).items()): print(R[r], c, *k)
print('zmienione linie', len(tot), 'z', len(G), tot)
