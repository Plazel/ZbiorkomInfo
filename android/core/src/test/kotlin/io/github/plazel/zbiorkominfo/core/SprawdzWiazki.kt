package io.github.plazel.zbiorkominfo.core

import java.io.File

/** Czy linie narysowane w wiązkach leżą na swoich przebiegach: ./uruchom.sh SprawdzWiazki gda,waw [powyżej ilu metrów]. „poza” – metry narysowane dalej niż próg od przebiegu tej linii, „brak” – metry przebiegu bez rysunku. */
private fun rozbij(s: Shape, k: Double, f: (Double, Double) -> Unit) { val my = 110540.0; for (i in 1 until s.size) { val mx = 111320 * Math.cos(s.lat(i) * Math.PI / 180); val d = Math.hypot((s.lon(i) - s.lon(i - 1)) * mx, (s.lat(i) - s.lat(i - 1)) * my); val n = maxOf(1, Math.ceil(d / k).toInt()); for (q in 0 until n) f(s.lat(i - 1) + (s.lat(i) - s.lat(i - 1)) * q / n, s.lon(i - 1) + (s.lon(i) - s.lon(i - 1)) * q / n) } }
private class Siatka(l: List<Shape>, val prog: Double) { val g = HashMap<Long, ArrayList<DoubleArray>>(); val e = prog / 110540
    fun c(a: Double) = Math.floor(a / e).toLong(); fun k(a: Long, b: Long) = a * 100000007L + b
    init { l.forEach { s -> rozbij(s, prog / 3) { a, o -> g.getOrPut(k(c(a), c(o * .58))) { ArrayList() }.add(doubleArrayOf(a, o)) } } }
    fun jest(a: Double, o: Double): Boolean { val x = c(a); val y = c(o * .58); for (i in x - 1..x + 1) for (j in y - 2..y + 2) g[k(i, j)]?.forEach { if (Math.hypot((it[0] - a) * 110540, (it[1] - o) * 111320 * Math.cos(a * Math.PI / 180)) < prog) return true }; return false } }
fun main(a: Array<String>) { val prog = a.getOrNull(1)?.toDouble() ?: 25.0
    a[0].split(',').forEach { miasto -> val ob = areaOfCity(miasto); val ix = Dane(File("../data")).index(ob); val pal = Palette(ix); val md = MapData.read(File("../data/" + MapData.path(ob)).readBytes()); val rs = ix.routes.filter { inCity(it, miasto) && it.id in md.lines }
        val zest = Sections.of(ix, miasto).map { it.name to it.lines } + rs.flatMap { r -> r.sn.map { it to r } }.groupBy({ it.first }, { it.second }).entries.sortedByDescending { it.value.size }.take(12).map { "przystanek " + it.key to it.value }
        zest.forEach { (n, l0) -> val l = l0.filter { it.id in md.lines }.distinct(); if (l.size < 2 || (a.size > 2 && a[2] !in n)) return@forEach; val t0 = System.nanoTime(); val kol = { r: Route -> pal.of(r) }; val st = Bundles.of(l.map { kol(it) to md.lines.getValue(it.id).shapes }); val ms = (System.nanoTime() - t0) / 1000000
            var poza = 0; var brak = 0; var razem = 0; val gdzie = ArrayList<String>()
            l.groupBy(kol).forEach { (k, r) -> val wz = r.flatMap { md.lines.getValue(it.id).shapes }; val nar = st.filter { it.key == k }.map { it.shape }; val sw = Siatka(wz, prog); val sn = Siatka(nar, prog)
                nar.forEach { rozbij(it, 10.0) { x, y -> razem += 10; if (!sw.jest(x, y)) { poza += 10; if (gdzie.size < 3) gdzie.add("%.5f,%.5f %s".format(java.util.Locale.US, x, y, r.map { it.n })) } } }; wz.forEach { rozbij(it, 10.0) { x, y -> if (!sn.jest(x, y)) { brak += 10; if (gdzie.size < 3) gdzie.add("brak %.5f,%.5f %s".format(java.util.Locale.US, x, y, r.map { it.n })) } } } }
            println("$miasto  $n  linii ${l.size}  $razem m  poza $poza  brak $brak  $ms ms  ${if (poza + brak > 0) gdzie else ""}") } } }
