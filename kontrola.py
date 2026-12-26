"""Kontrola rozkładów przed publikacją: każda linia, data, kurs, słupek i minuta danych strony porównane z plikiem przewoźnika – osobnym czytnikiem GTFS,
który nie korzysta z niczego, co policzył build.py (dawne „bad: 0” porównywało dane z tabelami samego build.py, więc nie widziało np. usuwanych słupków).
build.py woła `wszystkie(...)` zaraz po ułożeniu linii: miasto niezgodne z plikiem nie jest publikowane – zostają jego poprzednie dane (zapas.py).
Samodzielnie, na opublikowanych danych:  python3 kontrola.py KATALOG_DANYCH KATALOG_PLIKOW miasto=folder:przedrostek[,folder:przedrostek] …
    np.  python3 -I kontrola.py data /tmp/gtfs gda=ztm: poz=poz:P krk=krkA:KA,krkT:KT"""
import collections, csv, datetime, json, os, re, sys, time
csv.field_size_limit(10 ** 9)
OPS = {'gda': 'ZTM Gdańsk', 'zkm': 'ZKM Gdynia', 'byd': 'ZDMiKP Bydgoszcz', 'poz': 'ZTM Poznań', 'krk': 'ZTP Kraków', 'waw': 'ZTM Warszawa', 'wej': 'MZK Wejherowo', 'ldz': 'MPK Łódź',
       'prg': 'PID Praha', 'ber': 'VBB Berlin', 'ham': 'hvv Hamburg', 'wro': 'MPK Wrocław', 'lub': 'ZTM Lublin', 'bts': 'DPB Bratislava', 'gzm': 'ZTM GZM', 'ams': 'GVB Amsterdam',
       'haa': 'HTM Den Haag', 'osl': 'Ruter Oslo', 'brg': 'Skyss Bergen', 'brn': 'DPMB Brno', 'ost': 'DPO Ostrava', 'ffo': 'SVF Frankfurt (Oder)', 'muc': 'MVG München', 'kol': 'KVB Köln',
       'kie': 'KVG Kiel', 'ffm': 'traffiQ Frankfurt', 'fl': 'Aktiv Bus Flensburg'}
WD = ['monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday']
D = lambda s: datetime.date(int(s[:4]), int(s[4:6]), int(s[6:]))
S = lambda d: d.strftime('%Y%m%d')
norm = lambda s: re.sub(r'\W', '', s).upper()


def mins(t):
    t = (t or '').strip()
    if not t: return None
    h, m = t.split(':')[:2]; return int(h) * 60 + int(m)


def rows(p):
    if not os.path.exists(p): return
    with open(p, encoding='utf-8-sig', newline='') as f: yield from csv.DictReader(f)


def calendar(P, days):
    """kalendarz -> daty (tylko dni z listy)"""
    C = collections.defaultdict(set); ok = set(days)
    for r in rows(P + '/calendar.txt'):
        for d in days:
            if r['start_date'] <= d <= r['end_date'] and r[WD[D(d).weekday()]] == '1': C[r['service_id']].add(d)
    for r in rows(P + '/calendar_dates.txt'):
        if r['date'] in ok: (C[r['service_id']].add if r['exception_type'] == '1' else C[r['service_id']].discard)(r['date'])
    return C


def luki(q):
    """[(słupek, minuta albo None)] – puste godziny (GTFS pozwala je pominąć między przystankami z godziną) równo między sąsiednimi"""
    if all(m is not None for _, m in q): return q
    kn = [i for i, x in enumerate(q) if x[1] is not None]
    if not kn: return ()
    out = list(q)
    for i, (s, m) in enumerate(q):
        if m is not None: continue
        a = max((k for k in kn if k < i), default=None); b = min((k for k in kn if k > i), default=None)
        out[i] = (s, q[b][1] if a is None else q[a][1] if b is None else q[a][1] + (q[b][1] - q[a][1]) * (i - a) // (b - a))
    return out


def zrodlo(P, days):
    """{linia: {data: Counter(kurs = ((słupek, minuta), …))}}, rodzaje linii, osobliwości pliku. Kurs: przystanki, na których da się wsiąść albo wysiąść"""
    C = calendar(P, days); R = {r['route_id']: r for r in rows(P + '/routes.txt')}; T = {}
    for r in rows(P + '/trips.txt'):
        if C.get(r['service_id']) and r['route_id'] in R: T[r['trip_id']] = (r['route_id'], r['service_id'])
    st = collections.defaultdict(list); odd = collections.Counter()
    with open(P + '/stop_times.txt', encoding='utf-8-sig', newline='') as f:
        q = csv.reader(f); h = {k: i for i, k in enumerate(next(q))}; a, b, c, d, ar = h['trip_id'], h['stop_sequence'], h['stop_id'], h['departure_time'], h['arrival_time']; pu, do = h.get('pickup_type'), h.get('drop_off_type')
        for w in q:
            if w[a] not in T or pu is not None and do is not None and w[pu] == '1' and w[do] == '1': continue
            m = mins(w[d])
            if m is None: odd['pusta godzina'] += 1; m = mins(w[ar])
            st[w[a]].append((int(w[b]), w[c] + ('!' if pu is not None and w[pu] == '1' else ''), m))   # (! – kurs tylko wysadza)
    fq = collections.defaultdict(list)
    for r in rows(P + '/frequencies.txt'): fq[r['trip_id']].append((mins(r['start_time']), mins(r['end_time']), int(r['headway_secs']) / 60))
    out = collections.defaultdict(lambda: collections.defaultdict(collections.Counter)); types = collections.defaultdict(set); memo = {}
    for t, (ri, sv) in T.items():
        v = st.get(t)
        if not v: odd['kurs bez przystanków'] += 1; continue
        v.sort(); q = luki([(x[1], x[2]) for x in v]); q = [x for x, y in zip(q, list(q[1:]) + [('', None)]) if x[0].rstrip('!') != y[0].rstrip('!')]; q = tuple(q[:-1] + [(q[-1][0].rstrip('!'), q[-1][1])] if q else q)   # (ten sam słupek dwa razy pod rząd – postój: zostaje odjazd)
        if len({x[0] for x in q}) < 2: odd['kurs z 1 przystankiem'] += 1; continue
        if any(q[i][1] > q[i + 1][1] for i in range(len(q) - 1)): odd['godziny wstecz'] += 1
        q = memo.setdefault(q, q); runs = [q]
        if t in fq:
            runs = []
            for s0, s1, hw in sorted(fq[t]):
                x = float(s0)
                while hw > 0 and x < s1 - 1e-6: dd = round(x) - q[0][1]; runs.append(tuple((i, m + dd) for i, m in q)); x += hw
        k = R[ri]['route_short_name'].strip(); types[k].add(R[ri]['route_type'])
        for r in runs:
            for d_ in C[sv]: out[k][d_][r] += 1
    return out, types, odd


def dzien(L, i):
    """kursy linii strony w i-tym dniu danych: [((słupek, minuta), …)]"""
    out = []
    for d in L['dirs']:
        k = d['dt'][i]
        if k < 0: continue
        for t in d['plans'][k]:
            pat, off, *nb = d['prof'][t[1]]; pf = nb[1] if len(nb) > 1 else {}; nb = nb[0] if nb else (); out.append(tuple(((re.sub(r'p(\d+[a-f]?)?$', 'p' + pf[str(j)], d['stops'][s][0]) if str(j) in pf else d['stops'][s][0]) + ('!' if j in nb else ''), t[0] + o) for j, (s, o) in enumerate(zip(d['pats'][pat], off))))
    return out


def daty(L): return [S(D(L['d0']) + datetime.timedelta(i)) for i in range(len(L['dirs'][0]['dt']))]


def czesci(M, src):
    """Gdynia: kurs „tam i z powrotem” z pliku jest na stronie dwoma kursami (SPLIT_AT) – kawałki kursu z pliku uznane za zgodne, gdy razem dają cały kurs"""
    left = collections.Counter(M); ok = 0; miss = []
    by = collections.defaultdict(list)
    for q in M: by[q[0]].append(q)
    for q, n in src.items():
        for _ in range(n):
            if left.get(q): left[q] -= 1; ok += 1; continue
            hit = False
            for a in by.get(q[0], ()):
                if left.get(a) and q[:len(a)] == a and left.get(q[len(a) - 1:]): left[a] -= 1; left[q[len(a) - 1:]] -= 1; ok += 1; hit = True; break
            if not hit: miss.append(q)
    return ok, miss, [q for q, n in left.items() for _ in range(n)]


def numer(op, n):
    """numer linii jak na stronie; zapasowy plik Ostrawy (CIS JŘ) podaje numer licencji: 915001 = linia 1"""
    return str(int(n[3:])) if op == 'DPO Ostrava' and re.fullmatch(r'915\d{3}', n) else n


def miasto(op, linie, feeds, od=None):
    """linie: [(wpis indeksu, dane linii)] przewoźnika op; feeds: [(folder pliku GTFS, przedrostek słupków na stronie)] -> wynik porównania"""
    t0 = time.time(); W = collections.Counter(); W1 = collections.Counter(); roz = collections.defaultdict(collections.Counter); ex = []
    linie = [(r, L) for r, L in linie if L.get('d0')]
    if not linie: return {'op': op, 'linie': 0}
    od = od or datetime.date.today().strftime('%Y%m%d'); tydz = S(D(od) + datetime.timedelta(6))
    days = sorted({d for _, L in linie for d in daty(L) if d >= od})
    src = collections.defaultdict(lambda: collections.defaultdict(collections.Counter)); names = collections.defaultdict(set); odd = collections.Counter()
    for P, pre in feeds:
        o, ty, od_ = zrodlo(P, days); odd += od_
        for k0, v in o.items():
            k = numer(op, k0); names[k] |= ty[k0]
            for d, c in v.items():
                for q, m in c.items(): src[k][d][tuple((pre + i, x) for i, x in q)] += m
    by = collections.defaultdict(list)
    for k in src: by[norm(k)].append(k)
    used = set(); est = set(); only = []; G = collections.OrderedDict()
    for r, L in linie: G.setdefault(r['n'], []).append(L)
    for n, LL in G.items():
        ks = [n] if n in src else ['963'] if n == '❄' and '963' in src else by.get(norm(n)) or [k for k in src if re.sub(r'\s*\(Shuttle\)$', '', k) == n]
        if not ks: only.append(n)
        used |= set(ks); E = set().union(*[L.get('est') or () for L in LL]); est |= E; idx = [{d: i for i, d in enumerate(daty(L))} for L in LL]
        inna = len(set().union(*[names[k] for k in ks])) > 1; slup = {x[0] for L in LL for q in L['dirs'] for x in q['stops']}
        for d in days:
            if d in E or not any(d in x for x in idx): continue
            A = collections.Counter()
            for k in ks: A += src[k].get(d, collections.Counter())
            if inna:   # (numer ma w pliku kilka rodzajów transportu – np. praski prom P2 i pociąg P2 w innym kraju: kursy bez żadnego słupka linii ze strony to osobna, pominięta linia)
                for q in [q for q in A if not any(i.rstrip('!') in slup for i, _ in q)]: odd['kursy innej linii o tym samym numerze'] += A.pop(q)
            B = collections.Counter(q for L, x in zip(LL, idx) if d in x for q in dzien(L, x[d]))
            W['w pliku'] += sum(A.values()); W['na stronie'] += sum(B.values())
            if d <= tydz: W1['w pliku'] += sum(A.values())
            if A == B: W['zgodne'] += sum(A.values()); continue
            ok, a, b = czesci(B, A); W['zgodne'] += ok
            if a or b:
                W['brakuje'] += len(a); W['nadmiar'] += len(b); roz[n][d] += len(a) + len(b)
                if d <= tydz: W1['niezgodne'] += len(a) + len(b)
                if len(ex) < 40: ex.append((n, d, ' '.join('%s@%02d:%02d' % (s, m // 60, m % 60) for s, m in (a or b)[0][:3])))
    # (linie z pliku, których nie ma na stronie: część celowo – zajezdniowe, spoza miasta; lista porównywana z poprzednią kontrolą)
    skip = {k: sum(sum(c.values()) for c in src[k].values()) for k in sorted(src) if k not in used}
    return {'op': op, 'linie': len(linie), 'dni': [days[0], days[-1]] if days else [], **W, 'tydzien': dict(W1), 'przewidywane': [min(est), max(est)] if est else [], 'tylko_na_stronie': only,
            'pominiete_linie': skip, 'rozne': {k: dict(v) for k, v in roz.items()}, 'przyklady': ex, 'osobliwosci': dict(odd), 's': round(time.time() - t0)}


def kolej(op, linie, P, pre, od=None):
    """pociągi: strona pokazuje linię bez stacji spoza obszaru i przewoźnika z numerem linii ustalonym w build.py, więc sprawdzany jest każdy pociąg strony – te same stacje,
    perony i minuty muszą być po kolei w jednym pociągu pliku, który jedzie tego dnia; pre – litery, od których zaczynają się słupki („k”, „q”: k<stacja>p<peron>)"""
    t0 = time.time(); linie = [(r, L) for r, L in linie if L.get('d0')]; od = od or datetime.date.today().strftime('%Y%m%d'); tydz = S(D(od) + datetime.timedelta(6))
    if not linie: return {'op': op, 'linie': 0}
    days = sorted({d for _, L in linie for d in daty(L) if d >= od}); C = calendar(P, days); T = {r['trip_id']: r['service_id'] for r in rows(P + '/trips.txt') if C.get(r['service_id'])}
    par = {r['stop_id']: (r.get('parent_station') or r['stop_id']) + 'p' + (r['platform_code'].strip() if re.fullmatch(r'\s*\d+[a-f]?\s*', r.get('platform_code') or '') else '') for r in rows(P + '/stops.txt')}; st = collections.defaultdict(list)
    for r in rows(P + '/stop_times.txt'):
        if r['trip_id'] in T: st[r['trip_id']].append((int(r['stop_sequence']), par.get(r['stop_id'], r['stop_id'] + 'p'), mins(r['departure_time']), mins(r['arrival_time'])))
    by = collections.defaultdict(set); K = {}
    for t, v in st.items():
        v.sort(); K[t] = q = [(s, a if a is not None else b) for (_, s, a, b) in v]; q = K[t] = luki(q); on = C[T[t]]
        for x in q: by[x].add(t)
    W = collections.Counter(); W1 = collections.Counter(); roz = collections.defaultdict(collections.Counter); ex = []; memo = {}; sta = lambda s: s[1:]
    def szukaj(q):
        if q not in memo:
            out = []
            for t in by.get(q[0], set()) & by.get(q[-1], set()):
                it = iter(K[t])
                if all(x in it for x in q): out.append(t)
            memo[q] = out
        return memo[q]
    for r, L in linie:
        E = set(L.get('est') or ()); dd = daty(L)
        for i, d in enumerate(dd):
            if d < od or d in E: continue
            for q in dzien(L, i):
                q = tuple((sta(s.rstrip('!')), m) for s, m in q); W['w pliku'] += 1; W1['w pliku'] += d <= tydz
                if any(d in C[T[t]] for t in szukaj(q)): W['zgodne'] += 1; continue
                W['nadmiar'] += 1; roz[r['n']][d] += 1; W1['niezgodne'] += d <= tydz
                if len(ex) < 40: ex.append((r['n'], d, ' '.join('%s@%02d:%02d' % (s, m // 60, m % 60) for s, m in q[:3])))
    return {'op': op, 'linie': len(linie), 'dni': [days[0], days[-1]], **W, 'tydzien': dict(W1), 'rozne': {k: dict(v) for k, v in roz.items()}, 'przyklady': ex, 's': round(time.time() - t0)}


def udzial(W):
    """jaka część kursów najbliższych 7 dni nie zgadza się z plikiem przewoźnika (0–1)"""
    w = W.get('tydzien') or {}; return w.get('niezgodne', 0) / max(1, w.get('w pliku', 0))


def _jeden(z):
    n, L, feeds, pre, od = z
    try:
        L = [(r, json.load(open(f, encoding='utf-8'))) for r, f in L]
        for P, _ in feeds:
            if not os.path.exists(P + '/trips.txt'): raise FileNotFoundError('brak pliku przewoźnika')
        return miasto(n, L, feeds, od) if pre is None else kolej(n, L, feeds[0][0], pre, od)
    except Exception as e: return {'blad': '%s: %s' % (type(e).__name__, str(e)[:200])}


def wszystkie(zad, od=None, naraz=None):
    """[(nazwa, [(wpis indeksu, plik linii)], [(folder GTFS, przedrostek)], litery stacji albo None)], pierwszy dzień (od) -> {nazwa: wynik}; kilka miast naraz, każde w osobnym
    procesie „kontrola.py --zadanie” (multiprocessing wczytywałby build.py – czyli całe budowanie – od nowa)"""
    import concurrent.futures, subprocess
    waga = lambda z: -sum(os.path.getsize(P + '/stop_times.txt') for P, _ in z[2] if os.path.exists(P + '/stop_times.txt'))
    def licz(z):
        try:
            r = subprocess.run([sys.executable, '-I', os.path.abspath(__file__), '--zadanie'], input=json.dumps([*z, od]).encode(), stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=900)
            return z[0], json.loads(r.stdout) if r.returncode == 0 else {'blad': r.stderr.decode('utf-8', 'replace')[-300:]}
        except Exception as e: return z[0], {'blad': '%s: %s' % (type(e).__name__, str(e)[:200])}
    with concurrent.futures.ThreadPoolExecutor(naraz or min(4, os.cpu_count() or 1)) as ex: return dict(ex.map(licz, sorted((z for z in zad if z[1]), key=waga)))


def opis(W):
    a = '%s: %d linii, kursy zgodne %d z %d' % (W['op'], W['linie'], W.get('zgodne', 0), W.get('w pliku', 0))
    if W.get('brakuje') or W.get('nadmiar'): a += ' – BRAKUJE %d, NADMIAR %d (linie: %s)' % (W.get('brakuje', 0), W.get('nadmiar', 0), ', '.join(sorted(W['rozne'], key=lambda k: -sum(W['rozne'][k].values()))[:12]))
    if W.get('tylko_na_stronie'): a += '; linie spoza pliku: ' + ', '.join(W['tylko_na_stronie'][:8])
    return a


if __name__ == '__main__':
    if sys.argv[1:2] == ['--zadanie']: json.dump(_jeden(json.load(sys.stdin)), sys.stdout); sys.exit(0)
    DATA, X = sys.argv[1:3]; IX = json.load(open(DATA + '/index.json', encoding='utf-8')); PK = {}
    def LD(r):
        p = r['rp']
        if p not in PK: PK[p] = json.load(open('%s/rp/%s.json' % (DATA, p), encoding='utf-8'))
        return PK[p][r['id']]
    for a in sys.argv[3:]:
        m, _, fs = a.partition('=')
        if m == 'kolej':   # kolej=rail:kq
            p, _, l = fs.partition(':'); W = kolej('Kolej', [(r, LD(r)) for r in IX['routes'] if r['t'] == 'rail' and r['id'][0] == 'k' and r['id'] != 'kWKD' and r['id'][:2] not in ('kl', 'ki', 'kr')], X + '/' + p, l); print(opis(W), W.get('tydzien'), '%d s' % W['s'])
            for e in W['przyklady'][:6]: print('    ', *e)
            continue
        W = miasto(OPS[m], [(r, LD(r)) for r in IX['routes'] if r['op'] == OPS[m]], [(X + '/' + f.partition(':')[0], f.partition(':')[2]) for f in fs.split(',')], min(L['d0'] for L in [LD(r) for r in IX['routes'] if r['op'] == OPS[m]]) if '--od-poczatku' in sys.argv else None)
        print(opis(W), '| pominięte linie: %d' % len(W.get('pominiete_linie', {})), '| przewidywane:', W.get('przewidywane'), '| osobliwości:', W.get('osobliwosci'), '| %d s' % W.get('s', 0)); sys.stdout.flush()
        for e in W.get('przyklady', [])[:3]: print('    ', *e)
        PK.clear()
