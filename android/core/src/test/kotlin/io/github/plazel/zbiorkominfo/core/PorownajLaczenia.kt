package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonParser
import java.io.File
import java.time.LocalDateTime

// Porównanie łączeń linii ze stroną: argument – plik z t/android/laczenia.js
private val MAX = System.getenv("MAX")?.toInt() ?: 400
fun main(args: Array<String>) { val w = JsonParser.parseString(File(args[0]).readText()).asJsonObject; val dane = Dane(File("../data")); val clock = Clock(ms = { LocalDateTime.parse(w["T"].asString).atZone(java.time.ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli() }); val src = Atrapa(dane) { null }; var zle = 0; var n = 0; var odj = 0
    fun roznica(co: String, a: Any?, b: Any?) { n++; if (a.toString() != b.toString()) { zle++; if (zle <= 15) println("$co\n   aplikacja ${a.toString().take(MAX)}\n   strona    ${b.toString().take(MAX)}") } }
    val moje = DaneKonta.laczenia(JsonParser.parseString("""[["3","8"],["2","6"],{"c":"tri","l":["12","6"]},{"c":"tri","l":["2","6"],"u":1},{"c":"waw","l":["9","7"]},{"c":"ns","l":["5","1"]}]""").asJsonArray)
    w["cities"].asJsonObject.entrySet().forEach { (c, v0) -> val v = v0.asJsonObject; val bo = Boards(dane.index(areaOfCity(c)), src, clock, c); val la = Laczenie(bo.tt, src); val ly = Laczenia(bo.ix, c); val vi = Views(bo.tt); fun l(k: String) = v[k].asJsonArray.map { it.asString }
        val lista = ly.lista(moje); val wl = ly.moje(moje).map { it.l.sortedWith(Natural) }.toSet(); roznica("$c lista", lista.map { it.joinToString("+") }, l("wsz")); roznica("$c po sprawdzeniu", lista.filter { g -> g in wl || ly.dobre(la.polacz(g.map { ly.linia(it)!! }), g.size) }.map { it.joinToString("+") }, l("dobre"))
        v["k"].asJsonArray.forEach { q0 -> val q = q0.asJsonObject; val rs = q["ids"].asJsonArray.map { bo.ix.byId.getValue(it.asString) }; val p = la.polacz(rs); val co = "$c ${p.rs.map { it.n }}"
            roznica("$co kierunki", p.kierunki.map { k -> k.linie.joinToString("+") { p.rs[it.li].n } + " " + k.przystanki.flatMapIndexed { i, x -> listOfNotNull("#".takeIf { k.przerwy[i] }, x + if (vi.naZadanie(p, k, x)) " (ż)" else "") } }, q["d"].asJsonArray.map { it.asJsonObject }.map { it["m"].asString + " " + it["l"].asJsonArray.map { x -> x.asString } })
            q["s"].asJsonArray.forEach { s0 -> val s = s0.asJsonObject; val r = vi.wspolny(p, s["ci"].asInt, s["i"].asInt, s["w"].asInt); val cs = "$co ${r.nazwa} tydz. ${s["w"]}"
                fun t(k: String) = s[k].asString
                fun sp(x: String) = x.replace('\u00a0', ' ')
                roznica("$cs tydzień", r.span?.takeIf { it.mondays.size > 1 }?.let { "${it.monday.dm} – ${(it.monday + 6).dm}" } ?: "", t("wk")); roznica("$cs cel", r.cel, t("hd"))
                roznica("$cs kolumny", r.dni.map { d -> odj += d.rows.sumOf { it.cells.size }; "${d.title}|${d.dates}|${sp(d.col.note ?: "")}|${d.xnote ?: ""}|${if (d.today) "1" else ""}|${d.empty ?: ""}|" + d.rows.map { h -> "${h.h % 24}${if (h.gap) "g" else ""}:" + h.cells.joinToString(" ") { e -> "%02d".format(e.min) + e.letter + "/" + p.rs[e.dep.li].n + if (e.next) "!" else "" } } },
                    s["c"].asJsonArray.map { it.asJsonObject }.map { d -> val g = { k: String -> sp(d[k].asString) }; "${g("t")}|${g("d")}|${g("u")}|${g("x")}|${g("n")}|${g("e")}|" + d["r"].asJsonArray.map { it.asString } })
                roznica("$cs uwagi", r.uwagi.map { it.key + it.text } + listOfNotNull("na tym przystanku część linii zatrzymuje się na żądanie".takeIf { r.zadanie }), s["n"].asJsonArray.map { it.asString }.map { it.replace(Regex("^(.) "), "$1") })
                roznica("$cs brak", r.brak?.let { it.text + (it.next?.let { x -> " Najbliższy kurs w dniu ${x.dmy}." } ?: "") } ?: "", t("m").replace(" .", "."))
                roznica("$cs trasa", r.trasa.flatMapIndexed { i, x -> listOfNotNull("#".takeIf { x.przerwa }, "${x.nazwa}|${x.min}|${if (i == r.i) "c" else ""}${if (x.zadanie) "h" else ""}") }, s["r"].asJsonArray.map { it.asString }) } } }
    println("porównań $n, odjazdów $odj, różnic $zle") }
