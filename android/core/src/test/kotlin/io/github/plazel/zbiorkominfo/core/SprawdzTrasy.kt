package io.github.plazel.zbiorkominfo.core

import java.io.File

/** Przebiegi kursów na mapie: ile odcinków między przystankami aplikacja rysuje prosto, choć linia ma tam przebieg po ulicach, i czy droga jest rozsądna: ./uruchom.sh SprawdzTrasy [obszary] [v] */
fun main(a: Array<String>) { val dane = Dane(File("../data")); val ob = a.getOrNull(0)?.takeIf { it != "-" }?.split(',') ?: File("../data/ix").list()!!.map { it.removeSuffix(".json") }.sorted()
    ob.forEach { o -> val ix = dane.index(o); val md = MapData.read(File("../data/" + MapData.path(o)).readBytes()); var n = 0; var stare = 0; var prosto = 0; var odc = 0; var pr = 0; var dal = 0; var krete = 0; val kt = ArrayList<String>(); val t0 = System.nanoTime()
        ix.routes.forEach { r -> val l = runCatching { dane.line(r) }.getOrNull() ?: return@forEach; val ml = md.lines[r.id]
            l.dirs.forEachIndexed { di, d -> d.pats.forEach { ps -> if (ps.size > 2) { n++; val s0 = Course.make(d, di, ps, ix, null); if (s0.lat.size <= ps.size) stare++; val c = Course.make(d, di, ps, ix, ml); if (c.lat.size <= ps.size) prosto++
                val s = c.stops; if (s == null) { pr += ps.size - 1; odc += ps.size - 1; return@forEach }
                for (j in 1 until ps.size) { odc++; val A = ix.stops.getValue(d.stops[ps[j - 1]].id); val B = ix.stops.getValue(d.stops[ps[j]].id); val w = distM(A.lat, A.lon, B.lat, B.lon); val x = c.atS(s[j]); if (distM(x[0], x[1], B.lat, B.lon) > 100) { dal++; if (a.size > 1) println("   daleko ${r.n} ${A.name} – ${B.name}") }
                    if (w > 400 && c.between(s[j - 1] + 1, s[j] - 1).isEmpty()) { pr++; if (kt.size < 4000) kt.add(r.n) }; if (s[j] - s[j - 1] > w * 4 + 800) { krete++; if (a.size > 1) println("   kręte ${r.n} ${A.name} – ${B.name}  ${w.toInt()} m, droga ${(s[j] - s[j - 1]).toInt()} m") } } } } } }
        println("$o  przebiegów $n  prostych dawniej $stare, teraz $prosto  odcinków $odc: bez punktów pośrednich > 400 m $pr, przystanek > 100 m od trasy $dal, kręte $krete  ${(System.nanoTime() - t0) / 1000000} ms  ${kt.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6).joinToString { it.key + "×" + it.value }}") } }
