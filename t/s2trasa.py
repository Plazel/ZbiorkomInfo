"""S2 w Trójmieście – trasa podstawowa to cała linia Gdańsk Wrzeszcz – Gdańsk Osowa – Gdynia Główna, choć pociągi kończą bieg w Osowej (przesiadka):
  python3 -I t/s2trasa.py KATALOG_DATA [KATALOG_DATA_SPRZED_ZMIANY]
Sprawdza plik linii, indeks i mapę; z drugim katalogiem: kursy S2 (przystanek, słupek i minuta) bez zmian, a pozostałe linie identyczne."""
import json, os, sys
A = sys.argv[1]; B = sys.argv[2] if len(sys.argv) > 2 else None; zle = 0
def J(k, f): return json.load(open(os.path.join(k, f), encoding='utf-8'))
def linie(k): return {i: L for f in sorted(os.listdir(k + '/rp')) for i, L in J(k, 'rp/' + f).items()}
def ok(co, war, opis=''):
    global zle
    zle += not war; print('ok ' if war else 'ŹLE', co, opis)
def kursy(L):
    """{(data, kierunek): kursy – przystanki, minuty, perony}, niezależnie od numeracji przebiegów"""
    out = {}
    for d in L['dirs']:
        for i, x in enumerate(d['dt']):
            out[(i, d['d'])] = sorted((t[0], [d['stops'][k][0] for k in d['pats'][d['prof'][t[1]][0]]], d['prof'][t[1]][1:]) for t in d['plans'][x]) if x >= 0 else None
    return out
X = J(A, 'index.json'); S = X['stops']; r = next(r for r in X['routes'] if r['id'] == 'kS2'); LA = linie(A); L = LA['kS2']; M = J(A, 'map.json')['routes']['kS2']
nm = lambda s: S[s][0]; T = [['Gdańsk Wrzeszcz', 'Gdańsk Osowa', 'Gdynia Główna'], ['Gdynia Główna', 'Gdańsk Osowa', 'Gdańsk Wrzeszcz']]
ok('krańce w indeksie', r['ends'] == [T[0][0], T[0][2]], r['ends'])
for d, t in zip(L['dirs'], T):
    N = [nm(d['stops'][i][0]) for i in d['pats'][0]]
    ok('kierunek ' + d['head'], [N[0], N[-1]] == [t[0], t[2]] and t[1] in N[1:-1] and len(N) == 14 and len(set(N)) == 14, ' – '.join(N))
    ok('  przystanki trasy podstawowej bez wcięcia', all(not d['stops'][i][1] for i in d['pats'][0]), 'wariantowe: ' + ', '.join(nm(s[0]) for s in d['stops'] if s[1]))
    ok('  pociąg kończący w Osowej bez uwagi', not any('Osowa' in u for u in d['tnotes']), sorted(set(d['tnotes'])))
    ile = sum(d['prof'][t_[1]][0] == 0 for p in d['plans'] for t_ in p)
    print('    części:', d.get('cz'), '· kursy całą trasą (we wszystkich planach):', ile)
for D, t in zip(M['d'], T): ok('mapa: trasa podstawowa', [nm(D[0]), nm(D[-1])] == [t[0], t[2]] and len(D) == 14)
ok('mapa: Osowa nie jest krańcem wariantu', 'Gdańsk Osowa' not in [nm(s) for s in M['ve']], [nm(s) for s in M['ve']])
print('    warianty na mapie:', [(e['d'], e['m'], e['n'], nm(e['s'][0]) + ' – ' + nm(e['s'][-1]), M['lt'][e['l']] if e['l'] >= 0 else '') for e in M['vr']])
if B:
    LB = linie(B); KA, KB = kursy(L), kursy(LB['kS2'])
    ok('kursy S2 bez zmian', KA == KB, '%d kursów' % sum(len(v or ()) for v in KA.values()))
    roz = [i for i in sorted(set(LA) | set(LB)) if i != 'kS2' and LA.get(i) != LB.get(i)]; ok('pozostałe linie identyczne', not roz, '%d linii; różne: %s' % (len(LA) - 1, roz[:12]))
    P, Q = ({q['id']: q for q in J(k, 'index.json')['routes']} for k in (A, B)); roz = [i for i in P if i != 'kS2' and P[i] != Q.get(i)]; ok('indeks pozostałych linii', not roz, roz[:12])
    P, Q = (J(k, 'map.json')['routes'] for k in (A, B)); roz = [i for i in P if i != 'kS2' and P[i] != Q.get(i)]; ok('mapa pozostałych linii', not roz, roz[:12])
print('niezaliczone:', zle)
