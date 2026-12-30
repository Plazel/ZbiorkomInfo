#!/usr/bin/env python3
"""data/pliki.json – odcisk i wielkość każdego pliku danych, którego używa aplikacja na Androida (rozkłady, spisy, mapy, sieć piesza, schematy).
Aplikacja po uruchomieniu pobiera tylko ten spis i z niego wie, które pliki się zmieniły: GitHub Pages po każdym wdrożeniu nadaje nowy ETag wszystkim plikom,
także niezmienionym, więc bez spisu pobierałaby wszystko od nowa. Woła go build.py na końcu; po ręcznej poprawce danych: python3 pliki.py [data]"""
import glob, hashlib, json, os, sys

WZORY = ('ix/*.json', 'rp/*.json', 'rt/*.json', 'map.json', 'map_*.json', 'walk/*.json', 'schemat/*_*.json', 'byd_live.json', 'miasta.json')

def build(out):
    P = {}
    for w in WZORY:
        for f in glob.glob(os.path.join(out, w)):
            b = open(f, 'rb').read()
            if b: P[os.path.relpath(f, out).replace(os.sep, '/')] = [hashlib.sha1(b).hexdigest()[:12], len(b)]
    try: g = json.load(open(os.path.join(out, 'index.json'), encoding='utf-8')).get('generated')
    except (OSError, ValueError): g = None
    t = os.path.join(out, 'pliki.json.tmp')
    with open(t, 'w', encoding='utf-8') as f: json.dump({'generated': g, 'pliki': dict(sorted(P.items()))}, f, ensure_ascii=False, separators=(',', ':'))
    os.replace(t, os.path.join(out, 'pliki.json')); return len(P)

if __name__ == '__main__': print('Spis plików dla aplikacji:', build(sys.argv[1] if len(sys.argv) > 1 else 'data'))
