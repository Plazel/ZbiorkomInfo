package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

// Porównanie połączeń, kolorów, sekcji i wyszukiwania ze stroną: argumenty – pliki z t/android/polaczenia.js, -v liczba wypisanych różnic
fun main(args: Array<String>) {
    val show = args.indexOf("-v").let { if (it >= 0) args[it + 1].toInt() else 6 }; val dane = Dane(File("../data")); var bad = 0; var all = 0
    args.filter { it.endsWith(".json") }.forEach { f ->
        val w = JsonParser.parseString(File(f).readText()).asJsonObject; val z = ZoneId.of("Europe/Warsaw"); val ms = LocalDateTime.parse(w["T"].asString).atZone(z).toInstant().toEpochMilli(); val clock = Clock(z) { ms }
        w["cities"].asJsonObject.entrySet().forEach { (c, v0) ->
            val v = v0.asJsonObject; val ix = dane.index(areaOfCity(c)); val src = Atrapa(dane) { null }; val bo = Boards(ix, src, clock, c); var b = 0; var n = 0; val t = System.nanoTime()
            fun diff(what: String, a: String, k: String) { n++; if (a == k) return; b++; if (bad + b <= show) println("$c $what\n   strona: ${a.take(600)}\n   kotlin: ${k.take(600)}") }
            val pal = Palette(ix); v["col"].asJsonObject.entrySet().forEach { (id, x) -> val r = ix.byId.getValue(id); diff("kolor ${r.n} $id", x.asString.lowercase(), full(pal.of(r)) + full(pal.text(r))) }
            val s = Sections.of(ix, c); diff("sekcje", v["sec"].asJsonArray.joinToString { it.asJsonArray[0].asString }, s.joinToString { it.name })
            v["sec"].asJsonArray.map { it.asJsonArray }.forEach { x -> diff("sekcja ${x[0].asString}", x[1].asJsonArray.joinToString { it.asString }, s.firstOrNull { it.name == x[0].asString }?.lines.orEmpty().joinToString { it.id }) }
            v["kol"]?.let { x -> diff("kolejność znaków przy krańcach", x.asJsonArray.joinToString { it.asString }, ix.routes.filter { inCity(it, c) }.sortedWith(Sections.kolejnosc(ix, c)).joinToString { it.id }) }
            val se = Search(bo); v["q"].asJsonObject.entrySet().forEach { (q, x) -> diff("szukaj „$q”", x.asJsonArray.joinToString { it.asString }, se.find(q).joinToString { (if (it.route != null) "l|${it.route.id}" else "s|${it.stop}") + "|${it.pole ?: ""}|${it.town ?: ""}" }) }
            val pl = Planner(bo, src)
            v["res"].asJsonArray.map { it.asJsonObject }.forEach { o ->
                fun p(k: String) = o[k].asJsonObject.let { Place(it["label"].asString, it["lat"].asDouble, it["lon"].asDouble, if (it["kind"].asString == "stop") it["name"].asString else null) }
                val (h, m) = o["time"].asString.split(":").map { it.toInt() }; val r = pl.search(p("f"), p("t"), dayOf(o["day"].asString), h * 60 + m, o["mode"].asString == "arr", PlanOpts(o["pref"].asString, o["risky"].asBoolean, setOf("tram", "trol", "bus") + if (o["rail"].asBoolean) setOf("rail") else emptySet()))
                diff("${o["f"].asJsonObject["name"].asString} → ${o["t"].asJsonObject["name"].asString} ${o["mode"].asString} ${o["time"].asString} ${o["pref"].asString} ${o["risky"]}", o["j"].asJsonArray.joinToString("\n") { it.asString }, r.journeys.joinToString("\n") { j ->
                    val inner = j.legs.filter { !it.outer }
                    "${j.dep}|${j.arr}|${j.walk}|${if (j.best) 1 else 0}|" + inner.joinToString(" ") { l -> l.ride?.let { "${it.run.r.id}:${it.run.di}:${it.run.t0}:${it.from}:${it.to}" } ?: "w${l.walk}" } })
                if (o.has("pie")) { fun zn(d: List<DoubleArray>?) = if (d == null) "-" else "" + Math.round((1 until d.size).sumOf { i -> Math.hypot((d[i][1] - d[i - 1][1]) * 1000 * Droga.COS, (d[i][0] - d[i - 1][0]) * 1000) } * 100)
                    diff("pieszo " + o["f"].asJsonObject["name"].asString + " → " + o["t"].asJsonObject["name"].asString, o["pie"].asJsonArray.joinToString(" | ") { x -> x.asString.split(" ").joinToString(" ") { it.substringAfter(":") } }, r.journeys.joinToString(" | ") { j -> j.legs.filter { it.ride == null }.joinToString(" ") { zn(it.droga) } })
                    diff("samo pieszo", o["w"].let { if (it == null || it.isJsonNull) "-" else it.asJsonObject.let { x -> "${x["m"].asInt} ${x["min"].asInt}" } }, r.walkOnly?.let { "${it.first} ${it.second}" } ?: "-") }
            }
            println("$c: porównań $n, różnic $b, ${(System.nanoTime() - t) / 1000000} ms"); bad += b; all += n
        }
    }
    println("RAZEM porównań $all, różnic $bad"); if (bad > 0) System.exit(1)
}
private fun full(c: String) = if (c.length == 4) "#" + c.drop(1).map { "$it$it" }.joinToString("") else c.lowercase()
