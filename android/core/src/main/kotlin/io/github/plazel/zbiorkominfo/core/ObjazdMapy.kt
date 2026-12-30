package io.github.plazel.zbiorkominfo.core

import java.util.PriorityQueue

/**
 * Objazd narysowany na mapie: przebieg po ulicach, którymi jeżdżą linie ([objazd]), odcinek bez kursów ([poza]) i przystanki pominięte. Punkty w jednostkach mapy strony; [lat], [lon] – położenie.
 * Ten sam sposób co na stronie (dtMap, dtCut, dtRoads, dtPt); tam, gdzie przebiegu nie da się ustalić, nie ma prostych kresek na przełaj.
 */
class RysunekObjazdu(val objazd: List<List<DoubleArray>>, val poza: List<DoubleArray>, val pominiete: List<String>) {
    companion object { private val COS = Math.cos(54.45 * Math.PI / 180); fun x(lon: Double) = lon * COS * 1000; fun y(lat: Double) = -lat * 1000; fun lon(p: DoubleArray) = p[0] / COS / 1000; fun lat(p: DoubleArray) = -p[1] / 1000
        fun z(m: MapData, punkty: Map<String, Map<String, DoubleArray>>, ix: Index, r: Route, l: Line, o: Objazd) = Rys(m, punkty, ix).rysuj(r, l, o) }

    private class Rys(m: MapData, private val sn: Map<String, Map<String, DoubleArray>>, private val ix: Index) {
        // (kolejność linii jak na stronie: identyfikatory będące liczbami rosnąco, potem pozostałe)
        private val linie: List<Pair<Route, MapLine>> = m.lines.values.mapNotNull { l -> ix.byId[l.id]?.let { it to l } }.let { a -> val (li, po) = a.partition { (r, _) -> r.id.length < 10 && r.id.all { it in '0'..'9' } }; li.sortedBy { it.first.id.toInt() } + po }
        private val pam = HashMap<String, List<Array<DoubleArray>>>()
        private fun przebiegi(l: MapLine) = pam.getOrPut(l.id) { (l.shapes + l.variants).map { s -> Array(s.size) { doubleArrayOf(Math.round(x(s.lon(it)) * 100) / 100.0, Math.round(y(s.lat(it)) * 100) / 100.0) } } }
        private fun punkt(s: String, wl: String): DoubleArray? { sn[wl]?.get(s)?.let { return it }; linie.forEach { (r, _) -> sn[r.id]?.get(s)?.let { return it } }; return ix.stops[s]?.let { doubleArrayOf(x(it.lon), y(it.lat)) } }
        private fun hyp(a: DoubleArray, b: DoubleArray) = Math.hypot(b[0] - a[0], b[1] - a[1])

        fun rysuj(r: Route, l: Line, o: Objazd): RysunekObjazdu { val ids = l.dirs[o.di].stops.map { it.id }; val k = SiecPolaczen.rodzaj(r); val poza = ArrayList<DoubleArray>(); val a = o.od; val b = o.doSi; if (a != null && b != null && b > a) for (i in a + 1..b) poza.addAll(kawalek(ids[i - 1], ids[i], r.id, k, null, false))
            val out = ArrayList<List<DoubleArray>>(); val d = o.droga; if (d != null) { val p = d.mapNotNull { punkt(it, r.id) }; val u = if (p.size > 1) Ulice(p + poza, k, poza) else null; var q = ArrayList<DoubleArray>(); for (i in 1 until d.size) { val c = kawalek(d[i - 1], d[i], null, k, u, d.size == 2); if (c.isEmpty()) { if (q.size > 1) out.add(q); q = ArrayList() } else q.addAll(c) }; if (q.size > 1) out.add(q) }
            return RysunekObjazdu(out, poza, o.pominiete.map { ids[it] }) }

        /** przebieg między dwoma przystankami wzdłuż linii, która staje na obu; inaczej ulicami */
        private fun kawalek(a: String, b: String, wl: String?, k: String, u: Ulice?, ulicami: Boolean): List<DoubleArray> { var naj: Pair<List<DoubleArray>, Double>? = null
            fun proba(l: MapLine): Pair<List<DoubleArray>, Double>? { val s = sn[l.id] ?: return null; val pa = s[a] ?: return null; val pb = s[b] ?: return null; var n: Pair<List<DoubleArray>, Double>? = null
                przebiegi(l).forEach { c -> if (c.size < 2) return@forEach; val x = blisko(c, pa); val y = blisko(c, pb); if (x[1] > .04 || y[1] > .04 || x[0] > y[0] || x[0] == y[0] && x[2] > y[2]) return@forEach; val q = listOf(pa) + c.slice(x[0].toInt() + 1..y[0].toInt()) + listOf(pb); var d = 0.0; for (i in 1 until q.size) d += hyp(q[i - 1], q[i]); if (d > 4 * hyp(pa, pb) + .3) return@forEach; if (n == null || d < n!!.second) n = q to d }; return n }
            if (!ulicami) { if (wl != null) linie.firstOrNull { it.first.id == wl }?.let { naj = proba(it.second) }; if (naj == null) linie.forEach { (r, l) -> if (r.id != wl && SiecPolaczen.rodzaj(r) == k) proba(l)?.let { x -> if (naj == null || x.second < naj!!.second) naj = x } } }
            naj?.let { return it.first }; val p = punkt(a, wl ?: ""); val q = punkt(b, wl ?: ""); return if (p == null || q == null || u == null) emptyList() else u.droga(p, q) ?: emptyList() }
        /** najbliższy odcinek przebiegu: numer, odległość, miejsce na nim */
        private fun blisko(c: Array<DoubleArray>, p: DoubleArray): DoubleArray { var bi = -1; var bd = 1e9; var bt = 0.0; for (i in 1 until c.size) { val a = c[i - 1]; val dx = c[i][0] - a[0]; val dy = c[i][1] - a[1]; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1e-12 else it }; val t = (((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / l2).coerceIn(0.0, 1.0); val d = Math.hypot(a[0] + t * dx - p[0], a[1] + t * dy - p[1]); if (d < bd) { bd = d; bi = i - 1; bt = t } }; return doubleArrayOf(bi.toDouble(), bd, bt) }

        /** ulice, którymi jeżdżą linie tego rodzaju, jako sieć dookoła podanych punktów; zamknięty odcinek jest 40 razy droższy */
        private inner class Ulice(pts: List<DoubleArray>, k: String, private val unikaj: List<DoubleArray>) { private val X = ArrayList<DoubleArray>(); private val adj = ArrayList<ArrayList<DoubleArray>>(); private val siatka = HashMap<Long, ArrayList<Int>>()
            private fun wezel(x: Double, y: Double): Int { val gx = Math.floor(x / .1).toLong(); val gy = Math.floor(y / .1).toLong(); var b = -1; var bd = .065; for (i in -1..1) for (j in -1..1) siatka[(gx + i) * 100003 + gy + j]?.forEach { n -> val d = Math.hypot(X[n][0] - x, X[n][1] - y); if (d < bd) { bd = d; b = n } }; if (b >= 0) return b; X.add(doubleArrayOf(x, y)); adj.add(ArrayList()); siatka.getOrPut(gx * 100003 + gy) { ArrayList() }.add(X.size - 1); return X.size - 1 }
            private fun zamkniete(x: Double, y: Double): Boolean { for (i in 1 until unikaj.size) { val a = unikaj[i - 1]; val dx = unikaj[i][0] - a[0]; val dy = unikaj[i][1] - a[1]; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1e-12 else it }; val t = (((x - a[0]) * dx + (y - a[1]) * dy) / l2).coerceIn(0.0, 1.0); if (Math.hypot(a[0] + t * dx - x, a[1] + t * dy - y) < .035) return true }; return false }
            init { val x0 = pts.minOf { it[0] } - 15; val y0 = pts.minOf { it[1] } - 15; val x1 = pts.maxOf { it[0] } + 15; val y1 = pts.maxOf { it[1] } + 15
                linie.forEach { (r, l) -> val rk = SiecPolaczen.rodzaj(r); if (rk != k && !(k == "bus" && rk == "tram")) return@forEach; val f = if (rk == k) 1.0 else 1.4
                    fun lacz(a: Int, b: Int) { if (a == b) return; var w = hyp(X[a], X[b]) * f; if (zamkniete((X[a][0] + X[b][0]) / 2, (X[a][1] + X[b][1]) / 2)) w *= 40; adj[a].add(doubleArrayOf(b.toDouble(), w)); adj[b].add(doubleArrayOf(a.toDouble(), w)) }
                    przebiegi(l).forEach { c -> var pv = -1; for (i in c.indices) { val q = c[i]; if (!(q[0] >= x0 && q[0] <= x1 && q[1] >= y0 && q[1] <= y1)) { pv = -1; continue }
                        if (pv >= 0) { val a = c[i - 1]; val n = Math.ceil(hyp(a, q) / .08).toInt(); for (t0 in 1 until n) { val t = t0.toDouble() / n; val v = wezel(a[0] + (q[0] - a[0]) * t, a[1] + (q[1] - a[1]) * t); lacz(pv, v); pv = v } }
                        val v = wezel(q[0], q[1]); if (pv >= 0) lacz(pv, v); pv = v } } } }
            private fun najblizszy(p: DoubleArray): Int { var b = -1; var bd = .6; X.forEachIndexed { n, q -> val d = hyp(q, p); if (d < bd) { bd = d; b = n } }; return b }
            fun droga(a: DoubleArray, b: DoubleArray): List<DoubleArray>? { val s = najblizszy(a); val t = najblizszy(b); if (s < 0 || t < 0) return null; if (s == t) return listOf(a, b); val dist = DoubleArray(X.size) { Double.MAX_VALUE }; val prev = IntArray(X.size) { -1 }; val h = PriorityQueue<DoubleArray>(compareBy { it[0] }); dist[s] = 0.0; h.add(doubleArrayOf(0.0, s.toDouble()))
                while (h.isNotEmpty()) { val q = h.poll()!!; val u = q[1].toInt(); if (q[0] > dist[u]) continue; if (u == t) break; adj[u].forEach { e -> val v = e[0].toInt(); val nd = q[0] + e[1]; if (nd < dist[v]) { dist[v] = nd; prev[v] = u; h.add(doubleArrayOf(nd, e[0])) } } }
                if (dist[t] == Double.MAX_VALUE || dist[t] > 6 * hyp(a, b) + 3) return null; val o = ArrayDeque<DoubleArray>(); var u = t; while (u >= 0) { o.addFirst(X[u]); u = prev[u] }; return listOf(a) + o + listOf(b) } } }
}
