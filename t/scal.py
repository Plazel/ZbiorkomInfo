"""Kolejność przystanków wariantów na liście linii: merge_variants z build.py na wszystkich liniach data/rp, stara i nowa.
python3 t/scal.py [id linii,…] → liczba kierunków z inną kolejnością, kursy „wstecz” na liście (nie może przybyć), wypis wybranych linii"""
import ast, collections, glob, json, os, sys
H = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); src = open(H + '/build.py', encoding='utf-8').read(); STOPS = {}
exec(next(ast.get_source_segment(src, n) for n in ast.parse(src).body if getattr(n, 'name', '') == 'merge_variants'))
def old(merged, pats, _):
    for p in pats:
        pending = []; last = -1
        for sid in p:
            if sid in merged:
                idx = merged.index(sid)
                if pending:
                    if last >= 0 and idx < last: idx = last + 1
                    for j, x in enumerate(pending): merged.insert(idx + j, x)
                    idx += len(pending); pending = []
                last = idx
            else: pending.append(sid)
        for j, x in enumerate(pending): merged.insert(last + 1 + j, x)
for f in glob.glob(H + '/data/ix/*.json'):
    for k, v in json.load(open(f)).get('stops', {}).items(): STOPS[k] = v
def back(m, pats):   # pary kolejnych przystanków kursu, które na liście idą wstecz
    n = 0
    for p in pats:
        at = -1
        for s in p:
            i = next((i for i in range(at + 1, len(m)) if m[i] == s), None)
            if i is None: n += 1; at = m.index(s)
            else: at = i
    return n
show = set(sys.argv[1].split(',')) if len(sys.argv) > 1 else set(); N = D = 0; B = [0, 0]; worse = []; ex = []
for f in sorted(glob.glob(H + '/data/rp/*.json')):
    for i, d in json.load(open(f)).items():
        for x in d.get('dirs') or []:
            if x.get('seg') is not None: continue
            P = [[x['stops'][j][0] for j in p] for p in x['pats']]
            if any(s not in STOPS for p in P for s in p): continue
            a = list(P[0]); b = list(P[0]); old(a, P[1:], 0); merge_variants(b, P[1:], set(P[0])); N += 1
            assert collections.Counter(a) == collections.Counter(b), (i, x['d'])
            ba, bb = back(a, P), back(b, P); B[0] += ba; B[1] += bb
            if a != b: D += 1; ex.append(i + '/' + x['d'])
            if bb > ba: worse.append((i, x['d'], ba, bb))
            if i in show: print(i, x['d'], x['head'], '\n  stara:', ' · '.join(STOPS[s][0] + ' ' + STOPS[s][1] for s in a), '\n  nowa: ', ' · '.join(STOPS[s][0] + ' ' + STOPS[s][1] for s in b))
print('kierunków', N, 'inna kolejność', D, '| wstecz: stara', B[0], 'nowa', B[1], '| gorzej:', len(worse), worse[:12]); print(ex[::max(1, len(ex) // 25)])
