package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader

/** Początek albo cel podróży: przystanek o nazwie albo punkt na mapie. */
class Place(val label: String, val lat: Double, val lon: Double, val stop: String? = null)

class PlanOpts(val pref: String = "fast", val risky: Boolean = false, val modes: Set<String> = setOf("tram", "trol", "bus", "rail"))

/** Przejazd: kurs, miejsce wsiadania i wysiadania w kursie. */
class Ride(val run: Run, val from: Int, val to: Int) { val dep: Int get() = run.t0 + run.off[from]; val arr: Int get() = run.t0 + run.off[to] }

/** Krok podróży: przejazd albo przejście (minuty; [droga] – punkty drogi pieszej: szerokość, długość; null – brak sieci, w linii prostej). */
class Leg(val ride: Ride?, val walk: Int = 0, val fromName: String = "", val toName: String = "", val a: DoubleArray? = null, val b: DoubleArray? = null, val outer: Boolean = false, droga: List<DoubleArray>? = null) { var droga = droga; internal set }

class Journey(val dep: Int, val arr: Int, val walk: Int, val legs: List<Leg>, val sig: String, internal val przejscia: List<Pair<Int, Int>> = emptyList()) { val rides: List<Ride> get() = legs.mapNotNull { it.ride }; var best = false }

class PlanResult(val journeys: List<Journey>, val walkOnly: Pair<Int, Int>?)

/** Główne ulice (do zapasu czasu na przejście przez jezdnię). */
class Roads(val segs: DoubleArray, val grid: Map<Long, IntArray>) {
    companion object {
        const val COS = 0.5814216058466165   // cos(54.45°) – jednostki mapy strony
        fun proj(la: Double, lo: Double) = doubleArrayOf(lo * Math.cos(54.45 * Math.PI / 180) * 1000, -la * 1000)
        fun read(b: ByteArray): Roads {
            val seg = ArrayList<Double>(); val grid = HashMap<Long, IntBuf>(); val r = JsonReader(b.inputStream().reader()); var q = 100.0; val raw = ArrayList<Pair<IntArray, Double>>()
            r.beginObject()
            while (r.hasNext()) when (r.nextName()) {
                "q" -> q = r.nextDouble()
                "c" -> { r.beginObject(); while (r.hasNext()) { val w = when (r.nextName()) { "r1" -> 1.2; "r2" -> 1.0; "r3" -> .4; else -> 0.0 }; if (w == 0.0) { r.skipValue(); continue }
                    r.beginArray(); while (r.hasNext()) { val l = IntBuf(); r.beginArray(); while (r.hasNext()) l.add(r.nextInt()); r.endArray(); raw.add(l.out() to w) }; r.endArray() }; r.endObject() }
                else -> r.skipValue()
            }
            raw.forEach { (l, w) -> var x = 0; var y = 0; var px = 0.0; var py = 0.0; var i = 0
                while (i + 1 < l.size) { x += l[i]; y += l[i + 1]; val X = x / q; val Y = y / q
                    if (i > 0) { val id = seg.size / 5; seg.add(px); seg.add(py); seg.add(X); seg.add(Y); seg.add(w)
                        for (gx in Math.floor(minOf(px, X)).toLong()..Math.floor(maxOf(px, X)).toLong()) for (gy in Math.floor(minOf(py, Y)).toLong()..Math.floor(maxOf(py, Y)).toLong()) grid.getOrPut(gx * 1000003 + gy) { IntBuf(8) }.add(id) }
                    px = X; py = Y; i += 2 } }
            return Roads(seg.toDoubleArray(), grid.mapValues { it.value.out() })
        }
    }
}

/** Wyszukiwarka połączeń – ten sam sposób co na stronie (przegląd odjazdów po kolei, liczba przejazdów ograniczona do pięciu). */
class Planner(val bo: Boards, val src: Source) {
    private val ix = bo.ix
    private class Trip(val run: Run, val c0: Int)
    private inner class Net(val day: Day) {
        val sid = ArrayList<String>(); val pts = ArrayList<Stop>(); private val sIdx = HashMap<String, Int>()
        fun s(id: String) = sIdx.getOrPut(id) { sid.add(id); pts.add(ix.stops[id] ?: Stop(id, "", "", 0.0, 0.0, "", false)); sid.size - 1 }
        val trips = ArrayList<Trip>(); val nc: Int; val dep: IntArray; val arr: IntArray; val dt: IntArray; val at: IntArray; val tr: IntArray; val nob: BooleanArray; val fo: IntArray; val ro: IntArray; val negDt: IntArray; val negAt: IntArray
        private val grid = HashMap<Long, IntBuf>(); private val foot = HashMap<Int, Array<IntArray>>(); val rsv = HashMap<Long, Int>(); val wk = HashMap<Long, Array<Droga?>>(); var roads: Roads? = null
        init {
            var n = 0; val group = if (bo.city in TRI_CITIES) StopSel.TRI3 else setOf(bo.city)
            ix.routes.filter { r -> r.cities.any { it in group } }.forEach { r -> val l = runCatching { src.line(r) }.getOrNull() ?: return@forEach
                for ((d0, sh) in listOf(day to 0, day - 1 to -1440, day + 1 to 1440)) l.dirs.forEachIndexed { di, d -> val p = d.planOn(d0)
                    for (i in 0 until p.size) { val pi = p.prof(i); val off = d.prof[pi].off; val b = p.t0(i) + sh; if (b + off.last() < 0 || sh > 0 && p.t0(i) >= 300) continue; trips.add(Trip(Run(r, l, di, pi, b), n)); n += off.size - 1 } } }
            nc = n; dep = IntArray(n); arr = IntArray(n); dt = IntArray(n); at = IntArray(n); tr = IntArray(n); nob = BooleanArray(n); val mem = HashMap<Triple<Dir, Int, Int>, IntArray>()
            trips.forEachIndexed { ti, t -> val r = t.run; val pr = r.d.prof[r.pi]; val st = mem.getOrPut(Triple(r.d, pr.pat, if (pr.pf == null) -1 else r.pi)) { IntArray(pr.off.size) { s(bo.tt.stopOf(r.d, r.pi, it)) } }
                for (j in 0 until pr.off.size - 1) { val c = t.c0 + j; dep[c] = st[j]; arr[c] = st[j + 1]; dt[c] = r.t0 + pr.off[j]; at[c] = r.t0 + pr.off[j + 1]; tr[c] = ti; nob[c] = pr.noBoard(j) } }
            negDt = IntArray(n) { -at[it] }; negAt = IntArray(n) { -dt[it] }; fo = ord(dt); ro = ord(negDt)
            pts.forEachIndexed { i, p -> grid.getOrPut(key(Math.floor(p.lat / CELL).toLong(), Math.floor(p.lon / (CELL / COSL)).toLong())) { IntBuf(4) }.add(i) }
        }
        private fun key(a: Long, b: Long) = a * 1000003 + b
        private fun ord(t: IntArray): IntArray { if (t.isEmpty()) return IntArray(0); val lo = t.min(); val cnt = IntArray(t.max() - lo + 2); t.forEach { cnt[it - lo + 1]++ }; for (i in 1 until cnt.size) cnt[i] += cnt[i - 1]; val o = IntArray(t.size); for (i in t.indices) o[cnt[t[i] - lo]++] = i; return o }
        fun near(la: Double, lo: Double, r: Double): List<Pair<Int, Double>> { val out = ArrayList<Pair<Int, Double>>(); val a = Math.floor(la / CELL).toLong(); val b = Math.floor(lo / (CELL / COSL)).toLong(); val n = Math.ceil(r / 440).toLong() + 1
            for (x in -n..n) for (y in -n..n) grid[key(a + x, b + y)]?.let { g -> for (q in 0 until g.s) { val i = g.a[q]; val m = distM(la, lo, pts[i].lat, pts[i].lon); if (m <= r) out.add(i to m) } }; return out }
        /** przejścia między przystankami: trójki – przystanek, minuty, metry */
        fun foot(r: Int): Array<IntArray> = foot.getOrPut(r) { Array(pts.size) { i -> val b = IntBuf(24); near(pts[i].lat, pts[i].lon, r.toDouble()).forEach { (j, m) -> if (j != i) { b.add(j); b.add(if (pts[j].name == pts[i].name) maxOf(1, walkMin(m) - 1) else walkMin(m)); b.add(Math.round(m).toInt()) } }; b.out() } }
        fun reserve(v: Int, w: Int, m: Int): Int = rsv.getOrPut(v.toLong() * pts.size + w) {
            var r = 1 + (if (pts[v].rail) 1 else 0) + (if (pts[w].rail) 1 else 0) + (m + 299) / 300
            roads?.let { rd -> val a = Roads.proj(pts[v].lat, pts[v].lon); val b = Roads.proj(pts[w].lat, pts[w].lon); val seen = HashSet<Int>(); var x = 0.0; val s = rd.segs
                for (gx in Math.floor(minOf(a[0], b[0])).toLong()..Math.floor(maxOf(a[0], b[0])).toLong()) for (gy in Math.floor(minOf(a[1], b[1])).toLong()..Math.floor(maxOf(a[1], b[1])).toLong()) rd.grid[gx * 1000003 + gy]?.forEach { id -> if (seen.add(id)) { val k = id * 5
                    val d = (b[0] - a[0]) * (s[k + 3] - s[k + 1]) - (b[1] - a[1]) * (s[k + 2] - s[k]); if (d != 0.0) { val t = ((s[k] - a[0]) * (s[k + 3] - s[k + 1]) - (s[k + 1] - a[1]) * (s[k + 2] - s[k])) / d; val u = ((s[k] - a[0]) * (b[1] - a[1]) - (s[k + 1] - a[1]) * (b[0] - a[0])) / d; if (t > 0 && t < 1 && u >= 0 && u <= 1) x += s[k + 4] } } }
                r += minOf(4L, Math.round(x)).toInt() }
            r }
    }
    private var net: Net? = null
    private val roads: Roads? by lazy { val a = areaOfCity(bo.city); src.file(if (a == "tri") "base.json" else "base_$a.json")?.let { runCatching { Roads.read(it) }.getOrNull() } }

    private class Lab(val kind: Char, val w: Int, val from: Int, val t: Int, val b: Int, val e: Int)
    private class Raw(val accW: Int, val accS: Int, val egrW: Int, val egrS: Int, val legs: List<IntArray>)   // [0,a,b,m] przejście, [1,kurs,odcinek wsiadania,odcinek wysiadania]
    private class O(val k: Int, val f: Array<IntArray>, val chg: Int, val safe: Boolean, val slack: Int, val gain: Int, val ok: BooleanArray)

    private fun scan(n: Net, rev: Boolean, acc: List<IntArray>, egr: List<IntArray>, t0: Int, o: O): List<Raw> {
        val ns = n.pts.size; val inf = 1000000000; val d = if (rev) n.arr else n.dep; val a = if (rev) n.dep else n.arr; val dt = if (rev) n.negDt else n.dt; val at = if (rev) n.negAt else n.at; val ord = if (rev) n.ro else n.fo; val kk = o.k
        val arr = IntArray((kk + 1) * ns) { inf }; val rdy = IntArray((kk + 1) * ns) { inf }; val lab = arrayOfNulls<Lab>((kk + 1) * ns); val tk = ByteArray(n.trips.size) { -1 }; val tb = IntArray(n.trips.size); val best = IntArray(kk + 1) { inf }; val bestS = IntArray(kk + 1) { -1 }
        val eg = IntArray(ns) { -1 }; egr.forEach { eg[it[0]] = it[1] }
        fun hit(k: Int, s: Int, t: Int) { val e = eg[s]; if (e >= 0 && t + e < best[k]) { best[k] = t + e; bestS[k] = s } }
        acc.forEach { val s = it[0]; val t = t0 + it[1]; if (t < arr[s]) { arr[s] = t; rdy[s] = t; lab[s] = Lab('a', it[1], -1, 0, 0, 0); hit(0, s, t) } }
        var lo = 0; var hi = ord.size; while (lo < hi) { val m = (lo + hi) ushr 1; if (dt[ord[m]] < t0) lo = m + 1 else hi = m }
        val lim = t0 + 480
        for (q in lo until ord.size) { val c = ord[q]; val dq = dt[c]; if (dq > lim) break; var bm = inf; for (k in 1..kk) if (best[k] < bm) bm = best[k]; if (dq > bm + o.slack) break
            val t = n.tr[c]; if (!o.ok[t]) continue; var k = tk[t].toInt(); val u = d[c]
            if (rev || !n.nob[c]) { var q2 = 1; while (q2 <= kk && (k < 0 || q2 < k)) { if (rdy[(q2 - 1) * ns + u] <= dq) { k = q2; tk[t] = q2.toByte(); tb[t] = c; break }; q2++ } }
            if (k < 0 || rev && n.nob[c]) continue
            val v = a[c]; val ta = at[c]; val i = k * ns + v
            if (ta < arr[i]) { arr[i] = ta; rdy[i] = ta + o.chg; lab[i] = Lab('v', 0, -1, t, tb[t], c); hit(k, v, ta); val fs = o.f[v]; var f = 0
                while (f < fs.size) { val w = fs[f]; val m = fs[f + 1]; val j = k * ns + w; val tw = ta + m; if (tw < arr[j]) { arr[j] = tw; rdy[j] = tw + (if (o.safe) n.reserve(v, w, fs[f + 2]) else 0); lab[j] = Lab('w', m, v, t, tb[t], c) }; f += 3 } } }
        val out = ArrayList<Raw>(); var pb = inf; var pk = 0
        for (k in 1..kk) if (best[k] < inf && (pb == inf || best[k] <= pb - o.gain * (k - pk))) { pb = best[k]; pk = k; rebuild(n, rev, lab, k, bestS[k], eg[bestS[k]])?.let { out.add(it) } }
        return out
    }
    private fun rebuild(n: Net, rev: Boolean, lab: Array<Lab?>, k0: Int, s0: Int, e: Int): Raw? {
        val ns = n.pts.size; val legs = ArrayList<IntArray>(); var s = s0; var k = k0
        while (k > 0) { val l = lab[k * ns + s] ?: return null; var walk: IntArray? = null; if (l.kind == 'w') { walk = intArrayOf(0, l.from, s, l.w); s = l.from }
            val ride = if (rev) intArrayOf(1, l.t, l.e, l.b) else intArrayOf(1, l.t, l.b, l.e)
            if (rev) { walk?.let { legs.add(intArrayOf(0, it[2], it[1], it[3])) }; legs.add(ride); s = n.arr[l.b] } else { walk?.let { legs.add(it) }; legs.add(ride); s = n.dep[l.b] }
            k-- }
        val w0 = lab[s]?.w ?: 0
        return if (rev) Raw(e, s0, w0, s, legs) else Raw(w0, s, e, s0, legs.reversed())
    }
    private val pieszo by lazy { Pieszo(src, areaOfCity(bo.city)) }
    /** dojście do przystanku: przystanek, minuty, droga (od punktu podróży) */
    private class Acc(val s: Int, val min: Int, val droga: Droga? = null)
    /** (przystanek: jego słupki od razu, a inne przystanki w promieniu f – z przejściem) */
    private fun access(n: Net, p: Place, r: Double, f: Double): List<Acc> {
        val l0 = if (p.stop == null) emptyList() else n.pts.indices.filter { n.pts[it].name == p.stop }.map { Acc(it, 0) }
        var l = if (l0.isNotEmpty()) n.near(p.lat, p.lon, f).filter { n.pts[it.first].name != p.stop } else n.near(p.lat, p.lon, r)
        if (l0.isEmpty()) { if (l.isEmpty()) l = n.near(p.lat, p.lon, r * 2); if (l.isEmpty()) l = n.near(p.lat, p.lon, 3000.0) }
        val prosto = l.map { (i, m) -> Acc(i, walkMin(m)) }; if (l.isEmpty()) return l0
        val a = Roads.proj(p.lat, p.lon); val q = l.map { (i, _) -> Roads.proj(n.pts[i].lat, n.pts[i].lon) }; val g = pieszo.siec(q + a, 5.0) ?: return l0 + prosto; val d = g.dojscia(a); if (d.isEmpty()) return l0 + prosto; val b = g.bieg(d, 3500.0)
        val o = l.mapIndexedNotNull { k, (i, _) -> g.droga(b, a, q[k])?.let { Acc(i, Droga.minuty(it.m), it) } }; return l0 + (if (o.isNotEmpty() || l0.isNotEmpty()) o else prosto)
    }
    /** przejście między przystankami prawdziwą drogą; null – brak drogi albo sieci */
    private fun przejscie(n: Net, a: Int, b: Int): Droga? = n.wk.getOrPut(a.toLong() * n.pts.size + b) { val x = n.pts[a]; val y = n.pts[b]; val p = Roads.proj(x.lat, x.lon); val q = Roads.proj(y.lat, y.lon); val d = distM(x.lat, x.lon, y.lat, y.lon)
        val g = pieszo.siec(listOf(p, q), maxOf(4.0, d / 185)); arrayOf(g?.let { it.droga(it.bieg(it.dojscia(p), d * 4 + 400), p, q) }) }[0]

    @Synchronized fun search(from: Place, to: Place, day: Day, t: Int, arrive: Boolean, p: PlanOpts): PlanResult {
        val n = net?.takeIf { it.day == day } ?: Net(day).also { net = it }
        val walk = p.pref == "walk"; val few = p.pref == "few"; val r = if (walk) 500.0 else 900.0; val chg0 = if (few) 2 else 1
        val fr = if (walk) 250 else 400; val foot = n.foot(fr); val a0 = access(n, from, r, fr.toDouble()); val e0 = access(n, to, r, fr.toDouble()); val a = a0.map { intArrayOf(it.s, it.min) }; val e = e0.map { intArrayOf(it.s, it.min) }
        if (!p.risky && n.roads == null) roads?.let { n.roads = it; n.rsv.clear() }
        val o = O(5, foot, if (p.risky) chg0 else maxOf(chg0, 2), !p.risky, if (few) 75 else 45, if (few) 10 else 3, BooleanArray(n.trips.size) { mode(n.trips[it].run.r) in p.modes })
        var j = emptyList<Journey>()
        // przesiadki z przejściem: najpierw czas z linii prostej, po znalezieniu połączeń – z prawdziwej drogi; gdy któryś się zmienił, jeszcze jedno wyszukiwanie
        for (rn in 0 until 5) {
            val found = LinkedHashMap<String, Journey>(); var t0 = t
            if (a.isNotEmpty() && e.isNotEmpty()) for (round in 0 until 3) {
                val l = (if (arrive) scan(n, true, e, a, -t0, o) else scan(n, false, a, e, t0, o)).map { it to journey(n, it, from, to, a0, e0) }; if (l.isEmpty()) break
                l.forEach { found.putIfAbsent(it.second.sig, it.second) }
                t0 = if (arrive) l.maxOf { n.at[it.first.legs.last { x -> x[0] == 1 }[3]] } - 1 else l.minOf { n.dt[it.first.legs.first { x -> x[0] == 1 }[2]] } + 1
            }
            j = found.values.toList()
            j = if (arrive) j.filter { it.arr <= t }.sortedWith(compareBy({ -it.dep }, { it.arr })) else j.filter { it.dep >= t - 30 }.sortedWith(compareBy({ it.arr }, { -it.dep }))
            j = j.filter { x -> j.none { y -> y !== x && y.dep >= x.dep && y.arr <= x.arr && y.rides.size <= x.rides.size && y.walk <= x.walk && (y.dep > x.dep || y.arr < x.arr || y.rides.size < x.rides.size || y.walk < x.walk) } }
            j = j.filterIndexed { i, x -> i < 1 || (if (arrive) x.arr >= t - 150 else x.dep <= t + 150) }.take(8)
            var zm = false; j.flatMap { it.przejscia }.distinct().forEach { (x, y) -> val d = przejscie(n, x, y) ?: return@forEach; val mn = Droga.minuty(d.m, n.pts[x].name == n.pts[y].name); val mt = Math.round(d.m).toInt()
                for ((v, w) in listOf(x to y, y to x)) { val f = foot[v]; var i = 0; while (i < f.size && f[i] != w) i += 3; if (i < f.size && (f[i + 1] != mn || f[i + 2] != mt)) { if (f[i + 1] != mn) zm = true; f[i + 1] = mn; f[i + 2] = mt; n.rsv.remove(v.toLong() * n.pts.size + w) } } }
            if (!zm || rn == 4) break }
        j.forEach { x -> x.legs.filter { it.ride == null && !it.outer }.forEachIndexed { i, l -> l.droga = x.przejscia[i].let { (a1, b1) -> przejscie(n, a1, b1)?.naMapie() } } }
        val (w0, w1) = if (few) 15.0 to .3 else if (walk) 4.0 to 1.5 else 4.0 to .3
        j.minByOrNull { x -> (if (arrive) -x.dep else x.arr) + w0 * (x.rides.size - 1) + w1 * x.walk + .2 * (x.arr - x.dep) }?.best = true
        val dr = distM(from.lat, from.lon, to.lat, to.lon)
        val pie = if (dr >= 2500) null else { val p0 = Roads.proj(from.lat, from.lon); val q0 = Roads.proj(to.lat, to.lon); pieszo.siec(listOf(p0, q0), maxOf(5.0, dr / 220))?.let { it.droga(it.bieg(it.dojscia(p0), dr * 4 + 400), p0, q0) ?: return PlanResult(j, null) }?.let { Math.round(it.m).toInt() to Droga.minuty(it.m) } ?: (Math.round(dr * 1.25).toInt() to walkMin(dr)) }
        return PlanResult(j, pie)
    }
    private fun journey(n: Net, r: Raw, from: Place, to: Place, a0: List<Acc>, e0: List<Acc>): Journey {
        val rides = r.legs.filter { it[0] == 1 }; var w = r.accW + r.egrW; val legs = ArrayList<Leg>(); fun xy(i: Int) = doubleArrayOf(n.pts[i].lat, n.pts[i].lon)
        if (r.accW > 0) legs.add(Leg(null, r.accW, from.label, n.pts[r.accS].name, doubleArrayOf(from.lat, from.lon), xy(r.accS), true, a0.firstOrNull { it.s == r.accS }?.droga?.naMapie()))
        r.legs.forEach { l -> if (l[0] == 0) { w += l[3]; legs.add(Leg(null, l[3], n.pts[l[1]].name, n.pts[l[2]].name, xy(l[1]), xy(l[2]))) } else { val t = n.trips[l[1]]; legs.add(Leg(Ride(t.run, l[2] - t.c0, l[3] - t.c0 + 1))) } }
        if (r.egrW > 0) legs.add(Leg(null, r.egrW, n.pts[r.egrS].name, to.label, xy(r.egrS), doubleArrayOf(to.lat, to.lon), true, e0.firstOrNull { it.s == r.egrS }?.droga?.naMapie()?.asReversed()))
        return Journey(n.dt[rides.first()[2]] - r.accW, n.at[rides.last()[3]] + r.egrW, w, legs, rides.joinToString(",") { "${it[1]}:${it[2]}:${it[3]}" }, r.legs.filter { it[0] == 0 }.map { it[1] to it[2] })
    }

    companion object {
        private const val CELL = .004; private val COSL = Math.cos(52 * Math.PI / 180)
        fun walkMin(m: Double) = maxOf(1, Math.ceil(m * 1.25 / 75).toInt())
        fun mode(r: Route) = when (r.t) { "tram" -> "tram"; "trol" -> "trol"; "rail" -> "rail"; else -> "bus" }
    }
}
