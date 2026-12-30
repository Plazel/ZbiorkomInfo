#!/usr/bin/env python3
"""Słowniki aplikacji na Androida: słowniki strony (i18n/<język>.json) + teksty samej aplikacji (i18n_app.txt)
→ android/app/src/main/assets/jezyki/<język>.json. Woła go build_i18n.py; można też osobno: python3 i18n_app.py"""
import json, os, re
from i18n_src import WEEKDAYS
from i18n_nlno import WEEKDAYS_NLNO

HERE = os.path.dirname(os.path.abspath(__file__))
LANGS = ['en', 'de', 'sk', 'cs', 'nl', 'no']
# data słownie: „wtorek, 5 stycznia” (kolejność i kropki jak w Intl.DateTimeFormat przeglądarki, którego używa strona)
MONTHS = {
    'en': 'January February March April May June July August September October November December',
    'de': 'Januar Februar März April Mai Juni Juli August September Oktober November Dezember',
    'sk': 'januára februára marca apríla mája júna júla augusta septembra októbra novembra decembra',
    'cs': 'ledna února března dubna května června července srpna září října listopadu prosince',
    'nl': 'januari februari maart april mei juni juli augustus september oktober november december',
    'no': 'januar februar mars april mai juni juli august september oktober november desember'}
DATE = {'en': '{w} {n} {m}', 'de': '{w}, {n}. {m}', 'sk': '{w} {n}. {m}', 'cs': '{w} {n}. {m}', 'nl': '{w} {n} {m}', 'no': '{w} {n}. {m}'}


def rows():
    with open(os.path.join(HERE, 'i18n_app.txt'), encoding='utf-8') as f:
        for i, l in enumerate(f, 1):
            l = l.rstrip('\n')
            if not l.strip() or l.startswith('#'):
                continue
            r = l.split('|')
            if len(r) != 7 or not all(r):
                raise SystemExit(f'i18n_app.txt, wiersz {i}: potrzebne 7 kolumn')
            z = [re.findall(r'\{[ndg]?\}', x) for x in r]
            if any(x != z[0] for x in z):
                raise SystemExit(f'i18n_app.txt, wiersz {i}: inne miejsca {{}} w tłumaczeniu')
            yield r


def main():
    R = list(rows())
    wd = dict(WEEKDAYS, **WEEKDAYS_NLNO)
    out = os.path.join(HERE, 'android/app/src/main/assets/jezyki')
    os.makedirs(out, exist_ok=True)
    for j, l in enumerate(LANGS):
        with open(os.path.join(HERE, 'i18n', l + '.json'), encoding='utf-8') as f:
            S = json.load(f)
        d = dict(S['d'])
        if l in ('nl', 'no'):   # tekst bez tłumaczenia: po angielsku, jak na stronie
            with open(os.path.join(HERE, 'i18n', 'en.json'), encoding='utf-8') as f:
                d = {**json.load(f)['d'], **d}
        w = []
        for r in R:
            if '{' in r[0]:
                w.append([r[0], r[j + 1]])
            else:
                d.setdefault(r[0], r[j + 1])   # ten sam tekst na stronie ma pierwszeństwo – jedno słownictwo
        with open(os.path.join(out, l + '.json'), 'w', encoding='utf-8') as f:
            json.dump({'d': d, 'w': w, 'ph': S['ph'], 'wd': wd[l], 'mc': MONTHS[l].split(), 'data': DATE[l]}, f, ensure_ascii=False, separators=(',', ':'))
    print('aplikacja:', len(R), 'tekstów')


if __name__ == '__main__':
    main()
