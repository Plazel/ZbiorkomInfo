#!/usr/bin/env python3
"""Courses of the lines laid exactly onto the OpenStreetMap roads and tram tracks (map matching).

The timetable data's shapes often cut corners or run a few metres beside the street. Each shape is followed piece by
piece (about 1.5 km at a time) through the road graph of drogi.py (OpenFreeMap vector tiles, zoom 14): the cheapest way
from the start to the end of the piece, where every road is dearer the farther it lies from the shape. A piece whose
result strays from the shape (a different street, a detour) keeps its original course.
build.py calls match_all(); results are kept in reczne/dopasowanie_cache.json, so a shape is matched only once.
"""
import collections, hashlib, heapq, json, math, os
import drogi, basemap

Z = drogi.Z
PX = 2 ** Z * 4096                       # tile-pixel grid of drogi.TileRouter (its node coordinates)
COSTS = dict(drogi.COST, transit=1.0, minor=1.05, service=1.3, track=2.5)   # trams (transit) along their tracks too
CHUNK = 1500.0                           # metres of shape per routed piece
CORR = 70.0                              # metres: roads farther from the shape are not used
SOFT = 14.0                              # metres: the cost grows with (distance / SOFT)^2
CONTRA = 6.0                             # cost factor against a one-way street
VERSION = 2                              # (a new way of matching: every shape matched again)
COARSE_SEG = 120.0                       # metres: a shape whose segments are mostly longer is only its stops joined by
                                         # straight lines (Bratislava, Berlin): matched stop to stop, in a wider corridor


def to_px(lat, lon):
    return ((lon + 180) / 360 * PX, (1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * PX)


def to_ll(x, y):
    lon = x / PX * 360 - 180
    lat = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * y / PX))))
    return [round(lat, 6), round(lon, 6)]


RAIL = {'rail': 1.0, 'transit': 1.1}   # trains: along the railway tracks only


class Matcher:
    def __init__(self, bbox, log=print, rail=False):
        # trains: a wider corridor (the railway shapes in the data are often coarse; tracks are few, so no other line is near)
        self.corr, self.soft = (450.0, 90.0) if rail else (CORR, SOFT)
        self.r = drogi.TileRouter(bbox, log=log, costs=RAIL if rail else COSTS)
        # one-way streets: the way along them is cheap, against them dear (not forbidden: bus lanes and tram tracks run
        # against them here and there); so on a road of two carriageways the course keeps to the right one
        adj = self.r.adj
        for a in list(adj):
            for b, cm in list(adj[a].items()):
                if a not in adj[b]: adj[b][a] = (cm[0] * CONTRA, cm[1])
        lat = (bbox[0] + bbox[1]) / 2
        self.mpp = 40075016.686 * math.cos(math.radians(lat)) / PX   # metres per grid unit here

    def match(self, latlon, stops=()):
        """the shape [[lat, lon], …] along the roads, or the shape itself where that fails; stops ([lat, lon]): pieces
        end at them (a train reversing at a station then visits the station instead of cutting the corner)"""
        P = [to_px(*p) for p in latlon]
        if len(P) < 2: return latlon
        # cut into pieces of about CHUNK metres (at shape points)
        cum = [0.0]
        for a, b in zip(P, P[1:]): cum.append(cum[-1] + math.hypot(b[0] - a[0], b[1] - a[1]) * self.mpp)
        if cum[-1] < 30: return latlon
        if is_coarse(latlon): return self._coarse(P)
        n = max(1, round(cum[-1] / CHUNK)); cuts = [0]
        for k in range(1, n):
            t = cum[-1] * k / n; i = min(range(len(cum)), key=lambda j: abs(cum[j] - t))
            if i > cuts[-1] and i < len(P) - 1: cuts.append(i)
        cuts.append(len(P) - 1)
        if stops:   # the shape points nearest to the stops, in order along the shape
            j0 = 0; sc = set(cuts)
            for la, lo in stops:
                q = to_px(la, lo); best = None
                for j in range(j0, len(P)):
                    d = math.hypot(P[j][0] - q[0], P[j][1] - q[1])
                    if best is None or d < best[0]: best = (d, j)
                if best and best[0] * self.mpp < 400: sc.add(best[1]); j0 = best[1]
            cuts = sorted(sc)
        out = []
        for i0, i1 in zip(cuts, cuts[1:]):
            seg = P[i0:i1 + 1]
            got = self._piece(seg, out[-1] if out else None)
            pts = got if got else seg
            out += pts if not out else pts[1:]
        res = [to_ll(x, y) for x, y in out]
        return [[round(a, 5), round(b, 5)] for a, b in drogi.simplify(res, 1.5)]

    def _coarse(self, P):
        """a shape of straight lines between stops: every line on its own, through the roads in a corridor as wide as
        a third of its length (a street bending between two stops still fits), no longer than half again as the line"""
        out = []
        for a, b in zip(P, P[1:]):
            L = math.hypot(b[0] - a[0], b[1] - a[1]) * self.mpp
            got = None
            if L >= 25:
                # first the near way (a street bending a little between the stops), then a wider one (serpentines on a
                # hill, a detour round a block or a one-way loop: up to two and a half times the straight line)
                for corr, soft, ratio in ((min(450.0, max(self.corr, L * .35)), None, (0.9, 1.6)),
                                          (min(900.0, max(300.0, L * .9)), None, (0.9, 2.6))):
                    got = self._piece([a, b], out[-1] if out else None, corr=corr, soft=soft or corr / 2.5, ratio=ratio, chain=True)
                    if got: break
            pts = got if got else [a, b]
            out += pts if not out else pts[1:]
        out = self._despike(out)
        res = [to_ll(x, y) for x, y in out]
        return [[round(a, 5), round(b, 5)] for a, b in drogi.simplify(res, 1.5)]

    def _despike(self, P):
        """out and back again at a stop lying beside the road (the course reaching for its point): the spike cut off"""
        mpp = self.mpp
        def ang(a, b, c):
            v1 = (a[0] - b[0], a[1] - b[1]); v2 = (c[0] - b[0], c[1] - b[1])
            n1 = math.hypot(*v1); n2 = math.hypot(*v2)
            if not n1 or not n2: return 180, 0
            cs = max(-1, min(1, (v1[0] * v2[0] + v1[1] * v2[1]) / (n1 * n2)))
            return math.degrees(math.acos(cs)), min(n1, n2) * mpp
        P = list(P); changed = True
        while changed and len(P) > 2:
            changed = False
            for i in range(1, len(P) - 1):
                g, short = ang(P[i - 1], P[i], P[i + 1])
                if g < 40 and short < 150: del P[i]; changed = True; break
        return P

    def _piece(self, seg, start_at, corr=None, soft=None, ratio=(0.75, 1.3), chain=False):
        # chain: from the road node the last piece ended at, to a road node near the stop (not to the stop's own point
        # beside the road: no out-and-back spikes at every stop)
        mpp = self.mpp; G = 64; CORR, SOFT = corr or self.corr, soft or self.soft
        grid = collections.defaultdict(list)
        for i, (a, b) in enumerate(zip(seg, seg[1:])):
            for gx in range(int(min(a[0], b[0]) - CORR / mpp) // G, int(max(a[0], b[0]) + CORR / mpp) // G + 1):
                for gy in range(int(min(a[1], b[1]) - CORR / mpp) // G, int(max(a[1], b[1]) + CORR / mpp) // G + 1):
                    grid[(gx, gy)].append(i)
        dc = {}

        def dist(q):   # metres from the piece of shape
            v = dc.get(q)
            if v is not None: return v
            best = 1e9
            for i in grid.get((int(q[0]) // G, int(q[1]) // G), ()):
                a, b = seg[i], seg[i + 1]; dx, dy = b[0] - a[0], b[1] - a[1]; l2 = dx * dx + dy * dy
                t = max(0, min(1, ((q[0] - a[0]) * dx + (q[1] - a[1]) * dy) / l2)) if l2 else 0
                d = math.hypot(q[0] - a[0] - t * dx, q[1] - a[1] - t * dy)
                if d < best: best = d
            v = dc[q] = best * mpp; return v

        adj = self.r.adj
        def ends(p, back):
            """graph nodes to begin (or finish) at near point p, with the cost of getting there"""
            ll = to_ll(*p); out = {}
            for d, i, q, t in self.r.nearest(ll, 16):
                a, b, c, ow = self.r.segs[i]
                dm = math.hypot(q[0] - p[0], q[1] - p[1]) * mpp
                if dm > max(35, CORR / 3): continue
                for nd in (a, b):
                    cost = dm * 4 + math.hypot(nd[0] - q[0], nd[1] - q[1]) * mpp * c
                    if nd in adj and cost < out.get(nd, (1e18,))[0]: out[nd] = (cost, q)
            return out
        A = {tuple(start_at): (0.0, tuple(start_at))} if chain and start_at is not None and tuple(start_at) in adj else ends(start_at or seg[0], False)
        B = ends(seg[-1], True)
        if not A or not B: return None
        best = {nd: v[0] for nd, v in A.items()}; prev = {}
        h = [(v[0], nd) for nd, v in A.items()]; heapq.heapify(h); done = set(); found = None
        length = sum(math.hypot(b[0] - a[0], b[1] - a[1]) for a, b in zip(seg, seg[1:])) * mpp
        while h:
            c0, nd = heapq.heappop(h)
            if nd in done: continue
            done.add(nd)
            if nd in B:
                tot = c0 + B[nd][0]
                if found is None or tot < found[0]: found = (tot, nd)
            if found and c0 > found[0]: break
            if c0 > length * 8 + 2000: break
            for m, (cost, metres) in adj[nd].items():
                mid = ((nd[0] + m[0]) / 2, (nd[1] + m[1]) / 2)
                dmid = max(dist(m), dist(mid))
                if dmid > CORR: continue
                nc = c0 + cost * (1 + (dmid / SOFT) ** 2)
                if nc < best.get(m, 1e18): best[m] = nc; prev[m] = nd; heapq.heappush(h, (nc, m))
        if not found: return None
        nd = found[1]; path = [nd]
        while nd in prev: nd = prev[nd]; path.append(nd)
        path.reverse()
        if chain:
            pts = ([tuple(start_at)] if start_at is not None and tuple(start_at) != tuple(path[0]) else []) + [tuple(x) for x in path]
            if len(pts) < 2: pts = [A[path[0]][1], tuple(path[0])] if start_at is None else [tuple(start_at), tuple(path[-1])]
        else:
            pts = [start_at or A[path[0]][1]] + [tuple(x) for x in path] + [B[path[-1]][1]]
            if start_at: pts[0] = start_at
        # sanity: about as long as the shape, and close to it all the way
        ml = sum(math.hypot(b[0] - a[0], b[1] - a[1]) for a, b in zip(pts, pts[1:])) * mpp
        if not (ratio[0] * length - 40 <= ml <= ratio[1] * length + 60): return None
        dens = []
        for a, b in zip(pts, pts[1:]):
            k = max(1, int(math.hypot(b[0] - a[0], b[1] - a[1]) * mpp / 15))
            dens += [(a[0] + (b[0] - a[0]) * j / k, a[1] + (b[1] - a[1]) * j / k) for j in range(k)]
        far = [dist(q) for q in dens]
        if far and (max(far) > CORR or (corr is None and sum(far) / len(far) > max(22, SOFT * 1.5))): return None
        return pts


def is_coarse(latlon):
    """mostly long straight segments: the feed's shape is only its stops joined"""
    if len(latlon) < 3: return False
    d = lambda a, b: math.hypot((a[0] - b[0]) * 111200, (a[1] - b[1]) * 111200 * math.cos(math.radians(a[0])))
    seg = sorted(d(a, b) for a, b in zip(latlon, latlon[1:]))
    return seg[len(seg) // 2] > COARSE_SEG


CACHE_MAX = 80_000_000                   # bajtów: GitHub odrzuca pliki > 100 MB (a z nimi cały zapis nowych rozkładów)


def pack(pts):
    """przebieg jako krótki napis: różnice między kolejnymi punktami (zapis „polyline”, 6 miejsc po przecinku) – bez strat"""
    out = []; py = px = 0
    for lat, lon in pts:
        y, x = round(lat * 1e6), round(lon * 1e6)
        for v in (y - py, x - px):
            v = ~(v << 1) if v < 0 else v << 1
            while v >= 32: out.append(chr((32 | (v & 31)) + 63)); v >>= 5
            out.append(chr(v + 63))
        py, px = y, x
    return ''.join(out)


def unpack(s):
    if not isinstance(s, str): return s          # (dawny zapis: lista punktów)
    vals = []; r = sh = 0
    for ch in s:
        b = ord(ch) - 63; r |= (b & 31) << sh; sh += 5
        if b < 32: vals.append(~(r >> 1) if r & 1 else r >> 1); r = sh = 0
    out = []; y = x = 0
    for i in range(0, len(vals), 2):
        y += vals[i]; x += vals[i + 1]; out.append([y / 1e6, x / 1e6])
    return out


def save_cache(cache, path, used=(), limit=None, log=print):
    """jeden przebieg w wierszu (mała różnica w repozytorium); plik za duży – zostają tylko przebiegi z tego budowania"""
    limit = limit or CACHE_MAX
    enc = lambda c: '{\n' + ',\n'.join('%s:%s' % (json.dumps(k), json.dumps(v if isinstance(v, str) else pack(v))) for k, v in c.items()) + '\n}\n'
    s = enc(cache)
    if len(s) > limit:
        n = len(cache); s = enc({k: v for k, v in cache.items() if k in used})
        log('Pamięć dopasowania: %d wpisów to za dużo, zostają używane teraz' % n)
    with open(path + '.tmp', 'w', encoding='utf-8') as f: f.write(s)
    os.replace(path + '.tmp', path)


def match_all(shapes, keys, area_of, cache_path, log=print):
    """shapes: {key: [[lat, lon], …]}; matches those in keys, one road graph per area (area_of(key)); in place"""
    cache = json.load(open(cache_path, encoding='utf-8')) if os.path.exists(cache_path) else {}
    h = lambda pts: hashlib.md5((json.dumps(pts) + ('|v%d' % VERSION if VERSION > 1 else '') + ('|c2' if is_coarse(pts) else '')).encode()).hexdigest()[:16]
    todo = collections.defaultdict(list); done = 0; used = set()
    for k in keys:
        pts = shapes.get(k)
        if not pts or len(pts) < 2: continue
        hk = h(pts); used.add(hk); c = cache.get(hk)
        if c: shapes[k] = unpack(c); done += 1
        else: todo[area_of(k)].append(k)
    for area, ks in todo.items():
        lats = [p[0] for k in ks for p in shapes[k]]; lons = [p[1] for k in ks for p in shapes[k]]
        try: M = Matcher((min(lats) - .01, max(lats) + .01, min(lons) - .015, max(lons) + .015), log=lambda m: log(area + ', ' + m))
        except Exception as e: log('%s: dopasowanie pominięte (%s)' % (area, e)); continue
        for j, k in enumerate(ks):
            src = shapes[k]
            try: res = M.match(src)
            except Exception as e: log('  %s: %s' % (k, e)); res = src
            cache[h(src)] = pack(res); shapes[k] = res
            if j % 200 == 199: log('%s: %d / %d kształtów' % (area, j + 1, len(ks)))
        save_cache(cache, cache_path, used, log=log)
        log('%s: dopasowano %d kształtów do dróg' % (area, len(ks)))
    log('Dopasowanie do dróg: %d z pamięci, %d nowych' % (done, sum(len(v) for v in todo.values())))
