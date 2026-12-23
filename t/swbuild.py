"""Dni szczególne (święta, Wigilia, Sylwester) – funkcje wycięte z build.py na prawdziwym pliku Trójmiasta i danych Krynicy/Muszyny.
curl https://api.zbiorkom.live/api6-open/tricity/gtfs/default → rozpakować do /tmp/gd/tri; python3 t/swbuild.py [RRRRMMDD – udawane „dziś”]
→ /tmp/gd/out (r/*.json, idx.json) i wypis: które dni ma każda linia"""
import os, re, sys, json, io, csv, math, collections, datetime, time, zipfile, shutil, tempfile, urllib.request, concurrent.futures
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0, H)
T = sys.argv[1] if len(sys.argv) > 1 else None; sys.argv = ['build.py']
src = open(H + '/build.py', encoding='utf-8').read()
def cut(a, b): i = src.index(a); return src[i:src.index(b, i)]
g = globals(); HERE = H; OUT = '/tmp/gd/out' + (T or ''); SCR = '/tmp/gd/scr' + (T or ''); shutil.rmtree(SCR, ignore_errors=True); os.makedirs(OUT, exist_ok=True)
shutil.copytree('/tmp/gd/tri', SCR + '/gtfs/x')
R = list(csv.reader(open(SCR + '/gtfs/x/routes.txt', encoding='utf-8')))   # (rodzaj 0 → 900, jak w pliku ZTM)
for r in R[1:]: r[4] = '900' if r[4] == '0' else r[4]
csv.writer(open(SCR + '/gtfs/x/routes.txt', 'w', encoding='utf-8', newline='')).writerows(R)
hd = cut('# representative days', "# ---------------- ZTM Gdańsk ----------------")
if T: hd = hd.replace('TODAY = datetime.date.today()', "TODAY = datetime.datetime.strptime('%s', '%%Y%%m%%d').date()" % T)
exec(re.search(r'^XAREAS = .*$', src, re.M)[0], g); open(SCR + '/ztrips.json', 'w').write('{}'); g['_REG'] = 0
exec(hd, g); street_shapes = lambda *a, **k: None
exec(cut("# ---------------- ZTM Gdańsk ----------------", "# ---------------- ZKM Gdynia ----------------").replace("\nlinie_specjalne(P, 'ztm')", ''), g); n1 = len(ROUTES_OUT)
exec(cut('def fix_dirs', '\nfor rk in list(groups)'), g)
_i = src.index("# ---------------- Krynica-Zdrój and Muszyna: no open"); exec(src[_i:src.index('# ---------------- Nowy Sącz', _i)], g)
_i = src.index('# ---------------- Nowy Sącz'); _j = src.index('\n# ----------------', _i + 10)
try: exec(src[_i:_j], g)
except Exception as e: print('Nowy Sącz – błąd', type(e).__name__, e)
print('dziś', TODAY, 'dni', DAYS)
for r in ROUTES_OUT:
    d = json.load(open(OUT + '/r/' + r['id'] + '.json')); X = {k: v for k, v in d['dates'].items() if k[0] == 'x'}
    c = lambda k: sum(len(x['plans'][x['tp'][k]]) for x in d['dirs'] if k in x['tp'])
    if r['n'] in ('2', '3', '11', '162', 'N1', 'T8') or r['c'] in (['km'], ['ns']) or r['id'][:2] == 'ns': print(r['id'], r['n'], {k: c(k) for k in ('w0', 'f0', 's0', 'h0', 'w1', 's1')}, {k: (v if k[1] == 'n' or v != k[1:] else c(k)) for k, v in X.items()})
G = [json.load(open(OUT + '/r/' + r['id'] + '.json')) for r in ROUTES_OUT[:n1]]
print('Gdańsk: linii', n1, '; z wpisem na dzień:', collections.Counter(k for d in G for k, v in d['dates'].items() if k[0] == 'x' and v == k[1:]).most_common())
json.dump({'days': DAYS, 'weeks': WEEKS, 'opEnd': OPEND, 'stops': STOPS, 'routes': ROUTES_OUT}, open(OUT + '/idx.json', 'w'), ensure_ascii=False)
