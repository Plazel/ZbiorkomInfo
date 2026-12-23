"""Krynica-Zdrój i Muszyna – dni świąteczne i ferie według legend przewoźników (grudzień 2026). Jednorazowo na reczne/*.json:
python3 reczne/narzedzia/km_swieta.py KATALOG_Z_PDF_MPGK   (pliki z https://www.mpgk-krynica.pl/pl/komunikacja-uzdrowiskowa.html)
- MPGK: „f” – nie w ferie i przerwy świąteczne (days bez f), „H” – tylko wtedy (ferie.pdf, days „f”), pozostałe powszednie „wf”;
  godziny zmienione w tabelach przystankowych z 16.02.2026 (weekend 11:00 i 14:25, szkolne 13:35 i 14:35, ferie 13:45);
- RAFATEX: kursy bez „+” nie jeżdżą 26.12, w Poniedziałek Wielkanocny i Boże Ciało; „m” – nie 24 i 31.12.
Dni bez kursów całych linii: reczne/km_dni.json."""
import json, re, subprocess, sys, os
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + '/'; P = sys.argv[1]
K = json.load(open(R + 'krynica_muszyna.json', encoding='utf-8')); D = json.load(open(R + 'km_dodatkowe.json', encoding='utf-8'))
assert not any(t['days'] == 'f' for t in K['trips']), 'już zrobione'
mi = lambda h: int(h[:2]) * 60 + int(h[3:]); hm = lambda m: '%02d:%02d' % divmod(m, 60)
nz = lambda s: re.sub(r'[^a-ząćęłńóśźż0-9]', '', s.lower().replace('krynica-zdrój', '').replace('ul.', '').replace('ul ', '')).replace('osiedle1', 'osiedle').replace('czany', 'czarny')
ids = {}
for k, v in K['stops'].items(): ids.setdefault(nz(v[0]), k)
def find(line, days, t0): r = [t for t in K['trips'] if t['line'] == line and t['days'] == days and t['st'][0][1] == t0]; assert len(r) == 1, (line, days, t0, len(r)); return r[0]
def shift(t, d): t['st'] = [[s, hm(mi(h) + d)] for s, h in t['st']]
szk = [find('K5', 'w', x) for x in ('05:40', '07:17', '14:20', '15:05', '06:40', '13:20')]
for t in K['trips']:
    if t['line'][0] == 'K' and t['days'] == 'w' and not any(t is x for x in szk): t['days'] = 'wf'
shift(szk[2], 15); shift(szk[5], 15); shift(find('K1', 'sh', '10:55'), 5); shift(find('K1', 'sh', '14:30'), -5)
# ferie.pdf: dwie tabele, kolumny = kursy
cols = []; n = 0
for l in subprocess.run(['pdftotext', '-layout', P + '/ferie.pdf', '-'], capture_output=True, text=True).stdout.splitlines():
    if re.search(r'SOŁECTWA', l): n += 1
    m = re.match(r'\s*(.+?)\s*/\s*\d+\s*\w?(?=\s|$)', l)
    if not m: continue
    for x in re.finditer(r'\d\d:\d\d', l[m.end():]):
        p = x.start() + m.end(); c = next((c for c in cols if c['n'] == n and abs(c['p'] - p) < 5 and mi(c['st'][-1][1]) <= mi(x[0])), None)
        if c is None: c = {'n': n, 'p': p, 'st': []}; cols.append(c)
        c['p'] = p; name = nz(m[1])
        if name not in ids: print('brak przystanku', m[1]); continue
        c['st'].append([ids[name], x[0]])
for c in cols:
    st = [x for i, x in enumerate(c['st']) if not i or x[0] != c['st'][i - 1][0]]
    if st[0][1] == '13:40': st = [[s, hm(mi(h) + 5)] for s, h in st]
    K['trips'].append({'line': 'K5' if len(st) > 18 else 'K1', 'days': 'f', 'src': 'ferie.pdf', 'st': st}); print('ferie', st[0][1], K['stops'][st[0][0]][0], '→', K['stops'][st[-1][0]][0], st[-1][1], len(st))
plus = {'05:55', '08:35', '11:30', '14:30', '18:45', '04:45', '07:05', '10:05', '13:05', '17:00'}; c = 0
_ns = lambda t: {**K['stops'], **D['stops']}[t['st'][0][0]][0].startswith('Nowy Sącz')   # (11:30 z Nowego Sącza – bez „+”, ze Szczawnika – z „+”)
for t in D['trips']:
    if t['line'] in ('RX', 'RXN') and 'h' in t['days'] and (t['st'][0][1] not in plus or (t['st'][0][1] == '11:30' and _ns(t))): t['nie'] = ['1226', 'W1', 'W60']; c += 1
    if t['line'] == 'R2' and t['st'][0][1] == '17:20': t['nie'] = ['1224', '1231']; c += 1
print('RAFATEX – kursy z wyjątkami:', c, '; kursy weekendowe RX od:', sorted({(t['line'], t['st'][0][1], bool(t.get('nie'))) for t in D['trips'] if t['line'] in ('RX', 'RXN') and 'h' in t['days']}))
for f, o in (('krynica_muszyna.json', K), ('km_dodatkowe.json', D)): json.dump(o, open(R + f, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
