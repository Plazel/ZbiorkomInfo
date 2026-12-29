package io.github.plazel.zbiorkominfo.core

/** Połączone linie: jeden kierunek wspólnego odcinka – linie, które nim jeżdżą, wspólne przystanki po kolei i miejsca, w których trasy się rozjeżdżają. */
class WspolnyKierunek(val linie: List<Czlonek>, val przystanki: List<String>, val przerwy: List<Boolean>)
/** [at] – wiersz przystanku na trasie tej linii (na pętli ten sam przystanek jest dwa razy; liczy się przejazd prowadzący dalej wspólnym odcinkiem) */
class Czlonek(val li: Int, val di: Int, val at: Map<String, Int>?)
class Polaczone(val rs: List<Route>, val ls: List<Line>, val kierunki: List<WspolnyKierunek>)

/** Łączenie linii (buildCombo na stronie): wspólny odcinek dowolnych linii w obu kierunkach. */
class Laczenie(private val tt: Timetable, private val src: Source) {
    private val ix get() = tt.ix
    private class Trasa(val nazwy: List<String>, val o: Map<String, Int>, val w: Int, val glowna: Boolean)
    private class M(val li: Int, val di: Int, val pi: Int, val o: Map<String, Int>, val ov: Int, val adj: Int = 0)
    private class Zestaw(val all: List<M>, val chain: List<String>, var ocena: Int)

    fun jedna(r: Route): Polaczone { val l = src.line(r); return Polaczone(listOf(r), listOf(l), l.dirs.mapIndexed { di, d -> val n = d.pats[0].map { tt.name(d, it) }.distinct(); WspolnyKierunek(listOf(Czlonek(0, di, null)), n, n.map { false }) }) }

    fun polacz(linie: List<Route>): Polaczone {
        val rs = linie.sortedWith { a, b -> rodzaj(a).compareTo(rodzaj(b)).let { if (it != 0) it else Natural.compare(a.n, b.n) } }; val ls = rs.map { src.line(it) }; val ids = rs.map { it.id }.sorted()
        // dwie linie okrężne jeżdżące tą samą pętlą w przeciwne strony: każda jest jednym kierunkiem
        if (ids == PETLA) return Polaczone(rs, ls, ls.mapIndexed { li, l -> val d = l.dirs[0]; val pat = d.pats[0]; val nm = pat.map { tt.name(d, it) }; val n = if (nm.last() == nm[0]) nm.size - 1 else nm.size; val at = LinkedHashMap<String, Int>(); for (j in 0 until n) at.putIfAbsent(nm[j], pat[j]); WspolnyKierunek(listOf(Czlonek(li, 0, at)), nm.take(n), List(n) { false }) })
        // zjazdy i wyjazdy do zajezdni (kilka kursów dziennie) nie wyznaczają wspólnego odcinka
        val seq = ls.map { l -> l.dirs.map { d -> val w = IntArray(d.pats.size); d.plans.forEach { p -> for (i in 0 until p.size) w[d.prof[p.prof(i)].pat]++ }; if (w.all { it == 0 }) w.fill(1); val mx = w.max()
            d.pats.mapIndexed { pi, p -> val nm = p.map { tt.name(d, it) }; val o = HashMap<String, Int>(); nm.forEachIndexed { i, n -> o.putIfAbsent(n, i) }; Trasa(nm, o, w[pi], w[pi] >= mx * 0.2) } } }
        val zest = ArrayList<Zestaw>()
        ls.forEachIndexed { bli, bl -> bl.dirs.indices.forEach { bdi -> val s = seq[bli][bdi]; var bpi = 0; s.forEachIndexed { i, x -> if (x.w > s[bpi].w) bpi = i }; val b = s[bpi]; val bn = b.nazwy.distinct(); val base = M(bli, bdi, bpi, b.o, 1000000000); val cand = ArrayList<List<M>>()
            ls.indices.forEach { li -> if (li != bli) { val cs = ArrayList<M>()
                seq[li].forEachIndexed { di, ts -> ts.forEachIndexed { pi, t -> if (t.glowna) { var adj = 0; for (i in 1 until b.nazwy.size) { val x = t.o[b.nazwy[i - 1]]; val y = t.o[b.nazwy[i]]; if (x != null && y != null && y - x == 1) adj++ }
                    var ov = 0; var last = -1; bn.forEach { n -> val q = t.o[n]; if (q != null && q > last) { ov++; last = q } }; if (ov >= 2) cs.add(M(li, di, pi, t.o, ov, adj)) } } }
                if (cs.isNotEmpty()) cand.add(cs.sortedWith(compareBy({ -it.ov }, { -it.adj }, { it.pi })).take(3)) } }
            fun ciag(ms: List<M>): List<String> { val ch = ArrayList<String>(); bn.forEach { n -> if (ms.all { n in it.o }) { val l = ch.lastOrNull(); if (l == null || ms.all { it.o.getValue(n) > it.o.getValue(l) }) ch.add(n) } }; return ch }
            var all = listOf(base) + cand.map { it[0] }
            if (cand.fold(1L) { a, c -> a * c.size } <= 400) { var best = -1; var bestOv = 0
                fun rek(i: Int, acc: List<M>) { if (i == cand.size) { val ms = listOf(base) + acc; val l = ciag(ms).size; val ov = acc.sumOf { it.ov }; if (l > best || l == best && ov > bestOv) { best = l; all = ms; bestOv = ov }; return }; cand[i].forEach { rek(i + 1, acc + it) } }
                rek(0, emptyList()) }
            var chain = ciag(all); while (chain.size < 2 && all.size > 2) { all = all.sortedByDescending { it.ov }.dropLast(1); chain = ciag(all) }
            if (chain.size >= 2 && all.size >= 2) zest.add(Zestaw(all.sortedBy { it.li }, chain, all.size * 1000 + chain.size)) } }
        // grupa wyznaczona korytarzem (np. Szpital – Bank w Krynicy): najpierw układy biegnące całym korytarzem, najkrótszym odcinkiem
        val kor = korytarz(ids)
        fun utnij(ch: List<String>): List<String> { if (kor == null) return ch; val a = ch.indexOfFirst { it in kor.first }; val b = ch.indexOfFirst { it in kor.second }; return if (a < 0 || b < 0 || a == b) ch else ch.subList(minOf(a, b), maxOf(a, b) + 1) }
        if (kor != null) zest.forEach { z -> if (z.chain.any { it in kor.first } && z.chain.any { it in kor.second }) z.ocena = 1000000 + z.all.size * 1000 - utnij(z.chain).size }
        fun wTeSama(a: List<String>, b: List<String>): Boolean { val p = HashMap<String, Int>(); a.forEachIndexed { i, n -> p[n] = i }; val sh = b.filter { it in p }; var up = 0; var dn = 0; for (i in 1 until sh.size) if (p.getValue(sh[i]) > p.getValue(sh[i - 1])) up++ else dn++; return up > dn && up > 0 }
        val pick = ArrayList<Zestaw>(); zest.sortedByDescending { it.ocena }.forEach { c -> if (pick.size < 2 && pick.all { !wTeSama(it.chain, c.chain) && it.chain != c.chain }) pick.add(c) }
        return Polaczone(rs, ls, pick.map { c -> val wsp = utnij(c.chain); val pos = c.all.map { it.o to seq[it.li][it.di][it.pi].nazwy }
            // (drugi słupek tego samego przystanku pod rząd – nie przerwa)
            val przerwy = wsp.mapIndexed { i, n -> i > 0 && pos.any { (o, nm) -> val a = o.getValue(wsp[i - 1]); val b = o.getValue(n); b - a != 1 && !(b > a && nm.subList(a, b).all { it == wsp[i - 1] }) } }
            WspolnyKierunek(c.all.map { m -> val d = ls[m.li].dirs[m.di]; val pat = d.pats[m.pi]; val nm = seq[m.li][m.di][m.pi].nazwy; val p = IntArray(wsp.size); var last = -1
                wsp.forEachIndexed { i, n -> var q = -1; for (j in last + 1 until nm.size) if (nm[j] == n) { q = j; break }; if (q < 0) q = nm.indexOf(n); p[i] = q; if (q >= 0) last = q }
                for (i in wsp.size - 2 downTo 0) { if (p[i + 1] < 0) continue; var q = -1; for (j in 0 until p[i + 1]) if (nm[j] == wsp[i]) q = j; if (q >= 0) p[i] = q }
                Czlonek(m.li, m.di, wsp.indices.filter { p[it] >= 0 }.associate { wsp[it] to pat[p[it]] }) }, wsp, przerwy) })
    }

    private fun rodzaj(r: Route) = listOf("tram", "trol", "metro", "rail", "bus", "night").indexOf(r.t).let { if (it < 0) 4 else it }
    private fun korytarz(ids: List<String>): Pair<List<String>, List<String>>? { var w: Pair<List<String>, List<String>>? = null; KORYTARZE.forEach { (ob, n, k) -> if (n.size == ids.size) { val x = n.mapNotNull { q -> ix.routes.firstOrNull { it.n == q && areaOf(it) == ob }?.id }; if (x.size == n.size && x.sorted() == ids) w = k } }; return w }

    private companion object {
        val PETLA = listOf("ns23", "ns7"); const val K = "Krynica "
        val KORYTARZE = listOf(
            Triple("km", listOf("10", "11", "13", "14", "15", "16", "17", "6", "7", "8", "9"), listOf(K + "Kraszewskiego - Szpital") to listOf(K + "Zdrojowa - Bank")),
            Triple("km", listOf("6", "7", "8", "9"), listOf(K + "Dolna") to listOf(K + "Zdrojowa - Bank")),
            Triple("km", listOf("13", "14", "15"), listOf("Tylicz Rynek") to listOf(K + "Czarny Potok - Gondola", K + "Czarny Potok - Pętla", K + "Czarny Potok - Osiedle")),
            Triple("km", listOf("11", "16", "17"), listOf(K + "Zawodzie - Pętla") to listOf(K + "Zdrojowa - Bank")),
            Triple("km", listOf("11", "12", "16"), listOf(K + "Zawodzie - Pętla") to listOf(K + "Czarny Potok - Pętla", K + "Czarny Potok - Osiedle")),
            Triple("tri", listOf("8", "9"), listOf("Dworzec Główny") to listOf("Głęboka")), Triple("poz", listOf("12", "14", "15", "16"), listOf("Os. Sobieskiego") to listOf("Most Teatralny")))
    }
}
