package io.github.plazel.zbiorkominfo.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

/** Rzut mapy (Web Mercator) w jednostkach ok. 111 m na szerokości [lat0] – tych samych, w których układ linii liczy strona. */
class Rzut(lat0: Double) { private val s = 360000 * cos(lat0 * PI / 180)
    fun x(lon: Double) = (lon + 180) / 360 * s
    fun y(lat: Double) = (.5 - ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI)) * s
    fun lon(x: Double) = x / s * 360 - 180
    fun lat(y: Double) = atan(sinh(PI * (1 - 2 * y / s))) * 180 / PI
    /** jednostek na jednostkę ekranu (dp) przy powiększeniu [zoom] (kafelek 512) */ fun k(zoom: Double) = s / (512 * 2.0.pow(zoom))
    fun punkty(g: Shape) = DoubleArray(g.size * 2).also { for (i in 0 until g.size) { it[2 * i] = x(g.lon(i)); it[2 * i + 1] = y(g.lat(i)) } } }

/** Zaznaczona linia: trasa podstawowa (albo wybrany wariant), blade odnogi wariantów, przystanki; [dirs] – przystanki kolejnych kierunków, [vs] – tylko na wariantach, [ve] – krańce wariantów. */
class LiniaMapy(val r: Route, val kolor: String, val glowne: List<Shape>, val blade: List<Shape>, val dirs: List<List<String>>, val vs: Set<String> = emptySet(), val ve: Set<String> = emptySet(), /** wybrany kierunek albo wariant: strzałki na przystankach pokazują, dokąd jedzie */ val zwrot: Boolean = false)

/** Znak przystanku na narysowanych liniach. [kat] – strzałka (przystanek w jednym kierunku), [belka] – dotknięty przystanek: prostokąt w poprzek wszystkich jego linii (dwa końce osi).
 *  [blok] – nazwa ze znakami linii (kraniec) albo sama nazwa: położenie lewego górnego rogu względem przystanku, gdy znalazło się na nią miejsce. */
class ZnakPrzyst(val nazwa: String, val id: String, val x: Double, val y: Double, val kolor: String, val kraniec: Boolean, val kat: Double?, val belka: DoubleArray?, val linie: List<Pair<Route, Boolean>>, val wiersze: List<List<Pair<Route, Boolean>>>, var blok: DoubleArray? = null)

/** Linie zaznaczone na mapie z przystankami – to samo, co strona rysuje w parCourses i renderLabels. Położenia przystanków i nazw zależą od powiększenia, więc liczone są razem z układem linii. */
class LinieMapy(val linie: List<LiniaMapy>, val rzut: Rzut, private val stop: (String) -> Stop?, /** słupki dotkniętego przystanku */ private val dotkniety: Set<String> = emptySet(), /** kolejność znaków linii przy krańcu (Sections.kolejnosc) */ private val kolejnosc: Comparator<Route> = Comparator { a, b -> Natural.compare(a.n, b.n) }) {
    val przebiegi: List<ParLine> = linie.flatMap { l -> val r = l.r; val noc = r.t == "night"; val m = if (r.t == "rail" || r.cat == "metro") 0 else if (r.cat == "cable" || r.cat == "ferry") 2 else 1; val o = WAZNOSC[r.t] ?: 3; val g = l.kolor + if (noc) "|n" else ""
        l.glowne.filter { it.size > 1 }.map { ParLine(r.id, rzut.punkty(it), g, m, o, false, noc) } + l.blade.filter { it.size > 1 }.map { ParLine(r.id, rzut.punkty(it), g, m, o, true, noc) } }
    val wiazki = Wiazki(przebiegi)
    private val poId = linie.associateBy { it.r.id }

    private class P(val nazwa: String, val id: String, val x0: Double, val y0: Double) { val term = LinkedHashSet<Route>(); val vterm = LinkedHashSet<Route>(); val lin = LinkedHashSet<String>(); val vlin = LinkedHashSet<String>(); val dirs = HashMap<String, HashMap<Int, DoubleArray>>(); val snap = HashMap<String, DoubleArray>(); var moj = false }
    private val przyst: List<P> = run { val st = LinkedHashMap<String, ArrayList<P>>(); val pkt = HashMap<String, List<DoubleArray>>(); przebiegi.groupBy { it.id }.forEach { (id, l) -> pkt[id] = l.map { it.c } }
        fun cl(s: Stop): P { val x = rzut.x(s.lon); val y = rzut.y(s.lat); val l = st.getOrPut(s.name) { ArrayList() }; return (l.firstOrNull { abs(it.x0 - x) + abs(it.y0 - y) < 8 } ?: P(s.name, s.id, x, y).also { l.add(it) }).also { if (s.id in dotkniety) it.moj = true } }
        /* miejsce na własnym przebiegu linii (słupek stoi obok jezdni); zbyt daleko – samo położenie słupka */
        fun snap(p: P, id: String, s: Stop) { if (id in p.snap) return; val x = rzut.x(s.lon); val y = rzut.y(s.lat); var bd = 1.5 * 1.5; var b: DoubleArray? = null
            pkt[id]?.forEach { c -> var i = 2; while (i < c.size) { val ax = c[i - 2]; val ay = c[i - 1]; val dx = c[i] - ax; val dy = c[i + 1] - ay; val l = dx * dx + dy * dy; val t = if (l > 0) (((x - ax) * dx + (y - ay) * dy) / l).coerceIn(0.0, 1.0) else 0.0; val px = ax + t * dx; val py = ay + t * dy; val d = (px - x) * (px - x) + (py - y) * (py - y); if (d < bd) { bd = d; b = doubleArrayOf(px, py, dx, dy) }; i += 2 } }
            b?.let { p.snap[id] = it } }
        linie.forEach { l -> l.dirs.forEachIndexed { di, dd -> val s = dd.map(stop); s.forEachIndexed { k, q -> if (q == null || q.lat == 0.0) return@forEachIndexed; val o = cl(q); o.lin.add(l.r.id); snap(o, l.r.id, q); val a = s[max(0, k - 1)] ?: q; val b = s[min(s.size - 1, k + 1)] ?: q
                    o.dirs.getOrPut(l.r.id) { HashMap() }[di] = doubleArrayOf(b.lon - a.lon, a.lat - b.lat); if (k == 0 || k == s.size - 1) o.term.add(l.r) } }
            fun v(id: String): P? { val q = stop(id)?.takeIf { it.lat != 0.0 } ?: return null; val o = cl(q); if (l.r.id !in o.lin) o.vlin.add(l.r.id); snap(o, l.r.id, q); return o }
            l.vs.forEach { v(it) }; l.ve.forEach { v(it)?.vterm?.add(l.r) } }
        st.values.flatten() }

    /** przystanki dla układu [u]; [obrot] mapy w stopniach, [mierz] – szerokość napisu (nazwa krańca grubsza i większa); [mapaPojazdow] – same kropki bez wariantów */
    fun znaki(u: Uklad, obrot: Double, mierz: (String, Boolean) -> Float, poprzednie: Map<String, Int> = emptyMap(), mapaPojazdow: Boolean = false): List<ZnakPrzyst> { val k = u.k; val tylkoKrance = dotkniety.isNotEmpty(); val lim = PAR_W * k * max(6, linie.size + 4)
        class It(val p: P, val linie: List<String>, var x: Double, var y: Double, val seg: DoubleArray?, val term: List<Route>, val vterm: List<Route>, val pri: Int) { val kraniec get() = term.isNotEmpty() || vterm.isNotEmpty(); var belka: DoubleArray? = null; var n = doubleArrayOf(0.0, 0.0); var bb = DoubleArray(4); var sx = 0.0; var sy = 0.0 }
        fun srt(l: Collection<Route>) = l.sortedWith(kolejnosc)
        val it0 = przyst.mapNotNull { p -> val moje = if (mapaPojazdow) p.lin.toList() else p.lin + p.vlin; if (moje.isEmpty()) return@mapNotNull null; val term = srt(p.term); val vterm = if (tylkoKrance || mapaPojazdow) emptyList() else srt(p.vterm.filter { it !in p.term }); if (tylkoKrance && term.isEmpty() && !p.moj) return@mapNotNull null
            val sp = moje.firstNotNullOfOrNull { p.snap[it] }; val x = sp?.get(0) ?: p.x0; val y = sp?.get(1) ?: p.y0; if (x < u.win[0] || y < u.win[1] || x > u.win[0] + u.win[2] || y > u.win[1] + u.win[3]) return@mapNotNull null
            It(p, moje.toList(), x, y, sp?.let { doubleArrayOf(it[2], it[3]) }, term, vterm, (if (term.isNotEmpty() || vterm.isNotEmpty()) 1000 else 0) + (if (term.isNotEmpty()) 500 else 0) + (term.size + vterm.size) * 20 + term.count { it.f || it.t == "rail" || it.t == "tram" } * 40 + p.lin.size + (if (p.nazwa in poprzednie) 600 else 0)) }
        val ra = obrot * PI / 180; val rc = cos(ra); val rs = sin(ra)
        it0.forEach { q -> var sx = 0.0; var sy = 0.0; var n = 0; q.linie.forEach { id -> u.blisko(id, q.x, q.y, lim)?.let { sx += it[0]; sy += it[1]; n++ } }; if (n > 0) { q.x = sx / n; q.y = sy / n }
            // dotknięty przystanek: rzuty na wszystkie zaznaczone linie w pobliżu – prostokąt obejmuje całą wiązkę
            if (q.p.moj && tylkoKrance) { var tx = 0.0; var ty = 0.0; val pp = ArrayList<DoubleArray>(); poId.keys.forEach { id -> u.blisko(id, q.x, q.y, lim)?.let { b -> pp.add(doubleArrayOf((b[0] - q.x) / k, (b[1] - q.y) / k)); val l = hypot(b[3], b[4]).let { if (it == 0.0) 1.0 else it }; var a = b[3] / l; var c = b[4] / l; if (a * tx + c * ty < 0) { a = -a; c = -c }; tx += a; ty += c } }
                if (pp.isNotEmpty()) { if (tx == 0.0 && ty == 0.0) q.seg?.let { tx = it[0]; ty = it[1] }; if (tx == 0.0 && ty == 0.0) tx = 1.0; val tl = hypot(tx, ty); tx /= tl; ty /= tl; val nx = -ty; val ny = tx; var lo = 1e9; var hi = -1e9; pp.forEach { val d = it[0] * nx + it[1] * ny; lo = min(lo, d); hi = max(hi, d) }
                    val len = hi - lo + PAR_W + 8; val c = (lo + hi) / 2; q.belka = doubleArrayOf(nx * (c - len / 2), ny * (c - len / 2), nx * (c + len / 2), ny * (c + len / 2)); q.n = doubleArrayOf(nx * rc - ny * rs, nx * rs + ny * rc) } } }
        // miejsca na nazwy krańców i dotkniętego przystanku: obok znaku, bez nakładania na inne znaki i nazwy
        val zaj = HashMap<Long, ArrayList<DoubleArray>>(); val C = 64.0; fun kom(b: DoubleArray, f: (Long) -> Unit) { for (i in Math.floor(b[0] / C).toLong()..Math.floor(b[2] / C).toLong()) for (j in Math.floor(b[1] / C).toLong()..Math.floor(b[3] / C).toLong()) f(i * 1000003 + j) }
        fun zajete(b: DoubleArray): Boolean { var h = false; kom(b) { c -> if (!h) zaj[c]?.let { l -> if (l.any { o -> b[0] < o[2] && b[2] > o[0] && b[1] < o[3] && b[3] > o[1] }) h = true } }; return h }
        fun zajmij(b: DoubleArray) = kom(b) { zaj.getOrPut(it) { ArrayList() }.add(b) }
        val l = it0.sortedByDescending { it.pri }; l.forEach { q -> val ax = (q.x - u.ox) / k; val ay = (q.y - u.oy) / k; q.sx = ax * rc - ay * rs; q.sy = ax * rs + ay * rc; val b = q.belka
            if (b != null) { val x1 = b[0] * rc - b[1] * rs; val y1 = b[0] * rs + b[1] * rc; val x2 = b[2] * rc - b[3] * rs; val y2 = b[2] * rs + b[3] * rc; val g = BELKA / 2 * 1.0; q.bb = doubleArrayOf(min(x1, x2) - g, min(y1, y2) - g, max(x1, x2) + g, max(y1, y2) + g); zajmij(doubleArrayOf(q.sx + q.bb[0] - 2, q.sy + q.bb[1] - 2, q.sx + q.bb[2] + 2, q.sy + q.bb[3] + 2)) }
            else { val r = if (q.kraniec) 8.0 else 6.0; zajmij(doubleArrayOf(q.sx - r, q.sy - r, q.sx + r, q.sy + r)) } }
        val tlok = linie.size > 6
        return l.map { q -> val r0 = poId.getValue(q.linie[0]); val ds = q.linie.map { q.p.dirs[it].orEmpty() }; val jeden = ds.isNotEmpty() && ds.all { it.size == 1 } && (linie.size > 1 || r0.zwrot || r0.dirs.size > 1)
            var kat: Double? = null; if (jeden) { var v = ds[0].values.first(); val sg = q.seg; if (sg != null && (sg[0] != 0.0 || sg[1] != 0.0)) v = if (sg[0] * v[0] + sg[1] * v[1] >= 0) sg else doubleArrayOf(-sg[0], -sg[1]); if (v[0] != 0.0 || v[1] != 0.0) kat = atan2(v[1], v[0]) * 180 / PI }
            // znaki linii w kilku rzędach, najwyżej ok. 268 w rzędzie
            val wie = ArrayList<ArrayList<Pair<Route, Boolean>>>(); if (q.kraniec) { var sz = 0f; (q.term.map { it to false } + q.vterm.map { it to true }).sortedWith { a, b -> kolejnosc.compare(a.first, b.first) }.forEach { x -> val z = szerZnaku(x.first, mierz) + 4; if (wie.isEmpty() || sz + z > 268) { wie.add(ArrayList()); sz = 0f }; wie.last().add(x); sz += z } }
            val zn = ZnakPrzyst(q.p.nazwa, q.p.id, q.x, q.y, r0.kolor, q.kraniec, kat, q.belka, wie.flatten(), wie)
            if (q.kraniec || q.belka != null) { val bw = wie.maxOfOrNull { w -> w.fold(-4f) { a, x -> a + szerZnaku(x.first, mierz) + 4 } } ?: 0f; val w = max(mierz(q.p.nazwa, q.kraniec), bw).toDouble(); val h = if (q.kraniec) 46.0 + (wie.size - 1) * 28 else 17.0; val gap = if (q.kraniec) 11.0 else 9.0
                val kand = if (q.belka != null) { val m = 6.0; val b = q.bb; val bel = q.belka!!; fun ob(x: Double, y: Double) = doubleArrayOf(x * rc - y * rs, x * rs + y * rc)
                    val e1 = ob(bel[0], bel[1]); val e2 = ob(bel[2], bel[3]); val up = if (e1[1] < e2[1]) e1 else e2; val dn = if (up === e1) e2 else e1; val rt = if (e1[0] > e2[0]) e1 else e2; val lf = if (rt === e1) e2 else e1
                    val pion = listOf(doubleArrayOf(up[0] - w / 2, b[1] - m - h), doubleArrayOf(dn[0] - w / 2, b[3] + m)); val poz = listOf(doubleArrayOf(b[2] + m, rt[1] - h / 2), doubleArrayOf(b[0] - m - w, lf[1] - h / 2)); if (abs(q.n[1]) >= abs(q.n[0])) pion + poz else poz + pion }
                else listOf(doubleArrayOf(gap, -h / 2), doubleArrayOf(-gap - w, -h / 2), doubleArrayOf(-w / 2, -gap - h), doubleArrayOf(-w / 2, gap), doubleArrayOf(gap, -h + 4), doubleArrayOf(gap, -4.0), doubleArrayOf(-gap - w, -h + 4), doubleArrayOf(-gap - w, -4.0))
                val dawne = poprzednie[q.p.nazwa]; val kol = if (dawne != null && dawne in kand.indices) listOf(dawne) + kand.indices else kand.indices.toList(); fun ramka(c: DoubleArray) = doubleArrayOf(q.sx + c[0] - 4, q.sy + c[1] - 4, q.sx + c[0] + w + 4, q.sy + c[1] + h + 4)
                val c = kol.firstOrNull { !zajete(ramka(kand[it])) } ?: if (q.belka != null || q.term.isNotEmpty() && !tlok) 0 else null
                if (c != null) { zajmij(ramka(kand[c])); zn.blok = doubleArrayOf(kand[c][0], kand[c][1], w, h, c.toDouble()) } }
            zn } }

    companion object { const val PAR_W = 5.0; /** grubość prostokąta dotkniętego przystanku */ const val BELKA = 12; private val WAZNOSC = mapOf("rail" to 0, "tram" to 1, "trol" to 2, "bus" to 3, "repl" to 3, "night" to 4)
        fun okragly(r: Route) = r.t == "tram" || r.t == "rail" && r.n.length <= 5 || r.nt
        /** szerokość znaku linii przy krańcu (wysokość 25) */
        fun szerZnaku(r: Route, mierz: (String, Boolean) -> Float): Float = if (okragly(r) || r.n.length <= 3) 25f else max(25f, mierz(r.n, true) / 16f * 12.5f + (if (r.t == "rail") 14 else 8)) } }

private fun Shape.blisko(la: Double, lo: Double, m: Double): Boolean { val mx = 111320 * cos(la * PI / 180); val my = 110540.0; for (i in 1 until size) { val ax = (lon(i - 1) - lo) * mx; val ay = (lat(i - 1) - la) * my; val dx = (lon(i) - lo) * mx - ax; val dy = (lat(i) - la) * my - ay; val l = dx * dx + dy * dy; val t = if (l > 0) (-(ax * dx + ay * dy) / l).coerceIn(0.0, 1.0) else 0.0; if (hypot(ax + t * dx, ay + t * dy) < m) return true }; return false }
/** Zaznaczona linia do narysowania: cała ([trasa] = null) albo wybrany kierunek i wariant. Odnogi zjazdów do zajezdni i przejazdów technicznych pomijane jak na stronie (depPiece). */
fun MapData.linia(r: Route, kolor: String, trasa: MapRoute?, bezWariantow: Boolean, bezZajezdni: Boolean, nerdy: Boolean = false, /** „Scalaj kierunki”: oba kierunki trasy podstawowej jedną linią */ scal: Rzut? = null, stop: (String) -> Stop? = { null }): LiniaMapy { val l = lines.getValue(r.id)
    if (trasa != null && trasa.trasy.isNotEmpty()) return LiniaMapy(r, kolor, trasa.shapes, trasa.pale, trasa.trasy.map { it.stops }, zwrot = trasa.trasy.map { it.d }.distinct().size == 1)
    fun p(id: String) = stop(id)?.takeIf { it.lat != 0.0 }
    fun sr(s: Shape, e: List<MapVariant>) = e.any { it.shape.blisko(s.lat(s.size / 2), s.lon(s.size / 2), 44.0) }
    val zj = l.vr.filter { it.depot }; val nz = l.vr.filter { !it.depot }; val tech = l.vr.filter { !it.main && it.stops.size == 2 }
    fun blizej(a: Stop?, la: Double, lo: Double) = a != null && hypot((a.lat - la) * 110540, (a.lon - lo) * 111320 * cos(la * PI / 180)) < 67
    val od = if (bezWariantow) emptyList() else l.variants.filter { s -> val zaj = bezZajezdni && (l.dp.any { id -> p(id)?.let { s.blisko(it.lat, it.lon, 44.0) } == true } || zj.isNotEmpty() && sr(s, zj) && !sr(s, nz))
        val n = s.size - 1; val te = !nerdy && tech.any { e -> val a = p(e.stops[0]); val b = p(e.stops[1]); blizej(a, s.lat(0), s.lon(0)) && blizej(b, s.lat(n), s.lon(n)) || blizej(b, s.lat(0), s.lon(0)) && blizej(a, s.lat(n), s.lon(n)) }; !zaj && !te }
    val bez = if (bezZajezdni) l.dp.toHashSet() else emptySet(); val gl = l.vr.filter { it.main && it.shape.size > 1 }
    val trzon = if (scal == null || gl.map { it.d }.distinct().size < 2) l.shapes else Scalanie.kierunki(gl.map { scal.punkty(it.shape) }).map { p -> Shape(DoubleArray(p.size) { i -> if (i % 2 == 0) scal.lat(p[i + 1]) else scal.lon(p[i - 1]) }) }
    return LiniaMapy(r, kolor, trzon, od, l.dirs, if (bezWariantow) emptySet() else l.vs.filter { it !in bez }.toSet(), if (bezWariantow) emptySet() else l.ve.filter { it !in bez }.toSet()) }
