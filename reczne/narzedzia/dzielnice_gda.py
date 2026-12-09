"""Ulice Gdańska w dzielnicach – z „Gdańskie dzielnice – tu mieszkam, tu działam” (Urząd Miejski w Gdańsku, 2018; rozdział
„Spis ulic w dzielnicy” w każdym z 35 plików www.gdansk.pl/download/2018-12/119497.pdf … 119531.pdf).
Wynik: data/dzielnice_gda.json – {"ULICA (wielkimi, bez imion)": ["Dzielnica", …]} (ulica w kilku dzielnicach – kilka, wg numerów).
Użycie: python3 dzielnice_gda.py <katalog z plikami .txt z pdftotext -layout> <wyjście.json>"""
import re, sys, os, json, glob, collections

NAMES = {'ANIOŁKI': 'Aniołki', 'BRĘTOWO': 'Brętowo', 'BRZEŹNO': 'Brzeźno', 'CHEŁM': 'Chełm', 'JASIEŃ': 'Jasień', 'KOKOSZKI': 'Kokoszki',
         'KRAKOWIEC-GÓRKIZACHODNIE': 'Krakowiec-Górki Zachodnie', 'LETNICA': 'Letnica', 'MATARNIA': 'Matarnia', 'MŁYNISKA': 'Młyniska',
         'NOWYPORT': 'Nowy Port', 'OLIWA': 'Oliwa', 'OLSZYNKA': 'Olszynka', 'ORUNIAGÓRNA–GDAŃSKPOŁUDNIE': 'Orunia Górna-Gdańsk Południe',
         'ORUNIA–ŚW.WOJCIECH–LIPCE': 'Orunia-Św. Wojciech-Lipce', 'OSOWA': 'Osowa', 'PIECKI-MIGOWO': 'Piecki-Migowo', 'PRZERÓBKA': 'Przeróbka',
         'PRZYMORZEMAŁE': 'Przymorze Małe', 'PRZYMORZEWIELKIE': 'Przymorze Wielkie', 'RUDNIKI': 'Rudniki', 'SIEDLCE': 'Siedlce',
         'ŚRÓDMIEŚCIE': 'Śródmieście', 'STOGI': 'Stogi', 'STRZYŻA': 'Strzyża', 'SUCHANINO': 'Suchanino', 'UJEŚCISKO-ŁOSTOWICE': 'Ujeścisko-Łostowice',
         'VIIDWÓR': 'VII Dwór', 'WRZESZCZDOLNY': 'Wrzeszcz Dolny', 'WRZESZCZGÓRNY': 'Wrzeszcz Górny', 'WYSPASOBIESZEWSKA': 'Wyspa Sobieszewska',
         'WZGÓRZEMICKIEWICZA': 'Wzgórze Mickiewicza', 'ŻABIANKA-WEJHERA-JELITKOWO-TYSIĄCLECIA': 'Żabianka-Wejhera-Jelitkowo-Tysiąclecia',
         'ZASPA–MŁYNIEC': 'Zaspa-Młyniec', 'ZASPA–ROZSTAJE': 'Zaspa-Rozstaje'}
UP = 'A-ZĄĆĘŁŃÓŚŹŻ'


def key(s):
    """ULICA bez imion i dopisków: 'Józefa Ignacego Kraszewskiego' → 'KRASZEWSKIEGO' (sam ostatni wyraz też jest kluczem)"""
    s = re.sub(r'\s+', ' ', s.upper().replace('.', '. ')).strip()
    s = re.sub(r'^(UL\.|ULICA|AL\.|ALEJA|ALEJE|PL\.|PLAC|OS\.|OSIEDLE|SKWER|RONDO IM\. |RONDO)\s*', '', s)
    return s.strip()


def parse(txt):
    """pozycje spisu zaczynają się od punktora (znak U+F09E w tekście z pdftotext -layout); fragment wiersza bez punktora to ciąg
    dalszy pozycji z tej samej kolumny – nazwa przeniesiona do następnego wiersza albo dopisek o numerach"""
    lines = txt.replace('\x0c', '').split('\n')
    i = [k for k, l in enumerate(lines) if l.strip() == 'Spis ulic w dzielnicy'][-1]
    cols = {}; order = []
    for l in lines[i + 1:]:
        if 'Rys historyczny' in l or 'Placówki' in l or 'Szkoły' in l: break
        if 'GDAŃSKIE DZIELNICE' in l: continue   # (nagłówek następnej strony – spis bywa na kilku stronach)
        fr = []
        for m in re.finditer(r'\S(?:.*?\S)?(?=\s{3,}|$)', l.replace('\x07', ' ')):
            f, x = m.group(0), m.start(); cut = [k for k, ch in enumerate(f) if ch == '\uf09e' and k > 0]   # (punktor tuż za dopiskiem)
            for a, b in zip([0] + cut, cut + [len(f)]):
                if f[a:b].strip(): fr.append((f[a:b].strip(), x + a))
        for f, x in fr:
            if f.startswith(''):
                c = min(cols, key=lambda q: abs(q - x)) if cols and min(abs(q - x) for q in cols) < 6 else x
                it = {'t': f[1:].strip()}; cols.setdefault(c, []).append(it); order.append(it)
            elif cols:
                c = max([q for q in cols if q <= x + 2] or [min(cols)]); cols[c][-1]['t'] += ' ' + f.strip()
    res = []
    for it in order:
        t = re.sub(r'^([%s])\s{1,3}(?=[%s])' % (UP, UP), r'\1', it['t']).replace(' im. ', ' IM. ')
        m = re.match(r"[%s0-9][%s0-9\.\-' ]*" % (UP, UP), t)
        if not m: continue
        name = re.sub(r'\s+', ' ', re.sub(r'\s+[A-Z]$', '', m.group(0).strip())).strip()
        for dz in NAMES.values():   # (stopka strony z nazwą dzielnicy doklejona do ostatniej pozycji)
            if name.endswith(' ' + dz.upper()): name = name[:-len(dz) - 1].strip()
        if name and name not in [n.upper() for n in NAMES.values()]: res.append(name)
    return res


if __name__ == '__main__':
    d, outp = sys.argv[1], sys.argv[2]; M = collections.defaultdict(list)
    for f in sorted(glob.glob(os.path.join(d, '*.txt'))):
        t = open(f, encoding='utf-8').read()
        if 'Spis ulic w dzielnicy' not in t: continue
        head = re.sub(r'\s+', '', next(l for l in t.split('\n')[:40] if l.strip() and 'Gdańskie' not in l and 'dzielnice' not in l and 'tu mieszkam' not in l))
        dz = NAMES.get(head) or NAMES.get(head.replace(' ', ''))
        if not dz: print('?', f, head); continue
        for s in parse(t):
            k = key(s)
            if not k: continue
            if dz not in M[k]: M[k].append(dz)
    json.dump(M, open(outp, 'w', encoding='utf-8'), ensure_ascii=False, sort_keys=True, separators=(',', ':'))
    print(len(M), 'ulic')
