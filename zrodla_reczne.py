"""Rozkłady przepisywane ręcznie (Zapopradzie, MPGK Krynica, RAFATEX, Gmina Podegrodzie – przewoźnicy bez GTFS): czy na ich stronach nie ma nowych albo zmienionych plików
PDF od ostatniego porównania z danymi (reczne/zrodla_reczne.json). Bez tego nowy rozkład przewoźnika mógł długo pozostać niezauważony.
build.py woła `zmiany()` przy każdym budowaniu – wynik w uwagach (data/kontrola.json i podsumowanie przebiegu na GitHubie).
Po sprawdzeniu zmian i poprawieniu reczne/*.json:  python3 zrodla_reczne.py --zapisz   (bez opcji – tylko wypis)."""
import concurrent.futures, html, json, os, re, sys, urllib.parse, urllib.request
F = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'reczne', 'zrodla_reczne.json')
STRONY = {'Zapopradzie': ('https://zapopradzie.pl/index.php/komunikacja-miejska/', r'/Linia'), 'MPGK Krynica-Zdrój': ('https://www.mpgk-krynica.pl/pl/komunikacja-uzdrowiskowa.html', ''),
          'RAFATEX': ('https://www.rafatex.pl/rozklad.html', ''), 'Gmina Podegrodzie': ('https://komunikacjapodegrodzie.pl/rozklad-jazdy/', 'rozklad')}
UA = {'User-Agent': 'Mozilla/5.0'}


def pobierz(url, m='GET'):
    with urllib.request.urlopen(urllib.request.Request(url, method=m, headers=UA), timeout=60) as r: return r.headers, (r.read() if m == 'GET' else b'')


def stan(kto):
    """{nazwa pliku PDF: 'rozmiar data'} ze strony przewoźnika"""
    url, wz = STRONY[kto]; s = pobierz(url)[1].decode('utf-8', 'replace')
    baza = re.search(r'<base[^>]+href=["\']([^"\']+)', s); baza = urllib.parse.urljoin(url, baza[1]) if baza else url
    L = sorted({urllib.parse.urljoin(baza, urllib.parse.quote(html.unescape(x).strip(), safe='/:%?=&')) for x in re.findall(r'href=["\']([^"\']+\.pdf(?:\?[^"\']*)?)["\']', s, re.I)})
    L = [u for u in L if re.search(wz, u) and urllib.parse.urlparse(u).hostname in (urllib.parse.urlparse(url).hostname, urllib.parse.urlparse(url).hostname.replace('www.', ''))]
    if not L: raise ValueError('brak plików PDF na stronie %s' % url)
    def jeden(u):
        for _ in range(2):
            try: h = pobierz(u, 'HEAD')[0]; return u, ('%s %s' % (h.get('Content-Length') or '', h.get('Last-Modified') or '')).strip()
            except Exception: pass
        return u, ''   # (nie odpowiada – nie zgłaszany jako zmiana)
    with concurrent.futures.ThreadPoolExecutor(4) as ex: return dict(ex.map(jeden, L))


def zmiany():
    """[(przewoźnik, opis zmian albo przyczyna, dlaczego nie sprawdzono)]"""
    try: ma = json.load(open(F, encoding='utf-8'))
    except Exception: ma = {}
    out = []; n = lambda u: urllib.parse.unquote(u.rsplit('/', 1)[-1])
    for kto in STRONY:
        try: t = stan(kto)
        except Exception as e: out.append((kto, 'strona z rozkładami nie została sprawdzona (%s)' % str(e)[:120])); continue
        s = ma.get(kto) or {}; no = [n(u) for u in t if u not in s]; zn = [n(u) for u in s if u not in t]; zm = [n(u) for u in t if u in s and t[u] and s[u] and t[u] != s[u]]
        op = '; '.join('%s: %s' % (a, ', '.join(l[:8]) + (' i %d innych' % (len(l) - 8) if len(l) > 8 else '')) for a, l in (('nowe pliki', no), ('zmienione', zm), ('usunięte', zn)) if l)
        if op: out.append((kto, 'przewoźnik zmienił rozkłady, dane są przepisywane ręcznie – sprawdzić (%s)' % op))
    return out


if __name__ == '__main__':
    if '--zapisz' in sys.argv: json.dump({k: stan(k) for k in STRONY}, open(F, 'w', encoding='utf-8'), ensure_ascii=False, indent=1); print('zapisano', F)
    else: print('\n'.join('%s – %s' % x for x in zmiany()) or 'bez zmian')
