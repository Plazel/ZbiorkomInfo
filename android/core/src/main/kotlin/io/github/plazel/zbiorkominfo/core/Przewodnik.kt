package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.util.concurrent.ConcurrentHashMap

/** Kurs prowadzony w mSIP i mKomputerze: przystanki (z peronami tego kursu) i minuty od jego początku; t0 – minuta początku od dzisiejszej północy. [run] – ten sam kurs w rozkładzie. */
class Jazda(val r: Route, val ids: List<String>, val st: List<Stop>, val off: IntArray, val t0: Int, val head: String, val zadanie: Set<Int>, val run: Run?) {
    val last get() = st.size - 1; fun t(j: Int) = (t0 + off[j]).toDouble()
    fun przesun(dni: Int) = Jazda(r, ids, st, off, t0 + dni * 1440, head, zadanie, run?.przesun(dni))
    companion object {
        fun z(x: Run, tt: Timetable): Jazda { val ids = x.ps.indices.map { tt.stopOf(x.d, x.pi, it) }; val st = x.ps.mapIndexed { i, p -> tt.ix.stops[ids[i]] ?: tt.stop(x.d, p) }
            return Jazda(x.r, ids, st, x.off, x.t0, tt.name(x.d, x.ps.last()), x.ps.indices.filterTo(HashSet()) { x.d.stops[x.ps[it]].onRequest }, x) }
    }
}

/** Co powiedzieć: przystanek [j] – pojazd na nim stoi ([next] = false) albo do niego jedzie. */
data class Zapowiedz(val j: Int, val next: Boolean)

/**
 * Miejsce na trasie według położenia (strona: gdProgress) – najbliższy odcinek między przystankami, tylko do przodu; każdy przystanek zapowiadany raz.
 * [src] zmienione (telefon, pojazd, rozkład) – miejsce szukane od nowa na całej trasie, ale bez powtarzania zapowiedzi.
 */
class Postep {
    var j = 0; private set; private var ann = -1; private var nx = -1; private var lastNx = -1; private var src: Any? = null; private var od = true
    class Miejsce(/** przystanek, na którym pojazd stoi */ val cur: Int?, val next: Int, val mow: Zapowiedz?, /** daleko od trasy: miejsce z rozkładu albo poprzednie */ val daleko: Boolean, /** metry do następnego przystanku */ val m: Double)
    /** zapowiedzi od nowa (włączony głos) */ fun odNowa() { ann = -1; nx = -1; lastNx = -1 }
    /** następne położenie szukane na całej trasie */ fun szukaj() { od = true }
    fun krok(st: List<Stop>, la: Double, lo: Double, src: Any, blisko: Double, wstecz: Boolean = false, si: Int? = null, at: Boolean = false): Miejsce { val last = st.size - 1; val cs = Math.cos(la * Math.PI / 180)
        fun x(i: Int) = (st[i].lon - lo) * cs * 111320
        fun y(i: Int) = (st[i].lat - la) * 110540
        if (this.src != src) { if (this.src != null) od = true; this.src = src }; val swiezy = od || ann < 0 && j == 0
        var bj = j; var bd = 1e9; val a0 = if (swiezy) 0 else maxOf(0, j - (if (wstecz) 1 else 0)); val a1 = if (swiezy) last else minOf(last, j + 4)
        for (i in a0 until a1) { val dx = x(i + 1) - x(i); val dy = y(i + 1) - y(i); val l2 = dx * dx + dy * dy; val u = if (l2 > 0) (-(x(i) * dx + y(i) * dy) / l2).coerceIn(0.0, 1.0) else 0.0; val d = Math.hypot(x(i) + u * dx, y(i) + u * dy); if (d < bd - 1) { bd = d; bj = i } }
        val daleko = bd > 500; if (daleko) bj = j else { j = bj; od = false }
        val dA = Math.hypot(x(bj), y(bj)); val nb = minOf(bj + 1, last); val dB = Math.hypot(x(nb), y(nb)); var cur: Int? = null; var next: Int
        if (dB < blisko) { cur = nb; next = nb + 1 } else if (dA < blisko) { cur = bj; next = bj + 1 } else next = bj + 1
        if (si != null && si in 0..last && distM(la, lo, st[si].lat, st[si].lon) < 1500 && (swiezy || si >= j)) { if (swiezy) j = 0; if (at) { cur = si; next = si + 1 } else { cur = if (dA < blisko && bj == si - 1) bj else null; next = si }; j = maxOf(j, si - (if (at) 0 else 1)) }
        var m: Zapowiedz? = null
        if (cur != null && cur > ann) { ann = cur; lastNx = -1; m = Zapowiedz(cur, false) } else if (cur == null && next <= last && next > ann && dA >= blisko && lastNx != next && next > nx) { nx = next; lastNx = next; m = Zapowiedz(next, true) }
        return Miejsce(cur, next, m, daleko, if (cur != null) 0.0 else dB) }
}

/** Dane mSIP miasta: kursy do wyboru, przesiadki, strefy taryfowe. */
class Przewodnik(private val live: Live) {
    private val bo get() = live.bo; private val ix get() = bo.ix; private val city get() = bo.city
    val mowa by lazy { Mowa(ix, city) }

    // strefy: słupki na granicy stref albo strefa każdego słupka (strefy.json)
    private val strefy: Pair<Set<String>, Map<String, String>> by lazy { runCatching { val o = JsonParser.parseString(String(bo.src.file("strefy.json")!!, Charsets.UTF_8)).asJsonObject
        o.getAsJsonArray("b").mapTo(HashSet()) { it.asString } to o.getAsJsonObject("z").entrySet().associate { it.key to it.value.asString } }.getOrDefault(emptySet<String>() to emptyMap()) }
    fun zmianaStrefy(k: Jazda, j: Int) = zmianaStrefy(k.ids, j)
    fun zmianaStrefy(ids: List<String>, j: Int): Boolean { if (j < 1 || j >= ids.size) return false; val (b, z) = strefy; if (ids[j] in b) return true; val p = z[ids[j - 1]]; val q = z[ids[j]]; return p != null && q != null && p != q }
    fun zapowiedz(k: Jazda, z: Zapowiedz, o: OpcjeMowy): List<Czesc> = mowa.segs(z.next, k.st[z.j].name, z.j == k.last, z.next && z.j in k.zadanie, z.next && zmianaStrefy(k, z.j), k.r.t == "rail", k.r.n, o)

    /** „przez …” przy kierunku – z uwagi przebiegu w rozkładzie („Kurs przez: …”) */
    fun przez(k: Jazda): String? = k.run?.let { x -> PRZEZ.find(x.d.notes.getOrElse(x.d.prof[x.pi].pat) { "" })?.groupValues?.get(1) }

    /** Kurs do wyboru: godzina prawdziwa (t) i z rozkładu (sch). */
    class Wybor(val b: Board, val t: Double) { val byl: Boolean get() = byl0; internal var byl0 = false }
    /** Kursy z przystanku: do [nast] w ciągu godziny i do [byle] z ostatnich 10 minut – według prawdziwych godzin, więc spóźniony, który jeszcze nie dojechał, nie znika. */
    fun doWyboru(st: StopSel, nast: Int, byle: Int): List<Wybor> { val nowM = bo.clock.nowM(); val sch = bo.around(st, nowM - 70, nowM + 75).filter { it.run != null }; val zywe = runCatching { live.departures(st, sch) }.getOrNull().orEmpty().filter { it.live }
        val l = sch.map { d -> Wybor(d, zywe.firstOrNull { it.r.n == d.r.n && Math.abs(it.sch - d.sch) <= 1.5 }?.t ?: d.t) }; val m = Math.floor(nowM)
        return l.filter { it.t < m && it.t >= m - 10 }.sortedBy { it.t }.takeLast(byle).onEach { it.byl0 = true } + l.filter { it.t >= m && it.t <= m + 60 }.sortedBy { it.t }.take(nast) }

    // ---- przesiadki
    class Przesiadka(val b: Board, /** przystanek o innej nazwie niż ten, na którym się wysiada */ val inny: String?, val min: Int)
    private class Hit(val t: Long, val l: List<Board>); private val odj = ConcurrentHashMap<String, Hit>()
    /** odjazdy ze słupków do 200 m od przystanku (na żywo, gdy są); pytane najwyżej co pół minuty */
    private fun odjazdy(sid: String): List<Board> { val ms = bo.clock.ms(); odj[sid]?.takeIf { ms - it.t in 0 until 30000 }?.let { return it.l }; val s = ix.stops[sid] ?: return emptyList(); val nowM = bo.clock.nowM()
        val sl = ix.stops.values.filter { Math.abs(it.lat - s.lat) < .003 && distM(it.lat, it.lon, s.lat, s.lon) <= 200 }; val ids = sl.mapTo(HashSet()) { it.id }
        val l = sl.map { it.name }.distinct().filter { it in bo.stopNames }.flatMap { n -> val st = StopSel(n, city); val sch = bo.around(st, nowM - 2, nowM + 180).filter { it.sid in ids }; val z = runCatching { live.departures(st, sch) }.getOrNull() ?: sch
            z.mapNotNull { b -> if (b.sid.isNotEmpty()) b.takeIf { it.sid in ids } else sl.firstOrNull { it.name == n && it.pole == b.pole }?.let { x -> Board(b.t, b.sch, b.r, b.head, b.pole, b.stop, x.id, b.live, b.delay, b.run, b.k) } } }.sortedBy { it.t }
        if (odj.size > 60) odj.clear(); odj[sid] = Hit(ms, l); return l }
    /** pierwsze odjazdy innych linii po dojeździe ([tAt] – minuta przyjazdu), do godziny później; kurs do zajezdni nie jest przesiadką */
    fun przesiadki(k: Jazda, j: Int, tAt: Double): List<Przesiadka> { val sid = k.ids[j]; val tu = k.st[j].name; val nowM = bo.clock.nowM(); val o = LinkedHashMap<String, Przesiadka>()
        odjazdy(sid).forEach { d -> if (d.r.n == k.r.n || BAZA.containsMatchIn(d.head) || d.t < tAt + dojscie(sid, d.sid) || d.t > tAt + 60) return@forEach
            o.getOrPut(d.r.n + "|" + d.head + "|" + d.pole + "|" + d.stop) { Przesiadka(d, d.stop.takeIf { it != tu }, maxOf(0, Math.round(d.t - nowM).toInt())) } }
        return o.values.take(24) }
    /** minuty na przejście: ten sam słupek pół minuty, inny – minuta i droga (ok. 70 m na minutę), inna nazwa – jeszcze minuta */
    private fun dojscie(a: String, b: String): Double { if (a == b) return .5; val x = ix.stops[a]; val y = ix.stops[b]; if (x == null || y == null) return 3.0; return 1 + distM(x.lat, x.lon, y.lat, y.lon) * 1.3 / 70 + (if (x.name == y.name) 0 else 1) }

    private val linie = ConcurrentHashMap<String, List<Pair<Route, IntArray>>>()
    /** linie do przesiadki pod nazwą przystanku: odjeżdżające od 5 minut przed do 45 minut po przyjeździe; przy stacjach także pociągi stacji obok */
    fun linie(k: Jazda, j: Int, tAt: Double): List<Route> { val sid = k.ids[j]; val seen = HashSet<String>()
        val l = linie.getOrPut(sid + "|" + bo.clock.today()) { spis(sid) }
        return l.filter { (r, t) -> r.n != k.r.n && t.any { it >= tAt - 5 && it <= tAt + 45 } && seen.add(r.n) }.map { it.first }.sortedWith(compareBy<Route> { when { it.t == "tram" -> 0; it.t == "rail" -> 1; it.n[0].isDigit() -> 3; else -> 2 } }.thenBy(Natural) { it.n }) }
    private fun spis(sid: String): List<Pair<Route, IntArray>> { val s = ix.stops[sid] ?: return emptyList(); val zas = if (STACJA.containsMatchIn(s.name) || city == "prg") 400 else 250; val obok = ix.stops.values.filter { Math.abs(it.lat - s.lat) < .004 && distM(it.lat, it.lon, s.lat, s.lon) <= zas }.mapTo(HashSet()) { it.name }
        val kand = (bo.routesAt(s.name) + obok.flatMap { bo.routesAt(it) }.filter { it.t == "rail" }).distinct()
        return kand.mapNotNull { r -> val l = runCatching { bo.src.line(r) }.getOrNull() ?: return@mapNotNull null; val o = ArrayList<Int>(); var blisko = false
            l.dirs.forEach { d -> val ks = d.stops.indices.filterTo(HashSet()) { i -> val x = bo.tt.stop(d, i); val m = distM(x.lat, x.lon, s.lat, s.lon); x.name == s.name && m < 400 || r.t == "rail" && x.name in obok && m <= zas }; if (ks.isEmpty()) return@forEach; blisko = true
                bo.days().forEach { (day, sh) -> val p = d.planOn(day); for (i in 0 until p.size) { val pr = d.prof[p.prof(i)]; val ps = d.pats[pr.pat]; if (BAZA.containsMatchIn(bo.tt.name(d, ps.last()))) continue; ps.forEachIndexed { q, x -> if (x in ks) o.add(p.t0(i) + sh + pr.off[q]) } } } }
            if (blisko) r to o.toIntArray() else null } }

    companion object { private val PRZEZ = Regex("^Kurs przez:\\s*(.+)$"); private val BAZA = Regex("(?<![A-Za-z0-9_])Baza\\s+(Hallera|Rudniki)(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE); private val STACJA = Regex("(?<![A-Za-z0-9_])(SKM|PKM|PKP|Dworzec|Dw\\.|Bahnhof|Hbf|nádraží)", RegexOption.IGNORE_CASE)
        private val STR = Regex("(\\p{L})str\\.(?=\\s|$)"); private val STR2 = Regex("(?<!\\p{L})Str\\.(?=\\s|$)"); private val PL = Regex("(?<!\\p{L})Pl\\.(?=\\s|$)")
        /** kierunek w nagłówku: bez skrótów, wielkimi literami */ fun naglowek(h: String) = PL.replace(STR2.replace(STR.replace(h, "$1straße"), "Straße"), "Platz").replace("ß", "ẞ").uppercase() }
}
