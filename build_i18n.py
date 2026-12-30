#!/usr/bin/env python3
"""Writes the interface translations (i18n_src.py) into index.html, between the I18N markers.
Usage: python build_i18n.py"""
import json, os, re
from i18n_src import ROWS, WEEKDAYS, PHRASES
from i18n_nlno import NLNO, WEEKDAYS_NLNO

HERE = os.path.dirname(os.path.abspath(__file__))
LANGS = ['en', 'de', 'sk', 'cs']
D = {l: {} for l in LANGS}
for row in ROWS:
    pl = row[0]
    for i, l in enumerate(LANGS):
        D[l][pl] = row[i + 1]
zle = [p[0] for p in PHRASES if ' ' not in p[0].strip()]
if zle:
    raise SystemExit('PHRASES tylko kilkuwyrazowe, pojedyncze słowa do ROWS: %s' % zle)
PH = {l: [[p[0], p[i + 1]] for p in PHRASES] for i, l in enumerate(LANGS)}
# Dutch and Norwegian from i18n_nlno.py (a phrase missing there: English on the page)
for j, l in enumerate(('nl', 'no')):
    D[l] = {pl: v[j] for pl, v in NLNO.items()}
    PH[l] = [[p[0], NLNO[p[0]][j]] for p in PHRASES if p[0] in NLNO]
WEEKDAYS = dict(WEEKDAYS, **WEEKDAYS_NLNO)
# słowniki języków w osobnych plikach i18n/<język>.json, wczytywanych dopiero przy wybranym języku (po polsku – wcale);
# na stronie tylko nazwy dni tygodnia i puste miejsca na słowniki
os.makedirs(os.path.join(HERE, 'i18n'), exist_ok=True)
for l in D:
    with open(os.path.join(HERE, 'i18n', l + '.json'), 'w', encoding='utf-8') as f:
        json.dump({'d': D[l], 'ph': PH[l]}, f, ensure_ascii=False, separators=(',', ':'))
js = 'const I18N=' + json.dumps({'d': {}, 'wd': WEEKDAYS, 'ph': {}}, ensure_ascii=False, separators=(',', ':')) + ';'
p = os.path.join(HERE, 'index.html')
s = open(p, encoding='utf-8').read()
s = re.sub(r'/\*I18N\*/.*?/\*/I18N\*/', lambda m: '/*I18N*/' + js + '/*/I18N*/', s, flags=re.S)
open(p, 'w', encoding='utf-8').write(s)
print('I18N:', len(ROWS), 'phrases')
# te same słowniki z tekstami aplikacji na Androida (i18n_app.txt)
import i18n_app
i18n_app.main()
