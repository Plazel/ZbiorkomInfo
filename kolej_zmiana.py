"""Czy przewoźnicy kolejowi (zbiorkom.live) wystawili nowe pliki od ostatniego budowania – porównanie nagłówka Last-Modified
z data/kolej_wersje.json (zapisanym przez kolej_zb.py). Wypisuje „1”, gdy którykolwiek plik jest z nowszego dnia (zmiana rozkładu,
poprawki przewoźnika), inaczej „0”. Bez zapisanych wersji – „0” (pierwsze budowanie i tak je zapisze)."""
import json, os, sys, urllib.request
from email.utils import parsedate_to_datetime
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kolej_zb import BASE, OPS, VER_F


def day(v):
    try: return parsedate_to_datetime(v).date()
    except Exception: return None


def main():
    try: old = json.load(open(VER_F, encoding='utf-8'))
    except Exception: print('0'); return
    for op in OPS:
        try:
            req = urllib.request.Request(BASE + op, method='HEAD', headers={'User-Agent': 'rozklady-trojmiasto/1.0'})
            with urllib.request.urlopen(req, timeout=60) as r: v = r.headers.get('Last-Modified') or ''
        except Exception: continue
        a, b = day(old.get(op, '')), day(v)
        if a and b and b > a:
            print('1'); sys.stderr.write('kolej: nowy plik %s (%s, było %s)\n' % (op, v, old.get(op))); return
    print('0')


if __name__ == '__main__': main()
