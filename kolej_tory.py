"""Przebieg pociągów po torach dla linii, których dane nie mają kształtu trasy (pliki przewoźników z zbiorkom.live nie mają
shapes.txt – wcześniej kształty dawał plik z mkuran.pl). Między każdą parą kolejnych stacji droga po torach z OpenStreetMap
(kafelki OpenFreeMap, jak w drogi.py, tylko klasy rail/transit). Wynik każdej pary zapamiętany w reczne/kolej_tory.json –
kolejne aktualizacje liczą tylko nowe pary.
"""
import json, math, os
import basemap, drogi, dopasuj

HERE = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(HERE, 'reczne', 'kolej_tory.json')
VERSION = 1
_cache = None
_tiles = {}
_f0 = basemap.fetch
# (budowanie 16.12 zawieszone na godziny: po zmianie rozkładu 13.12 doszły nowe pary stacji, w tym odległe (pociągi pospieszne bez
#  postojów) – ramka kafelków rośnie z odległością (setki/tysiące kafelków z14, każdy do 4×60 s), a przerwane budowanie nie zapisywało
#  pamięci, więc każde kolejne zaczynało od nowa. Teraz: pary dalej niż MAX_D – prosto (bez zapamiętania), łączny czas nowych par
#  ograniczony (BUDGET – reszta w następnym budowaniu), pamięć zapisywana co kilka par)
import time
MAX_D = 30000
BUDGET = 12 * 60
_t_used = 0.0
_n_new = 0


def _fetch(url):   # (kafelki pobierane raz na całe budowanie – sąsiednie pary stacji dzielą kafelki)
    if url not in _tiles: _tiles[url] = _f0(url)
    return _tiles[url]


def _load():
    global _cache
    if _cache is None:
        try: _cache = json.load(open(CACHE, encoding='utf-8'))
        except Exception: _cache = {}
        if _cache.get('_v') != VERSION: _cache = {'_v': VERSION}
    return _cache


def save():
    if _cache is not None: json.dump(_cache, open(CACHE, 'w', encoding='utf-8'), separators=(',', ':'))


def _key(a, b): return '%.5f,%.5f|%.5f,%.5f' % (a[0], a[1], b[0], b[1])


def _pair(a, b, log):
    c = _load(); k = _key(a, b)
    if k in c: return c[k]
    kr = _key(b, a)
    if kr in c: return c[kr][::-1] if c[kr] else None
    global _t_used, _n_new
    d = drogi.dist(a, b); res = None
    if d < 150: c[k] = None; return None   # (bardzo blisko: prosto)
    if d > MAX_D or _t_used > BUDGET: return None   # (prosto, bez zapamiętania – policzy się, gdy limit pozwoli)
    t0 = time.time()
    m = .012 + d / 111320 * .35
    bbox = (min(a[0], b[0]) - m, max(a[0], b[0]) + m, min(a[1], b[1]) - m * 1.6, max(a[1], b[1]) + m * 1.6)
    basemap.fetch = _fetch
    try:
        R = drogi.TileRouter(bbox, costs=dopasuj.RAIL, log=lambda s: None)
        pts, metres = R.route(list(a), list(b))
        # (droga po torach nie dłuższa niż 2,2× prosta i zaczyna się / kończy przy stacji – inaczej zostaje prosto)
        if pts and metres and metres < d * 2.2 + 300 and drogi.dist(pts[0], a) < 400 and drogi.dist(pts[-1], b) < 400:
            res = [[round(p[0], 5), round(p[1], 5)] for p in drogi.simplify(pts, 3.0)]
    except Exception as e: log('tory: %s – %s' % (k, e))
    finally: basemap.fetch = _f0; _t_used += time.time() - t0
    c[k] = res; _n_new += 1
    if _n_new % 10 == 0: save()
    return res


def snap(latlon, log=print):
    """[[lat, lon] stacji po kolei] → przebieg po torach (stacje połączone drogami po torach; gdzie się nie da – prosto)"""
    if not latlon or len(latlon) < 2: return latlon
    out = []
    # (12.2026: odcinek do następnej stacji zaczyna się tam, gdzie skończył się poprzedni (punkt na torze przy stacji), a nie w punkcie
    #  stacji – wcześniej każda para szukała najbliższego toru od nowa i przy stacjach z kilkoma równoległymi torami (Gdynia Cisowa,
    #  Chylonia: tory SKM i dalekobieżne) kolejny odcinek zaczynał się na innym torze; łączenie końców dawało ukośną „cięciwę” między torami)
    for a, b in zip(latlon, latlon[1:]):
        if out and drogi.dist(out[-1], a) < 400: a = out[-1]
        p = _pair(tuple(round(x, 5) for x in a), tuple(b), log)
        seg = p if p else [list(a), list(b)]
        out += seg if not out else seg[1:] if drogi.dist(out[-1], seg[0]) < 60 else seg
    o2 = [out[0]]
    for q in out[1:]:
        if q != o2[-1]: o2.append(q)
    return o2
