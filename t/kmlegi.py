"""Przebiegi linii Krynicy, Muszyny i okolic (reczne/krynica_muszyna.json, km_dodatkowe.json): każda para kolejnych przystanków każdego kursu musi mieć odcinek („legs”), który zaczyna się
i kończy przy swoich przystankach i którego długość zgadza się z czasem jazdy z rozkładu; do tego przystanki, przez które trasa zawraca (źle umieszczony przystanek).
python3 -I t/kmlegi.py  → „niezaliczone: 0”"""
import json, os, math, sys, collections
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
K = math.cos(math.radians(49.4))
def dist(a, b): return math.hypot((a[0] - b[0]) * 111320, (a[1] - b[1]) * 111320 * K)
F = [json.load(open(os.path.join(R, 'reczne', f), encoding='utf-8')) for f in ('krynica_muszyna.json', 'km_dodatkowe.json')]
pos, name, legs = {}, {}, {}
for D in F:
    for k, v in D['stops'].items(): pos.setdefault(k, (v[2], v[3])); name.setdefault(k, ' '.join(x for x in v[:2] if x))
    for k, v in (D.get('legs') or {}).items(): legs.setdefault(k, v)
def tm(s): h, m = s.split(':')[:2]; return int(h) * 60 + int(m)
para = collections.defaultdict(list)
for D in F:
    for t in D['trips']:
        s = t['st']
        for a, b in zip(s, s[1:]):
            if a[0] in pos and b[0] in pos: para[a[0], b[0]].append((tm(b[1]) - tm(a[1]), t['line']))
zle = 0
for (a, b), v in sorted(para.items()):
    L = legs.get('%s %s' % (a, b)) or (legs.get('%s %s' % (b, a)) or [])[::-1]; t = max(x for x, _ in v); d = dist(pos[a], pos[b]); ln = '/'.join(sorted({l for _, l in v})); op = '%s → %s (%s)' % (name[a], name[b], ln); u = []
    if d < 40: continue
    if not L or len(L) < 2: print('  bez odcinka: %s %.0f m [%s %s]' % (op, d, a, b)); zle += d > 250; continue
    if dist(L[0], pos[a]) > 60: u.append('początek %.0f m od przystanku' % dist(L[0], pos[a]))
    if dist(L[-1], pos[b]) > 60: u.append('koniec %.0f m od przystanku' % dist(L[-1], pos[b]))
    g = sum(dist(x, y) for x, y in zip(L, L[1:])); vk = g / 1000 / ((t + 1) / 60)
    if vk > 75: u.append('%.1f km w %d min' % (g / 1000, t))
    if g > 3 * d + 700: u.append('objazd: %.0f m, w linii prostej %.0f m' % (g, d))
    if u: zle += 1; print('  %s [%s %s]: %s' % (op, a, b, '; '.join(u)))
print('par: %d, niezaliczone: %d' % (len(para), zle))
