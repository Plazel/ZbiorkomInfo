package io.github.plazel.zbiorkominfo.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Linie obok siebie na mapie – to samo, co `parCore` w index.html (krok po kroku; zgodność sprawdza PorownajWiazki). Zmiana na stronie = ta sama zmiana tutaj.
 * Linie jednej ulicy przylegają do siebie dokładnie (miejsce = szerokość kreski), bez nachodzenia i szczelin, przy każdym powiększeniu:
 * 1) wspólny szkielet ulic, odcinki o stałym zestawie linii i ich kolejność (osobno dla poziomów powiększenia),
 * 2) geometria dla danej skali: wygładzona oś, cała wiązka przesuwana razem, każda linia to dokładna równoległa.
 */
/** Przebieg do ułożenia: [c] – punkty x, y w jednostkach mapy (ok. 111 m, oś y w dół), [g] – kolor (linie jednego koloru to jedno miejsce), [m] – rodzaj drogi (0 tory kolei i metra, 1 ulice, 2 promy i kolejki),
 *  [o] – ważność rodzaju, [pale] – odnoga wariantu, [ds] – linia przerywana (nocna). */
class ParLine(val id: String, val c: DoubleArray, val g: String, val m: Int, val o: Int, val pale: Boolean = false, val ds: Boolean = false)

/** Kawałek kreski: punkty x, y (jednostki ekranu względem środka okna) i długość linii przed nim (faza kresek linii przerywanej). */
class Kreska(val p: FloatArray, val faza: Double)

/** Wynik dla skali [k] (jednostek mapy na jednostkę ekranu): punkt mapy = [ox] + x·k, [oy] + y·k. */
class Uklad(val ox: Double, val oy: Double, val k: Double, val lv: Int, val win: DoubleArray, val out: Array<FloatArray?>, val same: IntArray, val kreski: Array<List<Kreska>?>, private val cs: List<ParLine>) {
    private val poId: Map<String, List<Pair<FloatArray, FloatArray>>> by lazy(LazyThreadSafetyMode.PUBLICATION) { val w = HashMap<String, ArrayList<Pair<FloatArray, FloatArray>>>()
        cs.forEachIndexed { i, c -> val a = if (same[i] == i) out[i] else null; if (a != null) { val n = a.size / 2; val bb = ArrayList<Float>(); var s = 0
            while (s < n - 1) { var x0 = 1e9f; var y0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f; for (j in s..min(n - 1, s + 16)) { val x = a[2 * j]; val y = a[2 * j + 1]; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }; bb.add(x0); bb.add(y0); bb.add(x1); bb.add(y1); s += 16 }
            w.getOrPut(c.id) { ArrayList() }.add(a to bb.toFloatArray()) } }; w }

    /** najbliższy punkt narysowanej linii [id]: x, y (jednostki mapy), odległość², kierunek x, y – albo null, gdy dalej niż [lim] */
    fun blisko(id: String, x: Double, y: Double, lim: Double): DoubleArray? { val px = (x - ox) / k; val py = (y - oy) / k; var r = lim / k; var b: DoubleArray? = null
        poId[id]?.forEach { (a, bb) -> var q = 0; while (q < bb.size) { if (!(px < bb[q] - r || py < bb[q + 1] - r || px > bb[q + 2] + r || py > bb[q + 3] + r)) { val s = q * 4
            for (j in s until min(a.size / 2 - 1, s + 16)) { val ax = a[2 * j].toDouble(); val ay = a[2 * j + 1].toDouble(); val dx = a[2 * j + 2] - ax; val dy = a[2 * j + 3] - ay; val l = dx * dx + dy * dy; val t = if (l > 0) (((px - ax) * dx + (py - ay) * dy) / l).coerceIn(0.0, 1.0) else 0.0
                val qx = ax + t * dx; val qy = ay + t * dy; val d = hypot(qx - px, qy - py); if (d < r) { r = d; b = doubleArrayOf(qx, qy, dx, dy) } } }; q += 4 } }
        return b?.let { doubleArrayOf(ox + it[0] * k, oy + it[1] * k, (r * k) * (r * k), it[2], it[3]) } }
}

class Wiazki(private val cs: List<ParLine>, private val W: Double = 5.0) {
    private val ord = kolejnosc(cs).reversed()
    private val ly = arrayOfNulls<Rozklad2>(KL.size); private val sk = HashMap<Double, Szkielet>()
    /** ile punktów mają przebiegi – duże zestawy liczy się w tle */ val punkty = cs.sumOf { it.c.size / 2 }

    fun geo(k: Double, win: DoubleArray, cur: Int? = null): Uklad { val lv = poziom(k, cur); val l = ly[lv] ?: run { val rs = max(.42, 6 * KL[lv]); val s = sk.getOrPut(rs) { szkielet(cs, rs) }; Rozklad2(cs, .9 * W * KL[lv], s) }.also { ly[lv] = it }
        val g = Geo(l, k, win); return Uklad(g.ox, g.oy, k, lv, win, g.out, l.same, kreski(g), cs) }

    companion object {
        internal val KL = doubleArrayOf(.0042, .0067, .0107, .0171, .0273, .0437, .07, .112, .18, .283, .458, .733, 1.17)
        private fun nr(q: Double): Int { val i = KL.indexOfFirst { q <= it }; return if (i < 0) KL.size - 1 else i }
        /** poziom powiększenia układu; przy granicy zostaje dotychczasowy */
        fun poziom(k: Double, cur: Int?): Int { val l = nr(k); return if (cur != null && cur != l && (nr(k * 1.06) == cur || nr(k / 1.06) == cur)) cur else l }
        /** kolejność rysowania od spodu: blade odnogi, potem według rodzaju – tramwaje i pociągi na wierzchu */
        fun kolejnosc(cs: List<ParLine>): List<Int> = cs.indices.sortedWith { a, b -> val p = cs[b].pale.compareTo(cs[a].pale); if (p != 0) p else if (cs[a].o != cs[b].o) cs[b].o - cs[a].o else a - b }
        private const val M = 4194304L
        private fun ek(a: Int, b: Int) = if (a < b) a * M + b else b * M + a
        private fun h(x: Double, y: Double) = sqrt(x * x + y * y)
        private fun jed(l: Double) = if (l == 0.0) 1.0 else l
    }

    // ---------- 1) szkielet ----------
    internal class Szkielet(val vx: DBuf, val vy: DBuf, val sq: Array<IntArray?>, val gid: IntArray)

    private fun szkielet(cs: List<ParLine>, RS: Double): Szkielet { val S = RS * .6; val C = RS * 1.2; val COS = .75
        val gm = HashMap<String, Int>(); val gid = IntArray(cs.size) { gm.getOrPut(cs[it].g) { gm.size } }
        val VX = DBuf(4096); val VY = DBuf(4096); val DX = DBuf(4096); val DY = DBuf(4096); val VM = IntBuf(4096); val VO = IntBuf(4096); val VI = IntBuf(4096); val dead = IntBuf(4096); val adj = ArrayList<IntBuf>(); val grid = MapaL<IntBuf>(4096)
        fun cell(x: Double, y: Double) = floor(x / C).toLong() * 100003L + floor(y / C).toLong()
        fun gadd(id: Int) { grid.lub(cell(VX.a[id], VY.a[id])) { IntBuf(4) }.add(id) }
        fun newV(x: Double, y: Double, dx: Double, dy: Double, m: Int, o: Int, i: Int): Int { val id = VX.s; VX.add(x); VY.add(y); DX.add(dx); DY.add(dy); VM.add(m); VO.add(o); VI.add(i); dead.add(0); adj.add(IntBuf(4)); gadd(id); return id }
        fun moveV(id: Int, x: Double, y: Double) { grid.get(cell(VX.a[id], VY.a[id]))?.let { l -> val j = l.gdzie(id); if (j >= 0) l.usun(j) }; VX.a[id] = x; VY.a[id] = y; gadd(id) }
        fun nearV(x: Double, y: Double, dx: Double, dy: Double, m: Int, o: Int, i: Int): Int { var best = -1; var bd = RS * RS; val cx = floor(x / C).toLong(); val cy = floor(y / C).toLong()
            for (a in cx - 1..cx + 1) for (b in cy - 1..cy + 1) { val l = grid.get(a * 100003L + b) ?: continue
                for (z in 0 until l.s) { val v = l.a[z]; if (dead.a[v] != 0 || VM.a[v] != m || (VO.a[v] == o && abs(VI.a[v] - i) < 15)) continue; val ex = VX.a[v] - x; val ey = VY.a[v] - y; val d = ex * ex + ey * ey; if (d >= bd) continue
                    if (abs(DX.a[v] * dx + DY.a[v] * dy) < COS) continue; bd = d; best = v } }; return best }
        // sąsiedzi punktu: także własne, dopiero układane punkty tego samego przebiegu
        var cur = -1; var cid = IntArray(0)
        fun nbr(v: Int): IntBuf { if (VO.a[v] != cur) return adj[v]; val i = VI.a[v]; val o = adj[v].kopia(2); for (j in intArrayOf(i - 1, i + 1)) { val w = if (j >= 0 && j < cid.size) cid[j] else -1; if (w >= 0 && w != v && dead.a[w] == 0 && !o.ma(w)) o.add(w) }; return o }
        // linia, która już biegnie po szkielecie, trzyma się tej samej nitki, dopóki ta jest w pobliżu
        val RT = (RS * 1.25) * (RS * 1.25); val seen = IntBuf(64)
        fun trackV(u: Int, u0: Int, x: Double, y: Double, dx: Double, dy: Double, o: Int, i: Int): Int { var best = -1; var bd = RT; seen.s = 0; seen.add(u); seen.add(u0); var fr = IntBuf(4).apply { add(u) }; var h = 0
            while (h <= 3 && fr.s > 0) { val nf = IntBuf(8); for (z in 0 until fr.s) { val v = fr.a[z]; if (dead.a[v] == 0 && !(VO.a[v] == o && abs(VI.a[v] - i) < 15)) { val ex = VX.a[v] - x; val ey = VY.a[v] - y; val d = ex * ex + ey * ey; if (d < bd && abs(DX.a[v] * dx + DY.a[v] * dy) >= COS) { bd = d; best = v } }
                if (h < 3) { val n = nbr(v); for (q in 0 until n.s) { val w = n.a[q]; if (!seen.ma(w)) { seen.add(w); nf.add(w) } } } }; fr = nf; h++ }
            return best }
        fun link(a: Int, b: Int) { if (a != b && !adj[a].ma(b)) { adj[a].add(b); adj[b].add(a) } }
        fun dist(a: Int, b: Int) = hypot(VX.a[a] - VX.a[b], VY.a[a] - VY.a[b])
        fun bfs(a: Int, b: Int): IntArray? { val lim = 2.2 * dist(a, b) + 2 * S; val prev = HashMap<Int, Int>(); prev[a] = -1; var fr = IntBuf(4).apply { add(a) }; var d = 0
            while (d < 6 && fr.s > 0 && prev.size < 500) { val nf = IntBuf(16)
                for (z in 0 until fr.s) { val u = fr.a[z]; val n = nbr(u); for (q in 0 until n.s) { val w = n.a[q]; if (w in prev) continue; prev[w] = u
                    if (w == b) { val p = IntBuf(8); var x = b; while (x != -1) { p.add(x); x = prev.getValue(x) }; val r = p.out().reversedArray(); var len = 0.0; for (i in 1 until r.size) len += dist(r[i - 1], r[i]); return if (len <= lim) r else null }
                    nf.add(w) } }; fr = nf; d++ }
            return null }
        fun runsOf(sn: ByteArray): List<IntArray> { val r = ArrayList<IntArray>(); var k0 = 0; for (i in 1..sn.size) if (i == sn.size || sn[i] != sn[k0]) { r.add(intArrayOf(k0, i, sn[k0].toInt())); k0 = i }; return r }
        fun clean(a: IntArray): IntArray { val o = IntBuf(a.size + 1); var pp = false; for (v in a) { if (v < 0) continue; if (o.s > 0 && o.a[o.s - 1] == v) continue; if (!pp && o.s > 1 && o.a[o.s - 2] == v) { o.s--; pp = true; continue }; pp = false; o.add(v) }; return o.out() }
        val len = DoubleArray(cs.size) { val c = cs[it].c; var l = 0.0; var i = 2; while (i < c.size) { l += hypot(c[i] - c[i - 2], c[i + 1] - c[i - 1]); i += 2 }; l }
        val SQ = arrayOfNulls<IntArray>(cs.size); val own = HashMap<String, LinkedHashMap<Int, IntBuf>>()
        cs.indices.sortedWith { x, y -> val p = cs[x].pale.compareTo(cs[y].pale); if (p != 0) p else if (cs[x].o != cs[y].o) cs[x].o - cs[y].o else len[y].compareTo(len[x]) }.forEach { si -> val m = cs[si].m; val pale = cs[si].pale; val O = own[cs[si].id]
            val px = DBuf(512); val py = DBuf(512); run { val c = cs[si].c; fun put(x: Double, y: Double) { if (px.s == 0 || abs(px.a[px.s - 1] - x) + abs(py.a[py.s - 1] - y) > 1e-6) { px.add(x); py.add(y) } }
                put(c[0], c[1]); var i = 2; while (i < c.size) { val ax = c[i - 2]; val ay = c[i - 1]; val bx = c[i]; val by = c[i + 1]; val n = max(1, ceil(hypot(bx - ax, by - ay) / S).toInt()); for (k in 1..n) put(ax + (bx - ax) * k / n, ay + (by - ay) * k / n); i += 2 } }
            val n = px.s; if (n < 2) return@forEach; val p0 = px.a; val p1 = py.a
            val dx = FloatArray(n); val dy = FloatArray(n); for (i in 0 until n) { val a = max(0, i - 2); val b = min(n - 1, i + 2); val x = p0[b] - p0[a]; val y = p1[b] - p1[a]; val l = jed(hypot(x, y)); dx[i] = (x / l).toFloat(); dy[i] = (y / l).toFloat() }
            val id = IntArray(n) { -1 }; val sn = ByteArray(n); var u = -1; var u0 = -1; cur = si; cid = id
            for (i in 0 until n) { val ex = dx[i].toDouble(); val ey = dy[i].toDouble(); var v = if (u >= 0) trackV(u, u0, p0[i], p1[i], ex, ey, si, i) else -1; if (v < 0) v = nearV(p0[i], p1[i], ex, ey, m, si, i)
                if (v >= 0) { if (v != u) { u0 = u; if (u0 >= 0 && !nbr(u0).ma(v)) { val q = bfs(u0, v); if (q != null && q.size > 2) u0 = q[q.size - 2] } }; u = v; id[i] = v; sn[i] = 1 }
                else { id[i] = newV(p0[i], p1[i], ex, ey, m, si, i); u = -1; u0 = -1 } }
            var R = runsOf(sn); if (R.size > 1) R.forEach { (a, b, v) -> if (v != 0 && b - a < 3) for (i in a until b) { id[i] = newV(p0[i], p1[i], dx[i].toDouble(), dy[i].toDouble(), m, si, i); sn[i] = 0 } }
            R = runsOf(sn); R.forEachIndexed { t, (a, b, v) -> if (v == 0 && t > 0 && t < R.size - 1 && b - a <= 4) for (i in a until b) { if (VO.a[id[i]] == si) dead.a[id[i]] = 1; id[i] = -1 } }
            R = runsOf(sn); val sx = FloatArray(n); val sy = FloatArray(n); val sh = BooleanArray(n)
            R.forEachIndexed { t, (a, b, v) -> if (v != 0 || id[a] < 0) return@forEachIndexed
                fun bend(bi: Int, dir: Int) { val ox = VX.a[id[bi]] - p0[bi]; val oy = VY.a[id[bi]] - p1[bi]; for (k in 1..3) { val i = bi + dir * k; if (i < a || i >= b) break; val w = 1 - k / 4.0; sx[i] = (sx[i] + ox * w).toFloat(); sy[i] = (sy[i] + oy * w).toFloat(); sh[i] = true } }
                if (t > 0 && R[t - 1][2] != 0) bend(a - 1, 1); if (t < R.size - 1 && R[t + 1][2] != 0) bend(b, -1) }
            for (i in 0 until n) if (sh[i] && id[i] >= 0 && VO.a[id[i]] == si) moveV(id[i], p0[i] + sx[i], p1[i] + sy[i])
            val sv = clean(id); if (sv.size < 2) return@forEach; val full = IntBuf(sv.size + 16); full.add(sv[0])
            for (i in 1 until sv.size) { val a = full.a[full.s - 1]; val b = sv[i]; if (a == b) continue
                if (!nbr(a).ma(b)) bfs(a, b)?.let { q -> for (j in 1 until q.size - 1) full.add(q[j]) }; full.add(b) }
            var fv = clean(full.out())
            if (pale && O != null) { // odnoga wariantu: zaczyna się i kończy na trasie podstawowej swojej linii (z krótkim odcinkiem tej trasy – ciągłość przesunięcia)
                fun d2(a: Int, b: Int): Double { val x = VX.a[a] - VX.a[b]; val y = VY.a[a] - VY.a[b]; return x * x + y * y }
                fun tie(f: IntArray): IntArray { val l = ArrayList<Int>(f.size + 8); f.forEach { l.add(it) }; val x = l[0]
                    if (x !in O) { var b = -1; var bd = RS * RS * 4.6; O.keys.forEach { v -> val d = d2(v, x); if (d < bd) { bd = d; b = v } }; if (b < 0) return f
                        if (l.size > 1 && d2(b, l[1]) < d2(x, l[1])) l.removeAt(0)
                        if (l[0] != b) { val q = if (!adj[b].ma(l[0])) bfs(b, l[0]) else null; if (q != null) l.addAll(0, q.dropLast(1)) else l.add(0, b) } }
                    var s = 0; while (s < 4 && l.size > 1) { val v = l[0]; val w = l[1]; val ax = VX.a[w] - VX.a[v]; val ay = VY.a[w] - VY.a[v]; val al = jed(hypot(ax, ay)); var b = -1; var bc = .5
                        O[v]?.let { z0 -> for (zi in 0 until z0.s) { val z = z0.a[zi]; if (z == w) continue; val ex = VX.a[v] - VX.a[z]; val ey = VY.a[v] - VY.a[z]; val c = (ex * ax + ey * ay) / al / jed(hypot(ex, ey)); if (c > bc) { bc = c; b = z } } }
                        if (b < 0 || b in l) break; l.add(0, b); s++ }
                    return l.toIntArray() }
                fv = tie(fv); fv = tie(fv.reversedArray()).reversedArray(); fv = clean(fv) }
            if (fv.size < 2) return@forEach; SQ[si] = fv; for (i in 1 until fv.size) link(fv[i - 1], fv[i])
            if (!pale) { val o = own.getOrPut(cs[si].id) { LinkedHashMap() }; for (i in fv.indices) { val l = o.getOrPut(fv[i]) { IntBuf(4) }; if (i > 0) l.add(fv[i - 1]); if (i < fv.size - 1) l.add(fv[i + 1]) } } }
        return Szkielet(VX, VY, SQ, gid) }

    // ---------- 2) odcinki, kolejność linii, złączenia ----------
    internal class Odc(val s: Int, val o: Int, val tk: Boolean = false)
    internal class Seg(val v: IntArray, val g: IntArray, val so: Map<Int, Int>) { var ord = IntArray(0); var n = 0; var w = 0.0; val pos = HashMap<Int, Double>(); var pl = 0.0; var pr = 0.0; var bb = DoubleArray(4); var rl = 0.0; fun pelna(g: Int) = so[g] == 1 }
    internal class Zlacze(val a: Int, val b: Int, val oo: Int, val cos: Double, val v: Int) { val gs = LinkedHashMap<Int, Int>(); var w = 0.0; var str = false; var r: List<Pair<Int, Double>> = emptyList(); var on = 0 }
    private class Ulica(val v: IntArray, val n: Int, val L: Double)
    private class Krok(val pri: Double, val rodzaj: Int, val s: Int, val x: Double = 0.0, val y: Double = 0.0, val p: IntArray? = null, val q: IntArray? = null, val mp: IntBuf? = null, val z: Int = 0, val a: Int = 0)
    private class Zbior(val so: Boolean) { val l = LinkedHashSet<Int>() }

    internal class Rozklad2(val cs: List<ParLine>, val K: Double, S0: Szkielet) {
        val STR = .78; val VX = S0.vx.kopia(); val VY = S0.vy.kopia(); val SQ = S0.sq.copyOf(); val gid = S0.gid
        val segs = ArrayList<Seg>(); val TR: Array<ArrayList<Odc>?>; val same: IntArray; val root: IntArray; val sgn: IntArray; val off: DoubleArray; val ez: DoubleArray; val hm: DoubleArray; val fx: BooleanArray; val EZ = HashMap<Long, Double>(); val strP = HashSet<Long>(); val jx = HashMap<Int, HashSet<Int>>()
        fun ezk(e: Int, o: Int, g: Int) = (e.toLong() shl 40) or (o.toLong() shl 16) or g.toLong()
        fun dist(a: Int, b: Int): Double { val x = VX.a[a] - VX.a[b]; val y = VY.a[a] - VY.a[b]; return sqrt(x * x + y * y) }

        /** uproszczenie dla skali: ulice bliższe niż szerokość ich wiązek i skrzyżowania mniejsze niż ta szerokość składane w jedno */
        private fun uprosc(S0: Szkielet) { val OX = VX.kopia(); val OY = VY.kopia(); val RZ = .6; val bg = SQ.indices.sortedWith { a, b -> if (gid[a] != gid[b]) gid[a] - gid[b] else a - b }
            fun tipsOf(q: IntArray): HashSet<Int>? { var t: HashSet<Int>? = null; for (i in 1 until q.size - 1) if (q[i - 1] == q[i + 1]) (t ?: HashSet<Int>().also { t = it }).add(q[i]); return t }
            val tips = Array(SQ.size) { SQ[it]?.let(::tipsOf) }
            fun real(si: Int, v: Int): Double { var m = 1e18; val x0 = VX.a[v]; val y0 = VY.a[v]; for (u in S0.sq[si]!!) { val x = S0.vx.a[u] - x0; val y = S0.vy.a[u] - y0; val d = x * x + y * y; if (d < m) m = d }; return sqrt(m) }
            val BX = arrayOf(VX.kopia(), VY.kopia(), VX.kopia(), VY.kopia())
            fun away(v: Int, x: Double, y: Double) = h(max(x - BX[0].a[v], BX[2].a[v] - x), max(y - BX[1].a[v], BX[3].a[v] - y))
            fun lm(n: Int) = K * (.3 * n + 4) * max(1.0, K / .5)
            fun join(v: Int, u: Int) { if (v != u) for (j in 0 until 4) { val b = BX[j].a; b[u] = if (j < 2) min(b[u], b[v]) else max(b[u], b[v]) } }
            var act: Set<Int>? = null; var it = -1; var pr = 0; var pts = 0L; var fin = 0
            while (true) { it++; if (!(it < 80 && pts < 4000000L)) break
                val ad = ArrayList<IntBuf?>(VX.s + 64); for (i in 0 until VX.s) ad.add(null)
                fun put(a: Int, b: Int, g: Int) { val l = ad[a]; if (l == null) { ad[a] = IntBuf(6).apply { add(b); add(1); add(g) }; return }; var j = 0; while (j < l.s) { if (l.a[j] == b) { if (l.a[j + 2] != g) { l.a[j + 1]++; l.a[j + 2] = g }; return }; j += 3 }; l.add(b); l.add(1); l.add(g) }
                for (si in bg) { val q = SQ[si] ?: continue; val g = gid[si]; pts += q.size; for (i in 1 until q.size) { put(q[i - 1], q[i], g); put(q[i], q[i - 1], g) } }
                fun nw(a: Int, b: Int): Int { val l = ad[a]; if (l != null) { var j = 0; while (j < l.s) { if (l.a[j] == b) return l.a[j + 1]; j += 3 } }; return 1 }
                val ak = act; fun on(v: Int) = ak == null || v in ak
                // ulice wychodzące ze skrzyżowania prawie w tym samym kierunku: na dłuższym boku punkt naprzeciw końca krótszego
                val sp = LinkedHashMap<Long, Int>(); val mk = BooleanArray(VX.s)
                for (v in 0 until ad.size) { val l = ad[v]; if (l == null || l.s < 9 || !on(v)) continue; var i = 0
                    while (i < l.s) { val a = l.a[i]; val ax = VX.a[a] - VX.a[v]; val ay = VY.a[a] - VY.a[v]; val la = h(ax, ay); if (la != 0.0) { var j = 0
                        while (j < l.s) { if (i != j) { val b = l.a[j]; val bx = VX.a[b] - VX.a[v]; val by = VY.a[b] - VY.a[v]; val lb = h(bx, by); if (!(la > .85 * lb)) { val t = (ax * bx + ay * by) / lb; val d = abs(ax * by - ay * bx) / lb
                            if (!(t < .3 * la || d > RZ * la || d > 4 * K || t > .9 * lb || t < .3 * K)) { val k = ek(v, b); if (k !in sp) { val m = VX.s; VX.add(VX.a[v] + bx * t / lb); VY.add(VY.a[v] + by * t / lb); OX.add(VX.a[m]); OY.add(VY.a[m]); for (c in 0 until 4) BX[c].add(BX[c].a[v] + (BX[c].a[b] - BX[c].a[v]) * t / lb); sp[k] = m; mk[v] = true; mk[b] = true } } } }; j += 3 } }; i += 3 } }
                if (sp.isNotEmpty()) { for (si in SQ.indices) { val q = SQ[si] ?: continue; var o: IntBuf? = null; for (i in 1 until q.size) { val m = if (mk[q[i - 1]] && mk[q[i]]) sp[ek(q[i - 1], q[i])] else null; if (m != null) { if (o == null) { o = IntBuf(q.size + 8); for (z in 0 until i) o.add(q[z]) }; o.add(m) }; o?.add(q[i]) }; if (o != null) SQ[si] = o.out() }
                    sp.forEach { (k, m) -> val a = (k / M).toInt(); val b = (k % M).toInt(); val la = ad[a]!!; val lb = ad[b]!!; val n = nw(a, b); var x = 0; while (la.a[x] != b) x += 3; la.a[x] = m; x = 0; while (lb.a[x] != a) x += 3; lb.a[x] = m; while (ad.size <= m) ad.add(null); ad[m] = IntBuf(6).apply { add(a); add(n); add(-1); add(b); add(n); add(-1) } } }
                // ulice między skrzyżowaniami; inc[v] = [ulica·2 + który koniec]
                val sg = ArrayList<Ulica>(); val inc = arrayOfNulls<IntBuf>(ad.size); for (v in 0 until ad.size) { val l = ad[v]; if (l != null && l.s != 6) inc[v] = IntBuf(6) }
                for (v in inc.indices) { if (inc[v] == null) continue; val l0 = ad[v]!!; var j = 0
                    while (j < l0.s) { var a = v; var b = l0.a[j]; var n = l0.a[j + 1]; var L = dist(a, b); val ch = IntBuf(16); ch.add(a); ch.add(b)
                        while (inc[b] == null) { val l = ad[b]!!; val x = if (l.a[0] == a) 3 else 0; a = b; b = l.a[x]; ch.add(b); if (l.a[x + 1] > n) n = l.a[x + 1]; L += dist(a, b) }
                        if (!(v > b || v == b && ch.a[1] > ch.a[ch.s - 2])) { val s = sg.size; sg.add(Ulica(ch.out(), n, L)); inc[v]!!.add(2 * s); inc[b]!!.add(2 * s + 1) }; j += 3 } }
                // zawrotki krótsze niż pół szerokości wiązki, z której odchodzą – pominięte; końce kawałków linii tuż przy skrzyżowaniu – na skrzyżowaniu
                run { var ch = false; val nd = HashMap<Int, IntArray>(); fun len(p: IntArray): Double { var l = 0.0; for (i in 1 until p.size) l += dist(p[i - 1], p[i]); return l }; val pe = pr++ < 3 || fin == 1; if (fin == 1) fin = 2
                    if (pe) sg.forEach { g -> for (e in 0..1) { val c = if (e == 1) g.v.reversedArray() else g.v; var mx = 0.0; var l = 0.0; val ic = inc[c[0]]!!; for (z in 0 until ic.s) mx = max(mx, sg[ic.a[z] shr 1].n.toDouble()); mx = min(mx * K / 2, g.L * .45); for (i in 1 until c.size - 1) { l += dist(c[i - 1], c[i]); if (l > mx) break; nd[c[i]] = c.copyOf(i + 1) } } }
                    for (si in SQ.indices) { var o = SQ[si] ?: continue; var m = false
                        if (tips[si] != null) { var i = 1; while (i < o.size - 1) { if (o[i - 1] != o[i + 1]) { i++; continue }; var a = 1; var l = dist(o[i], o[i - 1]); while (i - a - 1 >= 0 && i + a + 1 < o.size && o[i - a - 1] == o[i + a + 1]) { a++; l += dist(o[i - a], o[i - a + 1]) }
                            val b = i - a; val n = max(if (b > 0) nw(o[b - 1], o[b]) else 1, if (i + a + 1 < o.size) nw(o[i + a], o[i + a + 1]) else 1)
                            if ((l < K / 2 * (n + 1) || l < 3 * real(si, o[i])) && o.size - 2 * a > 1) { o = o.copyOf(b) + o.copyOfRange(i + a, o.size); m = true; i = max(1, b) } else i++ } }
                        if (pe) for (e in 0..1) { val p = nd[o[0]]; if (p != null && o.size > 2 && (cs[si].pale || len(p) < 8 * K)) { if (o[1] != p[p.size - 2]) { o = p.copyOf(p.size - 1) + o; m = true } else if (o.size > p.size + 1) { o = o.copyOfRange(p.size - 1, o.size); m = true } }; o = o.reversedArray() }
                        if (m && o.size > 1) { SQ[si] = o; tips[si] = tipsOf(o); ch = true } }
                    ch }.let { if (it) continue }
                fun kier(se: Int, d: Double): DoubleArray { val c = sg[se shr 1].v; val e = se and 1; val m = c.size; val st = if (e == 1) -1 else 1; var l = 0.0; var j = if (e == 1) m - 1 else 0; val v = c[j]; while (j + st >= 0 && j + st < m) { l += dist(c[j], c[j + st]); j += st; if (l >= d) break }; val q = c[j]; val x = VX.a[q] - VX.a[v]; val y = VY.a[q] - VY.a[v]; val r = jed(h(x, y)); return doubleArrayOf(x / r, y / r) }
                val ops = ArrayList<Krok>()
                sg.forEachIndexed { s, g -> val u = g.v[0]; val w = g.v[g.v.size - 1]; if (!on(u) && !on(w)) return@forEachIndexed
                    if (u == w) { var r = 0.0; for (v in g.v) r = max(r, dist(v, u)); if (r < K * g.n * 1.2 && g.v.all { v -> away(v, VX.a[u], VY.a[u]) <= lm(g.n) * 1.5 }) ops.add(Krok(r / (K * g.n), 0, s)); return@forEachIndexed }
                    val iu = inc[u]!!; val iw = inc[w]!!; if (iu.s < 3 || iw.s < 3) return@forEachIndexed; var mx = 0; for (z in 0 until iu.s) mx += sg[iu.a[z] shr 1].n; for (z in 0 until iw.s) mx += sg[iw.a[z] shr 1].n; if (dist(u, w) > mx * K / 2) return@forEachIndexed
                    val d0 = kier(2 * s, g.L); fun wd(l: IntBuf): Double { var m = 0.0; for (z in 0 until l.s) { val t = l.a[z] shr 1; if (t == s) continue; val d = kier(l.a[z], max(3, sg[t].n) * K); m = max(m, sg[t].n * abs(d[0] * d0[1] - d[1] * d0[0])) }; return m }
                    val l = dist(u, w); val ti = l < 1.5 * K && g.L < 4 * K; val th = max(if (ti) 1.5 * K else 0.0, (wd(iu) + wd(iw)) / 2 * K); if (l >= th || g.L >= 2.5 * th) return@forEachIndexed
                    var a = 0; var b = 0; var m = 0; for (z in 0 until iu.s) { val t = iu.a[z] shr 1; if (t != s) { a += sg[t].n; m = max(m, sg[t].n) } }; for (z in 0 until iw.s) { val t = iw.a[z] shr 1; if (t != s) { b += sg[t].n; m = max(m, sg[t].n) } }
                    val x = (VX.a[u] * a + VX.a[w] * b) / (a + b); val y = (VY.a[u] * a + VY.a[w] * b) / (a + b); val lm = lm(m) * (if (ti || l < .4 * th) 1.6 else 1.0)
                    if (away(u, x, y) <= lm && away(w, x, y) <= lm) ops.add(Krok(l / th, 1, s, x, y)) }
                for (u in inc.indices) { val l = inc[u]; if (l == null || !on(u)) continue
                    for (i in 0 until l.s) for (j in 0 until l.s) { if (i == j) continue; val a = l.a[i] shr 1; val b = l.a[j] shr 1; if (a == b) continue; val A = sg[a]; val B = sg[b]; if (A.n < B.n || A.n == B.n && (A.L < B.L || A.L == B.L && a > b)) continue
                        // ulica q (węższa) przy p: najbliższe punkty po kolei, dopóki odległość mniejsza niż połowa sumy szerokości
                        val th = ((A.n + B.n) / 2.0 + .4) * K; val p = if (l.a[i] and 1 == 1) A.v.reversedArray() else A.v; val q = if (l.a[j] and 1 == 1) B.v.reversedArray() else B.v; val mp = IntBuf(16); mp.add(0); var ja = 0; var z = 0; var tB = 0.0; var tA = 0.0; var lb = 0.0; var zr = 0; var tr = 0.0
                        for (x in 1 until q.size) { val X = OX.a[q[x]]; val Y = OY.a[q[x]]; val sl = dist(q[x - 1], q[x]); lb += sl; var bd = 1e18; var bj = ja; var ll0 = 0.0; var y = ja
                            while (y < p.size && ll0 <= sl * 3 + th * 2) { if (y > ja) ll0 += dist(p[y - 1], p[y]); val x1 = OX.a[p[y]]; val y1 = OY.a[p[y]]; var d = (x1 - X) * (x1 - X) + (y1 - Y) * (y1 - Y)
                                if (y > 0) { val x0 = OX.a[p[y - 1]]; val y0 = OY.a[p[y - 1]]; val dx = x1 - x0; val dy = y1 - y0; val ll = dx * dx + dy * dy; if (ll != 0.0) { val t = ((X - x0) * dx + (Y - y0) * dy) / ll; if (t > 0 && t < 1) { val c = (X - x0) * dy - (Y - y0) * dx; d = min(d, c * c / ll) } } }
                                if (d < bd - 1e-9) { bd = d; bj = y }; y++ }
                            bd = sqrt(bd); if (bd >= th || away(q[x], VX.a[p[bj]], VY.a[p[bj]]) > lm(A.n + B.n)) break; ja = bj; mp.add(bj); z = x; tB = lb; if (bd <= RZ * lb) { zr = x; tr = lb } }
                        if (z == 0) continue; for (y in 1..ja) tA += dist(p[y - 1], p[y]); val full = z == q.size - 1
                        if (full && q[z] == p[p.size - 1] && u != q[z]) { mp.a[z] = p.size - 1; ops.add(Krok(.2, 2, b, 0.0, 0.0, p, q, mp, z, a)); continue }
                        if (full && tB > 1.1 * th && q[z] != u && tA >= .55 * tB) { ops.add(Krok(.5 + th / tB, 2, b, 0.0, 0.0, p, q, mp, z, a)); continue }
                        if (zr != 0 && tr >= .6 * K && q[zr] != u && mp.a[zr] != 0) ops.add(Krok(1 + K / tr, 2, b, 0.0, 0.0, p, q, mp, zr, a)) } }
                if (ops.isEmpty()) { if (fin != 0) break; fin = 1; act = HashSet(); continue }
                val kroki = ops.sortedWith { x, y -> x.pri.compareTo(y.pri) }; val rep = IntArray(VX.s) { it }; val busy = HashSet<Int>(); val xp = HashMap<Long, IntArray>(); val mx = BooleanArray(rep.size); val act2 = HashSet<Int>()
                // przesunięcie skrzyżowania: ulice, które się w nim schodzą, dochodzą do nowego miejsca łagodnie
                fun bend(c: IntArray, dx: Double, dy: Double) { var L = 0.0; for (i in 1 until c.size) L += dist(c[i - 1], c[i]); val R = min(L, max(16 * K, 2.5 * h(dx, dy))); var l = 0.0; var px = VX.a[c[0]]; var py = VY.a[c[0]]
                    for (i in 1 until c.size - 1) { l += h(VX.a[c[i]] - px, VY.a[c[i]] - py); px = VX.a[c[i]]; py = VY.a[c[i]]; if (l >= R) break; val t = 1 - l / R; val w = t * t * (3 - 2 * t); VX.a[c[i]] += dx * w; VY.a[c[i]] += dy * w } }
                fun mv(v: Int, x: Double, y: Double, no: Int) { val dx = x - VX.a[v]; val dy = y - VY.a[v]; if (dx == 0.0 && dy == 0.0) return; val l = inc[v]!!; for (z in 0 until l.s) { val t = l.a[z] shr 1; if (t != no) bend(if (l.a[z] and 1 == 1) sg[t].v.reversedArray() else sg[t].v, dx, dy) }; VX.a[v] = x; VY.a[v] = y }
                fun lock(v: Int) { busy.add(v); inc[v]?.let { l -> for (z in 0 until l.s) { val c = sg[l.a[z] shr 1].v; busy.add(c[0]); busy.add(c[c.size - 1]) } } }
                for (o in kroki) { val g = sg[o.s]; val u = g.v[0]; val w = g.v[g.v.size - 1]; val A = if (o.rodzaj == 2) sg[o.a] else g; val a0 = A.v[0]; val a1 = A.v[A.v.size - 1]; if (u in busy || w in busy || a0 in busy || a1 in busy) { act2.add(u); act2.add(w); act2.add(a0); act2.add(a1); continue }
                    lock(u); lock(w); lock(a0); lock(a1)
                    if (o.rodzaj == 0) for (v in g.v) { rep[v] = u; join(v, u) }
                    else if (o.rodzaj == 1) { mv(u, o.x, o.y, o.s); mv(w, o.x, o.y, o.s); for (v in g.v) { rep[v] = u; join(v, u) } }
                    else { val p = o.p!!; val q = o.q!!; val mp = o.mp!!.a; val z = o.z; val e = q[z]; val t = p[mp[z]]; if (z < q.size - 1) bend(q.copyOfRange(z, q.size), VX.a[t] - VX.a[e], VY.a[t] - VY.a[e]) else if (e != t) mv(e, VX.a[t], VY.a[t], o.s); act2.add(t)
                        for (i in 1..z) { val m0 = mp[i - 1]; val m1 = mp[i]; rep[q[i]] = p[m1]; join(q[i], p[m1]); if (m1 > m0 + 1) { xp[ek(p[m0], p[m1])] = p.copyOfRange(m0, m1 + 1); mx[p[m0]] = true; mx[p[m1]] = true } } } }
                fun rt(v0: Int): Int { var v = v0; while (rep[v] != v) v = rep[v]; return v }
                for (si in SQ.indices) { val q = SQ[si] ?: continue; if (q.none { rep[it] != it || mx[it] }) continue; var w = IntArray(q.size) { rt(q[it]) }
                    if (xp.isNotEmpty()) { val o = IntBuf(w.size + 16); o.add(w[0]); for (i in 1 until w.size) { val e = if (w[i - 1] != w[i] && mx[w[i - 1]] && mx[w[i]]) xp[ek(w[i - 1], w[i])] else null; if (e != null) { val f = if (e[0] == w[i - 1]) e else e.reversedArray(); for (j in 1 until f.size - 1) o.add(f[j]) }; o.add(w[i]) }; w = o.out() }
                    val o = IntBuf(w.size); for (v in w) if (o.s == 0 || o.a[o.s - 1] != v) o.add(v); SQ[si] = if (o.s > 1) o.out() else null; tips[si] = SQ[si]?.let(::tipsOf) }
                act2.addAll(busy); act = act2.mapTo(HashSet()) { rt(it) } } }

        init { uprosc(S0)
            val adj = Array(VX.s) { IntBuf(3) }; val fix = HashSet<Int>(); val E = LinkedHashMap<Long, LinkedHashMap<Int, Int>>()
            SQ.forEachIndexed { si, q -> if (q == null) return@forEachIndexed; val pale = cs[si].pale; val g = gid[si]; fix.add(q[0]); fix.add(q[q.size - 1])
                for (i in 1 until q.size) { val a = q[i - 1]; val b = q[i]; if (a != b && !adj[a].ma(b)) { adj[a].add(b); adj[b].add(a) }; if (i < q.size - 1 && q[i + 1] == a) fix.add(b); val e = E.getOrPut(ek(a, b)) { LinkedHashMap(4) }; if (!pale || g !in e) e[g] = if (pale) 0 else 1 } }
            // odcinki o stałym zestawie linii
            val sig = HashMap<Long, IntArray>(E.size * 2); E.forEach { (k, e) -> val a = IntArray(e.size); var i = 0; e.forEach { (g, s) -> a[i++] = g * 2 + s }; a.sort(); sig[k] = a }
            fun junc(v: Int): Boolean { val a = adj[v]; return a.s != 2 || v in fix || !sig[ek(v, a.a[0])].contentEquals(sig[ek(v, a.a[1])]) }
            val segOf = HashMap<Long, LongArray>(E.size * 2)
            E.forEach { (k, e) -> if (k in segOf) return@forEach; val a = (k / M).toInt(); val b = (k % M).toInt(); val fw = IntBuf(16); val bw = IntBuf(16); var cyc = false
                var prev = a; var cur = b; while (!junc(cur)) { val nx = if (adj[cur].a[0] == prev) adj[cur].a[1] else adj[cur].a[0]; fw.add(nx); if (nx == a) { cyc = true; break }; prev = cur; cur = nx; if (fw.s > 200000) break }
                if (!cyc) { prev = b; cur = a; while (!junc(cur)) { val nx = if (adj[cur].a[0] == prev) adj[cur].a[1] else adj[cur].a[0]; bw.add(nx); prev = cur; cur = nx; if (bw.s > 200000) break } }
                val ch = bw.out().reversedArray() + intArrayOf(a, b) + fw.out(); val si = segs.size; for (i in 1 until ch.size) segOf[ek(ch[i - 1], ch[i])] = longArrayOf(si.toLong(), ch[i - 1].toLong()); segs.add(Seg(ch, e.keys.sorted().toIntArray(), e)) }
            // przebiegi jako ciągi odcinków
            val T = HashMap<Long, HashMap<Int, Zbior>>(); fun addT(s: Int, v: Int, g: Int, t: Int, so: Boolean) { val m = T.getOrPut(s * M + v) { HashMap() }; var st = m[g]; if (st == null || so && !st.so) { st = Zbior(so); m[g] = st } else if (st.so && !so) return; st.l.add(t) }
            TR = Array(SQ.size) { si -> val sv = SQ[si] ?: return@Array null; val o = ArrayList<Odc>(); var i = 0
                while (i < sv.size - 1) { val (s0, f) = segOf.getValue(ek(sv[i], sv[i + 1])); val s = s0.toInt(); val n = segs[s].v.size - 1; val oo = if (sv[i].toLong() == f) 1 else -1
                    if (o.isNotEmpty()) { val q = o[o.size - 1].s; if (q != s) { val so = !cs[si].pale; addT(q, sv[i], gid[si], s, so); addT(s, sv[i], gid[si], q, so) } }
                    o.add(Odc(s, oo)); i += n }; o }
            /* linia zapisana w kilku kawałkach: kawałek kończący się na skrzyżowaniu, przez które ta sama linia jedzie dalej innym kawałkiem, wie o dalszym ciągu (sam styk) */
            run { val EN = HashMap<Int, IntBuf>(); val CN = HashSet<Long>(); fun ve(e: Int): Int { val c = segs[e shr 1].v; return if (e and 1 == 1) c[c.size - 1] else c[0] }; for (i in segs.indices) for (e in intArrayOf(2 * i, 2 * i + 1)) EN.getOrPut(ve(e)) { IntBuf(4) }.add(e)
                fun xe(q: Odc, out: Boolean) = 2 * q.s + (if (out == (q.o > 0)) 1 else 0)
                fun dr(e: Int): DoubleArray { val c = segs[e shr 1].v; val n = c.size; val st = if (e and 1 == 1) -1 else 1; var j = if (e and 1 == 1) n - 1 else 0; var w = 0.0; val v = c[j]; while (j + st >= 0 && j + st < n && w < 6 * K) { w += dist(c[j], c[j + st]); j += st }; val x = VX.a[c[j]] - VX.a[v]; val y = VY.a[c[j]] - VY.a[v]; val l = jed(sqrt(x * x + y * y)); return doubleArrayOf(x / l, y / l) }
                TR.forEachIndexed { i, t -> if (t != null) for (j in 1 until t.size) { CN.add(xe(t[j - 1], true) * 4096L + gid[i]); CN.add(xe(t[j], false) * 4096L + gid[i]) } }
                TR.forEachIndexed { i, t -> if (t == null || cs[i].pale) return@forEachIndexed; val g = gid[i]; for (en in 0..1) { val e = xe(t[if (en == 1) t.size - 1 else 0], en == 1); if (e * 4096L + g in CN) continue; val v = ve(e); val A = dr(e); var b = .95; var bf = -1
                    val l = EN.getValue(v); for (z in 0 until l.s) { val f = l.a[z]; if (f shr 1 == e shr 1 || !segs[f shr 1].pelna(g)) continue; val B = dr(f); val c = -(A[0] * B[0] + A[1] * B[1]); if (c > b) { b = c; bf = f } }
                    if (bf < 0) continue; val x = Odc(bf shr 1, if ((bf and 1) == (if (en == 1) 0 else 1)) 1 else -1, true); if (en == 1) t.add(x) else t.add(0, x) } } }
            fun endV(s: Int, first: Boolean): Int { val v = segs[s].v; return if (first) v[0] else v[v.size - 1] }
            fun other(s: Int, v: Int): Int { val ch = segs[s].v; return if (ch[0] == v) ch[ch.size - 1] else ch[0] }
            val awM = arrayOfNulls<DoubleArray>(segs.size * 2)
            fun away(s: Int, v: Int): DoubleArray { val ch = segs[s].v; val pocz = ch[0] == v; val ix = 2 * s + (if (pocz) 0 else 1); awM[ix]?.let { return it }; val n = ch.size; var w = 0.0; var j = if (pocz) 0 else n - 1; val st = if (j != 0) -1 else 1; while (j + st >= 0 && j + st < n && w < 6 * K) { w += dist(ch[j], ch[j + st]); j += st }; val q = ch[j]; val x = VX.a[q] - VX.a[v]; val y = VY.a[q] - VY.a[v]; val l = jed(hypot(x, y)); return doubleArrayOf(x / l, y / l).also { awM[ix] = it } }
            fun turn(cur: Int, v: Int, set: Set<Int>): Double { val a = away(cur, v); val ix = -a[0]; val iy = -a[1]; var t = 0.0; set.forEach { s -> val o = away(s, v); var q = -atan2(ix * o[1] - iy * o[0], ix * o[0] + iy * o[1]); if (q < -3.1) q += 2 * Math.PI; t += q }; return t / set.size }
            fun away2(a: Int, b: Int, v: Int): Double { val p = away(a, v); val q = away(b, v); return -(p[0] * q[0] + p[1] * q[1]) }
            /* po której stronie G względem H rozchodzą się na danym końcu wspólnego przebiegu; wynik: strona i wierzchołek */
            fun side(s: Int, G: Int, H: Int, toLast: Boolean): Long { var cur = s; var v = endV(s, !toLast); var fb = 0; var fv = v; val was = HashSet<Int>(); was.add(s); fun w(a: Int, b: Int) = (a + 1L) * M + b
                for (step in 0 until 400) { val m = T[cur * M + v]; val TG = m?.get(G)?.l; val TH = m?.get(H)?.l; if (TG == null || TH == null) return if (fb != 0) w(fb, fv) else w(0, v)
                    var t1 = -1; TG.forEach { t -> if (t in TH && t !in was && (t1 < 0 || away2(cur, t, v) > away2(cur, t1, v))) t1 = t }
                    val eq = TG.size == 1 && TH.size == 1 && t1 >= 0; if (!eq) { val d = turn(cur, v, TG) - turn(cur, v, TH); val q = if (abs(d) < 1e-3) 0 else if (d > 0) 1 else -1; if (t1 < 0) return if (q != 0) w(q, v) else if (fb != 0) w(fb, fv) else w(0, v); if (fb == 0 && q != 0) { fb = q; fv = v } }
                    was.add(t1); v = other(t1, v); cur = t1 }
                return if (fb != 0) w(fb, fv) else w(0, v) }
            fun st(x: Long) = (x / M).toInt() - 1
            fun wi(x: Long) = (x % M).toInt()
            fun cmp(s: Int, G: Int, H: Int, pr: Int): Int { val x = side(s, G, H, true); val y = side(s, G, H, false); val f = st(x); val vf = wi(x); val b = -st(y); val vb = wi(y); var r = if (f != 0 && b != 0 && f != b) (if (if (pr != 0) pr > 0 else vf < vb) f else b) else if (f != 0) f else b; if (r == 0) r = (if (G < H) 1 else -1) * (if (vf <= vb) 1 else -1); return -r }
            /* kolejność na odcinku: liczba wygranych porównań, przy remisie samo porównanie */
            fun ordOf(s: Int, g: IntArray): IntArray { val n = g.size; if (n < 2) return g; val X = ArrayList<IntArray>(); val v1 = endV(s, false); val v0 = endV(s, true); var pa = 0.0
                for (i in 0 until n) for (j in 0 until i) { val a = side(s, g[i], g[j], true); val b = side(s, g[i], g[j], false); if (st(a) != 0 && st(a) == st(b)) { X.add(intArrayOf(g[i], g[j])); pa += (if (wi(a) == v1) 1 else 0) - (if (wi(b) == v0) 1 else 0) } }
                if (X.size > 30) { fun sn(v: Int, G: Int, H: Int): Double { val m = T[s * M + v]; val p = m?.get(G)?.l; val q = m?.get(H)?.l; var z = 0.0; if (p != null && q != null) p.forEach { x -> q.forEach { y -> if (x != y) { val A = away(x, v); val B = away(y, v); z = max(z, abs(A[0] * B[1] - A[1] * B[0])) } } }; return z }; pa = 0.0; for ((G, H) in X) pa += sn(v0, G, H) - sn(v1, G, H) }
                val pr = if (pa >= 0) 1 else -1; val w = IntArray(n); val c = IntArray(n * n); for (i in 0 until n) for (j in i + 1 until n) { val r = if (cmp(s, g[i], g[j], pr) < 0) 1 else -1; c[i * n + j] = r; c[j * n + i] = -r; w[if (r > 0) i else j]++ }
                val o = ArrayList<Int>(); for (i in 0 until n) { var p = o.size; while (p > 0 && (w[o[p - 1]] < w[i] || w[o[p - 1]] == w[i] && c[i * n + o[p - 1]] > 0)) p--; o.add(p, i) }; return IntArray(n) { g[o[it]] } }
            /* kolejność ustala najgęstszy odcinek, a sąsiednie ją przejmują */
            class Sasiad(val t: Int, val oo: Int, val e: Int) { val g = LinkedHashSet<Int>() }
            val NBS = Array(segs.size) { ArrayList<Sasiad>() }; TR.forEachIndexed { si, t -> if (t == null) return@forEachIndexed; for (i in 1 until t.size) { val p = t[i - 1]; val q = t[i]; if (p.s == q.s) continue; fun add(x: Int, y: Int, ex: Int) { val oo = p.o * q.o; val z = NBS[x].firstOrNull { it.t == y && it.oo == oo && it.e == ex } ?: Sasiad(y, oo, ex).also { NBS[x].add(it) }; z.g.add(gid[si]) }; add(p.s, q.s, p.o); add(q.s, p.s, -q.o) } }
            val ORD = arrayOfNulls<IntArray>(segs.size); val FR = LinkedHashMap<Int, Int>()
            fun ordN(s: Int): IntArray { val N = NBS[s].filter { ORD[it.t] != null }.sortedWith { x, y -> if (x.g.size != y.g.size) y.g.size - x.g.size else x.t - y.t }; if (N.isEmpty()) return ordOf(s, segs[s].g)
                val rel = HashMap<Int, Int>(); fun rk(a: Int, b: Int) = a * 4096 + b
                fun wsp(q: Sasiad): List<Int> { val l = ORD[q.t]!!.filter { it in q.g }; return if (q.oo < 0) l.reversed() else l }
                N.forEach { q -> val l = wsp(q); for (i in l.indices) for (j in i + 1 until l.size) { val k = rk(l[i], l[j]); if (k in rel) continue; rel[k] = 1; rel[rk(l[j], l[i])] = -1 } }
                val q0 = N[0]; val o = ArrayList(wsp(q0)); val has = o.toHashSet(); val rest = segs[s].g.filter { it !in has }; fun R(a: Int, b: Int): Int = rel[rk(a, b)] ?: if (cmp(s, a, b, q0.e) < 0) 1 else -1
                rest.map { g -> var w = 0; rest.forEach { h -> if (h != g) w += R(g, h) }; intArrayOf(g, w) }.sortedWith { x, y -> if (x[1] != y[1]) y[1] - x[1] else x[0] - y[0] }.forEach { (g) -> var c = 0; var b = 0; var bi = 0; for (i in o.indices) { c += R(o[i], g); if (c > b) { b = c; bi = i + 1 } }; o.add(bi, g) }; return o.toIntArray() }
            val SD = segs.indices.sortedWith { a, b -> if (segs[a].g.size != segs[b].g.size) segs[b].g.size - segs[a].g.size else if (segs[a].v.size != segs[b].v.size) segs[b].v.size - segs[a].v.size else a - b }
            for (s0 in SD) { if (ORD[s0] != null) continue; var s = s0; while (s >= 0) { ORD[s] = ordN(s); FR.remove(s); NBS[s].forEach { q -> if (ORD[q.t] == null) FR[q.t] = max(FR[q.t] ?: 0, q.g.size) }; s = -1; var w = 0; FR.forEach { (t, x) -> if (x > w || x == w && (segs[t].g.size > segs[s].g.size || segs[t].g.size == segs[s].g.size && t < s)) { w = x; s = t } } } }
            segs.forEachIndexed { s, sg -> var o = ORD[s]!!; val ns = o.sumOf { sg.so.getValue(it) }; var nl = 0
                /* blade odnogi po zewnętrznych stronach wiązki – linie pełne zawsze jedna przy drugiej, na środku ulicy */
                if (ns > 0 && ns < o.size) { val A = ArrayList<Int>(); val B = ArrayList<Int>(); val Z = ArrayList<Int>(); var c = 0; o.forEach { g -> if (sg.pelna(g)) { Z.add(g); c++ } else (if (c * 2 < ns || c * 2 == ns && A.size <= B.size) A else B).add(g) }; nl = A.size; o = (A + Z + B).toIntArray() }
                sg.ord = o; sg.n = o.size; sg.w = o.fold(0.0) { a, g -> a + (if (sg.pelna(g)) 1.0 else .25) }; val c0 = if (ns > 0) nl + (ns - 1) / 2.0 else (o.size - 1) / 2.0; o.forEachIndexed { i, g -> sg.pos[g] = c0 - i }; sg.pl = c0 + .5; sg.pr = c0 - o.size + .5
                var a = 1e9; var b = 1e9; var c = -1e9; var d = -1e9; sg.v.forEach { v -> val x = VX.a[v]; val y = VY.a[v]; if (x < a) a = x; if (x > c) c = x; if (y < b) b = y; if (y > d) d = y }; sg.bb = doubleArrayOf(a, b, c, d) }
            // złączenia odcinków: linie przechodzące prosto zachowują położenie, różnicę wyrównuje się łagodnie na jednym z odcinków
            val PR = LinkedHashMap<Long, Zlacze>(); TR.forEachIndexed { si, t -> if (t == null) return@forEachIndexed; for (i in 1 until t.size) { val x = t[i - 1]; val y = t[i]; val ea = 2 * x.s + (if (x.o > 0) 1 else 0); val eb = 2 * y.s + (if (y.o > 0) 0 else 1); if (ea == eb) continue; val fl = ea > eb; val k = if (fl) eb * M + ea else ea * M + eb
                val q = PR.getOrPut(k) { val v = if (x.o > 0) segs[x.s].v.last() else segs[x.s].v[0]; val A = away(x.s, v); val B = away(y.s, v); Zlacze(if (fl) eb else ea, if (fl) ea else eb, x.o * y.o, -(A[0] * B[0] + A[1] * B[1]), v) }
                if (gid[si] !in q.gs || !cs[si].pale) q.gs[gid[si]] = if (cs[si].pale) 0 else 1 } }
            val nE = segs.size * 2; root = IntArray(nE) { it }; sgn = IntArray(nE) { 1 }; off = DoubleArray(nE); val memb = Array(nE) { IntBuf(2).apply { add(it) } }
            val P = PR.values.toList(); P.forEach { q -> q.w = 0.0; q.gs.values.forEach { s -> q.w += if (s != 0) 1.0 else .25 }; q.str = q.cos > STR }
            P.filter { it.str }.sortedWith { x, y -> val c = y.w.compareTo(x.w); if (c != 0) c else y.cos.compareTo(x.cos) }.forEach { q -> val A = segs[q.a shr 1]; val B = segs[q.b shr 1]
                val cc = q.gs.map { (g, s) -> doubleArrayOf(q.oo * A.pos.getValue(g) - B.pos.getValue(g), if (s != 0) 1.0 else .25) }.sortedWith { x, y -> cmpD(x[0], y[0]) }; var Wa = 0.0; var ha = 0.0; cc.forEach { Wa += it[1] }; var c = cc[0][0]; for (x in cc) { ha += x[1]; if (ha >= Wa / 2) { c = x[0]; break } }
                val ra = root[q.a]; val rb = root[q.b]; if (ra == rb) return@forEach
                val ks = sgn[q.b] * q.oo * sgn[q.a]; val kc = sgn[q.b] * (q.oo * off[q.a] + c - off[q.b])
                val mb = memb[rb]; for (z in 0 until mb.s) { val e = mb.a[z]; val s0 = sgn[e]; sgn[e] = s0 * ks; off[e] = off[e] + s0 * kc; root[e] = ra; memb[ra].add(e) }; memb[rb] = IntBuf(1) }
            fx = BooleanArray(nE); ez = DoubleArray(nE); hm = DoubleArray(nE)
            P.forEach { q -> if (!q.str) return@forEach; val A = segs[q.a shr 1]; val B = segs[q.b shr 1]; val r = q.gs.keys.map { g -> val pa = A.pos.getValue(g) + off[q.a]; val pb = B.pos.getValue(g) + off[q.b]; g to q.oo * pa - pb }; q.r = r; if (r.all { abs(it.second) < 1e-6 }) { q.on = 0; return@forEach }
                // na którym odcinku wyrównać: tam, gdzie linie nie wchodzą na sąsiadów
                fun bad(E: Seg, f: (Double) -> Double): Double { var n = 0.0; E.ord.forEach { m -> if (m in q.gs) return@forEach; val pm = E.pos.getValue(m); r.forEach { (g, d) -> val p = E.pos.getValue(g); val q0 = p + f(d); if ((q0 - pm) * (p - pm) < 0 || abs(q0 - pm) < .99) n += if (E.pelna(m)) 1.0 else .3 } }; return n }
                val fa = { d: Double -> -q.oo * d }; val fb = { d: Double -> d }; val nb = bad(B, fb); val na = bad(A, fa); q.on = if (nb < na || nb == na && (B.n < A.n || B.n == A.n && B.v.size >= A.v.size)) 2 else 1
                val e = if (q.on == 2) q.b else q.a; val o = if (q.on == 2) q.a else q.b; val E2 = if (q.on == 2) B else A; val f = if (q.on == 2) fb else fa
                for (i in r.indices) for (j in 0 until i) { val a = E2.pos.getValue(r[i].first); val b = E2.pos.getValue(r[j].first); if ((a - b) * (a + f(r[i].second) - b - f(r[j].second)) < 0) fx[e] = true }; if (bad(E2, f) != 0.0) fx[e] = true
                r.forEach { (g, d) -> val x = if (q.on == 2) d else -q.oo * d; if (abs(x) < 1e-6) return@forEach; EZ[ezk(e, o, g)] = x; hm[e] = max(hm[e], abs(segs[e shr 1].pos.getValue(g) + x)); ez[e] = max(ez[e], abs(x)) } }
            P.forEach { q -> if (q.str) strP.add(q.a * M + q.b) }
            // kierunek „z powrotem” tą samą ulicą to ten sam rysunek – liczony i rysowany raz
            val sm = HashMap<String, Int>(); same = IntArray(TR.size) { i -> val t = TR[i] ?: return@IntArray i; val p = cs[i].id + '|' + gid[i] + '|' + cs[i].pale + '|'; val a = StringBuilder(p); t.forEach { q -> a.append(if (q.o > 0) '+' else '-').append(q.s); if (q.tk) a.append('t'); a.append(',') }; val b = StringBuilder(p); for (z in t.size - 1 downTo 0) { val q = t[z]; b.append(if (q.o > 0) '-' else '+').append(q.s); if (q.tk) b.append('t'); b.append(',') }
                sm[a.toString()] ?: run { sm[a.toString()] = i; sm[b.toString()] = i; i } }
            segs.forEach { g -> var l = 0.0; for (i in 1 until g.v.size) l += dist(g.v[i - 1], g.v[i]); g.rl = l }
            P.forEach { q -> val o = jx.getOrPut(q.v) { HashSet() }; if (q.str) { o.add(q.a); o.add(q.b) } } }
    }

    // ---------- 3) geometria dla skali ----------
    private class Os(val X: DoubleArray, val Y: DoubleArray) { val n = X.size; val X0 = X.copyOf(); val Y0 = Y.copyOf(); var h = DoubleArray(0); var A = DoubleArray(0); var D = DoubleArray(0); var L = 0.0; var q = 0; var hh = 0.0; var b = 0; var ea = 0.0; var eb = 0.0 }
    private class Wezel(var x: Double, var y: Double) { val x0 = x; val y0 = y; val e = IntBuf(4) }
    /** przebieg w trakcie składania: punkty i znacznik „odcinek poza oknem” */
    private class Nitka { var p = ArrayList<DoubleArray>(); var gap = false }
    private class Sasiedztwo(val i: Int, val d: Double, val zw: Double, val fb: Int, val a: Double, val fq: Int, val str: Int, val miejsce: Double, val waga: Double)

    private inner class Geo(val L: Rozklad2, val k: Double, win: DoubleArray) {
        val ox = Math.round((win[0] + win[2] / 2) * 256) / 256.0; val oy = Math.round((win[1] + win[3] / 2) * 256) / 256.0
        val ph = DoubleArray(L.TR.size); val raw = arrayOfNulls<ArrayList<DoubleArray>>(L.TR.size); val out: Array<FloatArray?>
        private fun PX(v: Int) = (L.VX.a[v] - ox) / k
        private fun PY(v: Int) = (L.VY.a[v] - oy) / k
        init { val segs = L.segs; val NS = segs.size; val LS = 75.0; val SM = 6.0; val ND = 15.0
            val inn = BooleanArray(NS) { i -> val s = segs[i]; val m = ((s.n / 2.0 + SM) * W + 160) * k; s.bb[2] > win[0] - m && s.bb[0] < win[0] + win[2] + m && s.bb[3] > win[1] - m && s.bb[1] < win[1] + win[3] + m }
            // oś odcinka: rzadsze punkty (≥3) i wygładzenie (promień rzędu połowy wiązki)
            val G = arrayOfNulls<Os>(NS); val jp = LinkedHashMap<Int, Wezel>()
            for (i in 0 until NS) { if (!inn[i]) continue; val v = segs[i].v; val m = v.size; val X = DBuf(m); val Y = DBuf(m); X.add(PX(v[0])); Y.add(PY(v[0])); var lx = X.a[0]; var ly = Y.a[0]
                for (j in 1 until m - 1) { val x = PX(v[j]); val y = PY(v[j]); if (hypot(x - lx, y - ly) >= 3) { X.add(x); Y.add(y); lx = x; ly = y } }
                val x = PX(v[m - 1]); val y = PY(v[m - 1]); if (X.s > 1 && hypot(x - lx, y - ly) < 1.5) { X.s--; Y.s-- }; X.add(x); Y.add(y); G[i] = Os(X.out(), Y.out())
                jp.getOrPut(v[0]) { Wezel(PX(v[0]), PY(v[0])) }.e.add(2 * i); jp.getOrPut(v[m - 1]) { Wezel(PX(v[m - 1]), PY(v[m - 1])) }.e.add(2 * i + 1) }
            val lam = DoubleArray(NS) { 4 + min(9.0, .6 * segs[it].n) }
            for (it in 0 until 10) {
                for (i in 0 until NS) { val g = G[i] ?: continue; val n = g.n; val mu = lam[i] * lam[i]; if (n < 3) continue; val X = g.X; val Y = g.Y; val X0 = g.X0; val Y0 = g.Y0
                    if (it == 0) { g.h = DoubleArray(n); for (j in 1 until n) g.h[j] = max(.5, hypot(X0[j] - X0[j - 1], Y0[j] - Y0[j - 1])) }; val h = g.h
                    fun f(j: Int) { val a = mu / h[j]; val b = mu / h[j + 1]; val w = (h[j] + h[j + 1]) / 2; val s = a + b + w; X[j] = (X0[j] * w + X[j - 1] * a + X[j + 1] * b) / s; Y[j] = (Y0[j] * w + Y[j - 1] * a + Y[j + 1] * b) / s }
                    if (it and 1 == 1) for (j in n - 2 downTo 1) f(j) else for (j in 1 until n - 1) f(j) }
                jp.forEach { (v, J) -> val st = L.jx[v]; if (st.isNullOrEmpty()) return@forEach; var sx = 0.0; var sy = 0.0; var sw = 0.0
                    for (z in 0 until J.e.s) { val e = J.e.a[z]; if (e !in st) continue; val g = G[e shr 1]!!; val n = g.n; val a = if (e and 1 == 1) n - 2 else 1; val mu = lam[e shr 1] * lam[e shr 1]; val h = max(1.0, hypot(g.X0[a] - J.x0, g.Y0[a] - J.y0)); val w = segs[e shr 1].w; val c = w * mu / h; val q = w * h / 2; sx += g.X[a] * c + J.x0 * q; sy += g.Y[a] * c + J.y0 * q; sw += c + q }
                    if (sw == 0.0) return@forEach; J.x = sx / sw; J.y = sy / sw; for (z in 0 until J.e.s) { val e = J.e.a[z]; val g = G[e shr 1]!!; val j = if (e and 1 == 1) g.n - 1 else 0; g.X[j] = J.x; g.Y[j] = J.y } } }
            // przesunięcie wiązek: węzły co ok. 15
            var N = 0; for (i in 0 until NS) { val g = G[i] ?: continue; val n = g.n; val A = DoubleArray(n); g.A = A; for (j in 1 until n) A[j] = A[j - 1] + hypot(g.X[j] - g.X[j - 1], g.Y[j] - g.Y[j - 1]); g.L = if (A[n - 1] == 0.0) .01 else A[n - 1]; g.q = max(1, Math.round(g.L / ND).toInt()); g.hh = max(.5, g.L / g.q); g.b = N; N += g.q + 1 }
            val s = DoubleArray(N); val lo = DoubleArray(N) { -SM }; val hi = DoubleArray(N) { SM }; val SR = DoubleArray(NS * 2)
            val CN = sasiedzi(G)
            // rozwiązanie: rzadkie układy Gaussa–Seidla; końce odcinków wspólne przez korzeń złączenia
            val act = (0 until NS).filter { G[it] != null }.toIntArray(); val RN = DoubleArray(NS * 2); val RD = DoubleArray(NS * 2); val OI = if (CN.isNotEmpty()) 8 else 1; val II = if (CN.isNotEmpty()) 6 else 24
            for (ot in 0 until OI) {
                if (CN.isNotEmpty() && ot > 0) { lo.fill(-SM); hi.fill(SM); for (q in CN) { val c = min(q.fq - 1, floor(q.a).toInt()); val t = q.a - c; val sf = s[q.fb + c] * (1 - t) + s[q.fb + c + 1] * t; val rel = q.d + q.zw * sf - s[q.i]; if (rel * q.str <= 0 && abs(q.d) < q.miejsce * .5 && abs(rel) > .5) continue
                        val sl = (rel * q.str - q.miejsce) * q.waga; if (q.str > 0) { val b = s[q.i] + sl; if (b < hi[q.i]) hi[q.i] = b } else { val b = s[q.i] - sl; if (b > lo[q.i]) lo[q.i] = b } }
                    for (i in 0 until N) if (lo[i] > hi[i]) { val m = (lo[i] + hi[i]) / 2; lo[i] = m; hi[i] = m } }
                for (it in 0 until II) { RN.fill(0.0); RD.fill(0.0)
                    for (i in act) { val g = G[i]!!; val b = g.b; val q = g.q; val ea = 2 * i; val eb = ea + 1; val al = LS * LS / g.hh; val gh = g.hh; val w = segs[i].w; val mian = 2 * al + gh
                        s[b] = L.sgn[ea] * SR[L.root[ea]] + L.off[ea]; s[b + q] = L.sgn[eb] * SR[L.root[eb]] + L.off[eb]
                        for (j in b + 1 until b + q) { val z = al * (s[j - 1] + s[j + 1]) / mian; s[j] = if (z < lo[j]) lo[j] else if (z > hi[j]) hi[j] else z }; for (j in b + q - 1 downTo b + 1) { val z = al * (s[j - 1] + s[j + 1]) / mian; s[j] = if (z < lo[j]) lo[j] else if (z > hi[j]) hi[j] else z }
                        val D = al + gh / 2; var r = L.root[ea]; RN[r] += w * L.sgn[ea] * (al * s[b + 1] - D * L.off[ea]); RD[r] += w * D; r = L.root[eb]; RN[r] += w * L.sgn[eb] * (al * s[b + q - 1] - D * L.off[eb]); RD[r] += w * D }
                    for (i in act) for (e in 2 * i..2 * i + 1) { val r = L.root[e]; if (RD[r] != 0.0) { SR[r] += 1.0 * (RN[r] / RD[r] - SR[r]); RD[r] = 0.0 } } } }
            /* zmiana miejsca, przy której linie się przecinają: zawsze pod kątem 25°, początek przesunięty wzdłuż ulicy zależnie od miejsca linii */
            val TA = tan(25 * Math.PI / 180); val TH = tan(25 * Math.PI / 360); 
            fun LC(e: Int, z: Double) = W * (z / TA + 2 * L.hm[e] * TH)
            fun lane(e: Int, p: Double, x: Double, la: Double): DoubleArray { val sg = if (e and 1 == 1) -1 else 1; val F = min(1.0, la / LC(e, L.ez[e])); val a = W * F * TH * (L.hm[e] + sign(x) * (p + x)); return doubleArrayOf(a, a + W * F * abs(x) / TA) }
            for (i in act) { val g = G[i]!!; s[g.b] = L.sgn[2 * i] * SR[L.root[2 * i]] + L.off[2 * i]; s[g.b + g.q] = L.sgn[2 * i + 1] * SR[L.root[2 * i + 1]] + L.off[2 * i + 1]
                g.D = DoubleArray(g.n) { j -> val a = g.A[j] / g.L * g.q; val c = min(g.q - 1, floor(a).toInt()); val t = a - c; s[g.b + c] * (1 - t) + s[g.b + c + 1] * t }
                val ea = L.ez[2 * i]; val eb = L.ez[2 * i + 1]; val mx = g.L * (if (ea != 0.0 && eb != 0.0) .5 else 1.0); fun el(z: Double, e: Int) = if (z != 0.0) min(mx, if (L.fx[e]) LC(e, z) else max(20.0, 4 * W * z)) else 0.0
                g.ea = el(ea, 2 * i); g.eb = el(eb, 2 * i + 1) }
            fun sm(x: Double) = if (x <= 0) 0.0 else if (x >= 1) 1.0 else x * x * (3 - 2 * x)
            out = Array(L.TR.size) { ci -> val t = L.TR[ci]; if (t == null || L.same[ci] != ci) return@Array null; val gg = L.gid[ci]; var res: Nitka? = null; val X = DBuf(256); val Y = DBuf(256); val D = DBuf(256)
                fun flush() { val r = res; if (X.s > 1) { val n = offRun(X, Y, D); res = if (r != null) joinRuns(r, n) else Nitka().also { it.p = n } } else if (X.s > 0 && r != null) r.p.add(doubleArrayOf(X.a[0], Y.a[0])); X.s = 0; Y.s = 0; D.s = 0 }
                var any = false; var rl = 0.0
                for (i in t.indices) { val od = t[i]; if (od.tk) continue; val e = od.s; val o = od.o
                    if (!inn[e]) { if (any) { flush(); val v = segs[e].v; val u = if (o > 0) v[v.size - 1] else v[0]; res?.let { it.p.add(doubleArrayOf(PX(u), PY(u), 1.0)); it.gap = true } } else rl += segs[e].rl / k; continue }
                    if (!any) { any = true; ph[ci] = rl }; val g = G[e]!!; val n = g.n; val p = segs[e].pos.getValue(gg); val en = 2 * e + (if (o > 0) 0 else 1); val ex = 2 * e + (if (o > 0) 1 else 0)
                    var da = 0.0; var db = 0.0; var con = false
                    if (i > 0 && inn[t[i - 1].s]) { val x2 = 2 * t[i - 1].s + (if (t[i - 1].o > 0) 1 else 0); con = x2 != en && (if (x2 < en) x2 * M + en else en * M + x2) in L.strP; if (con) da = L.EZ[L.ezk(en, x2, gg)] ?: 0.0 }
                    if (i < t.size - 1) { val x2 = 2 * t[i + 1].s + (if (t[i + 1].o > 0) 0 else 1); db = L.EZ[L.ezk(ex, x2, gg)] ?: 0.0 }
                    if (!con) flush()
                    val la = if (o > 0) g.ea else g.eb; val lb = if (o > 0) g.eb else g.ea; val ca = if (da != 0.0 && L.fx[en]) lane(en, p, da, la) else null; val cb = if (db != 0.0 && L.fx[ex]) lane(ex, p, db, lb) else null
                    fun part(c: DoubleArray?, l: Double, a: Double) = if (c != null) (if (a <= c[0]) 1.0 else if (a >= c[1]) 0.0 else (c[1] - a) / (c[1] - c[0])) else 1 - sm(a / l)
                    fun dd(a: Double) = (if (da != 0.0) da * part(ca, la, a) else 0.0) + (if (db != 0.0) db * part(cb, lb, g.L - a) else 0.0)
                    val ct = DBuf(4); var cn = 0; if (ca != null) { ct.add(ca[0]); ct.add(ca[1]) }; if (cb != null) { ct.add(g.L - cb[1]); ct.add(g.L - cb[0]) }
                    for (q in 0 until n) { val j = if (o > 0) q else n - 1 - q; val a = if (o > 0) g.A[j] else g.L - g.A[j]
                        while (cn < ct.s && ct.a[cn] < a - .05) { val c = ct.a[cn++]; if (c > .05 && X.s > 0) { val w = if (o > 0) c else g.L - c; var z = 1; while (z < g.n - 1 && g.A[z] < w) z++; val tt = (w - g.A[z - 1]) / jed(g.A[z] - g.A[z - 1]); X.add(g.X[z - 1] + (g.X[z] - g.X[z - 1]) * tt); Y.add(g.Y[z - 1] + (g.Y[z] - g.Y[z - 1]) * tt); D.add((p + (g.D[z - 1] + (g.D[z] - g.D[z - 1]) * tt) + dd(c)) * o * W) } }
                        val d = (p + g.D[j] + dd(a)) * o * W; if (q == 0 && con && X.s > 0) { D.a[D.s - 1] = (D.a[D.s - 1] + d) / 2; continue }; X.add(g.X[j]); Y.add(g.Y[j]); D.add(d) } }
                flush(); val r = res; if (r == null || r.p.size < 2) return@Array null; raw[ci] = r.p; cienko(r.p) } }

        /** sąsiednie równoległe wiązki: pary (węzeł, odcinek, odległość, miejsce) */
        private fun sasiedzi(G: Array<Os?>): List<Sasiedztwo> { val segs = L.segs; val NS = segs.size; val CS = 40.0; val gr = MapaL<IntBuf>(4096); var nmax = 1; val CN = ArrayList<Sasiedztwo>()
            fun wpisz(q: Long, i: Int, j: Int) { val l = gr.lub(q) { IntBuf(8) }; l.add(i); l.add(j) }
            for (i in 0 until NS) { val g = G[i] ?: continue; if (segs[i].n > nmax) nmax = segs[i].n
                for (j in 1 until g.n) { val x0 = floor(min(g.X[j - 1], g.X[j]) / CS).toLong(); val x1 = floor(max(g.X[j - 1], g.X[j]) / CS).toLong(); val y0 = floor(min(g.Y[j - 1], g.Y[j]) / CS).toLong(); val y1 = floor(max(g.Y[j - 1], g.Y[j]) / CS).toLong()
                    if ((x1 - x0 + 1) * (y1 - y0 + 1) <= 9) { for (x in x0..x1) for (y in y0..y1) wpisz(x * 65537 + y, i, j) }
                    else { val st = ceil(hypot(g.X[j] - g.X[j - 1], g.Y[j] - g.Y[j - 1]) / (CS * .4)).toInt(); var last: Long? = null; for (t in 0..st) { val q = floor((g.X[j - 1] + (g.X[j] - g.X[j - 1]) * t / st) / CS).toLong() * 65537 + floor((g.Y[j - 1] + (g.Y[j] - g.Y[j - 1]) * t / st) / CS).toLong(); if (q == last) continue; last = q; wpisz(q, i, j) } } } }
            val bf = LinkedHashMap<Int, DoubleArray>()
            for (i in 0 until NS) { val g = G[i]; if (g == null || g.q < 2) continue; val pf = LinkedHashMap<Int, ArrayList<DoubleArray>>(); var j = 1
                for (c in 1 until g.q) { val a = g.L * c / g.q; while (j < g.n - 1 && g.A[j] < a) j++; val d = jed(g.A[j] - g.A[j - 1]); val t = (a - g.A[j - 1]) / d; val x = g.X[j - 1] + (g.X[j] - g.X[j - 1]) * t; val y = g.Y[j - 1] + (g.Y[j] - g.Y[j - 1]) * t; val tx = (g.X[j] - g.X[j - 1]) / d; val ty = (g.Y[j] - g.Y[j - 1]) / d
                    val R = ((segs[i].n + nmax) / 2.0 + 1) * W; val r0 = ceil(R / CS).toLong(); val cx = floor(x / CS).toLong(); val cy = floor(y / CS).toLong(); bf.clear()
                    for (u in cx - r0..cx + r0) for (w in cy - r0..cy + r0) { val l = gr.get(u * 65537 + w) ?: continue; var z = 0
                        while (z < l.s) { val f = l.a[z]; val e = l.a[z + 1]; z += 2; if (f == i) continue; val F = G[f]!!; val ax = F.X[e - 1]; val ay = F.Y[e - 1]; val bx = F.X[e] - ax; val by = F.Y[e] - ay; val l2 = bx * bx + by * by; if (l2 == 0.0) continue; var r = ((x - ax) * bx + (y - ay) * by) / l2; val cl = r < 0 || r > 1; r = if (r < 0) 0.0 else if (r > 1) 1.0 else r
                            val qx = ax + bx * r - x; val qy = ay + by * r - y; val dd = qx * qx + qy * qy; val RR = ((segs[i].n + segs[f].n) / 2.0 + 1) * W; if (dd > RR * RR) continue; val o = bf[f]; if (o != null && o[0] <= dd) continue
                            bf[f] = doubleArrayOf(dd, e.toDouble(), r, if (cl && (e == 1 && r == 0.0 || e == F.n - 1 && r == 1.0)) 1.0 else 0.0, (tx * bx + ty * by) / sqrt(l2), qx * ty - qy * tx) } }
                    bf.forEach { (f, o) -> if (o[3] != 0.0 || abs(o[4]) < .8) return@forEach; val F = G[f]!!; val e = o[1].toInt(); val ar = F.A[e - 1] + (F.A[e] - F.A[e - 1]) * o[2]; pf.getOrPut(f) { ArrayList() }.add(doubleArrayOf((g.b + c).toDouble(), o[5] / W, sign(o[4]), F.b.toDouble(), ar / F.L * F.q, F.q.toDouble())) } }
                pf.forEach { (f, l) -> val A = segs[i]; val B = segs[f]; val m = l.size; val sd = IntArray(m); val H = (A.n + B.n) / 2.0; val T = max(.6, H * .5)
                    // strona sąsiada wzdłuż odcinka: zmienia się tylko przy wyraźnym przejściu na drugą stronę
                    val R = ArrayList<IntArray>(); var c = 0; l.forEachIndexed { q, x -> val z = if (abs(x[1]) >= T) sign(x[1]).toInt() else 0; if (z != 0 && z != c) { R.add(intArrayOf(q, z)); c = z } }
                    if (R.isEmpty()) { var a = 0.0; l.forEach { a += it[1] }; R.add(intArrayOf(0, if (a >= 0) 1 else -1)) }
                    for (r in 1 until R.size) { var q = R[r][0]; while (q > R[r - 1][0] && l[q - 1][1] * R[r][1] > 0) q--; R[r][0] = q }; R[0][0] = 0
                    var r = 1; while (r < R.size) { val e = if (r + 1 < R.size) R[r + 1][0] else m; if (e - R[r][0] < 4 && m - (e - R[r][0]) >= 4) { if (r + 1 < R.size) R.removeAt(r + 1); R.removeAt(r) } else r++ }
                    if (R.size > 1 && R[1][0] < 4 && m - R[1][0] >= 4) { R[1][0] = 0; R.removeAt(0) }
                    R.forEachIndexed { w, (q, z) -> val e = if (w + 1 < R.size) R[w + 1][0] else m; for (x in q until e) sd[x] = if (w > 0 && x - q < 1 || w + 1 < R.size && e - x <= 1) 0 else z }
                    l.forEachIndexed { x, q -> val z = sd[x]; if (z != 0) CN.add(Sasiedztwo(q[0].toInt(), q[1], q[2], q[3].toInt(), q[4], q[5].toInt(), z, (if (z > 0) A.pl else -A.pr) + (if (q[2] * z > 0) -B.pr else B.pl), B.w / (A.w + B.w))) } } }
            return CN }
    }

    /** rysunek: linie jednego koloru w tym samym miejscu wiązki tylko raz, bez części poza oknem */
    private fun kreski(r: Geo): Array<List<Kreska>?> { val sets = arrayOf(HashMap<Int, ZbiorL>(), HashMap<Int, ZbiorL>()); val R = arrayOfNulls<List<Kreska>>(r.raw.size)
        ord.forEach { ci -> val P = r.raw[ci] ?: return@forEach; val g = r.L.gid[ci]; val pl = if (cs[ci].pale) 1 else 0; val S = sets[pl].getOrPut(g) { ZbiorL(1024) }; val S0 = if (pl == 1) sets[0][g] else null
            val o = ArrayList<Kreska>(); var cur: ArrayList<DoubleArray>? = null; var a = 0.0; var a0 = 0.0; fun end() { cur?.let { o.add(Kreska(cienko(it), r.ph[ci] + a0)) }; cur = null }
            for (i in 1 until P.size) { val A = P[i - 1]; val B = P[i]; val dx = B[0] - A[0]; val dy = B[1] - A[1]; val l = hypot(dx, dy); if (A.size > 2 || B.size > 2) { end(); a += l; continue }; if (l < .01) continue
                val k = ((Math.round((A[0] + B[0]) * 8) + 262144) * 524288 + Math.round((A[1] + B[1]) * 8) + 262144) * 8192 + min(4095L, Math.round(l * 8)) * 2 + (if (dx * dy > 0) 1 else 0)
                if (S.ma(k) || S0 != null && S0.ma(k)) { end(); a += l; continue }; S.dodaj(k); val c = cur ?: arrayListOf(A).also { cur = it; a0 = a }; c.add(B); a += l }
            end(); if (o.isNotEmpty()) R[ci] = o }
        return R }

    /** punkty na prostych pominięte (błąd < 0,02) */
    private fun cienko(P: List<DoubleArray>): FloatArray { val n = P.size; val O = FloatArray(n * 2); var m = 0; O[m++] = P[0][0].toFloat(); O[m++] = P[0][1].toFloat(); var a = 0
        for (i in 2..n) { val A = P[a]; var ok = i < n && i - a < 14; if (ok) { val B = P[i]; val dx = B[0] - A[0]; val dy = B[1] - A[1]; val l = hypot(dx, dy); if (l < 1e-6) ok = false else for (j in a + 1 until i) { val ex = P[j][0] - A[0]; val ey = P[j][1] - A[1]; val t = ex * dx + ey * dy; if (abs(ex * dy - ey * dx) > .02 * l || t < 0 || t > l * l) { ok = false; break } } }
            if (!ok) { a = i - 1; O[m++] = P[a][0].toFloat(); O[m++] = P[a][1].toFloat() } }
        return O.copyOf(m) }

    /** linia równoległa do osi w odległości D[i]: naroża wewnętrzne – przecięcie boków, zewnętrzne ostre – łuk; pętle po wewnętrznej stronie ciasnych łuków wycięte */
    private fun offRun(X0: DBuf, Y0: DBuf, D0: DBuf): ArrayList<DoubleArray> { val xb = DBuf(X0.s); val yb = DBuf(X0.s); val db = DBuf(X0.s)
        for (i in 0 until X0.s) { if (i > 0 && hypot(X0.a[i] - X0.a[i - 1], Y0.a[i] - Y0.a[i - 1]) < .02) { db.a[db.s - 1] = D0.a[i]; continue }; xb.add(X0.a[i]); yb.add(Y0.a[i]); db.add(D0.a[i]) }
        val X = xb.a; val Y = yb.a; val D = db.a; val n = xb.s; if (n < 2) return ArrayList<DoubleArray>().apply { for (i in 0 until n) add(doubleArrayOf(X[i], Y[i])) }; val Q = ArrayList<DoubleArray>(n + 8); val I = IntBuf(n + 8); fun put(x: Double, y: Double, i: Int) { Q.add(doubleArrayOf(x, y)); I.add(i) }
        var ux = X[1] - X[0]; var uy = Y[1] - Y[0]; val l0 = hypot(ux, uy); ux /= l0; uy /= l0; put(X[0] + uy * D[0], Y[0] - ux * D[0], 0)
        for (i in 1 until n - 1) { var vx = X[i + 1] - X[i]; var vy = Y[i + 1] - Y[i]; val m = hypot(vx, vy); vx /= m; vy /= m; val d = D[i]; val c = ux * vx + uy * vy; val s = ux * vy - uy * vx
            if (abs(d) < .01) put(X[i], Y[i], i)
            else { val outer = d * s > 0
                if (c > .9 || (!outer && c > -.8)) { val nx = uy + vy; val ny = -(ux + vx); val q = d / (1 + c); put(X[i] + nx * q, Y[i] + ny * q, i) }
                else if (outer) { val a0 = atan2(-ux * sign(d), uy * sign(d)); val da = atan2(s, c); val k = max(1, ceil(abs(da) / .3).toInt()); val r = abs(d); for (z in 0..k) { val a = a0 + da * z / k; put(X[i] + cos(a) * r, Y[i] + sin(a) * r, i) } }
                else { put(X[i] + uy * d, Y[i] - ux * d, i); put(X[i] + vy * d, Y[i] - vx * d, i) } }
            ux = vx; uy = vy }
        put(X[n - 1] + uy * D[n - 1], Y[n - 1] - ux * D[n - 1], n - 1)
        // boki biegnące wstecz → wycięcie pętli w miejscu przecięcia
        fun bad(j: Int): Boolean { val a = I.a[j]; val b = I.a[j + 1]; if (a == b) return false; val dx = X[b] - X[a]; val dy = Y[b] - Y[a]; return (Q[j + 1][0] - Q[j][0]) * dx + (Q[j + 1][1] - Q[j][1]) * dy < 0 }
        var j = 0
        while (j < Q.size - 1) { if (!bad(j)) { j++; continue }
            var e = j + 1; while (e < Q.size - 1 && bad(e)) e++
            val mxd = abs(D[I.a[j]]) * 4 + 20; var ba = -1; var bb = 0; var bx: DoubleArray? = null; var la = 0.0; var a = j
            while (a > 0 && la < mxd && bx == null) { val A = Q[a - 1]; val B = Q[a]; var lb = 0.0; var b = e
                while (b < Q.size - 1 && lb < mxd) { val x = isect(A, B, Q[b], Q[b + 1]); if (x != null) { ba = a; bb = b; bx = x; break }; lb += hypot(Q[b + 1][0] - Q[b][0], Q[b + 1][1] - Q[b][1]); b++ }
                la += hypot(A[0] - B[0], A[1] - B[1]); a-- }
            if (bx != null) { val q2 = ArrayList<DoubleArray>(Q.size); for (z in 0 until ba) q2.add(Q[z]); q2.add(bx); for (z in bb + 1 until Q.size) q2.add(Q[z]); val ni = I.a.copyOfRange(bb + 1, max(bb + 1, I.s)); Q.clear(); Q.addAll(q2); I.s = ba; I.add(if (ni.isNotEmpty()) ni[0] else n - 1); ni.forEach { I.add(it) }; j = ba; continue }
            val z0 = j + 1; val ile = e - j - (if (e == Q.size - 1) 1 else 0); repeat(ile) { if (z0 < Q.size) { Q.removeAt(z0); I.usun(z0) } }; if (z0 >= Q.size - 1) break; j++ }
        return Q }
    private fun isect(a: DoubleArray, b: DoubleArray, c: DoubleArray, d: DoubleArray): DoubleArray? { val rx = b[0] - a[0]; val ry = b[1] - a[1]; val sx = d[0] - c[0]; val sy = d[1] - c[1]; val q = rx * sy - ry * sx; if (abs(q) < 1e-12) return null; val t = ((c[0] - a[0]) * sy - (c[1] - a[1]) * sx) / q; val u = ((c[0] - a[0]) * ry - (c[1] - a[1]) * rx) / q; return if (t >= 0 && t <= 1 && u >= 0 && u <= 1) doubleArrayOf(a[0] + rx * t, a[1] + ry * t) else null }

    /** połączenie dwóch części przebiegu na ostrym zakręcie: w przecięciu ich (przedłużonych) linii */
    private fun joinRuns(N: Nitka, B: ArrayList<DoubleArray>): Nitka { val A = N.p; val a = A[A.size - 1]; val b = B[0]; val gap = hypot(a[0] - b[0], a[1] - b[1]); if (N.gap) { A.addAll(B); N.gap = false; return N }
        if (gap < .05) { for (i in 1 until B.size) A.add(B[i]); return N }
        val E = gap * 2 + 6; val R = gap * 2 + 12; var x0 = 0; var x1 = 0; var xq: DoubleArray? = null; var bs = 1e9; val a1 = if (A.size > 1) A[A.size - 2] else a; val b1 = if (B.size > 1) B[1] else b; val la = jed(hypot(a[0] - a1[0], a[1] - a1[1])); val lb = jed(hypot(b[0] - b1[0], b[1] - b1[1]))
        val ae = doubleArrayOf(a[0] + (a[0] - a1[0]) / la * E, a[1] + (a[1] - a1[1]) / la * E); val be = doubleArrayOf(b[0] + (b[0] - b1[0]) / lb * E, b[1] + (b[1] - b1[1]) / lb * E)
        fun ta(i: Int) = if (i < A.size) A[i] else ae
        fun tb(j: Int) = if (j == 0) be else B[j - 1]
        var da = -E; var i = A.size
        while (i > 0 && da < R) { var db = -E; var j = 1; while (j < B.size + 1 && db < R) { val q = isect(ta(i - 1), ta(i), tb(j - 1), tb(j)); if (q != null) { val cc = hypot(q[0] - (a[0] + b[0]) / 2, q[1] - (a[1] + b[1]) / 2); if (cc < bs) { bs = cc; x0 = i; x1 = j; xq = q } }; db += hypot(tb(j)[0] - tb(j - 1)[0], tb(j)[1] - tb(j - 1)[1]); j++ }
            da += hypot(ta(i)[0] - ta(i - 1)[0], ta(i)[1] - ta(i - 1)[1]); i-- }
        val xx = xq; if (xx != null && bs < gap * 2.5 + 6) { while (A.size > x0) A.removeAt(A.size - 1); A.add(xx); for (j in x1 until B.size + 1) A.add(tb(j)); return N }
        A.addAll(B); return N }
}

/** długość liczona jak Math.hypot w przeglądarce (skalowanie i suma Kahana): różnica w ostatnim bicie zmieniała wybór na granicach progów */
private fun hypot(x: Double, y: Double): Double { val a = abs(x); val b = abs(y); val m = if (a > b) a else b; if (m == 0.0) return 0.0; val p = a / m; val q = b / m; val s1 = p * p; val s2 = q * q - (s1 - 0.0 - s1); return sqrt(s1 + s2) * m }
private fun cmpD(a: Double, b: Double) = if (a < b) -1 else if (a > b) 1 else 0
internal class DBuf(n: Int = 32) { var a = DoubleArray(max(n, 1)); var s = 0; fun add(v: Double) { if (s == a.size) a = a.copyOf(s * 2); a[s++] = v }; fun out() = a.copyOf(s); fun kopia() = DBuf(1).also { it.a = a.copyOf(max(s, 1)); it.s = s } }
internal fun IntBuf.ma(v: Int): Boolean { for (i in 0 until s) if (a[i] == v) return true; return false }
internal fun IntBuf.gdzie(v: Int): Int { for (i in 0 until s) if (a[i] == v) return i; return -1 }
internal fun IntBuf.usun(i: Int) { System.arraycopy(a, i + 1, a, i, s - i - 1); s-- }
internal fun IntBuf.kopia(zapas: Int) = IntBuf(1).also { it.a = a.copyOf(s + zapas); it.s = s }
/** słownik i zbiór liczb całkowitych bez obiektów – w najczęściej wykonywanych pętlach układu linii */
internal class MapaL<T : Any>(n: Int) { private var k = LongArray(pot(n)); private var w = arrayOfNulls<Any>(k.size); private var s = 0
    private fun ix(q: Long, m: Int): Int { val h = q * -7046029254386353131L; return ((h xor (h ushr 32)).toInt()) and (m - 1) }
    @Suppress("UNCHECKED_CAST") fun get(q: Long): T? { var i = ix(q, k.size); while (true) { val v = w[i] ?: return null; if (k[i] == q) return v as T; i = (i + 1) and (k.size - 1) } }
    fun lub(q: Long, f: () -> T): T = get(q) ?: f().also { put(q, it) }
    private fun put(q: Long, v: Any) { if (s * 2 >= k.size) { val a = k; val b = w; k = LongArray(a.size * 2); w = arrayOfNulls(k.size); s = 0; for (i in a.indices) b[i]?.let { put(a[i], it) } }; var i = ix(q, k.size); while (w[i] != null) i = (i + 1) and (k.size - 1); k[i] = q; w[i] = v; s++ }
    companion object { fun pot(n: Int): Int { var m = 16; while (m < n * 2) m *= 2; return m } } }
internal class ZbiorL(n: Int) { private val m = MapaL<Any>(n); fun ma(q: Long) = m.get(q) != null; fun dodaj(q: Long) { m.lub(q) { this } } }
