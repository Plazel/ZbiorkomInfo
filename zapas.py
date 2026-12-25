"""Poprzednio opublikowane dane jako zapas dla nowego budowania (build.py):
 – przenies(): linie miasta, którego tym razem nie udało się ułożyć (brak pliku, błąd, dane niezgodne z plikiem) – zostają w całości takie, jak były
   opublikowane; dane linii mają własny pierwszy dzień (d0) i plan każdej daty, więc obowiązują dalej bez zmian do końca rozkładu przewoźnika;
 – wczoraj(): kursy poprzedniego dnia rozkładowego, które kończą się po północy (nocne, ostatnie dzienne) – większość przewoźników usuwa z pliku
   dzień miniony, a po budowaniu między 0:00 a rozpoczęciem kursów te kursy jeszcze jadą i znikały z tablic, stron przystanków i planera;
 – ubytki(): porównanie z poprzednimi danymi – linie, które zniknęły, i dni z dużo mniejszą liczbą kursów (do dziennika i data/kontrola.json)."""
import collections, datetime, json, os, re, shutil
D = lambda s: datetime.date(int(s[:4]), int(s[4:6]), int(s[6:]))
S = lambda d: d.strftime('%Y%m%d')
daty = lambda L: [S(D(L['d0']) + datetime.timedelta(i)) for i in range(len(L['dirs'][0]['dt']))]


class Poprzednie:
    def __init__(self, out, kopia):
        """kopia danych sprzed budowania (data/rp i mapy są w jego trakcie zapisywane od nowa)"""
        self.d = kopia; self.ix = {'routes': [], 'stops': {}}; self.p = (None, None); self.m = {}
        if not os.path.exists(out + '/index.json') or not os.path.isdir(out + '/rp'): return
        shutil.copytree(out + '/rp', kopia + '/rp')
        for f in os.listdir(out):
            if f == 'index.json' or re.fullmatch(r'map(_\w+)?\.json', f): shutil.copyfile(os.path.join(out, f), os.path.join(kopia, f))
        try: self.ix = json.load(open(kopia + '/index.json', encoding='utf-8'))
        except Exception as e: print('zapas: poprzedni indeks nieczytelny (%s)' % e)

    def paczka(self, n):
        if self.p[0] != n:
            try: self.p = (n, json.load(open('%s/rp/%s.json' % (self.d, n), encoding='utf-8')))
            except Exception: self.p = (n, {})
        return self.p[1]

    def linia(self, r): return self.paczka(r.get('rp') or '').get(r['id']) if r.get('rp') else None

    def mapa(self, plik):
        if plik not in self.m:
            try: self.m[plik] = json.load(open(os.path.join(self.d, plik), encoding='utf-8'))['routes']
            except Exception: self.m[plik] = {}
        return self.m[plik]

    def linie(self, wybor):
        """[(wpis indeksu, dane linii)] – po paczkach, by nie czytać tej samej kilka razy"""
        out = [r for r in self.ix['routes'] if r.get('rp') and wybor(r)]
        for r in sorted(out, key=lambda r: r['rp']):
            L = self.linia(r)
            if L and L.get('d0') and all(d.get('dt') for d in L['dirs']): yield r, L


def liczby(L, dni=None):
    """{data: liczba kursów} – tylko dni opublikowane przez przewoźnika (bez przewidywanych)"""
    E = set(L.get('est') or ()); out = {}
    for i, x in enumerate(daty(L)):
        if x in E or dni and x not in dni: continue
        out[x] = sum(len(d['plans'][d['dt'][i]]) for d in L['dirs'] if d['dt'][i] >= 0)
    return out


def slupki(d):
    """wszystkie słupki kierunku: wiersze linii i perony, z których odjeżdżają poszczególne pociągi (prof[pi][3] = {miejsce: numer peronu}, kolej_id)"""
    out = {s[0] for s in d['stops']}
    for p in d.get('prof') or ():
        if len(p) > 3:
            for j, pl in p[3].items(): out.add(peron(d['stops'][d['pats'][p[0]][int(j)]][0], pl))
    return out


def peron(sid, pl): return re.sub(r'p(\d+[a-f]?)?$', '', sid) + 'p' + pl


def przenies(P, wybor, mam, STOPS, dzis):
    """linie z poprzednich danych: [(wpis indeksu bez „rp”, dane linii)]; tylko te, które jeszcze kursują (od „dzis” do końca swoich danych)"""
    out = []
    for r, L in P.linie(lambda r: r['id'] not in mam and wybor(r)):
        n = {x: c for x, c in zip(daty(L), [sum(d['dt'][i] >= 0 for d in L['dirs']) for i in range(len(L['dirs'][0]['dt']))]) if x >= dzis}
        if not any(n.values()): continue
        for d in L['dirs']:
            for s in slupki(d):
                if s not in STOPS and s in P.ix['stops']: STOPS[s] = P.ix['stops'][s]
        if any(s[0] not in STOPS for d in L['dirs'] for s in d['stops']): continue
        out.append(({k: v for k, v in r.items() if k != 'rp'}, L))
    return out


def _wzor(d, sids):
    """numer przebiegu o dokładnie tych słupkach; nowy – gdy wszystkie słupki są w wierszach linii w tej kolejności; inaczej None"""
    for i, p in enumerate(d['pats']):
        if len(p) == len(sids) and all(d['stops'][a][0] == b for a, b in zip(p, sids)): return i
    r = []; prev = -1
    for s in sids:
        k = next((i for i in range(prev + 1, len(d['stops'])) if d['stops'][i][0] == s), None)
        if k is None: return None
        r.append(k); prev = k
    d['pats'].append(r); return -len(d['pats'])   # (ujemny: dopisany – do uzupełnienia uwaga)


def wczoraj(P, folder, dzien):
    """dopisuje do plików linii (folder/<id>.json) plan dnia `dzien` z kursami, które po północy jeszcze jadą; zwraca (linie, kursy, kursy bez miejsca)"""
    nl = nk = nx = 0
    for r, Lp in P.linie(lambda r: os.path.exists(os.path.join(folder, r['id'] + '.json'))):
        D0 = daty(Lp)
        if dzien not in D0: continue
        i = D0.index(dzien); kursy = []
        for d in Lp['dirs']:
            if d['dt'][i] < 0: continue
            for t in d['plans'][d['dt'][i]]:
                pat, off, *nb = d['prof'][t[1]]
                if t[0] + off[-1] >= 1440: kursy.append((d, pat, off, t, nb))
        if not kursy: continue
        fn = os.path.join(folder, r['id'] + '.json'); L = json.load(open(fn, encoding='utf-8'))
        if not L.get('d0') or L['d0'] != S(D(dzien) + datetime.timedelta(1)) or not all(d.get('dt') for d in L['dirs']): continue
        plany = collections.defaultdict(list)
        for d, pat, off, t, nb in kursy:
            sids = [d['stops'][k][0] for k in d['pats'][pat]]; cel = None
            for n in sorted(range(len(L['dirs'])), key=lambda n: L['dirs'][n]['d'] != d['d']):
                q = _wzor(L['dirs'][n], sids)
                if q is not None: cel = n; break
            if cel is None: nx += 1; continue
            N = L['dirs'][cel]
            if q < 0:
                q = -q - 1; u = d['notes'][pat] if pat < len(d['notes']) else ''
                N['notes'].append(u)
                if 'nl' in N: N['nl'].append((d.get('nl') or [-1] * len(d['pats']))[pat])
                if u and u not in L.setdefault('lt', []): L['lt'].append(u)
            pr = [q, off, *nb]
            if pr not in N['prof']: N['prof'].append(pr)
            e = [t[0], N['prof'].index(pr), t[2]]
            if len(t) > 3 and d.get('tnotes'):   # (pociągi: uwaga o stacji docelowej przy każdym kursie)
                u = d['tnotes'][t[3]]
                if u not in N.setdefault('tnotes', []): N['tnotes'].append(u)
                if u and u not in L.setdefault('lt', []): L['lt'].append(u)
                e.append(N['tnotes'].index(u))
            elif N.get('tnotes'): N['tnotes'].append('') if '' not in N['tnotes'] else None; e.append(N['tnotes'].index(''))
            plany[cel].append(e); nk += 1
        if not plany: continue
        for n, d in enumerate(L['dirs']):
            x = -1
            if plany.get(n):
                pl = sorted(plany[n])
                if pl not in d['plans']: d['plans'].append(pl)
                x = d['plans'].index(pl)
            d['dt'].insert(0, x)
        L['d0'] = dzien; nl += 1
        json.dump(L, open(fn, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    return nl, nk, nx


def ubytki(P, nowe, dzis):
    """nowe: {op: {id: {data: kursy}}} -> [uwagi]; porównanie najbliższych 7 dni z tym, co było opublikowane"""
    dni = {S(D(dzis) + datetime.timedelta(i)) for i in range(7)}; stare = collections.defaultdict(dict); nazwa = {}
    for r, L in P.linie(lambda r: True): stare[r['op']][r['id']] = liczby(L, dni); nazwa[r['id']] = r['n']
    out = []; wszystkie = {i for v in nowe.values() for i in v}
    for op, A in sorted(stare.items()):
        zn = sorted(nazwa[i] for i, v in A.items() if i not in wszystkie and sum(v.values()))
        if zn: out.append('%s: nie ma linii, które były w poprzednich danych: %s' % (op, ', '.join(zn[:20]) + (' … (%d)' % len(zn) if len(zn) > 20 else '')))
        for x in sorted(dni):
            a = sum(v.get(x, 0) for v in A.values()); b = sum(v.get(x, 0) for v in nowe.get(op, {}).values())
            if a >= 20 and b < .7 * a and any(x in v for v in nowe.get(op, {}).values()): out.append('%s: %s.%s – %d kursów, w poprzednich danych było %d' % (op, x[6:], x[4:6], b, a))
    return out
