package io.github.plazel.zbiorkominfo.core

import java.time.LocalDateTime

/** Kolumna tygodnia: rodzaj dnia (w, f, p, s, h; x – dzień szczególny), daty, koniec rozkładu zmieniającego się w środku tygodnia. */
class Column(val t: Char, val special: Boolean, val ids: List<Int>, val dates: MutableList<Day>) {
    var until: Day? = null
    var est = false
    var estFrom: Day? = null
    /** dni robocze spoza wybranego tygodnia (linia tylko na dni robocze, a w tygodniu zostały same wolne) */
    var fromNext = false
    val first: Day get() = dates[0]
    val key: String get() = "$t${first.ymd}"
    val note: String? get() = if (est) estText(estFrom) else until?.let(::untilText)
}

class Span(val a: Day, val b: Day, val mondays: List<Day>, val i: Int) { val monday: Day get() = mondays[i] }

private class Kind(val t: Char, val sp: Boolean)
private class Kinds(val a: Day, val b: Day, val r: Array<Kind>, val id: Array<List<Int>>) {
    fun kind(d: Day) = r[d - a]
    fun ids(d: Day): List<Int>? = if (d in a..b) id[d - a] else null
}

/** Rozkład tydzień po tygodniu – kolumny z konkretnych dat (te same reguły co wkSpan / dtKinds / wkCols na stronie). */
class Calendar(val ix: Index, val city: String, val now: () -> LocalDateTime) {
    val today: Day get() = dayOf(now().toLocalDate())

    fun plain(d: Day) = Holidays.plain(d, city)
    private fun spec(d: Day) = Holidays.special(d, city)

    fun span(ds: List<Dir>, week: Int): Span? {
        val w = ix.weeks; if (w.isEmpty()) return null
        var a = today; var b = w.last().to; if (a < w[0].from || a > b) a = w[0].from
        if (ds.isNotEmpty()) {
            val e = ds.minOf { it.line.last }; if (e < b) b = e
            if (a > b) a = ds.minOf { it.line.d0 }
            val est = { m: Day -> ds.any { d -> d.line.op != "MPK Nowy Sącz" && (0..6).any { (m + it) in d.line.est } } }
            val l = ArrayList<Day>(); var m = a.monday
            while (m <= b) { if (l.isEmpty() || !est(m)) l.add(m); m += 7 }
            if (l.last() + 6 < b) b = l.last() + 6
            return Span(a, b, l, minOf(week, l.size - 1))
        }
        val l = ArrayList<Day>(); var m = a.monday; while (m <= b) { l.add(m); m += 7 }
        return if (l.isEmpty()) null else Span(a, b, l, minOf(week, l.size - 1))
    }

    private fun empty(ids: List<Int>) = ids.all { it == 0 }

    private fun kindsOf(ds: List<Dir>): Kinds {
        val a0 = ds.maxOf { it.line.d0 }; val b = ds.minOf { it.line.last }; val td = today; val a = if (td > a0 && td <= b) td else a0
        val key = "kinds|$a|$city|" + ds.joinToString(",") { it.line.id + "/" + it.line.dirs.indexOf(it) }
        return ds[0].line.memo.getOrPut(key) { calcKinds(ds, a, b) } as Kinds
    }

    private fun calcKinds(ds: List<Dir>, a: Day, b: Day): Kinds {
        val n = maxOf(0, b - a + 1)
        val id = Array(n) { i -> ds.map { d -> d.idOn(a + i) } }
        fun ids(d: Day) = id[d - a]
        fun fw(d: Day) = ds.any { it.line.schoolFree } && Holidays.schoolOff(d)
        val reg = mapOf('w' to ArrayList<Day>(), 'f' to ArrayList(), 's' to ArrayList(), 'h' to ArrayList())
        for (x in a..b) if (!spec(x)) { val t = plain(x); reg.getValue(if (t == 'w' && fw(x)) 'f' else t).add(x) }
        // piątki inne w każdym tygodniu
        val nf = reg.getValue('w') + reg.getValue('f'); val fr = nf.filter { it.dow == 5 }
        val fri = fr.size > 1 && fr.all { x -> val p = nf.filter { y -> y != x && y.dow != 5 && Math.abs(y - x) <= 4 }; p.isNotEmpty() && p.all { ids(it) != ids(x) } }
        fun near(l: List<Day>, x: Day) = listOfNotNull(l.lastOrNull { it < x }, l.firstOrNull { it > x })
        val r = Array(n) { i ->
            val x = a + i; var t = plain(x); val wd = x.dow; var sp = false; if (t == 'w' && fw(x)) t = 'f'
            if (spec(x)) {
                if (near(reg.getValue(t), x).any { ids(it) == ids(x) } || near(reg.getValue(t), x).isEmpty()) sp = false
                else {
                    sp = true
                    // święto w dniu zmiany rozkładu – należy już do nowego
                    if (t == 'h' && x.mmdd == "0106") {
                        val w = near(reg.getValue('w'), x); val hn = reg.getValue('h').firstOrNull { it > x }
                        if (w.size == 2 && ids(w[0]) != ids(w[1]) && (hn == null || ds.any { hn in it.line.est })) sp = false
                    }
                }
            } else if (t == 'w' || t == 'f') {
                if (fri && wd == 5) return@Array Kind('p', false)
                val l = if (fri) reg.getValue(t).filter { it.dow != 5 } else reg.getValue(t); val k = l.indexOf(x)
                var p = k - 1; var q = k + 1
                while (p >= 0 && ids(l[p]) == ids(x)) p--
                while (q < l.size && ids(l[q]) == ids(x)) q++
                val oc = l.filter { ids(it) == ids(x) }
                if (oc.size > 1 && oc.last() - oc.first() >= 7) sp = false
                else if (p >= 0 && q >= l.size && q - p - 1 == 1 && oc.size == 1) sp = true
                else if (p >= 0 && q < l.size && q - p - 1 <= 3 && ids(l[p]) == ids(l[q])) sp = true
                else if (p >= 0 && q < l.size && q - p - 1 == 1 && oc.size == 1 && (l.count { ids(it) == ids(l[p]) } > 1 || l.count { ids(it) == ids(l[q]) } > 1)) sp = l.size > 6
            }
            Kind(t, sp)
        }
        return Kinds(a, b, r, id)
    }

    fun columns(ds: List<Dir>, week: Int): List<Column> {
        val p = span(ds, week) ?: return emptyList(); if (ds.isEmpty()) return emptyList()
        val q = kindsOf(ds); val m = p.monday
        val days = (0..6).map { m + it }.filter { it in p.a..p.b && it in q.a..q.b }
        val g = ArrayList<Column>(); val xs = ArrayList<Triple<Day, Char, List<Int>>>()
        days.forEach { x ->
            val k = q.kind(x); val id = q.ids(x)!!
            if (k.sp) { xs.add(Triple(x, k.t, id)); return@forEach }
            val c = g.firstOrNull { it.ids == id && it.t == k.t }
            if (c != null) c.dates.add(x) else g.add(Column(k.t, false, id, mutableListOf(x)))
        }
        xs.forEach { (x, t, id) ->
            val c = g.firstOrNull { it.ids == id && (it.special || it.t == t) }
            if (c != null) { c.dates.add(x); c.dates.sort() } else g.add(Column('x', true, id, mutableListOf(x)))
        }
        val own = HashMap<Day, Column>(); g.forEach { c -> c.dates.forEach { own[it] = c } }
        g.forEach { c ->
            if (c.t != 'w' && c.t != 'f') return@forEach
            val l = c.dates.last()
            val n = g.filter { it.t == c.t && it.first > l && !empty(it.ids) }.minByOrNull { it.first } ?: return@forEach
            // dotychczasowy plan jeszcze wraca – naprzemienne dni, nie zmiana rozkładu
            if ((n.first + 1..q.b).any { q.ids(it) == c.ids && q.kind(it).t == c.t }) return@forEach
            if (q.ids(n.first - 7) == n.ids && !spec(n.first - 7)) return@forEach
            var u = n.first - 1
            for (x in l + 1 until n.first) {
                val o = own[x]; if (o != null && o.special) { u = l; break }
                if (plain(x) == 'h') { val v = x - (if (x.dow == 0) 7 else x.dow); if (v >= p.a && ds.map { it.idOn(v) } != ds.map { it.idOn(x) }) { u = x - 1; break } }
            }
            c.until = u
        }
        val est = { x: Day -> ds.any { x in it.line.est } }
        g.forEach { c -> if (c.dates.all(est)) { c.est = true; c.estFrom = (ds[0].line.d0 until c.first).lastOrNull { !est(it) } } }
        next(ds, p, q, days)?.let { return it }
        val rank = "wfpxsh"
        return g.sortedWith(compareBy({ rank.indexOf(it.t) }, { it.first }))
    }

    /** linia tylko na dni robocze, a w tygodniu zostały same wolne: kolumna z najbliższego zwykłego dnia roboczego */
    private fun next(ds: List<Dir>, p: Span, q: Kinds, days: List<Day>): List<Column>? {
        if (days.isEmpty() || days.any { plain(it) == 'w' }) return null
        val on = { x: Day -> q.ids(x)?.let { !empty(it) } ?: false }
        var x: Day? = null
        for (y in q.a..q.b) {
            if (plain(y) != 'w') { if (on(y)) return null } else if (x == null && !q.kind(y).sp && y > days.last() && y <= p.b) x = y
        }
        val z = x ?: return null; if (!on(z)) return null
        val i = p.mondays.indexOf(z.monday); if (i < 0 || i == p.i) return null
        val g = columns(ds, i).filter { z in it.dates || it.t == 'p' && !empty(it.ids) }
        g.forEach { it.fromNext = true }
        return g.ifEmpty { null }
    }
}
