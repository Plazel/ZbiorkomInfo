"""Przystanki o tej samej nazwie pod rząd w kursach zbudowanych danych: python3 t/slupki6.py <katalog z r/ i idx.json> [linie] – liczba kursów i pary słupków"""
import json, sys, os, collections
D = sys.argv[1]; I = json.load(open(D + '/idx.json', encoding='utf-8')); S = I['stops']; C = collections.Counter(); A = 0
for r in I['routes']:
    L = json.load(open(D + '/r/' + r['id'] + '.json', encoding='utf-8'))
    for d in L['dirs']:
        n = collections.Counter(d['prof'][t[1]][0] for x in d.get('dt', []) if x >= 0 for t in d['plans'][x]); A += sum(n.values())
        for p, q in enumerate(d['pats']):
            q = [d['stops'][i][0] for i in q]
            for a, b in {(a, b) for a, b in zip(q, q[1:]) if S[a][0] == S[b][0]}: C[(r['id'], r['n'], S[a][0], str(S[a][1]) + ' ' + a, str(S[b][1]) + ' ' + b)] += n[p]
import signal; signal.signal(signal.SIGPIPE, signal.SIG_DFL)
print('kursy (z datami):', A, '; kursy z dwoma słupkami pod rząd:', sum(C.values())); [print('  ', n, *k) for k, n in C.most_common(14)]
