package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** Źródło z katalogu data/ i zapisanych odpowiedzi serwerów. */
class Atrapa(val dane: Dane, val net: (String) -> ByteArray?) : Source {
    override fun file(path: String) = File(dane.dir, path).takeIf { it.exists() }?.readBytes()
    override fun fetch(url: String, timeoutMs: Int) = net(url)
    override fun index(area: String) = dane.index(area)
    override fun line(r: Route) = dane.line(r)
}

// Porównanie tablic odjazdów i pojazdów ze stroną: argument – katalog z t/android/tablica.js, -v liczba wypisanych różnic
fun main(args: Array<String>) {
    val dir = File(args[0]); val show = args.indexOf("-v").let { if (it >= 0) args[it + 1].toInt() else 6 }
    val w = JsonParser.parseString(File(dir, "wzorzec.json").readText()).asJsonObject; val dane = Dane(File("../data")); val clock = Clock(ms = { w["T"].asLong }); var bad = 0; var all = 0
    val net = w["net"].asJsonObject.entrySet().filter { !it.value.isJsonNull }.associate { it.key to File(dir, it.value.asString) }
    w["cities"].asJsonObject.entrySet().forEach { (c, v0) ->
        val v = v0.asJsonObject; val fake = v["fake"].asJsonObject; fun js(e: JsonElement?) = e?.toString()?.toByteArray()
        val src = Atrapa(dane) { u -> Regex("departures\\?stopId=(\\d+)").find(u)?.let { js(fake["dep" + it.groupValues[1]]) } ?: (if ("gpsPositions" in u) js(fake["gps"]) else null) ?: Regex("byd\\?p=(\\d+)").find(u)?.let { js(fake["byd" + it.groupValues[1]]) } ?: net[u]?.readBytes() }
        val bo = Boards(dane.index(areaOfCity(c)), src, clock, c); val md by lazy { MapData.read(File(dane.dir, MapData.path(areaOfCity(c))).readBytes()) }; val live = Live(bo, Feeds(src, clock)) { md.lines[it] }; val nowM = clock.nowM(); var b = 0; var n = 0; val t = System.nanoTime()
        fun diff(what: String, a: List<String>, k: List<String>) { n += maxOf(a.size, k.size); val m = a - k.toSet(); val z = k - a.toSet(); if (m.isEmpty() && z.isEmpty()) return; b += maxOf(m.size, z.size); if (bad + b <= show * 10 || m.size > 20) println("$c $what: brak ${m.size}, zbędne ${z.size}\n   strona: ${m.take(4)}\n   kotlin: ${z.take(4)}") }
        fun row(d: Board) = listOf(d.r.n, "%.1f".format(java.util.Locale.US, Math.floor(d.t * 10 + .501) / 10), d.head, d.pole, if (d.live) "L" + d.delay else "", BoardTime.text(d, nowM, c)).joinToString("|")
        v["st"].asJsonArray.map { it.asJsonObject }.forEach { o -> val s = o["s"].asJsonObject; val st = StopSel(s["n"].asString, c, s["poles"].asJsonArray.map { it.asString }); val sch = bo.around(st, nowM - 2, nowM + 300)
            diff("${st.name} rozkład", o["sch"].asJsonArray.map { it.asString }, sch.map { row(it) + "|${it.run!!.t0}|${it.k}" })
            val full = bo.around(st); val l = live.departures(st, full) ?: full
            diff("${st.name} na żywo", o["live"].asJsonArray.map { it.asString }, l.filter { it.t > nowM - 1 && it.t < nowM + 120 }.map(::row)) }
        if (!v["veh"].isJsonNull) { val a = v["veh"].asJsonArray.map { it.asString.split("#") }; val k = live.vehicles().orEmpty()
            val m = k.associateBy { it.id }; diff("pojazdy", a.map { it.subList(0, 3) + it.last() }.map { it.joinToString("#") }, k.map { listOf(it.id, it.label, it.line, it.delay?.toString() ?: "").joinToString("#") })
            val far = a.mapNotNull { x -> m[x[0]]?.let { q -> distM(x[4].toDouble(), x[5].toDouble(), q.lat, q.lon) to x[0] } }.filter { it.first > 25 }; if (far.isNotEmpty()) println("$c pojazdy dalej niż 25 m: ${far.size} z ${a.size}, najdalej ${far.maxByOrNull { it.first }}")
            var ok = 0; val tq = System.nanoTime(); val z = k.filter { !it.est }.take(150); val nr = ArrayList<Vehicle>(); z.forEach { if (live.runOf(it) != null) ok++ else nr.add(it) }; if (args.contains("-k")) nr.take(12).forEach { println("   ${it.id} ${it.label} ${it.line} ${it.head} t0=${it.t0} ${it.up}") }; if (z.isNotEmpty()) println("$c kurs rozpoznany $ok z ${z.size}, ${(System.nanoTime() - tq) / 1000000 / z.size} ms na pojazd") }
        println("$c: porównań $n, różnic $b, ${(System.nanoTime() - t) / 1000000} ms"); bad += b; all += n
    }
    println("RAZEM porównań $all, różnic $bad"); if (bad > 0) System.exit(1)
}
