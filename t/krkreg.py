"""Linie regionalne Krakowa (build.py, blok „Kraków: pozostałe linie regionalne”) na prawdziwym pliku kolej_zb – bez całego budowania.
python3 kolej_zb.py /tmp/kz/k.zip; unzip do /tmp/kz/tr; python3 t/krkreg.py  →  /tmp/kz/out (r/*.json) i /tmp/kz/routes.json"""
import os, re, sys, json, io, csv, math, collections, datetime, time, zipfile, shutil, tempfile
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); sys.path.insert(0, H); sys.argv = ['build.py']
src = open(H + '/build.py', encoding='utf-8').read()
def cut(a, b): i = src.index(a); return src[i:src.index(b, i)]
g = globals(); HERE = H; OUT = '/tmp/kz/out'; SCR = '/tmp/kz'; os.makedirs(OUT, exist_ok=True)
exec(re.search(r'^XAREAS = .*$', src, re.M)[0], g)
exec(cut('# representative days', "# ---------------- ZTM Gdańsk ----------------"), g)
P = '/tmp/kz/tr'
exec(cut('EXTRA_RAIL = collections', 'try:\n    # Warszawa: Koleje Mazowieckie'), g)
for r in ROUTES_OUT:
    d = json.load(open(OUT + '/r/' + r['id'] + '.json'))
    print(r['id'], r['n'], r['k'], r['op'], r['c'], r['ends'], [(x['from'], x['head'], len(x['stops']), len(x['pats'])) for x in d['dirs']])
json.dump({'routes': ROUTES_OUT, 'stops': STOPS}, open('/tmp/kz/routes.json', 'w'), ensure_ascii=False)
S = [v for v in STOPS.values()]; print(len(S), 'stacji; Kraków Główny:', sorted(v[1] for v in S if v[0] == 'Kraków Główny'))
