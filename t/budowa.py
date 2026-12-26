"""Całe budowanie (prawdziwy build.py) na plikach z dysku – bez sieci, z dowolną datą i z zepsutymi źródłami:
  python3 -u t/budowa.py ŹRÓDŁA KATALOG [--dzis=RRRRMMDDGGMM] [--miasta=waw,poz] [--bez=poz,wro] [--stare] [--zepsuj="ZTM Lublin"] [-- opcje build.py]
ŹRÓDŁA: <klucz z SOURCES>.zip, <klucz>_alt.zip, ztrips.json, rv.zip, skmw.zip, wkd.zip, katalogi poz_all/, gzm/, fl/ (rozpakowane GTFS), ns_active.json, ns_lines.json ({nazwa linii: dane}).
KATALOG: kopia repozytorium (tworzona przy pierwszym uruchomieniu; wynik w KATALOG/data). --bez – źródło nie odpowiada; --miasta – z miast NEW_AREAS tylko te
(pozostałe „nieudane” – zostają z poprzednich danych); --stare – nie czyścić cache/zrodla z poprzedniego uruchomienia. --zepsuj – co ósmy kurs przewoźnika usunięty
z ułożonych danych tuż przed kontrolą (ma wrócić do poprzednich danych). Bez sieci: podkład, ulice i schematy pomijane."""
import datetime, json, os, shutil, sys, urllib.request, urllib.error
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); A = [a for a in sys.argv[1:] if not a.startswith('--')]; O = dict(a[2:].partition('=')[::2] for a in sys.argv[1:] if a.startswith('--') and a != '--')
T_SRC, K = (os.path.abspath(a) for a in A[:2])
if not os.path.exists(K + '/build.py'): shutil.copytree(H, K, ignore=lambda d, n: [x for x in n if x in ('.git', '__pycache__', 'cache', 'node_modules') or d == H and x == 't'], dirs_exist_ok=True)
else:
    for f in os.listdir(H):
        if f.endswith('.py'): shutil.copy2(os.path.join(H, f), K)
    for f in ('krynica_muszyna.json', 'km_dodatkowe.json', 'km_dni.json', 'linie_specjalne.json', 'ns_zmiany.json', 'polozenia.json'): shutil.copy2(H + '/reczne/' + f, K + '/reczne')
if 'stare' not in O: shutil.rmtree(K + '/cache/zrodla', ignore_errors=True)
os.makedirs(K + '/cache', exist_ok=True)
if os.path.isdir(T_SRC + '/fl') and 'fl' not in O.get('bez', '').split(','):
    shutil.copytree(T_SRC + '/fl', K + '/cache/fl', dirs_exist_ok=True); open(K + '/cache/fl/zrodlo.txt', 'w').write('sh+reg2'); os.utime(K + '/cache/fl/stop_times.txt')
if O.get('dzis'):   # (udawana data we wszystkich modułach; godzina od podanej, płynie dalej)
    import time; _T = datetime.datetime.strptime(O['dzis'].ljust(12, '0'), '%Y%m%d%H%M'); _t0 = time.monotonic(); _dt, _d = datetime.datetime, datetime.date
    class DT(_dt):
        @classmethod
        def now(c, tz=None): q = _T + datetime.timedelta(seconds=time.monotonic() - _t0); return c(q.year, q.month, q.day, q.hour, q.minute, q.second)
    class DD(_d):
        @classmethod
        def today(c): q = DT.now(); return c(q.year, q.month, q.day)
    datetime.datetime, datetime.date = DT, DD
def bez_sieci(*a, **k): raise urllib.error.URLError('budowanie bez sieci (test)')
urllib.request.urlopen = bez_sieci; import time; time.sleep = lambda s: None
os.chdir(K); sys.path.insert(0, K); T_BEZ = set(filter(None, O.get('bez', '').split(',')))
s = open(K + '/build.py', encoding='utf-8').read()
def Z(a, b):
    global s
    assert s.count(a) == 1, (s.count(a), a); s = s.replace(a, b)
def lokalnie(url, dest):
    n = next((k for k, u in SOURCES.items() if u == url), None) or next((k + '_alt' for k, u in SOURCES_ALT.items() if u == url), None)
    n = n or ('skmw' if url.endswith('gtfs/SKM') else 'wkd' if url.endswith(('gtfs/WKD', 'wkd.zip')) else 'rv' if 'rv_free' in url else None)
    f = '%s/%s.%s' % (T_SRC, n, 'json' if n == 'ztrips' else 'zip')
    if n is None or n in T_BEZ or n.replace('_alt', '') in T_BEZ or not os.path.exists(f): raise urllib.error.URLError('brak w teście: %s' % (n or url))
    shutil.copyfile(f, dest)
i = s.index('def fetch(url, dest):'); j = s.index('\n# a source that cannot be fetched'); s = s[:i] + 'fetch = lokalnie\n' + s[j:]
Z("try: poz_all(os.path.join(SCR, 'poz'))", "try: (shutil.rmtree(SCR + '/poz', ignore_errors=True), shutil.copytree(T_SRC + '/poz_all', SCR + '/poz')) if 'poz' not in T_BEZ else None")
Z("try: SOURCES['ham'] = de_miasta.hvv_url()", "try: SOURCES['ham'] = 'test:ham'")
Z("import flensburg_gtfs; SOURCES['sh'] = flensburg_gtfs.current_url()", "SOURCES['sh'] = 'test:sh'")
Z("        gzm_gtfs.build(os.path.join(SCR, 'gzm'), rt_dir=os.path.join(SCR, 'gzm_rt'), prev=_gk)", "        if 'gzm' in T_BEZ: bez_sieci()\n        shutil.copytree(T_SRC + '/gzm', SCR + '/gzm')")
T_NS = None
def ns_plik(path):
    global T_NS
    if 'ns' in T_BEZ: bez_sieci()
    A_ = json.load(open(T_SRC + '/ns_active.json', encoding='utf-8'))
    if path == '/active': return A_
    if path == '': return [A_, dict(A_, id=A_['id'] + 1, valid_from='2027-01-01', is_delete=0)]
    if T_NS is None: T_NS = {(v[1] if isinstance(v, list) else v)['id']: v[1] if isinstance(v, list) else v for v in json.load(open(T_SRC + '/ns_lines.json', encoding='utf-8')).values()}
    return T_NS[int(path.rsplit('/', 1)[1])]
Z("try: NSA = ns_get('/active')", "ns_get = ns_plik\ntry: NSA = ns_get('/active')")
if 'miasta' in O: Z("for area, A in NEW_AREAS.items():\n    try:\n", "for area, A in NEW_AREAS.items():\n    try:\n        if area not in %r: raise ValueError('pominięte w teście')\n" % (O['miasta'].split(','),))
if 'zepsuj' in O: Z("KONTROLA = kontrola.wszystkie(", '''for _r in ROUTES_OUT:
    if _r['op'] == %r:
        _f = OUT + '/r/' + _r['id'] + '.json'; _L = json.load(open(_f, encoding='utf-8'))
        for _d in _L['dirs']: _d['plans'] = [[t for i, t in enumerate(p) if i %% 8] for p in _d['plans']]
        json.dump(_L, open(_f, 'w', encoding='utf-8'))
KONTROLA = kontrola.wszystkie(''' % O['zepsuj'])
sys.argv = ['build.py', K + '/data'] + (sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else [])
__file__ = K + '/build.py'   # (te same zmienne globalne – lokalnie() czyta SOURCES budowania)
exec(compile(s, __file__, 'exec'), globals())
