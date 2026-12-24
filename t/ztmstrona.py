"""Porównanie rozkładu linii na ZbiorkomInfo ze STRONĄ ZTM Gdańsk (ztm.gda.pl/rozklady) kurs po kursie.
python3 t/ztmstrona.py pobierz <katalog pamięci> <linia> <RRRRMMDD> – wszystkie strony przystanków i wszystkie kursy dnia (4 połączenia naraz)
python3 t/ztmstrona.py porownaj <katalog pamięci> <linia> [RRRRMMDD …] – kursy (kierunek, słupki, minuty) z data/ = ze strony; odjazdy ze stron przystanków = z kursów"""
import sys, os, re, json, html, time, collections, datetime, urllib.request, concurrent.futures as cf
H = os.environ.get('KOPIA') or os.path.dirname(os.path.dirname(os.path.abspath(__file__)));   # (KOPIA=katalog z t/kopia.py)
B = 'https://ztm.gda.pl/rozklady/'
def get(u):
    for i in range(5):
        try:
            with urllib.request.urlopen(urllib.request.Request(B + u, headers={'User-Agent': 'Mozilla/5.0'}), timeout=40) as r: return re.sub(r'<!--[\s\S]*?-->', '', r.read().decode('utf-8', 'replace'))
        except Exception as e: err = e; time.sleep(2 * (i + 1))
    raise err
M = lambda s: (int(s[:2]) * 60 + int(s[3:5])) % 1440   # (po północy strona ZTM pisze raz „24:01”, raz „0:01”)
NZ = lambda n: re.sub(r'\s*\(n/ż\)', ' ‡', n) if '(n/ż)' in n else n   # (przystanek na żądanie: „Biwakowa (n/ż) 01” = u nas łapka)
def kurs(u):
    t = get(u); out = []
    for tr in re.findall(r'<tr[^>]*>([\s\S]*?)</tr>', t[t.index('class="kurstab"'):]):
        tm = re.search(r'kurstabTime[^>]*>(?:<div[^>]*>&nbsp;</div>)?\s*(\d\d:\d\d)', tr)
        if tm: nm = html.unescape(re.sub(r'<[^>]+>', '', tr[:tr.index('kurstabTime')].rsplit('<td', 1)[0])).strip(); out.append((nm, M(tm[1])))
    return out
def stop(u):
    t = get(u); no = re.search(r'Numer słupka">\[(\d+)\]', t); k = re.search(r'Kierunek:</div>\s*([^<]*)', t); nm = re.search(r'Przystanek:</div><a[^>]*>([^<]*)</a>\s*<strong>(\w+)', t)
    return {'u': u, 'no': no and no[1], 'kier': k and html.unescape(k[1]).strip(), 'nm': nm and html.unescape(nm[1]).strip() + ' ' + nm[2], 'dep': [(M(a), l, sorted(set(re.sub(r'\s', '', c or '')))) for a, l, c in re.findall(r'<a aria-label="(\d\d:\d\d)[^"]*"[^>]*href="(kurs-[^"]*)">[\s\S]*?</span>(?:<span class="codes">([^<]*)</span>)?</a>', t)]}
def pobierz(D, L, day):
    f = f'{D}/{L}_{day}.json'
    if os.path.exists(f): return
    us = list(dict.fromkeys(re.findall(r'href="(rozklad-[^"]*dzien-%s\.html)"' % day, get(f'linia-{L}-dzien-{day}.html')))); t0 = time.time()
    with cf.ThreadPoolExecutor(4) as ex:
        ST = list(ex.map(stop, us)); K = []; done = set()   # (kierunek strony, słupek, minuta)
        while 1:   # (w każdej rundzie po jednym nieznanym kursie z każdego przystanku, od początku trasy)
            q = {}; 
            for s in ST:
                d = re.match(r'rozklad-[^-]*-\d+-(\d)', s['u'])[1]
                for m, l, c in s['dep']:
                    if (d, s['nm'], m) not in done: q.setdefault(d, []).append((d, s['nm'], m, l))
            if not q: break
            q = [x for v in q.values() for x in v if x[1] == v[0][1]]
            for (d, nm, m, l), rows in zip(q, ex.map(lambda x: kurs(x[3]), q)):
                K.append({'d': d, 'u': l, 'rows': rows}); assert (nm, m) in rows, (l, nm, m, rows[:3])
                for a, b in rows: done.add((d, a, b))
                done.add((d, nm, m))
    json.dump({'stops': ST, 'kursy': K}, open(f, 'w'), ensure_ascii=False); print(L, day, 'przystanki', len(ST), 'kursy', len(K), 'odjazdy', sum(len(s['dep']) for s in ST), round(time.time() - t0), 's')
def nasze(L, day):
    I = json.load(open(H + '/data/index.json', encoding='utf-8')); r = next(x for x in I['routes'] if x['id'] == L); P = json.load(open(f"{H}/data/rp/{r['rp']}.json", encoding='utf-8'))[L] if r.get('rp') else json.load(open(f'{H}/data/r/{L}.json', encoding='utf-8')); S = I['stops']; out = []
    i = (datetime.datetime.strptime(day, '%Y%m%d') - datetime.datetime.strptime(str(P['d0']), '%Y%m%d')).days
    for k, d in enumerate(P['dirs']):
        if d['dt'][i] < 0: continue
        for t in d['plans'][d['dt'][i]]:
            p, m = d['prof'][t[1]][:2]; out.append((k, d['head'], tuple((S[d['stops'][a][0]][0] + (' ‡ ' if d['stops'][a][2] else ' ') + str(S[d['stops'][a][0]][1]), (t[0] + b) % 1440) for a, b in zip(d['pats'][p], m)), t[2] if len(t) > 2 else 0))
    return out
if __name__ == '__main__':
    if sys.argv[1] == 'pobierz': os.makedirs(sys.argv[2], exist_ok=True); pobierz(*sys.argv[2:5])
    else:
        D, L = sys.argv[2:4]
        for day in sys.argv[4:] or sorted(f.split('_')[1][:8] for f in os.listdir(D) if f.startswith(L + '_')):
            Z = json.load(open(f'{D}/{L}_{day}.json')); A = nasze(L, day); head = {s['kier'] for s in Z['stops']}
            hd = {d: collections.Counter(s['kier'] for s in Z['stops'] if re.match(r'rozklad-[^-]*-\d+-(\d)', s['u'])[1] == d).most_common(1)[0][0] for d in {k['d'] for k in Z['kursy']}}
            z = collections.Counter((hd[k['d']], tuple((NZ(x[0]), x[1] % 1440) for x in k['rows'])) for k in Z['kursy']); a = collections.Counter((h, r) for _, h, r, _ in A)
            dz = collections.Counter((hd[re.match(r'rozklad-[^-]*-\d+-(\d)', s['u'])[1]], NZ(s['nm']), m % 1440) for s in Z['stops'] for m, *_ in s['dep']); da = collections.Counter((h, n, m) for _, h, r, _ in A for n, m in r[:-1])
            print(L, day, 'kursy ZTM', sum(z.values()), 'nasze', sum(a.values()), 'identyczne', sum((z & a).values()), '| odjazdy z przystanków ZTM', sum(dz.values()), 'nasze', sum(da.values()), 'wspólne', sum((dz & da).values()), '| kierunki', hd)
            for nm, x in (('tylko ZTM', z - a), ('tylko u nas', a - z)):
                for (h, r), n in sorted(x.items(), key=lambda q: q[0][1][0][1])[:6]: print('   ', nm, '→', h, len(r), r[0], r[1], '…', r[-1])
            for nm, x in (('odjazd tylko ZTM', dz - da), ('odjazd tylko u nas', da - dz)):
                if x: print('   ', nm, sum(x.values()), sorted(x)[:5])
