package io.github.plazel.zbiorkominfo.core

import com.google.gson.JsonArray
import com.google.gson.JsonParser
import java.io.File

/** Układ linii na mapie z rdzenia aplikacji a strona (parCore): ./uruchom.sh PorownajWiazki wzorzec.json  (wzorzec: t/android/wiazki.js) */
fun main(a: Array<String>) { var n = 0; var zle = 0; var pkt = 0L; var maxD = 0.0; val czas = HashMap<String, Long>()
    JsonParser.parseReader(File(a[0]).bufferedReader()).asJsonArray.forEach { m0 -> val m = m0.asJsonObject; val c = m["c"].asString
        m["s"].asJsonArray.forEach { s0 -> val s = s0.asJsonObject; val nz = s["n"].asString
            val cs = s["cs"].asJsonArray.map { it.asJsonObject }.map { q -> ParLine(q["id"].asString, q["c"].asJsonArray.let { l -> DoubleArray(l.size()) { l[it].asDouble } }, q["g"].asString, q["m"].asInt, q["o"].asInt, q["pale"].asInt == 1, q["ds"].asInt == 1) }
            val w = Wiazki(cs)
            s["G"].asJsonArray.forEach { g0 -> val g = g0.asJsonObject; val k = g["k"].asDouble; val win = g["win"].asJsonArray.let { l -> DoubleArray(4) { l[it].asDouble } }; n++; val t0 = System.nanoTime(); val lv = g["lv"].asInt; val u = w.geo(k, win, lv); czas["$c/$nz/$k"] = (System.nanoTime() - t0) / 1000000
                val uw = ArrayList<String>(); if (u.lv != lv) uw.add("poziom ${u.lv} zamiast $lv"); if (u.ox != g["ox"].asDouble || u.oy != g["oy"].asDouble) uw.add("środek")
                fun por(co: String, p: FloatArray, q: JsonArray) { if (p.size != q.size()) { uw.add("$co: punktów ${p.size / 2} zamiast ${q.size() / 2}"); return }; for (i in p.indices) { val d = Math.abs(p[i] - q[i].asDouble); if (d > maxD) maxD = d; pkt++; if (d > .05) { uw.add("$co: różnica $d w punkcie ${i / 2}"); return } } }
                g["out"].asJsonArray.forEachIndexed { i, o -> val p = u.out[i]; if (o.isJsonNull != (p == null)) uw.add("$i ${cs[i].id}: ${if (p == null) "brak" else "zbędny"}") else if (p != null) por("$i ${cs[i].id}", p, o.asJsonArray) }
                g["str"].asJsonArray.forEachIndexed { i, o -> val p = u.kreski[i]; val x = if (o.isJsonNull) 0 else if (o.isJsonArray) o.asJsonArray.size() else o.asString.count { it == 'M' }; if (x != (p?.size ?: 0)) uw.add("kreski $i: ${p?.size ?: 0} zamiast $x")
                    else if (p != null && !o.isJsonArray) { val t = o.asString.split('M').drop(1); p.forEachIndexed { j, kr -> val l = t[j].split(Regex("[L, ]+")).map { it.toDouble() }; if (l.size != kr.p.size) uw.add("kreska $i.$j: ${kr.p.size} zamiast ${l.size}") else for (z in l.indices) if (Math.abs(l[z] - kr.p[z]) > .06) { uw.add("kreska $i.$j: różnica ${l[z] - kr.p[z]}"); break } } }
                    else if (p != null) o.asJsonArray.forEachIndexed { j, q -> val f = ((-p[j].faza % 7 + 7) % 7); val z = q.asJsonArray[1].asString.toDouble(); val d = Math.abs(f - z); if (minOf(d, 7 - d) > .2) uw.add("faza $i.$j: $f zamiast $z") } }
                if (uw.isNotEmpty()) { zle++; println("$c $nz k=$k: ${uw.size} – ${uw.take(4)}") } } } }
    println("układów $n, punktów $pkt, największa różnica $maxD, różnic $zle"); println("najdłuższe liczenie (ms): " + czas.entries.sortedByDescending { it.value }.take(5).joinToString { "${it.key} ${it.value}" }) }
