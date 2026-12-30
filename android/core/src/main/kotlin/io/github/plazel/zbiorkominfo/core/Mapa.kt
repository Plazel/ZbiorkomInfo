package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken

/** Przebieg na mapie: kolejne szerokości i długości geograficzne. */
class Shape(val p: DoubleArray) { val size get() = p.size / 2; fun lat(i: Int) = p[i * 2]; fun lon(i: Int) = p[i * 2 + 1] }

/** Wariant linii: kierunek, czy trasa podstawowa, przystanki, przebieg. */
class MapVariant(val d: Int, val main: Boolean, val stops: List<String>, val n: Int, val note: Int, val shape: Shape, val depot: Boolean)

class MapLine(val id: String, val shapes: List<Shape>, val variants: List<Shape>, val dirs: List<List<String>>, val vr: List<MapVariant>, val notes: List<String>) {
    /** słupki trasy podstawowej i wariantów */
    val stopIds: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { LinkedHashSet<String>().apply { dirs.forEach { addAll(it) }; vr.forEach { addAll(it.stops) } } }
}

/** Trasa linii wybrana na mapie: przebiegi, przystanki i to, co widać bladym kolorem pod nią. */
class MapRoute(val shapes: List<Shape>, val stops: List<String>, val pale: List<Shape>)

/**
 * Wybór trasy linii na mapie: kierunek ([d], null – oba) i wariant ([v]: MAIN – trasa podstawowa, ALL – wszystkie, 0… – wariant z listy uwag).
 * Linie zbiorcze (Gdynia 7xx) zamiast wariantów mają przystanki początkowe ([poczatki]); wtedy [v] to numer początku, a ALL – wszystkie trasy.
 */
class MapChoice(val l: MapLine, private val name: (String) -> String, private val bezZajezdni: Boolean, private val techniczne: Boolean) {
    private val vr = l.vr.filter { it.shape.size > 1 && it.stops.size > 1 }
    private val glowne = vr.filter { it.main }
    /** kierunki trasy podstawowej */ val kierunki: List<Int> = glowne.map { it.d }.distinct().sorted()
    val poczatki: List<FanGroup> = if (!Timetable.fan.matches(l.id) || vr.map { it.d }.distinct().size != 1) emptyList() else fanGroups(vr.mapIndexed { i, v -> Triple(i, v.stops.map(name), if (v.main) 1 else 0) })
    /** numery wariantów do wyboru; przejazdy techniczne (tylko pierwszy i ostatni przystanek) – z „Dla nerdów” */
    val warianty: List<Int> = if (poczatki.isNotEmpty()) emptyList() else vr.filter { it.note >= 0 && !(bezZajezdni && it.depot) && (techniczne || it.main || it.stops.size > 2) }.map { it.note }.distinct().sorted()
    fun krance(d: Int?): Pair<String, String>? = (glowne.firstOrNull { it.d == (d ?: kierunki.firstOrNull()) })?.let { name(it.stops.first()) to name(it.stops.last()) }
    /** kierunek, w którym wariant jeździ: wybrany, a gdy tam nie jeździ – jego własny */
    fun kierunekWariantu(v: Int, d: Int?): Int? = if (d == null || v < 0 || poczatki.isNotEmpty()) d else vr.filter { it.note == v }.map { it.d }.let { if (d in it) d else it.firstOrNull() ?: d }
    fun opis(v: Int): String = l.notes.getOrElse(v) { "" }
    fun trasa(v: Int, d: Int?): MapRoute { val q = if (poczatki.isNotEmpty()) (if (v in poczatki.indices) poczatki[v].pats.map { vr[it] } else vr) else if (v == ALL) vr.filter { !(bezZajezdni && it.depot) && (techniczne || it.main || it.stops.size > 2) && (d == null || it.d == d) } else if (v >= 0) vr.filter { it.note == v && !(bezZajezdni && it.depot) }.let { x -> x.filter { d == null || it.d == d }.ifEmpty { x } } else glowne.filter { d == null || it.d == d }
        val s = LinkedHashSet<String>().apply { q.forEach { addAll(it.stops) } }.toList(); val cala = v == MAIN && d == null && poczatki.isEmpty()
        return MapRoute(if (cala || q.isEmpty()) l.shapes else q.map { it.shape }, if (q.isEmpty()) l.dirs.flatten() else s, if (cala) l.variants else if (v == ALL || v in poczatki.indices) emptyList() else l.shapes) }
    companion object { const val MAIN = -1; const val ALL = -2 }
}

/** Linie narysowane na mapie miasta (data/map*.json). */
class MapData(val lines: Map<String, MapLine>) {
    companion object {
        fun path(area: String) = if (area in setOf("tri", "km", "ns", "byd")) "map.json" else "map_$area.json"
        private val COS = Math.cos(54.45 * Math.PI / 180)
        private fun shape(j: JsonReader): Shape { val b = IntBuf(256); j.beginArray(); while (j.hasNext()) b.add(j.nextInt()); j.endArray(); val g = b.out(); val o = DoubleArray(g.size); var x = 0; var y = 0
            for (i in 0 until g.size / 2) { x += g[i * 2]; y += g[i * 2 + 1]; o[i * 2] = -y / 100000.0; o[i * 2 + 1] = x / (COS * 100000) }; return Shape(o) }
        private inline fun JsonReader.arr(f: () -> Unit) { beginArray(); while (hasNext()) f(); endArray() }
        private inline fun JsonReader.obj(f: (String) -> Unit) { beginObject(); while (hasNext()) f(nextName()); endObject() }
        private fun JsonReader.strs(): List<String> { val l = ArrayList<String>(); arr { l.add(nextString()) }; return l }

        fun read(b: ByteArray, want: (String) -> Boolean = { true }): MapData { val j = JsonReader(b.inputStream().reader()); val m = HashMap<String, MapLine>()
            j.obj { k -> if (k != "routes") j.skipValue() else j.obj { id -> if (!want(id)) j.skipValue() else m[id] = line(j, id) } }; return MapData(m) }
        private fun line(j: JsonReader, id: String): MapLine { val g = ArrayList<Shape>(); val v = ArrayList<Shape>(); val d = ArrayList<List<String>>(); val vr = ArrayList<MapVariant>(); var lt = emptyList<String>(); var dp = emptyList<String>()
            j.obj { k -> when (k) { "lt" -> lt = j.strs(); "g" -> j.arr { g.add(shape(j)) }; "v" -> j.arr { v.add(shape(j)) }; "d" -> j.arr { d.add(j.strs()) }; "dp" -> if (j.peek() == JsonToken.BEGIN_ARRAY) dp = j.strs() else j.skipValue()
                "vr" -> j.arr { var di = 0; var main = false; var s = emptyList<String>(); var n = 0; var l = -1; var q: Shape? = null
                    j.obj { x -> when (x) { "d" -> di = j.nextInt(); "m" -> main = j.nextInt() != 0; "s" -> s = j.strs(); "n" -> n = j.nextInt(); "l" -> l = if (j.peek() == JsonToken.NUMBER) j.nextInt() else { j.skipValue(); -1 }; "g" -> q = shape(j); else -> j.skipValue() } }
                    if (q != null && q!!.size > 1) vr.add(MapVariant(di, main, s, n, l, q!!, false)) }
                else -> j.skipValue() } }
            val ds = dp.toHashSet(); return MapLine(id, g.filter { it.size > 1 }, v.filter { it.size > 1 }, d, vr.map { if (!it.main && it.stops.any { s -> s in ds }) MapVariant(it.d, it.main, it.stops, it.n, it.note, it.shape, true) else it }, lt) }
    }
}

/** Kawałek linii narysowany w wiązce: kolor, przesunięcie w bok (w szerokościach linii, dodatnie – na prawo od kierunku punktów). */
class Strand(val key: String, val shape: Shape, val off: Float)

/**
 * Linie jednej ulicy obok siebie. Przebiegi (różniące się o kilka metrów) sprowadzane są do wspólnego szkieletu ulic; na każdym odcinku o stałym zestawie linii
 * każda dostaje własne miejsce, a kolejność jest ta sama na całej trasie. Linie jednego koloru to jedna kreska.
 */
object Bundles {
    private const val STEP = 9.0; private const val SNAP = 15.0; private const val CELL = 20.0

    fun of(lines: List<Pair<String, List<Shape>>>): List<Strand> {
        val keys = lines.map { it.first }.distinct(); if (keys.size < 2) return lines.flatMap { (k, l) -> l.map { Strand(k, it, 0f) } }
        val first = lines.firstOrNull { it.second.isNotEmpty() }?.second?.first() ?: return emptyList(); val la0 = first.lat(0); val lo0 = first.lon(0); val my = 110540.0; val mx = Math.cos(la0 * Math.PI / 180) * 111320
        val vx = ArrayList<Double>(); val vy = ArrayList<Double>(); val dx = ArrayList<Double>(); val dy = ArrayList<Double>(); val own = ArrayList<Int>(); val at = ArrayList<Int>(); val grid = HashMap<Long, IntBuf>(); val adj = ArrayList<HashSet<Int>>()
        fun cell(x: Double, y: Double) = Math.floor(x / CELL).toLong() * 1000003L + Math.floor(y / CELL).toLong()
        val edges = HashMap<Long, HashSet<Int>>(); fun ek(a: Int, b: Int) = minOf(a, b).toLong() * 4294967296L + maxOf(a, b)
        val walks = ArrayList<Pair<Int, IntArray>>(); var run = 0
        for ((key, shapes) in lines) { val ki = keys.indexOf(key)
            for (s in shapes) { run++; val w = IntBuf(256); var last = -1; var n = 0; val m = s.size
                fun put(x: Double, y: Double, ux: Double, uy: Double) { var b = -1; var bd = SNAP * SNAP; val cx = Math.floor(x / CELL).toLong(); val cy = Math.floor(y / CELL).toLong()
                    // (linia trzyma się nitki, po której już biegnie: sąsiedzi ostatniego punktu mają pierwszeństwo)
                    if (last >= 0) for (v in adj[last]) { val q = (vx[v] - x) * (vx[v] - x) + (vy[v] - y) * (vy[v] - y); if (own[v] != run && q < bd * 1.2 && Math.abs(dx[v] * ux + dy[v] * uy) > .7) { bd = q; b = v } }
                    if (b < 0) for (a in cx - 1..cx + 1) for (c in cy - 1..cy + 1) { val l = grid[a * 1000003L + c] ?: continue; for (i in 0 until l.s) { val v = l.a[i]; if (own[v] == run && Math.abs(at[v] - n) < 12) continue; val q = (vx[v] - x) * (vx[v] - x) + (vy[v] - y) * (vy[v] - y); if (q < bd && Math.abs(dx[v] * ux + dy[v] * uy) > .8) { bd = q; b = v } } }
                    if (b < 0) { b = vx.size; vx.add(x); vy.add(y); dx.add(ux); dy.add(uy); own.add(run); at.add(n); adj.add(HashSet()); grid.getOrPut(cell(x, y)) { IntBuf(8) }.add(b) }
                    n++; if (b == last) return
                    w.add(b); if (last >= 0) { adj[last].add(b); adj[b].add(last) }; last = b }
                for (i in 1 until m) { val ax = (s.lon(i - 1) - lo0) * mx; val ay = (s.lat(i - 1) - la0) * my; val bx = (s.lon(i) - lo0) * mx; val by = (s.lat(i) - la0) * my; val d = Math.hypot(bx - ax, by - ay); if (d < .01) continue; val k = maxOf(1, Math.ceil(d / STEP).toInt()); val ux = (bx - ax) / d; val uy = (by - ay) / d
                    if (w.s == 0) put(ax, ay, ux, uy); for (q in 1..k) put(ax + (bx - ax) * q / k, ay + (by - ay) * q / k, ux, uy) }
                bezZebow(w.out()).let { if (it.size > 1) walks.add(ki to it) } } }
        fun count() { edges.clear(); adj.forEach { it.clear() }; walks.forEach { (k, w) -> for (i in 1 until w.size) { edges.getOrPut(ek(w[i - 1], w[i])) { HashSet() }.add(k); adj[w[i - 1]].add(w[i]); adj[w[i]].add(w[i - 1]) } } }
        count()
        // krótkie zejście z nitki, którą jadą pozostałe linie (różnica kilku metrów między przebiegami) – z powrotem na wspólną
        fun around(a: Int, b: Int, max: Int, set: Set<Int>): IntArray? { val prev = HashMap<Int, Int>(); prev[a] = -1; var fr = listOf(a); for (h in 0 until max) { val nf = ArrayList<Int>()
            for (u in fr) for (v in adj[u]) { if (v in prev || (edges[ek(u, v)]?.count { it !in set } ?: 0) == 0) continue; prev[v] = u; if (v == b) { val o = IntBuf(); var x = b; while (x != -1) { o.add(x); x = prev.getValue(x) }; return o.out().reversedArray() }; nf.add(v) }; if (nf.isEmpty()) return null; fr = nf }; return null }
        repeat(3) { var ch = false
            for (wi in walks.indices) { val (k, w) = walks[wi]; val o = IntBuf(w.size + 8); o.add(w[0]); var i = 1
                while (i < w.size) { val set = edges.getValue(ek(w[i - 1], w[i])); var j = i; while (j < w.size && edges[ek(w[j - 1], w[j])] == set) j++; val n = j - i; val alt = if (n in 1..14 && set.size < keys.size) around(w[i - 1], w[j - 1], n + n / 2 + 2, set)?.takeIf { it.size > 1 } else null
                    if (alt != null) { ch = true; for (q in 1 until alt.size) o.add(alt[q]) } else for (q in i until j) o.add(w[q]); i = j }
                if (ch) { val c = bezZebow(o.out()); if (c.size > 1) walks[wi] = k to c } }
            if (ch) count() }
        // odcinki o stałym zestawie linii
        class Seg(val v: IntArray, val set: Set<Int>) { var flip = false; var done = false }
        val segs = ArrayList<Seg>(); val segOf = HashMap<Long, Seg>()
        fun cut() { segs.clear(); segOf.clear(); val used = HashSet<Long>(); walks.forEach { (_, w) -> var i = 1; while (i < w.size) { val e = ek(w[i - 1], w[i]); if (e in used) { i++; continue }; val set = edges.getValue(e); val o = IntBuf(64); o.add(w[i - 1]); o.add(w[i]); used.add(e); i++
            while (i < w.size) { val f = ek(w[i - 1], w[i]); if (f in used || edges[f] != set || adj[w[i - 1]].count { edges[ek(w[i - 1], it)] == set } > 2) break; used.add(f); o.add(w[i]); i++ }
            val s = Seg(o.out(), set); segs.add(s); for (q in 1 until s.v.size) segOf[ek(s.v[q - 1], s.v[q])] = s } } }
        cut()
        // styki krótsze niż kilkadziesiąt metrów, na których linia obecna po obu stronach ma przerwę – uzupełnione
        repeat(2) { var ch = false; segs.forEach { s -> if (s.v.size > 6) return@forEach; fun near(a: Int, b: Int): Set<Int> { val o = HashSet<Int>(); adj[a].forEach { x -> if (x != b) edges[ek(a, x)]?.let { o.addAll(it) } }; return o }
            val add = near(s.v.first(), s.v[1]).intersect(near(s.v.last(), s.v[s.v.size - 2])) - s.set; if (add.isNotEmpty()) { ch = true; for (q in 1 until s.v.size) { val e = ek(s.v[q - 1], s.v[q]); edges[e] = HashSet(edges.getValue(e)).apply { addAll(add) } } } }; if (ch) cut() }
        // kolejne odcinki z tym samym zestawem – jedna kreska
        val ends = HashMap<Int, ArrayList<Seg>>(); segs.forEach { ends.getOrPut(it.v.first()) { ArrayList() }.add(it); ends.getOrPut(it.v.last()) { ArrayList() }.add(it) }
        val joined = ArrayList<Seg>(); val gone = HashSet<Seg>()
        segs.forEach { s -> if (s in gone) return@forEach; gone.add(s); var v = s.v
            repeat(2) { while (true) { val e = v.last(); val n = ends[e]?.filter { it !in gone && it.set == s.set } ?: break; if (n.size != 1 || adj[e].count { edges[ek(e, it)] == s.set } != 2) break; val t = n[0]; gone.add(t); v += (if (t.v.first() == e) t.v else t.v.reversedArray()).drop(1).toIntArray() }; v = v.reversedArray() }
            joined.add(Seg(v, s.set)) }
        segs.clear(); segs.addAll(joined); segOf.clear(); segs.forEach { s -> for (q in 1 until s.v.size) segOf[ek(s.v[q - 1], s.v[q])] = s }
        // zwrot odcinków: zgodny na kolejnych odcinkach tej samej linii – linie nie zamieniają się stronami
        fun fwd(s: Seg, a: Int, b: Int): Boolean { for (q in 1 until s.v.size) { if (s.v[q - 1] == a && s.v[q] == b) return true; if (s.v[q - 1] == b && s.v[q] == a) return false }; return true }
        val link = HashMap<Seg, ArrayList<Triple<Seg, Boolean, Int>>>()
        walks.forEach { (_, w) -> var ps: Seg? = null; var pf = true; for (i in 1 until w.size) { val s = segOf[ek(w[i - 1], w[i])] ?: continue; if (s === ps) continue; val f = fwd(s, w[i - 1], w[i]); val p = ps; if (p != null) { val same = pf == f; val wt = p.set.count { it in s.set }; link.getOrPut(p) { ArrayList() }.add(Triple(s, same, wt)); link.getOrPut(s) { ArrayList() }.add(Triple(p, same, wt)) }; ps = s; pf = f } }
        segs.sortedByDescending { it.set.size * 1000 + it.v.size }.forEach { s0 -> if (s0.done) return@forEach; s0.done = true; val q = java.util.PriorityQueue<Triple<Seg, Boolean, Int>>(compareByDescending { it.third }); fun push(s: Seg) = link[s]?.forEach { (t, same, wt) -> if (!t.done) q.add(Triple(t, if (same) s.flip else !s.flip, wt)) }
            push(s0); while (q.isNotEmpty()) { val (t, f, _) = q.poll()!!; if (t.done) continue; t.done = true; t.flip = f; push(t) } }
        val out = ArrayList<Strand>()
        segs.forEach { s -> val l = s.set.sorted(); val v = if (s.flip) s.v.reversedArray() else s.v; val p = DoubleArray(v.size * 2); v.forEachIndexed { i, a -> p[i * 2] = vy[a] / my + la0; p[i * 2 + 1] = vx[a] / mx + lo0 }; val sh = Shape(thin(p)); l.forEachIndexed { i, k -> out.add(Strand(keys[k], sh, i - (l.size - 1) / 2f)) } }
        return out
    }

    /** bez zawrotów krótszych niż ok. 30 m (skutek sprowadzania do wspólnych punktów); dłuższe – dojazd do przystanku i powrót tą samą ulicą – zostają */
    private fun bezZebow(w0: IntArray): IntArray { val o = IntBuf(w0.size); var i = 0
        while (i < w0.size) { val x = w0[i]; if (o.s > 0 && o.a[o.s - 1] == x) { i++; continue }
            if (o.s > 1 && o.a[o.s - 2] == x) { var r = 1; while (o.s - 2 - r >= 0 && i + r < w0.size && o.a[o.s - 2 - r] == w0[i + r]) r++; if (r <= 3) { o.s -= r; i += r; continue } }
            o.add(x); i++ }
        return o.out() }

    /** bez punktów leżących na prostej (co 9 m) – mniej rysowania, ten sam kształt */
    private fun thin(p: DoubleArray): DoubleArray { val n = p.size / 2; if (n < 3) return p; val keep = BooleanArray(n); keep[0] = true; keep[n - 1] = true; val st = ArrayDeque<Pair<Int, Int>>(); st.addLast(0 to n - 1); val cs = Math.cos(p[0] * Math.PI / 180)
        while (st.isNotEmpty()) { val (a, b) = st.removeAt(st.size - 1); if (b - a < 2) continue; val ax = p[a * 2 + 1] * cs; val ay = p[a * 2]; val dx = p[b * 2 + 1] * cs - ax; val dy = p[b * 2] - ay; val l2 = dx * dx + dy * dy; var m = -1; var md = 0.7 / 111000
            for (i in a + 1 until b) { val x = p[i * 2 + 1] * cs - ax; val y = p[i * 2] - ay; val t = if (l2 > 0) ((x * dx + y * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val d = Math.hypot(x - t * dx, y - t * dy); if (d > md) { md = d; m = i } }
            if (m > 0) { keep[m] = true; st.addLast(a to m); st.addLast(m to b) } }
        val o = DoubleArray(keep.count { it } * 2); var j = 0; for (i in 0 until n) if (keep[i]) { o[j++] = p[i * 2]; o[j++] = p[i * 2 + 1] }; return o }
}
