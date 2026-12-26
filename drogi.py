"""Road routes between stops, for lines whose data has no street geometry (Krynica-Zdrój, Muszyna, Nowy Sącz).

The roads come from OpenStreetMap, as the OpenFreeMap vector tiles at zoom 14 (the same source as the map background),
and are turned into a graph here; a route is the shortest by distance, main roads preferred, one-way streets respected.
"""
import json, math, heapq, collections, concurrent.futures
import basemap   # tile download and decoding

Z = 14
K = math.cos(math.radians(49.5))   # southern Poland; distances only need to be roughly right
# cost per metre by road class (paths, railways and the like are left out)
COST = {'motorway': 1.0, 'trunk': 1.0, 'primary': 1.0, 'secondary': 1.0, 'tertiary': 1.05, 'busway': 1.0, 'bus_guideway': 1.0,
        'minor': 1.25, 'service': 1.8, 'track': 4.0, 'raceway': 6.0}
# where that finds only a long detour: field and forest roads too (some village roads are mapped as tracks)
COST_RELAXED = dict(COST, track=1.3, path=2.5)


def dist(a, b):   # metres between [lat, lon] points
    return math.hypot((a[0] - b[0]) * 111320, (a[1] - b[1]) * 111320 * K)


def simplify(pts, eps=4.0):
    """Douglas–Peucker in metres"""
    if len(pts) < 3: return pts
    keep = [False] * len(pts); keep[0] = keep[-1] = True; st = [(0, len(pts) - 1)]
    while st:
        i0, i1 = st.pop(); a, b = pts[i0], pts[i1]
        ax, ay, bx, by = a[1] * K * 111320, a[0] * 111320, b[1] * K * 111320, b[0] * 111320
        dx, dy = bx - ax, by - ay; l2 = dx * dx + dy * dy; dm, im = 0, None
        for i in range(i0 + 1, i1):
            px, py = pts[i][1] * K * 111320 - ax, pts[i][0] * 111320 - ay
            t = max(0, min(1, (px * dx + py * dy) / l2)) if l2 else 0
            d = math.hypot(px - t * dx, py - t * dy)
            if d > dm: dm, im = d, i
        if im is not None and dm > eps: keep[im] = True; st += [(i0, im), (im, i1)]
    return [p for p, k in zip(pts, keep) if k]


class TileRouter:
    """road graph of an area from the zoom-14 vector tiles; nodes are points of the global tile-pixel grid"""
    def __init__(self, bbox, log=print, costs=COST):
        self.bbox = bbox
        tj = json.loads(basemap.fetch(basemap.TILEJSON)); url = tj['tiles'][0]
        x0, y1 = basemap.tile_of(bbox[0], bbox[2], Z); x1, y0 = basemap.tile_of(bbox[1], bbox[3], Z)
        jobs = [(x, y) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1)]
        log('drogi: %d kafelków' % len(jobs))
        def one(j):
            for _ in range(4):
                try: return j, basemap.decode_tile(basemap.fetch(url.replace('{z}', str(Z)).replace('{x}', str(j[0])).replace('{y}', str(j[1]))), {'transportation'})
                except Exception as e: err = e
            log('  kafelek %s pominięty: %s' % (j, err)); return j, {}
        self.adj = collections.defaultdict(dict)   # node -> {node: (cost, metres)}
        self.ll = {}
        self.rings = []   # (środki rond – do sprawdzenia starszych przebiegów)
        lines = []
        with concurrent.futures.ThreadPoolExecutor(6) as ex:
            for (tx, ty), L in ex.map(one, jobs):
                for props, typ, parts, ext in L.get('transportation', []):
                    c = costs.get('%s:%s' % (props.get('class'), props.get('subclass'))) or costs.get(props.get('class'))   # (np. 'transit:subway' osobno od 'transit')
                    if typ != 2 or c is None: continue
                    ow = props.get('oneway') or 0
                    for part in parts:
                        nodes = [(round((tx + px / ext) * 4096), round((ty + py / ext) * 4096)) for px, py in part]
                        nodes = [n for i, n in enumerate(nodes) if i == 0 or n != nodes[i - 1]]
                        # (rondo – mała zamknięta pętla jezdni: w pliku bez znacznika jednokierunkowości, bo w OSM wynika ona z
                        #  junction=roundabout; ruch prawostronny – przeciwnie do ruchu wskazówek zegara. Bez tego trasa w jedną stronę
                        #  była odwróceniem drugiej: autobus jechał rondem pod prąd)
                        ow_p = ow   # (osobno dla każdej części: obiekt w kafelku łączy wiele dróg tej samej klasy)
                        if ow == 0 and len(nodes) >= 5 and nodes[0] == nodes[-1] and props.get('class') not in ('path', 'track'):
                            xs_ = [n[0] for n in nodes]; ys_ = [n[1] for n in nodes]
                            if max(xs_) - min(xs_) < 260 and max(ys_) - min(ys_) < 260:
                                ar = sum(nodes[i][0] * nodes[i + 1][1] - nodes[i + 1][0] * nodes[i][1] for i in range(len(nodes) - 1))
                                if ar > 0: nodes = nodes[::-1]   # (osie kafelka: y w dół – przeciwnie do wskazówek zegara to pole ujemne)
                                ow_p = 1; self.rings.append(((min(xs_) + max(xs_)) / 2, (min(ys_) + max(ys_)) / 2))
                        if len(nodes) > 1: lines.append((nodes, c, ow_p, props.get('brunnel')))
        for nodes, c, ow, br in lines:
            for a, b in zip(nodes, nodes[1:]): self._edge(a, b, c, ow)
        # line ends that stop just short of another road (vertices dropped by the tiles' simplification): join them
        grid = collections.defaultdict(list); G = 48
        segs = [(a, b, c, ow) for nodes, c, ow, br in lines for a, b in zip(nodes, nodes[1:])]
        for i, (a, b, c, ow) in enumerate(segs):
            for gx in range(min(a[0], b[0]) // G, max(a[0], b[0]) // G + 1):
                for gy in range(min(a[1], b[1]) // G, max(a[1], b[1]) // G + 1): grid[(gx, gy)].append(i)
        deg = collections.Counter()
        for nodes, *_ in lines:
            deg[nodes[0]] += 1; deg[nodes[-1]] += 1
            for n in nodes[1:-1]: deg[n] += 2
        # koniec linii: jeden sąsiad albo kilku w tym samym kierunku – przy narożniku kafelka ten sam ucięty koniec jest w dwóch kafelkach (góra i dół), więc
        # wyglądał na punkt pośredni i droga albo tor urywały się na granicy (Kolonia 7, Marsdorf – Haus Vorst: tramwaj objeżdżał przerwę ulicami)
        near = collections.defaultdict(set)
        for a, b, c, ow in segs: near[a].add(b); near[b].add(a)
        def koniec(n):
            v = [math.atan2(m[1] - n[1], m[0] - n[0]) for m in near[n]]
            return all(math.cos(x - v[0]) > .97 for x in v[1:])
        joined = 0
        for n, k in list(deg.items()):
            if k != 1 and not (k % 2 == 0 and k <= 8 and koniec(n)): continue
            best = None
            for i in grid.get((n[0] // G, n[1] // G), []):
                a, b, c, ow = segs[i]
                if n in (a, b): continue
                dx, dy = b[0] - a[0], b[1] - a[1]; l2 = dx * dx + dy * dy
                t = max(0, min(1, ((n[0] - a[0]) * dx + (n[1] - a[1]) * dy) / l2)) if l2 else 0
                q = (a[0] + t * dx, a[1] + t * dy); d = math.hypot(n[0] - q[0], n[1] - q[1])
                if d < 14 and (best is None or d < best[0]): best = (d, i, (round(q[0]), round(q[1])))
            if best:
                d, i, q = best; a, b, c, ow = segs[i]
                if q not in (a, b):
                    self._unlink(a, b); self._edge(a, q, c, ow); self._edge(q, b, c, ow)
                    segs[i] = (a, q, c, ow); segs.append((q, b, c, ow))
                    for gx in range(min(q[0], b[0]) // G, max(q[0], b[0]) // G + 1):
                        for gy in range(min(q[1], b[1]) // G, max(q[1], b[1]) // G + 1): grid[(gx, gy)].append(len(segs) - 1)
                self._edge(n, q, 1.25, 0); joined += 1
        self.segs = segs; self.grid = grid; self.G = G
        log('drogi: %d węzłów, %d połączonych końców' % (len(self.adj), joined))

    def pos(self, n):
        if n not in self.ll: self.ll[n] = basemap.to_latlon(Z, 0, 0, n[0], n[1], 4096)
        return self.ll[n]

    def _edge(self, a, b, c, ow):
        m = dist(self.pos(a), self.pos(b))
        if ow != -1: self.adj[a][b] = (m * c, m)
        if ow != 1: self.adj[b][a] = (m * c, m)

    def _unlink(self, a, b):
        self.adj[a].pop(b, None); self.adj[b].pop(a, None)

    def nearest(self, p, k=3, r0=0):
        """the closest road segments to [lat, lon]: [(metres, segment, point on it)]; r0 – all within that many metres looked through (else only as far as the first found)"""
        n = basemap.tile_of(p[0], p[1], Z)
        lat, lon = p; x = (lon + 180) / 360 * 2 ** Z * 4096
        y = (1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * 2 ** Z * 4096
        out = []; r = 1
        while (not out or r * self.G * .39 < r0) and r < 40:   # up to about 600 m
            out = []
            seen = set()
            for gx in range(int(x) // self.G - r, int(x) // self.G + r + 1):
                for gy in range(int(y) // self.G - r, int(y) // self.G + r + 1):
                    for i in self.grid.get((gx, gy), []):
                        if i in seen: continue
                        seen.add(i); a, b, c, ow = self.segs[i]
                        dx, dy = b[0] - a[0], b[1] - a[1]; l2 = dx * dx + dy * dy
                        t = max(0, min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / l2)) if l2 else 0
                        q = (a[0] + t * dx, a[1] + t * dy)
                        out.append((math.hypot(x - q[0], y - q[1]) * 0.39 * c ** .5, i, q, t))
            r *= 2
        return sorted(out)[:k]

    def route(self, pa, pb, lim=90, raw=False):
        """road route from pa to pb ([lat, lon]): (points [[lat, lon]], metres) or (None, None); lim – how far from the stop it may start and end
        (raw: metres, not weighted by the class of the road); self.poza: metres of it on roads several times dearer than the rest (trams: off the tracks)"""
        # several nearby road pieces to start and end on (a stop between two roads: the one that makes no detour)
        self.poza = 0
        ok = lambda x: x[0] / (self.segs[x[1]][2] ** .5 if raw else 1) < lim
        # (tramwaje: przystanek bywa 50–100 m od torów, a bliżej są ulice; przy dworcu najbliższe kilkadziesiąt torów to sama kolej)
        n_, r0 = (12, 0) if not raw else (40, lim) if lim <= 90 else (120, lim)
        A, B = [x for x in self.nearest(pa, n_, r0) if ok(x)], [x for x in self.nearest(pb, n_, r0) if ok(x)]
        A, B = A or self.nearest(pa, 1), B or self.nearest(pb, 1)
        if not A or not B: return None, None
        # start: both ends of the nearest segments, at the cost of getting there along the segment
        start, goal = {}, {}
        for d, i, q, t in A:
            a, b, c, ow = self.segs[i]; ql = basemap.to_latlon(Z, 0, 0, q[0], q[1], 4096)
            for n in (a, b):
                if n in self.adj and (ow == 0 or (ow == 1 and n == b) or (ow == -1 and n == a)):
                    cost = d * 3 + dist(ql, self.pos(n)) * c
                    if cost < start.get(n, (1e18,))[0]: start[n] = (cost, ql)
        for d, i, q, t in B:
            a, b, c, ow = self.segs[i]; ql = basemap.to_latlon(Z, 0, 0, q[0], q[1], 4096)
            for n in (a, b):
                if ow == 0 or (ow == 1 and n == a) or (ow == -1 and n == b):
                    cost = d * 3 + dist(ql, self.pos(n)) * c
                    if cost < goal.get(n, (1e18,))[0]: goal[n] = (cost, ql)
        # both on one segment, in order: straight along it (każdy wspólny odcinek, nie tylko najbliższy obu przystankom – przy dwóch torach obok siebie jeden
        # przystanek ma bliżej do jednego, drugi do drugiego i trasa szła do końca odcinka i z powrotem: Bratysława, Nemocnica Ružinov – Herlianska)
        same = None
        for d1, i1, q1, t1 in A:
            for d2, i2, q2, t2 in B:
                if i1 != i2: continue
                a, b, c, ow = self.segs[i1]
                if not (ow == 0 or (ow == 1 and t2 >= t1) or (ow == -1 and t2 <= t1)): continue
                u, w = (basemap.to_latlon(Z, 0, 0, q[0], q[1], 4096) for q in (q1, q2)); cost = (d1 + d2) * 3 + dist(u, w) * c
                if same is None or cost < same[0]: same = (cost, [list(u), list(w)], dist(u, w), c)
        best = {n: v[0] for n, v in start.items()}; prev = {}
        h = [(v[0], n) for n, v in start.items()]; heapq.heapify(h)
        limit = dist(pa, pb) * 6 + 3000; found = None; done = set()
        while h:
            c0, n = heapq.heappop(h)
            if n in done: continue
            done.add(n)
            if n in goal:
                tot = c0 + goal[n][0]
                if found is None or tot < found[0]: found = (tot, n)
            if found and c0 > found[0] or same and c0 > same[0]: break
            if c0 > limit * 2: break
            for m, (cost, metres) in self.adj[n].items():
                nc = c0 + cost
                if nc < best.get(m, 1e18): best[m] = nc; prev[m] = n; heapq.heappush(h, (nc, m))
        if same and (not found or same[0] <= found[0]): self.poza = same[2] if same[3] > 3 else 0; return same[1], same[2]
        if not found: return None, None
        n = found[1]; path = [n]
        while n in prev: n = prev[n]; path.append(n)
        path.reverse(); self.poza = sum(e[1] for e in (self.adj[u][w] for u, w in zip(path, path[1:])) if e[0] > 3 * e[1])
        pts = [list(start[path[0]][1])] + [list(self.pos(x)) for x in path] + [list(goal[path[-1]][1])]
        return pts, sum(dist(pts[i], pts[i + 1]) for i in range(len(pts) - 1))




def road_legs(pairs, pos, log=print, router=None, margin=(.01, .015), relaxed=COST_RELAXED, tory=False):
    """road route for each (stop a, stop b) in pairs; pos: stop -> [lat, lon].
    Returns ({(a, b): [[lat, lon], …]}, [pairs left as straight lines]). A route much longer than the straight line
    is tried once more with forest and field roads; if still too long, the pair is left out (drawn straight).
    tory: trams – a route that has to use streets or makes a long detour is tried again from tracks farther from the stop (Frankfurt, Galluswarte: the
    stop's position is on the railway station, its tracks 110 m away)."""
    if router is None:
        lats = [p[0] for p in pos.values()]; lons = [p[1] for p in pos.values()]
        router = TileRouter((min(lats) - margin[0], max(lats) + margin[0], min(lons) - margin[1], max(lons) + margin[1]), log=log)
    R2 = None; legs, odd = {}, []
    bad = lambda m, straight: m is None or m > max(2.5 * straight, straight + 800)
    for a, b in sorted(pairs):
        pa, pb = pos[a], pos[b]
        straight = dist(pa, pb)
        if straight < 5: continue
        path, m = router.route(pa, pb, raw=tory)
        if tory and (m is None or router.poza > 60 or m > 1.6 * straight + 150):
            z = m + 4 * router.poza if m else 1e9; p2, m2 = router.route(pa, pb, lim=260, raw=True)
            if m2 and m2 + 4 * router.poza < z - 100: path, m = p2, m2
        if bad(m, straight):
            if R2 is None: R2 = TileRouter(router.bbox, costs=relaxed, log=log)
            p2, m2 = R2.route(pa, pb)
            if not bad(m2, straight): path, m = p2, m2
        if bad(m, straight): odd.append((a, b, round(straight), round(m or 0))); continue
        # from the road point next to one stop to the road point next to the other (the stop itself may stand a little
        # off the road; on the map stops are placed onto the drawn line)
        legs[(a, b)] = [[round(p[0], 5), round(p[1], 5)] for p in simplify(path, 1.5)]   # (1,5 m: łuki ulic zachowane – przy 4 m linia ścinała zakręty i odchodziła od jezdni)
    return legs, odd
