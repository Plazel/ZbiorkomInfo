# Wbudowuje tłumaczenia interfejsu NetworkMakera (nm_i18n_src.py) w networkmaker/index.html – między znacznikami /*NMI18N*/ … /*NMI18N_END*/
import json, re
from nm_i18n_src import T
from nm_i18n_nlno import NLNO
D = {l: {} for l in ('en', 'de', 'sk', 'cs')}
for pl, en, de, sk, cs in T:
    for l, v in zip(('en', 'de', 'sk', 'cs'), (en, de, sk, cs)):
        D[l][pl] = v
for j, l in enumerate(('nl', 'no')):
    D[l] = {pl: v[j] for pl, v in NLNO.items()}
js = '/*NMI18N*/const NMI18N=' + json.dumps(D, ensure_ascii=False, separators=(',', ':')) + ';/*NMI18N_END*/'
p = 'networkmaker/index.html'
s = open(p, encoding='utf-8').read()
if '/*NMI18N*/' in s:
    s = re.sub(r'/\*NMI18N\*/.*?/\*NMI18N_END\*/', lambda m: js, s, count=1, flags=re.S)
else:
    raise SystemExit('brak znacznika /*NMI18N*/ w networkmaker/index.html')
open(p, 'w', encoding='utf-8').write(s)
print('NetworkMaker: %d tekstów' % len(T))
