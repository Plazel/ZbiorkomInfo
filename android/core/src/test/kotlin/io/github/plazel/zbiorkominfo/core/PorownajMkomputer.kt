package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

// Porównanie logiki mKomputera ze stroną: argument – plik z t/android/mkomputer.js
fun main(args: Array<String>) {
    val w = JsonParser.parseString(File(args[0]).readText()).asJsonObject; val dane = Dane(File("../data")); val clock = Clock(ms = { w["T"].asLong }); var bad = 0; var n = 0
    fun eq(co: String, a: Any?, b: Any?) { n++; if (a != b) { bad++; if (bad <= 14) println("$co\n   strona: ${a.toString().take(400)}\n   kotlin: ${b.toString().take(400)}") } }
    fun l(e: JsonElement?) = e?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asString }
    w["cities"].asJsonObject.entrySet().forEach { (c, v) -> val bo = Boards(dane.index(areaOfCity(c)), Atrapa(dane) { null }, clock, c); val grp = if (c in setOf("gda", "sop", "gdy", "all")) "tri" else c; val net = File(dane.dir, "net_$grp.json").takeIf { it.exists() }?.readBytes()?.json()?.asJsonObject; val ul = if (grp == "tri") File(dane.dir, "ulice_tri.json").readBytes().json()!!.asJsonObject else null
        v.asJsonArray.map { it.asJsonObject }.forEach { o -> val r = bo.ix.byId.getValue(o["id"].asString); val k = Bieg.kursyDnia(bo, r); val co = "$c ${r.n}"
            eq("$co kursy", l(o["kursy"]), k.map { listOf(it.di, it.t0, it.t0 + it.off[0], bo.tt.name(it.d, it.ps[0]), bo.tt.name(it.d, it.ps.last())).joinToString("|") })
            o["br"]?.let { e -> val p = PlanBrygad.wczytaj(PlanBrygad.ZRODLA.getValue(r.op), clock.now().toLocalDate()) { File(dane.dir, it).takeIf { f -> f.exists() }?.readBytes() }; eq("$co brygady", l(e)?.sorted(), p?.linii(r.n)?.map { b -> (listOf(b.nazwa) + b.kursy.map { listOf(it.linia, it.od, it.z, it.przyj, it.dokad).joinToString("|") }).joinToString("\n") }?.sorted() ?: emptyList<String>()) }
            val x = k[(o["run"] ?: return@forEach).asInt]; val a = o["a"].asInt; val bk = o["bk"].asInt; val b = Bieg.z(x, bo.tt, null).na(2 * a - 1)
            fun opis(z: Bieg?) = z?.let { listOf(it.ids, it.off.map { v2 -> Math.round(v2 * 1000) / 1000.0 }, it.p, it.head, it.zwykly().p).toString() }
            o["adm"].asJsonArray.forEachIndexed { i, ps -> eq("$co trasa $i", o["admW"].asJsonArray[i].takeIf { it.isJsonObject }?.asJsonObject?.let { z -> listOf(l(z["ps"]), z["off"].asJsonArray.map { it.asDouble }, z["p"].asInt, z["head"].asString, z["wroc"].asInt).toString() }, opis(b.zmieniony(l(ps)!!, bo.ix))) }
            if (net != null && o.has("osiag")) { val s = SiecPolaczen(net, bo.ix, SiecPolaczen.rodzaj(r), ul); val m = s.osiagalne(b.ids[a]); eq("$co osiągalne", o["osiag"].asString, "${m.size}|" + m.take(40).joinToString("|")); val u = l(o["ul"])!!
                eq("$co nowy kraniec ${o["end"]?.asString}", l(o["p4"])?.let { b.ids.subList(0, a) + it }, o["end"]?.asString?.let { s.objazd(b, a, u, it, null) }); eq("$co powrót", l(o["p5"])?.let { b.ids.subList(0, a) + it + b.ids.subList(bk + 1, b.ids.size) }, s.objazd(b, a, u, null, bk)) }
            val mm = MkMowa(Mowa(bo.ix, c), MkUstawienia(null), "auto"); eq("$co komunikaty", l(o["mow"]), listOf(MkUstawienia.OBJAZD, MkUstawienia.kraniec(b.st[bk].name)).map { t -> mm.komunikat(t, b.st.map { it.name }).joinToString("|") { "${it.t}#${it.l}" } }); eq("$co kierunek", o["kier"].asString, mm.linia(b)[1].t) } }
    println("RAZEM porównań $n, różnic $bad"); if (bad > 0) System.exit(1)
}
