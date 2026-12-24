"""Górnośląsko-Zagłębiowska Metropolia (ZTM GZM): oficjalne otwarte dane GTFS z portalu otwartedane.metropoliagzm.pl.

ZTM publikuje rozkład podzielony na kilka plików ZIP, każdy na kilka kolejnych dni (np. pon–śr, czw–pt, sob–nd). Łączymy
wszystkie dni od dziś w jeden katalog GTFS: każda data z najnowszego pliku, który ją obejmuje (ta sama data bywa w dwóch plikach –
kursy byłyby podwójne), a kurs jednakowy w kilku dniach zapisany raz, z kalendarzem wszystkich swoich dni. Identyfikatory linii,
przystanków i kształtów są w plikach wspólne, kursy dostają przedrostek pliku.
Kategoria linii z routes_ext.txt (route_type_1: Normalna, Nocna, Linia metropolitalna, Autobusowa komunikacja zastępcza)
trafia do routes.txt jako dodatkowa kolumna route_type_1.
"""
import collections, csv, hashlib, io, json, os, urllib.request, zipfile, datetime

PKG = 'https://otwartedane.metropoliagzm.pl/api/3/action/package_show?id=317435cc-0075-4d10-b8ef-6e9b0010e90a'
# wersja tymczasowa (jeden plik, publikowana dla Google'a) – do indeksu kursów GTFS-RT, gdyby dane na żywo odnosiły się do niej
PKG_TMP = 'https://otwartedane.metropoliagzm.pl/api/3/action/package_show?id=5d8d7145-1be1-4ed2-9c18-5535e056a56d'
RT_FILES = ('routes.txt', 'trips.txt', 'stop_times.txt', 'calendar.txt', 'calendar_dates.txt')
UA = {'User-Agent': 'ZbiorkomInfo (rozklady; github.com/Plazel/ZbiorkomInfo)'}


def _get(url, timeout=180, tries=3):
    # (portal GZM czasem nie odpowiada – kilka prób z przerwą)
    import time
    for k in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.read()
        except Exception:
            if k == tries - 1: raise
            time.sleep(20 * (k + 1))


def resources():
    """adresy plików ZIP z rozkładem (najnowsze wydanie), w kolejności nazw"""
    j = json.loads(_get(PKG, 60))
    rs = [r for r in j['result']['resources'] if (r.get('format') or '').upper() == 'ZIP' and r.get('url')]
    rs.sort(key=lambda r: r.get('name') or r['url'])
    return [r['url'] for r in rs]


def _rows(z, name):
    if name not in z.namelist(): return []
    return list(csv.DictReader(io.TextIOWrapper(z.open(name), 'utf-8-sig')))


def _service_days(z):
    """kalendarz pliku: {service_id: daty}"""
    out = collections.defaultdict(set)
    ymd = lambda x: datetime.datetime.strptime(x, '%Y%m%d').date()
    for r in _rows(z, 'calendar.txt'):
        d, b = ymd(r['start_date']), ymd(r['end_date'])
        while d <= b:
            if r[('monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday')[d.weekday()]] == '1': out[r['service_id']].add(d)
            d += datetime.timedelta(days=1)
    for r in _rows(z, 'calendar_dates.txt'):
        if r.get('exception_type') == '1': out[r['service_id']].add(ymd(r['date']))
        else: out[r['service_id']].discard(ymd(r['date']))
    return out


def _days(z):
    """daty, w których plik ma jakieś kursy"""
    sv = _service_days(z); used = {r['service_id'] for r in _rows(z, 'trips.txt')}
    return set().union(*(sv[k] for k in used if k in sv)) if used else set()


def build(dest, cache_dir=None, log=print, rt_dir=None, prev=None):
    """pobiera, wybiera i łączy pliki; zwraca True, gdy w dest jest gotowy katalog GTFS. rt_dir: katalog na pliki do indeksu kursów
    na żywo (rtindex.py) – każdy plik obejmujący wczoraj, dziś lub jutro osobno i bez zmian identyfikatorów (GTFS-RT podaje oryginalne
    trip_id), oraz wersja tymczasowa. prev: wynik poprzedniego budowania (ZIP) – dni, których portal jeszcze nie wystawił: po północy usuwa
    wszystkie pliki i dodaje nowe po jednym co ok. 45 min, więc przez większość dnia zbiór kończy się po kilku dniach"""
    urls = resources()
    if not urls: raise RuntimeError('brak plików ZIP w zbiorze GZM')
    zips = []
    for i, u in enumerate(urls):
        data = _get(u)
        if not data.startswith(b'PK'): raise RuntimeError('plik %d nie jest archiwum ZIP' % i)
        z = zipfile.ZipFile(io.BytesIO(data)); zips.append((u, z, _days(z)))
    # każda data od dziś – z ostatniego pliku, który ją ma. (Wcześniej tylko najwcześniejsze pliki z dniem powszednim, sobotą i niedzielą:
    # 23.12 przepadło 20 linii i wszystkie dni po 27.12, a 24.12 – jako jedyny „dzień powszedni” – zostawiłby GZM bez kursów w dni robocze)
    t0 = datetime.date.today(); own = {}
    for i, (u, z, ds) in enumerate(zips):
        for d in ds:
            if d >= t0: own[d] = i
    if not own: raise RuntimeError('GZM: żaden plik nie obejmuje dni od dziś')
    pick = [(i, zips[i][1], {d for d, k in own.items() if k == i}) for i in sorted(set(own.values()))]
    # (poprzednia kopia tylko dla dni, których nie ma żaden plik portalu – na końcu, więc nazwy i położenia przystanków z nowych plików wygrywają)
    try:
        if prev and os.path.exists(prev):
            zp = zipfile.ZipFile(io.BytesIO(open(prev, 'rb').read())); od = {d for d in _days(zp) if d >= t0} - set(own)
            if od: pick.append((-1, zp, od)); log('GZM: %d dni z poprzedniej kopii (%s–%s) – portal jeszcze ich nie wystawił' % (len(od), min(od).strftime('%d.%m'), max(od).strftime('%d.%m')))
    except Exception as e: log('GZM: poprzednia kopia pominięta (%s)' % e)
    if rt_dir:
        today = datetime.date.today(); want = {today + datetime.timedelta(days=i) for i in (-1, 0, 1)}
        n = 0
        for i, (u, z, ds) in enumerate(zips):
            if not (ds & want): continue
            d = os.path.join(rt_dir, 'e%d' % i); os.makedirs(d, exist_ok=True)
            for nm in RT_FILES:
                if nm in z.namelist(): z.extract(nm, d)
            n += 1
        try:
            j = json.loads(_get(PKG_TMP, 60)); rs = [r['url'] for r in j['result']['resources'] if (r.get('format') or '').upper() == 'ZIP' and r.get('url')]
            if rs:
                zt = zipfile.ZipFile(io.BytesIO(_get(rs[0]))); d = os.path.join(rt_dir, 'tmp'); os.makedirs(d, exist_ok=True)
                for nm in RT_FILES:
                    if nm in zt.namelist(): zt.extract(nm, d)
                n += 1
        except Exception as e: log('GZM: wersja tymczasowa do GTFS-RT pominięta (%s)' % e)
        log('GZM: %d plików do indeksu kursów na żywo' % n)
    log('GZM: %d z %d plików (%s)' % (len(set(own.values())), len(zips), min(own).strftime('%d.%m') + '–' + max(own).strftime('%d.%m') + ', dni: %d' % len(own)))
    os.makedirs(dest, exist_ok=True)
    W = {}
    def out(name, fields):
        if name not in W:
            f = open(os.path.join(dest, name), 'w', encoding='utf-8', newline='')
            w = csv.DictWriter(f, fieldnames=fields, extrasaction='ignore'); w.writeheader(); W[name] = (f, w)
        return W[name][1]
    st_hdr = None
    seen = {'stops': set(), 'routes': set(), 'shapes': set()}
    T = {}   # treść kursu + który z kolei taki sam w dniu → [wiersz trips.txt, wiersze stop_times.txt, daty]
    for fi, (i, z, own_d) in enumerate(pick):
        P = 'f%d_' % i if i >= 0 else 'p'; pn = 0
        ext = {r['route_id']: r.get('route_type_1', '') for r in _rows(z, 'routes_ext.txt')}
        for name, key in (('stops.txt', 'stops'), ('routes.txt', 'routes')):
            rows = _rows(z, name)
            if not rows: continue
            fields = list(rows[0].keys()) + (['route_type_1'] if name == 'routes.txt' and 'route_type_1' not in rows[0] else [])
            w = out(name, fields)
            idk = 'stop_id' if key == 'stops' else 'route_id'
            for r in rows:
                if r[idk] in seen[key]: continue
                seen[key].add(r[idk])
                if name == 'routes.txt': r['route_type_1'] = ext.get(r['route_id'], '') or r.get('route_type_1') or ''
                w.writerow(r)
        if fi == 0:
            for name in ('agency.txt', 'feed_info.txt'):
                rows = _rows(z, name)
                if rows:
                    w = out(name, list(rows[0].keys()))
                    for r in rows: w.writerow(r)
        sd = _service_days(z); sd = {k: v & own_d for k, v in sd.items() if v & own_d}
        tr = {r['trip_id']: r for r in _rows(z, 'trips.txt') if r['service_id'] in sd}
        with io.TextIOWrapper(z.open('stop_times.txt'), 'utf-8-sig', newline='') as fh:
            rd = csv.reader(fh); hdr = next(rd); it = hdr.index('trip_id')
            if st_hdr is None: st_hdr = hdr
            pos = [hdr.index(h) if h in hdr else None for h in st_hdr]; st = {}
            for r in rd:
                if r[it] in tr: st.setdefault(r[it], []).append('\t'.join(r[k] if k is not None and k != it else '' for k in pos))
        cnt = collections.Counter()
        for tid, rows in st.items():
            if i < 0: pn += 1   # (kursy z kopii numerowane od nowa – inaczej przedrostki rosłyby z każdym budowaniem i mogły się powtórzyć)
            t = tr[tid]; body = '\n'.join(rows)
            key = (t['route_id'], t.get('direction_id'), t.get('shape_id'), t.get('trip_headsign'), hashlib.md5(body.encode()).digest())
            for d in sd[t['service_id']]:
                n = cnt[key, d]; cnt[key, d] += 1
                e = T.get(key + (n,))
                if e is None: e = T[key + (n,)] = [dict(t, trip_id='%s%s%s' % (P, tid if i >= 0 else pn, '_%d' % n if n else '')), body, set()]
                e[2].add(d)
        if 'shapes.txt' in z.namelist():
            rd = csv.DictReader(io.TextIOWrapper(z.open('shapes.txt'), 'utf-8-sig'))
            w = out('shapes.txt', rd.fieldnames); new = set()
            for r in rd:
                s = r['shape_id']
                if s in seen['shapes']: continue
                new.add(s); w.writerow(r)
            seen['shapes'] |= new
    # kalendarz: jeden service_id na każdy zestaw dat
    svc = {}; it = st_hdr.index('trip_id')
    wt = out('trips.txt', list(next(iter(T.values()))[0])); ws = out('stop_times.txt', st_hdr); wc = out('calendar_dates.txt', ['service_id', 'date', 'exception_type'])
    ws = csv.writer(W['stop_times.txt'][0])
    for t, body, ds in T.values():
        k = tuple(sorted(ds))
        if k not in svc:
            svc[k] = 's%d' % len(svc)
            for d in k: wc.writerow({'service_id': svc[k], 'date': d.strftime('%Y%m%d'), 'exception_type': '1'})
        wt.writerow(dict(t, service_id=svc[k]))
        for x in body.split('\n'):
            r = x.split('\t'); r[it] = t['trip_id']; ws.writerow(r)
    log('GZM: %d różnych kursów, %d kursów w ciągu wszystkich dni' % (len(T), sum(len(x[2]) for x in T.values())))
    for f, _ in W.values(): f.close()
    for n in ('stops.txt', 'routes.txt', 'trips.txt', 'stop_times.txt'):
        if not os.path.exists(os.path.join(dest, n)): raise RuntimeError('GZM: brak ' + n)
    return True


if __name__ == '__main__':
    import sys
    build(sys.argv[1] if len(sys.argv) > 1 else 'gzm_out')
