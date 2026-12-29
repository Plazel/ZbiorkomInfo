package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File

// Porównanie łączenia linii i taktów ze stroną: argument – plik z t/android/takty.js
fun main(args: Array<String>) { val w = JsonParser.parseString(File(args[0]).readText()).asJsonObject; val dane = Dane(File("../data")); val clock = Clock(ms = { w["T"].asLong }); val src = Atrapa(dane) { null }; var zle = 0; var n = 0; var odj = 0
    fun roznica(co: String, a: Any?, b: Any?) { n++; if (a.toString() != b.toString()) { zle++; if (zle <= 15) println("$co\n   aplikacja ${a.toString().take(300)}\n   strona    ${b.toString().take(300)}") } }
    w["cities"].asJsonObject.entrySet().forEach { (c, v0) -> val v = v0.asJsonObject; val bo = Boards(dane.index(areaOfCity(c)), src, clock, c); val la = Laczenie(bo.tt, src); val dzis = clock.today()
        roznica("$c dni", Takty.dni(bo.ix, c, dzis).map { it.ymd }, v["dni"].asJsonArray.map { it.asString })
        fun wiersze(l: List<Takty.Odjazd>, x: com.google.gson.JsonObject, op: String, ile: Int, od: Int?, doG: Int?, pole: Boolean): Pair<Any, Any> { val (a, s) = Takty.licz(l, Takty.Warunek.entries.first { it.kod == op }, ile, od, doG); odj += a.size
            val moje = a.map { "${hm(it.o.t)} ${it.o.r.n} ${it.o.head}${if (pole) " " + it.o.pole else ""} ${it.odstep}${if (it.spelnia) " *" else ""}${if (it.wZakresie) "" else " -"}" }.sorted() + listOf(if (a.isEmpty()) "" else listOf(s.odjazdow, s.sredni?.let(Takty::liczba), s.oczekiwanie?.let(Takty::liczba), s.najdluzszy, s.najdluzszy?.let { hm(s.najdluzszyDo) }, s.najkrotszy, s.spelnia).joinToString("|"))
            return moje to x["l"].asJsonArray.map { it.asString }.sorted() + listOf(x["s"].asString) }
        v["k"].asJsonArray.forEach { q0 -> val q = q0.asJsonObject; val rs = q["ids"].asJsonArray.map { bo.ix.byId.getValue(it.asString) }; val p = if (rs.size == 1) la.jedna(rs[0]) else la.polacz(rs); val op = q["op"].asString; val x = q["x"].asInt
            roznica("$c ${rs.map { it.n }} układ", p.kierunki.map { k -> "${k.linie.map { m -> "${p.rs[m.li].id}/${m.di}/${m.at?.toSortedMap()?.map { it.key + "=" + it.value } ?: ""}" }} ${k.przystanki} ${k.przerwy}" }, q["d"].asJsonArray.map { it.asString })
            q["t"].asJsonArray.forEach { t0 -> val t = t0.asJsonObject; if (t["di"].asInt < p.kierunki.size) wiersze(Takty.linie(bo.tt, p, t["di"].asInt, t["n"].asString, dayOf(t["ds"].asString)), t, op, x, t["a"].takeIf { !it.isJsonNull }?.asInt, t["b"].takeIf { !it.isJsonNull }?.asInt, false).let { (a, b) -> roznica("$c ${rs.map { it.n }} ${t["n"]} ${t["ds"]}", a, b) } } }
        v["p"].asJsonArray.forEach { t0 -> val t = t0.asJsonObject; wiersze(Takty.przystanek(bo, StopSel(t["n"].asString, c, t["poles"].asJsonArray.map { it.asString }), dayOf(t["ds"].asString)), t, "gt", 15, null, null, true).let { (a, b) -> roznica("$c przystanek ${t["n"]} ${t["poles"]} ${t["ds"]}", a, b) } } }
    println("porównań $n, odjazdów $odj, różnic $zle") }
