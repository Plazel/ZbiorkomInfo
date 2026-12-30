#!/usr/bin/env python3
"""
Rozkłady Trójmiasta – generator danych dla strony.

Pobiera aktualne otwarte dane (GTFS) ZTM w Gdańsku, ZKM w Gdyni, rozkład kolei
(S1 SKM, S2 i S22 PKM/POLREGIO), ZDMiKP Bydgoszcz oraz rozkład MPK Nowy Sącz (z jego strony),
dołącza spisane ręcznie rozkłady Krynicy-Zdroju i Muszyny, przelicza trasy, warianty,
rozkłady i kolory linii i zapisuje je jako pliki JSON w katalogu data/ obok index.html.

Użycie:  python3 build.py              (zapisuje do ./data)
         python3 build.py inny/katalog
         python3 build.py --embed      (dodatkowo tworzy rozklady.html z wbudowanymi danymi,
                                        który działa po otwarciu prosto z dysku)
         python3 build.py --podklad    (wymusza ponowne pobranie podkładu mapy z OpenStreetMap;
                                        normalnie odświeżany raz w miesiącu)
Wymaga tylko Pythona 3.9+ (bez dodatkowych pakietów).
"""
import faulthandler as _fh, sys as _sys
_fh.dump_traceback_later(1800, repeat=True, file=_sys.stderr)   # (zawieszenie budowania 16.12 – bez śladu, gdzie stoi)
import csv, io, json, os, re, sys, time, collections, datetime, shutil, tempfile, urllib.request, zipfile, concurrent.futures, math

SOURCES = {
    'ztm':   'https://ckan.multimediagdansk.pl/dataset/c24aa637-3619-4dc2-a171-a23eec8f2172/resource/30e783e4-2bec-4a7d-bb22-ee3e3b26ca96/download/gtfsgoogle.zip',
    'ztrips': 'https://ckan.multimediagdansk.pl/dataset/c24aa637-3619-4dc2-a171-a23eec8f2172/resource/b15bb11c-7e06-4685-964e-3db7775f912f/download/trips.json',
    'zkm':   'https://api.zdiz.gdynia.pl/pt/gtfs.zip',
    'rail':  'zbiorkom:pkp',   # (kolej z zbiorkom.live – pliki przewoźników złożone przez kolej_zb.py; mkuran.pl dopiero, gdy ten zawiedzie – SOURCES_ALT)
    # ZDMiKP Bydgoszcz does not publish GTFS itself: this feed is converted from its official timetables (CC0)
    'byd':   'https://mkuran.pl/gtfs/bydgoszcz.zip',
    # Poznań (ZTM Poznań), Kraków (ZTP Kraków: buses A, trams T) and Warszawa (ZTM/WTP, converted to GTFS by mkuran.pl)
    'poz':   'https://www.ztm.poznan.pl/pl/dla-deweloperow/getGTFSFile',
    'krkA':  'https://gtfs.ztp.krakow.pl/GTFS_KRK_A.zip',
    'krkT':  'https://gtfs.ztp.krakow.pl/GTFS_KRK_T.zip',
    'waw':   'https://api.zbiorkom.live/api6-open/warsaw/gtfs/default',   # (zbiorkom.live; mkuran.pl dopiero, gdy ten nie odpowiada – SOURCES_ALT)
    'wej':   'https://mkuran.pl/gtfs/wejherowo.zip',   # MZK Wejherowo
    'ldz':   'https://otwarte.miasto.lodz.pl/wp-content/uploads/2025/06/GTFS.zip',   # Łódź (ZDiT Łódź, MPK-Łódź), official open data
    'prg':   'https://data.pid.cz/PID_GTFS.zip',   # Praha (PID, ROPID open data; the city lines are kept)
    # Berlin (VBB) and Hamburg (hvv): regional files, their city lines cut out by de_miasta.py; hvv's address changes with each
    # timetable, so it is looked up on the Transparenzportal when the build starts
    'ber':   'https://www.vbb.de/vbbgtfs',
    'ham':   None,
    # Wrocław and Lublin from zbiorkom.live's open API (the same trips its realtime feeds name; Wrocław's own portal refuses
    # the build's downloads), Bratislava (DPB, its GTFS at a fixed address)
    'wro':   'https://api.zbiorkom.live/api6-open/wroclaw/gtfs/default',
    'lub':   'https://api.zbiorkom.live/api6-open/lublin/gtfs/default',
    'bts':   'https://www.arcgis.com/sharing/rest/content/items/aba12fd2cbac4843bc7406151bc66106/data',
    # Amsterdam (GVB) i Den Haag (HTM) z krajowego pliku OVapi (CC0), Oslo (Ruter) z Entur (NLOD), Brno (IDS JMK, KORDIS, CC BY 4.0),
    # Ostrava (DPO) z krajowych danych CIS JŘ w GTFS (JrUtil) – linie miejskie wycinane przez de_miasta.py
    'nl':    'https://gtfs.ovapi.nl/nl/gtfs-nl.zip',
    'osl':   'https://storage.googleapis.com/marduk-production/outbound/gtfs/rb_rut-aggregated-gtfs.zip',
    'brg':   'https://storage.googleapis.com/marduk-production/outbound/gtfs/rb_sky-aggregated-gtfs.zip',   # (Bergen: Skyss przez Entur, NLOD)
    'brn':   'https://kordis-jmk.cz/gtfs/gtfs.zip',
    'ost':   'tangero:mhd',
    # Niemcy: München (MVV, CC BY 4.0 – MVG: U-Bahn, tramwaje, autobusy), Köln (VRS, dl-de/zero – KVB), Kiel (Schleswig-Holstein,
    # opendata.schleswig-holstein.de – KVG i promy SFK; adres pliku odczytywany przy budowie); Frankfurt (Oder) z pliku VBB (jak Berlin)
    'mvv':   'https://www.mvv-muenchen.de/fileadmin/mediapool/developer/opendata/gesamt_gtfs.zip',
    'vrs':   'https://download.vrsinfo.de/gtfs/GTFS_VRS_mit_SPNV.zip',
    'sh':    None,
    # Frankfurt nad Menem: RMV nie publikuje otwartego GTFS, a ogólnoniemiecki DELFI wymaga rejestracji – kopia DELFI z gtfs.de
    # (komunikacja lokalna, wolna licencja), z niej sieć traffiQ (U-Bahn, tramwaje, autobusy miejskie)
    'gtfsde': 'https://download.gtfs.de/germany/nv_free/latest.zip',   # (Ostrawa: GTFS z CIS JŘ od tangero – właściwe rodzaje linii; JrUtil w ostateczności)
}
XAREAS = ('ams', 'haa', 'osl', 'brg', 'brn', 'ost', 'ffo', 'muc', 'kol', 'kie', 'ffm')
DE_AREAS = ('ber', 'ham', 'ffo', 'muc', 'kol', 'kie', 'ffm')   # (miasta niemieckie: te same reguły nazw, peronów i rodzajów linii)   # (miasta dodane później: w tych samych miejscach co Bratysława i GZM)
HERE = os.path.dirname(os.path.abspath(__file__))
ARGS = [a for a in sys.argv[1:] if not a.startswith('--')]
EMBED = '--embed' in sys.argv
OUT = ARGS[0] if ARGS else os.path.join(HERE, 'data')
SCR = tempfile.mkdtemp(prefix='rozklady-')

def tangero_zip(part, dest):
    # najnowsze wydanie (tag data-RRRR-MM-DD): jeden ZIP z katalogami data/mhd, data/regional, data/merged; stop_times jako .gz –
    # przepakowane do zwykłego pliku GTFS z jednego katalogu
    import gzip
    req = urllib.request.Request('https://api.github.com/repos/tangero/jizdni-rady-czech-republic/releases/latest', headers={'User-Agent': 'rozklady-trojmiasto/1.0', 'Accept': 'application/vnd.github+json'})
    with urllib.request.urlopen(req, timeout=60) as r: rel = json.load(r)
    a = next(x for x in rel['assets'] if x['name'].endswith('.zip'))
    raw = dest + '.src'
    req = urllib.request.Request(a['browser_download_url'], headers={'User-Agent': 'rozklady-trojmiasto/1.0'})
    with urllib.request.urlopen(req, timeout=600) as r, open(raw, 'wb') as f: shutil.copyfileobj(r, f)
    pre = 'data/%s/' % part
    with zipfile.ZipFile(raw) as zi, zipfile.ZipFile(dest, 'w', zipfile.ZIP_DEFLATED) as zo:
        for n in zi.namelist():
            if not n.startswith(pre) or n.endswith('/'): continue
            b = n[len(pre):]
            if b.endswith('.gz'):
                with zi.open(n) as g, gzip.open(g) as src, zo.open(b[:-3], 'w', force_zip64=True) as out: shutil.copyfileobj(src, out)
            else:
                with zi.open(n) as src, zo.open(b, 'w', force_zip64=True) as out: shutil.copyfileobj(src, out)
    os.remove(raw)

def fetch(url, dest):
    if url == 'zbiorkom:pkp':
        import kolej_zb; kolej_zb.build(dest); return
    if url.startswith('tangero:'):   # (GTFS Czech z CIS JŘ – github.com/tangero/jizdni-rady-czech-republic, CC BY 4.0, Patrick Zandl)
        tangero_zip(url.split(':', 1)[1], dest); return
    req = urllib.request.Request(url, headers={'User-Agent': 'rozklady-trojmiasto/1.0'})
    with urllib.request.urlopen(req, timeout=300) as r, open(dest, 'wb') as f: shutil.copyfileobj(r, f)

# a source that cannot be fetched (its server down, its certificate lapsed…) does not stop the build: its last copy fetched is
# used (kept in cache/zrodla, which the GitHub workflow keeps between its runs) and the source is written into
# data/brak_zrodel.json; while that file lists any source, the workflow tries again every hour. With no copy kept yet, nothing
# is built (the data stays as it was) and the source is tried again the same way.
SRC_CACHE = os.path.join(HERE, 'cache', 'zrodla')
MISSING_F = os.path.join(OUT, 'brak_zrodel.json')
MISSING = {}
# wiarygodność rozkładów: uwagi kontroli (dziennik i data/kontrola.json), linie poprzedniego budowania (zapas.py) i miasta, których tym razem nie
# udało się ułożyć – te zostają takie, jak były opublikowane, zamiast znikać ze strony (kontrola przed zapisem indeksu, niżej)
import zapas, kontrola, ns_dni
UWAGI = []; FAILED = {}
def uwaga(kto, co):
    if [kto, co] not in UWAGI: UWAGI.append([kto, co]); print('UWAGA: %s – %s' % (kto, co))
def padl(kto, ktore, e):
    """kto – nazwa w uwagach, ktore(wpis linii) – jego linie, e – przyczyna"""
    FAILED[kto] = (ktore, '%s: %s' % (type(e).__name__, str(e)[:300]) if isinstance(e, Exception) else e); MISSING.setdefault(kto, FAILED[kto][1]); uwaga(kto, 'nie ułożono: ' + FAILED[kto][1])
PREV = zapas.Poprzednie(OUT, os.path.join(SCR, 'poprzednie'))

# the same feeds as kept by the Mobility Database (MobilityData, its copy of each feed, refreshed daily): tried when the
# source itself cannot be fetched, before the copy kept here
SOURCES_ALT = {
    'zkm': 'https://files.mobilitydatabase.org/mdb-2094/latest.zip',
    'ztm': 'https://files.mobilitydatabase.org/mdb-1014/latest.zip',
    'ber': 'https://files.mobilitydatabase.org/mdb-782/latest.zip',
    'ham': 'https://files.mobilitydatabase.org/mdb-3362/latest.zip',
    'waw': 'https://mkuran.pl/gtfs/warsaw.zip',   # (mkuran.pl: ostateczność)
    'rail': 'https://mkuran.pl/gtfs/polish_trains.zip',   # (mkuran.pl: ostateczność)
    'ost': 'https://data.jr.ggu.cz/results/latest/JDF_merged_GTFS.zip',
}

# nowy plik przewoźnika obowiązujący dopiero od jakiejś daty (np. DPB Bratysława: plik z 27.11 od 1.12): do tego dnia kursy
# z poprzedniego pliku (zachowany obok jako <klucz>.prev) – inaczej w dni przed tą datą żadna linia „nie kursuje”
def feed_start(zp):
    try:
        z = zipfile.ZipFile(zp); fi = ''
        if 'feed_info.txt' in z.namelist(): fi = (next(csv.DictReader(io.TextIOWrapper(z.open('feed_info.txt'), encoding='utf-8-sig')), {}).get('feed_start_date') or '').strip()
        ds = []
        if 'calendar.txt' in z.namelist():
            ds += [r['start_date'] for r in csv.DictReader(io.TextIOWrapper(z.open('calendar.txt'), encoding='utf-8-sig')) if any(r.get(w) == '1' for w in ('monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday'))]
        if 'calendar_dates.txt' in z.namelist():
            ds += [r['date'] for r in csv.DictReader(io.TextIOWrapper(z.open('calendar_dates.txt'), encoding='utf-8-sig')) if r.get('exception_type') == '1']
        return max([x for x in (fi, min(ds, default='')) if x], default=None)   # (późniejsza z dat: opis pliku bywa ogólny, a kursy zaczynają się dopiero od zmiany rozkładu)
    except Exception: return None
def merge_prev(key, folder, cut=None):
    """nowy plik przewoźnika zaczyna się dopiero od jakiegoś dnia: dni do tej daty z poprzedniego pliku (<klucz>.prev). Dotyczy każdego źródła
    (wcześniej tylko Wrocławia, Lublina i Bratysławy); cut – wycięcie miasta z pliku krajowego, to samo co dla nowego pliku"""
    kept = os.path.join(SRC_CACHE, key); pv = kept + '.prev'; td = datetime.date.today()
    if not os.path.exists(pv) or not zipfile.is_zipfile(pv) or not os.path.isdir(folder): return
    ns = feed_start(kept)
    if not ns or ns <= td.strftime('%Y%m%d'): return
    if cut:
        d = os.path.join(SCR, 'prev_cut'); shutil.rmtree(d, ignore_errors=True); cut(pv, d); pv = d + '.zip'
        with zipfile.ZipFile(pv, 'w') as z:
            for f in os.listdir(d): z.write(os.path.join(d, f), f)
        shutil.rmtree(d)
    p = lambda x: datetime.datetime.strptime(x, '%Y%m%d').date()
    dni = {(td + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(-14, (p(ns) - td).days)}
    n = merge_dates(folder, pv, 'p_', dni)
    if cut: os.remove(pv)
    print('%s: nowy plik obowiązuje od %s – dni wcześniejsze z poprzedniego pliku (%d kursów)' % (key, ns, n))

def merge_dates(folder, zp, pre, dates):
    """dopisuje do rozpakowanego pliku kursy drugiego pliku tylko z podanych dni; identyfikatory kursów, kalendarzy i przebiegów z przedrostkiem"""
    z = zipfile.ZipFile(zp); names = set(z.namelist())
    rows = lambda n: csv.DictReader(io.TextIOWrapper(z.open(n), encoding='utf-8-sig')) if n in names else ()
    W = ['monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday']; on = set()
    for c in rows('calendar.txt'):
        for d in dates:
            if c['start_date'] <= d <= c['end_date'] and c[W[datetime.datetime.strptime(d, '%Y%m%d').weekday()]] == '1': on.add((c['service_id'], d))
    for c in rows('calendar_dates.txt'):
        if c['date'] in dates: (on.add if c['exception_type'] == '1' else on.discard)((c['service_id'], c['date']))
    def add(n, rs, key=None, hd=None):
        fp = os.path.join(folder, n); have = set(); hdr = hd
        if os.path.exists(fp):
            with open(fp, encoding='utf-8-sig', newline='') as f: q = csv.DictReader(f); hdr = q.fieldnames; have = {r[key] for r in q} if key else have
            if open(fp, 'rb').read()[-1:] not in (b'\n', b''): open(fp, 'a').write('\n')
        elif hdr: open(fp, 'w', encoding='utf-8').write(','.join(hdr) + '\n')
        else: return
        with open(fp, 'a', encoding='utf-8', newline='') as f:
            w = csv.DictWriter(f, hdr, extrasaction='ignore', restval='')
            w.writerows(r for r in rs if not key or r[key] not in have)
    sv = {a for a, _ in on}; tr = [dict(t, trip_id=pre + t['trip_id'], service_id=pre + t['service_id'], shape_id=pre + t['shape_id'] if t.get('shape_id') else '') for t in rows('trips.txt') if t['service_id'] in sv]
    ti = {t['trip_id'] for t in tr}; sh = {t['shape_id'] for t in tr}
    add('stops.txt', rows('stops.txt'), 'stop_id'); add('routes.txt', rows('routes.txt'), 'route_id'); add('trips.txt', tr)
    add('calendar_dates.txt', [{'service_id': pre + a, 'date': d, 'exception_type': '1'} for a, d in sorted(on)], hd=['service_id', 'date', 'exception_type'])
    add('stop_times.txt', (dict(r, trip_id=pre + r['trip_id']) for r in rows('stop_times.txt') if pre + r['trip_id'] in ti))
    add('shapes.txt', (dict(r, shape_id=pre + r['shape_id']) for r in rows('shapes.txt') if pre + r['shape_id'] in sh))
    add('frequencies.txt', [dict(r, trip_id=pre + r['trip_id']) for r in rows('frequencies.txt') if pre + r['trip_id'] in ti], hd=['trip_id', 'start_time', 'end_time', 'headway_secs', 'exact_times'])
    return len(tr)
def poz_all(folder, get=None):
    """Poznań: ZTM wystawia rozkład w wielu plikach po kilka dni (24.12.2026: 23–24.12, 25.12, 26.12), a adres ogólny oddaje tylko ostatni – od 26.12,
    bez dnia dzisiejszego. Tu wszystkie dni od 14 dni wstecz (wzór dni roboczych) do końca, każdy dzień z najnowszego pliku, który go ma;
    plik z dniem dzisiejszym bez przedrostka kursów (numery kursów zgodne z danymi na żywo)"""
    U = 'https://www.ztm.poznan.pl/otwarte-dane/gtfsfiles/'; F_ = 'https://www.ztm.poznan.pl/pl/dla-deweloperow/getGTFSFile/?file=%s_%s.zip'
    P_ = lambda x: datetime.datetime.strptime(x, '%Y%m%d').date(); td = datetime.date.today(); t0 = td.strftime('%Y%m%d'); tmp = folder.rstrip('/') + '_f'
    shutil.rmtree(tmp, ignore_errors=True); os.makedirs(tmp)
    if not get: get = lambda u, f: fetch(u, f)
    get(U, tmp + '/l.html'); L = sorted(set(re.findall(r'file=(\d{8})_(\d{8})\.zip', open(tmp + '/l.html', encoding='utf-8', errors='ignore').read())), reverse=True)
    lo = (td - datetime.timedelta(days=14)).strftime('%Y%m%d'); done = set(); T = []
    for a, b in L:
        ds = {(P_(a) + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range((P_(b) - P_(a)).days + 1)} - done; ds = {d for d in ds if d >= lo}
        if not ds: continue
        f = '%s/%s_%s.zip' % (tmp, a, b)
        try: get(F_ % (a, b), f); zipfile.ZipFile(f).testzip()
        except Exception as e: print('Poznań: plik %s_%s pominięty (%s)' % (a, b, e)); continue
        done |= ds; T.append((f, ds))
    if not T or max(done) < t0: raise ValueError('brak plików z dniem dzisiejszym')
    base = next((x for x in T if t0 in x[1]), T[0]); T.remove(base)
    out = folder.rstrip('/') + '_n'; shutil.rmtree(out, ignore_errors=True); os.makedirs(out); z = zipfile.ZipFile(base[0])
    for n in ('agency.txt', 'stops.txt', 'routes.txt'): z.extract(n, out)
    for n in ('trips.txt', 'stop_times.txt', 'shapes.txt'): open(out + '/' + n, 'wb').write(z.open(n).readline())
    c = [merge_dates(out, f, pre, ds) for f, ds, pre in [(*base, '')] + [(f, ds, 'q%d_' % i) for i, (f, ds) in enumerate(T)]]
    shutil.rmtree(folder, ignore_errors=True); os.rename(out, folder); shutil.rmtree(tmp)
    print('Poznań: %d plików, dni %s – %d, kursów %d' % (len(c), min(done), int(max(done)), sum(c)))

def full_until(folder):
    """ostatni dzień z pełnym rozkładem w rozpakowanym pliku (co najmniej 12 % kursów najpełniejszego dnia)"""
    R = lambda n: csv.DictReader(open(os.path.join(folder, n), encoding='utf-8-sig')) if os.path.exists(os.path.join(folder, n)) else ()
    sv = collections.Counter(t['service_id'] for t in R('trips.txt')); D = collections.defaultdict(set)
    W = ['monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday']; P_ = lambda x: datetime.datetime.strptime(x, '%Y%m%d').date()
    for c in R('calendar.txt'):
        a, b = P_(c['start_date']), P_(c['end_date'])
        while a <= b:
            if c[W[a.weekday()]] == '1': D[c['service_id']].add(a.strftime('%Y%m%d'))
            a += datetime.timedelta(days=1)
    for c in R('calendar_dates.txt'): (D[c['service_id']].add if c['exception_type'] == '1' else D[c['service_id']].discard)(c['date'])
    n = collections.Counter()
    for k, v in sv.items():
        for d in D[k]: n[d] += v
    return max((d for d in n if n[d] >= .12 * max(n.values())), default=None)
def merge_waw(folder, zp, after):
    """Warszawa: plik z zbiorkom.live ma pełny rozkład tylko na kilka najbliższych dni (24.12.2026: do 1.01, dalej po 4 kursy dziennie) – dni po
    dacie `after` z pliku mkuran.pl, na tych samych przystankach (nazwa i numer słupka: „Kijowska” + „01” = „Kijowska 01”); kolej SKM pominięta –
    jest dokładana z osobnego pliku"""
    z = zipfile.ZipFile(zp); rows = lambda n: csv.DictReader(io.TextIOWrapper(z.open(n), encoding='utf-8-sig'))
    def add(n, rs):
        fp = os.path.join(folder, n)
        with open(fp, encoding='utf-8-sig') as f: hdr = next(csv.reader(f))
        tail = open(fp, 'rb').read()[-1:]; c = 0
        with open(fp, 'a', encoding='utf-8', newline='') as f:
            if tail not in (b'\n', b''): f.write('\n')
            w = csv.DictWriter(f, hdr, extrasaction='ignore', restval='')
            for r in rs: w.writerow(r); c += 1
        return c
    old = {}   # (śladowe kursy pliku zbiorkom.live po tej dacie – usunięte, dni są w całości z drugiego pliku)
    cf = os.path.join(folder, 'calendar_dates.txt'); cd = list(csv.DictReader(open(cf, encoding='utf-8-sig'))); hdr = list(cd[0])
    with open(cf, 'w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, hdr); w.writeheader(); w.writerows(r for r in cd if r['date'] <= after)
    nz = lambda t: re.sub(r'[^0-9a-ząćęłńóśźż]', '', t.lower())
    for r in csv.DictReader(open(os.path.join(folder, 'stops.txt'), encoding='utf-8-sig')):
        if (r.get('location_type') or '0') == '0': old.setdefault(nz(r['stop_name']), []).append((r['stop_id'], float(r['stop_lat'] or 0), float(r['stop_lon'] or 0)))
    keep_r = {r['route_id']: r for r in rows('routes.txt') if r['route_type'] in ('0', '1', '3', '11')}
    have = {r['route_short_name']: r['route_id'] for r in csv.DictReader(open(os.path.join(folder, 'routes.txt'), encoding='utf-8-sig'))}
    rid = {k: have.get(r['route_short_name'], 'm_' + k) for k, r in keep_r.items()}
    dates = [dict(r, service_id='m_' + r['service_id']) for r in rows('calendar_dates.txt') if r['exception_type'] == '1' and r['date'] > after]
    svc = {r['service_id'] for r in dates}
    trips = [dict(t, trip_id='m_' + t['trip_id'], service_id='m_' + t['service_id'], route_id=rid[t['route_id']], brigade=t.get('block_short_name') or '', block_id='', shape_id='m_' + t['shape_id'] if t.get('shape_id') else '')
             for t in rows('trips.txt') if t['route_id'] in rid and 'm_' + t['service_id'] in svc]
    tids = {t['trip_id'] for t in trips}; shp = {t['shape_id'] for t in trips}
    st = {r['stop_id']: r for r in rows('stops.txt')}; sid = {}; new = []
    def stop(i):
        if i not in sid:
            # (ta sama nazwa i numer bywają w dwóch miejscowościach – „Wspólna 01”, „Marysin 01”, „Solec 01”… – słupek najbliższy, nie pierwszy z brzegu:
            #  linie 115, 173, L28 jechały od 2.01.2027 przez przystanki 11–27 km dalej; bez słupka do 1 km – osobny przystanek)
            r = st[i]; full = (r['stop_name'] + ' ' + (r.get('stop_code') or '')).strip(); la, lo = float(r['stop_lat'] or 0), float(r['stop_lon'] or 0)
            q = min(((math.hypot((a - la) * 111320, (b - lo) * 68200), k) for k, a, b in old.get(nz(full), ())), default=(9e9, ''))
            sid[i] = q[1] if q[0] < 1000 else 'm_' + i
            if sid[i] == 'm_' + i: new.append(dict(r, stop_id=sid[i], stop_name=full, parent_station='', location_type='0'))
        return sid[i]
    # kierunki: drugi plik numeruje je inaczej (M1, M2, 126 – odwrotnie), a metra (kolej) orient_dirs nie poprawia – kierunek z par kolejnych przystanków
    # w kursach pierwszego pliku; przebieg bez takiej wskazówki (dojazdy do zajezdni) – jak większość kursów linii
    bn = lambda x: re.sub(r'\s+[A-Z]?\d+$', '', x).strip().lower(); nm = {r['stop_id']: bn(r['stop_name']) for r in csv.DictReader(open(os.path.join(folder, 'stops.txt'), encoding='utf-8-sig'))}
    def seqs(it, nam):
        q = collections.defaultdict(list)
        for r in it: q[r['trip_id']].append((int(r['stop_sequence']), nam(r['stop_id'])))
        return {t: tuple(x for _, x in sorted(v)) for t, v in q.items()}
    td = {t['trip_id']: (t['route_id'], t.get('direction_id') or '0') for t in csv.DictReader(open(os.path.join(folder, 'trips.txt'), encoding='utf-8-sig'))}
    pr = collections.defaultdict(collections.Counter)
    for (k, q), c in collections.Counter((td[t], q) for t, q in seqs(csv.DictReader(open(os.path.join(folder, 'stop_times.txt'), encoding='utf-8-sig')), lambda i: nm.get(i, i)).items() if t in td).items():
        for x in zip(q, q[1:]): pr[k][x] += c
    sq = {'m_' + t: q for t, q in seqs((r for r in rows('stop_times.txt') if 'm_' + r['trip_id'] in tids), lambda i: bn(st[i]['stop_name'])).items()}; way = {}; vote = collections.Counter(); fl = collections.Counter()
    for t in trips:
        k = (t['route_id'], sq.get(t['trip_id'], ()), t.get('direction_id') or '0')
        if k not in way:
            v = [sum(x in pr[k[0], d] for x in zip(k[1], k[1][1:])) for d in '01']; way[k] = None if v[0] == v[1] else '01'[v[1] > v[0]]
        if way[k]: vote[k[0]] += 1 if way[k] != k[2] else -1
    for t in trips:
        d = t.get('direction_id') or '0'; w = way[t['route_id'], sq.get(t['trip_id'], ()), d] or ('10'[int(d)] if vote[t['route_id']] > 0 else d)
        fl[t['route_id']] += w != d; t['direction_id'] = w
    print('Warszawa: kierunki z pierwszego pliku – zmienione %d kursów, linie: %s' % (sum(fl.values()), ', '.join(sorted(k for k, v in fl.items() if v))[:300]))
    n = add('stop_times.txt', (dict(r, trip_id='m_' + r['trip_id'], stop_id=stop(r['stop_id'])) for r in rows('stop_times.txt') if 'm_' + r['trip_id'] in tids))
    add('stops.txt', new); add('routes.txt', [dict(r, route_id=rid[k]) for k, r in keep_r.items() if rid[k].startswith('m_')]); add('trips.txt', trips); add('calendar_dates.txt', dates)
    if 'shapes.txt' in z.namelist(): add('shapes.txt', (dict(r, shape_id='m_' + r['shape_id']) for r in rows('shapes.txt') if 'm_' + r['shape_id'] in shp))
    if 'frequencies.txt' in z.namelist() and os.path.exists(os.path.join(folder, 'frequencies.txt')): add('frequencies.txt', [dict(r, trip_id='m_' + r['trip_id']) for r in rows('frequencies.txt') if 'm_' + r['trip_id'] in tids])
    print('Warszawa: dni od %s z mkuran.pl – %d kursów, przystanki dopasowane %d, dodane %d' % (min((r['date'] for r in dates), default='–'), len(trips), len(sid) - len(new), len(new)))

# komunikacja miejska kursuje też w soboty i niedziele: plik bez żadnego kursu w weekend (np. ZKM Gdynia 30.11.2026 – same dni
# robocze) jest uszkodzony – odrzucony jak nieudane pobranie (następne źródło albo zachowana kopia)
NEED_WEEKEND = {'zkm', 'ztm'}
def weekend_ok(zp):
    try:
        z = zipfile.ZipFile(zp); names = set(z.namelist())
        if 'calendar.txt' in names:
            for r in csv.DictReader(io.TextIOWrapper(z.open('calendar.txt'), encoding='utf-8-sig')):
                if r.get('saturday') == '1' or r.get('sunday') == '1': return True
        if 'calendar_dates.txt' in names:
            for r in csv.DictReader(io.TextIOWrapper(z.open('calendar_dates.txt'), encoding='utf-8-sig')):
                d = r.get('date', '')
                if r.get('exception_type') == '1' and len(d) == 8 and datetime.date(int(d[:4]), int(d[4:6]), int(d[6:])).weekday() >= 5: return True
        return False
    except Exception: return True
def feed_last(zp):
    """ostatni dzień, który obejmuje plik GTFS (RRRRMMDD), None – nie wiadomo"""
    try:
        z = zipfile.ZipFile(zp); names = set(z.namelist()); m = ''
        for n, f in (('calendar.txt', 'end_date'), ('calendar_dates.txt', 'date')):
            if n in names:
                for r in csv.DictReader(io.TextIOWrapper(z.open(n), encoding='utf-8-sig')):
                    if f == 'date' and r.get('exception_type') == '2': continue
                    if f == 'end_date' and not any(r.get(w) == '1' for w in ('monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday')): continue
                    m = max(m, r.get(f) or '')
        return m or None
    except Exception: return None
# (plik, który się skończył – Hamburg: kopia Mobility Database do 12.12.2026 – to nie jest rozkład: najpierw następne źródło, potem zachowana kopia,
#  jeśli jest nowsza; dawniej taki plik nadpisywał dobrą kopię i miasto zostawało bez linii)
def feed_old(zp):
    l = feed_last(zp); return bool(l) and l < datetime.date.today().strftime('%Y%m%d')
# źródło zapasowe gorsze od pliku przewoźnika: gdy przewoźnik chwilowo nie odpowiada, najpierw zachowana kopia JEGO pliku (do 14 dni, obejmująca najbliższy tydzień),
#  dopiero potem zapas (Ostrawa 25.12.2026: krajowy plik CIS JŘ bez rozkładu świątecznego 28–31.12 i z podwójnymi kursami zastąpił dobry plik DPO)
KOPIA_NAJPIERW = {'ost'}
def kopia_dobra(key, kept):
    try:
        return (key in KOPIA_NAJPIERW and zipfile.is_zipfile(kept) and os.path.exists(kept + '.wlasny') and time.time() - os.path.getmtime(kept) < 14 * 86400
                and (feed_last(kept) or '') >= (datetime.date.today() + datetime.timedelta(days=7)).strftime('%Y%m%d'))
    except Exception: return False
def opublikowane_dobre(key):
    """dane linii na stronie z pliku przewoźnika (nie ze źródła zapasowego), obejmujące najbliższy tydzień – zostają zamiast gorszego zapasu"""
    try:
        if key not in KOPIA_NAJPIERW: return False
        k = json.load(open(OUT + '/kontrola.json', encoding='utf-8'))
        if any(u[0] == key and 'ze źródła zapasowego' in u[1] for u in k.get('uwagi') or ()): return False
        l = {r['op'] for r in PREV.ix['routes'] if r.get('rp') and key in (r.get('c') or ())}
        return bool(l) and min((PREV.ix.get('dtEnd') or {}).get(o) or '' for o in l) >= (datetime.date.today() + datetime.timedelta(days=7)).strftime('%Y%m%d')
    except Exception as e: print('%s: opublikowane dane niesprawdzone (%s)' % (key, e)); return False
def fetch_src(key, dest):
    kept = os.path.join(SRC_CACHE, key); err = None
    for url in [u for u in [SOURCES[key]] + ([SOURCES_ALT[key]] if key in SOURCES_ALT else []) if u]:
        if url != SOURCES[key] and err:
            print('UWAGA: %s – źródło przewoźnika: %s: %s' % (key, type(err).__name__, str(err)[:300]))   # (przyczyna w dzienniku także wtedy, gdy zadziała zapas)
            if kopia_dobra(key, kept): break
            if opublikowane_dobre(key):
                MISSING[key] = '%s: %s' % (type(err).__name__, str(err)[:300]); uwaga(key, 'niedostępne (%s) – zostają opublikowane dane przewoźnika' % MISSING[key]); return False
        try:
            fetch(url, dest)
            # a page of an error or a half-downloaded file instead of the feed: not kept, the next source (or the copy kept) is used
            if dest.endswith('.zip') and not zipfile.is_zipfile(dest): raise ValueError('pobrany plik nie jest archiwum ZIP (%d B)' % os.path.getsize(dest))
            # (archiwum uszkodzone w środku albo bez podstawowych tabel – tak samo; wcześniej zatrzymywało całe budowanie przy rozpakowywaniu)
            if dest.endswith('.zip'):
                with zipfile.ZipFile(dest) as _z:
                    if _z.testzip() or not {'stops.txt', 'routes.txt', 'trips.txt', 'stop_times.txt'} <= set(_z.namelist()): raise ValueError('uszkodzone archiwum albo brak tabel GTFS')
            if key in NEED_WEEKEND and not weekend_ok(dest): raise ValueError('plik bez kursów w soboty i niedziele')
            if dest.endswith('.zip') and feed_old(dest):
                shutil.copyfile(dest, dest + '.old'); raise ValueError('plik nieaktualny – rozkład tylko do %s' % feed_last(dest))
            os.makedirs(SRC_CACHE, exist_ok=True)
            # (nowy plik od przyszłej daty: poprzedni, obowiązujący dziś, zachowany obok)
            try:
                td = datetime.date.today().strftime('%Y%m%d'); ns = feed_start(dest)
                if ns and ns > td and os.path.exists(kept) and (feed_start(kept) or '0') <= td: shutil.copyfile(kept, kept + '.prev')
                elif ns and ns <= td and os.path.exists(kept + '.prev'): os.remove(kept + '.prev')
            except Exception: pass
            shutil.copyfile(dest, kept)
            if key in KOPIA_NAJPIERW:   # (znacznik: kopia z pliku przewoźnika, nie ze źródła zapasowego)
                if url == SOURCES[key]: open(kept + '.wlasny', 'w').close()
                elif os.path.exists(kept + '.wlasny'): os.remove(kept + '.wlasny')
            if SOURCES[key] and url != SOURCES[key]: uwaga(key, 'ze źródła zapasowego (%s)%s' % (url, ' – źródło przewoźnika: %s: %s' % (type(err).__name__, str(err)[:200]) if err else '')); MISSING[key] = 'pobrane ze źródła zapasowego'
            return True
        except Exception as e:
            err = e
    if True:
        e = err
        MISSING[key] = '%s: %s' % (type(e).__name__, str(e)[:300])
        if os.path.exists(dest + '.old'):   # (wszystkie źródła przeterminowane: zachowana kopia tylko wtedy, gdy jest nowsza)
            if not os.path.exists(kept) or not zipfile.is_zipfile(kept) or (feed_last(kept) or '') <= (feed_last(dest + '.old') or ''):
                uwaga(key, MISSING.pop(key)); os.replace(dest + '.old', dest); return True
            os.remove(dest + '.old')
        if not os.path.exists(kept) or (dest.endswith('.zip') and not zipfile.is_zipfile(kept)): return False
        uwaga(key, 'niedostępne (%s) – użyta ostatnia pobrana kopia z %s' % (MISSING[key], time.strftime('%d.%m.%Y %H:%M', time.localtime(os.path.getmtime(kept)))))
        shutil.copyfile(kept, dest)
        return True

def write_missing():
    if MISSING:
        json.dump({'sprawdzono': time.strftime('%Y-%m-%d %H:%M'), 'zrodla': MISSING}, open(MISSING_F, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    elif os.path.exists(MISSING_F): os.remove(MISSING_F)

print('Pobieranie danych…')
_lost = []
for key, sub in (('ztm', 'gtfs/x'), ('zkm', 'gdy'), ('rail', 'tr'), ('byd', 'byd'), ('poz', 'poz'), ('krkA', 'krkA'), ('krkT', 'krkT'), ('waw', 'waw'), ('wej', 'wej'), ('ldz', 'ldz'), ('prg', 'prg')):
    z = os.path.join(SCR, key + '.zip')
    # (bez pliku i bez zachowanej kopii: Trójmiasto, Bydgoszcz i kolej wstrzymują budowanie, inne miasto zostaje z poprzednimi danymi)
    if not fetch_src(key, z):
        if key in ('ztm', 'zkm', 'rail', 'byd'): _lost.append(key)
        continue
    zipfile.ZipFile(z).extractall(os.path.join(SCR, sub)); os.remove(z)
    try: merge_prev(key, os.path.join(SCR, sub))
    except Exception as e: uwaga(key, 'dni sprzed nowego pliku nieuzupełnione (%s)' % e)
try: poz_all(os.path.join(SCR, 'poz'))
except Exception as e: uwaga('ZTM Poznań', 'tylko ostatni plik (%s)' % e)
if not fetch_src('ztrips', os.path.join(SCR, 'ztrips.json')): _lost.append('ztrips')
# Warszawa z zbiorkom.live: numer słupka na końcu nazwy („Woronicza 04”), bez kolei SKM w pliku (dokładane z jego pliku SKM Warszawa)
WAW_ZB = os.path.exists(SCR + '/waw/stops.txt') and 'stop_code' not in open(SCR + '/waw/stops.txt', encoding='utf-8-sig').readline()
if WAW_ZB:
    try:
        _fu = full_until(SCR + '/waw')
        if _fu and _fu < (datetime.date.today() + datetime.timedelta(days=28)).strftime('%Y%m%d'):
            fetch(SOURCES_ALT['waw'], SCR + '/waw2.zip'); merge_waw(SCR + '/waw', SCR + '/waw2.zip', _fu); os.remove(SCR + '/waw2.zip')
    except Exception as e: uwaga('ZTM Warszawa', 'dni po %s bez uzupełnienia (%s)' % (_fu, e))
# Berlin and Hamburg: without their file (and no copy kept) those two cities are only left out, the rest is built
import de_miasta
DE_ALT = set()   # (miasta wzięte z gtfs.de zamiast z pliku przewoźnika)
def dir_last(folder):
    """ostatni dzień z kursami w rozpakowanym pliku GTFS"""
    m = ''
    for n, f in (('calendar.txt', 'end_date'), ('calendar_dates.txt', 'date')):
        if os.path.exists(os.path.join(folder, n)):
            for r in csv.DictReader(open(os.path.join(folder, n), encoding='utf-8-sig')):
                if f == 'date' and r.get('exception_type') == '2': continue
                m = max(m, r.get(f) or '')
    return m or None
try: SOURCES['ham'] = de_miasta.hvv_url()
except Exception as e: print('hvv: adres pliku nieznany (%s), kopia Mobility Database' % e)
for key in ('ber', 'ham'):
    z = os.path.join(SCR, key + '.zip')
    try:
        if fetch_src(key, z):
            de_miasta.cut(z, os.path.join(SCR, key), key); merge_prev(key, os.path.join(SCR, key), lambda q, d: de_miasta.cut(q, d, key))
            if key == 'ber':   # (Frankfurt (Oder): SVF z tego samego pliku VBB)
                try: de_miasta.cut(z, os.path.join(SCR, 'ffo'), 'ffo'); merge_prev(key, os.path.join(SCR, 'ffo'), lambda q, d: de_miasta.cut(q, d, 'ffo'))
                except Exception as e: print('ffo: pominięty (%s)' % e)
            os.remove(z)
    except Exception as e: print('%s: pominięty (%s)' % (key, e))
try:
    import flensburg_gtfs; SOURCES['sh'] = flensburg_gtfs.current_url()
except Exception as e: print('sh: adres pliku nieznany (%s)' % e)
for key, areas in (('nl', ('ams', 'haa')), ('osl', ('osl',)), ('brg', ('brg',)), ('brn', ('brn',)), ('ost', ('ost',)), ('mvv', ('muc',)), ('vrs', ('kol',)), ('sh', ('kie',)), ('gtfsde', ('ffm',))):
    z = os.path.join(SCR, key + '.zip')
    try:
        if fetch_src(key, z):
            for a in areas:
                try: de_miasta.cut(z, os.path.join(SCR, a), a); merge_prev(key, os.path.join(SCR, a), lambda q, d: de_miasta.cut(q, d, a))
                except Exception as e: print('%s: pominięty (%s)' % (a, e))
            # Hamburg i Kolonia: gdy plik przewoźnika się skończył albo go nie ma (portal hvv nie odpowiada; VRS: rozkład do 12.12.2026) – z tego
            # samego ogólnoniemieckiego pliku gtfs.de (linie KVB są w nim pod nazwą związku „Verkehrsverbund Rhein-Sieg”)
            if key == 'gtfsde':
                for a in ('ham', 'kol'):
                    f_ = os.path.join(SCR, a); l_ = dir_last(f_)
                    if l_ and l_ >= datetime.date.today().strftime('%Y%m%d'): continue
                    try:
                        de_miasta.cut(z, f_ + '_de', a + '_de'); shutil.rmtree(f_, ignore_errors=True); os.rename(f_ + '_de', f_); DE_ALT.add(a)
                        print('UWAGA: %s z pliku gtfs.de (plik przewoźnika %s)' % (a, 'tylko do ' + l_ if l_ else 'niedostępny'))
                        if a == 'ham':
                            zs = os.path.join(SCR, 'rv.zip'); fetch('https://download.gtfs.de/germany/rv_free/latest.zip', zs)
                            de_miasta.cut(zs, os.path.join(SCR, 'hamS'), 'ham_s'); os.remove(zs)
                    except Exception as e: print('%s: gtfs.de – błąd (%s)' % (a, e))
            os.remove(z)
        else: print('%s: pominięty (brak pliku)' % key)
    except Exception as e: print('%s: pominięty (%s)' % (key, e))
# Wrocław, Lublin, Bratislava: without their file (and no copy kept) only these cities are left out
for key in ('wro', 'lub', 'bts'):
    z = os.path.join(SCR, key + '.zip')
    try:
        if fetch_src(key, z):
            zipfile.ZipFile(z).extractall(os.path.join(SCR, key)); os.remove(z); merge_prev(key, os.path.join(SCR, key))
        else: print('%s: pominięty (brak pliku)' % key)
    except Exception as e: print('%s: pominięty (%s)' % (key, e))
# Górnośląsko-Zagłębiowska Metropolia (ZTM GZM): oficjalne otwarte dane, kilka plików na kolejne dni łączone w jeden (gzm_gtfs.py);
# bez nich (i bez zachowanej kopii) tylko GZM jest pominięta
try:
    import gzm_gtfs
    _gk = os.path.join(SRC_CACHE, 'gzm.zip')
    try:
        gzm_gtfs.build(os.path.join(SCR, 'gzm'), rt_dir=os.path.join(SCR, 'gzm_rt'), prev=_gk)
        os.makedirs(SRC_CACHE, exist_ok=True)
        with zipfile.ZipFile(_gk, 'w', zipfile.ZIP_DEFLATED) as _z:
            for _f in os.listdir(os.path.join(SCR, 'gzm')): _z.write(os.path.join(SCR, 'gzm', _f), _f)
        # (pliki do indeksu kursów na żywo – też zachowane, gdy portal następnym razem nie odpowie)
        _gr = os.path.join(SCR, 'gzm_rt')
        if os.path.isdir(_gr):
            with zipfile.ZipFile(os.path.join(SRC_CACHE, 'gzm_rt.zip'), 'w', zipfile.ZIP_DEFLATED) as _z:
                for _d, _, _fs in os.walk(_gr):
                    for _f in _fs: _z.write(os.path.join(_d, _f), os.path.relpath(os.path.join(_d, _f), _gr))
    except Exception as e:
        MISSING['gzm'] = '%s: %s' % (type(e).__name__, str(e)[:300])
        if os.path.exists(_gk) and zipfile.is_zipfile(_gk):
            print('UWAGA: gzm niedostępne (%s) – użyta ostatnia pobrana kopia' % MISSING['gzm']); zipfile.ZipFile(_gk).extractall(os.path.join(SCR, 'gzm'))
            _grz = os.path.join(SRC_CACHE, 'gzm_rt.zip')
            if os.path.exists(_grz) and zipfile.is_zipfile(_grz): zipfile.ZipFile(_grz).extractall(os.path.join(SCR, 'gzm_rt'))
        else: print('gzm: pominięty (%s)' % e)
except Exception as e: print('gzm: pominięty (%s)' % e)
if _lost:
    print('BRAK DANYCH (i brak zachowanej kopii): %s – dane bez zmian, ponowna próba za godzinę' % ', '.join(_lost))
    os.makedirs(OUT, exist_ok=True); write_missing(); shutil.rmtree(SCR, ignore_errors=True); sys.exit(0)
# Flensburg (Aktiv Bus Flensburg): cut out of the Schleswig-Holstein GTFS (opendata.schleswig-holstein.de), its platforms from gtfs.de, kept a week in cache/fl
try:
    import flensburg_gtfs
    _fc = os.path.join(HERE, 'cache', 'fl')
    # the timetable from the Schleswig-Holstein file (its trips carry their directions); only the platforms (B1, B2…) from gtfs.de
    _src = open(_fc + '/zrodlo.txt').read().strip() if os.path.exists(_fc + '/zrodlo.txt') else ''
    _fresh = os.path.exists(_fc + '/stop_times.txt') and _src.startswith('sh') and 'reg2' in _src and (datetime.datetime.now().timestamp() - os.path.getmtime(_fc + '/stop_times.txt')) < 6 * 86400
    if not _fresh:
        os.makedirs(os.path.dirname(_fc), exist_ok=True)
        try:
            _nw = _fc + '.new'; shutil.rmtree(_nw, ignore_errors=True); os.makedirs(_nw)   # (built aside, put in place of the old folder only when complete)
            flensburg_gtfs.build(flensburg_gtfs.current_url(), _nw); _src = 'sh+reg2'
            try: flensburg_gtfs.platforms_de(_nw); _src = 'sh+reg2+gtfs.de'
            except Exception as e: print('Flensburg: perony z gtfs.de pominięte (%s)' % e)
            open(_nw + '/zrodlo.txt', 'w').write(_src); shutil.rmtree(_fc, ignore_errors=True); os.replace(_nw, _fc)
        except Exception as e:
            print('Flensburg: dane Szlezwika-Holsztyna niedostępne (%s)' % e)
            if not os.path.exists(_fc + '/stop_times.txt'): flensburg_gtfs.build_de(_fc); open(_fc + '/zrodlo.txt', 'w').write('gtfs.de')
    shutil.copytree(_fc, os.path.join(SCR, 'fl'))
except Exception as e: print('Flensburg: bez danych (%s)' % e)

# representative days: the nearest Wednesday (or Tuesday/Thursday), Saturday and Sunday from today
TODAY = datetime.date.today()
def nearest(wds):
    for i in range(14):
        d = TODAY + datetime.timedelta(days=i)
        if d.weekday() in wds: return d.strftime('%Y%m%d')
# the timetable shows the nearest weekday, Saturday and Sunday counting from today (like the ZTM website)
WEEKS_N = 6   # (six weeks ahead: the page groups them into the periods a timetable is valid for)
WINDOW_DAYS = 7 * WEEKS_N
# (pokazywane są tylko całe tygodnie: ostatnia niedziela okna – okno od czwartku kończyło się w środę i ostatni tydzień był bez soboty i niedzieli)
WIN_SUN = TODAY + datetime.timedelta(days=WINDOW_DAYS - 1); WIN_SUN = (WIN_SUN - datetime.timedelta(days=(WIN_SUN.weekday() + 1) % 7)).strftime('%Y%m%d')
def pl_holidays(y):
    a = y % 19; b = y // 100; c = y % 100; d = (19 * a + b - b // 4 - (b - (8 * b + 13) // 25) + 15) % 30
    e = (32 + 2 * (b % 4) + 2 * (c // 4) - d - c % 4) % 7; f = d + e - 7 * ((a + 11 * d + 22 * e) // 451) + 114
    easter = datetime.date(y, f // 31, f % 31 + 1)
    fixed = [(1, 1), (1, 6), (5, 1), (5, 3), (8, 15), (11, 1), (11, 11), (12, 24), (12, 25), (12, 26)]
    return {datetime.date(y, m, d_).strftime('%Y%m%d') for m, d_ in fixed} | {(easter + datetime.timedelta(days=k)).strftime('%Y%m%d') for k in (0, 1, 60)}
# weeks counted from today; in each: the first weekday that is not a public holiday (built on 11 November, a Wednesday off in
# Poland, the week's weekday timetable was that holiday's and the real one showed as Thursday's special timetable), the
# Saturday and the Sunday -> keys w0 s0 h0, w1 s1 h1, ...
# (dni szczególne SPEC – święta, Wigilia, Sylwester, Wielki Piątek i Wielka Sobota: nigdy wzorem zwykłego dnia roboczego, soboty ani
#  niedzieli (26.12.2026 wypadł w sobotę i był „sobotą” całego tygodnia); każdy ma osobny wpis „x<data>”, gdy linia jeździ wtedy inaczej,
#  niż wynika z typu dnia – build_routes, klucze D<data> z choose)
_wh = pl_holidays(TODAY.year) | pl_holidays(TODAY.year + 1)
def _spec(y):
    E = max(d for d in pl_holidays(y) if d[4:6] in ('03', '04') )   # (Poniedziałek Wielkanocny)
    e = datetime.datetime.strptime(E, '%Y%m%d').date()
    return {(e - datetime.timedelta(days=k)).strftime('%Y%m%d') for k in (2, 3)} | {'%d1231' % y}
SPEC = _wh | _spec(TODAY.year) | _spec(TODAY.year + 1)
SPEC_WIN = [x for x in ((TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS)) if x in SPEC]
# dni powszednie wolne od szkoły w Małopolsce (te same co SCH_OFF w index.html) – linie z rozkładem „f” (MPGK, RAFATEX, Podegrodzie)
SCH_OFF = [('20261223', '20261231'), ('20270215', '20270228'), ('20270325', '20270330'), ('20270626', '20270831')]
sch_off = lambda dd: any(a <= dd <= b for a, b in SCH_OFF)
WEEKS = []; DAYS = {}
for wi in range(WEEKS_N):
    days = [TODAY + datetime.timedelta(days=7 * wi + i) for i in range(7)]
    def _rep(wds):
        c = [d for d in days if d.weekday() in wds]; ok = lambda d: d.strftime('%Y%m%d') not in SPEC
        r = next((d for d in c if ok(d)), None)
        if r: return r
        # (sobota albo niedziela świąteczna: zwykła z następnego tygodnia, a w ostatnim tygodniu okna – z poprzedniego)
        for k in (7, 14, -7, -14):
            for d in c:
                q = d + datetime.timedelta(days=k)
                if TODAY <= q < TODAY + datetime.timedelta(days=WINDOW_DAYS) and ok(q): return q
        return c[0]
    rep = {'w': _rep(range(5)), 's': _rep((5,)), 'h': _rep((6,))}
    WEEKS.append({'from': days[0].strftime('%Y%m%d'), 'to': days[-1].strftime('%Y%m%d'), **{k: v.strftime('%Y%m%d') for k, v in rep.items()}})
    for k, v in rep.items(): DAYS[k + str(wi)] = v.strftime('%Y%m%d')
OPEND = {}
os.makedirs(OUT + '/r', exist_ok=True)
for f in os.listdir(OUT + '/r'): os.remove(OUT + '/r/' + f)

def rd(path): return csv.DictReader(open(path, encoding='utf-8-sig'))
def tmin(t):
    # seconds are dropped, not rounded: printed timetables show 4:21 for 04:21:30 (DPB in Bratislava, imhd.sk)
    # (pusta godzina – GTFS pozwala podać ją tylko na niektórych przystankach: None, uzupełniana między sąsiednimi – godziny())
    if not t or not t.strip(): return None
    h, m = map(int, t.split(':')[:2]); return h * 60 + m
def godziny(rows, k=1):
    """przystanki kursu bez godziny (pole nr k): równo między najbliższymi podanymi, jak zaleca GTFS; dotąd taki plik zatrzymywał budowanie całego miasta"""
    if all(x[k] is not None for x in rows): return rows
    zn = [i for i, x in enumerate(rows) if x[k] is not None]; out = [list(x) for x in rows]
    if not zn: return []
    for i, x in enumerate(out):
        if x[k] is None:
            a = max((j for j in zn if j < i), default=None); b = min((j for j in zn if j > i), default=None)
            x[k] = rows[b][k] if a is None else rows[a][k] if b is None else rows[a][k] + (rows[b][k] - rows[a][k]) * (i - a) // (b - a)
    return [tuple(x) for x in out]
def dtype(d):
    wd = datetime.date(int(d[:4]), int(d[4:6]), int(d[6:])).weekday()
    return 'w' if wd < 5 else ('s' if wd == 5 else 'h')
def _wk_days(dates, key):
    """how many real weekdays of the window a weekday key (w<week>, x<week>) stands for (at least 1)"""
    if key[0] == 'x': return 1
    try: wi = int(key[1:])
    except ValueError: return 1
    def n(w, lo='', hi='99999999'):
        if w >= len(WEEKS): return 0
        d0 = datetime.datetime.strptime(WEEKS[w]['from'], '%Y%m%d').date(); c = 0
        for i in range(7):
            dd = (d0 + datetime.timedelta(days=i)).strftime('%Y%m%d')
            if dtype(dd) == 'w' and dd not in _wh and lo <= dd < hi and dd != dates.get('x%d' % w): c += 1
        return c
    xn = dates.get('xn%d' % wi); xp = dates.get('xn%d' % (wi - 1)) if wi else None
    c = n(wi, hi=xn) if xn else n(wi)
    if xp: c += n(wi - 1, lo=xp)
    return max(c, 1)
def plans_of(trips_out, sch=None):
    """identical departure lists (e.g. the same weekday in two weeks) are stored once"""
    plans = []; tp = {}
    for k, lst in trips_out.items():
        if not lst: continue
        if lst not in plans: plans.append(lst)
        tp[k] = plans.index(lst)
    # (sch – wszystkie kursy powszednie tylko w dni nauki szkolnej: w ferie i przerwy świąteczne pusty rozkład „f”, inaczej strona brała powszedni)
    if sch:
        for k in [k for k in tp if k[0] == 'w' and 'f' + k[1:] not in tp]:
            if [] not in plans: plans.append([])
            tp['f' + k[1:]] = plans.index([])
    return {'plans': plans, 'tp': tp}

STOPS = {}           # sid -> [name, num, lat, lon, city]
TSHAPE = {}; SHAPE_OF = {}   # trip -> shape id; (route, stop ids of a pattern) -> shape id
ROUTES_OUT = []
NM_MODES = {}   # (NetworkMaker: rodzaje linii zatrzymujących się na przystanku – T tramwaj, Y trolejbus, B autobus; bez kolei)

TOWNS_OTHER = ('Pruszcz', 'Kowale', 'Banino', 'Borkowo', 'Czaple', 'Jankowo', 'Otomin', 'Straszyn', 'Rotmanka',
               'Juszkowo', 'Rusocin', 'Lędowo', 'Bąkowo', 'Cieplewo', 'Żukowo', 'Kolbudy', 'Rumia', 'Reda', 'Wejherowo',
               'Kosakowo', 'Szemud', 'Koleczkowo', 'Chwaszczyno', 'Rewa', 'Mechelinki', 'Dębogórze', 'Pogórze', 'Suchy Dwór',
               'Pierwoszyno', 'Kazimierz', 'Mosty', 'Sopot')

def split_name(n):
    n = ' '.join(n.replace('""', '"').split())
    # (a town written twice – "Pruszcz Gdański Pruszcz Gdański Dworzec" – is the stop's official name: kept as it is)
    m = re.match(r'^(.*?)\s+(\d{2})$', n)
    return (m.group(1), m.group(2)) if m else (n, '')

def ztm_city(name):
    if name.startswith('Sopot'): return 'sop'
    if name.startswith('Gdynia'): return 'gdy'
    if name.startswith(TOWNS_OTHER): return 'oth'
    return 'gda'

def zkm_city(zone):
    return {'Gdańsk': 'gda', 'Gdynia': 'gdy', 'Sopot': 'sop'}.get(zone, 'oth')

def rail_city(name):
    for pre, c in (('Gdańsk', 'gda'), ('Sopot', 'sop'), ('Gdynia', 'gdy')):
        if name.startswith(pre): return c
    return 'oth'

# ---------------- street courses for lines whose feed has no shapes ----------------
KM_SHAPES, KM_KEY = {}, {}
_POL = None; ZLE_POL = []   # (błędne położenia bez wpisu w reczne/polozenia.json – do uwag kontroli)
def popraw_polozenia(groups):
    """Przystanek, którego położenie w pliku jest niemożliwe (Ostrawa 5: Horní Lhota i Dolní Lhota 75 km dalej, we wsiach o tej samej nazwie – trasa jechała
    tam i z powrotem): kursy musiałyby tam jechać ponad 130 km/h. Położenie z reczne/polozenia.json, a bez wpisu – między sąsiednimi przystankami według czasu
    jazdy. Tylko przystanki, które w żadnym kursie nie pasują do sąsiadów; godziny i kolejność bez zmian."""
    global _POL
    ok, bad = set(), {}; seen = set()
    for tl in groups.values():
        for it in tl:
            rows = [x for x in it[3] if x[0] in STOPS]; ids = tuple(x[0] for x in rows)
            if len(ids) < 3 or ids in seen: continue
            def far(i, j):   # (i < j – przejazd między nimi niemożliwy w czasie z rozkładu)
                a, b = STOPS[ids[i]], STOPS[ids[j]]; km = math.hypot((a[2] - b[2]) * 111.32, (a[3] - b[3]) * 111.32 * math.cos(math.radians(a[2])))
                return km > 5 and a[2] and b[2] and km / (max(0, rows[j][1] - rows[i][1]) + 1) * 60 > 130
            seen.add(ids); bl = [[0]]
            for i in range(1, len(ids)):
                if far(i - 1, i): bl.append([i])
                else: bl[-1].append(i)
            # (najdłuższy ciąg i wszystkie, które do niego pasują – przystanek z dobrym położeniem między dwoma błędnymi)
            m = list(max(bl, key=len)); z = bl.index(m)
            for q in bl[z + 1:]:
                if not far(m[-1], q[0]): m += q
            for q in bl[:z][::-1]:
                if not far(q[-1], m[0]): m = q + m
            ok |= {ids[i] for i in m}
            for q in bl:
                if q[0] in m: continue
                p, n = max((i for i in m if i < q[0]), default=None), min((i for i in m if i > q[-1]), default=None)
                for i in q:
                    if p is not None and n is not None and ids[i] not in bad: bad[ids[i]] = (ids[p], ids[n], (rows[i][1] - rows[p][1]) / max(1, rows[n][1] - rows[p][1]))
    out = []
    for x, (p, n, t) in bad.items():
        if x in ok: continue
        if _POL is None: _POL = json.load(open(os.path.join(HERE, 'reczne', 'polozenia.json'), encoding='utf-8')) if os.path.exists(os.path.join(HERE, 'reczne', 'polozenia.json')) else {}
        a, b, v = STOPS[p], STOPS[n], STOPS[x]; q = (_POL.get(v[4]) or {}).get(v[0])
        if not q: q = [a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t]; ZLE_POL.append('%s (%s)' % (v[0], v[4]))
        out.append('%s (%.0f km)' % (v[0], math.hypot((v[2] - q[0]) * 111.32, (v[3] - q[1]) * 111.32 * math.cos(math.radians(q[0]))))); v[2], v[3] = round(q[0], 5), round(q[1], 5)
    if out: print('błędne położenia przystanków w pliku – poprawione:', ', '.join(sorted(out)))


def bez_zjazdu(P, N, stop, lim):
    """dwa kolejne odcinki trasy liczone są osobno: przystanek stojący przy trasie bywał celem na ślepej albo równoległej drodze – kurs „zjeżdżał” do niego i wracał
    tą samą drogą. Zjazd obcięty, gdy przystanek jest najwyżej `lim` metrów od trasy bez zjazdu; dalszy to prawdziwy podjazd (szpital, pętla) – zostaje."""
    k = math.cos(math.radians(stop[0])) * 111320; X = lambda p: (p[1] * k, p[0] * 111320)
    A, B = [X(p) for p in P][::-1], [X(p) for p in N]
    def cum(Q):
        c = [0.0]
        for a, b in zip(Q, Q[1:]): c.append(c[-1] + math.hypot(b[0] - a[0], b[1] - a[1]))
        return c
    ca, cb = cum(A), cum(B)
    def at(Q, c, d):
        i = 1
        while i < len(Q) - 1 and c[i] < d: i += 1
        t = (d - c[i - 1]) / ((c[i] - c[i - 1]) or 1); t = max(0, min(1, t))
        return (Q[i - 1][0] + (Q[i][0] - Q[i - 1][0]) * t, Q[i - 1][1] + (Q[i][1] - Q[i - 1][1]) * t), i
    end = min(ca[-1], cb[-1]) - 30; d = 0
    while d + 5 <= end:
        (u, _), (w, _) = at(A, ca, d + 5), at(B, cb, d + 5)
        if math.hypot(u[0] - w[0], u[1] - w[1]) > 10: break
        d += 5
    if d < 20: return P, N
    (u, i), (w, j) = at(A, ca, d), at(B, cb, d); A2, B2 = [u] + A[i:], [w] + B[j:]; q = X(stop)
    def seg(a, b):
        dx, dy = b[0] - a[0], b[1] - a[1]; l = dx * dx + dy * dy; t = max(0, min(1, ((q[0] - a[0]) * dx + (q[1] - a[1]) * dy) / l)) if l else 0
        return math.hypot(a[0] + t * dx - q[0], a[1] + t * dy - q[1])
    if min(seg(a, b) for Q in (A2, B2) for a, b in zip(Q, Q[1:])) > lim: return P, N
    L = lambda p: [round(p[1] / 111320, 5), round(p[0] / k, 5)]
    return [list(x) for x in P[:len(P) - i]] + [L(u)], [L(w)] + [list(x) for x in N[j:]]


# tramwaje i metro: tory (także kolejowe – Kolonia 7 do Frechen), ulice tylko tam, gdzie torów na mapie brakuje – kilka razy droższe (dotąd niewiele droższe:
# tramwaj zjeżdżał na sąsiednią ulicę albo jechał drogą równoległą do torów)
TOR = 5
def street_shapes(groups, label, trams=(), metro=()):
    """routes between consecutive stops on the OpenStreetMap roads (drogi.py; trams also along tram tracks), kept in
    reczne/drogi_cache.json so only new or moved stop pairs are routed again; gives each run of stops its course"""
    popraw_polozenia(groups); pairs = {}
    for rk, tl in groups.items():
        for *_x, rows in tl:
            if (rk, tuple(x[0] for x in rows)) in SHAPE_OF: continue   # (a run with its course from the feed or matched already)
            for a, b in zip(rows, rows[1:]):
                if a[0] != b[0]: pairs[a[0], b[0]] = max(pairs.get((a[0], b[0]), 0), 2 if rk in metro else 1 if rk in trams else 0)
    try:
        import drogi
        _cp = os.path.join(HERE, 'reczne', 'drogi_cache.json')
        _cache = json.load(open(_cp, encoding='utf-8')) if os.path.exists(_cp) else {}
        # (r2|: przeliczone po wykryciu rond i uproszczeniu do 1,5 m – stare wpisy bez znacznika liczone na nowo i usuwane)
        _old = lambda a, b, t: ('t|' if t else '') + '%s|%s|%s|%s' % (a, b, STOPS[a][2:4], STOPS[b][2:4])
        # (r3|: tramwaje tylko torami, poprawione łączenie dróg na granicach kafelków i przystanki na jednym odcinku; wpisy „r2|” ulic zostają, gdy nie są
        #  podejrzanie długie – pozostałe i wszystkie „r2|t|” liczone na nowo i usuwane; gdy serwer mapy nie odpowie, jeszcze raz dawny przebieg)
        _key = lambda a, b, t: 'r3|' + _old(a, b, t)
        def _dobry(pr, t):
            v = _cache.get('r2|' + _old(*pr, 0))
            return None if t or not v or sum(drogi.dist(u, w) for u, w in zip(v, v[1:])) > 1.3 * drogi.dist(STOPS[pr[0]][2:4], STOPS[pr[1]][2:4]) + 100 else v
        legs = {pr: v for pr, v in ((pr, _cache.get(_key(*pr, t)) or _dobry(pr, t)) for pr, t in pairs.items()) if v}
        def _tory(miss, tram):
            pos = {sid: STOPS[sid][2:4] for pr in miss for sid in pr}; router = None; _log = lambda m: print(label + ',', m)
            if tram:
                lats = [q[0] for q in pos.values()]; lons = [q[1] for q in pos.values()]
                router = drogi.TileRouter((min(lats) - .01, max(lats) + .01, min(lons) - .015, max(lons) + .015), log=_log,
                                          costs=dict({k: v * TOR for k, v in drogi.COST.items()}, transit=.9, rail=2, **({'transit:subway': 2.5} if tram == 1 else {})))
            return drogi.road_legs(miss, pos, log=_log, router=router, relaxed=dict(drogi.COST_RELAXED, transit=.9, rail=1.5) if tram else drogi.COST_RELAXED, tory=bool(tram))[0]
        for tram in (0, 1, 2):   # (ulice, tramwaje, metro – tramwaj tunelem metra tylko tam, gdzie nie ma innych torów)
            miss = {pr for pr, t in pairs.items() if t == tram and pr not in legs}
            if not miss: continue
            try: _new = _tory(miss, tram)
            except Exception as e:
                print('%s: %d odcinków nie policzono (%s) – dawne przebiegi' % (label, len(miss), e))
                legs.update({pr: v for pr, v in ((pr, _cache.get('r2|' + _old(*pr, tram))) for pr in miss) if v}); continue
            for pr in miss - set(_new):   # (bez dobrej trasy teraz, a dawniej była – zostaje dawna, nie prosta kreska)
                if 'r2|' + _old(*pr, tram) in _cache: _new[pr] = _cache['r2|' + _old(*pr, tram)]
            legs.update(_new); _cache.update({_key(*pr, tram): v for pr, v in _new.items()})
            for pr in _new:
                for k in (_old(*pr, tram), 'r2|' + _old(*pr, tram)): _cache.pop(k, None)
        json.dump(_cache, open(_cp, 'w', encoding='utf-8'), separators=(',', ':'))
        print('%s: przebieg po ulicach dla %d z %d odcinków' % (label, len(legs), len(pairs)))
    except Exception as e:
        print('%s: bez przebiegu po ulicach (%s)' % (label, e)); return
    for rk, tl in groups.items():
        for *_x, rows in tl:
            ids = tuple(x[0] for x in rows)
            if (rk, ids) in SHAPE_OF: continue
            pts = []; segs = []; at_ = []
            for a, b in zip(ids, ids[1:]):
                if a == b: continue
                segs.append(legs.get((a, b)) or [STOPS[a][2:4], STOPS[b][2:4]]); at_.append((a, b) in legs and STOPS[b][2:4])
            for i in range(1, len(segs)):
                if at_[i - 1] and at_[i]: segs[i - 1], segs[i] = bez_zjazdu(segs[i - 1], segs[i], at_[i - 1], 90 if rk in trams else 60)
            for seg in segs: pts += seg if not pts else seg[1:]
            k = KM_KEY.setdefault(json.dumps(pts), 'k%d' % len(KM_KEY)); KM_SHAPES[k] = pts; SHAPE_OF[(rk, ids)] = k


def _psig(it):
    """a trip as a passenger sees it: direction, stops and times, without technical stops (no boarding, no alighting –
    e.g. Zajezdnia Wrzeszcz T1/T2), which do not make a timetable different"""
    rows = [x for x in it[3] if not (str(x[2]) == '1' and str(x[3]) == '1')] or it[3]
    return (it[2], tuple((x[0], x[1]) for x in rows))


REQ_NAMED = set()   # stops on request known only from their names (Łódź's "NŻ": filled where the city's stops are read)
def orient_dirs(tl):
    """Kierunek kursu z pliku przewoźnika bywa błędny (Gdańsk 3: kursy Łostowice → Nowy Port Zajezdnia jako „do Łostowic”; Wrocław 15:
    pół na pół w obu kierunkach): każdy przebieg porównany z najczęstszym po kolejności nazw przystanków. Zmieniane tylko przebiegi
    jednoznaczne (≥ 3 pary przystanków, ≥ 80 % zgodnie, a przy mniejszej wspólnej części – kraniec); linie okrężne, krótkie i tylko z jednym kierunkiem – bez zmian."""
    if {it[2] for it in tl} != {'0', '1'}: return tl, 0
    cnt = collections.Counter(); names = {}
    for it in tl: cnt[(tuple(x[0] for x in it[3]), it[2])] += 1
    by = collections.Counter()
    for (p, d), c in cnt.items(): by[p] += c; names[p] = [STOPS[x][0] for x in p]
    ref = names[max(by, key=lambda p: (by[p] * len(p), p))]
    if ref[0] == ref[-1]: return tl, 0
    rc = collections.Counter(ref); pos = {n: i for i, n in enumerate(ref) if rc[n] == 1}
    if len(pos) < .7 * len(ref): return tl, 0
    way = {}
    for p, nm in names.items():
        c = collections.Counter(nm); q = [pos[n] for n in nm if n in pos and c[n] == 1]
        up = sum(b > a for a, b in zip(q, q[1:])); dn = len(q) - 1 - up
        if nm[0] != nm[-1] and up + dn >= 3 and max(up, dn) >= .8 * (up + dn): way[p] = up > dn
        # (kurs z małą częścią trasy podstawowej – Gdańsk 8, 2.01.2027: z zajezdni przez Oliwę do Jelitkowa, wspólne tylko trzy ostatnie przystanki –
        #  rozstrzyga kraniec: dwie pary wspólnych przystanków w zgodnej kolejności i koniec na krańcu trasy podstawowej)
        elif nm[0] != nm[-1] and up + dn < 3:
            if up == 2 and not dn and nm[-1] == ref[-1] and nm[0] not in ref: way[p] = True
            elif dn == 2 and not up and nm[-1] == ref[0] and nm[0] not in ref: way[p] = False
    if len(set(way.values())) < 2: return tl, 0
    same = sum(c for (p, d), c in cnt.items() if p in way and way[p] == (d == '0')); al = sum(c for (p, d), c in cnt.items() if p in way)
    fwd = '0' if same * 2 >= al else '1'; bwd = '1' if fwd == '0' else '0'   # (numeracja kierunków, która zmienia najmniej kursów)
    out = []; n = 0
    for it in tl:
        p = tuple(x[0] for x in it[3]); d = it[2] if p not in way else fwd if way[p] else bwd
        n += d != it[2]; out.append(it if d == it[2] else it[:2] + (d,) + it[3:])
    return out, n


def depot_short(tl):
    """Kurs z zajezdni (lub do niej), który jest zwykłym kursem skróconym: na jego drugim krańcu zwykłe kursy linii tylko się zaczynają (albo
    tylko kończą), więc bez niego kraniec miałby odnogę w jednym kierunku. Gdańsk 6: rano Strzyża PKM → Chełm Witosa („Zajezdnia Wrzeszcz –
    Chełm Witosa”) i powrót Chełm Witosa → Jelitkowo – przy „Ukryj trasy kursów z/do zajezdni” zostawała tylko odnoga w stronę Jelitkowa."""
    nm = lambda x: STOPS[x[0]][0]
    beg, zbeg = ({nm(it[3][0]) for it in tl if bool(it[1]) == z} for z in (False, True)); end, zend = ({nm(it[3][-1]) for it in tl if bool(it[1]) == z} for z in (False, True))
    # (kursy z/do zajezdni korzystają z krańca tylko w jedną stronę, zwykłe tylko w drugą; przystanek przy samej zajezdni ma wyjazdy i zjazdy – Gdańsk 12, Strzyża PKM)
    arr = (zend - zbeg) & (beg - end); dep = (zbeg - zend) & (end - beg)
    out = []; n = 0
    for it in tl:
        a, b = nm(it[3][0]), nm(it[3][-1])
        if it[1] and (b in arr or a in dep): it = it[:1] + (False,) + it[2:]; n += 1
        out.append(it)
    return out, n


def merge_variants(merged, pats, main_set):
    """Przystanki wariantów wstawiane do listy przystanków trasy podstawowej (merged – zmieniana w miejscu): przed przystankiem, na którym
    wariant dołącza do trasy, albo za tym, na którym ją opuszcza. Inny peron przystanku trasy podstawowej (Gdańsk 3: Brzeźno Dom Zdrojowy 02
    kursów z Nowego Portu, 01 – kraniec) to ten sam punkt trasy: przystanki przed nim idą przed oba perony, następne – za nie. Gdy przez to
    któryś kurs szedłby na liście częściej wstecz (pętle, trasy z tą samą nazwą dwa razy) – bez łączenia peronów."""
    def go(twins):
        m = list(merged)
        for p in pats:
            pending = []; last = -1
            for q, sid in enumerate(p):
                if sid in m:
                    idx = m.index(sid)
                    if pending:
                        if last >= 0 and idx < last: idx = last + 1   # keep order on loops
                        m[idx:idx] = pending; idx += len(pending); pending = []
                    last = idx; continue
                tw = None
                if twins:   # (tylko między ostatnim a następnym wspólnym przystankiem kursu)
                    end = next((i for i in (m.index(x) for x in p[q + 1:] if x in m) if i > last), len(m))
                    tw = next((i for i in range(last + 1, end) if m[i] in main_set and STOPS[m[i]][0] == STOPS[sid][0]), None)
                if tw is None: pending.append(sid)
                elif pending: m[tw:tw] = pending + [sid]; last = tw + len(pending); pending = []
                else: m.insert(tw + 1, sid); last = tw + 1
            m[last + 1:last + 1] = pending
        back = 0
        for p in pats:
            at = -1
            for x in p:
                i = m.index(x); back += i < at; at = i
        return back, m
    a, b = go(True), go(False)
    merged[:] = a[1] if a[0] <= b[0] else b[1]


def build_routes(groups, meta_of):
    """groups: {route_key: [(day, lf, dir, rows)]} rows=[(sid, minute, pickup, drop)]"""
    for v in STOPS.values():   # (double spaces in a feed's names: "Kaliskiego  - Akademicka")
        if isinstance(v[0], str) and '  ' in v[0]: v[0] = ' '.join(v[0].split())
    fixed_ = {}
    for rk in groups:   # (kolej ma własne ustalanie kierunków – S2)
        if (meta_of.get(rk) or {}).get('t') == 'rail': continue
        groups[rk], n_ = orient_dirs(groups[rk])
        if n_: fixed_[str((meta_of.get(rk) or {}).get('n', rk))] = n_
    if fixed_: print('poprawione kierunki kursów:', len(fixed_), 'linii,', sum(fixed_.values()), 'kursów –', ', '.join('%s: %d' % x for x in list(fixed_.items())[:25]))
    # stops the feed gives no position for (0, 0 – Łódź's Budy-Zjazdowa): put between their neighbours on a trip, so the map
    # does not show them off the coast of Africa and the planner does not walk there
    _zero = lambda v: not v[2] and not v[3]
    for tl in groups.values():
        for it in tl:
            rows = it[3]   # (not the last item: a train's run carries one more – where it comes from and goes on to)
            ids = [x[0] for x in rows]
            for i, sid in enumerate(ids):
                if sid in STOPS and _zero(STOPS[sid]):
                    nb = [STOPS[q] for q in (next((x for x in reversed(ids[:i]) if x in STOPS and not _zero(STOPS[x])), None),
                                             next((x for x in ids[i + 1:] if x in STOPS and not _zero(STOPS[x])), None)) if q]
                    if nb: STOPS[sid][2] = round(sum(v[2] for v in nb) / len(nb), 5); STOPS[sid][3] = round(sum(v[3] for v in nb) / len(nb), 5)
    popraw_polozenia({rk: tl for rk, tl in groups.items() if (meta_of.get(rk) or {}).get('t') not in ('rail', 'ferry', 'cable')})
    # every run without a course of its own (no shape in its feed, none matched) along the streets – trams along their
    # tracks – never stop to stop in straight lines; in every city, the ones added later too (trains keep the feed's)
    _road = {rk: tl for rk, tl in groups.items() if (meta_of.get(rk) or {}).get('t') != 'rail'}
    if any((rk, tuple(x[0] for x in rows)) not in SHAPE_OF for rk, tl in _road.items() for *_x, rows in tl):
        _ops = sorted({(meta_of.get(rk) or {}).get('op') or '?' for rk in _road})
        street_shapes(_road, ', '.join(_ops[:2]) + (' …' if len(_ops) > 2 else ''), trams={rk for rk in _road if (meta_of.get(rk) or {}).get('t') in ('tram', 'metro') or (meta_of.get(rk) or {}).get('cat') == 'metro'},
                      metro={rk for rk in _road if (meta_of.get(rk) or {}).get('t') == 'metro' or (meta_of.get(rk) or {}).get('cat') == 'metro'})
    for key, tl_all in groups.items():
        m = meta_of[key]; rid_key = key
        # special days: of the candidate weekdays of a week (keys X<week>:<date>) the first whose departures differ from
        # the week's weekday timetable becomes column x<week>; the others are dropped
        # Fridays (choose(fri=True)): column p<week> when its trips differ from the weekday's
        if any(str(it[0]).startswith('P') for it in tl_all):
            sig = lambda items: sorted(_psig(it) for it in items)
            fr = collections.defaultdict(lambda: collections.defaultdict(list))
            for it in tl_all:
                if str(it[0]).startswith('P'): wi, dd = it[0][1:].split(':'); fr[wi][dd].append(it)
            tl_all = [it for it in tl_all if not str(it[0]).startswith('P')]
            m['dates'] = dict(m.get('dates') or {})
            for wi, by_d in fr.items():
                base = sig([it for it in tl_all if it[0] == 'w' + wi])
                for dd in sorted(by_d):
                    if sig(by_d[dd]) != base:
                        tl_all += [('p' + wi,) + tuple(it[1:]) for it in by_d[dd]]; m['dates']['p' + wi] = dd; break
        spec_ = collections.defaultdict(list)   # (dni szczególne: D<data> – kursy tego dnia; wpis w dates bez kursów = linia tego dnia nie jeździ)
        m['dates'] = dict(m.get('dates') or {}); foreign_ = m['dates'].pop('!f', None); nw_ = m['dates'].pop('!n', None); cls_ = m['dates'].pop('!c', None) or {}
        for k_ in [k_ for k_ in m['dates'] if k_[0] == 'D']: spec_[k_[1:]]; del m['dates'][k_]
        if any(str(it[0])[0] == 'D' for it in tl_all):
            for it in tl_all:
                if str(it[0])[0] == 'D': spec_[it[0][1:]].append(it)
            tl_all = [it for it in tl_all if str(it[0])[0] != 'D']
        if any(str(it[0]).startswith('X') for it in tl_all):
            sig = lambda items: sorted(_psig(it) for it in items)
            keep = [it for it in tl_all if not str(it[0]).startswith('X')]
            cand = collections.defaultdict(lambda: collections.defaultdict(list))
            for it in tl_all:
                if str(it[0]).startswith('X'): wi, dd = it[0][1:].split(':'); cand[wi][dd].append(it)
            m['dates'] = dict(m.get('dates') or {})
            for wi, by_d in cand.items():
                base = sig([it for it in keep if it[0] == 'w' + wi])
                for dd in sorted(by_d):
                    if sig(by_d[dd]) != base:
                        # the same as the next week's weekdays: not a one-off day but a new timetable from that day on;
                        # no special column then, only its first day (xn<week>): the page splits its periods there
                        # ("12.11 – 15.11", "od 16.11") and takes the next week's plans for the days from it on
                        nx = [it for it in keep if it[0] == 'w%d' % (int(wi) + 1)]
                        if nx and sig(nx) == sig(by_d[dd]): m['dates']['xn' + wi] = dd; break
                        keep += [('x' + wi,) + tuple(it[1:]) for it in by_d[dd]]; m['dates']['x' + wi] = dd
                        # (kolejne odmienne dni powszednie tego tygodnia – własne wpisy z datą, najwyżej dwa; gdy odmienny jest prawie
                        #  każdy dzień (objazdy kolejowe), zostaje sam pierwszy, jak dotąd)
                        more = [q for q in sorted(by_d) if q > dd and sig(by_d[q]) != base and not (nx and sig(nx) == sig(by_d[q]))]
                        if len(more) <= 2:
                            for q in more: keep += [('x' + q,) + tuple(it[1:]) for it in by_d[q]]; m['dates']['x' + q] = q
                        break
            tl_all = keep
        for dd in sorted(spec_):
            wi = next((i for i, w_ in enumerate(WEEKS) if w_['from'] <= dd <= w_['to']), None)
            if wi is None: continue
            xn_ = m['dates'].get('xn%d' % wi); w2 = wi + 1 if xn_ and dd >= xn_ and wi + 1 < len(WEEKS) else wi
            sig = lambda items: sorted(_psig(it) for it in items)
            plan_ = lambda t, w=None: sig([it for it in tl_all if it[0] == t + str(w2 if w is None else w)])
            mine = sig(spec_[dd]); t_ = 'h' if dd in _wh else dtype(dd)
            if t_ == 'w' and sch_off(dd) and (m.get('sch') or any(it[0][0] == 'f' for it in tl_all)): t_ = 'f'
            # (miasta zagraniczne: inne święta niż w Polsce – wpis także wtedy, gdy zgadza się tylko z jednym z możliwych typów dnia)
            if mine == plan_(t_) and not (foreign_ and mine != plan_('h' if t_ != 'h' else dtype(dd))): continue
            # (koniec pliku przewoźnika – 6.01.2027, a wzorcowa niedziela tygodnia już poza plikiem: rozkład taki sam jak w niedziele innego
            #  tygodnia to nie rozkład specjalny, tylko odesłanie do niego – dates['x<data>'] = 'h1')
            same_ = next((t_ + str(w) for w in sorted(range(len(WEEKS)), key=lambda w: abs(w - w2)) if mine and mine == plan_(t_, w)), None) if not plan_(t_) else None
            if same_: m['dates']['x' + dd] = same_; continue
            tl_all += [('x' + dd,) + tuple(it[1:]) for it in spec_[dd]]; m['dates']['x' + dd] = dd
        dirs = collections.defaultdict(list)
        for item in tl_all:
            day, lf, d, rows = item[:4]
            # Przystanki kursu zostają DOKŁADNIE takie, jak w pliku przewoźnika. Dwa słupki jednego przystanku pod rząd (Gdańsk 168: Siedlce 05
            # i 06, 117: Oliwa 04 i 05) to dwa miejsca, w których pojazd staje i można wsiąść – dawniej drugi był usuwany i jego odjazdów
            # nie było na stronie. Usuwany tylko ten sam słupek zapisany dwa razy pod rząd (postój: przyjazd i odjazd osobno) – zostaje odjazd.
            if any(a[0] == b[0] for a, b in zip(rows, rows[1:])):
                old = tuple(x[0] for x in rows); rows = [x for x, y in zip(rows, rows[1:] + [None]) if y is None or x[0] != y[0]]
                if len(rows) < 2: continue
                if (key, old) in SHAPE_OF: SHAPE_OF.setdefault((key, tuple(x[0] for x in rows)), SHAPE_OF[(key, old)])
            dirs[d].append((day, lf, rows, item[4] if len(item) > 4 else None))
        out_dirs = []; cov24_all = []; dep_all = []; peak_all = []
        _le = LINE_END.get(key); _to = _le[1] if _le else (OPEND.get(m['op']) or WEEKS[-1]['to'])
        if not _le:   # (kolej – pliki do soboty 23.01: tylko całe tygodnie)
            _td = datetime.datetime.strptime(_to, '%Y%m%d').date(); _ts = _td - datetime.timedelta(days=(_td.weekday() + 1) % 7)
            if _ts >= TODAY + datetime.timedelta(days=6): _to = _ts.strftime('%Y%m%d')
        dt_days = [q for q in ((TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS)) if q <= min(_to, WIN_SUN)]
        lname = lambda sid: STOPS[sid][0]
        for d in sorted(dirs):
            tl = dirs[d]
            pat_count = collections.Counter(tuple(x[0] for x in rows) for _, _, rows, _t in tl)
            # weekday trips weighted by the number of weekdays each key stands for: a route changed in the middle of the
            # period (Gdańsk 2 through Traugutta from 23.12) – the main route is the one run on more days, not the one
            # of the first week's two days (its weekday plan ends at xn<week>; the days from it on count for the next week)
            wk = collections.Counter()
            for day, _, rows, _t in tl:
                if cls_:   # (tyle razy, ile dni roboczych ma ten rozkład)
                    if day[0] == 'C':
                        c_ = sum(dtype(q) == 'w' and q not in SPEC for q in cls_[day])
                        if c_: wk[tuple(x[0] for x in rows)] += c_
                elif day[0] in ('w', 'x'): wk[tuple(x[0] for x in rows)] += _wk_days(m.get('dates') or {}, day)
            base_c = wk or pat_count
            # trasa podstawowa ze zwykłych kursów, nie z wyjazdów z zajezdni i zjazdów (Gdańsk 4 w rozkładzie świątecznym: 44 wyjazdy
            # Strzyża PKM – Lawendowe Wzgórze i 33 kursy z Jelitkowa – podstawową zostawał wyjazd). Gdy zwykłych kursów prawie nie ma,
            # oznaczenie przewoźnika nic nie mówi (Gdańsk 11 – prawie wszystkie „z zajezdni”, bo kończy przy niej) – liczą się wszystkie
            zwykle = {tuple(x[0] for x in rows) for _, dep, rows, _t in tl if not dep}
            if sum(c for q, c in base_c.items() if q in zwykle) >= .25 * sum(base_c.values()):
                base_c = collections.Counter({q: c for q, c in base_c.items() if q in zwykle})
            ends = collections.Counter(); starts = collections.Counter()
            for q, c in base_c.items(): ends[lname(q[-1])] += c; starts[lname(q[0])] += c
            top_end = ends.most_common(1)[0][0]; top_start = starts.most_common(1)[0][0]
            cand = [q for q in base_c if lname(q[-1]) == top_end] or list(base_c)
            cand = [q for q in cand if lname(q[0]) == top_start] or cand
            if m.get('main_ends'):   # forced main route (e.g. S1 Gdańsk Śródmieście – Lębork)
                forced = [q for q in base_c if {lname(q[0]), lname(q[-1])} == set(m['main_ends'])]
                if forced: cand = forced
            if m.get('main_not'):   # stops the main route must not pass (they make a variant instead)
                cand = [q for q in cand if not {lname(x) for x in q} & set(m['main_not'])] or cand
            main = max(cand, key=lambda q: (base_c[q] * len(q), base_c[q]))
            # linia z przesiadką w środku trasy (S2 – m['change']: Gdańsk Osowa): w pliku przewoźnika każdy pociąg kończy tam bieg, więc
            # trasą podstawową zostawała jedna z dwóch części (ta z większą liczbą kursów), a druga – wariantem. Trasa podstawowa to cała
            # linia: najczęstsza część kończąca się na stacji przesiadki i najczęstsza z niej odjeżdżająca, złożone razem (także gdy
            # żaden pociąg nie jedzie całą trasą – przebieg bez własnych kursów). Gdy linia znów jeździ w całości, zostaje zwykły wybór
            cz = None
            if m.get('change') and m['change'] not in {lname(x) for x in main[1:-1]}:
                def _cz(i):   # (i = -1: kończy się na stacji przesiadki, 0: zaczyna)
                    return max((q for q in base_c if lname(q[i]) == m['change'] and sum(lname(x) == m['change'] for x in q) == 1),
                               key=lambda q: (base_c[q] * len(q), base_c[q], q), default=None)
                a_, b_ = _cz(-1), _cz(0)
                if a_ and b_ and a_[-1] == b_[0] and not {lname(x) for x in a_[:-1]} & {lname(x) for x in b_}: main = a_ + b_[1:]; cz = (a_, b_)
            pats = [main] + [p for p, _ in pat_count.most_common() if p != main]
            # a line cut in two (S2 changing trains at Gdańsk Osowa; Berlin's M17 parted by building works, a replacement bus
            # between its parts): the other part, run about as often and meeting the main one at one stop or at none, is a
            # main route too; the two follow one another in the list, with a break between them (brk)
            seg = None; brk = None; mnames = {lname(x) for x in main}
            # (only where a line is known to be cut: S2, and the trams and U-Bahn of Berlin and Hamburg during building works;
            # elsewhere – trains run through the main station as two halves in the data, regional buses – it would mislead)
            rid_ = str(m.get('id', key))
            split_ok = (rid_[:2] in ('be', 'hh') and not rid_.endswith('E') and (m.get('t') == 'tram' or re.fullmatch(r'(be|hh)U\d+', rid_)))
            for p_ in [] if not split_ok else sorted((p for p in pats[1:] if len(p) >= 3), key=lambda p: -base_c.get(p, 0)):
                if base_c.get(p_, 0) < .25 * base_c[main]: break
                common = mnames & {lname(x) for x in p_}
                if len(common) > 1: continue
                if common and not ({lname(main[-1]), lname(main[0])} & common and {lname(p_[0]), lname(p_[-1])} & common): continue
                seg = p_; break
            if seg:
                dist = lambda a_, b_: math.hypot(STOPS[a_][2] - STOPS[b_][2], (STOPS[a_][3] - STOPS[b_][3]) * .63)
                after = (lname(main[-1]) == lname(seg[0])) if (mnames & {lname(x) for x in seg}) else dist(main[-1], seg[0]) <= dist(seg[-1], main[0])
                first, second = (main, seg) if after else (seg, main)
                if lname(first[-1]) == lname(second[0]):   # one stop of both: the change there
                    # (stacja przesiadki dwa razy: koniec pierwszej części, przesiadka, początek drugiej – tu odjazdy drugiej części)
                    base = list(first) + list(second); brk = [len(first) - 1, 'p', lname(first[-1]), '']
                else:   # a gap between them (a replacement bus)
                    base = list(first) + list(second); brk = [len(first) - 1, 'z', lname(first[-1]), lname(second[0])]
                merged = base
            # variant-only stops go right before the stop where the variant joins the main route
            # (or right after the stop where it leaves it), like on the ZTM website
            if not seg: merged = list(main)
            brk_sid = merged[brk[0]] if brk else None
            main_set = set(main) | set(seg or ())
            merge_variants(merged, pats[1:], main_set)
            if brk: brk[0] = merged.index(brk_sid)   # (the other routes' stops put in since)
            req = collections.Counter(); tot = collections.Counter()
            for _, _, rows, _t in tl:
                for x in rows:
                    tot[x[0]] += 1
                    if x[2] == '3' or x[3] == '3' or x[0] in REQ_NAMED: req[x[0]] += 1
            sdays = collections.defaultdict(set); regular = set()
            for day, dep, rows, _t in tl:
                for x in rows:
                    sdays[x[0]].add(day[0])
                    if not dep: regular.add(x[0])
            stops_out = [[s, 0 if s in main_set else 1, 1 if req[s] > 0 else 0,
                          '' if (s in main_set or len(sdays[s] & set('wsh')) == 3) else ''.join(k for k in 'wsh' if k in sdays[s]),
                          0 if (s in main_set or s in regular) else 1] for s in merged]
            pat_out = []; notes = []
            # a stop visited twice (a turn at a loop, an out-and-back spur): each visit gets its own row
            mall = collections.defaultdict(list)
            for i, s in enumerate(merged): mall[s].append(i)
            def pat_idx(p):   # the first row of that stop after the previous stop's row
                r = []; prev = -1
                for s in p:
                    l = mall[s]; i = next((x for x in l if x > prev), l[-1]); r.append(i); prev = i
                # (przystanek początkowy obecny w kilku wierszach – stacja przesiadki S2: wiersz tuż przed następnym przystankiem kursu)
                if len(r) > 1 and len(mall[p[0]]) > 1:
                    c = [x for x in mall[p[0]] if x < r[1]]
                    if c: r[0] = max(c)
                return r
            for p in pats:
                pat_out.append(pat_idx(p))
                if p == main or p == seg: notes.append(''); continue
                parts = []
                # (bez uwagi o przystanku początkowym – kurs zaczynający się dalej widać po samych odjazdach; uwaga nie jest istotna)
                late = lname(p[0]) != lname(main[0])
                if lname(p[-1]) != lname(main[-1]): parts.append('kurs kończy bieg na przystanku ' + lname(p[-1]))
                extra = [lname(s) for s in p[1:-1] if s not in main_set and lname(s) not in (lname(p[0]), lname(p[-1]))]
                if extra: parts.append('kurs jedzie przez ' + ', '.join(dict.fromkeys(extra)))
                if not parts and late: notes.append(''); continue
                if not parts:
                    pset = set(p); pn = {lname(s) for s in p}
                    skipped = [lname(s) for s in main if s not in pset and lname(s) not in pn]
                    parts.append('kurs nie zatrzymuje się na: ' + ', '.join(dict.fromkeys(skipped)) if skipped else 'kurs z innego stanowiska przystanku')
                txt = '; '.join(parts); notes.append(txt[:1].upper() + txt[1:])
            pidx = {p: i for i, p in enumerate(pats)}
            profiles = []; prof_idx = {}; trips_out = {k: [] for k in DAYS}; tends = []
            for day, *_r in tl: trips_out.setdefault(day, [])
            for day, lf, rows, tn in tl:
                p = tuple(x[0] for x in rows); t0 = rows[0][1]
                k = (pidx[p], tuple(x[1] - t0 for x in rows), tuple(j for j, x in enumerate(rows[:-1]) if x[2] == '1'), tuple((j, x[4]) for j, x in enumerate(rows) if len(x) > 4 and x[4] != x[0]))   # (czwarte: pociąg staje na innym peronie niż w wierszu linii – {miejsce: numer peronu}; trzecie pole: przystanki, na których kurs tylko wysadza – bez odjazdu)
                if k not in prof_idx: prof_idx[k] = len(profiles); profiles.append([k[0], list(k[1])] + ([list(k[2])] if k[2] or k[3] else []) + ([{str(j): STOPS[q][1] for j, q in k[3]}] if k[3] else []))
                entry = [t0, prof_idx[k], 1 if lf else 0]
                if tn is not None:
                    if tn not in tends: tends.append(tn)
                    entry.append(tends.index(tn))
                trips_out[day].append(entry)
            for k in trips_out: trips_out[k].sort()
            cnt = collections.Counter()
            # frequency on the first weekday; a line running only on other days (e.g. Warsaw's C lines around
            # 1 November) is judged on its busiest day instead
            dcnt = collections.Counter(day for day, lf, rows, _t in tl if day[0] != 'C') or collections.Counter(day for day, lf, rows, _t in tl)
            # (the first weekday that is not a public holiday – on 11 November the "weekday" w0 runs the Sunday timetable,
            # and nearly every line came out as infrequent, uncoloured)
            _hol = pl_holidays(TODAY.year) | pl_holidays(TODAY.year + 1)
            _wk = [k for k in ('w%d' % i for i in range(WEEKS_N)) if dcnt.get(k) and DAYS.get(k) not in _hol]
            dsel = _wk[0] if _wk else ('w0' if dcnt.get('w0') else (dcnt.most_common(1)[0][0] if dcnt else 'w0'))
            # (każdy przystanek liczony raz na kurs: linia przejeżdżająca przez przystanek dwa razy – pętla, np. warszawska L33 –
            # nie wygląda na kursującą dwa razy częściej)
            for day, lf, rows, _t in tl:
                if day == dsel:
                    for st_ in {x[0] for x in rows[:-1]}: cnt[st_] += 1
            if cnt:
                bs = cnt.most_common(1)[0][0]
                ts = sorted(next(x[1] for x in rows[:-1] if x[0] == bs) for day, lf, rows, _t in tl if day == dsel and any(x[0] == bs for x in rows[:-1]))
                t24 = sorted(t % 1440 for t in ts)
                c24 = sum(b - a for a, b in zip(t24, t24[1:]) if b - a < 20)
                if t24 and (t24[0] + 1440 - t24[-1]) < 20: c24 += t24[0] + 1440 - t24[-1]
                cov24_all.append(c24); dep_all.append(len([t for t in ts if 420 <= t < 1080]))
                def hw(a, b):
                    w = [t for t in ts if a <= t < b]
                    return (w[-1] - w[0]) / (len(w) - 1) if len(w) >= 4 else 999
                # (szczyt liczony w oknie 3 godzin – linia z kursami co 15 min przez dwie godziny dziennie, jak gdańska 189, nie jest
                #  linią częstą i nie dostaje koloru)
                best = lambda lo, hi: min(hw(x, x + 180) for x in range(lo, hi - 179, 5))
                peak_all.append(max(best(300, 600), best(780, 1140)))
            pl_ = plans_of(trips_out, m.get('sch'))
            if cls_:   # dt: numer planu dla każdej daty od d0 (pierwszy dzień okna) do ostatniego znanego dnia; -1 – linia tego dnia nie jeździ
                of_ = {q: k for k, l_ in cls_.items() for q in l_}
                pl_['dt'] = [pl_['tp'].get(of_.get(q), -1) for q in dt_days]
                for k in cls_: pl_['tp'].pop(k, None)
            out_dirs.append({'_shape': SHAPE_OF.get((rid_key, main)), '_vshapes': [SHAPE_OF.get((rid_key, q)) for q in pats[1:]], 'd': d, 'head': lname((second if seg else main)[-1]), 'from': lname((first if seg else main)[0]), 'stops': stops_out,
                             'pats': pat_out, 'notes': notes, 'prof': profiles, **pl_, **({'tends': tends} if tends else {}),
                             **({'brk': brk, 'seg': pats.index(seg)} if seg else {}),
                             **({'cz': [pats.index(q) for q in cz]} if cz else {})})   # (cz: przebiegi obu części trasy podstawowej – przesiadka na styku)
        if not out_dirs: continue
        cov24 = min(cov24_all) if cov24_all else 0
        deps = sum(dep_all) / max(1, len(dep_all))
        rid = m['id']
        json.dump({'id': rid, 'n': m['n'], 't': m['t'], 'op': m['op'], 'dates': m['dates'], **({'nw': nw_} if nw_ else {}),
                   **({'d0': dt_days[0]} if cls_ and dt_days else {}), **({'end': _le[0], 'est': sorted(_le[2])} if _le and _le[2] else {}), 'dirs': out_dirs},
                  open(f'{OUT}/r/{rid}.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        main_stops = [dd['stops'][i][0] for dd in out_dirs for i in dd['pats'][0]]
        city_stops = [s[0] for dd in out_dirs for s in dd['stops']]
        cities = sorted({STOPS[s][4] for s in city_stops} - {'oth'})
        if m['t'] != 'rail':
            for s_ in city_stops: NM_MODES.setdefault(s_, set()).add({'tram': 'T', 'trol': 'Y'}.get(m['t'], 'B'))
        ROUTES_OUT.append({'id': rid, 'n': m['n'], 't': m['t'], 'op': m['op'], **({'op2': m['op2']} if m.get('op2') else {}), 'f': cov24 >= 480 or (bool(peak_all) and min(peak_all) <= 15), 'pk': round(min(peak_all), 1) if peak_all and min(peak_all) < 999 else None,
                           'fh': round(cov24 / 60, 1), 'avg': round(660 / deps) if deps else None, 'c': cities,
                           'ends': [out_dirs[0]['from'], out_dirs[0]['head']],
                           'sn': sorted({STOPS[s][0] for s in main_stops})})
        # (przystanki tylko na wariantach – np. Godętowo, Bożepole Wielkie w kursach SKM do Lęborka: bez nich strona nie znajdowała
        #  odjazdów, przystanku w wyszukiwarce ani linii na stronie przystanku; `sn` zostaje samą trasą podstawową – kolory, „Kurs przez”)
        _sv = sorted({STOPS[s][0] for s in city_stops} - set(ROUTES_OUT[-1]['sn']))
        if _sv: ROUTES_OUT[-1]['sv'] = _sv
        if m.get('nt'): ROUTES_OUT[-1]['nt'] = True; ROUTES_OUT[-1]['f'] = False

# ---- dni pliku → dni okna ----
# Rozkład każdej DATY okna bierze się z tej samej daty pliku (dt w plikach linii) – bez zgadywania z „wzorcowej” środy, soboty i niedzieli
# tygodnia. Plik przewoźnika bywa krótszy niż okno (ZTM Gdańsk: do czwartku 7.01 – w tygodniu 4–10.01 brakowało sobót i niedzieli): do końca
# ostatniego tygodnia dni bez danych dostają rozkład ostatniego opublikowanego dnia tego samego rodzaju i są oznaczone jako przewidywane (est).
LINE_END = {}   # linia -> (ostatni dzień pliku, ostatni dzień pokazywany, {dni przewidywane})
def day_map(svc, used, rks, foreign=False, label=''):
    """svc: kalendarz -> daty; used: kalendarz -> liczba kursów; rks: linie tego pliku. Zwraca {dzień okna: dzień pliku}"""
    n = collections.Counter()
    for sv, c in used.items():
        for d in svc.get(sv, ()): n[d] += c
    if not n: return {}
    D = lambda d: datetime.datetime.strptime(d, '%Y%m%d').date(); S = lambda d: d.strftime('%Y%m%d')
    ty = lambda d: 'h' if d in _wh and not foreign else dtype(d)
    lo = S(TODAY - datetime.timedelta(days=21)); near = [d for d in n if d >= lo and d not in SPEC] or [d for d in n if d not in SPEC]
    # (pełny dzień: co najmniej 40 % najpełniejszego dnia tego rodzaju i 12 % najpełniejszego dnia w ogóle – plik Warszawy z zbiorkom.live miał od
    #  2.01 do 23.01 po 4 kursy dziennie i przy samej medianie te trzy tygodnie uchodziły za rozkład)
    top = max(n[d] for d in near); med = {t: max([n[d] for d in near if dtype(d) == t] or [0]) for t in 'wsh'}
    ok = lambda d: n.get(d, 0) > 0 and n[d] >= max((.05 if d in SPEC else .4) * med[ty(d)], .12 * top)
    F = max((d for d in n if d not in SPEC and ok(d)), default=max(n))
    # (święta zaraz po ostatnim zwykłym dniu – z pliku; pojedyncze daty daleko dalej – Wejherowo: 31.12.2027 – nie wydłużają pliku)
    while S(D(F) + datetime.timedelta(days=1)) in SPEC and ok(S(D(F) + datetime.timedelta(days=1))): F = S(D(F) + datetime.timedelta(days=1))
    win = [S(TODAY + datetime.timedelta(days=i)) for i in range(WINDOW_DAYS)]
    b = max(D(F), TODAY + datetime.timedelta(days=6)); to = min(S(b + datetime.timedelta(days=6 - b.weekday())), WIN_SUN)
    good = sorted(d for d in n if d not in SPEC and ok(d)); xmas = lambda d: dtype(d) == 'w' and d[4:] >= '1223'
    def ref(d):
        t = ty(d); c = [r for r in good if r < d and r <= F and dtype(r) == t]
        if not c: c = [r for r in good if dtype(r) == t][:1]
        # (Trzech Króli to w Polsce zwykły rozkład niedzielny – nowszy wzór niedzieli niż sprzed święta; Gdańsk 168: nowy rozkład od 6.01)
        if t == 'h' and not foreign and c:
            tk = d[:4] + '0106'
            if c[-1] < tk < d and tk <= F and ok(tk) and abs(n[tk] - n[c[-1]]) <= .1 * n[c[-1]]: return tk
        # (dzień nauki szkolnej nie bierze rozkładu z przerwy świątecznej, gdy jest inny wzór)
        if not foreign and not xmas(d): c = [r for r in c if not xmas(r)] or [r for r in good if r > d and dtype(r) == t and not xmas(r)][:1] or c
        if not c: return None
        if t == 'w' and D(d).weekday() == 4:   # (piątek: własny rozkład w wielu miastach – ostatni piątek, o ile nie jest starszy niż tydzień)
            f = [r for r in c if D(r).weekday() == 4 and (D(c[-1]) - D(r)).days < 7]
            if f: return f[-1]
        return c[-1]
    out = {}; est = set(); hole = []
    for d in win:
        if d > to: break
        # (święto w środku przerwy w danych – Wejherowo, 6.01.2027 – to też brak danych, nie „linia nie kursuje”)
        if d in SPEC and d <= F and not ok(d):
            nb = [S(D(d) + datetime.timedelta(days=k)) for k in (-1, 1, -2, 2, -3, 3)]; nb = [x for x in nb if x not in SPEC]
            if any(ok(x) for x in nb) and not all(n.get(x, 0) <= .02 * top for x in nb[:2]): out[d] = d; continue
        elif d <= F and (d in SPEC or n.get(d, 0) > .1 * med[ty(d)] and n[d] > .02 * top or not med[ty(d)]): out[d] = d; continue
        q = ref(d)
        if not q and d <= F and n.get(d): out[d] = d; continue   # (nie ma wzoru tego rodzaju dnia – zostaje to, co jest w pliku)
        if q: out[d] = q; est.add(d); hole += [d] if d < F else []
    for rk in rks: LINE_END[rk] = (F, to, est)
    print('dni w pliku %s: do %s%s%s' % (label, F, '; przewidywane: %s – %s' % (min(est), max(est)) if est else '', '; dni bez danych w środku pliku: ' + ', '.join(hole) if hole else ''))
    if F < win[0]: print('UWAGA: %s – plik przewoźnika skończył się %s, rozkład z ostatnich opublikowanych dni' % (label, F))
    return out
def map_days(svc, rot, rks_all=True, foreign=False, label=''):
    """{(linia, dzień okna): [kursy]} z kalendarzy pliku i mapy dni"""
    used = collections.Counter(sv for _, sv in rot.values())
    dm_ = day_map(svc, used, {rk for rk, _ in rot.values()}, foreign, label); inv = collections.defaultdict(list)
    for d, q in dm_.items(): inv[q].append(d)
    of = {sv: [d for q in svc.get(sv, ()) if q in inv for d in inv[q]] for sv in used}; by = collections.defaultdict(list)
    for tid, (rk, sv) in rot.items():
        for d in of[sv]: by[(rk, d)].append(tid)
    return by
def feed_days(path, route_of_trip, fill=True):
    """returns {(route_key, date): [trip_ids]} for the dates of the window (fill: missing days at the end of the file – map_days)"""
    svc_dates = collections.defaultdict(set)
    if os.path.exists(path + '/calendar.txt'):
        for r in rd(path + '/calendar.txt'):
            d0 = datetime.datetime.strptime(r['start_date'], '%Y%m%d').date(); d1 = datetime.datetime.strptime(r['end_date'], '%Y%m%d').date()
            days = ['monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday']
            x = d0
            while x <= d1:
                if r[days[x.weekday()]] == '1': svc_dates[r['service_id']].add(x.strftime('%Y%m%d'))
                x += datetime.timedelta(days=1)
    if os.path.exists(path + '/calendar_dates.txt'):
        for r in rd(path + '/calendar_dates.txt'):
            if r['exception_type'] == '1': svc_dates[r['service_id']].add(r['date'])
            else: svc_dates[r['service_id']].discard(r['date'])
    if fill: return map_days(svc_dates, route_of_trip, label=os.path.basename(path))
    window = {(TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS)}
    by = collections.defaultdict(list)
    for tid, (rk, svc) in route_of_trip.items():
        for d in svc_dates.get(svc, ()):
            if d in window: by[(rk, d)].append(tid)
    return by

FOREIGN = set(XAREAS) | {'ber', 'ham', 'prg', 'bts', 'fl'}   # (miasta z innym kalendarzem świąt niż Polska)
def choose(by, op=None, fri=False, foreign=False):
    """pick one date per route & day type -> {tid: (rk, daytype)}, dates
    fri: each week's Friday kept too when its trips differ from the weekday's (Warszawa: the metro through the night to
    Saturday, shown by the page at the top of Saturday's column)"""
    chosen = {}; dates = collections.defaultdict(dict)
    if op and by: OPEND[op] = max(OPEND.get(op, ''), max(min(d, LINE_END[rk][0]) if rk in LINE_END else d for (rk, d) in by))
    days_of = collections.defaultdict(dict)
    for (rk, d), l in by.items():
        if l: days_of[rk][d] = l
    rks = {k[0] for k in by}; last = max((d for (_, d) in by), default='')
    fd_ = {d for (_, d) in by}; known = [wi for wi in range(len(WEEKS)) if all(DAYS[t + str(wi)] in fd_ for t in 'wsh')]
    for rk in rks:
        # (każda data okna: daty o tych samych kursach razem – klucze C0, C1…; z nich build_routes zapisuje „dt”, plan każdej daty)
        cls = {}
        for d in sorted(days_of[rk]): cls.setdefault(frozenset(days_of[rk][d]), []).append(d)
        dates[rk]['!c'] = {'C%d' % i: ds_ for i, ds_ in enumerate(cls.values())}
        for i, tids in enumerate(cls):
            for tid in tids: chosen.setdefault(tid, []).append((rk, 'C%d' % i))
        if foreign: dates[rk]['!f'] = 1
        # (tygodnie, które plik obejmuje, a linia w nich nie jeździ – szkolne w przerwie świątecznej: strona nie bierze wtedy rozkładu
        #  z późniejszego tygodnia, jak przy pliku zaczynającym się dopiero za kilka dni – pole „nw”, tpKey)
        nw = [str(wi) for wi in known if not any((rk, DAYS[t + str(wi)]) in by for t in 'wsh')]
        if nw: dates[rk]['!n'] = nw
        # strict: a line that does not run on the chosen day shows no departures for that day type
        strict = any((rk, rep) in by for rep in DAYS.values())
        for k, rep in DAYS.items():
            dates[rk][k] = rep
            if strict:
                d = rep if (rk, rep) in by else None
            else:   # the line runs on none of the three days: show its nearest days of each type instead
                cands = [d for (r2, d) in by if r2 == rk and dtype(d) == k[0]]
                d = min(cands) if cands else None
                if d: dates[rk][k] = d
            if not d: continue
            for tid in by[(rk, d)]: chosen.setdefault(tid, []).append((rk, k))
        # other weekdays of each week whose trips differ from the chosen weekday: candidates for a special day column
        # (build_routes keeps the first one that really has a different timetable, as key x<week>)
        for wi, wk in enumerate(WEEKS):
            rep = DAYS.get('w%d' % wi); reps = set(by.get((rk, rep), ()))
            d0 = datetime.datetime.strptime(wk['from'], '%Y%m%d').date()
            for i in range(7):
                dd = (d0 + datetime.timedelta(days=i)).strftime('%Y%m%d')
                if dd == rep or dtype(dd) != 'w' or dd in SPEC or (rk, dd) not in by: continue   # (dni szczególne – niżej, osobno)
                if set(by[(rk, dd)]) != reps:
                    for tid in by[(rk, dd)]: chosen.setdefault(tid, []).append((rk, 'X%d:%s' % (wi, dd)))
                    if fri and datetime.datetime.strptime(dd, '%Y%m%d').weekday() == 4:
                        for tid in by[(rk, dd)]: chosen.setdefault(tid, []).append((rk, 'P%d:%s' % (wi, dd)))
        # (dni szczególne: kursy każdego z nich – porównanie z typem dnia w build_routes; bez kursów – linia tego dnia nie jeździ)
        for dd in SPEC_WIN:
            if dd > last or (op and dd > OPEND.get(op, last)): continue
            if (rk, dd) not in by: dates[rk]['D' + dd] = dd
            else:
                for tid in by[(rk, dd)]: chosen.setdefault(tid, []).append((rk, 'D' + dd))
    return chosen, dates

# ---------------- ZTM Gdańsk ----------------
P = SCR + '/gtfs/x'
def linie_specjalne(path, feed):
    """lines that the operator's file leaves out (the Christmas tram 1 of GAiT): written in reczne/linie_specjalne.json with the
    feed's own stop ids, appended to the feed's routes, trips, stop_times and calendar_dates before it is read"""
    try: J = json.load(open(os.path.join(HERE, 'reczne', 'linie_specjalne.json'), encoding='utf-8'))
    except Exception: return
    def add(name, rows):
        fn = path + '/' + name
        with open(fn, encoding='utf-8-sig') as f: hdr = next(csv.reader(f))
        tail = open(fn, 'rb').read()[-1:]
        with open(fn, 'a', encoding='utf-8', newline='') as f:
            if tail not in (b'\n', b''): f.write('\r\n')
            w = csv.DictWriter(f, hdr, extrasaction='ignore', lineterminator='\r\n')
            for r in rows: w.writerow({k: r.get(k, '') for k in hdr})
    for L in J.get('linie', []):
        if L.get('feed') != feed: continue
        rid = L['route_id']; svc = 'sp_' + rid
        add('routes.txt', [{'route_id': rid, 'agency_id': '0', 'route_short_name': L['n'], 'route_type': L.get('route_type', '3')}])
        add('calendar_dates.txt', [{'service_id': svc, 'date': d, 'exception_type': '1'} for d in L['dates']])
        tr = []; stt = []
        for D in L['dirs']:
            for k, times in enumerate(D['trips']):
                tid = '%s_%s_%d' % (rid, D['dir'], k)
                tr.append({'route_id': rid, 'service_id': svc, 'trip_id': tid, 'trip_headsign': D['head'], 'direction_id': D['dir']})
                for q, (sid, t) in enumerate(zip(D['stops'], times)):
                    stt.append({'trip_id': tid, 'arrival_time': t + ':00', 'departure_time': t + ':00', 'stop_id': sid, 'stop_sequence': str(q), 'pickup_type': '0', 'drop_off_type': '0'})
        add('trips.txt', tr); add('stop_times.txt', stt)
        print('linia specjalna %s (%s): %d kursów, %d dni' % (L['n'], feed, len(tr), len(L['dates'])))
linie_specjalne(P, 'ztm')
# linie wspólne ZTM i ZKM (171): ZTM podaje w swoim pliku tylko swoje kursy – kursy ZKM dopisane na tych samych słupkach (do 25.12.2026 pomijane: 27 z 77 w dzień roboczy)
WSPOLNE = set()
try:
    for _n, _x in __import__('wspolne').dolacz(P, SCR + '/gdy', 'zkm-', lambda n: re.sub(r'^Gdynia\s+', '', n)).items(): WSPOLNE.add(_n); print('linia wspólna %s: dopisane kursy ZKM (kurs × dzień): %d, takie same: %d, nowe słupki: %d' % (_n, *_x))
except Exception as e: uwaga('Linie wspólne ZTM i ZKM', 'kursy ZKM niedopisane (%s: %s)' % (type(e).__name__, e))
for r in rd(P + '/stops.txt'):
    n, num = split_name(r['stop_name'])
    c = ztm_city(n)
    # ZTM prefixes stops in Sopot and Gdynia with the city name; ZKM does not. Drop it so both share names.
    if c in ('sop', 'gdy'): n = re.sub(r'^(Sopot|Gdynia)\s+', '', n)
    # a town's name twice (ZTM writes the town before the stop's name, also when the name starts with it: "Pruszcz Gdański
    # Pruszcz Gdański Dworzec", "Bogatka Bogatka II"): once
    else: n = re.sub(r'^(\S+(?: \S+)?) \1(?= )', r'\1', n)
    STOPS[r['stop_id']] = [n, num, round(float(r['stop_lat']), 5), round(float(r['stop_lon']), 5), c]
ztm_routes = {r['route_id']: r for r in rd(P + '/routes.txt')}
zt = json.load(open(SCR + '/ztrips.json', encoding='utf-8'))
zt = [x for day in zt.values() for x in day['trips']]   # trips are listed per day: take all days
DEPOT = {(str(x['routeId']), str(x['tripId'])) for x in zt if re.search(r'Zajezdnia|Baza', x['tripHeadsign'])}
rot = {}; tmeta = {}
for r in rd(P + '/trips.txt'):
    parts = r['trip_id'].split('_')
    rot[r['trip_id']] = (r['route_id'], r['service_id'])
    tmeta[r['trip_id']] = (r['direction_id'], len(parts) > 1 and (r['route_id'], parts[1]) in DEPOT)
    if r.get('shape_id'): TSHAPE[r['trip_id']] = 'g' + r['shape_id']
chosen, dates = choose(feed_days(P, rot), 'ZTM Gdańsk')
# trips in the ZTM feed that the ZTM website does not show: line -> day types left out (w weekdays, s Saturdays, h Sundays)
# line 7 runs on weekdays only, but the feed of October 2026 also lists weekend trips
ZTM_NO_DAYS = {}   # (line 7 at weekends is shown again, as in the feed)
for tid in list(chosen):
    rk = rot[tid][0]; no = ZTM_NO_DAYS.get(ztm_routes[rk]['route_short_name'], '') if rk in ztm_routes else ''
    if no:
        chosen[tid] = [(r, k) for r, k in chosen[tid] if k[0] not in no]
        if not chosen[tid]: del chosen[tid]
st = collections.defaultdict(list)
for r in rd(P + '/stop_times.txt'):
    if r['trip_id'] in chosen:
        st[r['trip_id']].append((int(r['stop_sequence']), r['stop_id'], tmin(r['departure_time'] or r['arrival_time']), r['pickup_type'], r['drop_off_type']))
groups = collections.defaultdict(list); meta_of = {}
for tid, rows in st.items():
    rows.sort(); rows = godziny([(x[1], x[2], x[3], x[4]) for x in rows if not (x[3] == '1' and x[4] == '1')])
    if len(rows) < 2 or len({x[0] for x in rows}) < 2: continue   # (kurs z jednym przystankiem – w pliku Bratysławy postój na pętli linii okrężnej zapisany jako kurs „Jesenského – Jesenského”: drugi, nieistniejący kierunek)
    for rk, k in chosen[tid]:
        groups[rk].append((k, tmeta[tid][1], tmeta[tid][0], rows))
        if tid in TSHAPE: SHAPE_OF.setdefault((rk, tuple(x[0] for x in rows)), TSHAPE[tid])
for rk in groups:
    rt = ztm_routes[rk]; short = rt['route_short_name']
    t = 'tram' if rt['route_type'] == '900' else 'bus'
    if short.startswith('N'): t = 'night'
    elif short[0] == 'T' or (short[0] == 'M' and short != 'M32'): t = 'repl'   # M32 is an ordinary bus line
    meta_of[rk] = {'id': rk, 'n': short, 't': t, 'op': 'ZTM Gdańsk', 'dates': dates[rk]}
    if short in WSPOLNE: meta_of[rk]['op2'] = 'ZKM Gdynia'   # (drugi przewoźnik – podpis źródła)
    # (nocna linia tramwajowa N0 – sylwestrowa: 'night' gubił rodzaj, przystanki tramwajowe Brama Wyżynna 01/02 itd. dostawały symbol autobusu)
    if t == 'night' and rt['route_type'] in ('0', '900'): meta_of[rk]['nt'] = True
for rk in groups:
    groups[rk], _n = depot_short(groups[rk])
    if _n: print(f"kursy skrócone z/do zajezdni jako zwykłe – {meta_of[rk]['n']}: {_n}")
build_routes(groups, meta_of)
ztm_names = {r['n'] for r in ROUTES_OUT}


# ---------------- ZKM Gdynia ----------------
P = SCR + '/gdy'
for r in rd(P + '/stops.txt'):
    n, num = split_name(r['stop_name'])
    STOPS['y' + r['stop_id']] = [n, num, round(float(r['stop_lat']), 5), round(float(r['stop_lon']), 5), zkm_city(r['zone_id'])]
zroutes = {}; ZKM_ZJ = set()
for r in rd(P + '/routes.txt'):
    short = r['route_short_name']
    # („... - Grabówek SKM”: linie 700, 710, 740, 760, 770 – kursy z wielu krańców w stronę zajezdni albo Dworca Głównego, z normalnym wsiadaniem;
    #  do 25.12.2026 pomijane jako „depot runs”)
    if r['route_long_name'].startswith('...'): ZKM_ZJ.add('y' + re.sub(r'\W', '', short))
    if short in ztm_names: continue                              # linia wspólna (171): kursy ZKM już dopisane do pliku ZTM (wspolne.py)
    zroutes[r['route_id']] = r
rot = {}; tmeta = {}
for r in rd(P + '/trips.txt'):
    if r['route_id'] not in zroutes: continue
    if r.get('shape_id'): TSHAPE[r['trip_id']] = 'y' + r['shape_id']
    key = 'y' + re.sub(r'\W', '', zroutes[r['route_id']]['route_short_name'])   # merge duplicates of the same number
    rot[r['trip_id']] = (key, r['service_id']); tmeta[r['trip_id']] = (r['direction_id'] or '0', False)
chosen, dates = choose(feed_days(P, rot), 'ZKM Gdynia')
st = collections.defaultdict(list)
for r in rd(P + '/stop_times.txt'):
    if r['trip_id'] in chosen:
        st[r['trip_id']].append((int(r['stop_sequence']), 'y' + r['stop_id'], tmin(r['departure_time'] or r['arrival_time']), r['pickup_type'] or '0', r['drop_off_type'] or '0'))
groups = collections.defaultdict(list); meta_of = {}
# ZKM publishes some lines as one round trip; split them at the turning point into two directions
SPLIT_AT = {'y153': 'Wielki Kack Fikakowo', 'y192': 'Płyta Redłowska', 'y203': 'Działki Leśne - Sztumska', 'y144': 'Rynek Non-Stop', 'y114': 'Demptowo',
            'y133': 'Płyta Redłowska', 'y87': 'Janowo SKM', 'y185': 'Rynek Non-Stop',
            # (przegląd 30.11.2026: kursy tam i z powrotem jako jeden kierunek; 177 – prawdziwa linia okrężna, bez podziału)
            'y128': 'Oksywie Dolne', 'y252': 'Mały Kack Sandomierska', 'y204': 'Działki Leśne - Sztumska',
            'yN10': 'Babie Doły', 'yN20': 'Pustki Cisowskie'}
for tid, rows in st.items():
    rows.sort(); rows = godziny([(x[1], x[2], x[3], x[4]) for x in rows if not (x[3] == '1' and x[4] == '1')])
    if len(rows) < 2 or len({x[0] for x in rows}) < 2: continue   # (kurs z jednym przystankiem – w pliku Bratysławy postój na pętli linii okrężnej zapisany jako kurs „Jesenského – Jesenského”: drugi, nieistniejący kierunek)
    for rk, k in chosen[tid]:
        parts = [(tmeta[tid][0], rows)]
        sp = SPLIT_AT.get(rk)
        if sp:
            idx = next((i for i, x in enumerate(rows) if 0 < i < len(rows) - 1 and STOPS[x[0]][0] == sp), None)
            if idx is not None: parts = [('0', rows[:idx + 1]), ('1', rows[idx:])]
            else: parts = [('1' if STOPS[rows[0][0]][0] == sp else '0', rows)]
        for dd_, rr in parts:
            if len(rr) < 2: continue
            groups[rk].append((k, tmeta[tid][1], dd_, rr))
            # a split round trip keeps the shape of the whole loop, marked with the half it needs ("|0" or "|1")
            if tid in TSHAPE: SHAPE_OF.setdefault((rk, tuple(x[0] for x in rr)), TSHAPE[tid] + ('|' + dd_ if len(parts) == 2 else ''))
def fix_dirs(lst):
    """ZKM direction_id is unreliable: orient each trip against the line's most common pattern by stop names."""
    pc = collections.Counter(tuple(x[0] for x in rows) for _, _, _, rows in lst)
    ref = [STOPS[sid][0] for sid in pc.most_common(1)[0][0]]
    pos = {}
    for i, n in enumerate(ref): pos.setdefault(n, i)
    out = []
    # (linia okrężna – 177 w Sopocie: nazwy przystanków powtarzają się w drugiej połowie pętli, więc kurs skrócony z jej końca
    #  (Malczewskiego → Sanatorium „Leśnik”) dostawał pozycje z pierwszej połowy i wychodził „w drugą stronę” – osobny, nieistniejący
    #  kierunek. Kurs, którego ciąg przystanków jest kawałkiem pętli, należy do jej jedynego kierunku)
    loop = len(ref) > 2 and ref[0] == ref[-1]
    rs = '\x1f'.join(ref)
    for k, lf, d, rows in lst:
        if loop:
            nm = [STOPS[x[0]][0] for x in rows]
            if len(nm) > 1 and ('\x1f' + '\x1f'.join(nm) + '\x1f') in ('\x1f' + rs + '\x1f'):
                out.append((k, lf, '0', rows)); continue
        ps = [pos[STOPS[x[0]][0]] for x in rows if STOPS[x[0]][0] in pos]
        up = sum(1 for a, b in zip(ps, ps[1:]) if b > a); down = sum(1 for a, b in zip(ps, ps[1:]) if b < a)
        if up == down and ps: nd = '0' if ps[0] <= len(ref) / 2 else '1'
        else: nd = '0' if up > down else '1'
        if not ps: nd = d
        out.append((k, lf, nd, rows))
    return out
for rk in list(groups):
    if rk not in SPLIT_AT and rk not in ZKM_ZJ: groups[rk] = fix_dirs(groups[rk])   # (ZKM_ZJ: jeden wspólny kraniec, a początków kilkanaście – zawsze jeden kierunek)
# trolleybus lines where only some trips are run by buses (the GTFS marks them as bus routes)
TROLLEY_LINES = {'34', '181', 'X'}
first_route = {}
for rid, r in zroutes.items(): first_route.setdefault('y' + re.sub(r'\W', '', r['route_short_name']), r)
for rk in groups:
    r = first_route[rk]; short = r['route_short_name']
    t = 'trol' if (r['route_type'] == '800' or short in TROLLEY_LINES) else 'bus'
    if short.startswith('N'): t = 'night'
    meta_of[rk] = {'id': rk, 'n': short, 't': t, 'op': 'ZKM Gdynia', 'dates': dates[rk]}
n0 = len(ROUTES_OUT); build_routes(groups, meta_of); print('ZKM', len(ROUTES_OUT) - n0)
for r in ROUTES_OUT[n0:]:
    if re.fullmatch(r'y?7\d\d', r['id']): r['f'] = False   # (linie 7xx w Trójmieście nigdy kolorowe, niezależnie od częstotliwości)
    if r['id'] in ZKM_ZJ and r.get('ends'): r['ends'] = ['…', r['ends'][-1]]   # (kursy z wielu krańców do jednego celu – jak w pliku ZKM: „... - Kacze Buki”)

# ---------------- Rail: S1 (SKM), S2 and S22 (PKM, POLREGIO) ----------------
P = SCR + '/tr'
parent = {}; rstops = {}; plat = {}
def nr_peronu(t):
    """numer peronu kolejowego dokładnie jak w pliku („3”, „1a”); inne oznaczenia („BUS”) i brak – pusty"""
    m = re.fullmatch(r'\s*(\d+[a-f]?)\s*', t or ''); return m.group(1) if m else ''
def peron_kursu(sid, pl):
    """słupek peronu, z którego naprawdę odjeżdża ten pociąg (wiersz linii ma peron najczęstszy) – wpis przystanku jak dla wiersza, z własnym numerem"""
    q = re.sub(r'p(\d+[a-f]?)?$', '', sid) + 'p' + pl
    if q not in STOPS: STOPS[q] = [STOPS[sid][0], pl, *STOPS[sid][2:]]
    return q
for r in rd(P + '/stops.txt'):
    parent[r['stop_id']] = r['parent_station'] or r['stop_id']
    plat[r['stop_id']] = nr_peronu(r['platform_code'])
    if not r['parent_station']: rstops[r['stop_id']] = r
def station(sid): return parent.get(sid, sid)
rtrips = {}
for r in rd(P + '/trips.txt'):
    if r['route_id'] in ('SKMT_S1', 'PR_REG'): rtrips[r['trip_id']] = r
rst = collections.defaultdict(list)
for r in rd(P + '/stop_times.txt'):
    if r['trip_id'] in rtrips:
        rst[r['trip_id']].append((int(r['stop_sequence']), station(r['stop_id']), tmin(r['departure_time'] or r['arrival_time']), r['pickup_type'] or '0', r['drop_off_type'] or '0', plat.get(r['stop_id'], '')))
for v in rst.values(): v.sort(); v[:] = godziny(v, 2)
sname = lambda s: rstops[s]['stop_name']
def corridor(trip_filter, a, b):
    best = None
    for tid, rows in rst.items():
        if not trip_filter(tid): continue
        names = [sname(x[1]) for x in rows]
        if a in names and b in names:
            i, j = sorted((names.index(a), names.index(b)))
            seg = [x[1] for x in rows[i:j + 1]]
            if best is None or len(seg) > len(best): best = seg
    ORDERED.append(list(best or []))
    return set(best or [])
ORDERED = []
AIR_N = 'Gdańsk Port Lotniczy'   # (stacja po nazwie – identyfikatory stacji różne w plikach zbiorkom.live i mkuran.pl)
names_of = lambda t: [sname(x[1]) for x in rst[t]]
is_pr = lambda t: rtrips[t]['route_id'] == 'PR_REG'
s1_trip = lambda t: rtrips[t]['route_id'] == 'SKMT_S1'
# S2: through the airport (Gdańsk – Osowa), and since the line was cut in two, also Osowa – Gdynia (changing trains in Osowa)
s2b_trip = lambda t: is_pr(t) and 'Gdańsk Osowa' in names_of(t) and 'Gdynia Główna' in names_of(t) and 'Gdańsk Kokoszki' not in names_of(t) and not any(sname(x[1]) == AIR_N for x in rst[t])
s2_trip = lambda t: is_pr(t) and (any(sname(x[1]) == AIR_N for x in rst[t]) or s2b_trip(t))
s22_trip = lambda t: is_pr(t) and 'Gdańsk Kokoszki' in names_of(t) and 'Gdańsk Wrzeszcz' in names_of(t)
CORR = {
    'kS1': corridor(s1_trip, 'Gdańsk Śródmieście', 'Lębork'),
    'kS2': corridor(s2_trip, 'Gdańsk Wrzeszcz', 'Gdynia Główna') | corridor(s2_trip, 'Gdańsk Główny', 'Gdańsk Osowa') | corridor(s2b_trip, 'Gdańsk Osowa', 'Gdynia Główna'),
    'kS22': corridor(lambda t: s22_trip(t) and not any(sname(x[1]) == AIR_N for x in rst[t]), 'Gdańsk Wrzeszcz', 'Somonino'),
}
ENDS = {'kS1': ('Gdańsk Wrzeszcz', 'Gdynia Główna'), 'kS2': ('Gdańsk Wrzeszcz', 'Gdańsk Osowa'), 'kS22': ('Gdańsk Wrzeszcz', 'Somonino')}
TEST = {'kS1': s1_trip, 'kS2': s2_trip, 'kS22': s22_trip}
ORD = {}
for _rk, _seq in (('kS1', ORDERED[0]), ('kS22', ORDERED[-1])):
    _nm = [sname(x) for x in _seq]
    if _seq and ENDS[_rk][0] in _nm and ENDS[_rk][1] in _nm:
        ORD[_rk] = _seq if _nm.index(ENDS[_rk][0]) < _nm.index(ENDS[_rk][1]) else _seq[::-1]
print('rail corridors', {k: len(v) for k, v in CORR.items()})
# the stations of line R (the regional trains Pruszcz Gdański – Wejherowo): an S2/S22 train that goes on there goes on as line R
R_NAMES = set()
for _t, _rows in rst.items():
    if not is_pr(_t) or s2_trip(_t) or s22_trip(_t): continue
    _ns = [sname(x[1]) for x in _rows]
    if 'Pruszcz Gdański' in _ns and 'Wejherowo' in _ns:
        _a, _b = sorted((_ns.index('Pruszcz Gdański'), _ns.index('Wejherowo'))); _seg = set(_ns[_a:_b + 1])
        if len(_seg) > len(R_NAMES): R_NAMES = _seg
# (linie kolejowe Trójmiasta budowane niżej – z numerów linii w danych organizatora, po definicji add_rail)


# ---------------- Krynica-Zdrój – Kraków: the trains to and from Krynica-Zdrój, one line per operator ----------------
# PKP Intercity (PKP), POLREGIO (PR) and Koleje Małopolskie (KM), all on the line through Muszyna, Nowy Sącz and Tarnów; each
# train is shown on the part of its run between Krynica-Zdrój and Kraków Główny. The lines belong to the Krynica-Zdrój and
# Muszyna area. Koleje Małopolskie: its trains on that line (K7P), also when they turn back at Nowy Sącz.
KM_BOX = (49.33, 49.47, 20.75, 21.06)   # stations here count as Krynica-Zdrój/Muszyna, the others as outside the area (kmx)
in_km_box = lambda la, lo: KM_BOX[0] <= la <= KM_BOX[1] and KM_BOX[2] <= lo <= KM_BOX[3]
KR_LINES = {   # route_id (z kolej_zb.py) -> line id, number, operator, colour
    # (oznaczenia linii z rozkładu od 13.12.2026, jak w plikach przewoźników: K7, K7P, K71; PKP Intercity – P30;
    #  wahadło Nowy Sącz – Marcinkowice w pliku Polregio bez oznaczenia („REG”) – K46, jak w obecnym rozkładzie (Koleo);
    #  wcześniej wszystkie pociągi Polregio były jedną linią K7, a Koleje Małopolskie (K7P, K71) pomijane)
    'IC_IC': ('kIC', 'P30', 'PKP Intercity', '#f28c00'),
    # (TLK z numerem linii w nazwie pociągu – „Wit Stwosz (P30)” – to P30, patrz kr_line; „Karpaty” numeru nie ma – osobna linia TLK)
    'IC_TLK': ('kTLK', 'TLK', 'PKP Intercity', '#8505a3'),
    'IC': ('kIC', 'P30', 'PKP Intercity', '#f28c00'),   # (od 13.12.2026 część pociągów IC do Krynicy w pliku przewoźnika bez kategorii – trasa „IC”)
    'PR_K7': ('kPR', 'K7', 'POLREGIO', '#d7141a'),
    'PR_K7P': ('kK7P', 'K7P', 'POLREGIO, Koleje Małopolskie', '#d7141a'), 'KML_K7P': ('kK7P', 'K7P', 'POLREGIO, Koleje Małopolskie', '#d7141a'),
    'KML_K71': ('kK71', 'K71', 'Koleje Małopolskie', '#5a53a8'),
    'PR_REG': ('kK46', 'K46', 'POLREGIO', '#c10000'),
    'PR_K3P': ('kK3P', 'K3P', 'POLREGIO', '#0f6e3a'),
    # (Muszyna – Plaveč – Poprad-Tatry, z ZSSK; sezonowo w soboty i niedziele – kursy i dni z pliku Kolei Małopolskich, linia M7; poza sezonem jej w pliku nie ma)
    'KML_M7': ('kBE', 'Beliansky Expres', 'Koleje Małopolskie', '#436915'),
}
kr_line = lambda t: KR_LINES['IC_IC' if t['route_id'] == 'IC_TLK' and '(P30)' in (t.get('trip_short_name') or '') else t['route_id']] if t['route_id'] in KR_LINES else None
NS_BOX = (49.3, 50.1, 20.2, 21.6)   # (pociągi przez Nowy Sącz poza korytarzem Krynica – Kraków: Jasło, Marcinkowice – w tym obszarze)
try:
    kr_station = next(s for s, r in rstops.items() if r['stop_name'] == 'Krynica-Zdrój')
    kr_trips = {}
    for r in rd(P + '/trips.txt'): kr_trips[r['trip_id']] = r
    kr_hit = set()
    # (także pociągi przez Nowy Sącz, które nie dojeżdżają do Krynicy – np. K7 Stróże – Piwniczna: linie kolejowe Nowego Sącza)
    ns_st = {s for s, r in rstops.items() if r['stop_name'].startswith('Nowy Sącz')}
    for r in rd(P + '/stop_times.txt'):
        if station(r['stop_id']) == kr_station or station(r['stop_id']) in ns_st: kr_hit.add(r['trip_id'])
    kml_line = {t for t, r in kr_trips.items() if r['route_id'] in ('KML_K7P', 'KML_K7', 'KML_K71', 'KML_M7')}   # Koleje Małopolskie towards Krynica and Nowy Sącz
    krst = collections.defaultdict(list)
    for r in rd(P + '/stop_times.txt'):
        if r['trip_id'] in kr_hit or r['trip_id'] in kml_line:
            krst[r['trip_id']].append((int(r['stop_sequence']), station(r['stop_id']), tmin(r['departure_time'] or r['arrival_time']), r['pickup_type'] or '0', r['drop_off_type'] or '0', plat.get(r['stop_id'], '')))
    for v in krst.values(): v.sort(); v[:] = godziny(v, 2)
    # the corridor: the longest run between Krynica-Zdrój and Kraków Główny, in order from Krynica
    kr_seq = []
    for tid, rows in krst.items():
        nm_ = [sname(x[1]) for x in rows]
        if 'Kraków Główny' in nm_ and 'Krynica-Zdrój' in nm_:
            i, j = nm_.index('Krynica-Zdrój'), nm_.index('Kraków Główny')
            seg = [x[1] for x in (rows[i:j + 1] if i < j else rows[j:i + 1][::-1])]
            if len(seg) > len(kr_seq): kr_seq = seg
    kr_allowed = set(kr_seq) | {s for s, r in rstops.items() if NS_BOX[0] <= float(r['stop_lat'] or 0) <= NS_BOX[1] and NS_BOX[2] <= float(r['stop_lon'] or 0) <= NS_BOX[3]}
    kr_allowed |= {x[1] for t, v in krst.items() if kr_trips[t]['route_id'] == 'KML_M7' for x in v}   # (stacje na Słowacji leżą poza NS_BOX)
    ns_ll = next(((float(r['stop_lat']), float(r['stop_lon'])) for s, r in rstops.items() if r['stop_name'] == 'Nowy Sącz'), (49.62, 20.71))
    ns_d = lambda sid: (float(rstops[sid]['stop_lat']) - ns_ll[0]) ** 2 + ((float(rstops[sid]['stop_lon']) - ns_ll[1]) * .65) ** 2
    rot = {}
    for tid in krst:
        if tid not in kr_trips: continue
        ln = kr_line(kr_trips[tid])
        if ln: rot[tid] = (ln[0], kr_trips[tid]['service_id'])
    groups = collections.defaultdict(list); pc = collections.defaultdict(collections.Counter); runs_kr = []; kr_dates = {}
    for lid, num, op, col in dict.fromkeys(KR_LINES.values()):
        chosen, dates = choose(feed_days(P, {t: v for t, v in rot.items() if v[0] == lid}, fill=False), op)
        kr_dates[lid] = dates.get(lid)
        for tid, lst in chosen.items():
            run = [x for x in krst[tid] if x[1] in kr_allowed]
            if len(run) < 2: continue
            if run[0][1] in kr_seq and run[-1][1] in kr_seq: d = '0' if kr_seq.index(run[-1][1]) > kr_seq.index(run[0][1]) else '1'   # 0: towards Kraków
            else: d = '0' if ns_d(run[-1][1]) > ns_d(run[0][1]) else '1'   # (poza korytarzem: 0 – od Nowego Sącza)
            for x in run: pc[(d, x[1])][x[5]] += 1
            for _, k in lst: runs_kr.append((tid, lid, k, d, run))
    for tid, lid, k, d, run in runs_kr:
        rows2 = []
        for x in run:
            pl = min(pc[(d, x[1])].items(), key=lambda q: (-q[1], q[0]))[0]   # (remis: niższy numer – nie przypadkowa kolejność)
            sid = 'k' + x[1] + 'p' + pl
            if sid not in STOPS:
                r = rstops[x[1]]; la, lo = round(float(r['stop_lat']), 5), round(float(r['stop_lon']), 5)
                STOPS[sid] = [r['stop_name'], pl, la, lo, 'km' if in_km_box(la, lo) else 'kmx', 'rail']
            rows2.append((sid, x[2], x[3], x[4], peron_kursu(sid, x[5])))
        shp = kr_trips[tid].get('shape_id')
        if shp: SHAPE_OF.setdefault((lid, tuple(x[0] for x in rows2)), 'r' + shp + '|c')
        full = krst[tid]
        groups[lid].append((k, False, d, rows2, (sname(full[0][1]) if full[0][1] in kr_allowed else None, sname(full[-1][1]))))
    for lid, num, op, col in dict.fromkeys(KR_LINES.values()):
        if not groups.get(lid) or not kr_dates.get(lid): continue
        n0 = len(ROUTES_OUT)
        reaches = any(STOPS[x[0]][0] == 'Krynica-Zdrój' for g in groups[lid] for x in g[3])
        build_routes({lid: groups[lid]}, {lid: {'id': lid, 'n': num, 't': 'rail', 'op': op, 'dates': kr_dates[lid],
                                                **({'main_ends': ('Krynica-Zdrój', 'Kraków Główny')} if reaches else {})}})
        in_km = any(STOPS[x[0]][4] == 'km' for g in groups[lid] for x in g[3])
        for r in ROUTES_OUT[n0:]: r['c'] = ['km'] if lid == 'kBE' else ['km', 'ns'] if in_km else ['ns']; r['f'] = True; r['k'] = col; r['cat'] = 'rail'   # (Krynica-Zdrój i Muszyna oraz Nowy Sącz – sekcja Kolej)
        print('Kolej Krynica-Zdrój – Kraków,', op + ':', len(groups[lid]), 'kursów')
except Exception as e: padl('Kolej Krynica-Zdrój – Kraków', lambda r: r['t'] == 'rail' and bool({'km', 'ns'} & set(r.get('c') or ())), e)

# ---------------- more trains: SKA in Kraków, Koleje Mazowieckie and WKD in Warszawa, line R in the Tricity ----------------
# add_rail(): the trips of the given routes of a GTFS folder as lines; whole runs, or (cut) only their part between two
# stations. Stations get ids prefix + station + 'p' + platform; area: the area of the lines (a separate one is registered
# in NEW_ROUTE_IDS for its map files), or a function of the station name.
EXTRA_RAIL = collections.defaultdict(list)
def add_rail(folder, sel, area, prefix, op_default, cut=None, skip_names=(), set_c=True, contig=False, cont=None, tsel=None, kt=None):
    par, rs_, pl_ = {}, {}, {}
    for r in rd(folder + '/stops.txt'):
        par[r['stop_id']] = r.get('parent_station') or r['stop_id']
        pl_[r['stop_id']] = nr_peronu(r.get('platform_code'))
        if not r.get('parent_station'): rs_[r['stop_id']] = r
    st_ = lambda sid: par.get(sid, sid)
    nm_ = lambda s: rs_[s]['stop_name'] if s in rs_ else s
    if tsel:   # (kursy przypisane do linii przez funkcję – trasa w danych bez numeru linii, np. dawne pociągi Polregio)
        trips = {}
        for r in rd(folder + '/trips.txt'):
            k_ = tsel(r)
            if k_ in sel: trips[r['trip_id']] = dict(r, route_id=k_)
    else: trips = {r['trip_id']: r for r in rd(folder + '/trips.txt') if r['route_id'] in sel}
    rows = collections.defaultdict(list)
    for r in rd(folder + '/stop_times.txt'):
        if r['trip_id'] in trips:
            rows[r['trip_id']].append((int(r['stop_sequence']), st_(r['stop_id']), tmin(r['departure_time'] or r['arrival_time']), r.get('pickup_type') or '0', r.get('drop_off_type') or '0', pl_.get(r['stop_id'], '')))
    for v in rows.values(): v.sort(); v[:] = godziny(v, 2)
    if skip_names:
        for t in [t for t, v in rows.items() if any(nm_(x[1]) in skip_names for x in v)]: del rows[t]
    seq = None
    if cut:   # the stations between the two ends, in order (from the longest run through both)
        best = []
        for v in rows.values():
            ns = [nm_(x[1]) for x in v]
            if cut[0] in ns and cut[1] in ns:
                a, b = ns.index(cut[0]), ns.index(cut[1]); seg = [x[1] for x in (v[a:b + 1] if a < b else v[b:a + 1][::-1])]
                if len(seg) > len(best): best = seg
        seq = best
        if not seq: print('Kolej %s: brak odcinka %s – %s' % (op_default, *cut)); return []
    lines = collections.defaultdict(list)
    for rid, v in sel.items(): lines[v[0]].append(rid)
    out_ids = []
    for lid, rids in lines.items():
        num, col, op = sel[rids[0]][1], sel[rids[0]][2], sel[rids[0]][3] or op_default
        rot = {t: (lid, r['service_id']) for t, r in trips.items() if r['route_id'] in rids and t in rows}
        if not rot: continue
        chosen, dates = choose(feed_days(folder, rot, fill=False), op)
        if not dates.get(lid): continue
        runs = []
        for tid, lst in chosen.items():
            run = rows[tid]
            if seq is not None and contig:   # only an unbroken part inside the section (a train that leaves it and comes back: its longest part)
                parts, cur = [], []
                for x in run:
                    if x[1] in seq: cur.append(x)
                    elif cur: parts.append(cur); cur = []
                if cur: parts.append(cur)
                run = max(parts, key=len) if parts else []
            elif seq is not None: run = [x for x in run if x[1] in seq]
            if len(run) < 2: continue
            runs.append((tid, lst, run))
        if not runs: continue
        ref = seq or [x[1] for x in max((r[2] for r in runs), key=len)]
        if num == 'S2':
            # S2 – jeden ciąg Gdańsk Główny – Wrzeszcz – … – Osowa – Karwiny – Stadion – Gdynia Główna, złożony z najdłuższego kursu
            # przez Wrzeszcz do Osowej i najdłuższego z Osowej do Gdyni. Dawniej odniesieniem był najdłuższy kurs (np. z Somonina) albo
            # direction_id pliku – w okresie, gdy linia jeździ w dwóch częściach, oba kursy „do Osowej” (z Wrzeszcza i z Gdyni)
            # trafiały do jednego kierunku i przesiadka wypadała w złym miejscu, a przystanki szły w złej kolejności
            _nms = lambda r_: [nm_(x[1]) for x in r_]
            def _via(r_, a_, m_, b_):   # (m_ między a_ i b_ w przebiegu kursu)
                n_ = _nms(r_)
                if not {a_, m_, b_} <= set(n_): return False
                i_, j_, k_ = n_.index(a_), n_.index(m_), n_.index(b_); return min(i_, k_) < j_ < max(i_, k_)
            _A = max((r_[2] for r_ in runs if _via(r_[2], 'Gdańsk Wrzeszcz', 'Gdańsk Rębiechowo', 'Gdańsk Osowa')), key=len, default=None)   # (przez lotnisko – nie kurs przez Sopot i Karwiny)
            _B = max((r_[2] for r_ in runs if _via(r_[2], 'Gdańsk Osowa', 'Gdynia Karwiny', 'Gdynia Główna')), key=len, default=None)
            if _A and _B:
                _a = [x[1] for x in _A]; _na = _nms(_A)
                if _na.index('Gdańsk Osowa') < _na.index('Gdańsk Wrzeszcz'): _a, _na = _a[::-1], _na[::-1]
                _a = _a[:_na.index('Gdańsk Osowa') + 1]
                _b = [x[1] for x in _B]; _nb = _nms(_B)
                if _nb.index('Gdańsk Osowa') > _nb.index('Gdynia Główna'): _b, _nb = _b[::-1], _nb[::-1]
                _b = _b[_nb.index('Gdańsk Osowa'):_nb.index('Gdynia Główna') + 1]
                _r2 = _a + [x for x in _b[1:] if x not in _a]
                if len(set(_r2)) == len(_r2): ref = _r2
        def d_ref(run):
            c = [x[1] for x in run if x[1] in ref]
            return ('0' if ref.index(c[-1]) > ref.index(c[0]) else '1') if len(c) >= 2 else None
        # kursy mające z najdłuższym przebiegiem najwyżej jedną wspólną stację (S2: Gdańsk Osowa – Gdynia Główna wobec Gdańsk
        # Wrzeszcz – Gdańsk Osowa): kierunek z direction_id pliku, przełożony tak jak u pozostałych kursów – nie z długości
        # geograficznej (ta odwracała drugą część linii)
        _dm = collections.defaultdict(collections.Counter)
        for tid, lst, run in runs:
            dr = d_ref(run); fd = (trips[tid].get('direction_id') or '').strip()
            if dr is not None and fd: _dm[fd][dr] += 1
        def d_of(run, tid=None):
            dr = d_ref(run)
            if dr is not None: return dr
            fd = (trips[tid].get('direction_id') or '').strip() if tid else ''
            if fd in _dm: return _dm[fd].most_common(1)[0][0]
            return '0' if float(rs_[run[-1][1]]['stop_lon']) > float(rs_[run[0][1]]['stop_lon']) else '1'
        pc = collections.defaultdict(collections.Counter)
        for tid, lst, run in runs:
            d = d_of(run, tid)
            for x in run: pc[(d, x[1])][x[5]] += 1
        groups = collections.defaultdict(list)
        for tid, lst, run in runs:
            d = d_of(run, tid); rows2 = []
            for x in run:
                pl = min(pc[(d, x[1])].items(), key=lambda q: (-q[1], q[0]))[0]   # (remis: niższy numer – nie przypadkowa kolejność)
                sid = prefix + x[1] + 'p' + pl
                if sid not in STOPS:
                    r = rs_[x[1]]
                    STOPS[sid] = [r['stop_name'], pl, round(float(r['stop_lat']), 5), round(float(r['stop_lon']), 5), area(r['stop_name']) if callable(area) else area, 'rail']
                rows2.append((sid, x[2], x[3], x[4], peron_kursu(sid, x[5])))
            shp = trips[tid].get('shape_id')
            if shp and folder == P: SHAPE_OF.setdefault((lid, tuple(x[0] for x in rows2)), 'r' + shp + '|c')
            full = rows[tid]
            cl = cont(tid) if cont and full[-1] is not run[-1] else None   # goes on beyond the section as another line
            for _, k in lst: groups[lid].append((k, False, d, rows2, (nm_(run[0][1]) if seq is None or full[0][1] in seq else None, nm_(full[-1][1]), cl)))
        n0 = len(ROUTES_OUT)
        build_routes(dict(groups), {lid: {'id': lid, 'n': num, 't': 'rail', 'op': op, 'dates': dates[lid], **({'main_ends': cut} if cut else {}), **({'change': 'Gdańsk Osowa'} if num == 'S2' else {})}})   # (S2 Trójmiasto: przesiadka w Osowej)
        for r in ROUTES_OUT[n0:]:
            if set_c: r['c'] = [area]
            r['f'] = True; r['k'] = col; r['cat'] = 'rail'; out_ids.append(r['id'])
            if kt and kt.get(num): r['kt'] = kt[num]
        print('Kolej %s %s: %d kursów' % (op, num, len(runs)))
    return out_ids
try:
    # Kraków: SKA1–SKA3 (Koleje Małopolskie, and POLREGIO's trains on SKA2 and SKA3)
    _ska = {'KML_SKA1': ('kSKA1', 'SKA1', '#00b1eb', 'Koleje Małopolskie'), 'KML_SKA2': ('kSKA2', 'SKA2', '#e82f89', 'Koleje Małopolskie'),
            'PR_SKA2': ('kSKA2', 'SKA2', '#e82f89', 'Koleje Małopolskie'), 'KML_SKA3': ('kSKA3', 'SKA3', '#e8a400', 'Koleje Małopolskie'),
            'PR_SKA3': ('kSKA3', 'SKA3', '#e8a400', 'Koleje Małopolskie')}
    EXTRA_RAIL['krk'] += add_rail(P, _ska, 'krk', 'q', 'Koleje Małopolskie')
except Exception as e: padl('SKA Kraków', lambda r: r['id'].startswith('kSKA'), e)
try:
    # Kraków: pozostałe linie regionalne przez Kraków (K2, K3, K5, K7, K7P, K63… – POLREGIO i Koleje Małopolskie; S3, S7, S34 – Koleje
    # Śląskie), całe przebiegi. Tylko kursy zatrzymujące się w Krakowie (np. K7 Stróże – Piwniczna to linia Nowego Sącza). Osobne
    # identyfikatory (kk…), bo K7 i K7P obszaru Krynicy (kPR, kK7P) mają stacje przycięte do korytarza Krynica – Kraków i obszar km/kmx
    _agn = {'PR': 'POLREGIO', 'KML': 'Koleje Małopolskie', 'KS': 'Koleje Śląskie'}
    _krs = {r['stop_id'] for r in rd(P + '/stops.txt') if r['stop_name'].startswith('Kraków')}
    _krt = {r['trip_id'] for r in rd(P + '/stop_times.txt') if r['stop_id'] in _krs}
    _kra = {r['route_id'] for r in rd(P + '/trips.txt') if r['trip_id'] in _krt}
    _krr = {r['route_id']: r for r in rd(P + '/routes.txt') if r['agency_id'] in _agn and r['route_type'] == '2' and r['route_id'] in _kra
            and re.fullmatch(r'[KS]\d+P?', r['route_short_name'].strip())}   # (bez SKA – wyżej – i bez tras bez numeru: „REG”)
    _kro = collections.defaultdict(set)
    for r in _krr.values(): _kro[r['route_short_name'].strip()].add(_agn[r['agency_id']])
    _krx = {i: ('kk' + r['route_short_name'].strip(), r['route_short_name'].strip(), '#' + (r.get('route_color') or 'd7141a').lower(),
                ', '.join(sorted(_kro[r['route_short_name'].strip()], reverse=True))) for i, r in sorted(_krr.items())}
    # stacje sieci SKA – Kraków, dalsze (Zakopane, Krynica, Kielce, Racibórz…) – obszar krkx: mapa miasta nie obejmuje pół Polski, a trasa
    # jest na niej przycinana do 2 stacji poza miastem (cropRoute), w całości po zaznaczeniu linii
    _krn = {v[0] for k, v in STOPS.items() if k.startswith('q') and v[4] == 'krk'}
    _kri = add_rail(P, _krx, lambda n: 'krk' if n in _krn or n.startswith('Kraków') else 'krkx', 'q', 'POLREGIO', set_c=False,
                    tsel=lambda r: r['route_id'] if r['trip_id'] in _krt else None)
    for r in ROUTES_OUT:
        if r['id'] in _kri: r['c'] = ['krk']
    EXTRA_RAIL['krk'] += _kri
except Exception as e: padl('Kolej regionalna Kraków', lambda r: r['id'].startswith('kk'), e)
try:
    # Warszawa: Koleje Mazowieckie (regional lines, whole runs)
    _km = {r['route_id']: ('kKM' + r['route_short_name'], r['route_short_name'], '#' + (r.get('route_color') or '008800'), 'Koleje Mazowieckie')
           for r in rd(P + '/routes.txt') if r['agency_id'] == 'KM' and r['route_type'] == '2' and not r['route_id'].endswith('_BUS')}
    EXTRA_RAIL['waw'] += add_rail(P, _km, 'waw', 'q', 'Koleje Mazowieckie')
except Exception as e: padl('Koleje Mazowieckie', lambda r: r['id'].startswith('kKM'), e)
try:
    # Poznań: Poznańska Kolej Metropolitalna, PKM1–PKM5 (Koleje Wielkopolskie and POLREGIO, whole runs), in their own colours
    _pk = {}
    for r in rd(P + '/routes.txt'):
        m = re.match(r'(KW|PR)_(PKM\d+)$', r['route_id'])
        if m and r['route_type'] == '2':
            _pk[r['route_id']] = ('k' + m.group(2), m.group(2), '#' + (r.get('route_color') or '3A76C2'), None)
    _ops = collections.defaultdict(set)
    for rid, v in _pk.items(): _ops[v[0]].add('Koleje Wielkopolskie' if rid.startswith('KW_') else 'POLREGIO')
    _pk = {rid: (v[0], v[1], v[2], ', '.join(sorted(_ops[v[0]]))) for rid, v in _pk.items()}
    _txt = {r['route_id']: '#' + (r.get('route_text_color') or 'FFFFFF') for r in rd(P + '/routes.txt') if r['route_id'] in _pk}
    _ids = add_rail(P, _pk, 'poz', 'q', 'Koleje Wielkopolskie')
    for r in ROUTES_OUT:
        if r['id'] in _ids:
            r['kt'] = next((_txt[rid] for rid, v in _pk.items() if v[1] == r['n']), '#ffffff')
    EXTRA_RAIL['poz'] += _ids
except Exception as e: padl('PKM Poznań', lambda r: r['id'].startswith('kPKM'), e)
try:
    # Warszawa: WKD (Warszawska Kolej Dojazdowa, its own GTFS from mkuran.pl)
    _wz = os.path.join(SCR, 'wkd.zip')
    try:   # (zbiorkom.live, potem mkuran.pl)
        fetch('https://api.zbiorkom.live/api6-open/pkp/gtfs/WKD', _wz)
        if not zipfile.is_zipfile(_wz): raise ValueError('nie ZIP')
    except Exception: fetch('https://mkuran.pl/gtfs/wkd.zip', _wz)
    zipfile.ZipFile(_wz).extractall(os.path.join(SCR, 'wkd')); os.remove(_wz)
    _wr = next(rd(os.path.join(SCR, 'wkd') + '/routes.txt'))['route_id']   # (identyfikator trasy różny w obu źródłach)
    EXTRA_RAIL['waw'] += add_rail(os.path.join(SCR, 'wkd'), {_wr: ('kWKD', 'WKD', '#990099', 'Warszawska Kolej Dojazdowa')}, 'waw', 'w', 'Warszawska Kolej Dojazdowa')
except Exception as e: padl('WKD', lambda r: r['id'] == 'kWKD', e)
try:
    # SKM Warszawa (S1–S40): w pliku mkuran.pl razem z ZTM; przy pliku z zbiorkom.live – z jego osobnego pliku kolei SKM
    if WAW_ZB or not os.path.exists(SCR + '/waw/stops.txt') and any(r['id'].startswith('wS') for r in PREV.ix.get('routes', [])):   # (bez pliku Warszawy zostają jej poprzednie dane – SKM była w nich osobno)
        _sz = os.path.join(SCR, 'skmw.zip'); fetch('https://api.zbiorkom.live/api6-open/pkp/gtfs/SKM', _sz); zipfile.ZipFile(_sz).extractall(os.path.join(SCR, 'skmw')); os.remove(_sz)
        _sk = {}
        for r in rd(os.path.join(SCR, 'skmw') + '/routes.txt'):
            if r['route_type'] == '2': n = r['route_short_name'].strip(); _sk[r['route_id']] = ('wS' + n, n, '#' + (r.get('route_color') or 'b4242b').lower(), 'SKM Warszawa')
        EXTRA_RAIL['waw'] += add_rail(os.path.join(SCR, 'skmw'), _sk, 'waw', 'w', 'SKM Warszawa')
except Exception as e: padl('SKM Warszawa', lambda r: r['id'].startswith('wS'), e)
try:
    # Trójmiasto: linie kolejowe według organizatora (Samorząd Województwa Pomorskiego) – numer linii z danych (route_short_name
    # tras PR_PM_… i SKMT_…: S1, S2, R3, RE7, R11, R12, R31…), od 13.12.2026; dawne kursy Polregio bez numeru (do 12.12) przypisane
    # do tych samych linii po przebiegu. Tylko linie, które jeżdżą przez Gdańsk, Sopot lub Gdynię. Kolory z danych (jak na
    # schemacie województwa), S1 i S2 – dotychczasowe.
    _tri = lambda nm: rail_city(nm) in ('gda', 'sop', 'gdy')
    _rt = {r['route_id']: r for r in rd(P + '/routes.txt')}
    _pm = {rid: r for rid, r in _rt.items() if (rid.startswith('PR_PM_') or rid.startswith('SKMT_')) and r['route_type'] == '2'}
    _num = lambda rid: _pm[rid]['route_short_name'].strip()
    _sts = {}
    for r in rd(P + '/stops.txt'): _sts[r['stop_id']] = r
    _nm = lambda sid: (_sts.get(_sts[sid].get('parent_station') or sid) or _sts[sid])['stop_name'] if sid in _sts else sid
    _tstops = collections.defaultdict(set)
    _alltr = {r['trip_id']: r for r in rd(P + '/trips.txt')}
    for r in rd(P + '/stop_times.txt'):
        t = _alltr.get(r['trip_id'])
        if t and (t['route_id'] in _pm or t['route_id'] == 'PR_REG'): _tstops[r['trip_id']].add(_nm(r['stop_id']))
    def _legacy(tid):   # (dawne kursy Polregio w Trójmieście – do 12.12.2026)
        ns = _tstops.get(tid, set())
        if not any(_tri(n) for n in ns): return None
        if tid in rtrips and s2_trip(tid): return 'S2'
        if tid in rtrips and s22_trip(tid): return 'R11'
        if ns & {'Hel', 'Władysławowo', 'Puck', 'Jastarnia'}: return 'R12'
        if ns & {'Chojnice', 'Czersk', 'Kościerzyna'}: return 'RE7'
        if ns & {'Laskowice Pomorskie', 'Pelplin', 'Morzeszczyn'}: return 'R31'
        return 'R3'
    def _tsel(t):
        rid = t['route_id']
        if rid in _pm: return 'L' + _num(rid)
        if rid == 'PR_REG':
            n = _legacy(t['trip_id']); return 'L' + n if n else None
        return None
    # linie przejeżdżające przez Trójmiasto
    _lines = collections.defaultdict(set)
    for tid, t in _alltr.items():
        k = _tsel(t)
        if k and any(_tri(n) for n in _tstops.get(tid, ())): _lines[k].add(t['route_id'])
    _col = {}; _txt = {}
    for rid, r in _pm.items():
        n = _num(rid)
        if r.get('route_color'): _col.setdefault(n, '#' + r['route_color'].lower())
        if r.get('route_text_color'): _txt.setdefault(n, '#' + r['route_text_color'].lower())
    _col.update({'S1': '#1f9a3e', 'S2': '#d7263d'}); _txt.update({'S1': '#ffffff', 'S2': '#ffffff'})
    def _op(k):   # (przewoźnik z tras linii: SKM, Polregio albo oba – np. R3)
        ag = {('PKP SKM w Trójmieście' if rid.startswith('SKMT') else 'POLREGIO') for rid in _lines[k]}
        return ', '.join(sorted(ag, key=lambda a: a != 'POLREGIO'))
    _sel = {k: ('k' + k[1:], k[1:], _col.get(k[1:], '#8b1a1a'), _op(k)) for k in _lines}
    print('Kolej Trójmiasto – linie:', sorted(k[1:] for k in _sel))
    add_rail(P, _sel, rail_city, 'k', 'POLREGIO', set_c=False, tsel=_tsel, kt=_txt)
except Exception as e: padl('Kolej Trójmiasto', lambda r: r['t'] == 'rail' and bool(r.get('c')) and set(r['c']) <= {'gda', 'gdy', 'sop', 'oth'}, e)




# ---------------- Bydgoszcz: ZDMiKP ----------------
P = SCR + '/byd'
bstops = list(rd(P + '/stops.txt'))
# the feed has no pole numbers: number the poles of each stop name in the order of their ids (01, 02, …)
_poles = collections.defaultdict(list)
bname = lambda r: re.sub(r'\s+-\s+Peron\s+\d+$', '', r['stop_name'].strip())   # "Bielawy - Peron 1" is a pole of Bielawy
for r in sorted(bstops, key=lambda r: r['stop_id']): _poles[bname(r)].append(r['stop_id'])
for r in bstops:
    n = bname(r); l = _poles[n]
    STOPS['b' + r['stop_id']] = [n, '%02d' % (l.index(r['stop_id']) + 1) if len(l) > 1 else '', round(float(r['stop_lat']), 5), round(float(r['stop_lon']), 5), 'byd']
broutes = {r['route_id']: r for r in rd(P + '/routes.txt')}
rot = {}; tmeta = {}
for r in rd(P + '/trips.txt'):
    if r['route_id'] not in broutes: continue
    key = 'b' + re.sub(r'\W', '', broutes[r['route_id']]['route_short_name'])
    rot[r['trip_id']] = (key, r['service_id'])
    # no direction_id in this feed (fix_dirs sorts the trips); runs to or from a depot are marked by the headsign
    tmeta[r['trip_id']] = (r.get('direction_id') or '0', bool(re.search(r'Zajezdnia', r.get('trip_headsign', ''))))
chosen, dates = choose(feed_days(P, rot), 'ZDMiKP Bydgoszcz')
st = collections.defaultdict(list)
for r in rd(P + '/stop_times.txt'):
    if r['trip_id'] in chosen:
        st[r['trip_id']].append((int(r['stop_sequence']), 'b' + r['stop_id'], tmin(r['departure_time'] or r['arrival_time']), r.get('pickup_type') or '0', r.get('drop_off_type') or '0'))
groups = collections.defaultdict(list); meta_of = {}
# runs only as far as Toruńska / Kazimierza Wielkiego (the tram depot): runs to or from the depot, unless the line ends there anyway
bsn = {'b' + r['stop_id']: r['stop_name'] for r in rd(P + '/stops.txt')}
BYD_DEPOT = re.compile(r'Kazimierza Wielkiego|^Toruńska')
_ends = collections.defaultdict(collections.Counter)
for tid, rows in st.items():
    rows.sort()
    for rk, k in chosen[tid]: _ends[rk][bsn.get(rows[0][1], '')] += 1; _ends[rk][bsn.get(rows[-1][1], '')] += 1
for tid, rows in st.items():
    rows.sort(); rows = godziny([(x[1], x[2], x[3], x[4]) for x in rows if not (x[3] == '1' and x[4] == '1')])
    if len(rows) < 2 or len({x[0] for x in rows}) < 2: continue   # (kurs z jednym przystankiem – w pliku Bratysławy postój na pętli linii okrężnej zapisany jako kurs „Jesenského – Jesenského”: drugi, nieistniejący kierunek)
    for rk, k in chosen[tid]:
        top = {n for n, _ in _ends[rk].most_common(2)}
        dep = tmeta[tid][1] or any(BYD_DEPOT.search(bsn.get(x, '')) and bsn.get(x, '') not in top for x in (rows[0][0], rows[-1][0]))
        groups[rk].append((k, dep, tmeta[tid][0], rows))
for rk in list(groups): groups[rk] = fix_dirs(groups[rk])
first_b = {}
for rid, r in broutes.items(): first_b.setdefault('b' + re.sub(r'\W', '', r['route_short_name']), r)
for rk in groups:
    r = first_b[rk]; short = r['route_short_name']
    t = 'tram' if r['route_type'] == '0' else 'bus'
    if re.match(r'^\d+N$', short): t = 'night'
    elif short.startswith('Za'): t = 'repl'   # ZaT, ZaT6: buses replacing trams
    meta_of[rk] = {'id': rk, 'n': short, 't': t, 'op': 'ZDMiKP Bydgoszcz', 'dates': dates[rk]}
street_shapes(groups, 'Bydgoszcz', trams={rk for rk, m in meta_of.items() if m['t'] == 'tram'})   # the feed has no shapes
n0 = len(ROUTES_OUT); build_routes(groups, meta_of); print('ZDMiKP Bydgoszcz', len(ROUTES_OUT) - n0)
# the trams in ZDMiKP's own colours (its tram network map), used all over the city
BYD_TRAM_COLORS = {'2': '#2e3192', '3': '#ed1c24', '4': '#a6d423', '5': '#f6bc13', '6': '#00a650', '7': '#f47216', '8': '#a04636',
                   '9': '#a52e84', '10': '#918f90', '11': '#e17793', 'ZaT': '#9d65b9', 'ZaT6': '#ec008c'}
for r in ROUTES_OUT[n0:]:
    if r['n'] in BYD_TRAM_COLORS: r['f'] = True; r['k'] = BYD_TRAM_COLORS[r['n']]; r['kt'] = '#ffffff'


# ---------------- Krynica-Zdrój and Muszyna: no open data, timetables written down from the PDFs (reczne/) ----------------
MANUAL = os.path.join(HERE, 'reczne', 'krynica_muszyna.json')
if os.path.exists(MANUAL):
    KMD = json.load(open(MANUAL, encoding='utf-8'))
    # more lines of the area, kept in a file of their own (reczne/narzedzia/make_dodatkowe.py): the RAFATEX private
    # line to Nowy Sącz and the cross-border bus to Bardejov; their stops outside the area are marked 'kmx'
    EXTRA = os.path.join(HERE, 'reczne', 'km_dodatkowe.json')
    if os.path.exists(EXTRA):
        _x = json.load(open(EXTRA, encoding='utf-8'))
        for sid, v in _x['stops'].items(): KMD['stops'].setdefault(sid, v)
        KMD['lines'].update(_x['lines']); KMD['trips'] += _x['trips']; KMD.setdefault('legs', {}).update(_x.get('legs', {}))
    # (drugi peron „<id>b”/„<id>c” bez własnego obszaru dziedziczy obszar peronu głównego – 12.2026: perony powrotne RX1 od Krzyżówki do
    #  Nowego Sącza miały domyślne 'km' i Nowy Sącz, Łabowa, Nawojowa pokazywały się jako przystanki Krynicy, każdy dwa razy – km i kmx)
    def _km_area(sid):
        v = KMD['stops'].get(sid)
        if v and len(v) > 5: return v[5]
        m = re.fullmatch(r'(.+?)[bc]', sid)
        return _km_area(m.group(1)) if m and m.group(1) in KMD['stops'] else 'km'
    for sid, (n, num, la, lo, *_x) in KMD['stops'].items(): STOPS[sid] = [n, num, la, lo, _km_area(sid)]
    # MPGK Krynica-Zdrój: its own timetables number lines by days (K6 all Saturday runs, K7 all Sunday runs, K5 every
    # village); here each run is given the line of its route, so that a line keeps one route on every day
    # one route per line; a run that leaves its line's route (via Pułaskiego, Zieleniewskiego, Szkolna, …) gets the
    # line number + 10 (K1 -> K11, K3 -> K13, …)
    # numbering 10–18: mpgk_line() sorts the runs into routes (10A, 10B…); runs with the same number make one line,
    # the routes other than the main one become its variants
    MPGK_LINES = {
        '10': ('#c62828', 'Czarny Potok Gondola – Centrum – Słotwińska Pętla'),
        '11': ('#1565c0', 'Zawodzie – Czarny Potok – Źródlana – Centrum – Stara Droga Gazownia'),
        '12': ('#b7791f', 'Zawodzie – Reymonta – Czarny Potok'),
        '13': ('#2e7d32', 'Czarny Potok – Centrum – Pułaskiego – Tylicz Rynek'),
        '14': ('#ad1457', 'Czarny Potok – Centrum – Tylicz – Muszynka'),
        '15': ('#e65100', 'Czarny Potok – Centrum – Mochnaczka – Tylicz Rynek'),
        '16': ('#6a1b9a', 'Zawodzie – Centrum – Mochnaczka Wyżna – Berest – Polany'),
        '17': ('#00838f', 'Zawodzie – Centrum – Zieleniewskiego – Czyrna – Piorunka – Polany'),
        '18': ('#5d4037', 'Tylicz – Mochnaczka / Muszynka – Czyrna – Piorunka – Polany'),
    }
    MPGK_SRC = {k for k, v in KMD['lines'].items() if 'MPGK' in v.get('op', '')} | {t['line'] for t in KMD['trips'] if re.fullmatch(r'K\d+', t['line'])}
    _KZ = 'Krynica-Zdrój '
    _sid = {}
    for k, v in KMD['stops'].items(): _sid.setdefault(v[0], k)   # (the first id of a name: not a second platform <id>b)
    _nm = lambda s: KMD['stops'][s][0].replace(_KZ, '')
    _mi = lambda x: int(x[:2]) * 60 + int(x[3:])
    def _mpgk_norm(st):
        """Akademia Rolnicza and Czarny Potok Pętla are served by every run between Czarny Potok and the Gondola"""
        G, AK, AZ, OS, PE = 'Czarny Potok Gondola', 'Czarny Potok Akademia Rolnicza', 'Czarny Potok Azoty', 'Czarny Potok Osiedle', 'Czarny Potok Pętla'
        st = [[_nm(s), _mi(t), s] for s, t in st]; out = []   # (the stop ids kept: a merged stop or a platform keeps its id)
        for x in st:
            if out and {out[-1][0], x[0]} == {G, AZ}: out.append([AK, (out[-1][1] + x[1]) // 2])
            out.append(x)
        st = out; n = [x[0] for x in st]
        for i in range(len(st) - 1, 0, -1):
            if n[i] == AZ and n[i - 1] == OS and not (i >= 3 and n[i - 2] == PE):
                tt = st[i - 1][1]; st[i:i] = [[PE, tt + 1], [OS, tt + 2]]; n = [x[0] for x in st]
        for i in range(len(st) - 2):
            if n[i] == AZ and n[i + 1] == OS and n[i + 2] != PE:
                tt = st[i + 1][1]; st[i + 2:i + 2] = [[PE, tt + 1], [OS, tt + 2]]; n = [x[0] for x in st]
        for i in range(1, len(st)):
            if st[i][1] < st[i - 1][1]: st[i][1] = st[i - 1][1]
        return [[x[2] if len(x) > 2 else _sid[_KZ + x[0]] if _KZ + x[0] in _sid else _sid[x[0]], '%02d:%02d' % divmod(x[1], 60)] for x in st]
    def mpgk_line(n):
        j = ' | '.join(n); h = lambda w: w in j
        bank = h('Zdrojowa Bank'); zr = h('Źródlana'); zi = h('Zieleniewskiego'); pu = h('Pułaskiego')
        if not bank:
            if h('Tylicz') or h('Polany') or h('Berest') or h('Piorunka'):
                if h('Mochnaczka Wyżna') and h('Berest'): return '18B'
                return '18A' if h('Czyrna') else '18C'
            if h('Reymonta'): return '12'
        if h('Czyrna') or (zi and (h('Piorunka') or h('Polany'))): return '17B' if zr else '17A'
        if h('Berest') or h('Polany') or h('Piorunka'): return '16B' if zr else '16A'
        if h('Muszynka'): return '15B' if h('Mochnaczka') else ('14B' if zr else '14A')
        if h('Tylicz'):
            if h('Mochnaczka'): return '15A'
            return '13C' if zi else '13B' if zr else '13A'
        if h('Stara Droga') or h('Jastrzębia ZAiKS'): return '11B' if zi else '11A' if zr else '11C'
        if h('Słotwińska'): return '10C' if zr else '10B' if pu else '10A'
        return '10A'
    for t in KMD['trips']:
        if t['line'] in MPGK_SRC:
            t['st'] = _mpgk_norm(t['st']); t['line'] = mpgk_line([_nm(s) for s, _ in t['st']])[:2]   # 10A/10B/10C -> one line 10 with variants
    for k in MPGK_SRC: KMD['lines'].pop(k, None)
    # an obvious slip in the timetables: towards Zawodzie the runs from Stara Droga stop at Piłsudskiego Szkoła after Stara Droga Kościół
    def _ins(st, i, name):
        if name not in _sid: return st
        tt = (_mi(st[i - 1][1]) + _mi(st[i][1])) // 2
        return st[:i] + [[_sid[name], '%02d:%02d' % divmod(tt, 60)]] + st[i:]
    for t in KMD['trips']:
        if not t['line'].startswith('11'): continue
        n = [KMD['stops'][x][0] for x, _ in t['st']]
        if n[-1].endswith('Zawodzie Pętla') and 'Krynica-Zdrój Stara Droga Kościół' in n:
            i = n.index('Krynica-Zdrój Stara Droga Kościół') + 1
            if i < len(n) and n[i] != 'Krynica-Zdrój Piłsudskiego Szkoła': t['st'] = _ins(t['st'], i, 'Krynica-Zdrój Piłsudskiego Szkoła')
    # stops with two platforms placed by hand (import_krynica.py): a run calls at the one on the right of the street in its
    # direction of travel (traffic keeps right; the street's direction from the run's course there), or the one whose
    # destinations (tok) come first among the stops still ahead; the same rule as the tool narzedzia/przystanki-krynica.html
    PLAT = KMD.get('platforms', {})
    _legs0 = KMD.get('legs', {})
    def _xy(sid): S_ = KMD['stops'][sid]; return (S_[3] * math.cos(math.radians(S_[2])), S_[2])
    def _street(a, sid, b, cx, cy):
        pts = []
        for p_, q_ in ((a, sid), (sid, b)):
            if p_ and q_: pts += _legs0.get(p_ + ' ' + q_) or (_legs0.get(q_ + ' ' + p_) or [])[::-1]
        best, bd = None, 60 / 110540
        for (la1, lo1), (la2, lo2) in zip(pts, pts[1:]):
            ax, ay = lo1 * math.cos(math.radians(la1)) - cx, la1 - cy; bx, by = lo2 * math.cos(math.radians(la2)) - cx, la2 - cy
            dx, dy = bx - ax, by - ay; l2 = dx * dx + dy * dy
            if not l2: continue
            u = max(0, min(1, -(ax * dx + ay * dy) / l2)); d_ = math.hypot(ax + u * dx, ay + u * dy)
            if d_ < bd: bd, best = d_, (dx, dy)
        return best
    def _platform(st, k):
        sid = st[k][0]; P_ = PLAT[sid]; nid = P_['b']
        tok = P_.get('tok')
        if tok:
            ahead = [KMD['stops'][x][0] for x, _ in st[k + 1:] if x in KMD['stops']]
            for nm in ahead:
                hit = [int(i) for i, ws in tok.items() if any(w in nm for w in ws)]
                if len(hit) == 1: return P_['c'] if hit[0] == 2 and P_.get('c') else nid if hit[0] == 1 else sid
        a = st[k - 1][0] if k > 0 else None; b = st[k + 1][0] if k + 1 < len(st) else None
        a = a if a in KMD['stops'] else None; b = b if b in KMD['stops'] else None
        (x0, y0), (x1, y1) = _xy(sid), _xy(nid); cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        pa = _xy(a) if a else (cx, cy); pb = _xy(b) if b else (cx, cy)
        dx, dy = pb[0] - pa[0], pb[1] - pa[1]
        sd = _street(a, sid, b, cx, cy)
        if sd: g = 1 if sd[0] * dx + sd[1] * dy >= 0 else -1; dx, dy = sd[0] * g, sd[1] * g
        if not dx and not dy: return sid
        side = lambda x, y: dx * (y - cy) - dy * (x - cx)   # < 0: right of the direction
        return nid if side(x1, y1) < side(x0, y0) else sid
    if PLAT:
        _np = collections.Counter()
        for t in KMD['trips']:
            t['st'] = [[_platform(t['st'], k), tm] if sid in PLAT else [sid, tm] for k, (sid, tm) in enumerate(t['st'])]
            for sid, _ in t['st']: _np[sid] += 1
        print('Krynica/Muszyna: perony ustawione ręcznie –', ', '.join('%s %d/%d' % (KMD['stops'][s][0].replace(_KZ, ''), _np[s], _np[P_['b']]) for s, P_ in PLAT.items()))
    for k, (col, desc) in MPGK_LINES.items():
        KMD['lines'][k] = dict(KMD['lines'].get(k, {}), op='MPGK Krynica-Zdrój', name=k, color=col, desc=desc)
    hol = pl_holidays(TODAY.year) | pl_holidays(TODAY.year + 1)
    groups = collections.defaultdict(list)
    legs = KMD.get('legs', {})   # road route between two consecutive stops (reczne/narzedzia/route_km.py)
    # MPGK poles: the stop number of its own timetables (e.g. 9a/9b at Kraszewskiego Szpital, 32b at Stara Droga
    # Gazownia; reczne/mpgk_slupki.json). Where a stop has two poles, a trip takes the one whose timetable lists
    # its destination; the pole becomes a stop of its own (id with "_a"/"_b")
    _sl_p = os.path.join(HERE, 'reczne', 'mpgk_slupki.json')
    SLUP = json.load(open(_sl_p, encoding='utf-8')) if os.path.exists(_sl_p) else {}
    _fold = lambda x: re.sub(r'[^A-Z0-9]', '', __import__('unicodedata').normalize('NFD', x.upper().replace('Ł', 'L')).encode('ascii', 'ignore').decode())
    _user = lambda sid: len(KMD['stops'].get(sid, ())) > 4 and KMD['stops'][sid][4] == 'user'   # placed by hand: its own platforms
    for sid, P_ in SLUP.items():
        if sid in STOPS and '-' in P_ and not (_user(sid) and STOPS[sid][1]): STOPS[sid][1] = P_['-']['code']
    # „h” – odjazdy powszednie z tabeli słupka (PDF MPGK z 16.02.2026): kurs, który przejeżdża wieś w obie strony, ma na obu słupkach ten sam cel
    def _pole(sid, dest, tm=None):
        if _user(sid): return sid
        P_ = SLUP.get(sid)
        if not P_ or '-' in P_ or sid not in STOPS: return sid
        fd = _fold(dest); fd += 'GONDOLA' if 'CZARNYPOTOK' in fd else ''   # Czarny Potok Pętla/Osiedle: the Gondola side
        at = [k for k in ('a', 'b') if tm and tm in P_.get(k, {}).get('h', ())]
        side = at[0] if len(at) == 1 else next((k for k in ('b', 'a') if k in P_ and any(_fold(w) in fd for w in P_[k]['tok'])), 'a' if 'a' in P_ else 'b')
        v = sid + '_' + side
        if v not in STOPS: STOPS[v] = [STOPS[sid][0], P_[side]['code']] + STOPS[sid][2:]
        return v
    _base = lambda x: re.sub(r'(?<=\d)b$', '', x.split('_')[0])   # km76_a, km76b (a second platform) -> km76
    def _trim_leg(seg, pa, pb):
        def near(p_):
            best = None
            for i in range(len(seg) - 1):
                (la1, lo1), (la2, lo2) = seg[i], seg[i + 1]; k_ = math.cos(math.radians(la1))
                ax, ay, bx, by = lo1 * k_, la1, lo2 * k_, la2; px, py = p_[1] * k_, p_[0]
                dx, dy = bx - ax, by - ay; l2 = dx * dx + dy * dy
                u = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / l2)) if l2 else 0.0
                d_ = math.hypot(px - ax - u * dx, py - ay - u * dy)
                if best is None or d_ < best[0]: best = (d_, i, u, [la1 + (la2 - la1) * u, lo1 + (lo2 - lo1) * u])
            return best
        if len(seg) < 2: return seg
        i0, q0 = 0, None
        if pa:
            n_ = near(pa)
            if n_ and n_[0] < 200 / 111000: i0, q0 = n_[1] + 1, n_[3]
        out = ([q0] if q0 else [seg[0]]) + [list(x) for x in seg[i0:] ] if q0 else [list(x) for x in seg]
        if pb:
            n_ = None; best = None
            for i in range(len(out) - 1):
                (la1, lo1), (la2, lo2) = out[i], out[i + 1]; k_ = math.cos(math.radians(la1))
                ax, ay, bx, by = lo1 * k_, la1, lo2 * k_, la2; px, py = pb[1] * k_, pb[0]
                dx, dy = bx - ax, by - ay; l2 = dx * dx + dy * dy
                u = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / l2)) if l2 else 0.0
                d_ = math.hypot(px - ax - u * dx, py - ay - u * dy)
                if best is None or d_ <= best[0]: best = (d_, i, [la1 + (la2 - la1) * u, lo1 + (lo2 - lo1) * u])
            if best and best[0] < 200 / 111000: out = out[:best[1] + 1] + [best[2]]
        return out if len(out) >= 2 else seg
    # kiedy przewoźnik nie jeździ albo jeździ według innego dnia (reczne/km_dni.json: przewoźnik lub linia → [od, do, typ dnia albo null])
    _kd = os.path.join(HERE, 'reczne', 'km_dni.json'); KM_DNI = json.load(open(_kd, encoding='utf-8')) if os.path.exists(_kd) else {}
    _spec_km = collections.defaultdict(set)
    def km_md(dd):
        y = int(dd[:4]); mon = datetime.datetime.strptime(max(d for d in pl_holidays(y) if d[4:6] in ('03', '04')), '%Y%m%d').date()
        o = (datetime.datetime.strptime(dd, '%Y%m%d').date() - mon).days + 1   # (Wielkanoc = W0, poniedziałek = W1, Wielki Piątek = W-2)
        return {dd, dd[4:], 'W%d' % o} | ({'H'} if dd in hol else set())   # (sama data RRRRMMDD – dla dni z ogłoszeń przewoźnika na jeden rok)
    KM_WIN = [(TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS)]
    km_sch = lambda ln: KMD['lines'].get(ln, {}).get('op', '') in ('MPGK Krynica-Zdrój', 'Gmina Podegrodzie')   # (kursy powszednie bez „f” – tylko w dni nauki szkolnej)
    _has_f = {t['line'] for t in KMD['trips'] if 'f' in t['days']}
    def km_day(line, dd, f=False):
        md = km_md(dd); L_ = KMD['lines'].get(line, {})
        for key in (line, L_.get('op', '')):
            for ds_, ty_ in KM_DNI.get(key, []):
                if md & set(ds_): return ty_
        return 'h' if dd in hol else 'f' if f and dtype(dd) == 'w' and sch_off(dd) else dtype(dd)
    for t in KMD['trips']:
        _dest = STOPS[t['st'][-1][0]][0] if t['st'][-1][0] in STOPS else ''
        t = dict(t, st=[[_pole(sid, _dest, tm if set(t['days']) & {'w', 'f'} else None), tm] for sid, tm in t['st']]) if SLUP else t
        rows = [(sid, tmin(tm + ':00'), '0', '0') for sid, tm in t['st']]
        ids = tuple(sid for sid, _ in t['st']); rk = KMD['lines'].get(t['line'], {}).get('area', 'km') + t['line']   # a line can belong to Nowy Sącz ('area': 'ns')
        if legs and (rk, ids) not in SHAPE_OF:   # the trip's street geometry: its legs joined (a straight line where none)
            pts = []
            for a, b in zip(ids, ids[1:]):
                if a == b: continue
                seg = legs.get(_base(a) + ' ' + _base(b)) or (legs.get(_base(b) + ' ' + _base(a)) or [])[::-1] or [STOPS[a][2:4], STOPS[b][2:4]]   # the other way round, else straight
                # (drugi peron – „b”, słupek „_a/_b” – ma przebieg wspólny z głównym: przycięty do punktu najbliższego temu peronowi,
                #  by linia przechodziła przy nim, a nie kończyła się przy słupku po drugiej stronie / kilkadziesiąt metrów dalej)
                if a != _base(a) or b != _base(b): seg = _trim_leg(seg, STOPS[a][2:4] if a != _base(a) else None, STOPS[b][2:4] if b != _base(b) else None)
                pts += seg if not pts else seg[1:]
            k = KM_KEY.setdefault(json.dumps(pts), 'k%d' % len(KM_KEY)); KM_SHAPES[k] = pts; SHAPE_OF[(rk, ids)] = k
        for k, day in DAYS.items():
            if k[0] in t['days'] and (day not in hol or k[0] == 'h'):   # on a holiday the Sunday timetable runs
                groups[rk].append((k, 0, '0', rows))
            # f: weekdays without school (RAFATEX): a timetable of its own, shown as a fourth column ("Dni robocze wolne od szkoły")
            if k[0] == 'w' and 'f' in t['days'] and day not in hol:
                groups[rk].append(('f' + k[1:], 0, '0', rows))
        # dni szczególne (święta, Wigilia, Sylwester): rozkład typu dnia z reczne/km_dni.json, a bez wpisu – niedzielny w święto
        _f = t['line'] in _has_f or km_sch(t['line'])
        for dd in KM_WIN:
            ty_ = km_day(t['line'], dd, _f)
            if ty_ and ty_ in t['days'] and not (t.get('nie') and km_md(dd) & set(t['nie'])): groups[rk].append(('C' + dd, 0, '0', rows))
            if dd not in SPEC and ty_ is not None: continue
            _spec_km[rk].add(dd)
            if ty_ and ty_ in t['days'] and not (t.get('nie') and km_md(dd) & set(t['nie'])): groups[rk].append(('D' + dd, 0, '0', rows))
    meta = {}
    for rk in groups:
        groups[rk] = fix_dirs(groups[rk])
        ln = rk[2:]
        _sd = {'D' + d: d for d in _spec_km[rk]}; _sd['!c'] = {'C' + d: [d] for d in KM_WIN}
        meta[rk] = {'id': rk, 'n': KMD['lines'].get(ln, {}).get('name', ln), 't': 'bus', 'op': KMD['lines'].get(ln, {}).get('op', ''), 'dates': {**DAYS, **_sd}, **({'sch': True} if km_sch(ln) else {}),
                    **({'cat': KMD['lines'][ln]['cat']} if KMD['lines'].get(ln, {}).get('cat') else {}),
                    **({'main_not': KMD['lines'][ln]['main_not']} if KMD['lines'].get(ln, {}).get('main_not') else {}),
                    **({'main_ends': KMD['lines'][ln]['main_ends']} if KMD['lines'].get(ln, {}).get('main_ends') else {})}
    n0 = len(ROUTES_OUT); build_routes(groups, meta)
    # every line here has a colour of its own (set in the manual file), whatever its frequency
    for r in ROUTES_OUT[n0:]:
        col = KMD['lines'].get(r['id'][2:], {}).get('color')
        if col: r['f'] = True; r['k'] = col
        r['c'] = [KMD['lines'].get(r['id'][2:], {}).get('area', 'km')]   # also the lines that run on beyond the area (Nowy Sącz, Bardejov)
        cat = KMD['lines'].get(r['id'][2:], {}).get('cat')
        if cat: r['cat'] = cat
    print('Krynica-Zdrój i Muszyna (rozkłady spisane z PDF):', len(ROUTES_OUT) - n0, 'linii')

# ---------------- Nowy Sącz: MPK Nowy Sącz with the neighbouring gminas it serves ----------------
# MPK publishes no GTFS; its website's timetable service gives every line with its trips (start time, the days it runs,
# the running time from stop to stop, in seconds) and the stops with their positions. There are no route shapes: the streets
# between stops are found on the OpenStreetMap road network (drogi.py).
NS_API = 'https://www.mpk.nowysacz.pl/wp-json/mpk/v1/timetable'
def ns_get(path):
    err = None
    for i in range(4):
        try:
            req = urllib.request.Request(NS_API + path, headers={'User-Agent': 'rozklady-trojmiasto/1.0'})
            with urllib.request.urlopen(req, timeout=120) as r: return json.load(r)
        except Exception as e: err = e; time.sleep(5 * (i + 1))
    raise err
try: NSA = ns_get('/active')
except Exception as e: NSA = None; padl('MPK Nowy Sącz', lambda r: r['op'] == 'MPK Nowy Sącz', e)
if NSA:
    try:   # (linia, której nie udało się pobrać, nie może zatrzymać całego budowania – linie MPK zostają wtedy z poprzednich danych)
        with concurrent.futures.ThreadPoolExecutor(4) as ex:
            ns_lines = list(ex.map(lambda L: (L, ns_get('/line/%d' % L['id'])), NSA['lines']))
        if sum(len(v.get('runs', [])) for _, D in ns_lines for v in D.get('variants', [])) < 100: raise ValueError('rozkład bez kursów')
    except Exception as e: NSA = None; padl('MPK Nowy Sącz', lambda r: r['op'] == 'MPK Nowy Sącz', e)
if NSA:
    hol = pl_holidays(TODAY.year) | pl_holidays(TODAY.year + 1)
    WDK = ['is_monday', 'is_tuesday', 'is_wednesday', 'is_thursday', 'is_friday', 'is_saturday', 'is_sunday']
    # "Bulwar Narwiku - Dw. MPK st. 2": the stand is the pole; "Nawojowska-Graniczna" written as "Nawojowska - Graniczna"
    nsname = lambda n: re.sub(r'\s*-$', '', re.sub(r'\s+st\.\s*\d+$', '', re.sub(r'\s*-\s*', ' - ', ' '.join(n.split()))))
    groups = collections.defaultdict(list); meta = {}; ns_kind = {}
    # zapowiedziane zmiany, których serwis przewoźnika jeszcze nie ma (reczne/ns_zmiany.json)
    ns_end, ns_est = ns_dni.zmiany(json.load(open(os.path.join(HERE, 'reczne', 'ns_zmiany.json'), encoding='utf-8')), {L['name'] for L, _ in ns_lines}, uwaga)
    for L, D in ns_lines:
        rk = 'ns' + re.sub(r'\W', '', L['name']); ns_kind[rk] = L.get('type')
        _reg, _uw = ns_dni.dopiski(D, szkola=lambda dd: dd not in hol and dtype(dd) == 'w' and not sch_off(dd))   # („Kursuje tylko w Piątek”, „Nie kursuje w dniu 24.12”, „W okresie … z pominięciem przystanków …”)
        for u in _uw: uwaga('MPK Nowy Sącz', 'linia %s: %s' % (L['name'], u))
        for v in D.get('variants', []):
            for run in v.get('runs', []):
                rows = []; cum = 0
                for x in run.get('stops', []):
                    if 'stop_order' not in x: continue   # the first entry repeats the first stop with the start time
                    cum += x.get('stop_time') or 0   # seconds from the previous stop
                    sid = 'ns' + x['number']   # five digits: the stop and, last, its pole
                    if sid not in STOPS:
                        STOPS[sid] = [nsname(x['name']), '0' + x['number'][-1], round(float(x['latitude']), 5), round(float(x['longitude']), 5), 'ns']
                    rows.append((sid, run['start_time'] + round(cum / 60), '0', '0'))
                # („granica Nowy Sącz – Stary Sącz” – granica stref biletowych, w rozkładzie MPK zawsze dwa wpisy (04 i 05) w tym samym punkcie i o tej samej minucie: jeden wiersz)
                rows = [y for x, y in zip([None] + rows, rows) if not (x and y[1] == x[1] and STOPS[y[0]][0].startswith('granica ') and STOPS[x[0]][0] == STOPS[y[0]][0])]
                if len(rows) < 2 or len({x[0] for x in rows}) < 2: continue   # (kurs z jednym przystankiem – w pliku Bratysławy postój na pętli linii okrężnej zapisany jako kurs „Jesenského – Jesenského”: drugi, nieistniejący kierunek)
                d = '0' if run.get('direction') == 1 else '1'
                def ns_day(dd):   # przystanki kursu w dniu dd (None – nie jeździ): święta i Wigilia – niedziela, Sylwester – dzień powszedni, do tego dopiski kursu
                    if dd >= ns_end.get(L['name'], '9'): return None   # (linia zlikwidowana)
                    if not run.get(WDK[6 if dd in hol else datetime.date(int(dd[:4]), int(dd[4:6]), int(dd[6:])).weekday()]): return None
                    r_ = ns_dni.zastosuj(_reg.get(run['id']), dd, rows, lambda s: STOPS[s][0]); return r_ if r_ and len({x[0] for x in r_}) >= 2 else None
                for k, dd in [*DAYS.items(), *(('C' + S_, S_) for S_ in ((TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS))), *(('D' + S_, S_) for S_ in SPEC_WIN)]:
                    r_ = ns_day(dd)
                    if r_: groups[rk].append((k, 0, d, r_))
        if L['name'] in ns_est:   # (nowych godzin jeszcze nie ma: od tego dnia rozkład przewidywany)
            _od = ns_est[L['name']]; _w = [(TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS)]
            LINE_END[rk] = ((datetime.datetime.strptime(_od, '%Y%m%d') - datetime.timedelta(days=1)).strftime('%Y%m%d'), WEEKS[-1]['to'], {d for d in _w if d >= _od})
        meta[rk] = {'id': rk, 'n': L['name'], 't': 'night' if L.get('type') == 2 else 'bus', 'op': 'MPK Nowy Sącz', 'dates': {**DAYS, **{'D' + d: d for d in SPEC_WIN}, '!c': {'C' + d: [d] for d in ((TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(WINDOW_DAYS))}}}
    street_shapes(groups, 'Nowy Sącz')   # (osobna kopia tego samego wyznaczania tras usunięta – poprawki działają też tutaj)
    n0 = len(ROUTES_OUT); build_routes(groups, meta)
    for r in ROUTES_OUT[n0:]: r['g'] = {0: 'p', 1: 'm', 2: 'n'}.get(ns_kind.get(r['id']), 'p')   # suburban, city, night (sections of the board)
    print('MPK Nowy Sącz (rozkład %s – %s):' % (NSA.get('valid_from'), NSA.get('valid_to')), len(ROUTES_OUT) - n0, 'linii')


# ---------------- Poznań, Kraków, Warszawa: city GTFS feeds ----------------
# Each city is an area of its own (poz, krk, waw). Poles: the stop code's last digits (Poznań, Warszawa) or the pole given
# in the feed (Kraków). Line kinds: trams, buses, night lines (Poznań 2xx, Kraków 6xx, Warszawa N…), replacement lines,
# metro and urban rail (Warszawa: M1, M2, SKM) as trains. The route files of these areas are packed several to a file
# (data/rp/), and their network map has a file of its own (data/map_<area>.json), so that the page loads only what it shows.
NEW_AREAS = {
    'poz': {'op': 'ZTM Poznań', 'feeds': [('poz', 'P')], 'rk': 'pz'},
    'krk': {'op': 'ZTP Kraków', 'feeds': [('krkA', 'KA'), ('krkT', 'KT')], 'rk': 'kr'},
    'waw': {'op': 'ZTM Warszawa', 'feeds': [('waw', 'W')], 'rk': 'wa'},
    'wej': {'op': 'MZK Wejherowo', 'feeds': [('wej', 'J')], 'rk': 'wj'},
    'ldz': {'op': 'MPK Łódź', 'feeds': [('ldz', 'L')], 'rk': 'ld'},
    'fl': {'op': 'Aktiv Bus Flensburg', 'feeds': [('fl', 'F')], 'rk': 'fl'},
    'prg': {'op': 'PID Praha', 'feeds': [('prg', 'G')], 'rk': 'pg'},
    'ber': {'op': 'VBB Berlin', 'feeds': [('ber', 'B')], 'rk': 'be'},
    'ham': {'op': 'hvv Hamburg', 'feeds': [('ham', 'H')], 'rk': 'hh'},
    'wro': {'op': 'MPK Wrocław', 'feeds': [('wro', 'R')], 'rk': 'wr'},
    'lub': {'op': 'ZTM Lublin', 'feeds': [('lub', 'U')], 'rk': 'lu'},
    'bts': {'op': 'DPB Bratislava', 'feeds': [('bts', 'X')], 'rk': 'ba'},
    'gzm': {'op': 'ZTM GZM', 'feeds': [('gzm', 'Z')], 'rk': 'gz'},
    'ams': {'op': 'GVB Amsterdam', 'feeds': [('ams', 'A')], 'rk': 'am'},
    'haa': {'op': 'HTM Den Haag', 'feeds': [('haa', 'D')], 'rk': 'dh'},
    'osl': {'op': 'Ruter Oslo', 'feeds': [('osl', 'O')], 'rk': 'os'},
    'brg': {'op': 'Skyss Bergen', 'feeds': [('brg', 'BG')], 'rk': 'bg'},
    'brn': {'op': 'DPMB Brno', 'feeds': [('brn', 'N')], 'rk': 'bn'},
    'ost': {'op': 'DPO Ostrava', 'feeds': [('ost', 'V')], 'rk': 'ov'},
    'ffo': {'op': 'SVF Frankfurt (Oder)', 'feeds': [('ffo', 'FO')], 'rk': 'fo'},
    'muc': {'op': 'MVG München', 'feeds': [('muc', 'MU')], 'rk': 'mu'},
    'kol': {'op': 'KVB Köln', 'feeds': [('kol', 'KL')], 'rk': 'kl'},
    'kie': {'op': 'KVG Kiel', 'feeds': [('kie', 'KI')], 'rk': 'ki'},
    'ffm': {'op': 'traffiQ Frankfurt', 'feeds': [('ffm', 'FM')], 'rk': 'fm'},
}
if os.path.exists(os.path.join(SCR, 'hamS', 'trips.txt')): NEW_AREAS['ham']['feeds'].append(('hamS', 'HS'))   # (S-Bahn Hamburg z gtfs.de – osobny plik)
def wej_name(n):
    """MZK Wejherowo writes the pole and the on-request mark into the name ("Bolszewo Słowackiego 01", "… n/ż")"""
    n = re.sub(r'\s+n/ż$', '', n.strip()); m = re.match(r'^(.*?)\s+(\d{2})$', n)
    return (m.group(1), m.group(2)) if m else (n, '')
def fl_name(n):
    """Aktiv Bus Flensburg writes the platform and the way into the name ("Angelburger Str. B1 > Südermarkt 3,7", "Bahnhof Richtung ZOB")"""
    n = re.sub(r'\s*-?>.*$', '', n.strip()); n = re.sub(r'\s+Richtung\s.*$', '', n); n = re.sub(r'\s+Ring [AB]\b.*$', '', n)
    n = re.sub(r'^Flensburg(?:\s*[,\-–]\s*|\s+)(?=\S)', '', n)   # the city's own name in front of its stops ("Flensburg, ZOB", "Flensburg-Weiche Gartenstadt")
    m = re.match(r'^(.*?)\s+B(\d)$', n)
    return (m.group(1).strip(), 'B' + m.group(2)) if m else (n.strip(), '')   # Flensburg's platforms are B1, B2…
def zb_name(s):
    m = re.match(r'^(.*\S)\s+(\d{2}|\d{5}|\d{8})$', re.sub(r'\s+', ' ', s).strip())
    return (m.group(1), m.group(2)) if m else (re.sub(r'\s+', ' ', s).strip(), '')
# stops on request marked only in their names (Łódź: "Augustów-Wujaka NŻ"): the mark taken off the name, the stop marked on
# request instead (the timetables' hand)
NZ_RE = re.compile(r'\s*\bNŻ\s*$|(?<=\.)NŻ\s*$')
def city_name(area, r):
    if area == 'ldz': return NZ_RE.sub('', re.sub(r'\s+', ' ', r['stop_name'])).strip()
    if area == 'wej': return wej_name(r['stop_name'])[0]
    if area == 'ber':   # "U Alexanderplatz (Berlin) [Tram]" -> "U Alexanderplatz"
        return re.sub(r'^Berlin,\s*', '', re.sub(r'\s+', ' ', re.sub(r'\s*\[[^\]]*\]', '', re.sub(r'\s*\(Berlin,?\s*\)', '', r['stop_name']))).strip())
    if area == 'fl' and r['stop_id'].startswith('R:'): return re.sub(r'\s+B\d+$', '', re.sub(r'\s+', ' ', re.sub(r'\s*-?>.*$', '', r['stop_name'])).strip())   # (peron „B3” – w polu słupka, nie w nazwie)   # (przystanki linii regionalnych: nazwa z członem „Flensburg”)
    if area == 'fl': return fl_name(r['stop_name'])[0]
    if area in ('lub', 'wro') or (area == 'waw' and WAW_ZB): return zb_name(r['stop_name'])[0]
    if area == 'ffm':   # (gtfs.de: „F Konstablerwache”, „Frankfurt, Hugo-Eckener-Ring Mast 02” – bez skrótu miasta i bez słupka)
        n_ = re.sub(r'\s+', ' ', r['stop_name']).strip(); n_ = re.sub(r'\s+(?:Mast|Bussteig|Bstg\.?|Gleis|Steig)\s+\w{1,3}$', '', n_)
        return re.sub(r'^(?:F|Ffm\.?|Frankfurt(?: \(Main\)| a\.M\.)?,?)\s+', '', n_).strip()
    if area == 'ffo': return re.sub(r'^Frankfurt \(Oder\),\s*', '', re.sub(r'\s+', ' ', r['stop_name'])).strip()   # („Frankfurt (Oder), Meurerstr.” -> „Meurerstr.”)
    if area == 'ham':   # (gtfs.de: „Hamburg, Wiesenhof” -> „Wiesenhof”, S-Bahn: „Hamburg-Altona(S)” -> „Altona”, „Hamburg Hbf (S-Bahn)” -> „Hauptbahnhof”)
        n_ = re.sub(r'\s*\(S(-Bahn)?\)$', '', re.sub(r'^Hamburg(,\s*|-|\s+)(?=[A-ZÄÖÜ])', '', re.sub(r'\s+', ' ', r['stop_name']).strip()))
        return 'Hauptbahnhof' if n_ == 'Hbf' else re.sub(r'(?<=\S)\(', ' (', n_)
    if area in ('kol', 'kie'): return re.sub(r'^(Köln|Kiel)[ ,]\s*', '', re.sub(r'\s+', ' ', r['stop_name'])).strip()   # („Köln Heumarkt” -> „Heumarkt”; inne miejscowości zostają)
    if area == 'muc':   # (MVV: peron dopisany do nazwy – „Karlsplatz (Stachus) Tram Gleis 4” -> „Karlsplatz (Stachus)”)
        n_ = re.sub(r'\s+', ' ', r['stop_name']).strip(); pc = (r.get('platform_code') or '').strip()
        if pc and n_.endswith(' ' + pc): n_ = n_[:-len(pc) - 1].strip()
        return re.sub(r'^München,\s*', '', n_)
    if area in ('ams', 'haa'): return re.sub(r'^(Amsterdam|Den Haag|\'s-Gravenhage),\s*', '', re.sub(r'\s+', ' ', r['stop_name'])).strip()   # („Amsterdam, Dam” -> „Dam”)
    if area == 'ost': return re.sub(r',(?=\S)', ', ', re.sub(r'^Ostrava,\s*', '', re.sub(r'\s+', ' ', r['stop_name']))).strip()   # (CIS JŘ: „Ostrava,Poruba,Opavská” -> „Poruba, Opavská”)
    return re.sub(r'\s+', ' ', r['stop_name']).strip()   # ("Kaliskiego  - Akademicka": one space)
def city_pole(area, r):
    if area == 'wej': return wej_name(r['stop_name'])[1]
    # (only the markings the source gives, never numbers made up here)
    if area == 'fl' and r['stop_id'].startswith('R:'): m_ = re.search(r'\s(B\d+)\s*(?:-?>.*)?$', r['stop_name']); return m_.group(1) if m_ else ''
    if area == 'fl': return fl_name(r['stop_name'])[1]   # Flensburg: B1, B2… where the stop's name has it
    if area == 'ldz': return (r.get('stop_code') or '').strip()   # Łódź: the stop's own four-digit number (0081)
    if area == 'poz': return (r.get('stop_code') or '').strip()   # Poznań: the stop's whole code (RKAP71), as on its poles
    if area in ('lub', 'wro') or (area == 'waw' and WAW_ZB): return zb_name(r['stop_name'])[1]   # zbiorkom.live: the pole's number ends the name ("Zbożowa 02", "ZOO 24404")
    if area in ('wro', 'bts'):   # (only the platform the feed gives: Bratislava A, B…)
        v = (r.get('platform_code') or '').strip()
        return v if re.fullmatch(r'[0-9A-Za-z]{1,3}', v) else ''
    if area == 'prg': return (r.get('platform_code') or '').strip()   # Praha: A, B, C… (rail: the platform)
    if area in ('ams', 'haa', 'osl', 'brg', 'brn', 'ost'):   # (tylko oznaczenie peronu podane w pliku)
        v = (r.get('platform_code') or '').strip()
        return v if re.fullmatch(r'[0-9A-Za-z]{1,3}', v) else ''
    if area == 'ffm':
        m_ = re.search(r'\s(?:Mast|Bussteig|Bstg\.?|Gleis|Steig)\s+(\w{1,3})$', r['stop_name'].strip()); return m_.group(1) if m_ else ''
    if area in ('ffo', 'muc', 'kol', 'kie'):   # (peron z pliku: „Tram Gleis 4” -> 4, „Bstg. 2” -> 2; inaczej brak)
        v = re.sub(r'^.*?(?:Gleis|Bstg\.?|Steig|Pos\.)\s*', '', (r.get('platform_code') or '').strip())
        return v if re.fullmatch(r'[0-9A-Za-z]{1,3}', v or '') else ''
    if area in ('ber', 'ham'):   # the platform as given ("Pos. 5" -> 5, "2", "A"), else the stop's own number; else none
        v = re.sub(r'^(Pos\.|Gleis|Steig)\s*', '', (r.get('platform_code') or '').strip())
        if not re.fullmatch(r'[0-9A-Za-z]{1,3}', v): v = (r.get('stop_code') or '').strip() if area == 'ber' else ''
        return v if re.fullmatch(r'[0-9A-Za-z]{1,3}', v or '') else ''   # (never a number made up here)
    if area == 'krk':
        for v in (r.get('stop_desc'), r.get('platform_code'), (r.get('stop_code') or '').split('-')[-1]):
            if v and re.fullmatch(r'\d{1,2}', v.strip()): return '%02d' % int(v)
        return ''
    m = re.search(r'(\d{2})$', r.get('stop_code') or '')
    return m.group(1) if m else ''
def city_kind(area, short, rtype):
    if area == 'muc' and re.fullmatch(r'S\d+', short): return 'rail'   # (S-Bahn – w pliku MVV jako typ 0; na początku, bo ogólna reguła typu 0 dawała tramwaj)
    if area == 'kol' and rtype in ('1', '400', '401', '402'): return 'tram'   # (Kolonia nie ma metra: gtfs.de zapisuje część kursów Stadtbahn 16 i 18 jako metro; na początku – jak wyżej)
    if area == 'prg' and rtype == '0' and re.fullmatch(r'9\d', short): return 'night'   # Prague night trams 91–99
    if area == 'ost' and rtype in ('11', '800'): return 'trol'   # Ostrava: trolejbusy 101–113 (typ trolejbusu w danych)
    if area == 'ost' and rtype == '704':   # Ostrava (CIS JŘ: wszystkie linie jako autobusowe): tramwaje 1–20, trolejbusy 101–199
        if re.fullmatch(r'\d+', short) and 1 <= int(short) <= 20: return 'tram'
        if re.fullmatch(r'1\d\d', short): return 'trol'
        return 'bus'
    if area == 'brg':   # (Bybanen 1, 2 – tramwaj; autobusy miejskie)
        return 'tram' if rtype in ('900', '901', '902') else 'bus'
    if area == 'osl':
        if rtype in ('902', '900'): return 'tram'
        if rtype == '401': return 'rail'
        if short.endswith('N') or rtype == '705': return 'night'
        return 'bus'
    if area in ('ams', 'haa'):
        if rtype == '1': return 'rail'
        if rtype == '0': return 'tram'
        if short.startswith('N') or re.fullmatch(r'2[89]\d', short): return 'night'
        return 'bus'
    if area == 'brn':
        if rtype == '0': return 'tram'
        if rtype in ('800', '11'): return 'trol'
        if short.startswith('N'): return 'night'
        if re.fullmatch(r'[Xx]\d+', short): return 'repl'   # (X – zastępcze; E – pospieszne: zwykłe autobusy, osobna sekcja na stronie)
        return 'bus'
    if rtype in ('1', '2', '7', '100', '109', '400', '401', '402'): return 'rail'
    if area == 'poz' and re.fullmatch(r'2\d\d', short): return 'night'   # night lines, trams among them
    if area == 'krk' and re.fullmatch(r'6\d\d', short): return 'night'
    if area == 'krk' and rtype in ('0', '900') and re.fullmatch(r'6\d', short): return 'night'   # night trams 62, 64, 69
    if rtype in ('0', '900'): return 'tram' if not short.startswith('N') else 'night'
    if area == 'waw':
        if short.startswith('N'): return 'night'
        if short.startswith('Z'): return 'repl'
    if area == 'poz':
        if re.fullmatch(r'2\d\d', short): return 'night'
        if short.startswith('T'): return 'repl'
    if area == 'krk':
        if re.fullmatch(r'6\d\d', short): return 'night'
        if re.fullmatch(r'7\d\d', short): return 'repl'
    if area in ('ldz', 'fl') and short.startswith('N'): return 'night'
    if area in ('wro', 'lub', 'bts'):
        if re.fullmatch(r'N\d+', short) or (area == 'wro' and re.fullmatch(r'2[45]\d|206', short)): return 'night'   # Wrocław's night buses 206, 24x, 25x; night trolleybuses (N44…) among the night lines
        if rtype in ('11', '800'): return 'trol'   # Lublin's and Bratislava's trolleybuses
        if area == 'bts' and re.fullmatch(r'X\d+', short): return 'repl'   # Bratislava: replacement lines X…
    if area == 'prg':
        if rtype == '11': return 'trol'
        if re.fullmatch(r'9\d\d', short): return 'night'
        if short.startswith('X'): return 'repl'
    if area == 'ldz' and re.match(r'Z|R\d', short): return 'repl'
    if area == 'gzm':   # ZTM GZM (oznaczenia linii wg metropoliaztm.pl): trolejbusy Tychów A–H, nocne …N, komunikacja zastępcza Z-…, T-…
        if rtype == '11': return 'trol'
        if re.fullmatch(r'\d+N|[A-Z]\d*N', short): return 'night'
        if re.match(r'Z-?\d|T-\d', short): return 'repl'
    if area in ('ffo', 'muc', 'kol', 'kie', 'ffm'):   # (U-Bahn – kolej z sekcją metra, tramwaje i Stadtbahn Kolonii, promy Kilonii – sekcja promów)
        if rtype in ('1', '400', '401', '402'): return 'rail'
        if rtype in ('0', '900'): return 'night' if short.startswith('N') else 'tram'
        if rtype in ('4', '1000', '1200'): return 'bus'
        if short.startswith('N'): return 'night'
        if re.search(r'SEV|EV\d|ERSATZ', short): return 'repl'
        return 'bus'
    if area in ('ber', 'ham'):
        if rtype in ('1000', '1200', '4'): return 'bus'   # ferries (their section: cat)
        if short.startswith('N') or (area == 'ham' and re.fullmatch(r'6\d\d', short)): return 'night'   # Hamburg's night buses 6xx
        if re.search(r'SEV|ERSATZ', short) or short in DE_RAIL_NAMES.get(area, ()) or re.match(r'[SU]\d', short): return 'repl'   # replacement buses (for S1, S46A, tram M10…)
    return 'bus'
DE_RAIL_NAMES = {}   # Berlin, Hamburg: the names of the trains and trams, which their replacement buses bear too
NEW_ROUTE_IDS = collections.defaultdict(list)
for _a, _ids in EXTRA_RAIL.items(): NEW_ROUTE_IDS[_a].extend(_ids)   # the added trains belong to their area's files (map, schema)
prg_dalej = lambda rt: not (rt['route_type'] == '2' and re.fullmatch(r'S\d+', rt['route_short_name'].strip())) and (rt.get('is_regional') == '1' or rt['route_type'] == '2' or bool(re.match(r'(MHD|BB\d|IKEA)', rt['route_short_name'].strip())))
PRG_DUP = {}   # Praga: dwie różne linie o tym samym numerze (S2 Praha – Kolín i S2 Tábor – Č. Budějovice) – druga ma własne id
PRG_REG = set()   # linie podmiejskie Pragi (id) – sekcja „Linie regionalne”
def prg_linie(P, pre, routes):
    """Praga: linie podmiejskie, regionalne i pociągi zatrzymujące się w Pradze (przystanek z zone_region_type 1). Ich przystanki poza Pragą, z których nie
    korzystają linie miejskie ani Esko, mają obszar „prgx” (jak krkx) – mapa miasta nie obejmuje pół Czech"""
    tr = {r['trip_id']: r['route_id'] for r in rd(P + '/trips.txt')}; w = {r['stop_id'] for r in rd(P + '/stops.txt') if r.get('zone_region_type') == '1'}
    dal = {k for k, rt in routes.items() if prg_dalej(rt)}; st = collections.defaultdict(set); miej = set(); miejw = set()
    for x in rd(P + '/stop_times.txt'):
        k = tr.get(x['trip_id'])
        if k in dal: st[k].add(x['stop_id'])
        elif k:
            miej.add(x['stop_id'])
            if x['stop_id'] in w: miejw.add(k)
    ok = {k for k, v in st.items() if v & w}; tr_w = ok | miejw
    for s in set().union(*(st[k] for k in ok)) - miej - w:
        if pre + s in STOPS: STOPS[pre + s][4] = 'prgx'
    PRG_DUP.clear(); wid = {}
    for k in sorted((k for k in set(tr.values()) if k in routes and (k in ok or k not in dal)), key=lambda k: (k not in tr_w, k)):
        n = re.sub(r'\W', '', routes[k]['route_short_name'].strip())
        if n in wid: PRG_DUP[k] = 'z' + re.sub(r'\W', '', k)
        wid.setdefault(n, k)
    PRG_REG.update('pg' + re.sub(r'\W', '', routes[k]['route_short_name'].strip()) for k in ok if routes[k].get('is_regional') == '1' and routes[k]['route_type'] == '3')
    print('Praga: linie podmiejskie i pociągi zatrzymujące się w mieście: %d, pominięte linie spoza Pragi: %d' % (len(ok), len(dal - ok)))
    return ok
FL_REG = {}   # Flensburg: linie regionalne (id -> przewoźnik)
for area, A in NEW_AREAS.items():
    try:
        if area in ('ber', 'ham'):
            DE_RAIL_NAMES[area] = {r['route_short_name'].strip() for r in rd(SCR + '/' + area + '/routes.txt') if r['route_type'] not in ('3', '700', '702', '704', '715')}
        rot, tmeta, rmeta = {}, {}, {}
        NODIR = set()
        for fd, pre in A['feeds']:
            P = SCR + '/' + fd
            for r in rd(P + '/stops.txt'):
                if (r.get('location_type') or '0') not in ('0', ''): continue
                if abs(float(r['stop_lat'] or 0)) < 1 or abs(float(r['stop_lon'] or 0)) < .1: continue   # (przystanek bez położenia – CIS JŘ: 0,0 – pominięty)
                STOPS[pre + r['stop_id']] = [city_name(area, r), city_pole(area, r), round(float(r['stop_lat']), 5), round(float(r['stop_lon']), 5), area]
                if area == 'ldz' and NZ_RE.search(r['stop_name']): REQ_NAMED.add(pre + r['stop_id'])
            routes = {r['route_id']: r for r in rd(P + '/routes.txt')}
            if area == 'prg': PRG_W = prg_linie(P, pre, routes)
            for r in rd(P + '/trips.txt'):
                rt = routes.get(r['route_id'])
                if not rt: continue
                short = rt['route_short_name'].strip()
                if area == 'fl': short = short.replace(' ', '')   # Flensburg: 8A, not 8 A
                if area == 'ost' and re.fullmatch(r'915\d{3}', short): short = str(int(short[3:]))   # (CIS JŘ: licencja 915001 = linia 1)
                if area == 'ost' and rt['route_type'] == '704' and re.fullmatch(r'\d+', short) and int(short) <= 20 and (rt.get('route_long_name') or '').startswith('Ostrava - '): rt = dict(rt, route_type='3')   # (autobus podmiejski o numerze tramwaju)
                if area == 'poz' and short == 'PKS': continue   # Poznań: PKS Poznań's regional line (no ZTM fares), not shown
                if area == 'ldz' and 'PRZEWÓZ PRACOWNIKÓW' in (r.get('trip_headsign') or '').upper(): continue   # (Łódź: przejazdy służbowe P1, P2, P4, P7, oP6 – kierunek w pliku; R11, R16… mają zwykłe kierunki i wsiadanie)
                if area == 'prg' and prg_dalej(rt) and r['route_id'] not in PRG_W: continue   # (Praga: linie podmiejskie i pociągi, które stają w Pradze; nie – miejskie Benešova, Kolina i linie regionu bez Pragi)
                rk = A['rk'] + re.sub(r'\W', '', short)
                if area == 'fl' and (rt.get('route_desc') or '').startswith('REG|'): rk = 'flr' + re.sub(r'\W', '', short); FL_REG[rk] = rt['route_desc'][4:] or 'Regional'   # (linie regionalne: osobne id i przewoźnik)
                if area == 'ldz' and short.endswith('.'): rk += 'z'   # (autobus „6.” osobno od tramwaju 6)
                if area == 'prg': rk += PRG_DUP.get(r['route_id'], '')
                if area == 'gzm' and re.match(r'T-\d', short): rk = A['rk'] + 'Tz' + re.sub(r'\W', '', short[1:])   # (autobus za tramwaj T-13 osobno od tramwaju T13)
                if area in ('wro', 'lub', 'bts'): rk = A['rk'] + re.sub(r'[^0-9A-Za-z]', lambda m: '_%x' % ord(m.group()), short)   # (Šk, Biała: plain file names)
                if area == 'ham': short = re.sub(r'\s*\(Shuttle\)$', '', short)   # (Hamburg: "386(Shuttle)" shown as 386; its id kept)
                if area in ('ber', 'ham') and rt['route_type'] in ('3', '700', '702') and short in DE_RAIL_NAMES[area]: rk += 'E'   # (bus S1 apart from train S1)
                tid = pre + ':' + r['trip_id']
                rot[tid] = (rk, pre + ':' + r['service_id']); tmeta[tid] = (r.get('direction_id') or '0',)
                if not (r.get('direction_id') or '').strip(): NODIR.add(rk)   # (no direction in the feed: worked out from the stops below)
                rmeta.setdefault(rk, (short, rt['route_type']))
                if r.get('shape_id'): TSHAPE[tid] = pre + 's' + r['shape_id']
        # the calendars of all feeds of the city, with their service ids prefixed like the trips
        svc = collections.defaultdict(set)
        for fd, pre in A['feeds']:
            P = SCR + '/' + fd
            if os.path.exists(P + '/calendar.txt'):
                for r in rd(P + '/calendar.txt'):
                    d0 = datetime.datetime.strptime(r['start_date'], '%Y%m%d').date(); d1 = datetime.datetime.strptime(r['end_date'], '%Y%m%d').date()
                    wdn = ['monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday']; x = d0
                    while x <= d1:
                        if r[wdn[x.weekday()]] == '1': svc[pre + ':' + r['service_id']].add(x.strftime('%Y%m%d'))
                        x += datetime.timedelta(days=1)
            if os.path.exists(P + '/calendar_dates.txt'):
                for r in rd(P + '/calendar_dates.txt'):
                    k = pre + ':' + r['service_id']
                    if r['exception_type'] == '1': svc[k].add(r['date'])
                    else: svc[k].discard(r['date'])
        by = collections.defaultdict(list)
        for fd, pre in A['feeds']:   # (każdy plik ma własny koniec – Kraków: tramwaje i autobusy osobno)
            by.update(map_days(svc, {t: v for t, v in rot.items() if t.startswith(pre + ':')}, foreign=area in FOREIGN, label=A['op'] + ' ' + fd))
        chosen, dates = choose(by, A['op'], fri=area == 'waw', foreign=area in FOREIGN)
        st = collections.defaultdict(list)
        for fd, pre in A['feeds']:
            P = SCR + '/' + fd
            with open(P + '/stop_times.txt', encoding='utf-8-sig') as fh:
                rdr = csv.reader(fh); hdr = next(rdr); ix = {h: i for i, h in enumerate(hdr)}
                it, iseq, isid, idep = ix['trip_id'], ix['stop_sequence'], ix['stop_id'], ix['departure_time']
                ipu, ido = ix.get('pickup_type'), ix.get('drop_off_type')
                for row in rdr:
                    tid = pre + ':' + row[it]
                    if tid not in chosen: continue
                    st[tid].append((int(row[iseq]), pre + row[isid], tmin(row[idep]), (row[ipu] if ipu is not None else '') or '0', (row[ido] if ido is not None else '') or '0'))
        groups = collections.defaultdict(list); meta_of = {}
        # trips given by frequency (frequencies.txt, e.g. the Warsaw metro): one trip for every headway of each period
        freq = collections.defaultdict(list)
        for fd, pre in A['feeds']:
            fp = SCR + '/' + fd + '/frequencies.txt'
            if os.path.exists(fp):
                for r in rd(fp): freq[pre + ':' + r['trip_id']].append((tmin(r['start_time']), tmin(r['end_time']), int(r['headway_secs']) / 60))
        for tid, rows in st.items():
            rows.sort(); rows = godziny([(x[1], x[2], x[3], x[4]) for x in rows if not (x[3] == '1' and x[4] == '1') and x[1] in STOPS])
            if len(rows) < 2 or len({x[0] for x in rows}) < 2: continue   # (kurs z jednym przystankiem – w pliku Bratysławy postój na pętli linii okrężnej zapisany jako kurs „Jesenského – Jesenského”: drugi, nieistniejący kierunek)
            runs = [rows]
            if tid in freq:
                runs = []; t0 = rows[0][1]
                for a0, b0, hw in sorted(freq[tid]):
                    if hw <= 0: continue   # (odstęp 0 s w frequencies.txt – pętla bez końca; podejrzana przyczyna zawieszenia budowania 16.12)
                    t = float(a0)
                    while t < b0 - 1e-6:
                        sh = round(t) - t0; runs.append([(x[0], x[1] + sh, x[2], x[3]) for x in rows]); t += hw
            for rk, k in chosen[tid]:
                for rr in runs: groups[rk].append((k, False, tmeta[tid][0], rr))
                if tid in TSHAPE: SHAPE_OF.setdefault((rk, tuple(x[0] for x in rows)), TSHAPE[tid])
        del st
        # runs to or from a depot (Łódź: "Nowe Sady-zajezdnia", "zajezdnia Chocianowice"…): a run that begins or ends at a stop named
        # after a depot which is not one of the line's usual terminals – the page can hide those runs ("Ukryj trasy kursów z/do zajezdni")
        DEPOT_NM = re.compile(r'zajezdni|(?<!\w)baza(?!\w)|Betriebshof|vozovn|vozovň|(?<!\w)depo(?!\w)', re.I)
        for rk, G in groups.items():
            ends = collections.Counter()
            for e in G: ends[e[3][0][0]] += 1; ends[e[3][-1][0]] += 1
            top = {sid for sid, c in ends.items() if c >= max(2, .25 * len(G))}
            for i, (k, dep, dd_, rr) in enumerate(G):
                if dep: continue
                f0, f1 = rr[0][0], rr[-1][0]
                if any(DEPOT_NM.search(STOPS.get(x, [''])[0]) and x not in top for x in (f0, f1)): G[i] = (k, True, dd_, rr)
        # feeds without direction_id (Flensburg from gtfs.de): each trip oriented against the line's most common pattern, as for ZKM –
        # otherwise every trip falls into one direction and the line looks one-way with half of its timetable
        for rk in groups:
            if rk in NODIR: groups[rk] = fix_dirs(groups[rk])
        # Warszawa: plik ZTM z zbiorkom.live zawiera też pociągi Kolei Mazowieckich (R1, RE7, RL…) – są już w kolei z osobnego pliku KM,
        # tu wypadały jako autobusy; ZTM nie ma linii autobusowych o takich oznaczeniach
        if area == 'waw':
            for rk in [k for k in groups if re.fullmatch(r'R\d+|RE\d+|RL', rmeta[k][0])]: del groups[rk]
        for rk in groups:
            short, rtype = rmeta[rk]
            meta_of[rk] = {'id': rk, 'n': short, 't': city_kind(area, short, rtype), 'op': FL_REG.get(rk, A['op']), 'dates': dates[rk]}
            # (Bratysława: linia świąteczna 963 nie ma numeru – w rzeczywistości oznaczona tylko śnieżynką)
            if area == 'bts' and short == '963': meta_of[rk]['n'] = '❄'
        if area == 'fl' and not os.path.exists(SCR + '/fl/shapes.txt'): street_shapes(groups, 'Flensburg')   # only if the feed has no shapes
        if True:   # (w każdym mieście – także bez shapes.txt: wtedy wszystkie kursy po ulicach i torach)
            # (przebiegi z pliku, które są tylko przystankami połączonymi prosto – Bratysława: ~10 punktów na 5 km – nie nadają się do
            #  dopasowania do dróg (wychodziły zygzaki przez łąki i rzekę): takie kursy po ulicach i torach od przystanku do przystanku,
            #  jak w miastach bez przebiegów; bez metra, kolei, promów i kolejek, które jeżdżą poza drogami)
            try:
                import dopasuj
                _off = {rk for rk, m in meta_of.items() if m.get('t') in ('rail', 'metro', 'ferry', 'cable') or m.get('cat') in ('metro', 'ferry', 'cable')}
                _met = {rk for rk, m in meta_of.items() if m.get('t') == 'metro' or m.get('cat') == 'metro'}   # (metro: tylko brakujące kształty – torami)
                _mine = {key: v for key, v in SHAPE_OF.items() if key[0] in groups and (key[0] not in _off or key[0] in _met) and isinstance(v, str)}
                _need = {v.partition('|')[0] for v in _mine.values()}; _pts = collections.defaultdict(list)
                for _fd, _pre in A['feeds']:   # (kształty z pliku miasta – SHAPES wczytywane są dopiero później)
                    _sp = os.path.join(SCR, _fd, 'shapes.txt')
                    if not os.path.exists(_sp): continue
                    for _r in csv.DictReader(open(_sp, encoding='utf-8-sig')):
                        _k = _pre + 's' + _r['shape_id']
                        if _k in _need: _pts[_k].append((int(_r['shape_pt_sequence']), float(_r['shape_pt_lat']), float(_r['shape_pt_lon'])))
                _co = {k for k, v in _pts.items() if dopasuj.is_coarse([[x[1], x[2]] for x in sorted(v)])}
                # (także kursy z odwołaniem do kształtu, którego w pliku nie ma – plik wycięty z krajowego albo bez shapes.txt:
                #  bez tego zostawały przy prostych odcinkach, bo „mają przebieg”)
                _drop = [key for key, v in _mine.items() if (v.partition('|')[0] in _co and key[0] not in _met) or v.partition('|')[0] not in _pts]
                if _drop:
                    for key in _drop: del SHAPE_OF[key]
                    print('%s: %d przebiegów z pliku to proste odcinki – po ulicach' % (A['op'], len(_drop)))
                street_shapes({rk: tl for rk, tl in groups.items() if rk not in _off}, A['op'], trams={rk for rk, m in meta_of.items() if m['t'] == 'tram'})
            except Exception as e: print('%s: przebiegi po ulicach pominięte (%s)' % (A['op'], e))
        n0 = len(ROUTES_OUT); build_routes(groups, meta_of)
        for r in ROUTES_OUT[n0:]: r['c'] = [area]; NEW_ROUTE_IDS[area].append(r['id'])
        for r in ROUTES_OUT[n0:]:   # night trams (Poznań 2xx, Kraków 62, 64, 69): night lines, drawn round like trams
            if r['t'] == 'night' and r['id'] in rmeta and rmeta[r['id']][1] in ('0', '900'): r['nt'] = True; r['f'] = False
        if area == 'poz':   # Poznań's trams in MPK Poznań's own colours (route_color in the feed), with its text colour
            pc = {}
            for r in rd(SCR + '/poz/routes.txt'):
                if r['route_type'] == '0' and r.get('route_color') and r['route_color'].upper() not in ('FFFFFF', '000000'):
                    pc[r['route_short_name'].strip()] = (r['route_color'], r.get('route_text_color') or 'FFFFFF')
            for r in ROUTES_OUT[n0:]:
                if r['t'] == 'tram' and r['n'] in pc: r['f'] = True; r['k'] = '#' + pc[r['n']][0]; r['kt'] = '#' + pc[r['n']][1]
        # line colours of the operators: MZK Wejherowo (its website), Aktiv Bus Flensburg (its network map), the Prague metro (feed)
        AREA_LINE_COLORS = {
            'wej': {'1': ('#3d86c6', '#fff'), '2': ('#fbd92c', '#222'), '3': ('#e8262f', '#fff'), '4': ('#f39433', '#fff'), '5': ('#7b4f92', '#fff'),
                    '6': ('#b85f25', '#fff'), '7': ('#4b2840', '#fff'), '8': ('#00735e', '#fff'), '9': ('#b9b3d6', '#222'), '10': ('#79c02a', '#fff'),
                    '11': ('#1d3576', '#fff'), '12': ('#8f2743', '#fff'), '13': ('#db3b8a', '#fff'), '16': ('#9a8e83', '#fff'), '17': ('#6f86b6', '#fff'),
                    '18': ('#4fa47c', '#fff'), '19': ('#d8ae5f', '#222'), '701': ('#e4e2dc', '#222')},
            'fl': {'1': ('#00a651', '#fff'), '2': ('#ffcc00', '#222'), '3': ('#a6ce39', '#222'), '4': ('#f4a8c8', '#222'), '5A': ('#ed1c24', '#fff'), '5B': ('#ed1c24', '#fff'),
                   '7': ('#6d8fcb', '#fff'), '8A': ('#485b8c', '#fff'), '8B': ('#485b8c', '#fff'), '10': ('#8dd3f2', '#222'), '11': ('#a5408a', '#fff'),
                   '12': ('#33b89a', '#fff'), '14': ('#f58220', '#fff')},
            'prg': {'A': ('#00a562', '#fff'), 'B': ('#f8b322', '#222'), 'C': ('#cf003d', '#fff')},
            'waw': {'M1': ('#1d58a6', '#fff'), 'M2': ('#e2001a', '#fff')},
            # Hamburg: the U-Bahn and S-Bahn colours (hvv's network map; the feed has them as text colour too)
            'ham': {'U1': ('#006ab3', '#fff'), 'U2': ('#e2001a', '#fff'), 'U3': ('#ffdd00', '#222'), 'U4': ('#0098a1', '#fff'),
                    'S1': ('#1a962b', '#fff'), 'S2': ('#b51143', '#fff'), 'S3': ('#622181', '#fff'), 'S5': ('#0089bb', '#fff'), 'S7': ('#cc7720', '#fff')},
        }.get(area, {})
        if area == 'ber':   # Berlin: the U-Bahn and S-Bahn in their colours, given in the feed
            for r in rd(SCR + '/ber/routes.txt'):
                c = (r.get('route_color') or '').strip()
                if r['route_type'] in ('109', '400') and re.fullmatch(r'[0-9A-Fa-f]{6}', c):
                    AREA_LINE_COLORS.setdefault(r['route_short_name'].strip(), ('#' + c.lower(), '#fff' if (r.get('route_text_color') or 'FFFFFF').upper() == 'FFFFFF' else '#222'))
        if area in ('muc', 'ffm'):   # (kolory z pliku przewoźnika tylko dla metra – U-Bahn; tramwaje i autobusy jak wszędzie: kolor tylko
            # dla linii częstych – wcześniej we Frankfurcie nad Odrą kolor z pliku dostawały wszystkie tramwaje, także rzadkie)
            for r in rd(SCR + '/' + area + '/routes.txt'):
                c = (r.get('route_color') or '').strip()
                sb = area == 'muc' and re.fullmatch(r'S\d+', r['route_short_name'].strip())   # (S-Bahn – także czarna S8 z żółtym napisem)
                if (r['route_type'] in ('1', '400', '401', '402') or sb) and re.fullmatch(r'[0-9A-Fa-f]{6}', c) and (sb or c.upper() not in ('FFFFFF', '000000')):
                    tc = (r.get('route_text_color') or 'FFFFFF').upper()
                    AREA_LINE_COLORS.setdefault(r['route_short_name'].strip(), ('#' + c.lower(), '#222' if tc in ('000000', '222222') else ('#' + tc.lower() if sb and re.fullmatch(r'[0-9A-F]{6}', tc) else '#fff')))
        if area == 'bts': AREA_LINE_COLORS['❄'] = ('#003b6f', '#fff')   # (Bratysława: świąteczna linia tramwajowa – granatowe kółko ze śnieżynką)
        if area == 'bts' and os.path.exists('bts_kolory.json'):   # Bratislava: the line colours as imhd.sk shows them (a table kept with the code), before the feed's
            for k, v in json.load(open('bts_kolory.json', encoding='utf-8')).items(): AREA_LINE_COLORS.setdefault(k, (v[0], v[1]))
        if area == 'bts':   # Bratislava: each line in its own colour, as DPB gives it in the feed; its grey lines (898989) keep the page's grey
            for r in rd(SCR + '/bts/routes.txt'):
                c = (r.get('route_color') or '').strip().upper()
                if re.fullmatch(r'[0-9A-F]{6}', c) and c != '898989':
                    AREA_LINE_COLORS.setdefault(r['route_short_name'].strip(), ('#' + c.lower(), '#fff' if (r.get('route_text_color') or 'FFFFFF').upper() == 'FFFFFF' else '#222'))
        for r in ROUTES_OUT[n0:]:   # Prague: metro and the funicular in sections of their own
            if r['id'] in FL_REG: r['cat'] = 'rail' if r.get('t') == 'rail' else 'reg'   # (pociągi – w kolei, nie w liniach regionalnych)
            if area == 'prg' and r['id'] in rmeta: r['cat'] = {'1': 'metro', '7': 'cable', '4': 'ferry'}.get(rmeta[r['id']][1], r.get('cat'))
            if r['id'] in PRG_REG and r['t'] == 'bus': r['cat'] = 'reg'
            if area == 'waw' and r['id'] in rmeta and rmeta[r['id']][1] == '1': r['cat'] = 'metro'   # Warszawa: the metro (M1, M2) apart from the trains (S)
            if area in ('ber', 'ham') and r['id'] in rmeta: r['cat'] = {'400': 'metro', '402': 'metro', '1000': 'ferry', '1200': 'ferry'}.get(rmeta[r['id']][1], r.get('cat'))   # U-Bahn, ferries
            if area == 'bts': r['f'] = False   # Bratislava: only DPB's own colours (below), its grey lines grey
            if area in ('ams', 'osl', 'muc', 'ffm') and r['id'] in rmeta and rmeta[r['id']][1] in ('1', '401'): r['cat'] = 'metro'   # (metro Amsterdamu i Oslo, U-Bahn Monachium)
            if area == 'kie' and r['id'] in rmeta and rmeta[r['id']][1] in ('4', '1000', '1200'): r['cat'] = 'ferry'   # (promy SFK w Kilonii)
            if area in ('ams', 'osl') and r['id'] in rmeta and rmeta[r['id']][1] in ('4', '1000', '1008'): r['cat'] = 'ferry'
            if area == 'prg': r['f'] = bool(r.get('avg')) and r['avg'] <= 15   # Prague: colour only the lines running every 15 minutes or more often (7–18 h)
        for r in ROUTES_OUT[n0:]:
            if r['n'] in AREA_LINE_COLORS and r['id'] not in FL_REG and (r['t'] == 'rail' or area not in ('ber', 'ham')): r['f'] = True; r['k'], r['kt'] = AREA_LINE_COLORS[r['n']]   # (Berlin, Hamburg: not the replacement bus S1)
        print(A['op'] + ':', len(ROUTES_OUT) - n0, 'linii')
    except Exception as e:
        import traceback; traceback.print_exc(); padl(A['op'], lambda r, a=area, k=A['rk']: r['id'].startswith(k) and a in (r.get('c') or ()), e)

# ---------------- kontrola przed zapisem: kursy każdej linii i daty z plikiem przewoźnika (kontrola.py), brakujące miasta z poprzednich danych (zapas.py) ----------------
_dz = TODAY.strftime('%Y%m%d'); _rf = lambda r: OUT + '/r/' + r['id'] + '.json'
_src = [('ZTM Gdańsk', lambda r: r['op'] == 'ZTM Gdańsk', [('gtfs/x', '')]), ('ZKM Gdynia', lambda r: r['op'] == 'ZKM Gdynia', [('gdy', 'y')]), ('ZDMiKP Bydgoszcz', lambda r: r['op'] == 'ZDMiKP Bydgoszcz', [('byd', 'b')])]
_src += [(A['op'], lambda r, a=a, k=A['rk']: r['id'].startswith(k) and a in (r.get('c') or ()), A['feeds']) for a, A in NEW_AREAS.items()]
# (polska kolej ma id od „k”, ale linie Kolonii, Kilonii i Krakowa też – „kl”, „ki”, „kr” – i mają własną kontrolę wyżej)
_kolej_pl = lambda r: r['t'] == 'rail' and r['id'][0] == 'k' and r['id'] != 'kWKD' and not r['id'].startswith(tuple(A['rk'] for A in NEW_AREAS.values()))
_rail = [('Kolej', _kolej_pl, 'tr', 'kq'), ('WKD', lambda r: r['id'] == 'kWKD', 'wkd', 'w'), ('SKM Warszawa', lambda r: r['id'].startswith('wS'), 'skmw', 'w')]
KONTROLA = kontrola.wszystkie([(n, [(r, _rf(r)) for r in ROUTES_OUT if p(r) and os.path.exists(_rf(r))], [(os.path.join(SCR, f), pre) for f, pre in fd], None) for n, p, fd in _src]
                              + [(n, [(r, _rf(r)) for r in ROUTES_OUT if p(r) and os.path.exists(_rf(r))], [(os.path.join(SCR, f), '')], pre) for n, p, f, pre in _rail], _dz)
for n, p, fd, *_x in _src + _rail:
    W = KONTROLA.get(n) or {}
    if not W: continue
    print('Kontrola –', kontrola.opis(W) if 'linie' in W else '%s: %s' % (n, W.get('blad')))
    if W.get('blad') and n not in FAILED: uwaga(n, 'kontrola nie sprawdziła danych: %s' % W['blad'])
    if not kontrola.udzial(W): continue
    uwaga(n, kontrola.opis(W))
    # (więcej niż 2 % kursów najbliższych 7 dni niezgodnych z plikiem przewoźnika: linie z poprzedniego budowania, jeśli zgadzają się z tym plikiem lepiej)
    if kontrola.udzial(W) > .02 and n not in FAILED:
        st_ = [(r, L) for r, L in PREV.linie(p)]
        q = (kontrola.kolej(n, st_, os.path.join(SCR, fd), *_x, _dz) if isinstance(fd, str) else kontrola.miasto(n, st_, [(os.path.join(SCR, f), pre) for f, pre in fd], _dz)) if st_ else {}
        if q.get('zgodne') and kontrola.udzial(q) < kontrola.udzial(W) / 2: padl(n, p, 'niezgodne z plikiem przewoźnika (%.1f %% kursów, poprzednie dane %.1f %%)' % (100 * kontrola.udzial(W), 100 * kontrola.udzial(q)))
ZAPAS = {}   # (linie z poprzednich danych: numer -> (nazwa paczki obszaru, dane linii))
for kto, (p, e) in FAILED.items():
    L_ = zapas.przenies(PREV, p, {r['id'] for r in ROUTES_OUT if not p(r)}, STOPS, _dz)
    if not L_:
        if any(p(r) for r in PREV.ix['routes']): uwaga(kto, 'poprzednie dane też już nie obowiązują – ' + ('zostaje to, co ułożono' if any(p(r) for r in ROUTES_OUT) else 'linie znikają ze strony'))
        continue
    for r in [r for r in ROUTES_OUT if p(r)]:   # (ułożone częściowo – wycofane)
        ROUTES_OUT.remove(r)
        if os.path.exists(_rf(r)): os.remove(_rf(r))
        for v in NEW_ROUTE_IDS.values():
            if r['id'] in v: v.remove(r['id'])
    for r, L in L_:
        a = next(x['rp'] for x in PREV.ix['routes'] if x['id'] == r['id']).rsplit('_', 1)[0]; ROUTES_OUT.append(r); ZAPAS[r['id']] = (a, L)
        if a in NEW_AREAS: NEW_ROUTE_IDS[a].append(r['id'])
        if r['op'] in PREV.ix.get('opEnd', {}): OPEND[r['op']] = PREV.ix['opEnd'][r['op']]
    uwaga(kto, 'zostają poprzednie dane (%d linii)' % len(L_))
# ostatni dzień danych każdego przewoźnika (z dniami przewidywanymi) – strona nie daje wyboru dnia, którego dane nie obejmują: tablica i Połączenia pokazywały wtedy „brak kursów”
DTEND = {}
for r in ROUTES_OUT:
    L = ZAPAS[r['id']][1] if r['id'] in ZAPAS else json.load(open(_rf(r), encoding='utf-8')) if os.path.exists(_rf(r)) else {}
    if L.get('d0') and L.get('dirs'):
        x = (datetime.datetime.strptime(L['d0'], '%Y%m%d') + datetime.timedelta(days=len(L['dirs'][0]['dt']) - 1)).strftime('%Y%m%d'); DTEND[r['op']] = max(DTEND.get(r['op'], ''), x)
_teraz = collections.defaultdict(dict); _d7 = {(TODAY + datetime.timedelta(days=i)).strftime('%Y%m%d') for i in range(7)}
for r in ROUTES_OUT: _teraz[r['op']][r['id']] = zapas.liczby(ZAPAS[r['id']][1] if r['id'] in ZAPAS else json.load(open(_rf(r), encoding='utf-8')), _d7) if r['id'] in ZAPAS or os.path.exists(_rf(r)) else {}
UBYTKI = zapas.ubytki(PREV, _teraz, _dz)
for u in UBYTKI: print('Porównanie z poprzednimi danymi –', u)
used = {s for f in os.listdir(OUT + '/r') for dd in json.load(open(OUT + '/r/' + f, encoding='utf-8'))['dirs'] for s in zapas.slupki(dd)} | {s for _, L in ZAPAS.values() for dd in L['dirs'] for s in zapas.slupki(dd)}
fi = next(rd(SCR + '/gtfs/x/feed_info.txt'), {})
end = fi.get('feed_end_date') or ''
fmt = lambda d: f'{d[6:8]}.{d[4:6]}.{d[:4]}' if len(d) == 8 else ''
json.dump({'valid': TODAY.strftime('%d.%m.%Y'), 'until': fmt(end), 'generated': datetime.datetime.now().strftime('%d.%m.%Y %H:%M'), 'days': DAYS, 'weeks': WEEKS, 'opEnd': OPEND, 'dtEnd': DTEND,
           'stops': {k: v for k, v in STOPS.items() if k in used}, 'routes': ROUTES_OUT},
          open(OUT + '/index.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
print('Gotowe:', len(ROUTES_OUT), 'linii zapisanych w', OUT)
# NetworkMaker: przystanki z otwartych danych przewoźników (GTFS) dla jego miast – źródło przystanków autobusowych i tramwajowych
# zamiast OSM (stacje kolejowe nadal z OSM). [id, nazwa, numer słupka, szer., dług., rodzaje linii]
try:
    import osm_nm
    os.makedirs(OUT + '/nm', exist_ok=True)
    for key, B in osm_nm.BOX.items():
        s0, w0, n0, e0 = map(float, B.split(','))
        L = [[k, v[0], v[1], v[2], v[3], ''.join(sorted(NM_MODES[k]))] for k, v in STOPS.items() if k in NM_MODES and s0 <= v[2] <= n0 and w0 <= v[3] <= e0]
        if len(L) < 20: continue   # (miasto bez otwartych danych przystanków – np. Krynica: tylko OSM)
        json.dump({'t': int(time.time()), 'bb': B, 'stops': L}, open(OUT + '/nm/zi_%s.json' % key, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        print('NetworkMaker: przystanki z otwartych danych', key, len(L))
except Exception as e:
    print('NetworkMaker: przystanki z otwartych danych – błąd (%s)' % e)

# ---------------- second pass: ZTM-style variant notes ----------------
# "Kurs do: Y", "przez: Z" where Z is the busiest variant-only stop (the origin is not described)
# wording fixed by hand where a stop name needs a declined form: (lines, last stop, stop on the way, note)
NOTE_OVERRIDES = [({'2', '8'}, 'Strzyża PKM', 'Oliwa', 'Kurs do: Strzyża PKM przez: Oliwę')]
if os.path.exists(MANUAL):   # notes written by hand for trips of the Krynica-Zdrój / Muszyna lines
    for ln, last, text in json.load(open(MANUAL, encoding='utf-8')).get('notes', []): NOTE_OVERRIDES.append(({ln}, last, last, text))
files = [OUT + '/r/' + f for f in os.listdir(OUT + '/r')]

# street geometry of each main route (GTFS shapes), simplified to a few metres
def simplify(pts, eps=0.00006):
    if len(pts) < 3: return pts
    # distance to the segment a-b (not to the whole line), so loops that end where they start are not flattened
    a, b = pts[0], pts[-1]; dx, dy = b[0] - a[0], b[1] - a[1]; l2 = dx * dx + dy * dy
    dmax, idx = 0, 0
    for i in range(1, len(pts) - 1):
        px, py = pts[i][0] - a[0], pts[i][1] - a[1]
        t = max(0.0, min(1.0, (px * dx + py * dy) / l2)) if l2 else 0.0
        d = ((px - t * dx) ** 2 + (py - t * dy) ** 2) ** .5
        if d > dmax: dmax, idx = d, i
    if dmax <= eps: return [a, b]
    return simplify(pts[:idx + 1], eps)[:-1] + simplify(pts[idx:], eps)
sys.setrecursionlimit(100000)
need = set(); SH_T = {}   # shape -> kinds of vehicle using it
for f in files:
    _j = json.load(open(f, encoding='utf-8'))
    for dd in _j['dirs']:
        for x in [dd.get('_shape')] + list(dd.get('_vshapes', [])):
            if x: need.add(x.split('|')[0]); SH_T.setdefault(x.split('|')[0], set()).add(_j.get('t'))
SHAPES = collections.defaultdict(list); VSH = {}
SHAPE_SRC = (('g', SCR + '/gtfs/x/shapes.txt'), ('y', SCR + '/gdy/shapes.txt'), ('r', SCR + '/tr/shapes.txt'),
                  ('Ps', SCR + '/poz/shapes.txt'), ('KAs', SCR + '/krkA/shapes.txt'), ('KTs', SCR + '/krkT/shapes.txt'), ('Ws', SCR + '/waw/shapes.txt'), ('Js', SCR + '/wej/shapes.txt'), ('Ls', SCR + '/ldz/shapes.txt'), ('Fs', SCR + '/fl/shapes.txt'), ('Gs', SCR + '/prg/shapes.txt'), ('Bs', SCR + '/ber/shapes.txt'), ('Hs', SCR + '/ham/shapes.txt'), ('Rs', SCR + '/wro/shapes.txt'), ('Zs', SCR + '/gzm/shapes.txt'), ('Us', SCR + '/lub/shapes.txt'), ('Xs', SCR + '/bts/shapes.txt'))
# (każde miasto z NEW_AREAS automatycznie – lista wyżej wpisana ręcznie nie miała miast dodanych później: Amsterdam, Haga, Oslo,
#  Bergen, Brno, Ostrawa, Frankfurt (Odra), Monachium, Kolonia, Kilonia, Frankfurt – ich kształty nie były wczytywane i linie
#  rysowały się prosto od przystanku do przystanku)
SHAPE_SRC = SHAPE_SRC + tuple((pre + 's', SCR + '/' + fd + '/shapes.txt') for A_ in NEW_AREAS.values() for fd, pre in A_['feeds']
                              if (pre + 's') not in {p_ for p_, _ in SHAPE_SRC})
SHAPE_FULL_MATCH = {'g', 'y', 'Ps', 'KAs', 'KTs', 'Ws', 'Js', 'Ls', 'Fs', 'Gs', 'Rs', 'Zs', 'Us', 'Xs'}   # (dopasowywane w całości; pozostałe tylko zgrubne)
for pre, path in SHAPE_SRC:
    if not os.path.exists(path): continue
    for r in rd(path):
        k = pre + r['shape_id']
        if k in need: SHAPES[k].append((int(r['shape_pt_sequence']), float(r['shape_pt_lat']), float(r['shape_pt_lon'])))
for k, v in SHAPES.items():
    v.sort(); SHAPES[k] = [[round(x[0], 5), round(x[1], 5)] for x in simplify([(x[1], x[2]) for x in v])]
# the courses laid exactly onto the OpenStreetMap streets and tram tracks (dopasuj.py); trains keep their own shapes
MATCH_AREA = {'g': 'Trójmiasto', 'y': 'Trójmiasto', 'Ps': 'Poznań', 'KAs': 'Kraków', 'KTs': 'Kraków', 'Ws': 'Warszawa', 'Js': 'Wejherowo',
              'Ls': 'Łódź', 'Fs': 'Flensburg', 'Gs': 'Praga', 'Rs': 'Wrocław', 'Us': 'Lublin', 'Xs': 'Bratysława', 'Bs': 'Berlin', 'Hs': 'Hamburg'}
if '--no-match' not in sys.argv:
    try:
        import dopasuj
        # (every feed's shapes – a city added later too, under its own prefix – except the trains' 'r'; of Berlin's and
        # Hamburg's only those that are just their stops joined by straight lines: the others follow the streets already)
        _all = [p for p, _ in SHAPE_SRC if p != 'r']
        _pre = lambda k: next((p for p in sorted(_all, key=len, reverse=True) if k.startswith(p)), None)
        _keys = [k for k in SHAPES if _pre(k) and not (SH_T.get(k, set()) & {'rail'}) and (_pre(k) in SHAPE_FULL_MATCH or dopasuj.is_coarse(SHAPES[k]))]
        dopasuj.match_all(SHAPES, _keys, lambda k: MATCH_AREA.get(_pre(k), _pre(k)), os.path.join(HERE, 'reczne', 'dopasowanie_cache.json'))
    except Exception as e: print('Dopasowanie do dróg pominięte:', e)
SHAPES.update(KM_SHAPES)
print('Kształty tras:', len(SHAPES))
def cut_shape(pts, stops, back):
    """the part of a round-trip shape that one half of the trip uses: stops are matched one after another along
    the shape (from its start, or from its end for the second half), so places passed twice are told apart"""
    if back: pts = pts[::-1]; stops = stops[::-1]
    import math as _m
    c = _m.cos(_m.radians(54.5))
    def seg_d(p, a, b):
        ax, ay, bx, by, px, py = a[1] * c, a[0], b[1] * c, b[0], p[1] * c, p[0]
        dx, dy = bx - ax, by - ay; l = dx * dx + dy * dy
        t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / l)) if l else 0.0
        return _m.hypot(px - ax - t * dx, py - ay - t * dy) * 111000, [round(a[0] + t * (b[0] - a[0]), 5), round(a[1] + t * (b[1] - a[1]), 5)]
    pos, proj = 0, None
    for sp in stops:
        ds = [seg_d(sp, pts[j], pts[j + 1]) for j in range(pos, len(pts) - 1)]
        if not ds: break
        k = next((i for i, x in enumerate(ds) if x[0] < 80), None)
        if k is None: k = min(range(len(ds)), key=lambda i: ds[i][0])
        else:
            while k + 1 < len(ds) and ds[k + 1][0] <= ds[k][0]: k += 1
        pos, proj = pos + k, ds[k][1]
    out = pts[:pos + 1] + ([proj] if proj else [])
    return out[::-1] if back else out
def dopasuj_coarse(pts):
    try:
        import dopasuj
        return dopasuj.is_coarse(pts)
    except Exception: return False
def shape_for(x, dd, pat):
    if not x: return None
    base, _, half = x.partition('|'); pts = SHAPES.get(base)
    if not pts or not half: return pts
    stops = [STOPS[dd['stops'][i][0]][2:4] for i in pat]
    if half == 'c':   # a train that runs on beyond the line: from its first stop to its last
        return cut_shape(cut_shape(pts, stops, False), stops, True)
    return cut_shape(pts, stops, half == '1')
hub = collections.Counter()
data_all = {f: json.load(open(f, encoding='utf-8')) for f in files}
for d in data_all.values():
    names = set()
    for dd in d['dirs']: names |= {STOPS[dd['stops'][i][0]][0] for i in dd['pats'][0]}
    for n in names: hub[n] += 1
for f, d in data_all.items():
    # the stops of the line's main routes in either direction: a variant is named after a stop the line otherwise never
    # serves (M32 through Ostróżek and Św. Wojciech: "przez Św. Wojciech" – Ostróżek is on the main route back)
    line_main = {STOPS[dd['stops'][i][0]][0] for dd in d['dirs'] if dd['pats'] for i in dd['pats'][0]}
    for dd in d['dirs']:
        nm = lambda i: STOPS[dd['stops'][i][0]][0]
        main = [nm(i) for i in dd['pats'][0]]; mset = set(main)
        pnames = [[nm(i) for i in pat] for pat in dd['pats']]
        inpat = collections.Counter(n for p in pnames[1:] for n in set(p))
        drafts = []
        for pat, p in zip(dd['pats'][1:], pnames[1:]):
            # where the trip started is not described: look only at the part from the first stop on the main route
            first = next((k for k, n in enumerate(p) if n in mset), len(p))
            tail = p[first:]
            extra = [n for n in tail[:-1] if n not in mset and n != p[-1]]
            parts = []
            if p[-1] != main[-1]: parts.append('Kurs do: ' + p[-1])
            via = min(extra, key=lambda n: (n in line_main, inpat[n], -hub[n])) if extra else None
            fixed = next((t for lines, last, through, t in NOTE_OVERRIDES
                          if d['n'] in lines and p[-1] == last and through in tail), None)
            # stops off the main route before the trip joins it (e.g. a run from the depot along other streets)
            pre = [n for n in p[1:min(first, len(p) - 1)] if n not in mset]
            drafts.append([[fixed] if fixed else parts, None if fixed else via, tail, first, p, pre])
        def render(dr, with_via):
            parts, via, tail = dr[:3]
            parts = list(parts)
            if via and (with_via or not parts): parts.append(('przez: ' if parts else 'Kurs przez: ') + via)
            if not parts and tail:
                ts = set(tail)
                i0 = main.index(tail[0]) if tail[0] in main else 0
                lastm = max((main.index(n) for n in tail if n in mset), default=i0)
                skipped = [n for n in main[i0:lastm + 1] if n not in ts]
                if skipped: return 'Nie kursuje przez: ' + ', '.join(dict.fromkeys(skipped))
            if not parts and dr[5]:
                return 'Kurs przez: ' + min(dr[5], key=lambda n: (inpat[n], -hub[n]))
            return ' '.join(parts)
        def skip_limit(dr):
            # a "Nie kursuje przez" note matters only before the skipped stops: the position in the pattern
            # of the first stop past the last skipped one; from there on the note is not shown
            tail, first, p = dr[2], dr[3], dr[4]
            ts = set(tail)
            i0 = main.index(tail[0]) if tail[0] in main else 0
            lastm = max((main.index(n) for n in tail if n in mset), default=i0)
            mk = max(k for k in range(i0, lastm + 1) if main[k] not in ts)
            return next((j for j in range(first, len(p)) if p[j] in mset and main.index(p[j]) > mk), len(p))
        texts = [render(dr, False) for dr in drafts]
        dup = collections.Counter(texts)
        texts = [render(dr, True) if dup[t] > 1 else t for dr, t in zip(drafts, texts)]
        # the main route has no note, unless one is written by hand for it (a line with a single trip)
        main_note = next((t for lines, last, through, t in NOTE_OVERRIDES if d['n'] in lines and main[-1] == last and through in main), '')
        notes = [main_note] + texts
        dd['notes'] = notes
        def limit(dr, t):
            if t.startswith('Nie kursuje przez: '): return skip_limit(dr)
            # a route before joining the main one: the note matters only until the trip reaches the main route
            if dr[5] and not dr[0] and not dr[1] and t.startswith('Kurs przez: '): return dr[3]
            return -1
        nl = [-1] + [limit(dr, t) for dr, t in zip(drafts, texts)]
        if any(x >= 0 for x in nl) and 'tends' not in dd: dd['nl'] = nl
        if 'tends' in dd:   # rail: describe each train by its real origin and destination
            texts = []
            # (trasa podstawowa z przesiadką – S2: pociąg kończący bieg na stacji przesiadki jedzie trasą podstawową, bez uwagi)
            chg = nm(dd['pats'][dd['cz'][0]][-1]) if dd.get('cz') else None
            for o, e, *cl in dd.pop('tends'):
                parts = []
                if cl and cl[0]: parts.append('Dalej jako linia %s do: %s' % (cl[0], e))
                elif e not in (main[-1], chg): parts.append('Kurs do: ' + e)
                texts.append(', '.join(parts[:1] + [q[:1].lower() + q[1:] for q in parts[1:]]))
            dd['notes'] = [''] * len(notes)
            dd['tnotes'] = texts
    # one letter per note for the whole line, used by every timetable of the line and by the network map
    lt = []
    for dd in d['dirs']:
        for t in dd['notes'] + dd.get('tnotes', []):
            if t and t not in lt: lt.append(t)
    d['lt'] = lt
    # pociągi bez kształtu trasy w danych (pliki przewoźników z zbiorkom.live nie mają shapes.txt) albo z samymi stacjami połączonymi
    # prosto: przebieg po torach z OpenStreetMap (kolej_tory.py), wcześniej linie kolejowe były na mapie prostymi odcinkami
    def _rail(sh, pat):
        if d.get('t') != 'rail' or '--no-match' in sys.argv: return sh
        if sh and len(sh) > 2 and not dopasuj_coarse(sh): return sh
        try:
            import kolej_tory
            # (12.2026: stacje techniczne – „Gdynia Postojowa”, „Gdynia Cisowa Postojowa” – leżą przy torach postojowych obok szlaku;
            #  przebieg prowadzony przez nie zjeżdżał z toru głównego na bocznice i wracał ukośnie (artefakty w Gdyni) – pomijane)
            tor = kolej_tory.snap([STOPS[dd['stops'][i][0]][2:4] for i in pat if dd['stops'][i][0] in STOPS
                                    and not re.search(r'Postojow|Towarow|Rozrządow', STOPS[dd['stops'][i][0]][0])]) or sh
            # (długie odcinki poza miastem – mediana > 120 m – wyglądały na „same stacje połączone prosto”; gdy tory z kafelków się nie policzyły
            #  (brak sieci, limit czasu, nieznana para), prawdziwy przebieg przewoźnika zastępowały proste między stacjami – Muszyna – Poprad)
            krok = lambda p: max((math.hypot(a[0] - b[0], (a[1] - b[1]) * .65) for a, b in zip(p, p[1:])), default=0)
            return sh if sh and len(sh) > 3 * len(pat) and krok(tor) > 1.5 * krok(sh) else tor
        except Exception as e: print('Tory pominięte:', d['id'], e); return sh
    for di, dd in enumerate(d['dirs']):
        sh = _rail(shape_for(dd.pop('_shape', None), dd, dd['pats'][0]), dd['pats'][0])
        if sh: dd['shape'] = sh
        VSH[(d['id'], di)] = [_rail(shape_for(x, dd, pat), pat) for x, pat in zip(dd.pop('_vshapes', []) + [None] * max(0, len(dd['pats']) - 1 - len(dd.get('_vshapes', []))), dd['pats'][1:])]   # for the network map only
    json.dump(d, open(f, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))

# ---------------- network map: drawing geometry and stop positions, computed once here ----------------
COS = math.cos(math.radians(54.45))
def PJ(lat, lon): return (lon * COS * 1000.0, -lat * 1000.0)   # 1 unit ≈ 65 m east-west, 111 m north-south
# where trains take a way the data's shape does not show: between two stations, along the tracks through the given points.
# S22: from Dzierżążno the trains run round the loop east of Kartuzy and enter the station from the north (then go on south
# to Somonino), instead of the shape's reversal at the junction south of the station
RAIL_VIA = {'kR11': [((54.3152, 18.26393), (54.33401, 18.20607), [(54.3394, 18.2226)])]}
_VIA_R = {}
def via_fix(rid, lines):
    if rid not in RAIL_VIA: return lines
    import drogi, dopasuj
    out = [list(c) for c in lines]
    for A, B, via in RAIL_VIA[rid]:
        key = (A, B)
        if key not in _VIA_R:
            pts = [A] + via + [B]; lats = [p[0] for p in pts]; lons = [p[1] for p in pts]
            try:
                R = drogi.TileRouter((min(lats) - .01, max(lats) + .01, min(lons) - .015, max(lons) + .015), costs=dopasuj.RAIL, log=lambda m: None)
                path = []
                for a, b in zip(pts, pts[1:]):
                    pp, m = R.route(a, b)
                    if not pp: path = None; break
                    path += pp if not path else pp[1:]
                _VIA_R[key] = [PJ(*p) for p in path] if path else None
            except Exception as e: print('Przebieg przez punkty pominięty:', e); _VIA_R[key] = None
        P = _VIA_R[key]
        if not P: continue
        pa, pb = PJ(*A), PJ(*B)
        for c in out:
            near = lambda q: min(range(len(c)), key=lambda i: (c[i][0] - q[0]) ** 2 + (c[i][1] - q[1]) ** 2)
            ia, ib = near(pa), near(pb)
            if (c[ia][0] - pa[0]) ** 2 + (c[ia][1] - pa[1]) ** 2 > 9 or (c[ib][0] - pb[0]) ** 2 + (c[ib][1] - pb[1]) ** 2 > 9: continue
            seg = P if ia < ib else P[::-1]
            lo, hi = min(ia, ib), max(ia, ib)
            c[lo:hi + 1] = [tuple(x) for x in seg]
    return out
class SegGrid:
    def __init__(self, polys, cell=1.0):
        self.c = cell; self.g = collections.defaultdict(list); self.all = []
        # (komórki wzdłuż odcinka, nie cały prostokąt, który go obejmuje: długi ukośny odcinek – pociąg między odległymi stacjami narysowany
        #  prosto, 100 km ≈ 1000×1000 komórek – zawieszał budowanie 17.12 w leaving_runs)
        for poly in polys:
            for i in range(1, len(poly)):
                a, b = poly[i - 1], poly[i]; self.all.append((a, b))
                n = max(1, int(math.ceil(math.hypot(b[0] - a[0], b[1] - a[1]) / (cell * .25))))
                seen = set()
                for k in range(n + 1):
                    x, y = a[0] + (b[0] - a[0]) * k / n, a[1] + (b[1] - a[1]) * k / n
                    c0 = (int(math.floor(x / cell)), int(math.floor(y / cell)))
                    if c0 not in seen: seen.add(c0); self.g[c0].append((a, b))
    @staticmethod
    def _proj(p, a, b):
        dx, dy = b[0] - a[0], b[1] - a[1]; l = dx * dx + dy * dy
        t = ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / l if l else 0
        t = max(0.0, min(1.0, t)); x, y = a[0] + t * dx, a[1] + t * dy
        return math.hypot(p[0] - x, p[1] - y), (x, y), (dx, dy)
    def nearest(self, p, r=1, fallback=False):
        cx, cy = int(math.floor(p[0] / self.c)), int(math.floor(p[1] / self.c))
        best = (1e9, None, None)
        for i in range(-r, r + 1):
            for j in range(-r, r + 1):
                for a, b in self.g.get((cx + i, cy + j), ()):
                    q = self._proj(p, a, b)
                    if q[0] < best[0]: best = q
        if best[1] is None and fallback:
            for a, b in self.all:
                q = self._proj(p, a, b)
                if q[0] < best[0]: best = q
        return best
def rdp(pts, eps=0.05):
    if len(pts) < 3: return pts
    keep = [False] * len(pts); keep[0] = keep[-1] = True; stack = [(0, len(pts) - 1)]
    while stack:
        i0, i1 = stack.pop(); a, b = pts[i0], pts[i1]; dx, dy = b[0] - a[0], b[1] - a[1]; n = math.hypot(dx, dy) or 1e-12
        dmax, idx = 0, None
        for i in range(i0 + 1, i1):
            # (pętla: oba końce w tym samym miejscu – odległość od punktu, nie od odcinka zerowej długości, który zjadał całą trasę)
            d = abs(dy * (pts[i][0] - a[0]) - dx * (pts[i][1] - a[1])) / n if n > 1e-9 else math.hypot(pts[i][0] - a[0], pts[i][1] - a[1])
            if d > dmax: dmax, idx = d, i
        if idx is not None and dmax > eps: keep[idx] = True; stack += [(i0, idx), (idx, i1)]
    return [p for p, k in zip(pts, keep) if k]
def densify(c, step=0.09):
    out = [c[0]]
    for i in range(1, len(c)):
        p, q = c[i - 1], c[i]; n = max(1, int(math.ceil(math.hypot(q[0] - p[0], q[1] - p[1]) / step)))
        out += [(p[0] + (q[0] - p[0]) * k / n, p[1] + (q[1] - p[1]) * k / n) for k in range(1, n + 1)]
    return out
def _runs_off(G, line, TH=0.8, LO=0.4):
    """the parts of `line` away from the polylines in G: a part begins where the line is TH (~90 m) off them and is taken
    back to where it last ran along them (within LO, ~45 m), and goes on until it is back within LO (the two carriageways of
    a wide avenue – Sikorskiego with the tram tracks between them, N14 – stay one line; streets of a one-way pair are further apart) – so a part joins the
    other line where the two really meet, not with a jump across a dual carriageway (N14 at Drwęcka)"""
    b = densify(line); D = [G.nearest(p) for p in b]; runs = []; i = 0; last = -1; n = len(b)
    while i < n:
        if D[i][0] < TH: i += 1; continue
        j = i
        while j > 0 and D[j - 1][0] >= LO and i - j < 400: j -= 1
        k = i + 1
        while k < n and D[k][0] >= LO: k += 1
        # (oba końce części dociągnięte wzdłuż niej do miejsca, gdzie naprawdę schodzi się z drugą linią – najbliżej niej, w zasięgu
        #  ~400 m, dopóki obok niej; wcześniej łączono ją prosto z rzutem na drugą linię z odległości ~45 m: odcinek na przełaj
        #  przez rondo – 190 w Gdyni przy Dworcu – albo przez kwartał)
        #  Dociągana tylko, dopóki wyraźnie zbliża się do drugiej linii (łuk ronda, zbiegające się ulice); obok niej w stałej
        #  odległości – dwie jezdnie jednej ulicy – najwyżej 3 kroki, inaczej rysowała się podwójna linia z łącznikiem na skos
        def reach(q0, step, lim):
            best, stall, m = q0, 0, q0 + step
            while 0 <= m < n and m != lim and D[m][0] < LO and abs(m - q0) < 40 and D[best][0] >= .03:
                if D[m][0] < D[best][0] - .01: best, stall = m, 0
                else:
                    stall += 1
                    if stall >= 3: break
                m += step
            return best
        s0 = reach(j - 1, -1, last) if j - 1 >= 0 and D[j - 1][0] < LO else j - 1
        e0 = reach(k, 1, -1) if k < n else k
        run = ([D[s0][1]] if s0 >= 0 and D[s0][1] else []) + b[s0 + 1:min(e0, n)] + ([D[e0][1]] if e0 < n and D[e0][1] else [])
        # (a part that only keeps close beside the other line – on average within ~60 m, never beyond ~130 m – is the other
        # side of the same street drawn a little apart, or a corner cut in the data's shape (N14 between Chałubińskiego and
        # Odrzańska): not a street of its own, left out)
        dd = [D[q][0] for q in range(j, min(k, n))]
        if dd and sum(dd) / len(dd) < .55 and max(dd) < 1.2: i = k + 1; continue
        if len(run) > 3: runs.append(rdp(run, 0.02)); last = min(e0, n - 1)   # (0,02 ≈ 2 m: łuk ronda zostaje łukiem)
        i = max(k, e0) + 1
    return runs
def merged_lines(lines, TH=0.8):
    """first direction in full; the second only where it leaves the first (street loops, one-way streets)"""
    if len(lines) < 2 or len(lines[0]) < 2: return lines
    a = lines[0]
    return [a] + _runs_off(SegGrid([a]), lines[1], TH)
def leaving_runs(base, line, TH=0.6):
    """parts of `line` that run away from every polyline in `base` (variant extensions, detours)"""
    if len(line) < 2: return []
    return _runs_off(SegGrid(base), line, TH)
def trim(path, a, b, tol=0.3):
    """cut a shape to the part between its first and last stop (shapes may include runs to/from the depot)"""
    if len(path) < 3: return path
    if math.hypot(a[0] - b[0], a[1] - b[1]) < tol:
        # (pętla – początek i koniec w tym samym przystanku: koniec szukany w drugiej połowie przebiegu, najbliżej przystanku;
        #  kształt 177 kończy się ~60 m przed przystankiem, więc „ostatni punkt w promieniu 30 m” był na początku i z pętli
        #  zostawały 4 punkty – na mapie tylko skrawek linii, a wszystkie przystanki zrzucone w jedno miejsce)
        h = len(path) // 2
        ia = min(range(h), key=lambda i: math.hypot(path[i][0] - a[0], path[i][1] - a[1]))
        ib = min(range(h, len(path)), key=lambda i: math.hypot(path[i][0] - b[0], path[i][1] - b[1]))
        return path[ia:ib + 1]
    da = [math.hypot(p[0] - a[0], p[1] - a[1]) for p in path]; db = [math.hypot(p[0] - b[0], p[1] - b[1]) for p in path]
    ia = next((i for i, d in enumerate(da) if d < tol), min(range(len(path)), key=da.__getitem__))
    ib = next((i for i in range(len(path) - 1, -1, -1) if db[i] < tol), min(range(len(path)), key=db.__getitem__))
    return path[ia:ib + 1] if ib - ia >= 1 else path
_LOOP_CP = os.path.join(HERE, 'reczne', 'petle_cache.json')
_LOOP = json.load(open(_LOOP_CP, encoding='utf-8')) if os.path.exists(_LOOP_CP) else {}
def loop_leg(a, b):
    """the streets from stop a to stop b (two platforms of one terminus), by the road graph; cached in reczne/petle_cache.json"""
    pa, pb = STOPS[a][2:4], STOPS[b][2:4]
    key = '%s|%s|%s|%s' % (a, b, pa, pb)
    if key in _LOOP: return _LOOP[key]
    res = None
    try:
        import drogi
        dd = drogi.dist(pa, pb)
        if 25 < dd < 900:
            legs, _odd = drogi.road_legs({(a, b)}, {a: pa, b: pb}, log=lambda m: None, margin=(.006, .009))
            res = legs.get((a, b))
    except Exception as e: print('Pętla %s–%s: %s' % (a, b, e))
    _LOOP[key] = res; return res
MAPD = {}
for f in sorted(os.listdir(OUT + '/r')):
    d = json.load(open(OUT + '/r/' + f, encoding='utf-8'))
    dirs_xy, dirs_st, ve, vstops, var_lines = [], [], set(), set(), []
    vr = {}   # route variants for the map's variant picker: (direction, stop names) -> entry
    for di, dd in enumerate(d['dirs']):
        cnt = collections.Counter()
        for pl in dd.get('plans', []):
            c = collections.Counter(dd['prof'][t[1]][0] for t in pl)
            for k_, v_ in c.items(): cnt[k_] = max(cnt[k_], v_)
        vsh_all = [dd.get('shape')] + VSH.get((d['id'], di), [])
        for k, pat in enumerate(dd['pats']):
            sids = [dd['stops'][i][0] for i in pat]; nm = tuple(STOPS[x][0] for x in sids)
            e = vr.get((di, nm))
            if e is None:
                shp = vsh_all[k] if k < len(vsh_all) else None
                pa, pb = PJ(STOPS[sids[0]][2], STOPS[sids[0]][3]), PJ(STOPS[sids[-1]][2], STOPS[sids[-1]][3])
                path = trim([PJ(q[0], q[1]) for q in shp], pa, pb) if shp else [PJ(STOPS[x][2], STOPS[x][3]) for x in sids if x in STOPS]
                mnames = {STOPS[dd['stops'][i][0]][0] for i in dd['pats'][0]}
                via = next((n for n in nm[1:-1] if n not in mnames), '')
                # the note (and so the letter) of this variant: its own note, or for trains the most common one of its trips
                note = dd['notes'][k] if k < len(dd['notes']) else ''
                if not note and dd.get('tnotes'):
                    tc = collections.Counter(dd['tnotes'][t[3]] for pl in dd.get('plans', []) for t in pl if len(t) > 3 and dd['prof'][t[1]][0] == k)
                    note = tc.most_common(1)[0][0] if tc else ''
                e = vr[(di, nm)] = {'d': di, 'm': 1 if k == 0 else 0, 's': sids, 'g': rdp(path, 0.02), 'n': 0, 'v': via,
                                    'l': d.get('lt', []).index(note) if note and note in d.get('lt', []) else -1}
            e['n'] += cnt.get(k, 0)
        main = [dd['stops'][i][0] for i in dd['pats'][0]]
        dirs_st.append(main)
        if dd.get('shape'): dirs_xy.append(trim([PJ(q[0], q[1]) for q in dd['shape']], PJ(STOPS[main[0]][2], STOPS[main[0]][3]), PJ(STOPS[main[-1]][2], STOPS[main[-1]][3])))
        else: dirs_xy.append([PJ(STOPS[s][2], STOPS[s][3]) for s in main if s in STOPS])
        names = [STOPS[s][0] for s in main]; nset = set(names); ends = {names[0], names[-1]} if names else set()
        if dd.get('cz'): ends.add(STOPS[dd['stops'][dd['pats'][dd['cz'][0]][-1]][0]][0])   # (stacja przesiadki S2 – nie kraniec wariantu)
        vsh = VSH.get((d['id'], di), [])
        for k, pat in enumerate(dd['pats'][1:]):
            sids = [dd['stops'][i][0] for i in pat]
            # a variant's end is a terminus; its start only when off the main route (trips that merely begin
            # part-way along the route, e.g. after leaving the depot, are not short-turn variants)
            if STOPS[sids[-1]][0] not in ends: ve.add(sids[-1])
            if STOPS[sids[0]][0] not in ends and STOPS[sids[0]][0] not in nset: ve.add(sids[0])
            vstops |= {sid for sid in sids if STOPS[sid][0] not in nset}
            shp = vsh[k] if k < len(vsh) else None
            var_lines.append(trim([PJ(q[0], q[1]) for q in shp], PJ(STOPS[sids[0]][2], STOPS[sids[0]][3]), PJ(STOPS[sids[-1]][2], STOPS[sids[-1]][3])) if shp else [PJ(STOPS[s][2], STOPS[s][3]) for s in sids if s in STOPS])
    geo = via_fix(d['id'], merged_lines(dirs_xy))
    # terminus loops: a line arriving at one platform of its last stop and leaving from another (e.g. 179 at Oliwa) gets the
    # streets between the two drawn, so the loop is closed on the map
    for _i, _a in enumerate(dirs_st):
        for _j, _b in enumerate(dirs_st):
            if _i == _j or not _a or not _b: continue
            _e, _s = _a[-1], _b[0]
            if _e != _s and _e in STOPS and _s in STOPS and STOPS[_e][0] == STOPS[_s][0]:
                _pl = loop_leg(_e, _s)
                if _pl: geo.append([PJ(la, lo) for la, lo in _pl])
    var_lines = via_fix(d['id'], var_lines)
    # variant routes (short turns, extensions, depot runs): only the parts that leave the main route
    vgeo = []
    for vl in sorted(var_lines, key=len, reverse=True):
        vgeo += leaving_runs(geo + vgeo, vl)
    G = SegGrid(geo); GV = SegGrid(geo + vgeo)
    sn = {}
    for main in dirs_st:
        for s in main:
            if s in sn or s not in STOPS: continue
            dist, pt, seg = G.nearest(PJ(STOPS[s][2], STOPS[s][3]), r=2, fallback=True)
            if pt: sn[s] = [round(pt[0], 2), round(pt[1], 2), round(seg[0], 2), round(seg[1], 2)]
    for s in sorted(vstops | ve):
        if s in sn or s not in STOPS: continue
        dist, pt, seg = GV.nearest(PJ(STOPS[s][2], STOPS[s][3]), r=2, fallback=True)
        if pt: sn[s] = [round(pt[0], 2), round(pt[1], 2), round(seg[0], 2), round(seg[1], 2)]
    def enc(c):   # polyline as delta-encoded integers in units of 0.01 (about 1 m): [x0, y0, dx1, dy1, ...]
        out = []; px = py = 0
        for x, y in c:
            ix, iy = int(round(x * 100)), int(round(y * 100)); out += [ix - px, iy - py]; px, py = ix, iy
        return out
    rnd = lambda gs: [enc(c) for c in gs if len(c) > 1]
    vlist = []; lt = list(d.get('lt', []))
    for (di, nm), e in vr.items():
        if not e['m'] and e['n'] == 0: continue
        if not e['m'] and e['l'] < 0:
            # a variant that leaves the main route only where it starts (no timetable note, as origins are not
            # described there): it still gets its own letter on the map, after the letters used in timetables
            mn = {STOPS[x][0] for x in dirs_st[di]}
            off = [n for n in nm if n not in mn]
            if off:
                t = ('Kurs od: ' + nm[0]) if nm[0] not in mn else ('Kurs przez: ' + off[0])
                if t not in lt: lt.append(t)
                e['l'] = lt.index(t)
        if len(e['g']) > 1: e['g'] = via_fix(d['id'], [e['g']])[0]
        vlist.append({'d': di, 'm': e['m'], 's': e['s'], 'n': e['n'], 'v': e['v'], 'l': e['l'], 'g': rnd([e['g']])[0] if len(e['g']) > 1 else []})
    vlist.sort(key=lambda e: (e['d'], -e['m'], -e['n']))
    # stops served only by runs to or from the depot (the page can hide those runs on the map too)
    dp = sorted({x[0] for dd in d.get('dirs', []) for x in dd.get('stops', []) if isinstance(x, list) and len(x) > 4 and x[4]})
    MAPD[d['id']] = {'lt': lt, 'g': rnd(geo), 'v': rnd(vgeo), 'd': dirs_st, 've': sorted(ve), 'vs': sorted(vstops - ve), 'sn': sn, 'vr': vlist, **({'dp': dp} if dp else {})}
try:
    import kolej_tory; kolej_tory.save()
except Exception: pass
_new_of = {rid: a for a, ids in NEW_ROUTE_IDS.items() for rid in ids}
for _i, (_a, _) in ZAPAS.items():   # (linie z poprzednich danych – ich mapa też)
    _m = PREV.mapa('map_%s.json' % _a if _a in NEW_AREAS else 'map.json').get(_i)
    if _m: MAPD[_i] = _m
json.dump(_LOOP, open(_LOOP_CP, 'w', encoding='utf-8'), separators=(',', ':'))
json.dump({'routes': {k: v for k, v in MAPD.items() if k not in _new_of}}, open(OUT + '/map.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
for a in NEW_AREAS:   # the network map of each big city in a file of its own
    json.dump({'routes': {k: v for k, v in MAPD.items() if _new_of.get(k) == a}}, open(OUT + '/map_%s.json' % a, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
print('Schemat sieci:', len(MAPD), 'linii,', os.path.getsize(OUT + '/map.json') // 1024, 'KB')

# ---------------- background map from OpenStreetMap (refreshed once a month, or with --podklad) ----------------
# one file per area: the Tricity (base.json), Krynica-Zdrój with Muszyna (base_km.json), Bydgoszcz (base_byd.json) and Nowy Sącz
# (base_ns.json), each loaded only when shown
BASE = OUT + '/base.json'
_st = list(json.load(open(OUT + '/index.json', encoding='utf-8'))['stops'].values())
for path, sel, core in ((BASE, lambda v: v[4] not in ('km', 'kmx', 'krkx', 'prgx', 'byd', 'ns', 'poz', 'krk', 'waw', 'wej', 'ldz', 'fl', 'prg', 'ber', 'ham', 'wro', 'lub', 'bts', 'gzm') + XAREAS, (54.30, 54.62, 18.35, 18.85)),
                        # the big cities: their centres in detail, the suburbs coarser (a whole city in detail would be too big a file)
                        (OUT + '/base_poz.json', lambda v: v[4] == 'poz', (52.37, 52.45, 16.85, 16.99)),
                        (OUT + '/base_krk.json', lambda v: v[4] == 'krk', (50.025, 50.095, 19.88, 20.03)),
                        (OUT + '/base_waw.json', lambda v: v[4] == 'waw', (52.19, 52.27, 20.95, 21.07)), (OUT + '/base_km.json', lambda v: v[4] in ('km', 'kmx'), (49.33, 49.47, 20.75, 21.06)),
                        (OUT + '/base_byd.json', lambda v: v[4] == 'byd', (53.07, 53.18, 17.86, 18.20)),
                        (OUT + '/base_wej.json', lambda v: v[4] == 'wej', (54.58, 54.64, 18.18, 18.30)),
                        (OUT + '/base_ldz.json', lambda v: v[4] == 'ldz', (51.72, 51.81, 19.40, 19.53)),
                        (OUT + '/base_fl.json', lambda v: v[4] == 'fl', (54.76, 54.81, 9.39, 9.48)),
                        (OUT + '/base_prg.json', lambda v: v[4] == 'prg', (50.05, 50.11, 14.38, 14.48)),
                        (OUT + '/base_ber.json', lambda v: v[4] == 'ber', (52.48, 52.56, 13.30, 13.48)),
                        (OUT + '/base_ham.json', lambda v: v[4] == 'ham', (53.53, 53.58, 9.93, 10.06)),
                        (OUT + '/base_wro.json', lambda v: v[4] == 'wro', (51.08, 51.13, 16.98, 17.08)),
                        (OUT + '/base_lub.json', lambda v: v[4] == 'lub', (51.22, 51.27, 22.52, 22.60)),
                        (OUT + '/base_bts.json', lambda v: v[4] == 'bts', (48.13, 48.17, 17.08, 17.15)),
                        (OUT + '/base_gzm.json', lambda v: v[4] == 'gzm', (50.24, 50.28, 18.99, 19.05)),   # GZM: centrum Katowic w szczegółach
                        (OUT + '/base_ams.json', lambda v: v[4] == 'ams', (52.35, 52.39, 4.86, 4.93)),
                        (OUT + '/base_haa.json', lambda v: v[4] == 'haa', (52.06, 52.10, 4.27, 4.34)),
                        (OUT + '/base_osl.json', lambda v: v[4] == 'osl', (59.90, 59.93, 10.71, 10.79)),
                        (OUT + '/base_brg.json', lambda v: v[4] == 'brg', (60.38, 60.40, 5.31, 5.35)),
                        (OUT + '/base_brn.json', lambda v: v[4] == 'brn', (49.18, 49.21, 16.58, 16.64)),
                        (OUT + '/base_ost.json', lambda v: v[4] == 'ost', (49.81, 49.85, 18.25, 18.31)),
                        (OUT + '/base_ffo.json', lambda v: v[4] == 'ffo', (52.33, 52.36, 14.53, 14.57)),
                        (OUT + '/base_muc.json', lambda v: v[4] == 'muc', (48.12, 48.16, 11.54, 11.61)),
                        (OUT + '/base_kol.json', lambda v: v[4] == 'kol', (50.92, 50.96, 6.93, 6.99)),
                        (OUT + '/base_kie.json', lambda v: v[4] == 'kie', (54.31, 54.34, 10.11, 10.15)),
                        (OUT + '/base_ffm.json', lambda v: v[4] == 'ffm', (50.10, 50.13, 8.65, 8.71)),
                        (OUT + '/base_ns.json', lambda v: v[4] == 'ns' or (v[4] == 'kmx' and 49.5 <= v[2] <= 49.72 and 20.55 <= v[3] <= 20.8), (49.57, 49.67, 20.62, 20.76))):   # Nowy Sącz: the city in detail
    if not ('--podklad' in sys.argv or not os.path.exists(path) or (datetime.datetime.now().timestamp() - os.path.getmtime(path)) > 30 * 86400): continue
    pts = [v for v in _st if sel(v)]
    if not pts: continue
    try:
        import basemap
        lat = sorted(v[2] for v in pts); lon = sorted(v[3] for v in pts)
        box = (lat[0] - .03, lat[-1] + .03, lon[0] - .05, lon[-1] + .05)
        basemap.build(path, box, core or box)   # Krynica-Zdrój and Muszyna: the whole area in detail
    except Exception as e:
        print('Podkład mapy: nie udało się pobrać (%s), zostaje poprzedni' % e)

# walking network for the journey planner (walknet.py): refreshed with the background, or when missing
try:
    import walknet
    _wv = OUT + '/walk/_v.txt'; _wnew = (open(_wv).read().strip() if os.path.exists(_wv) else '') != str(walknet.V)   # (nowa wersja sieci: wszystkie od nowa)
    _wa = [a for a in walknet.AREAS if _wnew or '--podklad' in sys.argv or not os.path.exists(OUT + '/walk/' + a + '.json') or (datetime.datetime.now().timestamp() - os.path.getmtime(OUT + '/walk/' + a + '.json')) > 30 * 86400]
    _wz = walknet.build_all(OUT, _wa) if _wa else []
    if _wz: uwaga('Sieć piesza', 'zostaje poprzednia: ' + ', '.join(_wz))
    if _wnew and not _wz: os.makedirs(OUT + '/walk', exist_ok=True); open(_wv, 'w').write(str(walknet.V))
except Exception as e:
    print('Sieć piesza: nie udało się (%s), zostaje poprzednia' % e)

# ---------------- the route files of the big cities: several routes to a file (data/rp/<area>_<n>.json) ----------------
# (kursy wczorajszego dnia rozkładowego, które po północy jeszcze jadą – w plikach przewoźników już ich nie ma; linie z poprzednich danych bez zmian)
print('Kursy po północy z poprzedniego dnia: linie %d, kursy %d, bez miejsca w liście przystanków %d' % zapas.wczoraj(PREV, OUT + '/r', (TODAY - datetime.timedelta(days=1)).strftime('%Y%m%d')))
for _i, (_, _L) in ZAPAS.items(): json.dump(_L, open(OUT + '/r/' + _i + '.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
PACK = 30
shutil.rmtree(OUT + '/rp', ignore_errors=True); os.makedirs(OUT + '/rp', exist_ok=True)
_idx = json.load(open(OUT + '/index.json', encoding='utf-8'))
_pk = {}
for a, ids in NEW_ROUTE_IDS.items():
    ids = sorted(ids)
    for n in range(0, len(ids), PACK):
        name = '%s_%d' % (a, n // PACK); pack = {}
        for rid in ids[n:n + PACK]:
            f = OUT + '/r/' + rid + '.json'
            if not os.path.exists(f): continue
            pack[rid] = json.load(open(f, encoding='utf-8')); os.remove(f); _pk[rid] = name
        json.dump(pack, open(OUT + '/rp/' + name + '.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
# the other areas too (Tricity, Bydgoszcz, Krynica, Nowy Sącz): fewer files to publish (the site holds at most ~500)
_left = collections.defaultdict(list)
for r in _idx['routes']:
    if r['id'] not in _pk and os.path.exists(OUT + '/r/' + r['id'] + '.json'): _left[(r.get('c') or ['tri'])[0] if r.get('c') else 'tri'].append(r['id'])
for a, ids in _left.items():
    ids = sorted(ids)
    for n in range(0, len(ids), PACK):
        name = '%s_%d' % (a, n // PACK); pack = {}
        for rid in ids[n:n + PACK]:
            f = OUT + '/r/' + rid + '.json'
            pack[rid] = json.load(open(f, encoding='utf-8')); os.remove(f); _pk[rid] = name
        json.dump(pack, open(OUT + '/rp/' + name + '.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
for r in _idx['routes']:
    if r['id'] in _pk: r['rp'] = _pk[r['id']]
json.dump(_idx, open(OUT + '/index.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
print('Paczki tras:', len(os.listdir(OUT + '/rp')), 'plików')
# Krynica-Zdrój's stops named without "-Zdrój" (krynica_nazwy.py)
try:
    import krynica_nazwy; krynica_nazwy.apply(OUT)
except Exception as e: print('Krynica bez „-Zdrój”: pominięto (%s)' % e)
# street, district and town of every stop, for the line diagrams (koraliki): OpenStreetMap (ulice.py; cached in reczne/ulice_cache.json)
try:
    import ulice; ulice.build(json.load(open(OUT + '/index.json', encoding='utf-8'))['stops'], OUT)
except Exception as e: print('Ulice przystanków: pominięto (%s)' % e)
# BVG's disruption notices for Berlin (bvg_utrudnienia.py; also refreshed hourly by their own workflow)
try:
    import bvg_utrudnienia; bvg_utrudnienia.fetch(OUT)
except Exception as e: print('BVG: utrudnienia pominięte (%s)' % e)
try:
    import utrudnienia_miast; utrudnienia_miast.fetch(OUT)   # (PID, ZTM Poznań, ZDMiKP, MPK Nowy Sącz, MZK Wejherowo)
except Exception as e: print('utrudnienia miast: pominięte (%s)' % e)
# stops with "Dworzec" in full, not "Dw." (dworce_nazwy.py)
try:
    import dworce_nazwy; dworce_nazwy.apply(OUT)
except Exception as e: print('„Dworzec”: pominięto (%s)' % e)
# the fare zones of the stops for the guide's announcement of a zone change (strefy.py)
try:
    import strefy; strefy.build(OUT, cache=SCR)
except Exception as e: print('Strefy taryfowe: pominięto (%s)' % e)

# the data of the detours read from the notices (objazdy_dane.py): each area's network of stops, the streets of ZTM's stops
try:
    import objazdy_dane; objazdy_dane.build(OUT)
except Exception as e: print('Objazdy: pominięto (%s)' % e)

# ---------------- schematy sieci na mapę (przycisk „Schemat”): schematy.mjs liczy je rdzeniem schematów z NetworkMakera ----------------
# (na końcu – po ostatecznych nazwach przystanków; liczone od nowa tylko te, w których zmieniła się sieć – data/schemat/odcisk.json; czas ograniczony, reszta przy następnym budowaniu, do tego czasu poprzednie)
def schematy(limit=600):
    import subprocess
    r = subprocess.run(['node', os.path.join(HERE, 'schematy.mjs'), OUT, '--limit=%d' % limit, '--watki=%d' % max(1, min(4, os.cpu_count() or 1))] + (['--wszystko'] if '--schematy' in sys.argv else []),
                       capture_output=True, text=True, timeout=limit + 600)
    print(r.stdout.strip() or 'Schematy: brak wyniku')
    if r.returncode: raise RuntimeError(r.stderr.strip()[-600:] or 'kod %d' % r.returncode)
try:
    schematy()
except Exception as e:
    print('Schematy: nie udało się (%s), zostają poprzednie' % e)

# ---------------- optional: single-file page with the data built in ----------------
if EMBED:
    page = open(os.path.join(HERE, 'index.html'), encoding='utf-8').read()
    payload = {'index': json.load(open(OUT + '/index.json', encoding='utf-8')),
               'map': json.load(open(OUT + '/map.json', encoding='utf-8')),
               'base': json.load(open(BASE, encoding='utf-8')) if os.path.exists(BASE) else None,
               'base_km': json.load(open(OUT + '/base_km.json', encoding='utf-8')) if os.path.exists(OUT + '/base_km.json') else None,
               'base_byd': json.load(open(OUT + '/base_byd.json', encoding='utf-8')) if os.path.exists(OUT + '/base_byd.json') else None,
               'base_ns': json.load(open(OUT + '/base_ns.json', encoding='utf-8')) if os.path.exists(OUT + '/base_ns.json') else None,
               **{'base_' + a: json.load(open(OUT + '/base_' + a + '.json', encoding='utf-8')) for a in ('poz', 'krk', 'waw', 'wej', 'ldz', 'fl', 'prg', 'ber', 'ham', 'wro', 'lub', 'bts', 'gzm') + XAREAS if os.path.exists(OUT + '/base_' + a + '.json')},
               # Poznań, Kraków, Warszawa: network maps and packed route files
               'maps': {a: json.load(open(OUT + '/map_' + a + '.json', encoding='utf-8')) for a in ('poz', 'krk', 'waw', 'wej', 'ldz', 'fl', 'prg', 'ber', 'ham', 'wro', 'lub', 'bts', 'gzm') + XAREAS if os.path.exists(OUT + '/map_' + a + '.json')},
               'rp': {f[:-5]: json.load(open(OUT + '/rp/' + f, encoding='utf-8')) for f in os.listdir(OUT + '/rp')} if os.path.isdir(OUT + '/rp') else {},
               'r': {f[:-5]: json.load(open(OUT + '/r/' + f, encoding='utf-8')) for f in os.listdir(OUT + '/r')},
               # brigade timetables (Rozkłady brygad)
               'bg': {f[:-5]: json.load(open(OUT + '/bg/' + f, encoding='utf-8')) for f in os.listdir(OUT + '/bg')} if os.path.isdir(OUT + '/bg') else {}}
    js = json.dumps(payload, ensure_ascii=False, separators=(',', ':')).replace('</', '<\\/')
    page = page.replace('<script>', '<script>window.EMBEDDED_DATA=' + js + ';</script>\n<script>', 1)
    dest = os.path.join(HERE, 'rozklady.html')
    open(dest, 'w', encoding='utf-8').write(page)
    print('Zapisano', dest, f'({os.path.getsize(dest) // 1024} KB)')

# rozkłady brygad (osobny skrypt: pobiera GTFS przewoźników podających numery brygad)
# Bydgoszcz: the stop numbers of ZDMiKP's live departures service (byd_live.py), once a month or when missing
try:
    _bl = os.path.join(OUT, 'byd_live.json')
    if '--podklad' in sys.argv or not os.path.exists(_bl) or (datetime.datetime.now().timestamp() - os.path.getmtime(_bl)) > 30 * 86400:
        import byd_live
        _ls = sorted({int(str(r['n']).rstrip('N')) for r in ROUTES_OUT if r['id'].startswith('b') and str(r['n']).rstrip('N').isdigit()})
        print('Bydgoszcz, odjazdy na żywo: %d przystanków' % byd_live.build(_ls, _bl))
except Exception as e: print('Bydgoszcz, odjazdy na żywo: pominięto (%s)' % e)
if '--bez-brygad' not in sys.argv:
    import subprocess
    subprocess.run([sys.executable, os.path.join(HERE, 'brygady.py'), OUT, '--gtfs', SCR])

# trip index for the live departures the page reads itself (rtindex.py)
try:
    import rtindex
    _names = collections.defaultdict(set)
    for r in ROUTES_OUT:
        for c in r.get('c') or []: _names[c].add(r['n'])
    rtindex.build(SCR, OUT, _names)
except Exception as e: print('Indeks kursów na żywo: pominięty (%s)' % e)
# the index cut per area (ixsplit.py): the page loads only its city's lines and stops
try:
    import ixsplit
    print('Indeks wg obszarów:', ixsplit.build(OUT), 'plików')
except Exception as e: print('Indeks wg obszarów: pominięty (%s)' % e)
# NetworkMaker: kopie przystanków i torów z OSM dla jego miast (osm_nm.py) – gdy publiczne serwery Overpass nie odpowiadają w przeglądarce
try:
    import osm_nm
    osm_nm.build(OUT)
except Exception as e: print('NetworkMaker OSM: pominięty (%s)' % e)
if ZLE_POL: uwaga('Położenia przystanków', 'niemożliwe w pliku przewoźnika, przyjęte miejsce między sąsiednimi przystankami – dopisać do reczne/polozenia.json: ' + ', '.join(sorted(set(ZLE_POL))[:12]))
if SCH_OFF[-1][1] < (TODAY + datetime.timedelta(days=60)).strftime('%Y%m%d'): uwaga('Dni wolne od szkoły', 'lista SCH_OFF kończy się %s – dopisać następny rok szkolny (build.py i index.html)' % SCH_OFF[-1][1])
try:   # (te same daty są wpisane w index.html – rozjazd dałby na ekranie inne dni szkolne niż w danych)
    _so = re.search(r"SCH_OFF=(\[\[.*?\]\])", open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'index.html'), encoding='utf-8').read())
    if not _so or [tuple(x) for x in json.loads(_so[1].replace("'", '"'))] != SCH_OFF: uwaga('Dni wolne od szkoły', 'SCH_OFF w build.py i index.html różnią się')
except Exception as e: uwaga('Dni wolne od szkoły', 'nie porównano SCH_OFF (%s)' % e)
# rozkłady przepisywane ręcznie (Krynica i okolice) i nowy, jeszcze nieuruchomiony rozkład MPK Nowy Sącz – same nie trafią do danych, więc tylko ostrzeżenie
try:
    import zrodla_reczne
    for _k, _o in zrodla_reczne.zmiany(): uwaga(_k, _o)
except Exception as e: uwaga('Rozkłady przepisywane ręcznie', 'nie sprawdzono (%s)' % e)
if NSA:
    try:
        for x in ns_get(''):
            if x['id'] > NSA['id'] and not x.get('is_delete'): uwaga('MPK Nowy Sącz', 'przygotowany nowy rozkład (nr %s, od %s) – strona weźmie go, gdy przewoźnik go uruchomi' % (x['id'], x.get('valid_from')))
    except Exception as e: print('MPK Nowy Sącz: lista rozkładów niesprawdzona (%s)' % e)
json.dump({'data': datetime.datetime.now().strftime('%Y-%m-%d %H:%M'), 'uwagi': UWAGI, 'zmiany': UBYTKI, 'z_poprzednich': {k: v[1] for k, v in FAILED.items()}, 'ns': NSA and '%s %s' % (NSA['id'], NSA.get('created_at')),
           'kontrola': {k: {x: y for x, y in v.items() if x not in ('osobliwosci', 's', 'op')} for k, v in KONTROLA.items()}}, open(OUT + '/kontrola.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
write_missing()
try:   # odciski plików dla aplikacji na Androida (pliki.py) – zawsze po ostatniej zmianie w data/
    import pliki; print('Spis plików dla aplikacji:', pliki.build(OUT))
except Exception as e: print('Spis plików dla aplikacji: pominięty (%s)' % e)
shutil.rmtree(SCR, ignore_errors=True)
