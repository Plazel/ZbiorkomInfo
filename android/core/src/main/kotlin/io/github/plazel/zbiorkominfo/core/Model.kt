package io.github.plazel.zbiorkominfo.core

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.Reader
import java.util.concurrent.ConcurrentHashMap

/** Słupek albo stacja: nazwa, numer (peron), położenie, obszar. */
class Stop(val id: String, val name: String, val pole: String, val lat: Double, val lon: Double, val area: String, val rail: Boolean)

/** Linia z indeksu miasta. */
class Route(
    val id: String, val n: String, var t: String, val op: String, var f: Boolean, val cities: List<String>, val ends: List<String>,
    val sn: List<String>, val sv: List<String>, val rp: String?, val cat: String?, var k: String?, var kt: String?, val g: String?, var nt: Boolean, val op2: String?,
) {
    /** wszystkie przystanki linii: trasa podstawowa i przystanki tylko na wariantach */
    val allStops: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { LinkedHashSet<String>(sn).apply { addAll(sv) } }
    override fun toString() = "$id($n)"
}

class Week(val from: Day, val to: Day)

class Index(val generated: String, val weeks: List<Week>, val opEnd: Map<String, Day>, val dtEnd: Map<String, Day>, val stops: ConcurrentHashMap<String, Stop>, val routes: List<Route>, val cities: List<String>, val order: List<String> = stops.keys.toList()) {
    val byId: Map<String, Route> = routes.associateBy { it.id }

    /** ten sam słupek z numerem peronu, z którego odjeżdża dany pociąg */
    fun withPlatform(id: String, pl: String): String {
        val q = PF.replace(id, "") + "p" + pl
        if (!stops.containsKey(q)) { val s = stops[id] ?: return id; stops[q] = Stop(q, s.name, pl, s.lat, s.lon, s.area, s.rail) }
        return q
    }

    companion object { private val PF = Regex("p(\\d+[a-f]?)?$") }
}

/** Przebieg z minutami: przebieg, minuty od początku, miejsca bez wsiadania, perony tego kursu. */
class Prof(val pat: Int, val off: IntArray, val nb: IntArray?, val pf: Map<Int, String>?) {
    fun noBoard(j: Int) = nb != null && nb.contains(j)
}

/** Rozkład jednego dnia: kursy po 4 liczby – minuta początku, numer profilu, oznaczenie pojazdu, numer uwagi (−1 brak). */
class Plan(val a: IntArray) {
    val size get() = a.size / 4
    fun t0(i: Int) = a[i * 4]
    fun prof(i: Int) = a[i * 4 + 1]
    fun lf(i: Int) = a[i * 4 + 2]
    fun tn(i: Int) = a[i * 4 + 3]
    companion object { val EMPTY = Plan(IntArray(0)) }
}

class StopRow(val id: String, var variant: Boolean, val onRequest: Boolean, val depot: Boolean)

/** Przerwa w trasie: po którym wierszu, 'p' – przesiadka, inaczej komunikacja zastępcza, przystanki po obu stronach. */
class Break(val row: Int, val kind: String, val a: String, val b: String)

class Dir(
    val head: String, val from: String, val stops: List<StopRow>, val pats: List<IntArray>, val notes: List<String>, val nl: IntArray?, val tnotes: List<String>?,
    val prof: List<Prof>, val plans: List<Plan>, val dt: IntArray, val cz: IntArray?, val brk: Break?, val seg: Int?, val shape: DoubleArray?,
) {
    lateinit var line: Line
    /** numery rozkładów o tych samych kursach (0 – brak kursów); bez peronów i oznaczeń pojazdu */
    val planIds: IntArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val pm = HashMap<List<Any>, Int>()
        val pc = IntArray(prof.size) { i -> val p = prof[i]; pm.getOrPut(listOf(p.pat, p.off.asList(), p.nb?.asList() ?: emptyList<Int>())) { i } }
        val anyPf = prof.any { it.pf != null }
        val seen = HashMap<List<Int>, Int>()
        IntArray(plans.size) { i ->
            val p = plans[i]
            if (p.size == 0) 0 else {
                val rows = (0 until p.size).map { intArrayOf(p.t0(it), if (anyPf) pc[p.prof(it)] else p.prof(it), p.tn(it)) }
                    .sortedWith { x, y -> if (x[0] != y[0]) x[0].compareTo(y[0]) else if (x[1] != y[1]) x[1].compareTo(y[1]) else x[2].compareTo(y[2]) }
                val key = ArrayList<Int>(rows.size * 3); rows.forEach { r -> key.add(r[0]); key.add(r[1]); key.add(r[2]) }
                seen.getOrPut(key) { seen.size + 1 }
            }
        }
    }
    fun planOn(d: Day): Plan { val i = d - line.d0; if (i < 0 || i >= dt.size) return Plan.EMPTY; val p = dt[i]; return if (p < 0) Plan.EMPTY else plans[p] }
    fun idOn(d: Day): Int { val i = d - line.d0; if (i < 0 || i >= dt.size) return 0; val p = dt[i]; return if (p < 0) 0 else planIds[p] }
    internal var twCache: Any? = null
}

class Line(val id: String, val n: String, val t: String, val op: String, val d0: Day, val est: Set<Day>, val lt: List<String>, val schoolFree: Boolean, val dirs: List<Dir>) {
    init { dirs.forEach { it.line = this } }
    /** ostatni dzień danych (razem z przewidywanymi) */
    val last: Day get() = d0 + (dirs.firstOrNull()?.dt?.size ?: 1) - 1
    internal val memo = ConcurrentHashMap<String, Any>()
}

// ---- odczyt JSON (strumieniowo – pliki miast mają po kilka MB)

private inline fun JsonReader.obj(f: (String) -> Unit) { beginObject(); while (hasNext()) f(nextName()); endObject() }
private inline fun JsonReader.arr(f: () -> Unit) { beginArray(); while (hasNext()) f(); endArray() }
private fun JsonReader.strOrNull(): String? = if (peek() == JsonToken.NULL) { nextNull(); null } else if (peek() == JsonToken.BOOLEAN) nextBoolean().toString() else nextString()
private fun JsonReader.str(): String = strOrNull() ?: ""
private fun JsonReader.strs(): List<String> = ArrayList<String>().also { l -> arr { l.add(str()) } }
private fun JsonReader.int(): Int = when (peek()) { JsonToken.BOOLEAN -> if (nextBoolean()) 1 else 0; JsonToken.NULL -> { nextNull(); 0 }; else -> nextDouble().toInt() }
private fun JsonReader.flag(): Boolean = when (peek()) { JsonToken.BOOLEAN -> nextBoolean(); JsonToken.NULL -> { nextNull(); false }; JsonToken.NUMBER -> nextDouble() != 0.0; JsonToken.STRING -> nextString().isNotEmpty(); else -> { skipValue(); true } }
private fun JsonReader.dbl(): Double = if (peek() == JsonToken.NULL) { nextNull(); 0.0 } else nextDouble()

internal class IntBuf(n: Int = 32) {
    var a = IntArray(n); var s = 0
    fun add(v: Int) { if (s == a.size) a = a.copyOf(s * 2); a[s++] = v }
    fun out() = a.copyOf(s)
}
private fun JsonReader.ints(): IntArray { val b = IntBuf(); arr { b.add(int()) }; return b.out() }

object Reader_ {
    private val HIDDEN = setOf("pzPKS")

    fun index(r: Reader): Index {
        val j = JsonReader(r); var gen = ""; val weeks = ArrayList<Week>(); val opEnd = HashMap<String, Day>(); val dtEnd = HashMap<String, Day>()
        val stops = ConcurrentHashMap<String, Stop>(); val routes = ArrayList<Route>(); var cities: List<String> = emptyList(); val order = ArrayList<String>()
        j.obj { k ->
            when (k) {
                "generated" -> gen = j.str()
                "weeks" -> j.arr { var a = 0; var b = 0; j.obj { n -> when (n) { "from" -> a = dayOf(j.str()); "to" -> b = dayOf(j.str()); else -> j.skipValue() } }; weeks.add(Week(a, b)) }
                "opEnd" -> j.obj { n -> j.strOrNull()?.let { if (it.length == 8) opEnd[n] = dayOf(it) } }
                "dtEnd" -> j.obj { n -> j.strOrNull()?.let { if (it.length == 8) dtEnd[n] = dayOf(it) } }
                "cities" -> cities = j.strs()
                "stops" -> j.obj { id ->
                    var i = 0; var name = ""; var pole = ""; var la = 0.0; var lo = 0.0; var ar = ""; var rail = false
                    j.arr { when (i++) { 0 -> name = j.str(); 1 -> pole = j.str(); 2 -> la = j.dbl(); 3 -> lo = j.dbl(); 4 -> ar = j.str(); 5 -> rail = j.str() == "rail"; else -> j.skipValue() } }
                    stops[id] = Stop(id, name, pole, la, lo, ar, rail); order.add(id)
                }
                "routes" -> j.arr { route(j)?.let { routes.add(it) } }
                else -> j.skipValue()
            }
        }
        nightTrams(routes)
        // (kolejność jak na stronie: identyfikatory będące liczbami rosnąco, dopiero po nich pozostałe w kolejności pliku)
        val (li, po) = order.partition { x -> x.length in 1..9 && x.all { it in '0'..'9' } && (x == "0" || x[0] != '0') }
        return Index(gen, weeks, opEnd, dtEnd, stops, routes, cities, li.sortedBy { it.toInt() } + po)
    }

    private fun route(j: JsonReader): Route? {
        var id = ""; var n = ""; var t = "bus"; var op = ""; var f = false; var c = emptyList<String>(); var ends = emptyList<String>(); var sn = emptyList<String>(); var sv = emptyList<String>()
        var rp: String? = null; var cat: String? = null; var k: String? = null; var kt: String? = null; var g: String? = null; var nt = false; var op2: String? = null
        j.obj { x ->
            when (x) {
                "id" -> id = j.str(); "n" -> n = j.str(); "t" -> t = j.str(); "op" -> op = j.str(); "f" -> f = j.flag(); "c" -> c = j.strs(); "ends" -> ends = j.strs()
                "sn" -> sn = j.strs(); "sv" -> sv = j.strs(); "rp" -> rp = j.strOrNull(); "cat" -> cat = j.strOrNull(); "k" -> k = j.strOrNull(); "kt" -> kt = j.strOrNull()
                "g" -> g = j.strOrNull(); "nt" -> nt = j.flag(); "op2" -> op2 = j.strOrNull(); else -> j.skipValue()
            }
        }
        return if (id in HIDDEN) null else Route(id, n, t, op, f, c, ends, sn, sv, rp, cat, k, kt, g, nt, op2)
    }

    private val N7 = Regex("^7\\d\\d$"); private val N6 = Regex("^6\\d$"); private val N2 = Regex("^2\\d\\d$"); private val N20 = Regex("^20[1-3]$")

    /** te same poprawki rodzaju linii co na stronie (nightTrams): 7xx nigdy kolorowe, tramwaje nocne okrągłe i czarne */
    private fun nightTrams(rs: List<Route>) = rs.forEach { r ->
        if (N7.matches(r.n) && (r.op.startsWith("ZTM Gd") || r.op.startsWith("ZKM Gd"))) r.f = false
        if (r.op == "ZKM Gdynia" && r.t == "repl") r.t = "trol"
        val c = r.cities.joinToString(",")
        if (r.op == "ZTM Gdańsk" && r.n == "N0" || c == "krk" && N6.matches(r.n) && (r.t == "tram" || r.nt) || c == "poz" && N2.matches(r.n) && (r.nt || r.ends.isNotEmpty() && r.t == "night" && N20.matches(r.n))) {
            r.t = "night"; r.nt = true; r.f = false; r.k = null; r.kt = null
        }
    }

    /** plik linii: {identyfikator: linia} */
    fun one(r: Reader, id: String): Line = line(JsonReader(r), id)
    fun pack(r: Reader): Map<String, Line> { val j = JsonReader(r); val m = LinkedHashMap<String, Line>(); j.obj { id -> m[id] = line(j, id) }; return m }

    private val KURS_OD = Regex("rozpoczyna się na przystanku", RegexOption.IGNORE_CASE)
    private fun noteClean(t: String): String {
        if (!KURS_OD.containsMatchIn(t)) return t
        val r = t.split("; ").filter { !it.startsWith("kurs rozpoczyna się na przystanku ", ignoreCase = true) }.joinToString("; ")
        return if (r.isEmpty()) "" else r.substring(0, 1).uppercase() + r.substring(1)
    }

    private val F_KEY = Regex("^f\\d$")
    private fun line(j: JsonReader, id: String): Line {
        var n = ""; var t = ""; var op = ""; var d0: Day = 0; val est = HashSet<Day>(); var lt = emptyList<String>(); val dirs = ArrayList<Dir>(); var ff = false
        j.obj { k ->
            when (k) {
                "n" -> n = j.str(); "t" -> t = j.str(); "op" -> op = j.str(); "d0" -> d0 = dayOf(j.str()); "est" -> j.arr { est.add(dayOf(j.str())) }
                "lt" -> lt = j.strs().map(::noteClean); "dirs" -> j.arr { dirs.add(dir(j) { ff = true }) }; else -> j.skipValue()
            }
        }
        return Line(id, n, t, op, d0, est, lt, ff, dirs)
    }

    private fun dir(j: JsonReader, hasF: () -> Unit): Dir {
        var head = ""; var from = ""; val stops = ArrayList<StopRow>(); val pats = ArrayList<IntArray>(); var notes = emptyList<String>(); var nl: IntArray? = null; var tn: List<String>? = null
        val prof = ArrayList<Prof>(); val plans = ArrayList<Plan>(); var dt = IntArray(0); var cz: IntArray? = null; var brk: Break? = null; var seg: Int? = null; var shape: DoubleArray? = null
        j.obj { k ->
            when (k) {
                "head" -> head = j.str(); "from" -> from = j.str()
                "stops" -> j.arr { var i = 0; var id = ""; var v = false; var r = false; var dp = false; j.arr { when (i++) { 0 -> id = j.str(); 1 -> v = j.flag(); 2 -> r = j.flag(); 4 -> dp = j.flag(); else -> j.skipValue() } }; stops.add(StopRow(id, v, r, dp)) }
                "pats" -> j.arr { pats.add(j.ints()) }
                "notes" -> notes = j.strs().map(::noteClean)
                "nl" -> nl = if (j.peek() == JsonToken.NULL) { j.nextNull(); null } else j.ints()
                "tnotes" -> tn = if (j.peek() == JsonToken.NULL) { j.nextNull(); null } else j.strs()
                "prof" -> j.arr {
                    var i = 0; var p = 0; var off = IntArray(0); var nb: IntArray? = null; var pf: HashMap<Int, String>? = null
                    j.arr { when (i++) {
                        0 -> p = j.int(); 1 -> off = j.ints()
                        2 -> if (j.peek() == JsonToken.BEGIN_ARRAY) nb = j.ints().takeIf { it.isNotEmpty() } else j.skipValue()
                        3 -> if (j.peek() == JsonToken.BEGIN_OBJECT) { val m = HashMap<Int, String>(); j.obj { q -> m[q.toInt()] = j.str() }; pf = m } else j.skipValue()
                        else -> j.skipValue()
                    } }
                    prof.add(Prof(p, off, nb, pf))
                }
                "plans" -> j.arr { val b = IntBuf(256); j.arr { var i = 0; var lf = 0; var x = -1; j.arr { when (i++) { 0, 1 -> b.add(j.int()); 2 -> lf = j.int(); 3 -> x = j.int(); else -> j.skipValue() } }; b.add(lf); b.add(x) }; plans.add(if (b.s == 0) Plan.EMPTY else Plan(b.out())) }
                "dt" -> dt = j.ints()
                "tp" -> j.obj { q -> if (F_KEY.matches(q)) hasF(); j.skipValue() }
                "cz" -> cz = if (j.peek() == JsonToken.BEGIN_ARRAY) j.ints() else { j.skipValue(); null }
                "seg" -> seg = if (j.peek() == JsonToken.NUMBER) j.int() else { j.skipValue(); null }
                "brk" -> if (j.peek() == JsonToken.BEGIN_ARRAY) { var i = 0; var r = 0; val s = arrayOf("", "", ""); j.arr { if (i == 0) r = j.int() else if (i < 4) s[i - 1] = j.str() else j.skipValue(); i++ }; brk = Break(r, s[0], s[1], s[2]) } else j.skipValue()
                "shape" -> if (j.peek() == JsonToken.BEGIN_ARRAY) { val l = ArrayList<Double>(); j.arr { if (j.peek() == JsonToken.BEGIN_ARRAY) j.arr { l.add(j.dbl()) } else l.add(j.dbl()) }; shape = l.toDoubleArray() } else j.skipValue()
                else -> j.skipValue()
            }
        }
        return Dir(head, from, stops, pats, notes, nl, tn, prof, plans, dt, cz, brk, seg, shape)
    }
}

val SEP_AREAS = listOf("km", "byd", "ns", "poz", "krk", "waw", "wej", "ldz", "fl", "prg", "ber", "ham", "wro", "lub", "bts", "gzm", "ams", "haa", "osl", "brg", "brn", "ost", "ffo", "muc", "kol", "kie", "ffm")

/** plik danych, w którym jest miasto (Trójmiasto razem) */
fun areaOfCity(c: String) = if (c in SEP_AREAS) c else "tri"
fun areaOf(r: Route) = SEP_AREAS.firstOrNull { a -> r.cities.isNotEmpty() && r.cities.all { it == a } } ?: "tri"
fun inCity(r: Route, city: String) = if (city == "all") areaOf(r) == "tri" else city in r.cities
