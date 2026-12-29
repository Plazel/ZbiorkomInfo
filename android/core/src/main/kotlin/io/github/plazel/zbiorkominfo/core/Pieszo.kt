package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Droga piesza: metry (schody półtora raza dłużej) i punkty (jednostki mapy albo – po [naMapie] – szerokość i długość). */
class Droga(val m: Double, val pts: List<DoubleArray>) {
    fun naMapie() = pts.map { doubleArrayOf(-it[1] / 1000, it[0] / (1000 * COS)) }
    companion object { val COS = Math.cos(54.45 * Math.PI / 180); fun minuty(m: Double, ta_sama: Boolean = false) = max(1, ceil(m / 75 - .05).toInt() - (if (ta_sama) 1 else 0)) }
}

/** Trasy piesze po sieci dróg i chodników z data/walk/ – dokładnie ten sam sposób co na stronie (index.html między znacznikami PIESZO; opis i przyczyny tam).
 *  Zgodność sprawdza PorownajPieszo z wzorcem z t/android/pieszo.js. */
class Pieszo(private val src: Source, private val area: String) {
    class Czesc(val q: Double, val c: List<IntArray>, val k: String, val b: List<IntArray>)
    private class Wpis(val f: String, val x0: Double, val y0: Double, val x1: Double, val y1: Double)
    private val spis: List<Wpis>? by lazy { runCatching { src.file("walk/$area.json")?.let { b -> val r = JsonReader(b.inputStream().reader()); val l = ArrayList<Wpis>(); r.beginArray(); while (r.hasNext()) { r.beginArray(); l.add(Wpis(r.nextString(), r.nextDouble(), r.nextDouble(), r.nextDouble(), r.nextDouble())); r.endArray() }; l } }.getOrNull() }
    private val czesci = object : LinkedHashMap<String, Czesc>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Czesc>?) = size > 8 }
    private fun czesc(f: String): Czesc? = synchronized(czesci) { czesci[f] } ?: runCatching { src.file("walk/$f.json")?.let(::czytaj) }.getOrNull()?.also { synchronized(czesci) { czesci[f] = it } }

    /** sieć dla prostokąta obejmującego punkty (jednostki mapy) z zapasem [mar]; null – sieci nie da się wczytać */
    fun siec(pts: List<DoubleArray>, mar: Double): Siec? { val b = doubleArrayOf(pts.minOf { it[0] } - mar, pts.minOf { it[1] } - mar, pts.maxOf { it[0] } + mar, pts.maxOf { it[1] } + mar)
        val l = (spis ?: return null).filter { it.x1 >= b[0] && it.x0 <= b[2] && it.y1 >= b[1] && it.y0 <= b[3] }.map { czesc(it.f) ?: return null }; return Siec(l, b) }

    companion object {
        fun czytaj(b: ByteArray): Czesc { val r = JsonReader(b.inputStream().reader()); var q = 20.0; var c: List<IntArray> = emptyList(); var k = ""; var z: List<IntArray> = emptyList()
            fun l(): List<IntArray> { val o = ArrayList<IntArray>(); r.beginArray(); while (r.hasNext()) { val a = IntBuf(); r.beginArray(); while (r.hasNext()) a.add(r.nextInt()); r.endArray(); o.add(a.out()) }; r.endArray(); return o }
            r.beginObject(); while (r.hasNext()) when (r.nextName()) { "q" -> q = r.nextDouble(); "c" -> c = l(); "k" -> k = r.nextString(); "b" -> z = l(); else -> r.skipValue() }; return Czesc(q, c, k, z) }
        /** koszt rodzajów dróg: 0 chodnik, 1 ulica lokalna, 2 większa, 3 główna, 4 krajowa, 5 schody, 6 dojazd, 7 rowerowa, 8 gruntowa, 9 nieznany, 10 przerwa w sieci */
        val KOSZT = doubleArrayOf(1.0, 1.0, 1.12, 1.3, 1.8, 1.5, 1.12, 1.1, 1.1, 1.0, 4.0); const val R = 250.0
        private fun f(x0: Double, y0: Double, x1: Double, y1: Double, x: Double, y: Double) = (x1 - x0) * (y - y0) - (y1 - y0) * (x - x0)
        fun przecina(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double, dx: Double, dy: Double) = f(ax, ay, bx, by, cx, cy) * f(ax, ay, bx, by, dx, dy) < 0 && f(cx, cy, dx, dy, ax, ay) * f(cx, cy, dx, dy, bx, by) < 0
    }

    private class Dbl(var a: DoubleArray = DoubleArray(1024)) { var s = 0; fun add(v: Double) { if (s == a.size) a = a.copyOf(s * 2); a[s++] = v } }
    /** dojście punktu do sieci: odcinek, ułamek, koszt, metry, miejsce */
    class Dojscie(val e: Int, val t: Double, val c: Double, val d: Double, val x: Double, val y: Double)
    class Bieg(val d: DoubleArray, val pr: IntArray, val a: List<Dojscie>, val lim: Double)

    class Siec(czesci: List<Czesc>, b: DoubleArray) {
        val mx = 111.32 * Math.cos((b[1] + b[3]) / 2000 * (Math.PI / 180)) / Droga.COS; val my = 111.32
        private val bx = Dbl(); private val by = Dbl(); private val bea = IntBuf(1024); private val beb = IntBuf(1024); private val bel = Dbl(); private val bek = IntBuf(1024); private val bar = ArrayList<DoubleArray>()
        private val x: DoubleArray get() = bx.a; private val y: DoubleArray get() = by.a; private val ea: IntArray get() = bea.a; private val eb: IntArray get() = beb.a; private val el: DoubleArray get() = bel.a; private val ek: IntArray get() = bek.a
        private val at: IntArray; private val ad: IntArray; private val comp: IntArray
        private fun odc(u: Int, v: Int, l: Double, k: Int) { bea.add(u); beb.add(v); bel.add(l); bek.add(k) }
        init { val id = HashMap<Long, Int>(); val sn = HashSet<Long>()
            fun node(ix: Int, iy: Int, q: Double) = id.getOrPut((ix + 2000000L) * 4000000L + (iy + 2000000L)) { bx.add(ix / q); by.add(iy / q); bx.s - 1 }
            czesci.forEach { p -> val q = p.q; val x0 = b[0] * q; val y0 = b[1] * q; val x1 = b[2] * q; val y1 = b[3] * q; fun poza(px: Int, py: Int, xx: Int, yy: Int) = px < x0 && xx < x0 || px > x1 && xx > x1 || py < y0 && yy < y0 || py > y1 && yy > y1
                p.b.forEach { a -> var xx = a[0]; var yy = a[1]; var i = 2; while (i < a.size) { val px = xx; val py = yy; xx += a[i]; yy += a[i + 1]; i += 2; if (!poza(px, py, xx, yy)) bar.add(doubleArrayOf(px / q, py / q, xx / q, yy / q)) } }
                p.c.forEachIndexed { ci, a -> val k = if (p.k.isNotEmpty()) p.k[ci] - '0' else 9; var xx = a[0]; var yy = a[1]; var i = 2
                    while (i < a.size) { val px = xx; val py = yy; xx += a[i]; yy += a[i + 1]; i += 2; if (poza(px, py, xx, yy)) continue; val u = node(px, py, q); val v = node(xx, yy, q); if (u == v || !sn.add(min(u, v) * 67108864L + max(u, v))) continue; odc(u, v, hypot((xx - px) / q * mx, (yy - py) / q * my), k) } } }
            zszyj(); val n = bx.s; val m = bea.s; at = IntArray(n + 1); ad = IntArray(2 * m); for (e in 0 until m) { at[ea[e] + 1]++; at[eb[e] + 1]++ }; for (i in 0 until n) at[i + 1] += at[i]; val f = at.copyOf(); for (e in 0 until m) { ad[f[ea[e]]++] = e; ad[f[eb[e]]++] = e }
            comp = IntArray(n) { -1 }; val st = IntBuf(64); var nc = 0; for (i in 0 until n) if (comp[i] < 0) { comp[i] = nc; st.add(i); while (st.s > 0) { val u = st.a[--st.s]; for (j in at[u] until at[u + 1]) { val e = ad[j]; val v = if (ea[e] == u) eb[e] else ea[e]; if (comp[v] < 0) { comp[v] = nc; st.add(v) } } }; nc++ } }

        /** końce dróg urwane tuż przed inną drogą (do 15 m) */
        private fun zszyj() { val n0 = bx.s; val m0 = bea.s; val dg = IntArray(n0); val nb = IntArray(n0); val c = .3; val gr = HashMap<Long, IntBuf>(); fun ce(x: Double, y: Double) = floor(x / c + 1e5).toLong() * 4000000L + floor(y / c + 1e6).toLong()
            for (e in 0 until m0) { dg[ea[e]]++; dg[eb[e]]++; nb[ea[e]] = eb[e]; nb[eb[e]] = ea[e] }
            for (e in 0 until m0) { val ax = x[ea[e]]; val ay = y[ea[e]]; val cx = x[eb[e]]; val cy = y[eb[e]]; val s = ceil(max(abs(cx - ax), abs(cy - ay)) / c * 2).toInt() + 1; var l = -1L; for (i in 0..s) { val q = ce(ax + (cx - ax) * i / s, ay + (cy - ay) * i / s); if (q == l) continue; l = q; gr.getOrPut(q) { IntBuf(4) }.add(e) } }
            for (n in 0 until n0) if (dg[n] == 1) { var be = -1; var bt = 0.0; var bd = 0.0
                for (i in -1..1) for (j in -1..1) gr[ce(x[n] + i * c, y[n] + j * c)]?.let { g -> for (z in 0 until g.s) { val e = g.a[z]; val u = ea[e]; val v = eb[e]; if (u == n || v == n || u == nb[n] || v == nb[n]) continue
                    val dx = (x[v] - x[u]) * mx; val dy = (y[v] - y[u]) * my; val qx = (x[n] - x[u]) * mx; val qy = (y[n] - y[u]) * my; val t = max(0.0, min(1.0, (qx * dx + qy * dy) / (dx * dx + dy * dy))); val d = hypot(qx - t * dx, qy - t * dy); if (d <= 15 && (be < 0 || d < bd || d == bd && e < be)) { be = e; bt = t; bd = d } } }
                if (be < 0) continue; val u = ea[be]; val v = eb[be]; val jx = x[u] + bt * (x[v] - x[u]); val jy = y[u] + bt * (y[v] - y[u]); if (bar.any { przecina(x[n], y[n], jx, jy, it[0], it[1], it[2], it[3]) }) continue
                var w = if (bt <= 0) u else if (bt >= 1) v else -1; if (w < 0) { w = bx.s; bx.add(jx); by.add(jy); val l = el[be]; val k = ek[be]; odc(u, w, bt * l, k); odc(w, v, (1 - bt) * l, k) }; odc(n, w, bd, if (bd <= 4) 9 else 10) } }

        fun dojscia(p: DoubleArray): List<Dojscie> { val rx = R / mx; val ry = R / my; val px = p[0] * mx; val py = p[1] * my; val c = ArrayList<Dojscie>()
            val br = bar.filter { q -> val x0 = q[0] * mx; val y0 = q[1] * my; val dx = q[2] * mx - x0; val dy = q[3] * my - y0; val t = max(0.0, min(1.0, ((px - x0) * dx + (py - y0) * dy) / (dx * dx + dy * dy))); hypot(px - x0 - t * dx, py - y0 - t * dy) > 12 }
            for (e in 0 until bea.s) { val ax = x[ea[e]]; val ay = y[ea[e]]; val cx = x[eb[e]]; val cy = y[eb[e]]; if (ax < p[0] - rx && cx < p[0] - rx || ax > p[0] + rx && cx > p[0] + rx || ay < p[1] - ry && cy < p[1] - ry || ay > p[1] + ry && cy > p[1] + ry) continue
                val x0 = ax * mx; val y0 = ay * my; val dx = cx * mx - x0; val dy = cy * my - y0; val t = max(0.0, min(1.0, ((px - x0) * dx + (py - y0) * dy) / (dx * dx + dy * dy))); val d = hypot(px - x0 - t * dx, py - y0 - t * dy); if (d <= R) c.add(Dojscie(e, t, 0.0, d, ax + t * (cx - ax), ay + t * (cy - ay))) }
            c.sortWith(compareBy({ it.d }, { it.e })); val o = ArrayList<Dojscie>(); if (c.isEmpty()) return o; val mn = HashMap<Int, DoubleArray>(); val d0 = c[0].d
            for (i in c.indices) { val q = c[i]; val k = comp[ea[q.e]]; if (q.d > d0 + 100) break; val w = mn[k]; if (w != null && (q.d > w[0] + 25 || w[1] >= 6)) continue
                var z = 0; var j = 0; while (j < i && z < 3) { val g = c[j]; if (g.d <= q.d - 1 && g.d >= .5 && przecina(p[0], p[1], q.x, q.y, x[ea[g.e]], y[ea[g.e]], x[eb[g.e]], y[eb[g.e]])) z++; j++ }
                val b = br.any { przecina(p[0], p[1], q.x, q.y, it[0], it[1], it[2], it[3]) }; if (w != null && (b || z > 2)) continue
                if (w != null) w[1]++ else mn[k] = doubleArrayOf(q.d, 1.0); o.add(Dojscie(q.e, q.t, q.d * 1.2 + z * 40 + (if (b) 300 else 0), q.d, q.x, q.y)) }
            return o }

        fun bieg(a: List<Dojscie>, lim: Double): Bieg { val n = bx.s; val d = DoubleArray(n) { Double.POSITIVE_INFINITY }; val pr = IntArray(n) { -1 }; var hk = DoubleArray(256); var hn = IntArray(256); var hs = 0
            fun push(k: Double, v: Int) { if (hs == hk.size) { hk = hk.copyOf(hs * 2); hn = hn.copyOf(hs * 2) }; var i = hs++; while (i > 0) { val p = (i - 1) shr 1; if (hk[p] <= k) break; hk[i] = hk[p]; hn[i] = hn[p]; i = p }; hk[i] = k; hn[i] = v }
            fun pop(): Int { val v = hn[0]; hs--; val k = hk[hs]; val w = hn[hs]; if (hs > 0) { var i = 0; while (true) { var c = 2 * i + 1; if (c >= hs) break; if (c + 1 < hs && hk[c + 1] < hk[c]) c++; if (hk[c] >= k) break; hk[i] = hk[c]; hn[i] = hn[c]; i = c }; hk[i] = k; hn[i] = w }; return v }
            a.forEachIndexed { i, s -> val l = el[s.e] * KOSZT[ek[s.e]]; val u = ea[s.e]; val v = eb[s.e]; val du = s.c + s.t * l; if (du < d[u]) { d[u] = du; pr[u] = -2 - i; push(du, u) }; val dv = s.c + (1 - s.t) * l; if (dv < d[v]) { d[v] = dv; pr[v] = -2 - i; push(dv, v) } }
            val done = BooleanArray(n); while (hs > 0) { val c = hk[0]; val u = pop(); if (done[u]) continue; done[u] = true; if (c > lim) break; for (j in at[u] until at[u + 1]) { val e = ad[j]; val v = if (ea[e] == u) eb[e] else ea[e]; val w = c + el[e] * KOSZT[ek[e]]; if (w < d[v]) { d[v] = w; pr[v] = e; push(w, v) } } }
            return Bieg(d, pr, a, lim) }

        fun droga(r: Bieg, p: DoubleArray, q: DoubleArray): Droga? { val pro = hypot((p[0] - q[0]) * mx, (p[1] - q[1]) * my); if (pro <= 25) return Droga(pro, listOf(p, q)); var b = Double.POSITIVE_INFINITY; var bn = -1; var bq: Dojscie? = null; var bs: Dojscie? = null
            dojscia(q).forEach { c -> val l = el[c.e] * KOSZT[ek[c.e]]; val u = r.d[ea[c.e]] + c.t * l + c.c; val v = r.d[eb[c.e]] + (1 - c.t) * l + c.c; if (u < b) { b = u; bn = ea[c.e]; bq = c; bs = null }; if (v < b) { b = v; bn = eb[c.e]; bq = c; bs = null }
                r.a.forEach { s -> if (s.e == c.e) { val w = s.c + abs(s.t - c.t) * l + c.c; if (w < b) { b = w; bq = c; bs = s } } } }
            val k = bq; if (k == null || b > r.lim + R) return if (pro <= 60) Droga(pro * 1.5, listOf(p, q)) else null; val wg = { e: Int -> el[e] * (if (ek[e] == 5) 1.5 else 1.0) }; val pts = arrayListOf(q, doubleArrayOf(k.x, k.y)); var m = k.d; var s = bs
            if (s != null) m += abs(s.t - k.t) * wg(s.e)
            else { var u = bn; m += (if (u == ea[k.e]) k.t else 1 - k.t) * wg(k.e); while (true) { pts.add(doubleArrayOf(x[u], y[u])); val e = r.pr[u]; if (e < -1) { s = r.a[-2 - e]; m += (if (u == ea[s.e]) s.t else 1 - s.t) * wg(s.e); break }; m += wg(e); u = if (ea[e] == u) eb[e] else ea[e] } }
            m += s!!.d; if (pro <= 60 && m > pro * 2.5) return Droga(pro * 1.5, listOf(p, q)); pts.add(doubleArrayOf(s.x, s.y)); pts.add(p); pts.reverse()
            return Droga(m, pts.filterIndexed { i, a -> i == 0 || hypot((a[0] - pts[i - 1][0]) * mx, (a[1] - pts[i - 1][1]) * my) > .3 }) }
    }
}
