package io.github.plazel.zbiorkominfo.core

/** Godzina odjazdu w tabeli: minuta, litera uwagi, tło drugiego słupka krańca albo przyjazdu i odjazdu na stacji przesiadki (1/2), kurs. */
class Cell(val min: Int, val letter: String, val tw: Int, val dep: Dep) { var next = false }
class HourRow(val h: Int, val cells: List<Cell>, val about: String? = null) { /** godzina bez kursów w środku dnia */ var gap = false }
class DayColumn(val col: Column, val title: String, val dates: String, val xnote: String?, val rows: List<HourRow>, val empty: String?, val today: Boolean) {
    val t: Char get() = col.t
}
class NoteRow(val key: String, val text: String)
class NoRun(val text: String, val next: Day?)
class TripMark(val pi: Int, val t0: Int, /** numer linii w łączeniu */ val li: Int = -1)

/** Wiersz trasy przy rozkładzie przystanku. */
class RouteRow(val si: Int, val name: String, val pole: String, val rail: Boolean, val mins: String, val current: Boolean, val end: Boolean, val variant: Boolean, val onRequest: Boolean, val enabled: Boolean)

class StopTimetable(
    val line: Line, val di: Int, val si: Int, val head: String, val stop: Stop, val route: List<RouteRow>, val columns: List<DayColumn>, val notes: List<NoteRow>, val twNotes: List<Pair<Int, String>>,
    val plainNotes: List<String>, val noRun: NoRun?, val span: Span?, val fan: List<FanGroup>?, val fanSel: FanGroup?,
)

/** Wspólny przystanek łączenia; [przerwa] – przed nim trasy się rozjeżdżają i łączą ponownie. */
class WspolnyWiersz(val nazwa: String, val min: String, val zadanie: Boolean, val przerwa: Boolean)
class WspolnyRozklad(val p: Polaczone, val ki: Int, val i: Int, val nazwa: String, val cel: String, val trasa: List<WspolnyWiersz>, val dni: List<DayColumn>, val uwagi: List<NoteRow>, val zadanie: Boolean, val brak: NoRun?, val span: Span?)

/** Wiersz listy przystanków na stronie linii. */
class LineRow(val si: Int, val name: String, val pole: String, val rail: Boolean, val end: Boolean, val variant: Boolean, val onRequest: Boolean, val enabled: Boolean, val breakAfter: String?)
class LineDir(val di: Int, val head: String, val rows: List<LineRow>)
class LineView(val line: Line, val from: String, val to: String, val dirs: List<LineDir>, val fan: List<FanGroup>?, val span: Span?)

class Views(val tt: Timetable) {
    private val cal get() = tt.cal
    private val ix get() = tt.ix

    private fun brkText(b: Break) = if (b.kind == "p") "Przesiadka na przystanku ${b.a}" else "Komunikacja zastępcza: ${b.a} – ${b.b}"

    fun line(l0: Line, week: Int, hideVar: Boolean = false, hideDepot: Boolean = false): LineView {
        val l = tt.perMain(l0, week); val d0 = l.dirs[0]
        val p0 = if (d0.brk != null && d0.seg != null && d0.pats[d0.seg][0] < d0.pats[0][0]) d0.pats[d0.seg] else d0.pats[0]
        val fan = tt.fanOf(l, week)
        val dirs = if (fan != null) emptyList() else l.dirs.mapIndexed { di, d ->
            val m = d.pats[0]; val ends = hashSetOf(m[0], m.last()); d.seg?.let { ends.add(d.pats[it][0]); ends.add(d.pats[it].last()) }
            val mainNm = d.stops.indices.filter { !d.stops[it].variant }.map { tt.name(d, it) }.toHashSet()
            val endNm = ends.map { tt.name(d, it) }.toHashSet(); val thru = HashSet<Int>(); val tw = tt.twins(d)
            d.pats.forEachIndexed { k, p ->
                if (k > 0) for (q in 1 until p.size - 1) if (d.stops[p[q]].variant && tt.name(d, p[q]) in endNm) thru.add(p[q])
                for (j in 1 until p.size) if (tt.name(d, p[j]) == tt.name(d, p[j - 1])) { thru.add(p[j]); thru.add(p[j - 1]) }
            }
            val live = tt.live(d, week); val rows = ArrayList<LineRow>()
            d.stops.forEachIndexed { si, s ->
                if (tw.of.containsKey(si) || hideDepot && s.depot || hideVar && s.variant || s.variant && live.isNotEmpty() && si !in live || s.variant && tt.name(d, si) in mainNm && si !in thru) return@forEachIndexed
                val st = tt.stop(d, si)
                val on = !(si == m.last() && tw.tw[si].orEmpty().none { live.isEmpty() || it in live })
                rows.add(LineRow(si, st.name, tt.poleText(d, si, live, week), st.rail, si in ends && !s.variant, s.variant, s.onRequest, on, if (d.brk?.row == si) brkText(d.brk) else null))
            }
            LineDir(di, d.head, rows)
        }
        return LineView(l, if (fan != null) "" else tt.name(d0, p0[0]), d0.head, dirs, fan, cal.span(l.dirs, week))
    }

    private val letters = "abcdefghijklmnoprstuwxyz"

    private val DAYNAMES = mapOf('w' to "Dni robocze", 'f' to "Dni robocze wolne od szkoły", 'p' to "Piątki", 's' to "Soboty", 'h' to "Niedziele i święta")
    /** rodzaje dni wybranego tygodnia, w które linia jeździ */
    fun dni(l: Line, week: Int): List<Column> { val c = cal.columns(l.dirs, week); return c.filter { x -> l.dirs.any { it.planOn(x.first).size > 0 } } }
    fun nazwaDnia(c: Column) = dayTitle(c, false, false)
    private fun dayTitle(c: Column, shared: Boolean, noHol: Boolean) = when {
        c.special -> if (c.dates.size > 1) dmList(c.dates) else dayNameDm(c.first)
        c.t == 's' && shared -> if (noHol) "Soboty i niedziele" else "Soboty, niedziele i święta"
        else -> DAYNAMES.getValue(c.t)
    }

    /** Godziny wspólne dla wszystkich kolumn – od pierwszej do ostatniej, bez przerw. */
    private class Hours(val hs: List<Int>, val real: Set<Int>)
    private fun hourUnion(all: List<List<Dep>>): Hours {
        val s = java.util.TreeSet<Int>(); all.forEach { l -> l.forEach { s.add(it.t / 60) } }
        return Hours(if (s.isEmpty()) emptyList() else (s.first()..s.last()).toList(), s)
    }

    private fun emptyMsg(c: Column, ops: List<String>, running: Boolean): String {
        val nr = if (running) "Brak odjazdów w tym kierunku" else "Linia nie kursuje"
        if (c.dates.size > 1) return "$nr w te dni."
        if (ops.isNotEmpty() && ops.all { o -> ix.opEnd[o]?.let { c.first > it } == true }) return "Rozkład ${dayLabel(c.first)} nie został jeszcze opublikowany."
        return "$nr ${dayLabel(c.first)}."
    }

    /** „Linia nie kursuje w dniach …” z datą najbliższego kursu */
    fun noRun(l: Line, d: Dir, si: Int, week: Int): NoRun? = brakKursow(l.dirs, week, cal.columns(l.dirs, week).any { !it.fromNext && tt.plan(d, it).size > 0 }, "Linia nie kursuje") { tt.depsTw(d, si, d.planOn(it)).isNotEmpty() }
    private fun brakKursow(ds: List<Dir>, week: Int, act: Boolean, kto: String, jezdzi: (Day) -> Boolean): NoRun? {
        val p = cal.span(ds, week) ?: return null; val from = maxOf(p.monday, p.a); val end = ix.weeks.last().to
        val nx = (from..end).firstOrNull { x -> x > p.monday + 6 && x <= p.b && jezdzi(x) }; val to = minOf(p.monday + 6, p.b)
        return NoRun(if (act) "Brak odjazdów w tym kierunku w te dni." else if (from == to) "$kto w dniu ${from.dmy}." else "$kto w dniach ${from.dm} – ${to.dmy}.", nx)
    }

    /** metro w Warszawie: kursy co określony czas (poza pierwszą i ostatnią godziną) */
    private fun freqHours(r: Route?, deps: List<Dep>): Map<Int, String> {
        if (r == null || r.cat != "metro" || "waw" !in r.cities || deps.size < 3) return emptyMap()
        val by = java.util.TreeMap<Int, ArrayList<Int>>(); deps.forEachIndexed { i, x -> by.getOrPut(x.t / 60) { ArrayList() }.add(i) }
        val out = HashMap<Int, String>(); val hs = by.keys.toList()
        for (h in hs.drop(1).dropLast(1)) {
            val g = by.getValue(h).filter { it > 0 }.map { deps[it].t - deps[it - 1].t }.sorted(); if (g.isEmpty()) continue
            out[h] = g[g.size / 2].toString()
        }
        return out
    }

    fun stop(l0: Line, di: Int, si0: Int, week: Int, route: Route?, hideVar: Boolean = false, hideDepot: Boolean = false, fanSel: String? = null): StopTimetable {
        val l = tt.perMain(l0, week); val d = l.dirs[di]; val tw = tt.twins(d); val si = tw.of[si0] ?: si0
        val best = if (tt.twLast(d, si)) tt.twBest(d, si, week) else null; val head = if (best != null) tt.name(d, best.p.last()) else d.head
        val live = tt.live(d, week); val fan = tt.fanOf(l, week); val fa = tt.fanAt(l, si, week, fanSel)

        // ---- trasa
        val off: Map<Int, Int> = if (best != null) HashMap<Int, Int>().apply { best.p.forEachIndexed { j, i -> if (j >= best.j) put(if (j == best.j) si else i, best.o[j]) } } else tt.mainOffsets(d, si)
        val rows = ArrayList<RouteRow>(); val m = d.pats[0]; val ends = setOf(m[0], m.last())
        fun row(i: Int, mins: String, end: Boolean, last: Boolean, fr: Boolean) {
            val s = d.stops[i]; val st = tt.stop(d, i); val me = i == si || tw.of[i] == si
            val dead = fr && last || i == m.last() && i != si && tw.tw[i].orEmpty().none { live.isEmpty() || it in live }
            rows.add(RouteRow(i, st.name, tt.poleText(d, i, live, week), st.rail, mins, me, end, s.variant && !fr, s.onRequest, !dead))
        }
        if (fa != null) {
            val p = d.pats[fa.second]; val o = tt.patOff(d, fa.second); val j0 = p.indexOf(si)
            p.forEachIndexed { j, i -> row(i, if (o != null && j >= j0) (o[j] - o[j0]).toString() else "", j == 0 || j == p.size - 1, j == p.size - 1, true) }
        } else {
            val o0 = off[si]
            d.stops.forEachIndexed { i, s ->
                if (tw.of.containsKey(i) || hideDepot && s.depot && i != si || s.variant && i != si && hideVar || s.variant && i != si && live.isNotEmpty() && i !in live) return@forEachIndexed
                val o = off[i]; val mins = if (o == null) "" else if (o0 == null) o.toString() else if (o >= o0 && (i >= si || o > o0)) (o - o0).toString() else ""
                row(i, mins, i in ends, false, false)
            }
        }

        // ---- tabela godzin
        val cols0 = cal.columns(listOf(d), week)
        val allD = cols0.flatMap { tt.depsTw(d, si, tt.plan(d, it)) }
        val t0 = if (allD.isNotEmpty()) tt.note(d, allD[0]) else ""
        val quiet = if (t0.isNotEmpty() && allD.all { tt.note(d, it) == t0 }) t0 else null
        val dl = l.lt.filter { t -> t.isNotEmpty() && t != quiet && allD.any { tt.note(d, it) == t } }
        val tm = tt.twMarks(d, si, allD); val noteKey = LinkedHashMap<String, String>()
        fun letter(x: Dep): String {
            val t = tt.note(d, x); if (t.isEmpty() || t == quiet) return ""
            return noteKey.getOrPut(t) { val i = dl.indexOf(t); (letters.getOrNull(if (i >= 0) i else dl.size + noteKey.keys.count { it !in dl }) ?: '*').toString() }
        }
        val fq = { x: List<Dep> -> freqHours(route, x) }
        val daycols = tabela(listOf(d), cols0, { tt.depsTw(d, si, tt.plan(d, it)) }, { Triple(it.t, tt.note(d, it), it.tw) }, ::letter, { tm[it.tw]?.first ?: 0 }, fq) { c -> emptyMsg(c, listOfNotNull(route?.op ?: l.op), l.dirs.any { tt.plan(it, c).size > 0 }) }
        val none = daycols.isNotEmpty() && daycols.all { it.empty != null } && daycols.none { "opublikowany" in it.empty!! }
        val nr = if (none || daycols.any { it.col.fromNext }) noRun(l, d, si, week) else null
        val used = noteKey.entries.sortedBy { it.value }.map { NoteRow(it.value, it.key) }
        val twn = LinkedHashMap<String, Int>(); tm.values.forEach { (n, t) -> twn[t] = n }
        val plain = listOf(tt.twAll(d, si, allD), tt.splitNote(d)).filter { it.isNotEmpty() }
        return StopTimetable(l, di, si, head, tt.stop(d, si), rows, if (none) emptyList() else daycols, used, twn.map { it.value to it.key }, plain, nr, cal.span(listOf(l).flatMap { it.dirs }, week), fan, fa?.first?.let { x -> fan?.firstOrNull { it.name == x.name } })
    }

    /** Kolumny dni z wierszami godzin: soboty takie jak niedziele razem, dni bez kursów pominięte, litery uwag po kolei. */
    private fun tabela(ds: List<Dir>, cols0: List<Column>, odj: (Column) -> List<Dep>, znak: (Dep) -> Any, letter: (Dep) -> String, tlo: (Dep) -> Int, czest: (List<Dep>) -> Map<Int, String>, pusto: (Column) -> String): List<DayColumn> {
        val cols = ArrayList(cols0); val deps = HashMap<Column, List<Dep>>(); cols.forEach { deps[it] = odj(it) }
        fun sig(a: List<Dep>) = a.map(znak)
        var shared = false; var noHol = false
        val ss = cols.filter { it.t == 's' }; val hh = cols.filter { it.t == 'h' }
        if (ss.size == 1 && hh.size == 1 && deps.getValue(ss[0]).isNotEmpty() && sig(deps.getValue(ss[0])) == sig(deps.getValue(hh[0]))) {
            val a = ss[0]; val b = hh[0]; val n = Column(a.t, a.special, a.ids, (a.dates + b.dates).sorted().toMutableList()).also { it.until = a.until; it.est = a.est; it.estFrom = a.estFrom; it.fromNext = a.fromNext }
            deps[n] = deps.getValue(a); cols[cols.indexOf(a)] = n; cols.remove(b); shared = true
            val hol = (0 until 45).map { cal.today + it }.takeWhile { it <= ix.weeks.last().to }.filter { Holidays.isHoliday(it, cal.city) }
            noHol = hol.isNotEmpty() && hol.all { x -> ds.all { d -> d.planOn(x).size == 0 && specialDay(d, x) } }
        }
        if (cols.any { deps.getValue(it).isNotEmpty() }) cols.removeAll { deps.getValue(it).isEmpty() && !it.special }
        val hu = hourUnion(cols.map { deps.getValue(it) }); val all = hu.real.map { it % 24 }.toSet().size == 24; val today = cal.today; val nowMin = cal.now().minuteOfDay(); var marked = false
        return cols.map { c ->
            val x = deps.getValue(c); val isToday = today in c.dates
            val dt = if (c.special || c.until == null && cols.none { it !== c && it.t == c.t && deps.getValue(it).isNotEmpty() }) "" else dmList(c.dates)
            val title = dayTitle(c, shared, noHol)
            if (x.isEmpty()) return@map DayColumn(c, title, dt, null, emptyList(), pusto(c), isToday)
            val fq0 = czest(x); val fq = if (all) fq0.mapKeys { it.key % 24 } else fq0
            val by = x.groupBy { if (all) it.t / 60 % 24 else it.t / 60 }.mapValues { (_, v) -> if (all) v.sortedBy { it.t % 60 } else v }
            val lo = by.keys.min(); val hi = by.keys.max(); val nx = if (isToday) x.firstOrNull { it.t >= nowMin && !it.ar } else null
            val hr = (if (all) (0..23).toList() else hu.hs).map { h -> HourRow(h, by[h].orEmpty().map { e -> Cell(e.t % 60, letter(e), tlo(e), e).also { if (e === nx && !marked) { it.next = true; marked = true } } }, fq[h]?.let { "co ok. $it min" }).also { it.gap = h in lo..hi && h !in by } }
            DayColumn(c, title, dt, if (c.special) (if (c.dates.size > 1) "W te dni" else "W ten dzień") + " dla linii obowiązuje specjalny rozkład jazdy" else null, hr, null, isToday)
        }
    }

    // ---- łączenie linii (renderComboStop na stronie)
    fun naZadanie(p: Polaczone, k: WspolnyKierunek, n: String) = k.linie.any { m -> val d = p.ls[m.li].dirs[m.di]; d.stops.indices.any { d.stops[it].onRequest && tt.name(d, it) == n } }
    /** odjazdy jednej linii łączenia: każdy kurs raz; na pętli liczy się przejazd prowadzący dalej wspólnym odcinkiem */
    private fun odjazdy(d: Dir, m: Czlonek, n: String, plan: Plan): List<Dep> { val by = LinkedHashMap<Long, Pair<Dep, Int>>(); val pref = m.at?.get(n)
        d.stops.indices.forEach { si -> if (tt.name(d, si) == n) tt.departures(d, si, plan).forEach { x -> val k = x.pi.toLong() shl 32 or x.t0.toLong(); val o = by[k]; if (o == null || si == pref && o.second != pref) by[k] = x to si } }
        return by.values.map { it.first.also { x -> x.li = m.li } }.sortedBy { it.t } }

    fun wspolny(p: Polaczone, ki: Int, i: Int, week: Int): WspolnyRozklad {
        val k = p.kierunki[ki]; val n = k.przystanki[i]; val ds = p.ls.flatMap { it.dirs }
        // minuty wzdłuż trasy podstawowej pierwszej linii
        val m0 = k.linie[0]; val d0 = p.ls[m0.li].dirs[m0.di]; val off = tt.mainOffsets(d0, d0.stops.indices.firstOrNull { tt.name(d0, it) == n } ?: -1); val by = HashMap<String, Int>(); d0.stops.indices.forEach { s -> off[s]?.let { by.putIfAbsent(tt.name(d0, s), it) } }; val o0 = by[n]
        val trasa = k.przystanki.mapIndexed { j, x -> val o = by[x]; WspolnyWiersz(x, if (j >= i && o != null && o0 != null && o >= o0) "${o - o0}" else "", naZadanie(p, k, x), k.przerwy[j]) }
        val klucze = LinkedHashMap<String, String>(); fun kto(x: Dep) = k.linie.first { it.li == x.li }.let { p.ls[it.li].dirs[it.di] }
        fun litera(x: Dep): String { val u = tt.note(kto(x), x); if (u.isEmpty()) return ""; return klucze.getOrPut(p.rs[x.li].n + ": " + u) { (letters.getOrNull(klucze.size) ?: '*').toString() } }
        val odj = { x: Day -> k.linie.flatMap { m -> val d = p.ls[m.li].dirs[m.di]; odjazdy(d, m, n, d.planOn(x)) }.sortedBy { it.t } }
        val dni = tabela(ds, cal.columns(ds, week), { odj(it.first) }, { Triple(it.t, p.rs[it.li].n, tt.note(kto(it), it)) }, ::litera, { 0 }, { emptyMap() }) { c -> emptyMsg(c, p.rs.map { it.op }, false).replace("Linia nie kursuje", "Linie nie kursują") }
        // komunikat tylko, gdy każda z połączonych linii jeździ wyłącznie w dni robocze
        val brak = if (dni.any { it.col.fromNext } && p.ls.all { l -> cal.columns(l.dirs, week).any { it.fromNext } }) brakKursow(ds, week, false, "Linie nie kursują") { odj(it).isNotEmpty() } else null
        return WspolnyRozklad(p, ki, i, n, k.przystanki.last(), trasa, dni, klucze.map { NoteRow(it.value, it.key) }, naZadanie(p, k, n), brak, cal.span(ds, week))
    }

    /** dzień, w którym linia ma w danych rozkład inny niż zwykły dla tego rodzaju dnia */
    private fun specialDay(d: Dir, x: Day): Boolean = x in d.line.d0..d.line.last && d.idOn(x) == 0
}
