#!/usr/bin/env python3
"""Czcionki strony (fonts/*.woff2, zmienne) → pliki TTF aplikacji: osobne grubości, łacina z rozszerzeniami.
Użycie: pip install fonttools brotli; python3 android/narzedzia/czcionki.py  (z katalogu repozytorium)"""
import os, tempfile
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from fontTools import merge
OUT = 'android/app/src/main/res/font'
os.makedirs(OUT, exist_ok=True)
for src, name in (('roboto', 'roboto'), ('robotoc', 'roboto_condensed')):
    for w in ((400, 500, 700) if src == 'roboto' else (400, 600)):
        parts = []
        with tempfile.TemporaryDirectory() as t:
            for p in ('latin', 'latin-ext', 'symbols') if src == 'roboto' else ('latin', 'latin-ext'):
                f = TTFont(f'fonts/{src}-{p}.woff2'); f.flavor = None
                ax = {a.axisTag: (w if a.axisTag == 'wght' else a.defaultValue) for a in f['fvar'].axes}
                if src == 'robotoc' and 'wdth' in ax: ax['wdth'] = max(75, next(a.minValue for a in f['fvar'].axes if a.axisTag == 'wdth'))
                f = instancer.instantiateVariableFont(f, ax)
                for tag in ('GSUB', 'GDEF', 'STAT', 'HVAR', 'MVAR', 'avar', 'hdmx', 'VDMX', 'LTSH', 'fpgm', 'prep', 'cvt ', 'gasp'):
                    if tag in f: del f[tag]
                if 'glyf' in f:
                    for g in f['glyf'].glyphs.values(): g.expand(f['glyf']); g.removeHinting()
                if p == 'symbols' and 'GPOS' in f: del f['GPOS']
                fn = f'{t}/{p}.ttf'; f.save(fn); parts.append(fn)
            m = merge.Merger().merge(parts)
        m.save(f'{OUT}/{name}_{w}.ttf')
        print(name, w, os.path.getsize(f'{OUT}/{name}_{w}.ttf'), len(m.getBestCmap()), all(ord(c) in m.getBestCmap() for c in 'ąćęłńóśźżĄŻ„”–…áčěřšžäöüßåøæő'))
