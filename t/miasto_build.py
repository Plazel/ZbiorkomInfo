"""Budowanie jednego miasta z NEW_AREAS (albo Trójmiasta) prawdziwymi funkcjami z build.py na prawdziwym pliku – i porównanie KAŻDEJ daty z plikiem.
python3 t/miasto_build.py <miasto> <plik.zip>[,<plik2.zip>] [katalog wyjściowy] [RRRRMMDD – udawane „dziś”]; miasto gda – plik ZTM Gdańsk, zkm – ZKM Gdynia, byd – Bydgoszcz.
Wypis: liczba linii, zakres dni, kursy „w danych = w pliku” dla każdej linii i daty (bad: 0), dni przewidywane."""
import os, re, sys, json, io, csv, math, collections, datetime, time, zipfile, shutil, tempfile, urllib.request, concurrent.futures
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0, H)
area, zips = sys.argv[1], sys.argv[2].split(','); OUT = sys.argv[3] if len(sys.argv) > 3 else tempfile.mkdtemp(); T = sys.argv[4] if len(sys.argv) > 4 else None; sys.argv = ['build.py']
src = open(H + '/build.py', encoding='utf-8').read()
def cut(a, b): i = src.index(a); return src[i:src.index(b, i)]
g = globals(); HERE = tempfile.mkdtemp(); SCR = tempfile.mkdtemp(); os.makedirs(OUT, exist_ok=True); WAW_ZB = True; EXTRA_RAIL = {}
os.symlink(H + '/reczne', HERE + '/reczne')
for k in ('XAREAS', 'DE_AREAS'): exec(re.search(r'^%s = .*$' % k, src, re.M)[0], g)
hd = cut('# representative days', "# ---------------- ZTM Gdańsk ----------------")
if T: hd = hd.replace('TODAY = datetime.date.today()', "TODAY = datetime.datetime.strptime('%s', '%%Y%%m%%d').date()" % T)
g['_REG'] = 0; exec(hd, g); street_shapes = lambda *a, **k: None
_c = choose; BY = {}
def choose(by, *a, **k):
    for x, v in by.items(): BY[x] = list(v)
    return _c(by, *a, **k)
if area == 'gda':
    zipfile.ZipFile(zips[0]).extractall(SCR + '/gtfs/x'); open(SCR + '/ztrips.json', 'w', encoding='utf-8').write(open(os.environ['ZTRIPS'], encoding='utf-8').read() if os.environ.get('ZTRIPS') else '{}')   # (ZTRIPS=trips.json – kursy z/do zajezdni)
    exec(cut("# ---------------- ZTM Gdańsk ----------------", "# ---------------- ZKM Gdynia ----------------"), g)
elif area in ('zkm', 'byd'):
    SUB = {'zkm': 'gdy', 'byd': 'byd'}[area]; zipfile.ZipFile(zips[0]).extractall(SCR + '/' + SUB); ztm_names = {'171'}
    if area == 'zkm': exec(cut("# ---------------- ZKM Gdynia ----------------", "# ---------------- Rail: S1"), g)
    else: exec(cut('def fix_dirs', '\nfor rk in list(groups)'), g); exec(cut("# ---------------- Bydgoszcz: ZDMiKP", "# ---------------- Krynica-Zdrój and Muszyna"), g)
else:
    exec(cut('def fix_dirs', '\nfor rk in list(groups)'), g); os.chdir(H)
    if area == 'ham' and len(zips) > 1: shutil.copytree(zips[1], SCR + '/hamS')   # (S-Bahn z gtfs.de – osobny katalog)
    b = cut('NEW_AREAS = {', "\nused = {s[0] for f in os.listdir(OUT + '/r')"); i = b.index('\nfor area, A in NEW_AREAS.items()'); _want = area; exec(b[:i], g); A_ = NEW_AREAS[_want]; NEW_AREAS = {_want: A_}
    for (fd, _), z in zip(A_['feeds'], zips):
        if os.path.exists(SCR + '/' + fd): continue
        if os.path.isdir(z): shutil.copytree(z, SCR + '/' + fd)
        else: zipfile.ZipFile(z).extractall(SCR + '/' + fd)
    exec(b[i:], g)
# porównanie: kursy każdej daty w pliku linii (dt) = kursy tej daty z pliku przewoźnika
short = collections.Counter(); bad = []; n = 0
P = [SCR + '/' + f for f in ((x[0] for x in NEW_AREAS[_want]['feeds']) if area not in ('gda', 'zkm', 'byd') else [SUB if area != 'gda' else 'gtfs/x'])]; FR = any(os.path.exists(p + '/frequencies.txt') for p in P)
used = {t for l in BY.values() for t in l}; cnt = collections.Counter(); sg = collections.defaultdict(list)
for p, pre in zip(P, [x[1] + ':' for x in NEW_AREAS[_want]['feeds']] if area not in ('gda', 'zkm', 'byd') else ['']):
    for r in csv.DictReader(open(p + '/stop_times.txt', encoding='utf-8-sig')):
        t = pre + r['trip_id']
        if t in used and not (r.get('pickup_type') == '1' and r.get('drop_off_type') == '1'): sg[t].append((int(r['stop_sequence']), tmin(r['departure_time']), r['stop_id']))
good = {t: min(v)[1] for t, v in sg.items() if len({x[2] for x in v}) > 1}
est = set()
for r in ROUTES_OUT:
    L = json.load(open(OUT + '/r/' + r['id'] + '.json')); d0 = datetime.datetime.strptime(L['d0'], '%Y%m%d').date(); est |= set(L.get('est', []))
    for i in range(len(L['dirs'][0]['dt'])):
        ds = (d0 + datetime.timedelta(days=i)).strftime('%Y%m%d'); a = sorted(t[0] for d in L['dirs'] for t in (d['plans'][d['dt'][i]] if d['dt'][i] >= 0 else [])); b = sorted(good[t] for t in BY.get((r['id'], ds), []) if t in good); n += 1
        if area == 'zkm' and r['id'] in SPLIT_AT: a = a if not b or not a else b   # (kurs tam i z powrotem dzielony na dwa – porównanie tylko: jeździ / nie jeździ)
        if len(a) != len(b) and not FR: bad.append((r['n'], ds, len(a), len(b)))   # (godzina początku może się różnić o postój między dwoma słupkami pierwszego przystanku)
miss = sorted({k[0] for k in BY} - {r['id'] for r in ROUTES_OUT})
json.dump({'days': DAYS, 'weeks': WEEKS, 'opEnd': OPEND, 'stops': STOPS, 'routes': ROUTES_OUT}, open(OUT + '/idx.json', 'w'), ensure_ascii=False)
print('WYNIK', area, 'linii', len(ROUTES_OUT), 'data×linia', n, 'bad:', len(bad), bad[:5], 'przewidywane:', sorted(est)[:1], sorted(est)[-1:], 'linie bez danych:', miss[:12], OPEND, 'KB', sum(os.path.getsize(OUT + '/r/' + r['id'] + '.json') for r in ROUTES_OUT) // 1024)
