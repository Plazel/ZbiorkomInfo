package io.github.plazel.zbiorkominfo.core

/** Wybrany przystanek: nazwa, miasto, wybrane słupki (puste – wszystkie), miasto Trójmiasta przy powtarzających się nazwach. */
data class StopSel(val name: String, val city: String, val poles: List<String> = emptyList(), val town: String? = null) {
    val area: String? get() = town ?: city.takeIf { it in TRI3 }
    companion object { val TRI3 = setOf("gda", "sop", "gdy") }
}
val TRI_CITIES = setOf("gda", "sop", "gdy", "all")

/** Kurs rozkładowy: linia, kierunek, profil, minuta początku od dzisiejszej północy. */
class Run(val r: Route, val line: Line, val di: Int, val pi: Int, val t0: Int) {
    val d: Dir get() = line.dirs[di]; val off: IntArray get() = d.prof[pi].off; val ps: IntArray get() = d.pats[d.prof[pi].pat]
    val key: String get() = "${r.id}|$di|$t0"
    /** ten sam kurs liczony od północy innego dnia (minęła północ: dni = −1) */ fun przesun(dni: Int) = Run(r, line, di, pi, t0 + dni * 1440)
}

/** Odjazd na tablicy; minuty od dzisiejszej północy. */
class Board(val t: Double, val sch: Double, val r: Route, val head: String, val pole: String, val stop: String, val sid: String, val live: Boolean = false, val delay: Int? = null, val run: Run? = null, val k: Int = 0) {
    fun copy(t: Double = this.t, sch: Double = this.sch, head: String = this.head, live: Boolean = this.live, delay: Int? = this.delay, run: Run? = this.run, k: Int = this.k) = Board(t, sch, r, head, pole, stop, sid, live, delay, run, k)
}

/** Odjazdy z przystanku według rozkładu. */
class Boards(val ix: Index, val src: Source, val clock: Clock, val city: String) {
    val tt = Timetable(ix, Calendar(ix, city) { clock.now() })
    private val byStop: Map<String, List<Route>> by lazy { val m = LinkedHashMap<String, ArrayList<Route>>(); ix.routes.forEach { r -> if (inCity(r, city)) r.allStops.forEach { m.getOrPut(it) { ArrayList() }.add(r) } }; m }
    private val sids: Map<String, List<Stop>> by lazy { ix.order.mapNotNull { ix.stops[it] }.groupBy { it.name } }

    fun routesAt(name: String): List<Route> = byStop[name].orEmpty()
    /** linie, które naprawdę stają na wybranym przystanku (ta sama nazwa bywa w dwóch miastach) */
    fun linesAt(st: StopSel): List<Route> = routesAt(st.name).filter { r -> runCatching { src.line(r) }.getOrNull()?.dirs?.any { d -> d.stops.indices.any { tt.name(d, it) == st.name && accepts(st, tt.stop(d, it)) } } == true }
    fun stopsNamed(name: String): List<Stop> = sids[name].orEmpty()
    val stopNames: Set<String> get() = byStop.keys

    /** czy słupek należy do wybranego przystanku (nazwa sprawdzana osobno) */
    fun accepts(st: StopSel, s: Stop): Boolean { val tw = st.area; return !(tw != null && s.area != tw && !(s.area == "oth" && st.town == null)) && (st.poles.isEmpty() || s.pole in st.poles) }

    /** słupki przystanku, na których coś staje */
    fun poles(st: StopSel): List<String> = stopsNamed(st.name).filter { accepts(st.copy(poles = emptyList()), it) && it.pole.isNotEmpty() }.map { it.pole }.distinct().sortedWith(Natural)

    /**
     * Słupki rozdzielone na dwa kierunki jazdy (depStopBoard na stronie): dla każdego słupka uśredniony kierunek do następnych przystanków wszystkich linii, dwa najbardziej różne słupki
     * zaczynają grupy, reszta trafia do bliższej. null – odjazdy ze wszystkich słupków są w podobną stronę albo słupków nie da się rozróżnić.
     */
    fun sides(st: StopSel): Sides? { val vec = java.util.TreeMap<String, DoubleArray>()
        routesAt(st.name).forEach { r -> runCatching { src.line(r) }.getOrNull()?.dirs?.forEach { d -> for (k in 0 until d.stops.size - 1) { if (tt.name(d, k) != st.name) continue; val x = tt.stop(d, k); if (x.pole.isEmpty() || !accepts(st, x)) continue
            val (a, b) = kier(x, tt.stop(d, k + 1)); val v = vec.getOrPut(x.pole) { DoubleArray(2) }; v[0] += a; v[1] += b } } }
        val u = vec.mapValues { (_, v) -> val l = Math.hypot(v[0], v[1]).takeIf { it > 0 } ?: 1.0; v[0] / l to v[1] / l }; val p = u.keys.toList(); fun il(a: Pair<Double, Double>, b: Pair<Double, Double>) = a.first * b.first + a.second * b.second
        var md = 2.0; var s1 = ""; var s2 = ""; for (a in p) for (b in p) { val q = il(u.getValue(a), u.getValue(b)); if (q < md) { md = q; s1 = a; s2 = b } }; if (p.size < 2 || md >= .3) return null
        val k1 = u.getValue(s1); val k2 = u.getValue(s2); val (a, b) = p.partition { il(u.getValue(it), k1) >= il(u.getValue(it), k2) }
        return Sides(a.sortedWith(Natural), b.sortedWith(Natural)) { q -> val run = q.run; if (run == null || q.k + 1 >= run.ps.size) true else kier(tt.stop(run.d, run.ps[q.k]), tt.stop(run.d, run.ps[q.k + 1])).let { il(it, k1) >= il(it, k2) } } }
    private fun kier(a: Stop, b: Stop): Pair<Double, Double> { val x = (b.lon - a.lon) * Math.cos(a.lat * Math.PI / 180); val y = b.lat - a.lat; val l = Math.hypot(x, y).takeIf { it > 0 } ?: 1.0; return x / l to y / l }
    /** [a], [b] – słupki obu kierunków; odjazd ze słupka spoza nich (peron podany dopiero na żywo) – według kierunku samego kursu */
    class Sides(val a: List<String>, val b: List<String>, private val inny: (Board) -> Boolean) { fun first(q: Board) = if (q.pole in a) true else if (q.pole in b) false else inny(q) }

    /**
     * miejsca w przebiegu, z których kurs odjeżdża z przystanku: dwa słupki pod rząd to jeden odjazd, postój na końcu kursu – żaden,
     * a linia okrężna wracająca na ten sam przystanek odjeżdża z niego przy każdym przejeździe
     */
    fun visits(d: Dir, name: String, ok: (Stop) -> Boolean): (Int) -> List<Int> {
        val at = BooleanArray(d.stops.size) { tt.name(d, it) == name }; if (at.none { it }) return { emptyList() }
        val v = arrayOfNulls<List<Int>>(d.prof.size)
        return { pi ->
            v[pi] ?: run {
                val ps = d.pats[d.prof[pi].pat]; val out = ArrayList<Int>(2); var e = ps.size - 1; var on = false; while (e >= 0 && at[ps[e]]) e--
                for (j in 0..e) if (!at[ps[j]]) on = false else if (!on && ok(ix.stops[tt.stopOf(d, pi, j)] ?: tt.stop(d, ps[j]))) { out.add(j); on = true }
                out.also { v[pi] = it }
            }
        }
    }

    /** odjazdy jednego dnia rozkładowego (day – data, shift – jej przesunięcie względem dziś w minutach) */
    fun day(st: StopSel, day: Day, shift: Int, from: Double = -1e9, to: Double = 1e9): List<Board> {
        val out = ArrayList<Board>()
        routesAt(st.name).forEach { r ->
            val l = runCatching { src.line(r) }.getOrNull() ?: return@forEach
            l.dirs.forEachIndexed { di, d ->
                val p = d.planOn(day); if (p.size == 0) return@forEachIndexed
                val v = visits(d, st.name) { accepts(st, it) }
                for (i in 0 until p.size) { val pi = p.prof(i); val pr = d.prof[pi]
                    v(pi).forEach { j -> if (!pr.noBoard(j)) { val t = p.t0(i) + pr.off[j] + shift; if (t >= from && t <= to) { val sid = tt.stopOf(d, pi, j)
                        out.add(Board(t.toDouble(), t.toDouble(), r, tt.name(d, d.pats[pr.pat].last()), ix.stops[sid]?.pole ?: "", st.name, sid, run = Run(r, l, di, pi, p.t0(i) + shift), k = j)) } } }
                }
            }
        }
        return out
    }

    /** dzień rozkładowy wczorajszy, dzisiejszy i jutrzejszy razem */
    fun around(st: StopSel, from: Double = -1e9, to: Double = 1e9): List<Board> { val d = clock.today(); return listOf(-1, 0, 1).flatMap { day(st, d + it, it * 1440, from, to) }.sortedBy { it.t } }

    fun days(): List<Pair<Day, Int>> { val d = clock.today(); return listOf(-1, 0, 1).map { d + it to it * 1440 } }

    /** kursy linii w pobliżu chwili nowM */
    inline fun runs(r: Route, from: Double, to: Double, f: (Run) -> Unit) {
        val l = runCatching { src.line(r) }.getOrNull() ?: return
        days().forEach { (day, sh) -> l.dirs.forEachIndexed { di, d -> val p = d.planOn(day); for (i in 0 until p.size) { val t0 = p.t0(i) + sh; val o = d.prof[p.prof(i)].off; if (t0 <= to && t0 + o.last() >= from) f(Run(r, l, di, p.prof(i), t0)) } } }
    }
}

/** godzina na tablicy: ">>>" – odjeżdża, "N min" do godziny, dalej HH:MM */
object BoardTime {
    val LIVE = setOf("gda", "sop", "gdy", "all", "byd", "poz", "krk", "waw", "ldz", "prg", "gzm", "osl")
    fun text(b: Board, nowM: Double, city: String): String {
        val left = b.t - nowM; val mins = b.live || city !in LIVE
        if (mins && left < 1) return ">>>"; if (mins && left < 60) return "${Math.floor(left).toInt()} min"
        return clock(b.t)
    }
    fun clock(t: Double): String { val m = Math.floorMod(Math.floor(t + 1e-6).toInt(), 1440); return "%02d:%02d".format(m / 60, m % 60) }
}
