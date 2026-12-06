#!/usr/bin/env python3
"""Walking network for the journey planner: streets, footways, paths, steps and squares from OpenStreetMap
(OpenFreeMap vector tiles, zoom 14), around the stops of an area -> data/walk/<area>.json (list of parts) and
data/walk/<area>_<x>_<y>.json (one part per zoom-10 tile, loaded only where a walk is drawn).

The page builds a graph from it and draws each walk (to a stop, between stops, to the destination) along it.
Format: {"q": Q, "c": [[x0, y0, dx, dy, …], …]} – polylines in the map's own projection (basemap.PJ), times Q,
delta-encoded like the background map.
Usage: python walknet.py [data folder]   (or from build.py)"""
import json, math, os, sys, concurrent.futures
import basemap

Z = 14
V = 2   # (wersja sieci: przy zmianie build.py buduje wszystkie obszary od nowa)
Q = 20   # (0,05 jednostki mapy ≈ 5 m – dokładniej niż dawniej, bez sklejania pobliskich, niezłączonych dróg)
RADIUS = 600   # metres around each stop
# (drogi z chodnikami, ulice osiedlowe, dojazdy, chodniki, ścieżki, schody, place, drogi gruntowe; bez autostrad)
WALK = {'trunk', 'primary', 'secondary', 'tertiary', 'minor', 'service', 'path', 'pedestrian', 'footway', 'steps', 'cycleway', 'track', 'living_street', 'residential', 'unclassified', 'busway', 'platform', 'corridor', 'bridleway'}
PART_Z = 10


def tiles_near(stops):
    """z14 tiles within RADIUS of any stop"""
    out = set()
    for lat, lon in stops:
        dlat = RADIUS / 111320; dlon = RADIUS / (111320 * math.cos(math.radians(lat)))
        x0, y1 = basemap.tile_of(lat - dlat, lon - dlon, Z); x1, y0 = basemap.tile_of(lat + dlat, lon + dlon, Z)
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1): out.add((x, y))
    return sorted(out)


def snap_ends(lines, tol=0.1):
    """końce dróg (ulica dochodząca do innej, droga ucięta na brzegu kafelka) dołączone do najbliższego odcinka innej
    drogi w promieniu ~10 m: punkt wstawiany do tamtej drogi – wspólny wierzchołek, więc sieć jest połączona"""
    C = 0.5; grid = {}
    def cells(a, b):
        x0, x1 = sorted((a[0], b[0])); y0, y1 = sorted((a[1], b[1]))
        for gx in range(int(math.floor((x0 - tol) / C)), int(math.floor((x1 + tol) / C)) + 1):
            for gy in range(int(math.floor((y0 - tol) / C)), int(math.floor((y1 + tol) / C)) + 1): yield gx, gy
    for li, (_, pts) in enumerate(lines):
        for i in range(len(pts) - 1):
            for c in cells(pts[i], pts[i + 1]): grid.setdefault(c, []).append((li, i))
    ins = {}; ext = []   # li -> [(i, t, point)]
    for li, (_, pts) in enumerate(lines):
        for end in (pts[0], pts[-1]):
            best = None
            for lj, j in grid.get((int(math.floor(end[0] / C)), int(math.floor(end[1] / C))), []):
                if lj == li: continue
                a, b = lines[lj][1][j], lines[lj][1][j + 1]; dx, dy = b[0] - a[0], b[1] - a[1]; l2 = dx * dx + dy * dy
                t = max(0.0, min(1.0, ((end[0] - a[0]) * dx + (end[1] - a[1]) * dy) / l2)) if l2 else 0.0
                q = (a[0] + t * dx, a[1] + t * dy); d = math.hypot(end[0] - q[0], end[1] - q[1])
                if d < tol and (best is None or d < best[0]): best = (d, lj, j, t, q)
            if best:
                d, lj, j, t, q = best
                ins.setdefault(lj, []).append((j, t, end if d < 0.02 else q))
                if d >= 0.02: ext.append((li, end is pts[0], q))   # (koniec przedłużony do tamtej drogi – po wstawkach, by nie przesunąć ich numerów)
    for lj, L in ins.items():
        pts = lines[lj][1]
        for j, t, q in sorted(L, key=lambda x: (x[0], x[1]), reverse=True):
            if 0 < t < 1: pts.insert(j + 1, q)
    for li, first, q in ext:
        if first: lines[li][1].insert(0, q)
        else: lines[li][1].append(q)


def build(out, area, stops, log=print):
    tj = json.loads(basemap.fetch(basemap.TILEJSON)); url = tj['tiles'][0]
    jobs = tiles_near(stops)
    log('Sieć piesza %s: %d kafelków' % (area, len(jobs)))

    def one(j):
        for _ in range(3):
            try: return j, basemap.decode_tile(basemap.fetch(url.replace('{z}', str(Z)).replace('{x}', str(j[0])).replace('{y}', str(j[1]))), {'transportation'})
            except Exception as e: err = e
        log('  kafelek %s pominięty: %s' % (j, err)); return j, {}
    lines = []
    with concurrent.futures.ThreadPoolExecutor(6) as ex:
        for (tx, ty), L in ex.map(one, jobs):
            sel = []
            for props, typ, parts, ext in L.get('transportation', []):
                if typ != 2: continue
                c = props.get('class')
                if c not in WALK and props.get('subclass') not in WALK: continue
                for part in parts: sel.append((part, ext))
            # (punkty wspólne kilku dróg – skrzyżowania – zostają przy upraszczaniu: bez nich sieć się rozpada
            # i trasa piesza wychodziła prosta, na przełaj)
            cnt = {}
            for part, ext in sel:
                for q in {(px, py) for px, py in part}: cnt[q] = cnt.get(q, 0) + 1
            for part, ext in sel:
                pts = [basemap.PJ(*basemap.to_latlon(Z, tx, ty, px, py, ext)) for px, py in part]
                cut = [0] + [i for i in range(1, len(part) - 1) if cnt.get(tuple(part[i]), 0) > 1] + [len(part) - 1]
                out_pts = []
                for a, b in zip(cut, cut[1:]):
                    seg = basemap.rdp(pts[a:b + 1], 0.03)
                    out_pts += seg if not out_pts else seg[1:]
                if len(out_pts) >= 2:
                    lat, lon = basemap.to_latlon(Z, tx, ty, part[0][0], part[0][1], ext)
                    lines.append((basemap.tile_of(lat, lon, PART_Z), out_pts))

    snap_ends(lines)

    def enc(c):
        o = []; px = py = 0
        for x, y in c:
            ix, iy = int(round(x * Q)), int(round(y * Q))
            if o and ix == px and iy == py: continue
            o += [ix - px, iy - py]; px, py = ix, iy
        return o
    parts = {}
    for t, pts in lines:
        e = enc(pts)
        if len(e) >= 4: parts.setdefault(t, []).append((e, pts))
    os.makedirs(os.path.join(out, 'walk'), exist_ok=True)
    idx = []; tot = 0
    for (x, y), L in sorted(parts.items()):
        f = '%s_%d_%d' % (area, x, y)
        xs = [p[0] for _, pts in L for p in pts]; ys = [p[1] for _, pts in L for p in pts]
        json.dump({'q': Q, 'c': [e for e, _ in L]}, open(os.path.join(out, 'walk', f + '.json'), 'w', encoding='utf-8'), separators=(',', ':'))
        tot += os.path.getsize(os.path.join(out, 'walk', f + '.json'))
        idx.append([f, round(min(xs), 2), round(min(ys), 2), round(max(xs), 2), round(max(ys), 2)])
    json.dump(idx, open(os.path.join(out, 'walk', area + '.json'), 'w', encoding='utf-8'), separators=(',', ':'))
    log('Sieć piesza %s: %d odcinków w %d częściach (%d KB)' % (area, len(lines), len(idx), tot // 1024))


AREAS = {'tri': lambda a: a in ('gda', 'sop', 'gdy'), 'km': lambda a: a in ('km', 'kmx'), 'byd': lambda a: a == 'byd', 'ns': lambda a: a == 'ns',
         'poz': lambda a: a == 'poz', 'krk': lambda a: a == 'krk', 'waw': lambda a: a == 'waw', 'wej': lambda a: a == 'wej', 'ldz': lambda a: a == 'ldz', 'fl': lambda a: a == 'fl', 'prg': lambda a: a == 'prg', 'ber': lambda a: a == 'ber', 'ham': lambda a: a == 'ham', 'wro': lambda a: a == 'wro', 'lub': lambda a: a == 'lub', 'bts': lambda a: a == 'bts', **{a: (lambda x, a=a: x == a) for a in ('ams', 'haa', 'osl', 'brg', 'brn', 'ost', 'ffo', 'muc', 'kol', 'kie', 'ffm')}}


def build_all(out, areas=None, log=print):
    st = list(json.load(open(os.path.join(out, 'index.json'), encoding='utf-8'))['stops'].values())
    for a, sel in AREAS.items():
        if areas and a not in areas: continue
        pts = [(v[2], v[3]) for v in st if sel(v[4])]
        if pts:
            try:
                for f in os.listdir(os.path.join(out, 'walk')) if os.path.isdir(os.path.join(out, 'walk')) else []:
                    if f == a + '.json' or f.startswith(a + '_'): os.remove(os.path.join(out, 'walk', f))
                build(out, a, pts, log)
            except Exception as e: log('Sieć piesza %s: nie udało się (%s)' % (a, e))


if __name__ == '__main__':
    build_all(sys.argv[1] if len(sys.argv) > 1 else 'data', sys.argv[2].split(',') if len(sys.argv) > 2 else None)
