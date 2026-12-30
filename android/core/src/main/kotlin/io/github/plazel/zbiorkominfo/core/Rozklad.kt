package io.github.plazel.zbiorkominfo.core

/** Odjazd z przystanku w rozkładzie linii. */
class Dep(val t: Int, val pat: Int, val tn: Int, val j: Int, val pi: Int, val t0: Int, var tw: Int = -1, val lf: Int = 0, /** przyjazd pociągu kończącego bieg (stacja przesiadki S2), a nie odjazd */ val ar: Boolean = false, /** uwaga zamiast uwagi z danych */ var nt: String? = null, /** łączenie linii: numer linii w łączeniu */ var li: Int = -1)

/** Dwa słupki krańca: of – wiersz drugiego słupka → wiersz krańca, tw – wiersz krańca → wiersze drugich słupków. */
class Twin(val of: Map<Int, Int>, val tw: Map<Int, List<Int>>)

/** Odcinek najczęstszego przebiegu jadącego dalej przez kraniec. */
class TwBest(val p: IntArray, val o: IntArray, val j: Int)

class FanGroup(val from: String, val via: String, val pats: List<Int>, val n: Int) { val name: String get() = from + if (via.isEmpty()) "" else " (przez $via)" }

fun distM(la: Double, lo: Double, la2: Double, lo2: Double): Double {
    val x = (lo2 - lo) * Math.cos((la + la2) / 2 * Math.PI / 180) * 111320; val y = (la2 - la) * 110540
    return Math.sqrt(x * x + y * y)
}

// stacja przesiadki S2 (Timetable.chgAt): oznaczenia Dep.tw i opisy – przyjazd z tej strony, odjazd w tę stronę (na stronie CHG_TX)
private const val PRZ = -2
private const val ODJ = -3
private const val CHG_DIR = "Pociąg bezpośredni, bez przesiadki"
/** Opis linii w dwóch częściach pod rozkładem każdej stacji, według miasta, z którego jedzie pociąg (na stronie SPLIT_AT); numer linii pokazywany jako jej znak. */
private val SPLIT_AT = mapOf("kS2" to listOf("Gdańsk" to "z Gdańska do Gdyni", "Gdynia" to "z Gdyni do Gdańska").associate { (m, k) -> m to "Linia S2 kursuje na dwóch odcinkach: Gdańsk Główny – Gdańsk Osowa oraz Gdańsk Osowa – Gdynia Główna. Celem kontynuowania podróży $k konieczna jest zmiana składu na stacji Gdańsk Osowa." })

/** Trasy linii zbiorczej według przystanku początkowego; wejście: numer przebiegu, nazwy przystanków, liczba kursów. Jedna trasa – pusta lista. */
fun fanGroups(q: List<Triple<Int, List<String>, Int>>): List<FanGroup> {
    class G(val names: List<String>, val ks: ArrayList<IntArray>, var n: Int)
    val m = LinkedHashMap<String, G>()
    q.forEach { (i, l, c) ->
        val nm = ArrayList<String>(); l.forEach { z -> if (nm.lastOrNull() != z) nm.add(z) }
        val g = m.getOrPut(nm.joinToString("|")) { G(nm, ArrayList(), 0) }; g.ks.add(intArrayOf(i, c)); g.n += c
    }
    val gs = m.values.toList()
    val out = gs.map { g ->
        val same = gs.filter { it !== g && it.names[0] == g.names[0] }; var via = ""
        if (same.isNotEmpty()) {
            val mid = g.names.drop(1).dropLast(1); val own = mid.filter { n -> same.all { n !in it.names } }; val part = own.ifEmpty { mid.filter { n -> same.any { n !in it.names } } }
            if (part.isNotEmpty()) via = part[part.size / 2]
        }
        FanGroup(g.names[0], via, g.ks.sortedBy { -it[1] }.map { it[0] }, g.n)
    }.sortedWith { a, b -> Natural.compare(a.from, b.from).let { if (it != 0) it else Natural.compare(a.via, b.via) } }
    return if (out.size > 1) out else emptyList()
}

/** Obliczenia rozkładu linii – odpowiednik funkcji strony (departures, endTw, perMain, mainOff, fanOf…). */
class Timetable(val ix: Index, val cal: Calendar) {
    fun stop(d: Dir, i: Int): Stop = ix.stops[d.stops[i].id] ?: Stop(d.stops[i].id, "", "", 0.0, 0.0, "", false)
    fun name(d: Dir, i: Int) = stop(d, i).name

    /** słupek, z którego naprawdę odjeżdża ten kurs (peron pociągu) */
    fun stopOf(d: Dir, pi: Int, j: Int): String {
        val p = d.prof[pi]; val s = d.stops[d.pats[p.pat][j]].id; val f = p.pf?.get(j)
        return if (f != null) ix.withPlatform(s, f) else s
    }
    fun tripStops(d: Dir, pi: Int): List<String> = List(d.pats[d.prof[pi].pat].size) { stopOf(d, pi, it) }

    fun plan(d: Dir, c: Column) = d.planOn(c.first)

    fun departures(d: Dir, si: Int, plan: Plan): List<Dep> {
        val out = ArrayList<Dep>()
        for (i in 0 until plan.size) {
            val pi = plan.prof(i); val pr = d.prof[pi]; val ps = d.pats[pr.pat]
            for (j in 0 until ps.size - 1) if (ps[j] == si && !pr.noBoard(j)) out.add(Dep(plan.t0(i) + pr.off[j], pr.pat, plan.tn(i), j, pi, plan.t0(i), lf = plan.lf(i)))
        }
        return out.sortedBy { it.t }
    }

    /** przystanki obsługiwane w wybranym tygodniu */
    fun live(d: Dir, week: Int): Set<Int> {
        val z = HashSet<Int>()
        cal.columns(listOf(d), week).forEach { c -> val p = plan(d, c); for (i in 0 until p.size) d.pats[d.prof[p.prof(i)].pat].forEach { z.add(it) } }
        return z
    }

    fun twins(d: Dir): Twin {
        (d.twCache as? Twin)?.let { return it }
        val of = HashMap<Int, Int>(); val tw = LinkedHashMap<Int, MutableList<Int>>(); val v = Twin(of, tw)
        d.twCache = v
        if (d.seg != null || d.brk != null || d.pats.isEmpty() || d.pats[0].size < 2) return v
        val m = d.pats[0]; val e = listOf(m[0], m.last()); if (name(d, e[0]) == name(d, e[1])) return v
        val inr = HashSet<Int>(); d.pats.forEachIndexed { k, p -> if (k > 0) for (q in 1 until p.size - 1) if (d.stops[p[q]].variant) inr.add(p[q]) }
        e.forEach { x -> intArrayOf(-1, 1).forEach { g ->
            var i = x + g
            while (i in d.stops.indices && d.stops[i].variant && name(d, i) == name(d, x)) {
                val a = stop(d, i); val b = stop(d, x)
                if (i in inr && d.pats.none { it.contains(i) && it.contains(x) } && !(a.lat != 0.0 && b.lat != 0.0 && distM(a.lat, a.lon, b.lat, b.lon) > 500)) { of[i] = x; tw.getOrPut(x) { ArrayList() }.add(i) }
                i += g
            }
        } }
        return v
    }
    fun twLast(d: Dir, si: Int) = si == d.pats[0].last() && twins(d).tw.containsKey(si)

    /**
     * Stacja przesiadki w środku linii (S2, Gdańsk Osowa, d.cz): pociągi z jednej strony kończą tam bieg, a dalej jadą inne. W jej rozkładzie obok odjazdów (tw = ODJ) są więc
     * także przyjazdy kończących się tam pociągów (ar, tw = PRZ), na dwóch tłach; pociąg jadący przez stację dalej ma literę. To samo na stronie: chgAt, depsChg, CHG_TX.
     */
    private fun chgAt(d: Dir, si: Int): Map<Int, Pair<Int, String>>? {
        val q = d.cz?.let { d.pats.getOrNull(it[0]) } ?: return null; if (q.last() != si) return null
        return linkedMapOf(PRZ to (1 to "Przyjazd pociągu z: " + name(d, d.pats[0][0])), ODJ to (2 to "Odjazd pociągu w kierunku: " + name(d, d.pats[0].last())))
    }
    fun splitNote(d: Dir): String = SPLIT_AT[d.line.id]?.get(name(d, d.pats[0][0]).substringBefore(' ')) ?: ""
    private fun depsChg(d: Dir, si: Int, plan: Plan): List<Dep> {
        val out = ArrayList(departures(d, si, plan))
        out.forEach { x -> x.tw = ODJ; if (x.j > 0) { val n = note(d, x); x.nt = if (n.isEmpty()) CHG_DIR else n + "; " + CHG_DIR.replaceFirstChar { it.lowercaseChar() } } }
        for (i in 0 until plan.size) { val pi = plan.prof(i); val pr = d.prof[pi]; val ps = d.pats[pr.pat]; val j = ps.size - 1; if (ps[j] == si) out.add(Dep(plan.t0(i) + pr.off[j], pr.pat, plan.tn(i), j, pi, plan.t0(i), PRZ, plan.lf(i), true, "")) }
        return out.sortedWith(compareBy({ it.t }, { !it.ar }))
    }

    /** odjazdy z krańca ze wszystkich jego słupków (na stacji przesiadki S2 także przyjazdy – Dep.ar) */
    fun depsTw(d: Dir, si: Int, plan: Plan): List<Dep> {
        if (chgAt(d, si) != null) return depsChg(d, si, plan)
        val t = twins(d).tw[si] ?: return departures(d, si, plan)
        val one = twLast(d, si) && t.size == 1
        val out = ArrayList(departures(d, si, plan))
        t.forEach { i -> departures(d, i, plan).forEach { if (!one) it.tw = i; out.add(it) } }
        return out.sortedBy { it.t }
    }
    fun twText(d: Dir, i: Int, si: Int): String { val s = stop(d, i); return if (s.pole.isNotEmpty() && !(s.pole == stop(d, si).pole && !twLast(d, si))) "Odjazd z przystanku ${s.name} ${s.pole}" else "" }
    fun twAll(d: Dir, si: Int, deps: List<Dep>): String {
        val t = twins(d).tw[si]; if (t == null || deps.isEmpty()) return ""
        if (twLast(d, si) && t.size == 1) return twText(d, t[0], si)
        return if (deps[0].tw >= 0 && deps.all { it.tw == deps[0].tw }) twText(d, deps[0].tw, si) else ""
    }
    /** {wiersz słupka: (nr tła 1/2, tekst)} */
    fun twMarks(d: Dir, si: Int, deps: List<Dep>): Map<Int, Pair<Int, String>> {
        val ch = chgAt(d, si); if (ch != null) return if (deps.any { it.ar }) ch else emptyMap()
        val o = LinkedHashMap<Int, Pair<Int, String>>(); if (twAll(d, si, deps).isNotEmpty()) return o
        val tx = ArrayList<String>()
        deps.forEach { x -> if (x.tw < 0 || o.containsKey(x.tw)) return@forEach; val t = twText(d, x.tw, si); if (t.isEmpty()) return@forEach; var i = tx.indexOf(t); if (i < 0) { tx.add(t); i = tx.size - 1 }; o[x.tw] = (i % 2 + 1) to t }
        return o
    }
    fun twBest(d: Dir, si: Int, week: Int): TwBest? {
        val t = twins(d).tw[si] ?: return null; val c = LinkedHashMap<Int, Int>()
        cal.columns(listOf(d), week).forEach { col -> val p = plan(d, col); for (i in 0 until p.size) { val pi = p.prof(i); val ps = d.pats[d.prof[pi].pat]; val j = ps.indexOfFirst { it in t }; if (j >= 0 && j < ps.size - 1) c.merge(pi, 1, Int::plus) } }
        val k = best(c) ?: return null; val pr = d.prof[k]; val ps = d.pats[pr.pat]
        return TwBest(ps, pr.off, ps.indexOfFirst { it in t })
    }

    /** najczęstszy klucz; przy remisie najmniejszy numer (kolejność kluczy liczbowych obiektu w JS) */
    private fun best(c: Map<Int, Int>): Int? = c.entries.sortedWith(compareBy({ -it.value }, { it.key })).firstOrNull()?.key

    /** minuty przebiegu q z najczęstszego kursu, który nim jedzie */
    fun patOff(d: Dir, q: Int): IntArray? {
        val c = HashMap<Int, Int>(); d.plans.forEach { p -> for (i in 0 until p.size) if (d.prof[p.prof(i)].pat == q) c.merge(p.prof(i), 1, Int::plus) }
        return best(c)?.let { d.prof[it].off }
    }

    /** minuty trasy podstawowej od miejsca j0; linia z przesiadką w środku (S2) – złożone z obu części */
    fun mainOff(d: Dir, j0: Int): IntArray? {
        val cz = d.cz ?: return patOff(d, 0)
        val a = patOff(d, cz[0]); val b = patOff(d, cz[1]); if (a == null || b == null) return patOff(d, 0)
        val jc = a.size - 1; val c = d.pats[0][jc]; val n = java.util.TreeMap<Int, Int>()
        d.plans.forEach { p ->
            val x = ArrayList<Int>(); val y = ArrayList<Int>()
            for (i in 0 until p.size) { val pr = d.prof[p.prof(i)]; val ps = d.pats[pr.pat]; val k = ps.indexOf(c); if (k == ps.size - 1) x.add(p.t0(i) + pr.off[k]) else if (k == 0) y.add(p.t0(i)) }
            x.forEach { t -> val z = y.filter { it > t }.minOrNull(); if (z != null && z - t <= 60) n.merge(z - t, 1, Int::plus) }
        }
        val w = n.entries.sortedWith(compareBy({ -it.value }, { it.key })).firstOrNull()?.key ?: 0
        return a.copyOf(jc) + intArrayOf(a[jc] + if (j0 >= jc) w else 0) + b.drop(1).map { a[jc] + w + it }.toIntArray()
    }
    fun mainOffsets(d: Dir, si: Int): Map<Int, Int> {
        val o = HashMap<Int, Int>(); val p = mainOff(d, d.pats[0].indexOf(si)) ?: return o
        d.pats[0].forEachIndexed { j, k -> if (k !in o && j < p.size) o[k] = p[j] }
        return o
    }

    fun note(d: Dir, x: Dep): String {
        x.nt?.let { return it }
        if (d.tnotes != null && x.tn >= 0) return d.tnotes.getOrElse(x.tn) { "" }
        if (x.pat == 0) return d.notes.getOrElse(0) { "" }
        val nl = d.nl?.getOrNull(x.pat) ?: -1
        return if (nl >= 0 && x.j >= nl) "" else d.notes.getOrElse(x.pat) { "" }
    }

    /** numery peronów stacji w wybranym tygodniu („4 / 6”) */
    fun platforms(d: Dir, si: Int, week: Int): String {
        val s = stop(d, si); val p = java.util.TreeSet(Natural)
        if (d.prof.any { it.pf != null }) cal.span(listOf(d), week)?.let { w ->
            for (x in w.monday..w.monday + 6) if (x in w.a..w.b) { val pl = d.planOn(x); for (i in 0 until pl.size) d.pats[d.prof[pl.prof(i)].pat].forEachIndexed { j, r -> if (r == si) p.add(ix.stops[stopOf(d, pl.prof(i), j)]?.pole ?: "") } }
        }
        p.remove("")
        return if (p.isNotEmpty()) p.joinToString(" / ") else s.pole
    }

    /** numer słupka (albo słupków krańca) do pokazania na liście przystanków */
    fun poleText(d: Dir, si: Int, live: Set<Int>?, week: Int): String {
        val s = stop(d, si); if (s.rail) return platforms(d, si, week)
        val t = twins(d).tw[si] ?: return s.pole
        val p = java.util.TreeSet(Natural); p.add(s.pole); t.filter { live.isNullOrEmpty() || it in live }.forEach { p.add(stop(d, it).pole) }; p.remove("")
        return p.joinToString(" / ")
    }

    /** trasa podstawowa okresu: gdy w wybranym tygodniu dni robocze jadą w całości innym przebiegiem o tych samych krańcach */
    fun perMain(l: Line, week: Int): Line {
        val key = "pm|$week|${cal.today}|${cal.city}"
        return l.memo.getOrPut(key) { calcMain(l, week) } as Line
    }
    private fun calcMain(l: Line, week: Int): Line {
        var ch = false
        val dirs = l.dirs.map { d ->
            if (d.pats.size < 2 || d.seg != null || d.brk != null || d.cz != null) return@map null
            val cnt = IntArray(d.pats.size); var tot = 0; val cols = cal.columns(listOf(d), week)
            cols.forEach { c -> val p = plan(d, c); for (i in 0 until p.size) { cnt[d.prof[p.prof(i)].pat]++; tot++ } }
            var q = 0; cnt.forEachIndexed { i, c -> if (c > cnt[q]) q = i }
            if (q == 0 || tot == 0 || cnt[0] >= cnt[q]) return@map null
            val p0 = plan(d, cols[0]); if ((0 until p0.size).any { d.prof[p0.prof(it)].pat == 0 }) return@map null
            val m0 = d.pats[0]; val mq = d.pats[q]
            if (name(d, m0[0]) != name(d, mq[0]) || name(d, m0.last()) != name(d, mq.last())) return@map null
            val order = listOf(q) + d.pats.indices.filter { it != q }; val map = IntArray(order.size); order.forEachIndexed { n, o -> map[o] = n }
            val ms = HashSet<Int>(); mq.forEach { ms.add(it) }; m0.forEach { ms.add(it) }
            val notes = order.map { o ->
                if (o == q || o == 0) return@map ""
                val p = d.pats[o]
                if (name(d, p[0]) != name(d, mq[0]) || name(d, p.last()) != name(d, mq.last())) return@map d.notes.getOrElse(o) { "" }
                val ex = p.filter { i -> i !in ms && mq.none { name(d, it) == name(d, i) } }.map { name(d, it) }; if (ex.isEmpty()) return@map ""
                val inp = { n: String -> d.pats.withIndex().count { (k, pp) -> k != o && pp.any { name(d, it) == n } } }
                val hub = { n: String -> ix.routes.count { n in it.sn } }
                "Kurs przez: " + ex.sortedWith(compareBy({ inp(it) }, { -hub(it) }))[0]
            }
            ch = true
            Dir(d.head, d.from, d.stops.mapIndexed { i, s -> StopRow(s.id, i !in ms, s.onRequest, s.depot) }, order.map { d.pats[it] }, notes,
                d.nl?.let { nl -> order.map { if (it == 0) -1 else nl[it] }.toIntArray() }, d.tnotes, d.prof.map { Prof(map[it.pat], it.off, it.nb, it.pf) }, d.plans, d.dt, null, null, null, d.shape)
        }
        if (!ch) return l
        val nd = dirs.mapIndexed { i, d -> d ?: l.dirs[i].let { o -> Dir(o.head, o.from, o.stops, o.pats, o.notes, o.nl, o.tnotes, o.prof, o.plans, o.dt, o.cz, o.brk, o.seg, o.shape) } }
        val lt = ArrayList(l.lt); nd.forEach { d -> d.notes.forEach { if (it.isNotEmpty() && it !in lt) lt.add(it) } }
        return Line(l.id, l.n, l.t, l.op, l.d0, l.est, lt, l.schoolFree, nd)
    }

    // ---- linie zbiorcze (Gdynia 7xx): trasa osobno dla każdego przystanku początkowego
    companion object { val fan = Regex("^y7\\d\\d$") }
    fun fanOf(l: Line, week: Int): List<FanGroup>? {
        if (!fan.matches(l.id) || l.dirs.size != 1) return null
        val d = l.dirs[0]; val c = IntArray(d.pats.size)
        cal.columns(listOf(d), week).forEach { col -> val p = plan(d, col); for (i in 0 until p.size) c[d.prof[p.prof(i)].pat]++ }
        val any = c.any { it > 0 }
        return fanGroups(d.pats.indices.filter { !any || c[it] > 0 }.map { i -> Triple(i, d.pats[i].map { x -> name(d, x) }, c[i]) }).ifEmpty { null }
    }
    /** przebieg do pokazania przy przystanku si: z wybranej trasy, a gdy jej tam nie ma – najczęstszy */
    fun fanAt(l: Line, si: Int, week: Int, chosen: String?): Pair<FanGroup, Int>? {
        val gs = fanOf(l, week) ?: return null; val d = l.dirs[0]
        fun has(g: FanGroup) = g.pats.firstOrNull { d.pats[it].contains(si) }
        val g = gs.firstOrNull { it.name == chosen && has(it) != null }
            ?: gs.filter { has(it) != null }.sortedWith(compareBy({ g -> if (g.pats.any { d.pats[it][0] == si }) 0 else 1 }, { -it.n })).firstOrNull() ?: return null
        return g to has(g)!!
    }
}
