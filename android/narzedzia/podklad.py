#!/usr/bin/env python3
"""Styl podkładu mapy aplikacji: OpenFreeMap (positron/dark) z polskimi nazwami, bez rzeźby terenu. Użycie: python3 -I android/narzedzia/podklad.py KATALOG_ZE_STYLAMI
(pliki positron.json i dark.json z https://tiles.openfreemap.org/styles/)"""
import json, sys, os
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets')
for n, o in (('positron', 'mapa_jasna'), ('dark', 'mapa_ciemna')):
    s = json.load(open(os.path.join(sys.argv[1], n + '.json'), encoding='utf-8')); s['sources'].pop('ne2_shaded', None); L = []
    for l in s['layers']:
        if l.get('source') == 'ne2_shaded' or l['id'].startswith(('highway-shield', 'road_shield', 'airport')): continue
        t = l.get('layout', {}).get('text-field')
        if t is not None and 'name' in json.dumps(t): l['layout']['text-field'] = ['coalesce', ['get', 'name:pl'], ['get', 'name:latin'], ['get', 'name']]
        if l.get('layout', {}).get('text-font') == [] : l['layout'].pop('text-font')
        L.append(l)
    s['layers'] = L; json.dump(s, open(os.path.join(OUT, o + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':')); print(o, len(L))
