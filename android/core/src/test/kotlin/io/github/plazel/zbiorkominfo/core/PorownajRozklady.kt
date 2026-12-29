package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.time.LocalDateTime

// Porównanie rozkładów przystanków i widoków linii ze stroną: argumenty – wzorce z t/android/wzorzec.js, -d katalog data, -v liczba wypisanych różnic
fun main(args: Array<String>) {
    val dir = args.indexOf("-d").let { if (it >= 0) args[it + 1] else "../data" }; val show = args.indexOf("-v").let { if (it >= 0) args[it + 1].toInt() else 6 }
    val dane = Dane(File(dir)); var bad = 0; var all = 0
    args.filter { it.endsWith(".json") }.forEach { f ->
        val w = JsonParser.parseString(File(f).readText()).asJsonObject; val now = LocalDateTime.parse(w["T"].asString)
        w["cities"].asJsonObject.entrySet().forEach { (c, v) ->
            val ix = dane.index(areaOfCity(c)); val v0 = Views(Timetable(ix, Calendar(ix, c) { now })); var b = 0; var n = 0; val t = System.nanoTime()
            fun diff(what: String, a: String, k: String) { n++; if (a != k) { b++; if (bad + b <= show) { val i = a.zip(k).indexOfFirst { (x, y) -> x != y }.let { if (it < 0) minOf(a.length, k.length) else it }; val f = maxOf(0, i - 60); println("$c $what\n   strona: …${a.drop(f).take(200)}\n   kotlin: …${k.drop(f).take(200)}") } } }
            v.asJsonObject["lines"].asJsonArray.map { it.asJsonObject }.forEach { o ->
                val r = ix.byId.getValue(o["id"].asString); val l = v0.line(dane.line(r), o["w"].asInt); val id = "linia ${r.n} (${r.id}) tydzień ${o["w"]}"
                val sp = l.span!!; diff("$id okres", o["wk"].asString, if (sp.mondays.size < 2) "" else sp.monday.dm + " – " + (sp.monday + 6).dm)
                diff("$id początki", o["fan"].asJsonArray.joinToString { it.asString }, l.fan.orEmpty().joinToString { it.from + if (it.via.isEmpty()) "" else " przez " + it.via })
                val d = o["d"].asJsonArray.map { it.asJsonObject }
                diff("$id kierunki", d.joinToString { it["h"].asString }, l.dirs.joinToString { it.head })
                d.forEachIndexed { i, x -> diff("$id kier. $i", x["r"].asJsonArray.joinToString("; ") { it.asString }, l.dirs.getOrNull(i)?.rows.orEmpty().flatMap { q ->
                    listOfNotNull("${q.si}|${q.name}|${if (q.rail && q.pole.isNotEmpty()) "peron " else ""}${q.pole}|${if (q.end) "e" else ""}${if (q.variant) "v" else ""}${if (!q.enabled) "n" else ""}${if (q.onRequest) "h" else ""}", q.breakAfter?.let { "#$it" }) }.joinToString("; ")) }
            }
            v.asJsonObject["stops"].asJsonArray.map { it.asJsonObject }.filter { !it.has("line") }.forEach { o ->
                val r = ix.byId.getValue(o["id"].asString); val q = v0.stop(dane.line(r), o["di"].asInt, o["si"].asInt, o["w"].asInt, r)
                val id = "linia ${r.n} (${r.id}) kier. ${o["di"]} przyst. ${o["si"]} tydzień ${o["w"]}"
                diff("$id cel", o["hd"].asString, q.head)
                diff("$id kolumny", o["c"].asJsonArray.joinToString("\n") { txt(it.asJsonObject) }, q.columns.joinToString("\n") { x ->
                    val u = x.col.note?.replace('\u00a0', ' ') ?: ""
                    "[${x.title}|${x.dates}|$u|${x.xnote ?: ""}|${if (x.today) "1" else ""}|${x.empty ?: ""}] " + x.rows.joinToString(" / ") { h -> "${h.h % 24}${if (h.gap) "g" else ""}:" + (h.about ?: h.cells.joinToString(" ") { e -> "%02d".format(e.min) + e.letter + (if (e.tw > 0) "~${e.tw}" else "") + if (e.next) "!" else "" }) } })
                diff("$id uwagi", o["n"].asJsonArray.joinToString("; ") { it.asString }, (q.notes.map { it.key + it.text } + q.twNotes.map { it.second } + q.plainNotes).joinToString("; "))
                diff("$id nie kursuje", o["m"].asString, q.noRun?.let { it.text + (it.next?.let { d -> " Najbliższy kurs w dniu ${d.dmy}." } ?: "") } ?: "")
                diff("$id trasa", o["r"].asJsonArray.joinToString("; ") { it.asString }, q.route.joinToString("; ") { "${it.si}|${it.name}|${if (it.rail && it.pole.isNotEmpty()) "peron " else ""}${it.pole}|${it.mins}|${if (it.current) "c" else ""}${if (it.end) "e" else ""}${if (it.variant) "v" else ""}${if (!it.enabled) "n" else ""}${if (it.onRequest) "h" else ""}" })
                diff("$id początek", o["f"].asJsonArray.joinToString("; ") { it.asString }, q.fan.orEmpty().joinToString("; ") { it.name + if (it === q.fanSel) "*" else "" })
            }
            println("$c: porównań $n, różnic $b, ${(System.nanoTime() - t) / 1000000} ms"); bad += b; all += n
        }
    }
    println("RAZEM porównań $all, różnic $bad"); if (bad > 0) System.exit(1)
}

private fun txt(c: JsonObject) = "[${c["t"].asString}|${c["d"].asString}|${c["u"].asString}|${c["x"].asString}|${c["n"].asString}|${c["e"].asString}] " + c["r"].asJsonArray.joinToString(" / ") { it.asString }
