package io.github.plazel.zbiorkominfo.core

/** Takty: wspólne odjazdy wybranych linii (albo wszystkich z przystanku), odstępy między nimi i statystyka. */
object Takty {
    class Odjazd(val t: Int, val r: Route, val head: String, val pole: String = "")
    /** [odstep] – minuty od poprzedniego (null – pierwszy), [spelnia] – odstęp spełnia warunek, [wZakresie] – w godzinach statystyki */
    class Wiersz(val o: Odjazd, val odstep: Int?, val spelnia: Boolean, val wZakresie: Boolean)
    class Statystyka(val odjazdow: Int, val sredni: Double?, val oczekiwanie: Double?, val najdluzszy: Int?, val najdluzszyDo: Int, val najkrotszy: Int?, val spelnia: Int)
    enum class Warunek(val kod: String, val opis: String) { WIEKSZY("gt", "większy niż"), MNIEJSZY("lt", "mniejszy niż"), ROWNY("eq", "równy"); fun ok(g: Int, x: Int) = when (this) { WIEKSZY -> g > x; MNIEJSZY -> g < x; ROWNY -> g == x } }

    /** dni do wyboru: od dziś do końca danych wszystkich przewoźników miasta, najwyżej 31 */
    fun dni(ix: Index, city: String, dzis: Day): List<Day> { if (ix.weeks.isEmpty()) return emptyList(); var end = ix.weeks.last().to; ix.routes.filter { inCity(it, city) }.map { it.op }.distinct().forEach { op -> ix.dtEnd[op]?.let { if (it in dzis until end) end = it } }; return (0..30).map { dzis + it }.filter { it <= end && it >= ix.weeks[0].from } }

    /** odjazdy połączonych linii ze wspólnego przystanku; na pętli liczy się przejazd prowadzący dalej wspólnym odcinkiem */
    fun linie(tt: Timetable, p: Polaczone, kier: Int, stop: String, day: Day): List<Odjazd> = p.kierunki[kier].linie.flatMap { m -> val d = p.ls[m.li].dirs[m.di]; val r = p.rs[m.li]; val pref = m.at?.get(stop); val plan = d.planOn(day); val by = LinkedHashMap<Long, Pair<Int, Int>>(); val glowy = HashMap<Long, String>()
        d.stops.indices.forEach { si -> if (tt.name(d, si) == stop) for (i in 0 until plan.size) { val pi = plan.prof(i); val pr = d.prof[pi]; val ps = d.pats[pr.pat]; val j = (0 until ps.size - 1).firstOrNull { ps[it] == si && !pr.noBoard(it) } ?: continue
            val k = pi.toLong() shl 32 or plan.t0(i).toLong(); val o = by[k]; if (o == null || si == pref && o.second != pref) { by[k] = plan.t0(i) + pr.off[j] to si; glowy[k] = tt.name(d, ps.last()) } } }
        by.map { (k, v) -> Odjazd(v.first, r, glowy.getValue(k)) } }

    /** odjazdy wszystkich linii z wybranych słupków przystanku – jak na tablicach: dwa słupki pod rząd to jeden odjazd */
    fun przystanek(bo: Boards, st: StopSel, day: Day): List<Odjazd> = bo.day(st, day, 0).map { Odjazd(it.t.toInt(), it.r, it.head, it.pole) }

    fun licz(l: List<Odjazd>, w: Warunek, x: Int, od: Int?, doG: Int?): Pair<List<Wiersz>, Statystyka> {
        // dwie pozycje tej samej linii o tej samej minucie liczą się raz
        val s = l.sortedBy { it.t }; val all = s.filterIndexed { i, o -> !(i > 0 && s[i - 1].t == o.t && s[i - 1].r === o.r) }; fun wR(o: Odjazd) = (od == null || o.t >= od) && (doG == null || o.t <= doG)
        val gaps = ArrayList<IntArray>(); val out = all.mapIndexed { i, o -> val g = if (i > 0) o.t - all[i - 1].t else null; if (g != null && wR(o) && wR(all[i - 1])) gaps.add(intArrayOf(g, o.t)); Wiersz(o, g, g != null && w.ok(g, x), wR(o)) }
        val sum = gaps.sumOf { it[0] }; val sq = gaps.sumOf { it[0].toLong() * it[0] }; var mg = 0; var mt = 0; gaps.forEach { if (it[0] > mg) { mg = it[0]; mt = it[1] } }
        return out to if (gaps.isEmpty()) Statystyka(all.count(::wR), null, null, null, 0, null, 0) else Statystyka(all.count(::wR), sum.toDouble() / gaps.size, if (sum > 0) sq / (2.0 * sum) else 0.0, mg, mt, gaps.minOf { it[0] }, gaps.count { w.ok(it[0], x) })
    }
    /** „7,5” – najwyżej jedno miejsce po przecinku */
    fun liczba(v: Double): String { val r = Math.round(v * 10); return if (r % 10 == 0L) "${r / 10}" else "${r / 10},${r % 10}" }
}
