"""Nowy Sącz: podwójne wpisy „granica …” łączone w jeden, reszta przystanków kursu bez zmian (prawdziwe linie z serwisu MPK).
python3 t/nsgran.py [numery linii]"""
import ast, re, os, sys, json, time, urllib.request, collections, concurrent.futures, datetime
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); src = open(H + '/build.py', encoding='utf-8').read()
exec(src[src.index("NS_API = '"):src.index("try: NSA = ns_get")], globals())
A = ns_get('/active'); W = sys.argv[1:] or ['1', '10', '11', '2', '24']; A['lines'] = [L for L in A['lines'] if L['name'] in W]
blk = src[src.index('    nsname = lambda n'):src.index("    # streets between stops\n", src.index('    nsname = lambda n'))]
def run(code):
    g = {k: globals()[k] for k in ('re', 'collections', 'datetime', 'concurrent', 'ns_get')}
    g.update(NSA=A, STOPS={}, DAYS={'w0': '20261228'}, hol=set(), SPEC_WIN=[], WINDOW_DAYS=0, TODAY=datetime.date(2026, 12, 28))
    pre = re.search(r'^    WDK = .*$', src, re.M); exec((pre[0].strip() + '\n') if pre else '', g); exec('if 1:\n' + code, g); return g
new = run(blk); old = run('\n'.join(l for l in blk.split('\n') if "startswith('granica ')" not in l))
for rk in old['groups']:
    n = dup = bad = 0
    for x, y in zip(old['groups'][rk], new['groups'][rk]):
        S = old['STOPS']; q = [r for i, r in enumerate(x[3]) if not (i and S[r[0]][0].startswith('granica') and S[x[3][i - 1][0]][0] == S[r[0]][0])]
        n += 1; dup += len(x[3]) - len(y[3]); bad += q != y[3]
    print(rk, 'kursy', n, '= ', len(new['groups'][rk]), 'usunięte drugie wpisy granicy', dup, 'różnice poza granicą', bad)
