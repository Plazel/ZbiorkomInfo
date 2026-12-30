package io.github.plazel.zbiorkominfo.core

import java.io.File

/** Przystanki na mapie leżące dalej niż 80 m od narysowanej trasy swojej linii (przy kilku zaznaczonych liniach – bez wariantów): ./uruchom.sh SprawdzPrzystanki [obszary] [v] */
fun main(a: Array<String>) { val dane = Dane(File("../data")); val ob = a.getOrNull(0)?.takeIf { it != "-" }?.split(',') ?: File("../data/ix").list()!!.map { it.removeSuffix(".json") }.sorted()
    ob.forEach { o -> val ix = dane.index(o); val md = MapData.read(File("../data/" + MapData.path(o)).readBytes()); var n = 0; val zle = ArrayList<String>()
        ix.routes.forEach { r -> val l = md.lines[r.id] ?: return@forEach; l.dirs.flatten().toSet().forEach { id -> val s = ix.stops[id]?.takeIf { it.lat != 0.0 } ?: return@forEach; n++; val d = odl(s, l.shapes); if (d > 80) zle.add("${r.n} ${s.name} ${s.pole} $id ${d.toInt()} m (z wariantami ${odl(s, l.variants).toInt()} m)") } }
        println("$o  przystanków $n, poza trasą ${zle.size}"); if (a.size > 1) zle.forEach { println("   $it") } } }
private fun odl(s: Stop, w: List<Shape>): Double { val cs = Math.cos(s.lat * Math.PI / 180) * 111320; var b = 1e9
    w.forEach { q -> for (i in 1 until q.size) { val x1 = (q.lon(i - 1) - s.lon) * cs; val y1 = (q.lat(i - 1) - s.lat) * 110540; val dx = (q.lon(i) - s.lon) * cs - x1; val dy = (q.lat(i) - s.lat) * 110540 - y1; val l2 = dx * dx + dy * dy; val u = if (l2 > 0) (-(x1 * dx + y1 * dy) / l2).coerceIn(0.0, 1.0) else 0.0; b = minOf(b, Math.hypot(x1 + u * dx, y1 + u * dy)) } }; return b }
