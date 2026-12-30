package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** Objazdy i odwołane kursy odczytane z komunikatów – aplikacja a strona: ./uruchom.sh PorownajObjazdy KATALOG [miasto,…] (z t/android/objazdy.js). */
fun main(a: Array<String>) { val w = JsonParser.parseString(File(a[0], "objazdy.json").readText()).asJsonObject; val dane = Dane(File("../data")); val tylko = a.getOrNull(1)?.split(","); var zle = 0; var n = 0; var zObj = 0
    w.entrySet().filter { tylko == null || it.key in tylko }.forEach { (c, v0) -> val v = v0.asJsonObject; val g = v["g"].asString; val area = areaOfCity(c); val clock = Clock(ms = { 0L }); val src = Atrapa(dane) { null }; val bo = Boards(dane.index(areaOfCity(c)), src, clock, c); val o = Objazdy(src, bo); val linie = HashMap<String, Line>(); val dz = dayOf(v["ds"].asString); var z = 0; var ile = 0; var naMapie = 0; var zleMap = 0; var czas = 0L; val zb = v["mapa"].asJsonArray.map { it.asString }.toHashSet(); val bajty = File(dane.dir, MapData.path(area)).readBytes(); val mapa = MapData.read(bajty) { it in zb }; val punkty = MapData.punkty(bajty) { it in zb }; val t0 = System.nanoTime()
        v["wyn"].asJsonArray.map { it.asJsonObject }.forEach { x -> val r = bo.ix.byId.getValue(x["r"].asString); val l = linie.getOrPut(r.id) { dane.line(r) }
            val k = x["a"].asJsonArray.map { it.asJsonObject }.map { y -> val t = { n: String -> y[n]?.takeIf { it.isJsonPrimitive }?.asString }; val ti = t("title") ?: ""; val te = t("text") ?: ""; val li = y["lines"]?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asString } ?: emptyList(); val b = g == "ber"
                Alert(if (b) Bvg.title(ti, "", li) else ti, if (b) Bvg.text(te) else te, "", li, null, null, false, title0 = ti, text0 = te, info0 = y["info"]?.takeIf { it.isJsonPrimitive }?.asBoolean == true, rodzaj = t("kind"), odcinek = t("stretch"), stacja = t("station")) }
            val ob = o.dla(r, l, g, k, 1L); val od = o.odwolane(r, l, g, k, 1L, dz)
            val moje = ob?.entries?.sortedBy { it.key }?.map { (d, e) -> "$d ${e.pewnosc} s${e.pominiete.sorted()} a${e.dodane.map { it.id + if (it.bez) "*" else "" }} po${e.poSi} ${e.od} ${e.doSi} ${e.droga} ${e.wiersze.map { it.id + ":" + it.stan }}" }.toString() + od?.entries?.sortedBy { it.key }?.map { (d, s) -> "$d ${s.map { "${it.first},${it.second}" }.sorted()}" }
            fun int(q: JsonObject, n: String) = q[n]?.takeIf { !it.isJsonNull }?.asInt
            val strony = (x["o"].takeIf { !it.isJsonNull }?.asJsonArray?.map { it.asJsonObject }?.sortedBy { it["d"].asInt }?.map { q -> "${q["d"].asInt} ${q["c"].asDouble} s${q["s"].asJsonArray.map { it.asInt }} a${q["add"].asJsonArray.map { it.asJsonArray }.map { it[0].asString + if (it[1].asInt == 1) "*" else "" }} po${q["af"].asInt} ${int(q, "f")} ${int(q, "t")} ${q["p"].takeIf { !it.isJsonNull }?.asJsonArray?.map { it.asString }} ${q["w"].asJsonArray.map { it.asString }}" }).toString() +
                x["q"].takeIf { !it.isJsonNull }?.asJsonArray?.map { it.asJsonArray }?.sortedBy { it[0].asInt }?.map { q -> "${q[0].asInt} ${q[1].asJsonArray.map { it.asString }.sorted()}" }
            // przebieg na mapie: długość i największe odchylenie (jednostka mapy ≈ 111 m)
            x["m"]?.takeIf { it.isJsonArray }?.asJsonArray?.forEachIndexed { i, y -> val t1 = System.nanoTime(); val rys = RysunekObjazdu.z(mapa, punkty, bo.ix, r, l, ob!!.entries.sortedBy { it.key }[i].value); czas = maxOf(czas, (System.nanoTime() - t1) / 1000000); val pts = { e: com.google.gson.JsonElement -> e.asJsonArray.map { p -> doubleArrayOf(p.asJsonArray[0].asDouble, p.asJsonArray[1].asDouble) } }; val so = pts(y.asJsonObject["off"]); val sq = y.asJsonObject["q"].asJsonArray.map { pts(it) }; naMapie++
                val od1 = maxOf(odchyl(so, rys.poza), if (sq.size != rys.objazd.size) 99.0 else sq.indices.maxOfOrNull { odchyl(sq[it], rys.objazd[it]) } ?: 0.0); if (od1 > .15) { zleMap++; if (zleMap <= 3) println("$c ${r.n} mapa: odchylenie $od1, strona poza ${so.size} pkt, objazd ${sq.map { it.size }}, aplikacja ${rys.poza.size}, ${rys.objazd.map { it.size }}") } }
            ile++; if (strony != "nullnull") zObj++; if (moje != strony) { z++; if (z <= 3) println("$c ${r.n}: ${x["a"]}\n   strona    ${strony.take(500)}\n   aplikacja ${moje.take(500)}") } }
        zle += zleMap; println("$c: porównano $ile, różnic $z; na mapie $naMapie, różnic $zleMap, najdłużej $czas ms (${(System.nanoTime() - t0) / 1000000} ms)"); zle += z; n += ile }
    println("razem $n, w tym z objazdem lub odwołanym kursem $zObj, różnic $zle") }
/** największa odległość punktów jednej linii od drugiej (w obie strony) */
private fun odchyl(a: List<DoubleArray>, b: List<DoubleArray>): Double { if (a.isEmpty() && b.isEmpty()) return 0.0; if (a.size < 2 || b.size < 2) return 99.0
    fun od(p: DoubleArray, l: List<DoubleArray>) = (1 until l.size).minOf { i -> val q = l[i - 1]; val dx = l[i][0] - q[0]; val dy = l[i][1] - q[1]; val l2 = (dx * dx + dy * dy).let { if (it == 0.0) 1e-12 else it }; val t = (((p[0] - q[0]) * dx + (p[1] - q[1]) * dy) / l2).coerceIn(0.0, 1.0); Math.hypot(q[0] + t * dx - p[0], q[1] + t * dy - p[1]) }
    return maxOf(a.maxOf { od(it, b) }, b.maxOf { od(it, a) }) }
