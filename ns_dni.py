"""MPK Nowy Sącz: dopiski kursów, które zmieniają, KIEDY i DOKĄD kurs jeździ („Kursuje tylko w Piątek”, „Nie kursuje w dniu 24.12 (Wigilia)”,
„W okresie 1.12 - 28.02 kursuje z pominięciem przystanków: Majdan, Majdan - pętla.”). Serwis rozkładów podaje je dwoma sposobami:
 – `legends` wariantu: `id` = numer kursu;
 – `comments` linii: kierunek, rodzaj dnia i `col` = który z kolei kurs tego dnia (od 0, według godziny odjazdu).
Dopiski o trasie („Kurs skrócony do …”, „Kurs przez …”) są już w przystankach kursu. Dopisek o dniach, którego nie umiemy odczytać, trafia do uwag
kontroli (data/kontrola.json), a kurs zostaje bez zmian."""
import datetime, re
D = lambda s: datetime.date(int(s[:4]), int(s[4:6]), int(s[6:]))
MIES = ['stycz', 'lut', 'mar', 'kwie', 'maj', 'czerw', 'lip', 'sierp', 'wrze', 'paźdz', 'listop', 'grud']
DNI = [r'poniedział', r'wtor', r'śro?d', r'czwart', r'piąt', r'sobot', r'niedziel']
_DATA = r'(\d{1,2})\s*(?:\.\s*(\d{1,2})(?!\d)|\s(%s)\w*)(?:\s*\.?\s*(20\d\d))?' % '|'.join(MIES)


def _daty(t):
    out = []
    for d, m, mm, y in re.findall(_DATA, t):
        m = int(m) if m else MIES.index(mm) + 1
        if 1 <= m <= 12 and 1 <= int(d) <= 31: out.append((y, '%02d%02d' % (m, int(d))))
    return out


def regula(tekst, szkola=None):
    """(rodzaj, warunek(data), przystanki): rodzaj „nie” – w te dni nie kursuje, „tylko” – kursuje tylko wtedy, „bez” – wtedy omija przystanki;
    None – dopisek nie mówi o dniach; '?' – mówi, ale nie wiadomo co"""
    t = ' '.join(tekst.lower().replace('–', '-').split())
    if re.match(r'kurs (skróc|wydłuż|przez|z pomin|do |omija)', t) and not re.search(r'\d\.\s?\d|okresie|feri|wakac|od dnia', t): return None   # (o trasie: „Kurs przez ul. Kolejową do 29 Listopada” – ulica)
    t = re.sub(r'\b(\d{1,2})(\s*(?:i|oraz|,)\s*)(\d{1,2})(\s*\.\s*\d{1,2}|\s(?:%s)\w*)' % '|'.join(MIES), r'\1\4\2\3\4', t)   # („24 i 31 grudnia”)
    D_ = _daty(t); W = [i for i, w in enumerate(DNI) if re.search(r'\b' + w, t)]
    if not D_ and not W and not re.search(r'szkoln|feri|wakac|świ[ąę]t(?!okrz)|wigili|sylwest|okresie', re.sub(r'\([^)]*\)', '', t)): return None
    m = re.match(r'(nie kursuje|kursuje (?:tylko|wyłącznie)|kursuje|(?:w okresie|od) .{4,40}? (?:nie )?kursuje)\b', t)
    if not m: return '?' if D_ or 'kursuj' in t else None   # („Kurs przez Kamionkę …” – o trasie)
    g = m.group(1); prz = None
    if 'z pominięciem przystank' in t:
        prz = [' '.join(x.split()) for x in re.split(r',|;', re.sub(r'\s+', ' ', tekst).split(':', 1)[1].strip().rstrip('.'))] if ':' in tekst else None
        if not prz: return '?'
    elif re.search(r'pominięci|omija|przez|skrócon|wydłużon|do przystank', t): return '?'
    lata = {y for y, _ in D_ if y}
    if re.search(r'\d\s*\.?\s*(?:20\d\d)?\s*(?:-|do)\s*\d', t) and len(D_) == 2:   # okres „1.12 - 28.02”
        (ya, a), (yb, b) = D_; b = '0229' if b == '0228' else b
        if ya or yb: ya, yb = ya or yb, yb or ya; war = lambda s: ya + a <= s <= yb + b
        else: war = (lambda s: a <= s[4:] <= b) if a <= b else (lambda s: s[4:] >= a or s[4:] <= b)
    elif D_ and not W: war = lambda s: any((not y or y == s[:4]) and s[4:] == x for y, x in D_)
    elif W and not D_ and not re.search(r'szkoln|feri|wakac|świąt|okresie', t): war = lambda s: D(s).weekday() in W
    elif szkola and re.search(r'w dni nauki szkolnej', t) and not D_ and not W: war = szkola
    else: return '?'
    if prz: return ('bez', war, prz) if not g.startswith('nie') else '?'
    return ('nie' if 'nie kursuje' in g else 'tylko', war, None)


def dopiski(L, szkola=None):
    """{numer kursu: [reguła]}, [dopiski nieodczytane albo bez kursu]; L – dane linii z serwisu (/line/<id>)"""
    kursy = {r['id']: r for v in L.get('variants', []) for r in v.get('runs', [])}; R = {}; uw = set(); W = {'week': 'is_monday', 'saturday': 'is_saturday', 'sunday': 'is_sunday'}
    def dodaj(i, txt):
        q = regula(txt, szkola)
        if q == '?': uw.add('nieodczytany dopisek „%s”' % ' '.join(txt.split()))
        elif q and not any(x[0] == txt for x in R.get(i, ())): R.setdefault(i, []).append((txt, q))
    for v in L.get('variants', []):
        for l in v.get('legends') or []:
            if l.get('desc') and l['id'] in kursy: dodaj(l['id'], l['desc'])
    for c in L.get('comments') or []:
        txt = (c.get('comment') or {}).get('content') or ''
        if not txt or regula(txt, szkola) is None: continue
        S = sorted((r for r in kursy.values() if r.get('direction') == c['direction'] and r.get(W.get(c['day_of_week'], ''))), key=lambda r: r['start_time']); i = c['col']
        if (c.get('row') or -1) == -1 and 0 <= i < len(S): dodaj(S[i]['id'], txt)
        else: uw.add('dopisek „%s” bez kursu (kolumna %s)' % (' '.join(txt.split()), i))
    return {i: [q for _, q in v] for i, v in R.items()}, sorted(uw)


def zastosuj(regs, dd, rows, nazwa):
    """przystanki kursu w dniu dd (None – nie jeździ); rows: [(słupek, …)], nazwa(słupek) – nazwa przystanku"""
    for r, war, prz in regs or ():
        w = war(dd)
        if r == 'nie' and w or r == 'tylko' and not w: return None
        if r == 'bez' and w:
            zb = {re.sub(r'\W', '', x.lower()) for x in prz}; rows = [x for x in rows if re.sub(r'\W', '', nazwa(x[0]).lower()) not in zb]
    return rows


def zmiany(Z, linie, uwaga):
    """zapowiedziane zmiany (reczne/ns_zmiany.json) -> ({zlikwidowana linia: od dnia}, {linia bez nowych godzin: od dnia}); linie – numery w pobranym rozkładzie.
    Gdy nie ma w nim już żadnej ze zlikwidowanych linii, przewoźnik uruchomił nowy rozkład – nic nie zmieniać"""
    konc, przew = {}, {}
    for z in Z['zmiany']:
        if not set(z['koniec']) & linie: uwaga('MPK Nowy Sącz', 'nowy rozkład od %s już działa – wpis w reczne/ns_zmiany.json można usunąć' % z['od']); continue
        konc.update({n: z['od'] for n in z['koniec']}); przew.update({n: z['od'] for n in z['przewidywane']})
        uwaga('MPK Nowy Sącz', 'od %s linie %s zlikwidowane, a %s z rozkładem przewidywanym – przewoźnik nie uruchomił jeszcze nowego rozkładu' % (z['od'], ', '.join(z['koniec']), ', '.join(z['przewidywane'])))
    return konc, przew
